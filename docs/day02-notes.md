# Day 2 学习笔记：最短路 + 地图接口 + 画出第一条路线

> 今天只有 4 个新概念，一个一个看。每个概念都是：一句话 → 比喻 → 在哪段代码 → 面试怎么说 → 用自己的话说一遍。

## 今天做成了什么

打开网页，能看到两层楼的地图，上面画着一条蓝色路线：入口 → Apple → 上楼到 Zara → 下楼到 Cheesecake Factory → 回入口。路线是**沿着走廊拐弯**的，不是两点之间拉一条直线；下楼时会自己绕开「只能上」的扶梯。

| 新东西 | 位置 |
|---|---|
| 图（邻接表） | `mallpilot-core/.../graph/MallGraph.java` |
| Dijkstra 最短路 + 前驱 | `graph/Dijkstra.java`、`graph/ShortestPaths.java` |
| 预计算距离表 | `graph/DistanceTable.java` |
| 接口 `GET /api/map`、`GET /api/route` | `mallpilot-api/.../map/MapController.java` |
| React + SVG 地图 | `web/src/FloorMap.tsx`、`web/src/App.tsx` |
| 测试 | `DijkstraTest.java`（11 个）、`MapControllerTest.java`（3 个） |

---

## 概念 1：图和「有向边」

**一句话**：把商场抽象成「点」和「线」。点是店门口、走廊拐角、扶梯口；线是两点之间能走的路，带一个步行秒数。

**比喻**：地铁线路图。站是点，两站之间的轨道是线。扶梯像「单行线」，只能一个方向开。

**代码**：`MallGraph` 构造函数里这段：

```java
adj.get(e.from()).add(new Arc(e.to(), e.walkSeconds()));
if (e.bidirectional()) {
    adj.get(e.to()).add(new Arc(e.from(), e.walkSeconds()));
}
```

CSV 里一行走廊（`bidirectional=true`）变成两条「箭头」，一行扶梯（`false`）只变成一条。之后算路线的代码只看箭头，所以**根本不可能**算出逆行扶梯。

**邻接表**：每个点存一个列表「从我出发能走到哪」。比喻：每个地铁站贴一张「本站可换乘」的小表。

**面试怎么说**：「我用邻接表存有向图。走廊是两条反向边，扶梯是单向边，这样逆行扶梯的问题在数据结构层面就排除了，不用在算法里特判。」

**用自己的话说**：为什么扶梯要用单向边，而不是在算法里写 `if (是扶梯) ...`？

---

## 概念 2：Dijkstra（最短路）

**一句话**：从起点出发，每次挑「目前离起点最近、还没确定的点」，把它定下来，再用它去更新邻居的距离。

**比喻**：往水池里扔一块石头，水波一圈圈往外扩。水波先碰到的点一定是最近的。优先队列（`PriorityQueue`）就是「下一个被水波碰到的是谁」。

**代码**：`Dijkstra.run`，核心循环只有十几行：

```java
Entry cur = pq.poll();                          // 取出最近的点
if (cur.dist() > dist.get(cur.node())) continue; // 过期的旧记录，跳过
for (Arc arc : graph.arcsFrom(cur.node())) {     // 看它的每个邻居
    int nd = cur.dist() + arc.seconds();
    if (还没到过 || nd 更短) { 更新 dist、prev，放进队列 }
}
```

「过期记录」是一个小技巧：Java 的 `PriorityQueue` 不能修改已经放进去的元素，所以找到更短距离时直接再放一条新的，旧的那条取出来时发现比已知距离大，就跳过（叫 lazy deletion）。

**复杂度**：O((V + E) log V)。V 是点数，E 是边数。我们商场只有 26 个点，一次几微秒。

**前提**：边的权重不能是负数。步行时间不会是负的，所以没问题。（有负权要用 Bellman-Ford，面试常问。）

**面试怎么说**：「Dijkstra 用小根堆，每次弹出距离最小的点做松弛。Java 的优先队列不支持 decrease-key，我用 lazy deletion：重复入队，弹出时跳过过期项。」

**用自己的话说**：为什么「先被弹出的点」的距离就是最终最短距离，不会再变短？（提示：边都是正的）

---

## 概念 3：前驱（predecessor）和还原路径

**一句话**：更新某个点的距离时，顺手记下「我是从谁那里过来的」。算完以后从终点一路往回找，就得到完整路线。

**比喻**：走迷宫时在每个路口贴一张便签「我从左边来」。到终点后顺着便签倒着走回起点，再把顺序反过来。

**代码**：`Dijkstra` 里的 `prev.put(arc.to(), cur.node())`，以及 `ShortestPaths.pathTo`：

```java
for (String at = target; at != null; at = prev.get(at)) {
    path.add(at);
}
Collections.reverse(path);
```

**为什么重要**：只存距离的话，前端只知道「Apple 到 Zara 105 秒」，只能画一条直线穿墙。有了前驱，返回的是 `["S01","F1-C02","F1-ESC-N-UP","F2-ESC-N-UP","F2-C02","S05"]`，前端能画出走哪条走廊、在哪个扶梯换层。这就是设计文档里说的「拐弯路径」验收项。

**用自己的话说**：如果不存前驱，只存距离，前端的地图会出什么问题？

---

## 概念 4：预计算 + 缓存（用空间换时间）

**一句话**：启动时就从每家店、每个入口各跑一遍 Dijkstra，把结果存起来。之后问「A 到 B 多远」只是查表。

**比喻**：出租车司机背熟了常用地点之间的距离，乘客一说就知道，不用每次现场查地图。

**代码**：`DistanceTable` 构造函数对所有 `STORE` 和 `ENTRANCE` 节点跑 Dijkstra；`from()` 用 `ConcurrentHashMap.computeIfAbsent`，遇到没预算过的起点（少见）就现算并缓存。

**为什么值得**：明天写的求解器会尝试上千种「选哪家店 × 什么顺序」，每种都要问很多次距离。每次都跑 Dijkstra 很浪费；查表是 O(1)。

**线程安全**：Spring 里一个 `DistanceTable` 对象被所有请求同时用。图本身建好后不再改（不可变），缓存用 `ConcurrentHashMap`，所以多线程同时读没问题。

**面试怎么说**：「关键点之间的距离启动时预计算，求解时 O(1) 查表。图对象不可变，缓存用 ConcurrentHashMap，所以可以被所有请求线程共享。」

**用自己的话说**：为什么只预算店和入口，不预算每个走廊拐角？

---

## 顺带改的 3 处（了解即可）

1. **`MallConfig`（新文件）**：用 `@Bean` 把 `MallData`、`MallGraph`、`DistanceTable` 交给 Spring 管理。`@Bean` 就是「这个方法返回的对象由 Spring 保管，谁要就注入给谁」。`MapDataImporter` 现在直接拿这个 `MallData`，不自己读 CSV 了，避免读两遍。
2. **`@MapperScan` 挪到 `MyBatisConfig`**：原来写在主类上，导致只测 Controller 的测试也要连数据库。挪走后，`@WebMvcTest` 可以不启动 MySQL 就测接口。
3. **Vite 代理**（`web/vite.config.ts`）：前端开发服务器在 5173 端口，后端在 8080。浏览器默认不允许网页去请求另一个端口（跨域，CORS）。让 Vite 把 `/api/*` 转发给 8080，浏览器以为是同一个网站，就不用配 CORS。

## 两个接口

| 接口 | 返回 | 用途 |
|---|---|---|
| `GET /api/map` | 所有点、边、店铺、营业时间（`"10:00"` 格式） | 前端画地图，只取一次 |
| `GET /api/route?stops=A,B,C` | 每一段的秒数和完整节点路径 | 调试用；Day 5 的 `/api/plan` 会自己选店和顺序 |

## 怎么跑

```bash
docker compose up -d
./mvnw install -DskipTests
./mvnw -pl mallpilot-api spring-boot:run     # 后端 8080
cd web && npm install && npm run dev          # 前端 5173，浏览器打开 http://localhost:5173
```

## 自测题

1. Dijkstra 为什么不能处理负权边？
2. 前驱数组存的是什么？怎么用它还原路径？
3. 我们的图为什么是有向图？在代码哪一行体现？
4. `DistanceTable` 被多个请求同时用，为什么不会出线程安全问题？
5. 从 Zara（2 楼）到 Apple（1 楼）为什么要坐电梯，而不是走北边扶梯？
