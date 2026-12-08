# Day 1 学习笔记：项目骨架（2026-12-07）

> 读法：先看第 1 部分知道今天做成了什么，再看第 2 部分补基础概念，第 3、4 部分对照代码看「写了什么、为什么这样写」。最后用第 7 部分的自测题检查自己能不能讲出来。

---

## 1. 今天做了什么

**一句话：搭好了「厨房」，还没开始「做菜」。** 没有业务逻辑（还不能算路线），但项目能编译、能启动、能建表、能把商场地图导入数据库。

| 完成的事 | 怎么验证 |
|---|---|
| 建 GitHub 仓库，克隆到 Mac 的 `~/Developer/mallpilot` | `git log` 能看到第一次提交 |
| Maven 多模块骨架：core / common / api / worker | `./mvnw install` 显示 BUILD SUCCESS |
| Docker Compose 一键启动 MySQL 和 Redis | `docker compose up -d` |
| Flyway 自动建 5 张表 | 日志 `Successfully applied 1 migration` |
| Bellevue Square 两层地图的 3 个 CSV（26 个点、27 条边、8 家店） | 日志 `Imported map data ... 26 nodes, 27 edges, 8 stores` |
| CSV 读取 + 校验，4 个单元测试 | `./mvnw test`，4 个测试全部通过 |
| 健康检查接口 | `curl localhost:8080/actuator/health`，db 和 redis 都是 UP |
| README（英文，给面试官看）和这份笔记 | GitHub 首页 |

**Day 1 完成标准**（设计文档里定的）：`docker compose up` 后应用启动，CSV 导入成功。✓ 在你的 Mac 上已经跑通。

---

## 2. 先搞懂的基础概念

### 2.1 Spring 和 Spring Boot
- **Spring**：帮你「造对象、接线」的框架。你写好类、加上 `@Component` 这类注解，Spring 负责创建对象，并把它需要的东西自动传进去。
  - **IoC（控制反转）**：创建对象的控制权从你手里交给了 Spring。
  - **DI（依赖注入）**：Spring 把对象需要的依赖「注入」进去。例子：`MapDataImporter` 的构造函数要 `MapNodeMapper`，我们从没写过 `new MapNodeMapper()`，是 Spring 自动传进来的。
- **Spring Boot**：让 Spring 用起来更省事。
  1. 自动配置：`pom.xml` 加了 MySQL 驱动、`application.yml` 写了地址，它就自动建好数据库连接池。
  2. 内置 Tomcat：运行 `main` 方法就是一个网站，不用另外装服务器。
  3. starter 依赖：比如 `spring-boot-starter-web` 一个依赖带齐做 Web 需要的所有库。

### 2.2 Web 服务器、MySQL、Redis 各管什么
- **Web 服务器（Tomcat，8080 端口）**：负责「接活」。等浏览器发请求，交给我们的代码处理，再把结果送回去。**它自己不存任何东西。**
- **MySQL（3306 端口）**：负责「存东西」，写在硬盘上，重启不丢。是数据的唯一可靠来源（source of truth）。
- **Redis（6379 端口）**：也存东西，但在内存里，读得特别快，适合放「需要频繁查、过时就没用」的数据。
- 比喻：Tomcat 是前台，MySQL 是仓库/账本，Redis 是门口的小白板。

### 2.3 我们的代码在哪里
- **放着的时候**：Mac 硬盘上的 `.java` 文件（`~/Developer/mallpilot`），GitHub 上有一份备份和修改历史。
- **跑起来的时候**：`.java` → 编译成 `.class`（在 `target/` 文件夹）→ JVM 加载到内存运行。
- **Tomcat 不是单独的软件**，Spring Boot 把它打包进了我们的程序。所以跑起来的是一个 Java 进程，里面有 Tomcat + Spring + 我们的代码。Ctrl+C 停掉的就是它。

```
你的 Mac
├── 硬盘：~/Developer/mallpilot（源代码）
├── Java 进程（Tomcat + Spring + 我们的代码）  ← 8080
└── Docker
    ├── MySQL 容器  ← 3306
    └── Redis 容器  ← 6379
```

### 2.4 Maven
Java 的「项目管家」：下载第三方库、编译、打包、跑测试。配置文件是 `pom.xml`。一个大项目可以拆成多个**模块**，每个模块是一个子文件夹，有自己的 `pom.xml`。

---

## 3. 每个文件写了什么

### 根目录
| 文件 | 内容 |
|---|---|
| `pom.xml` | 父 POM：列出 4 个模块；继承 Spring Boot 3.5.16 统一版本；锁定 MyBatis-Plus 3.5.19 和内部模块的版本 |
| `mvnw`、`.mvn/` | Maven Wrapper，自动下载固定版本的 Maven |
| `docker-compose.yml` | MySQL 8.4 + Redis 7.4，带健康检查和数据卷 |
| `.gitignore` | 不提交编译产物 `target/`、IDE 配置等 |
| `README.md` | 英文项目介绍、架构、运行方法、路线图 |
| `data/bellevue/*.csv` | 商场地图：点、边、店铺 |

### mallpilot-core（纯 Java）
| 文件 | 内容 |
|---|---|
| `model/NodeType.java` | 枚举：STORE / ESCALATOR / ELEVATOR / ENTRANCE / CORRIDOR |
| `model/MapNode.java` | 地图上的一个点：id、楼层、x、y、类型 |
| `model/MapEdge.java` | 两点之间的路：起点、终点、步行秒数、是否双向 |
| `model/Store.java` | 店铺：名字、类别、楼层、所在节点、开关门时间、默认停留分钟 |
| `model/MallData.java` | 把上面三样打包在一起 |
| `io/MallCsvLoader.java` | 读 3 个 CSV，转成对象，并做一致性校验 |
| `io/MallDataException.java` | CSV 有问题时抛出的异常，带上文件名和行号 |
| `test/.../MallCsvLoaderTest.java` | 4 个测试：能读真实数据、扶梯是单向、边指向不存在的点会报错、店铺楼层不对会报错 |

### mallpilot-common（api 和 worker 共用）
| 文件 | 内容 |
|---|---|
| `entity/*Entity.java` | 3 个类，分别对应数据库的 map_node、map_edge、store 表（一个对象 = 表里一行） |
| `mapper/*Mapper.java` | 3 个接口，继承 MyBatis-Plus 的 `BaseMapper`，自动拥有增删改查；另加了一个 `deleteAll()` |
| `resources/lua/update_latest.lua` | Redis 脚本：只有更新的上报才能覆盖旧值（第 2 周才用） |

### mallpilot-api（前台应用）
| 文件 | 内容 |
|---|---|
| `MallPilotApiApplication.java` | 启动类，`@MapperScan` 告诉 MyBatis 去哪找 Mapper |
| `bootstrap/MapDataImporter.java` | 启动时把 CSV 导入数据库 |
| `resources/application.yml` | 配置：端口、MySQL/Redis 地址、Flyway、健康检查、CSV 路径 |
| `resources/db/migration/V1__init_schema.sql` | 建 5 张表的 SQL |

### mallpilot-worker（后台应用）
| 文件 | 内容 |
|---|---|
| `MallPilotWorkerApplication.java` | 启动类，目前是空壳 |
| `resources/application.yml` | 配置：不启动 Web 服务器，只连数据库和 Redis |

---

## 4. 每个设计的原因

### 4.1 为什么分 4 个模块
| 模块 | 比喻 | 为什么单独拆 |
|---|---|---|
| core | 菜谱 | 算法不依赖 Spring，测试不用启动数据库和服务器，几毫秒跑完；以后拆成独立服务也容易 |
| common | 共用仓库 | api 和 worker 读写同样的表，实体类写一次两边用，不重复 |
| api | 前台 | 处理用户请求 |
| worker | 后厨帮工 | 后台处理上报；以后上报多了可以单独多开几个，不影响 api |

依赖方向：`api → core + common`，`worker → common`，`core` 不依赖任何人。

> 面试说法：「我按职责和部署方式拆成 4 个模块。核心算法放在 core，是纯 Java，单测很快，以后也容易拆成独立服务。api 和 worker 是两个独立启动的 Spring Boot 应用，共用 common 里的实体。」

### 4.2 技术和版本选择
| 选择 | 原因 |
|---|---|
| Java 21 | 长期支持版本（LTS），目前国内外公司用得最多的新版本 |
| Spring Boot 3（不是 4） | 3.x 是目前面试和公司里最主流的版本，资料最多 |
| 不用 Spring AI | Spring AI 2.0 需要 Boot 4，所以 MVP 直接调 Claude API |
| MySQL 8 | 国内面试默认；后面 worker 要用 `FOR UPDATE SKIP LOCKED`，MySQL 8.0 才有 |
| MyBatis-Plus | 国内主流；简单的增删改查不用写 SQL，复杂的仍可手写 |
| Maven Wrapper (`mvnw`) | 别人克隆项目后不用先装 Maven，而且所有人用同一个 Maven 版本 |

### 4.3 Docker Compose
- **为什么用**：不用在 Mac 上手动安装、配置 MySQL 和 Redis，一条命令起来，一条命令删掉。面试官克隆项目也能一键跑。
- **健康检查（healthcheck）**：Docker 会定时检查 MySQL 和 Redis 是否真的能用，不只是「进程在跑」。
- **数据卷（`mysql-data`）**：容器删了数据还在。想清空用 `docker compose down -v`。
- **字符集 utf8mb4**：支持中文和 emoji。时区设成 UTC，避免时间错乱。

### 4.4 Flyway 管表结构
- **为什么用**：表结构的「版本管理」，有点像数据库的 git。所有人、所有环境启动时自动建出一样的表，不用手动执行 SQL。
- `V1__init_schema.sql` 只执行一次，记录在 `flyway_schema_history` 表里。
- **已执行的脚本不能改**，要改表就新增 `V2__xxx.sql`。改了旧脚本，启动会因为 checksum（文件指纹）不一致直接失败。
- **只有 api 跑迁移**，worker 配置里没开，避免两个程序同时改表。

### 4.5 五张表的设计
| 表 | 存什么 | 设计要点 |
|---|---|---|
| map_node | 地图上的点 | id 带楼层，比如 `F1-C03`，看日志一眼知道在哪层 |
| map_edge | 点之间的路 | 主键是 (from_node, to_node) 两列合起来；`bidirectional=false` 表示扶梯只能单向 |
| store | 店铺 | 营业时间按演示日 12/12 记录 |
| queue_report | 每一条排队上报 | `uk_reporter_req` 唯一约束做**幂等**：用户点两次「上报」，前端带同一个请求 id，数据库只会存一条。`idx_store_latest` 索引用来快速查「某家店最新一条」。时间用服务器时间，不信用户手机的时钟 |
| outbox_event | 等后台处理的任务 | 和 queue_report **在同一个事务里**写入（Outbox 模式，第 2 周详细讲）。`idx_status_id` 让 worker 按顺序取「还没处理」的任务 |

### 4.6 为什么上报既存 MySQL 又存 Redis
- **MySQL 存每一条原始上报**：硬盘上，不会丢；可以做历史分析；Redis 丢了可以从这里重算。
- **Redis 只存每家店最新一条**：页面每 5 秒刷新，所有人都在查，放内存里读得快；30 分钟后自动过期，显示「未知」。
- 流程：`上报 → 先写 MySQL → worker 读最新一条 → 写 Redis → 页面读 Redis`

> 面试说法：「MySQL 是数据源，Redis 是缓存。」

### 4.7 地图数据为什么用 CSV，而且每次启动都重新导入
- **CSV 是地图的唯一来源**：放在 git 里，12/12 实地走一遍后直接改文件就行，改动历史也有记录。
- **每次启动全量替换**：数据只有几十行，比「对比哪里变了」简单得多；而且重启多少次结果都一样（幂等）。
- **整个导入在一个事务里**（`@Transactional`）：中途出错会全部回滚，不会出现「删了一半、插了一半」。
- **先校验再动数据库**：`MallCsvLoader` 先检查一遍，CSV 写错的话启动直接报错，数据库里的旧数据不受影响。

### 4.8 CSV 校验检查了什么
`MallCsvLoader.validate()` 会拒绝这些情况，每条都会报出具体文件和行号：
- 节点 id 重复、店铺 id 重复、同一条边写了两次
- 边指向不存在的节点
- 步行秒数 ≤ 0
- 店铺不在 STORE 类型的节点上，或者店铺楼层和节点楼层对不上
- 开门时间不早于关门时间
- 列数不对、数字或时间格式写错

原因：地图是手画的，一定会写错。启动时就发现，比用户看到一条穿墙的路线好得多（叫 **fail fast，尽早失败**）。

### 4.9 为什么 core 里的类和 common 里的类有点重复
`core/model/MapNode` 和 `common/entity/MapNodeEntity` 看起来差不多。这是有意的：
- core 的类是纯 Java `record`，没有任何数据库注解，算法只认它。
- common 的类带 MyBatis-Plus 注解（`@TableName`），只负责和数据库表对应。
- 这样换数据库框架时，算法完全不用动。`MapDataImporter` 负责在两者之间转换。

### 4.10 其他小设计
| 设计 | 原因 |
|---|---|
| `application.yml` 里写 `${MYSQL_HOST:localhost}` | 冒号后是默认值。本地直接用默认，部署到云上时用环境变量改地址，不用改代码 |
| Actuator 健康检查 `/actuator/health` | 一条命令确认应用、数据库、Redis 都正常；以后部署平台也用它判断服务是否活着 |
| spring-boot 插件的 `workingDirectory` 设成项目根目录 | 这样 CSV 路径 `data/bellevue` 不管从哪个模块启动都能找到 |
| worker 设置 `web-application-type: none` | worker 不接收网页请求，不需要启动 Tomcat |
| worker 目前是空壳 | 设计上前两周 worker 的逻辑先跑在 api 进程里，第 3 周再搬到 worker 单独部署，代码不变，只换启动方式 |
| Lua 脚本提前放进来 | 第 2 周用。作用：两个 worker 乱序写 Redis 时，旧值不会盖住新值；同一个任务处理两次也没副作用 |

### 4.11 种子数据怎么选的（12/12 实地核对前都是估计）
- 两层、8 家店：1 楼 Apple、The Cheesecake Factory、Uniqlo、LEGO；2 楼 Zara、Verizon、Sephora、Nordstrom Grill。
- **两家可互换的餐厅**：Cheesecake Factory（1 楼，官网确认在 1 楼）和 Nordstrom Grill（2 楼）。核心演示「排队太长，换一家餐厅」要用。
- Nordstrom Grill **故意设 19:00 关门**，方便测试「到店时还开着，但吃完已经关门」的情况。
- **北扶梯只上、南扶梯只下、电梯双向**：测试「不能走逆行扶梯」的规则。
- 步行时间粗估：走廊每段 40 秒，进店 15 秒，扶梯 45 秒，电梯 90 秒（含等电梯）。
- 12/12 要核对：店是否还在、在几楼、当天营业时间、主要走廊步行秒数、扶梯方向。

---

## 5. 启动日志里的两条 WARN（可以忽略）
| WARN | 意思 | 为什么没关系 |
|---|---|---|
| Flyway：MySQL 8.4 比这个 Flyway 版本新 | 只是官方还没正式测过这个组合 | 建表一切正常 |
| MapEdgeEntity 没有 @TableId | map_edge 用两列联合主键，MyBatis-Plus 的 `selectById` 只支持单列主键 | 我们不按 id 查边，只做全量插入和读取 |

---

## 6. 今天有意没做的
- 没有任何接口（`/api/map` 是 Day 2）
- 没有算法（Dijkstra 是 Day 2，求解器是 Day 3 到 Day 4）
- 没有前端（Day 2 开始）
- 没有上报、Outbox、Redis 读写（第 2 周）
- 没有 Claude（第 2 到第 3 周）

---

## 7. 自测题（先自己说，再看提示）

1. **为什么算路线的代码单独放在 core，不放在 api？**
   提示：测试速度；以后拆服务。
2. **Spring 的 IoC 和 DI 是什么意思？在我们代码里哪里能看到？**
   提示：`MapDataImporter` 的构造函数。
3. **Web 服务器和数据库分别负责什么？**
   提示：一个「接活」，一个「存东西」。
4. **排队上报为什么既存 MySQL 又存 Redis？**
   提示：不能丢 vs 读得快。
5. **改表结构时为什么不能改 V1 脚本？**
   提示：Flyway 记录了文件指纹。
6. **用户连点两次「上报」，数据库为什么只有一条？**
   提示：唯一约束 `uk_reporter_req`。
7. **CSV 里有一条边写错了，启动时会发生什么？数据库里的旧数据还在吗？**
   提示：先校验再动数据库；事务回滚。
8. **为什么地图数据每次启动都全量重新导入，而不是只更新改动的部分？**
   提示：数据量小；简单；幂等。

**动手练习**：把 `data/bellevue/edges.csv` 里某一行的 `F1-C02` 改成 `F1-C99`，重启应用，看报错信息。看完记得改回来。
