# AGENTS.md

BetterQuesting 从 Minecraft 1.7.10 Forge 移植到 **1.6.4-MITE + FishModLoader** 的长程工程。目标平台：MC `1.6.4-MITE` / FML `3.4.3` / RustedIronCore `1.5.7` / ManyLib `2.3.1`（必需独立依赖）/ Java 17。

## 先读这些

1. `docs/handoff.md` — 执行状态、踩坑记录、交叉审核协议。**开工前必读**，本文只列规则不讲原因，原因在那里。
2. `plan.md` — 总体移植计划。**在仓库根目录，不在 `docs/` 下**（曾有会话按 `docs/plan.md` 找不到而误判文件不存在）。阶段划分与验收标准以它为权威。
3. `docs/platform-probes.md` — 字节码级平台事实与 blocker。

当前进度：阶段 0–9 后端逻辑已大量落地；当前主线为与上游 `BetterQuesting/`（GTNH 3.10.2）进行完整功能、GUI（含 `api2.client.gui` 与 `bq_themes.json` 8 套主题）、物品/命令/配置、CB4BQ 与 retroEMI-MITE 对齐。Fluid 仍保持不透明占位保留 + 迁移报告。详见 `docs/handoff.md`。

## 设计与兼容边界

- **不写无谓的向后兼容**：本项目只有我们自己一个实现，没有外部旧客户端。协议字段一律定成**必需**（缺失即整包拒绝并记 WARN），不做「可选字段 + 旧客户端忽略 + 超限回退旧格式」这类分支；数据格式只保留一种读法。
- **要保留的两类回退**：① 防丢数据的安全回退（存档损坏走 `.bak`、配置损坏用默认值 + WARN）；② 对外部数据格式的必需能力（上游 `FORMAT 3.1.0` 任务数据导入）。这两类不是兼容设计，删了会出事。
- 判断标准：这个分支是「为了兼容一个不存在的旧实现」，还是「为了数据不丢 / 能读外部数据」？前者删，后者留。

## 不可违背的硬规则

1. **每个批次开工前先核实真实状态**：`git log -1 --format=%s`、`git status --porcelain`，测试数按第 5 条实测。不要相信文档里写的数字，也不要相信上一轮的记忆。本项目出现过上下文腐烂导致的虚构"已完成"叙述（handoff §1）。
2. **任何「上游如此」的断言必须能在 `BetterQuesting/` 里指到行号。** 指不到就是虚构。
3. **任何 MITE / `net.minecraft` API 断言必须来自 javap 打 loom 重映射中间 jar。** 用 `find ~/.gradle/caches/fml-loom/minecraftMaven -name '*.jar' | grep intermediate` 定位，别复制路径（含随构建变化的 hash 段）。原始 `1.6.4-MITE.jar` 是**混淆**的，按名字 grep 零命中**不构成**「该能力不存在」的证据——这个坑踩过两次。
4. **关键修复用反转法验证**：临时把修复改回缺陷状态，跑测试，确认恰好是那几个测试失败，再恢复。**不用 `sed` 改多行 Java**（曾损坏方法体），用 Edit 精确替换；反转后先核实文件真实内容再恢复。反转法只证明「测试锁住了行为」，不证明「行为是对的」——后者靠第 6 条。
5. **测试基线只认 XML**：
   ```sh
   ./gradlew clean test --rerun-tasks --console=plain
   grep -ho 'tests="[0-9]*"\|failures="[0-9]*"\|errors="[0-9]*"\|skipped="[0-9]*"' build/test-results/test/*.xml \
     | awk -F'"' '{s[$1]+=$2} END{for(k in s) printf "%s%s\n", k, s[k]}'
   ```
   不加 `--rerun-tasks` 会读到旧产物。`BUILD SUCCESSFUL` 和退出码都不是证据。
6. **每个批次必须过异源审核：审稿模型必须与写稿模型不同源。** Codex 写的代码用 Claude 或 Gemini 审，Claude 写的代码用 codex 审；同一模型家族自审不算审核（2026-12-02 修正：本文件此前写成「用 codex 审 Codex 写的代码」，属自审漏洞，已改回）。
   ```sh
   codex exec -s read-only --ephemeral -o /tmp/codex-smoke.md "只回复 OK"   # 先烟测通路
   codex exec review --uncommitted --title "<批次名>"
   ```
   codex 必须 `-s read-only`（同一时刻只能有一个写入者）。报告落盘路径要在仓库外（如 `/tmp/`），否则会污染下次 `--uncommitted` 的范围。**退出码非 0 或 `-o` 文件为空 = 审核未发生**，不得记为通过；`Reconnecting...` / `403` / `429` 是渠道故障不是代码干净。审核结论要自己核实后再改，codex 也会虚构行号。
   审核会把内容发到用户配置的第三方 provider。本仓库 `src/`/`docs/`/构建文件按 MIT 公开发布且不含凭据，**属已授权的默认动作**；未打算公开发布的内容（凭据、私有笔记、玩家真实存档）派审核前先问用户。详见 handoff §2「外发数据边界」与提示词模板。
7. **运行时 Gson 只有 2.2.2 的 API 面。** `JsonObject.keySet/size`、`JsonArray.remove/isEmpty`、`JsonParser.parseString` 等一概不存在，用了就是运行时 `NoSuchMethodError`。可用 API 清单在 `docs/platform-probes.md`。
8. **领域层禁止 fastutil / Trove**，它们不在运行时 classpath 上。**编译绿 ≠ 运行时可用**：新增任何依赖前先核实其类在真实运行时存在（本项目已因此踩过一次 `NoClassDefFoundError`）。
9. **custom payload 可用载荷上限是 32766**，不是 32767（收发侧比较符不对称，恰好 32767 会静默丢整个包体）。接收侧必须先判 `data == null`。
10. **领域层不得用 `ResourceLocation` 作逻辑 ID**（构造器会登记进资源校验队列，单人模式 HUD 持续刷红字），统一用 `api/util/ResourceKey`。
11. **MITE NBT 差异统一走 `api/util/NbtCompat`**，不要每处重写兼容代码。数值窄化按源 tag 类型分支，见 handoff §5.3。
12. **服务端包处理本来就在主线程**，不要建「跳回主线程」的队列（MITE 是 tick 排空读包队列的旧模型）。但后台线程只能做文件 I/O 或不可变数据编码；世界、库存、玩家、数据库修改必须在服务端主线程。
13. **客户端提供的完成状态、UUID、奖励数量、权限结果一律不可信。**
14. **有意偏离上游的地方不要"顺手改回去"**，每处都有原因和测试锁定，清单在 handoff §6。特别是 `NbtJsonCodec.fallbackTagId` 不复刻上游数组扫描是**正确的**（上游那段是死代码），曾被误判为缺陷并改错过一次。
15. **推迟的接口成员是直接删签名并标注阶段，不是留返回假值的占位实现。** 尤其 `IQuestSettings.canUserEdit` 尚不存在，网络层和 GUI 层不得假设权限检查已就位。

## 构建

```sh
./gradlew clean build --console=plain     # 完整构建
./gradlew clean test --rerun-tasks        # 测试（取基线用这个）
```

Gradle 默认吞掉测试 stdout；javac 的中文警告在 Git Bash 里显示为乱码（GBK/UTF-8 错配），是编码问题不是构建错误。

## 仓库约定

- 提交信息 `type: 中文描述`（英文半角冒号 + 一个空格），常用 type：`feat` `fix` `test` `docs` `chore`。**不加 AI 署名。**
- 不提交（已在 `.gitignore`）：`BetterQuesting/`、`ManyLib/`（本地独立参考仓库）、`retroEMI-MITE-master/`、`FishModLoader/`、`logs/`、`.pi-subagents/`。
- 完成新批次后**回头更新 `docs/handoff.md`**，包括基线数字。该文档曾一次性落后 23 个提交、漏掉整个阶段 4。

## 不要提前动

Fluid 语义解析（保持不透明保留 + placeholder + 迁移报告）、HQM 导入器、GTNH 专属可选依赖（`VendingMachine` / `CraftPresence` / `DuraDisplay` / `GTNHLib`）。
