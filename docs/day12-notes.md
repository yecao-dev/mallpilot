# Day 12 学习笔记：Claude 一句话解析（tool use）

> 投 Agent 岗时面试官最爱问这一块。核心只有一句话：**模型只负责「听懂」，算路线、算时间全部交给代码**。4 个概念。

## 今天做成了什么

右边「Plan a trip」多了一个「One sentence」标签。输入「Try headphones first, then eat. I need to leave by 3:10pm.」→ 后端调 Claude → 得到「电子产品、吃饭，先后顺序，15:10 前走」→ 代码自己挑候选店 → 求解器出路线。

**还没在真 API 上跑过**：这里没有 API key。没配 key 时接口返回 503「Sentence parsing is not configured. Use the form」，表单照常用。你回来后这样跑评测：

```bash
export ANTHROPIC_API_KEY=...          # 或者 ant auth login 之后再设置
./mvnw -pl mallpilot-api test -Dtest=ClaudeParserEvalTest
ANTHROPIC_API_KEY=... ./mvnw -pl mallpilot-api spring-boot:run   # 页面上就能用一句话
```

| 新东西 | 位置 |
|---|---|
| 调 Claude、定义两个工具、出错重试一次 | `api/parse/ClaudeTripParser.java` |
| 校验、限流、挑候选店 | `api/parse/ParseService.java` |
| 有 key 才创建解析器 | `api/config/ClaudeConfig.java` |
| 接口 `POST /api/parse` | `api/parse/ParseController.java` |
| 单元测试（假模型） | `ParseServiceTest.java`（7 个） |
| 真 API 评测（有 key 才跑） | `ClaudeParserEvalTest.java`（5 条） |
| 前端 | `web/src/SentenceInput.tsx` |

---

## 概念 1：Tool use（让模型「填表」而不是「写作文」）

**一句话**：我们给模型两个「工具」（其实就是两张表格的格式说明），让它必须选一张填，不能自由发挥写一段话。

**比喻**：去银行办事，柜员不让你口述，而是递给你一张表：「业务类型（勾选）、金额、日期」。填出来的东西格式固定，后台程序直接能处理。

**两个工具**：
- `submit_trip_request`：`needs`（类别 + 可选停留分钟）、`order`（先后顺序）、`deadline`（HH:mm）。
- `ask_follow_up`：只有一个 `question`。缺离开时间时用它反问。

`category` 在 schema 里是 `enum`（只能从商场现有类别里选），模型就很难编出「汉堡店」这种不存在的类别。

**为什么用 `tool_choice: auto` 而不是强制**：设计文档原来写 `any`（强制二选一）。但查了最新文档，较新的模型（Opus 5.5、Sonnet 5.5 等）不再接受强制 `any`，会直接报 400。所以改成 `auto` + system prompt 里明确要求「必须调用其中一个工具」；万一模型只回了一段文字，就返回 UNSUPPORTED，提示用表单。换模型不会坏。

**面试怎么说**：「我用 Claude 的 tool use 把自然语言转成结构化参数：定义 submit_trip_request 和 ask_follow_up 两个工具，类别用 enum 限定。模型只做解析，选店和算时间由确定性代码完成，所以模型不会编出不存在的店或算错时间。」

**用自己的话说**：为什么不让模型直接说「你应该先去 Apple 再去 Cheesecake」？

---

## 概念 2：后端校验 + 把错误还给模型重试一次

**一句话**：模型的输出**不可信**，跟用户输入一样要校验。不合格就把错误原因作为 `tool_result`（`is_error: true`）发回去，让它改一次；还不行就放弃。

**比喻**：交表给柜员，柜员说「日期填错了，这里要写 24 小时制」，让你改一次。

**校验规则**（`ParseService.validate`）：类别必须存在、不能重复、最多 4 个；停留 1-180 分钟；顺序里提到的组必须在需求里；截止时间是合法 HH:mm 且晚于现在。

**测试**：`inventedCategoryIsSentBackAndTheSecondTryIsAccepted`：假模型第一次给「burgers」，被拒（错误信息里有「unknown category burgers」），第二次给「food」，通过。

**面试怎么说**：「模型输出当作不可信输入做服务端校验，失败时把错误作为 is_error 的 tool_result 回传，让模型自我修正一次，再失败就降级到表单。」

**用自己的话说**：为什么只重试一次，不重试到成功为止？

---

## 概念 3：成本控制和「没有 key 也能演示」

- **Key 只在后端**：读环境变量 `ANTHROPIC_API_KEY`，前端拿不到。
- **限流**：每个 IP 每天 5 次（`rl:parse:{ip}:{日期}`），全站每天 200 次（`cost:parse:{日期}`），超了返回 429，页面提示用表单。
- **便宜模型**：默认 `claude-haiku-5-5`（设计文档定的「先用最便宜的跑评测」），用环境变量 `MALLPILOT_CLAUDE_MODEL` 可以换。`effort` 设成 low：这个任务很简单，不需要深度思考。
- **没 key 时**：`ClaudeConfig` 用 `@ConditionalOnExpression` 判断 key 是否为空，空就不创建 `TripParser` bean；`ParseService` 用 `ObjectProvider.getIfAvailable()` 拿不到就返回 503。面试官点开链接时不用 key 也能完整体验（表单 + 预置行程 + 演示控制台）。

**用自己的话说**：如果把 API key 写在前端代码里，会发生什么？

---

## 概念 4：评测（eval）只断言结构，不断言措辞

`ClaudeParserEvalTest` 用设计文档第 8 节的句子调用真 API，断言「类别列表、顺序、截止时间」，不断言模型说了什么话。只有设置了 `ANTHROPIC_API_KEY` 才跑（`@EnabledIfEnvironmentVariable`），因为要花钱，平时 `./mvnw test` 会自动跳过。

每次改 prompt 后跑一遍，把通过率写进 README，简历里就有了一个真实数字。

**面试怎么说**：「我为解析写了评测集，每次改 prompt 回归一次，断言结构化输出而不是文本，通过率记在 README。」

## 自测题

1. 模型负责什么、代码负责什么？为什么这样分？
2. 为什么用 `auto` 而不是强制 tool_choice？
3. 模型给了不存在的类别，系统怎么处理？
4. 没有 API key 时，用户还能用什么？
5. 评测为什么断言结构而不是措辞？
