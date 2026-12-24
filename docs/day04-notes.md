# Day 4 学习笔记：营业时间、失败分类、从当前位置重算、平局规则

> 代码和 Day 3 在同一个文件 `RouteSolver.java`。今天看的是「容易算错的规则」，每条都有对应测试。

## 今天做成了什么

设计文档第 6 节的规则表，每一条都有测试：

| 规则 | 测试 |
|---|---|
| 先后顺序 | `order food -> phone forces the slower route` |
| 关门前必须结束 | `Nordstrom Grill would end 19:09:30...`、`infeasibleWhenTheOnlyRestaurantCloses...` |
| 刚好关门时结束算可以 | `finishes exactly at closing time is allowed` |
| 从当前位置重算 | `replan from Apple at 14:20`、`completedGroupsNeverReappear` |
| 要算到出口 | `walk to the exit counts` |
| 组合冲突 | `combinationConflictIsJudgedOnTheWholeRoute` |
| 拐弯路径 | `routeIsDrawnAlongCorridors` |
| 逆行扶梯 | `neverWalksDownTheUpEscalator` |
| 平局选换层少的 | `tieOnTimeGoesToTheRouteWithFewerFloorChanges` |

---

## 概念 1：失败要分两种（按整条路线判断）

**一句话**：「来不及」有两种，用户该做的事不一样，所以要分开说。

| 状态 | 意思 | 用户该怎么办 |
|---|---|---|
| `LATE` | 每家店都能在营业时间内逛完，只是回到出口晚了 N 分钟 | 晚点走，或者少去一家 |
| `INFEASIBLE_HOURS` | 不管什么顺序，总有一家店关门前逛不完 | 晚点走也没用，必须换店或删需求 |

**比喻**：赶飞机。`LATE` 是「会晚到登机口 5 分钟」，跑快点或改签就行；`INFEASIBLE_HOURS` 是「这班飞机今天停飞」，再早出门也没用。

**为什么按整条路线判断**：Zara 单独去来得及，Verizon 单独去也来得及；但先 Zara 后 Verizon 时，到 Verizon 已经 19:49，逛完 20:04，过了 20:00 关门。逐店判断会说「都没问题」，其实不行。测试 `combinationConflictIsJudgedOnTheWholeRoute` 就是这个例子。

**代码**：DFS 里关门做不完的路线直接剪掉；最后如果一条完整路线都没有 → `INFEASIBLE_HOURS`；有的话取最好的那条，到出口时间 ≤ 截止就是 `OK`，否则 `LATE`。

**用自己的话说**：为什么 `INFEASIBLE_HOURS` 不显示「晚几分钟」？

---

## 概念 2：无状态重算

**一句话**：服务器不记「你的行程进行到哪了」。重算时，前端把「我现在在哪、现在几点、哪些已经做完」放进请求，服务器当成一次全新的规划。

**比喻**：问路。你每次问路人都说「我现在在 A 点，要去 B」，路人不需要记得你上次问过什么。

**代码**：`TripRequest` 的 `startNode`、`startTime`、`completed`。`remainingNeeds` 会把 `completed` 里的组去掉；顺序约束里提到已完成组的，也自动视为满足。

**好处**（面试重点）：
- 服务器不存会话，任何一台机器都能处理请求，**方便水平扩展**。
- 不用担心「服务器里的行程状态和用户实际位置不一致」。
- 测试简单：给什么输入就得什么输出。

**面试怎么说**：「规划接口是无状态的，重算时客户端把当前位置、当前时间和已完成的组放进请求，服务端没有会话状态，可以水平扩展。」

**用自己的话说**：如果服务器记住行程状态，用户换了一台手机会出什么问题？

---

## 概念 3：Comparator 链（多级排序/平局规则）

**一句话**：先比到出口的时间；一样的话，比换层次数；还一样，比店铺 id 的字母顺序。

**比喻**：考试排名：先比总分，总分一样比数学，再一样比学号。

**代码**：

```java
Comparator.comparingInt((Candidate c) -> c.arriveExit)
          .thenComparingInt(c -> c.floorChanges)
          .thenComparing(c -> c.key);
```

**为什么最后还要按 id 比**：保证同样的输入永远得到同样的结果（确定性）。否则 HashMap 遍历顺序一变，界面上的路线可能来回跳，测试也会偶尔失败。

**为什么换层少优先**：同样时间，少坐一次扶梯更省事，也更不容易走错。

**用自己的话说**：如果没有最后那个按 id 比较，会出什么问题？

---

## 概念 4：两种模式 + 「未知」要说实话

| 模式 | 什么时候 | 排队怎么算 |
|---|---|---|
| `PLAN_AHEAD` | 出门前 | 不看实时上报（到了现场早就过时了），排队按 0 |
| `LIVE` | 人在商场 | 用 30 分钟内最近一条上报；没有就是「未知」 |

**「未知」按 0 算，但要说清楚**：`plan.assumptions()` 里会写「Apple: no recent queue report, assumed 0 min.」，前端显示成「若无需排队，预计剩 8 分钟」。打开「保守估计」（`conservative`）就给每家未知的店加 10 分钟。

**为什么不算中位数**：上报很少时，最近一条比中位数更能反映现场变化。面试时说这是有意的取舍。

**代码里的 record**：`TripRequest`、`Plan`、`PlannedStop` 都是 Java `record`：字段不可变、自动有构造函数和 `equals`。`TripRequest` 的「紧凑构造函数」里把 null 换成空列表、用 `List.copyOf` 防止外面改到里面。不可变对象在多线程下天然安全。

## 自测题

1. `LATE` 和 `INFEASIBLE_HOURS` 的区别？各举一个例子。
2. 重算请求里要带哪三样东西？为什么服务器不存行程？
3. 平局规则有几级？为什么要有最后一级？
4. LIVE 模式下某家店没人上报，怎么算？界面怎么说？
