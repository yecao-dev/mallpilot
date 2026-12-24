# Day 5 学习笔记：/api/plan 接口、表单、行程面板、预置行程

> 今天把 Day 3-4 的求解器「接上网」：浏览器填表 → `POST /api/plan` → 求解器 → 地图画路线、右边显示每站时间。4 个概念。

## 今天做成了什么

打开页面，右上角点「70 minutes: headphones, then food」，地图上画出 入口 → Apple → Cheesecake → 入口，右边显示每站几点到、几点走，底部绿色「15:02 到出口，若无需排队余 8 分钟」。另外两个预置按钮分别演示「时间不够（黄色，晚 N 分钟）」和「营业时间内无法完成（红色）」。

| 新东西 | 位置 |
|---|---|
| 接口 | `mallpilot-api/.../plan/PlanController.java` |
| 请求/响应格式 | `plan/PlanRequest.java`、`plan/PlanResponse.java` |
| 统一错误处理 | `web/ApiErrors.java` |
| 排队数据的「插座」 | `plan/QueueLookup.java`（接口）、`plan/NoQueueLookup.java`（暂时的空实现） |
| 前端 | `web/src/TripFormPanel.tsx`（表单）、`TripPanel.tsx`（行程面板）、`presets.ts`（预置行程） |
| 测试 | `PlanControllerTest.java`（4 个） |

---

## 概念 1：Controller 和 JSON 自动转换

**一句话**：`@RestController` 里的方法就是一个网址。Spring 自动把请求里的 JSON 变成 Java 对象，再把返回的 Java 对象变回 JSON。

**比喻**：餐厅前台。客人（浏览器）递来一张中文点菜单（JSON），前台翻译成厨房看得懂的单子（Java 对象），菜做好了再翻译回去。翻译员叫 **Jackson**。

**代码**：

```java
@PostMapping("/plan")
public PlanResponse plan(@RequestBody PlanRequest body) { ... }
```

- `@PostMapping("/plan")`：`POST /api/plan` 交给这个方法。
- `@RequestBody`：把请求体 JSON 转成 `PlanRequest`。`"14:00"` 会自动变成 `LocalTime`。
- 返回 `PlanResponse`（一个 record），Jackson 自动转成 JSON。

**为什么要单独的 `PlanRequest`/`PlanResponse`，不直接用 core 里的 `TripRequest`/`Plan`**：接口格式是给外部的「合同」，内部模型可以随便改。分开以后，改求解器内部不会不小心改了接口。比如 LIVE 模式的排队数据**不让客户端传**，服务器自己查，防止有人伪造「这家店不用排队」。

**用自己的话说**：为什么排队时间由服务器自己查，而不是让前端传进来？

---

## 概念 2：统一错误处理（`@RestControllerAdvice`）

**一句话**：所有 Controller 抛出的某类异常，都在一个地方统一转成 HTTP 错误码和说明。

**比喻**：公司的统一客服。各部门出了问题不用各自跟客户解释，都转给客服，用统一格式回复。

**代码**：`ApiErrors.java`

```java
@ExceptionHandler(IllegalArgumentException.class)
ProblemDetail badArgument(IllegalArgumentException e) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
}
```

求解器发现「店铺 S99 不存在」时抛 `IllegalArgumentException`，这里把它变成 **400** 和 `{"detail": "unknown store S99"}`。没有这个的话，用户会看到 500 和一大段报错。

**400 vs 500**（面试常问）：4xx 是「你（调用方）的错」，比如参数不对；5xx 是「我（服务器）的错」，比如数据库挂了。

**用自己的话说**：用户传了一个不存在的店铺 id，应该返回 400 还是 500？为什么？

---

## 概念 3：面向接口编程（`QueueLookup`）

**一句话**：Controller 只依赖一个「能查排队时间」的接口，不关心背后是 Redis、数据库还是假数据。

**比喻**：墙上的插座。台灯只认插座的形状，不管电来自火电还是风电。现在插的是 `NoQueueLookup`（永远返回「未知」），第 2 周换成 Redis 版，Controller 一行都不用改。

**代码**：

```java
public interface QueueLookup { Map<String, QueueEstimate> current(); }

public PlanController(RouteSolver solver, QueueLookup queues) { ... }  // Spring 自动注入实现
```

**测试里的好处**：`PlanControllerTest` 用 `@MockitoBean QueueLookup queues`，然后 `when(queues.current()).thenReturn(Cheesecake 排队 30 分钟)`。不用启动 Redis，就能测「有人上报排队后，路线换成 Nordstrom Grill」。

**面试怎么说**：「Controller 依赖 QueueLookup 接口，实现可替换；测试时用 Mockito 打桩，Web 层测试不依赖 Redis。」

**用自己的话说**：如果 Controller 里直接写 `new RedisQueueLookup()`，测试会遇到什么麻烦？

---

## 概念 4：React 的 state 和 props

**一句话**：state 是组件自己记住的数据，一变页面就自动重画；props 是父组件传给子组件的数据。

**比喻**：state 是你自己的记事本；props 是别人递给你的纸条。

**代码**：`App.tsx`

```tsx
const [form, setForm] = useState<TripForm>(PRESETS[0].form)   // 表单内容
const [plan, setPlan] = useState<PlanResponse | null>(null)   // 求解结果
...
<TripFormPanel form={form} onChange={setForm} ... />   // 把 form 和「改 form 的方法」传给子组件
<TripPanel plan={plan} />
```

点「Plan my trip」→ 调 `postPlan` → `setPlan(结果)` → React 发现 `plan` 变了，自动重画地图和行程面板。我们从不手动改页面上的元素。

**数据只往一个方向流**：数据在 `App` 里，往下传给子组件；子组件想改数据，就调用父组件给的 `onChange`。这样任何时候都只有一份「真数据」。

**用自己的话说**：为什么 `TripFormPanel` 不自己存一份 form，而是从 `App` 拿？

---

## 自测题

1. `@RequestBody` 做了什么？`"14:00"` 是怎么变成 `LocalTime` 的？
2. 400 和 500 的区别？我们哪些情况返回 400？
3. `QueueLookup` 为什么是接口？现在用的是哪个实现？第 2 周换成什么？
4. React 里点按钮后，页面是怎么更新的？
