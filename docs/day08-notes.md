# Day 8-11 学习笔记：排队上报、Outbox、Worker、Redis、轮询和重算

> 第 2 周的后端核心。这是面试最容易被追问的部分（事务、幂等、并发、缓存一致性），所以概念多一点，但仍然一个一个讲。每个概念后面都有「面试怎么说」。

## 这几天做成了什么：60 秒双浏览器演示已经能跑

1. 浏览器 B 点「70 minutes」预置行程 → Apple → Cheesecake，余 8 分钟。
2. B 在 Apple 点「Done」。
3. 浏览器 A 在 Cheesecake 那一行点「30+」。
4. **约 3 秒后**（实测 2.8 秒），B 看到黄色提示「New report: Cheesecake 现在约 30 分钟」，地图上 Cheesecake 变红。
5. B 点「Replan from here」→ 路线换成 Nordstrom Grill，「15:04 到出口，余 5 分钟」。

| 新东西 | 位置 |
|---|---|
| 上报接口 `POST /api/reports`（202） | `api/report/ReportController.java`、`ReportService.java` |
| 限流 | `api/report/ReportRateLimiter.java` |
| Outbox 处理（Worker 的核心逻辑） | `common/queue/OutboxProcessor.java` |
| Redis 摘要 + Lua | `common/queue/QueueSummaryStore.java`、`resources/lua/update_latest.lua` |
| 同进程定时轮询 | `api/report/InProcessOutboxPoller.java` |
| 商场状态 `GET /api/mall/status` | `api/status/StatusController.java`、`LiveQueues.java` |
| 演示控制台 `POST /api/demo/queue` | `ReportController.demo` |
| 前端 | `LinesPanel.tsx`（上报按钮、演示控制台）、`TripPanel.tsx`（Done、重算）、`App.tsx`（5 秒轮询） |
| 集成测试（真 MySQL + Redis） | `api/it/ReportFlowIntegrationTest.java`（7 个）、`ReportApiIntegrationTest.java`（5 个） |

整条链路：

```
浏览器 A ──POST /api/reports──▶ API：一个事务里写 queue_report + outbox_event ──▶ 返回 202
                                                     │
                       Worker（每 200ms）◀─ SELECT ... FOR UPDATE SKIP LOCKED
                                │ 按店去重，从 MySQL 重新取「最新一条」
                                ▼
                     Redis：Lua 比较后写入 queue:latest:S02，30 分钟后自动过期
                                ▲
浏览器 B ──每 5 秒 GET /api/mall/status──┘（只读 Redis）
```

---

## 概念 1：事务（Transaction）

**一句话**：一组数据库操作，要么全部成功，要么全部当没发生过。

**比喻**：银行转账。A 扣钱和 B 加钱必须一起成功；扣了钱没加上，钱就凭空消失了。

**代码**：`ReportService.submit` 上的 `@Transactional`。方法里写了两张表：`queue_report`（上报）和 `outbox_event`（「这家店有新上报，请刷新」）。方法正常结束 → 提交；抛异常 → 回滚，两张表都没写。

**`@Transactional` 是怎么生效的**：Spring 给 `ReportService` 生成一个「代理」对象，调用方法前开事务，结束后提交或回滚。所以**同一个类里自己调自己的 `@Transactional` 方法不生效**（绕过了代理），这是面试高频题。

**面试怎么说**：「上报和 outbox 事件在同一个本地事务里写入，保证两者同时存在或同时不存在。」

**用自己的话说**：如果先写上报、提交，再单独写 outbox，中间进程崩了，会发生什么？

---

## 概念 2：Transactional Outbox（事务发件箱）

**一句话**：想「写数据库」又想「通知别人」时，不要直接发通知，而是把通知也当成一行数据，和业务数据在**同一个事务**里写进数据库；另外有个后台程序（Worker）去读这些通知并执行。

**比喻**：餐厅点单。服务员不是跑进厨房喊一声（喊了厨房可能没听见），而是把单子插到出单夹上（和收银记录一起）。厨师按顺序从夹子上取单。单子在夹子上就丢不了。

**为什么不直接写 Redis**：「写 MySQL」和「写 Redis」是两个系统，无法放进一个事务。写完 MySQL 进程崩了，Redis 就永远不知道这条上报。Outbox 让「通知」和「数据」一起落库，Worker 之后补上。

**保证什么（面试时要说准）**：
- 已提交的上报不会丢（它在 MySQL 里）。
- 事件「至少处理一次」（at-least-once），可能重复处理。
- 重复处理不会出错：Worker 每次都**从数据库重新查最新一条**，而不是「把事件里的值加上去」。查十次结果都一样（幂等）。

**不要说**「绝对不丢不重」。

**面试怎么说**：「Redis 和 MySQL 没法做分布式事务，我用 transactional outbox：业务数据和事件同库同事务，Worker 异步投递，at-least-once，消费端按数据库最新值重算，所以重复消费是幂等的。」

**用自己的话说**：为什么说 Worker「重算」而不是「累加」是重复处理不出错的关键？

---

## 概念 3：幂等（同一个请求重试不重复存）

**一句话**：同一个操作做一次和做多次，结果一样。

**比喻**：电梯按钮。按一下和连按五下，电梯都只来一次。

**怎么做到**：
1. 浏览器第一次打开时生成一个 `reporterId`（存 localStorage，一直不变）。
2. 每次上报生成一个新的 `clientReqId`；网络断了重试时，**复用同一个** `clientReqId`（`web/src/api.ts` 的 `postReport`）。
3. 数据库有唯一索引 `uk_reporter_req (reporter_id, client_req_id)`。
4. `ReportService` 先查有没有这一对；有就直接返回原来的 `reportId`。两次重试同时到达、都没查到时，唯一索引只让一条插入成功，另一条收到 `DuplicateKeyException`，再查出赢家返回。

**为什么需要唯一索引，「先查再插」不够吗**：两个请求可能同时「查 → 都没有 → 都插入」。只有数据库约束能在并发下兜底。这叫 check-then-act 竞态。

**测试**：`retriesAreIdempotent`：同一请求发 3 次，数据库只有 1 条，3 次返回同一个 `reportId`。

**面试怎么说**：「客户端每次上报带 clientReqId，重试复用；数据库 (reporterId, clientReqId) 唯一索引兜底并发重试，冲突时返回已有记录。」

**用自己的话说**：如果每次重试都生成新的 `clientReqId`，幂等还成立吗？

---

## 概念 4：`FOR UPDATE SKIP LOCKED`（多个 Worker 不抢同一条）

**一句话**：Worker 取事件时给这些行加锁；别的 Worker 遇到已锁的行**直接跳过**，去拿下一批，而不是傻等。

**比喻**：超市多个收银台。顾客（事件）排成一队，收银员（Worker）各自叫「下一位」；已经站在 1 号台的顾客，2 号台不会再叫他。

**代码**：`OutboxEventMapper.claimBatch`

```sql
SELECT * FROM outbox_event WHERE status = 'NEW' ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED
```

- `FOR UPDATE`：锁住选中的行，直到事务提交。所以 `OutboxProcessor.processBatch` 必须有 `@Transactional`。
- `SKIP LOCKED`：MySQL 8.0 才有。
- 索引 `idx_status_id (status, id)` 让这个查询不用扫全表。

**面试怎么说**：「Worker 用 SELECT ... FOR UPDATE SKIP LOCKED 认领事件，多实例并行时互不阻塞、不重复认领，是用数据库实现的简易任务队列。」

**用自己的话说**：如果去掉 `SKIP LOCKED`，两个 Worker 会怎样？

---

## 概念 5：Redis 里的 Lua 脚本（原子的「比较再写」）

**一句话**：Redis 执行一段 Lua 脚本时不会被别的命令插队，所以「读旧值 → 比较 → 写新值」是一个不可分割的整体。

**比喻**：自动售货机。投币、判断、出货是一个动作，不会出现两个人同时买走最后一瓶。

**问题**：两个 Worker 处理同一家店，A 先读到旧值（10 分钟），B 读到新值（30 分钟）并写入 Redis，然后 A 才写。如果 A 直接覆盖，Redis 就从 30 退回到 10，错了。

**解决**：`update_latest.lua` 只在「新的 `(reportedAt, reportId)` 比 Redis 里的大」时才写。A 的旧值比不过 B，被拒绝（返回 0）。同一条处理两次也返回 0。

**比较为什么用 `(reportedAt, reportId)` 两个字段**：同一毫秒可能有两条上报，用 id 大的打破平局，保证每个地方（页面、Redis、数据库）认定的「最新」是同一条。

**面试怎么说**：「Redis 写入用 Lua 做 compare-and-set，按 (reportedAt, reportId) 比较，防止乱序写回让旧值覆盖新值。」

**用自己的话说**：为什么不能用两条普通命令（先 HGET 再 HSET）？

---

## 概念 6：Redis 当缓存，自动过期

**一句话**：Redis 只存每家店「30 分钟内最新的一条」，用 `PEXPIREAT` 设置到点自动删除。读请求只读 Redis，key 不存在就是「未知」。

**比喻**：门口小白板写「现在排队约 30 分钟」，旁边贴个定时器，30 分钟后自动擦掉。账本（MySQL）里的记录永远留着。

**好处**：
- 不需要定时任务去清理过期数据。
- 读请求（每个用户每 5 秒一次，量最大）不碰 MySQL。
- Redis 丢了也没关系：它不是事实来源，从 MySQL 能重建。

**Pipeline**：`QueueSummaryStore.readAll` 把 8 家店的 `HGETALL` 打包成一次网络往返，而不是 8 次。

**用自己的话说**：Redis 宕机重启、数据全没了，页面会显示什么？怎么恢复？

---

## 概念 7：限流（固定窗口计数）

**一句话**：同一个 `reporterId` 每分钟最多上报 10 次，超了返回 **429 Too Many Requests**。

**代码**：`ReportRateLimiter`：key 是 `rl:report:{reporterId}:{当前第几分钟}`，`INCR` 加一，第一次时设 60 秒过期。

**缺点（面试加分）**：固定窗口在分钟交界处可能放过 2 倍的量（59 秒发 10 条，下一分钟 0 秒再发 10 条）。更严格的是滑动窗口（Redis ZSET）或令牌桶。这里的目的只是防止按钮卡住狂发，固定窗口够用。

---

## 概念 8：前端轮询 + 无状态重算

- **轮询**：`App.tsx` 用 `setInterval` 每 5 秒请求 `/api/mall/status`。比 WebSocket 简单，代价是最多晚 5 秒看到（「用户可见延迟」要算上这 0-5 秒）。
- **Done**：前端记下「我现在在 Apple，时间 14:21，耳机组已完成」。
- **Replan from here**：把这三样放进 `/api/plan` 请求（模式自动变 LIVE），服务器从 Redis 取最新排队，重新规划。服务器不存行程（Day 4 讲过的无状态）。

---

## 测试：真数据库的集成测试（Testcontainers）

`IntegrationTestBase` 在测试开始时用 Docker 启动**真的** MySQL 8.4 和 Redis 7.4，跑完自动删掉。所以 `./mvnw test` 需要 Docker Desktop 开着。

为什么不用假数据库（H2）：`SKIP LOCKED`、唯一索引报错、Lua 脚本这些行为，只有真的 MySQL/Redis 才测得准。

小坑（已解决）：每个测试类各自启动容器的话，第一个类结束时容器被关掉，但 Spring 缓存的应用上下文还连着旧端口，后面的类就连不上。解决办法是在静态代码块里启动一次，所有测试类共用。

## 自测题

1. 上报为什么返回 202 而不是 200？
2. Outbox 解决了什么问题？它保证的是「恰好一次」还是「至少一次」？为什么重复处理没关系？
3. 幂等靠哪三样东西？为什么光「先查再插」不够？
4. `SKIP LOCKED` 有什么用？为什么要放在事务里？
5. Lua 脚本防的是什么情况？
6. Redis 数据全丢了，系统会怎样？
