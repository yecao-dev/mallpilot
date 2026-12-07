# Day 1 学习笔记：项目骨架（12/7）

今天没有业务逻辑，只搭地基。下面每一条都是面试可能被问到的点，建议自己用嘴讲一遍。

## 1. 为什么分 4 个 Maven 模块？
- **core**：纯 Java，不依赖 Spring。楼层图、求解器都在这里，单测毫秒级，不用启动容器。以后要拆「路线规划服务」，直接把它包一层就行。
- **common**：api 和 worker 都要读写同几张表、用同一个 Lua 脚本，所以实体、Mapper、Lua 放一起，避免复制两份。
- **api / worker**：两个独立的 Spring Boot 启动类。前两周 worker 的逻辑先跑在 api 进程里，第 3 周搬到 worker 单独部署。代码不变，只换启动方式。
- 依赖方向：api → core + common，worker → common。core 不依赖任何人。
- 面试说法：「按变化原因和部署单元分模块，核心算法与框架解耦。」

## 2. 父 POM 做了什么？
- 继承 `spring-boot-starter-parent` 3.5.16，统一管理 Spring 相关依赖版本。
- `dependencyManagement` 里锁定 MyBatis-Plus 和内部模块的版本，子模块引用时不写版本号。
- 为什么不用 Spring AI？Spring AI 2.0 需要 Boot 4，所以 MVP 直接调 Claude API。

## 3. Docker Compose
- 一条 `docker compose up -d` 起 MySQL 8.4 + Redis 7.4，带 healthcheck。
- MySQL 用命名卷 `mysql-data`，容器删了数据还在；想清空用 `docker compose down -v`。
- 选 MySQL 8 的原因：后面 worker 要用 `FOR UPDATE SKIP LOCKED`，8.0 才支持。
- 启动时 Flyway 会打一条 WARN：「MySQL 8.4 比这个 Flyway 版本新」。目前能正常建表，可以忽略。

## 4. Flyway 管表结构
- `V1__init_schema.sql` 只会执行一次，记录在 `flyway_schema_history` 表里。
- **已执行的脚本不能改**，要改表就新增 `V2__xxx.sql`。改了旧脚本，启动时会因为 checksum 不一致直接失败。
- 只有 api 跑迁移，worker 不改表结构，避免两个进程同时迁移。

## 5. 五张表，各自为什么这样设计
| 表 | 要点 |
|---|---|
| map_node / map_edge / store | 静态地图数据，量很小，求解器会整张图放进内存 |
| map_edge | 主键 (from_node, to_node)；`bidirectional=false` 表示扶梯只能单向 |
| queue_report | `uk_reporter_req(reporter_id, client_req_id)` 做幂等：前端重试复用同一个 client_req_id，只会存一条 |
| queue_report | `idx_store_latest(store_id, reported_at, id)` 用来查「某家店最近一条上报」 |
| outbox_event | 和 queue_report 在同一个事务里写入（事务性 Outbox），worker 按 `idx_status_id` 取 NEW 事件 |

## 6. CSV 导入（MapDataImporter）
- CSV 放在 git 里，是地图数据的唯一来源。每次启动：先解析 + 校验，再在**一个事务里**清空三张表、重新插入。
- 先校验再动数据库：CSV 写错（比如边指向不存在的节点、店铺楼层和节点不一致），启动直接报错，旧数据不受影响。
- 为什么全量替换而不是比对差异？数据只有几十行，全量替换最简单，也天然幂等（重启多少次结果都一样）。

## 7. Lua 脚本（先放着，第 2 周用）
`common/src/main/resources/lua/update_latest.lua`：只有比 Redis 里现有值更新的上报才会写入（reportedAt 更大，或相同时 reportId 更大）。这样两个 worker 乱序写回时旧值不会覆盖新值，同一事件处理两次也没副作用。

## 8. 种子数据（12/12 实地核对前都是估计）
- 两层，8 家店：1 楼 Apple、The Cheesecake Factory、Uniqlo、LEGO；2 楼 Zara、Verizon、Sephora、Nordstrom Grill。
- 两家可互换的餐厅：Cheesecake Factory（1 楼，官网写在 1 楼）和 Nordstrom Grill（2 楼，故意设 19:00 关门，方便测「关门前必须吃完」）。
- 北扶梯只上、南扶梯只下，电梯双向，用来测「逆行扶梯」规则。
- 12/12 要核对：每家店是否还在、在几楼、当天营业时间、主要走廊步行秒数、扶梯方向。

## 自测问题
1. core 为什么不能依赖 Spring？
2. 改表结构时为什么不能改 V1 脚本？
3. 用户点了两次「上报」，数据库为什么只有一条？
4. CSV 里有一条边写错了，启动时会发生什么？数据库里的旧数据还在吗？
