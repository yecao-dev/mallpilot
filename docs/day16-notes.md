# Day 16-17 学习笔记：可靠性测试（12/21）

> 前面写的「幂等」「at-least-once」「Lua 比较后写入」都只是说法。今天用 5 个测试把它们一一证明，还真抓到了一个 bug。

## 今天做成了什么

| 测试 | 证明了什么 | 位置 |
|---|---|---|
| 2 同一时间戳 | 两条上报时间完全相同，MySQL 和 Redis 都选 id 大的那条 | `ReliabilityTest.sameTimestampTieGoesToTheLargerIdEverywhere` |
| 3 乱序写回 | 慢 worker 拿着旧值来写，被 Lua 拒绝 | `ReliabilityTest.staleWriteFromASlowWorkerIsRejected` |
| 4 积压追平 | Worker 停着时来了 500 个请求（50 个是重试），启动后正好 450 条 DONE，Redis 和 MySQL 一致 | `ReliabilityTest.backlogOf500RequestsCatchesUpExactly` |
| 5 崩溃点 | 写完 Redis、还没标 DONE 时崩溃，下一轮补上，不重复、不丢 | `ReliabilityTest.crashBetweenRedisWriteAndDoneIsRepairedByTheNextRun` |
| 6a 跨日期 | 1 月打开 12 月的 demo：上报显示「刚刚」，营业时间仍按 12/12 | `CrossDateClockTest` |
| 6b 过期 | TTL 调成 3 秒，过期后 Redis 自己删掉 key，状态变「未知」 | `ShortTtlExpiryTest` |

积压 450 条事件在测试机上 161 ms 处理完（只是一次测量，不是压测结果，k6 那天再正式测）。

---

## 概念 1：为什么要「暂停」一个 worker（测试 3）

**一句话**：并发 bug 只在特定的先后顺序下出现，测试要把这个顺序「摆」出来，而不是靠运气碰。

**比喻**：两个快递员送同一个包裹的新旧两版。要验证「旧版不能覆盖新版」，你得让送旧版的人在门口停一下，等新版送到后再放他进门。

**代码**：`OutboxProcessor` 加了一个测试用的钩子 `beforeRedisWrite`。测试让名叫 `worker-A` 的线程在写 Redis 前停住（`CountDownLatch` 就是那扇门）：

```java
worker.setBeforeRedisWrite(s -> {
    if (Thread.currentThread().getName().equals("worker-A")) {
        aHasReadOldValue.countDown();   // 告诉测试：A 已经读到旧值 10
        await(releaseA);                // 在门口等
    }
});
```

然后提交新上报 30，worker B 处理完，Redis 是 30。再放 A 进门，A 拿着 10 去写，Lua 比较 `(reportedAt, reportId)` 发现更旧，拒绝。最终 Redis 还是 30。

**说一说**：如果只是「先处理新的、再处理旧的」，为什么证明不了 Lua 有用？（提示：两个 worker 都会重新查数据库。）

---

## 概念 2：测试抓到的 bug - 间隙锁（gap lock）

**一句话**：MySQL 默认隔离级别 REPEATABLE READ 下，`SELECT ... FOR UPDATE` 不只锁住查到的行，还锁住行和行之间的「空隙」，别人往空隙里插数据会被卡住。

**现象**：测试 3 第一次跑失败了。worker A 停在门口时，第二条上报的 `submit` 卡住不动，直到 A 超时。

**原因**：A 的 `claimBatch` 是 `WHERE status='NEW' ORDER BY id ... FOR UPDATE SKIP LOCKED`，走 `(status, id)` 索引。REPEATABLE READ 会在 `('NEW', 最大 id)` 之后加间隙锁。新上报要插入一条 `('NEW', 更大 id)` 的事件，正好落在这个空隙里，于是等 A 提交。

**比喻**：你在图书馆借走了书架上最后一本书，管理员顺手把书架末尾也拦起来，新书没法上架，直到你还书。

**影响**：线上 worker 一批处理很快，所以平时看不出来；但只要某一批慢了（比如 Redis 卡顿），API 的上报接口就会跟着变慢。这正是「worker 不该拖累 API」的反面。

**修法**：一行。

```java
@Transactional(isolation = Isolation.READ_COMMITTED)
public int processBatch() { ... }
```

READ COMMITTED 下没有间隙锁，只锁真正领走的行。我们的 worker 本来就不需要「可重复读」：它每次都重新查最新数据。

**面试怎么说**：「我写并发测试时发现 REPEATABLE READ 的间隙锁会让 worker 的 FOR UPDATE 阻塞 API 插入 outbox，把 worker 事务改成 READ COMMITTED 后解决，并用测试固定下来。」这是一个真实的、自己踩过的坑，比背八股有说服力。

**说一说**：间隙锁本来是为了防什么？（提示：幻读。）为什么我们这里可以不要它？

---

## 概念 3：「做完」不等于「没有 NEW」（测试 4）

**一句话**：积压追平的判断标准是「每条上报正好一条 DONE，并且 Redis 和 MySQL 对得上」，不是「队列空了」。

**比喻**：仓库清点，不是看「待发货」区空了就行，还要核对每个订单都发了、没有发两次、货架上的数和账本一样。

**代码**：500 个请求里 50 个是重试（同一个 `reporterId + clientReqId`），所以数据库应该只有 450 条上报。测试检查：

- `queue_report` 450 条，`outbox_event` DONE 450、NEW 0、FAILED 0
- 每家店 Redis 里的 `reportId` 等于 MySQL 里最新那条的 id

**说一说**：如果幂等坏了，这个测试的哪一行会先失败？

---

## 概念 4：at-least-once 的证明（测试 5）

**一句话**：worker 写完 Redis、还没把事件标 DONE 时崩溃，事件还是 NEW，下次会再处理一遍。因为每次都是「从数据库重新算最新值」，再算一遍结果一样，所以重复处理没有坏处。

**比喻**：洗碗机洗完了但没亮「完成」灯就断电。来电后它再洗一遍，碗还是干净的，不会变成两套碗。

**代码**：测试用 `afterRedisWrite` 钩子在标 DONE 之前抛异常，检查事件仍是 NEW、Redis 已经写好；去掉钩子再跑一次，变成 DONE，上报仍只有 1 条。

**说一说**：如果 worker 不是「重新算最新值」，而是「把这条上报的值写进去」，重复处理会出什么问题？

---

## 概念 5：注入时钟 vs Redis 自己的时钟（测试 6）

**一句话**：代码里所有「现在几点」都从注入的 `Clock` 拿，测试就能把时间调到 1 月；但 Redis 的过期用的是 Redis 服务器自己的时间，改不了，所以过期单独用「TTL 改成 3 秒」来测。

**比喻**：你可以把自己的手表拨到 1 月，但楼下面包店的打烊时间看的是它墙上的钟。

**代码**：

```java
@TestConfiguration
static class JanuaryClock {
    @Bean @Primary
    Clock januaryClock() { return Clock.fixed(JANUARY, ZoneOffset.UTC); }
}
```

`@Primary` 让 Spring 优先用这个时钟，覆盖 `QueueModuleConfig` 里的系统时钟。过期测试只加一行 `@TestPropertySource(properties = "mallpilot.queue.ttl=3s")`，等 3.5 秒后 key 真的不见了。

**说一说**：为什么不直接在代码里写 `LocalDateTime.now()`？

---

## 自测（用自己的话回答）

1. 讲讲你在这个项目里踩到的间隙锁问题：现象、原因、修法。
2. at-least-once 加上什么，才能让用户看起来像 exactly-once？
3. 测试 3 为什么一定要有两个线程？
