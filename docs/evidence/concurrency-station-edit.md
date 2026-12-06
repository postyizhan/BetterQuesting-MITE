线程数为提交站 8、任务字段编辑 2、任务线排序 2。每组 20 轮。真实存档 / 真实事务 = 是 / 是。

| 场景 | 轮次 | 通过 | 失败轮次及现象 |
|---|---:|---:|---|
| 同一玩家向同一提交站提交钻石 | 20 | 20 | 无 |
| 两人从同一版本编辑同一任务 | 20 | 20 | 无 |
| 两人从同一版本排序同一任务线 | 20 | 20 | 无 |

## 逐轮证据

四元组顺序为 tests / failures / errors / skipped。提交站列先记两波各自的成功 / 拒绝，再记重载后的任务计数 / 输入槽 / 输出槽。字段编辑列给出首次落盘方与重读后重试成功方。任务线用 UUID 末尾的数字表示五项任务。数据来自最终全量复跑的两个取证测试类 XML。

| 轮次 | 提交站 | 字段编辑 | 任务线排序 | 四元组 |
|---:|---|---|---|---|
| 1 | `1/7` × 2 · `8/2/0` | Alice → Bob | Bob · `[4, 1, 5, 2, 3]` | 3 / 0 / 0 / 0 |
| 2 | `1/7` × 2 · `8/2/0` | Bob → Alice | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 3 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 4 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 5 | `1/7` × 2 · `8/2/0` | Bob → Alice | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 6 | `1/7` × 2 · `8/2/0` | Alice → Bob | Bob · `[4, 1, 5, 2, 3]` | 3 / 0 / 0 / 0 |
| 7 | `1/7` × 2 · `8/2/0` | Bob → Alice | Bob · `[4, 1, 5, 2, 3]` | 3 / 0 / 0 / 0 |
| 8 | `1/7` × 2 · `8/2/0` | Alice → Bob | Bob · `[4, 1, 5, 2, 3]` | 3 / 0 / 0 / 0 |
| 9 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 10 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 11 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 12 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 13 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 14 | `1/7` × 2 · `8/2/0` | Bob → Alice | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 15 | `1/7` × 2 · `8/2/0` | Bob → Alice | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 16 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 17 | `1/7` × 2 · `8/2/0` | Bob → Alice | Bob · `[4, 1, 5, 2, 3]` | 3 / 0 / 0 / 0 |
| 18 | `1/7` × 2 · `8/2/0` | Alice → Bob | Alice · `[3, 5, 2, 1, 4]` | 3 / 0 / 0 / 0 |
| 19 | `1/7` × 2 · `8/2/0` | Bob → Alice | Bob · `[4, 1, 5, 2, 3]` | 3 / 0 / 0 / 0 |
| 20 | `1/7` × 2 · `8/2/0` | Bob → Alice | Bob · `[4, 1, 5, 2, 3]` | 3 / 0 / 0 / 0 |

## 验证范围

- 提交站每轮使用独立的无头 MITE 世界和同一玩家的真实容器。每波 8 个线程同时提交基于同一热栏槽快照的点击请求，各请求都试图移动该槽内的 5 颗钻石。服务器从真实 `MemoryConnection` 处理窗口事务。夹具只在收到负回包后才按原版协议发送确认，让每个排队请求得到服务器回复。逐笔核对事务 ID、回包和权威库存快照。两波各 1 次成功、7 次 `accepted=false`。第一波有 5 颗、任务还需 8 颗，扣除与计数均为 5。第二波再提供 5 颗，任务只需 3 颗，累计扣除和计数均为 8，输入保留 2 颗，输出为 0。再跑一次到期 tick，使用 Anvil 和任务进度生命周期分别写盘与重开，读到同样的槽位及计数。 [SubmitStationConcurrencyEvidenceTest.java](../../src/test/java/com/github/postyizhan/betterquesting/platform/fml/SubmitStationConcurrencyEvidenceTest.java)
- 任务编辑为两名管理员建立独立会话，两人读取同一版本后并发准备编码请求。测试线程仿照 MITE 服务端 tick 逐笔分派。生产处理器使用 `QuestDatabaseLifecycle` 和 `QuestEditTransaction` 将版本与定义一起写入 `QuestDatabase.json`。两个草稿的标题和多行描述均不同。每轮一方收到 `SAVED`，另一方收到 `STALE`。重开存档读到获胜方的两项字段和版本 1。失败方用原会话重读并重试，重开存档得到它的完整草稿与版本 2。排序同样收到一份 `TREE_SAVED` 与一份 `TREE_REJECTED / STALE_REVISION`，重开的版本 1 中五个任务的顺序精确等于胜方提交。 [QuestEditConcurrencyEvidenceTest.java](../../src/test/java/com/github/postyizhan/betterquesting/platform/fml/QuestEditConcurrencyEvidenceTest.java) · [QuestDatabasePersistence.java](../../src/main/java/com/github/postyizhan/betterquesting/storage/QuestDatabasePersistence.java#L168)

并发发生在请求提交端。库存和定义变更由单一服务端线程执行。提交站夹具使用子 JVM 手动装载存档与真实 MITE 类型，覆盖原版窗口事务、TileEntity tick、Anvil 区块和任务进度持久化。联机 TCP、完整 FML 启动和图形客户端未运行。 [platform-probes.md](../platform-probes.md#服务端包处理本就在主线程)

用 `javap -p -c` 核对 Loom named intermediate JAR 中的 `NetServerHandler` 和 `ServerPlayer`。`handleWindowClick` 在同一次调用中先发 `Packet106Transaction(false)`，再通过 `sendContainerAndContentsToPlayer` 发 `Packet104WindowItems`。`handleTransaction` 收到匹配的确认后解除窗口锁定。成功路径由 `ContainerSubmitStation.detectAndSendChanges` 发权威库存。 [ContainerSubmitStation.java](../../src/main/java/com/github/postyizhan/betterquesting/platform/fml/ContainerSubmitStation.java#L88)

## 试跑记录

早期编辑夹具从两个工作线程直接调用只在服务端 tick 运行的处理器，JUnit XML 为 **40 / 13 / 0 / 0**。字段场景第 **6、7、8、12、13、14、15、20** 轮，排序第 **1、6、10、14、16** 轮，败方收到通用 `FAILED`。这些轮次仍只有一份定义写入，日志显示去重器拒绝了乱序传入的时钟值 `monotonic time regressed`。改用实际服务端分派方式后，定向复跑两组各 20 轮均通过。 [QuestEditServerWiring.java](../../src/main/java/com/github/postyizhan/betterquesting/platform/fml/QuestEditServerWiring.java#L28) · [OperationDeduplicator.java](../../src/main/java/com/github/postyizhan/betterquesting/network/operation/OperationDeduplicator.java#L399)

提交站夹具开发的两次试跑均为 **20 / 20 / 0 / 0**。第一次子 JVM 在加载类路径前遇到类加载器类型转换错误，第二次单维度世界错误触发了跨维度时钟广播。两次均在完成提交断言前中止。最终夹具使用 Gradle 工作进程的类路径与不广播的原版时间更新。

## 断言反证

将两处临时变异编译到仓库外，并在离线测试的 classpath 中优先加载。仓库中的生产源码用原始版本做正式验证。反证运行每轮为 **3 / 3 / 0 / 0**，60 个失败均符合注入的现象。

| 临时变异 | 失败轮次 | XML 四元组 | 失败现象 |
|---|---|---|---|
| 提交站每次额外扣 1 颗 | 1–20 | 20 / 20 / 0 / 0 | 第一波后输入槽为 −1 |
| 省略持久事务的版本检查 | 字段编辑及排序各 1–20 | 40 / 40 / 0 / 0 | 同一基础版本的两次提交均成功 |

## 缺陷清单与审核

三组场景没有证实产品缺陷。交付包含取证用例和文档。

指定异源审核未能完成。Claude CLI 烟测返回 `403 Insufficient account balance`，两条配置的 Gemini 路由均返回 `404 model_not_found`，Antigravity CLI 未登录。GLM‑5.4 对公开源码做了只读补审。按补审结果改用逐笔接收负回包再确认，并将编辑处理器的节流参数与生产对齐。提交站快照和确认顺序经字节码核对后，补审复核返回 `PASS`。

## 全量离线测试

`./gradlew --offline test --rerun-tasks --console=plain`。Linux aarch64、Java 17。开工时 450 份 XML 汇总为 **4552 / 0 / 0 / 0**。最终夹具的首次全量为 **4612 / 1 / 0 / 0**。三组取证均通过，既有深层 JSON 测试期望 20000 层解析抛异常，实际返回。上一片 §12.164 已记录同一失败。原命令复跑后，452 份 XML 汇总为 **4612 / 0 / 0 / 0**。 [DatabaseFixtureTest.java](../../src/test/java/com/github/postyizhan/betterquesting/core/storage/json/DatabaseFixtureTest.java#L297)
