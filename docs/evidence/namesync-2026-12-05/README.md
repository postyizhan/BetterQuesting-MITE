# name_sync 客户端接线运行时取证（2026-12-05）

对应 `docs/handoff.md` §12.115–§12.116，源码提交 `d235cbf`。

本目录是原始证据，不是整理后的结论。结论与边界写在 handoff，这里只保留可复核的日志与文件。

## 文件

| 文件 | 内容 | sha256（`gzip -dc` 后） |
|---|---|---|
| `namesync-server.log.gz` | Mac 专服 `./gradlew --offline --console=plain runServer` 完整日志 | `0168cf51a30523f6cba2cec88195a94769d131f682e51001507f643c3a90ba58` |
| `namesync-client.log.gz` | Mac 客户端 `runClient --args="--server 127.0.0.1 --port 25565 --username EvidenceClient"` 完整日志，`JAVA_TOOL_OPTIONS=-Dbq.debug.namesync=1` | `74cadd4d15d249984d7fe29cec71d7bd9321c81ba8cebb8f4abd9bcccb9795e9` |
| `NameCache.before.json` | 运行前专服世界 `run/world/betterquesting/NameCache.json`（1 条：Player816） | `a6360c893ff53a6d3ea7c2add1a0b1ec62ae8904ac8ff661babb5cdc739600ad` |
| `NameCache.after.json` | 运行后同一文件（2 条：EvidenceClient + Player816） | `27df06c1cc5d3d0211dc9ffdb9accb7ec405811c2de0889edfb0010afb882513` |

## 关键行

客户端：

```
[05:44:29] [main/INFO] (STDOUT) Setting user: EvidenceClient
[05:44:31] [Minecraft main thread/INFO] (STDOUT) Connecting to 127.0.0.1, 25565
[05:44:32] [Minecraft main thread/INFO] (betterquesting) BetterQuesting namesync: sent login request (everything)
[05:44:32] [Minecraft main thread/INFO] (betterquesting) BetterQuesting namesync: received fragment 0/1 (transferId=1, totalLength=174 bytes)
[05:44:32] [Minecraft main thread/INFO] (betterquesting) BetterQuesting namesync: applied; the client name cache now holds 2 names
```

服务端：

```
[05:43:24] [Server thread/INFO] (STDOUT) Done (0.394s)! For help, type "help" or "?"
[05:43:24] [Server thread/INFO] (betterquesting) Loaded BetterQuesting QuestDatabase.json
[05:43:24] [Server thread/INFO] (betterquesting) Loaded BetterQuesting NameCache.json
[05:44:31] [Server thread/INFO] (STDOUT) EvidenceClient[/127.0.0.1:59042] logged in with entity id 46 at (-140.5, 69.0, 90.5)
[05:44:33] [Server thread/INFO] (STDOUT) EvidenceClient sent a master hash that validated
```

## 来源

- 构建源：本地 `git archive d235cbf` → Mac `~/code/BetterQuesting-MITE`；`NameSyncClientWiring.java` 两端 sha256 均为 `5776ed69b886815017914936c5bd2fb40ed29a2de926a63a12640b13b6eda3b6`。
- 专服：macOS 27.2.1 arm64，arm64 Zulu 17.0.21.1，`run/world` 使用 3 个任务的 `QuestDatabase.json`。
- 客户端：x86_64 Zulu 17.0.20.1，LaunchAgent 在 `session=Aqua` 启动（同 §12.111）。
- 结束后已卸载两个 LaunchAgent，`lsof -iTCP:25565` 无监听。

## 边界

- 只有 1 片回包（2 条名称，174 字节）；多片/乱序/超时仅单测覆盖。
- 没有 GUI 截图：应用后没有 `DatabaseEvent.Update(NAMES)` 等价通知，界面不会自动刷新。
- 客户端启动时不加载 `NameCache.json`（该文件只在服务端 `loadNameCache(MinecraftServer)` 加载），所以客户端缓存是从 0 条开始、应用后 2 条。
- 该轮只覆盖成功路径；未覆盖注册失败、重复注册、改名增量刷新。
