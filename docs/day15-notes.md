# Day 15 学习笔记：Worker 拆成独立进程（12/21）

> 只有 2 个概念，代码改动很小，这正是前面设计的回报。

## 今天做成了什么

`mallpilot-worker` 可以单独启动了。实测：API 用 `MALLPILOT_WORKER_IN_PROCESS=false` 启动后提交一条上报，状态接口一直显示「未知」；启动 Worker 后约 1 秒，它把积压的事件处理掉，状态变成「约 20 分钟」。

```bash
MALLPILOT_WORKER_IN_PROCESS=false ./mvnw -pl mallpilot-api spring-boot:run   # 终端 1
./mvnw -pl mallpilot-worker spring-boot:run                                   # 终端 2
```

| 改动 | 位置 |
|---|---|
| Worker 启动类：引入共享模块、开启定时任务 | `mallpilot-worker/.../MallPilotWorkerApplication.java` |
| Worker 的轮询器（和 API 里那个一模一样） | `mallpilot-worker/.../OutboxPoller.java` |
| API 里的同进程轮询可以用环境变量关掉 | `application.yml` 的 `mallpilot.worker.in-process` |

---

## 概念 1：为什么「拆进程」只改了几行

**一句话**：真正干活的 `OutboxProcessor` 一开始就放在 `mallpilot-common`，API 和 Worker 都只是「调用它的外壳」。

**比喻**：发动机（`OutboxProcessor`）是独立的零件。先装在轿车（API）里用，现在拆下来装到一辆专门的卡车（Worker）上，发动机本身不用改。

**代码**：两个外壳几乎一样：

```java
@Scheduled(fixedDelayString = "${mallpilot.worker.poll-ms:200}")
public void poll() {
    while (processor.processBatch() > 0) { }   // 有积压就一直处理，处理完休息 200ms
}
```

API 那个外壳带 `@ConditionalOnProperty(name = "mallpilot.worker.in-process", havingValue = "true")`：配置为 false 时，Spring 根本不创建它。

**`fixedDelay` 和 `fixedRate` 的区别**（面试题）：`fixedDelay` 是「上一次结束后再等 200ms」，永远不会重叠；`fixedRate` 是「每 200ms 开始一次」，如果一次处理超过 200ms 就可能堆积。

**用自己的话说**：如果当初把处理逻辑直接写在 API 的 Controller 里，今天要改多少东西？

---

## 概念 2：拆出来有什么好处，代价是什么

**好处**：
- **故障隔离**：Worker 崩了，用户照样能上报（数据在 MySQL 里），Worker 重启后自动追平；API 崩了也不影响 Worker 处理已有事件。
- **独立扩容**：上报变多时，多开几个 Worker 就行。`FOR UPDATE SKIP LOCKED` 保证它们不抢同一条事件（Day 8 讲过）。
- **独立部署**：改 Worker 不用重启 API。
- Worker 设置了 `web-application-type: none`，不开 HTTP 端口，更轻。

**代价**：
- 多一个进程要部署和监控。
- 「上报到 Redis 更新」的延迟多了一点（跨进程，靠 200ms 轮询）。

**面试怎么说**：「Worker 先和 API 同进程跑，逻辑在共享模块里；后来拆成独立服务，只换了启动方式。拆分后 Worker 故障不影响上报写入，靠 outbox 积压在重启后追平，还能水平扩展多个实例。」

**用自己的话说**：Worker 停了 10 分钟，这 10 分钟里的上报会丢吗？用户会看到什么？

## 自测题

1. API 里怎么关掉同进程的 Worker？
2. `fixedDelay` 和 `fixedRate` 有什么区别？我们为什么用前者？
3. 开 3 个 Worker 会不会重复处理同一个事件？为什么？
