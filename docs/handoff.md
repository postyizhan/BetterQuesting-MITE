# 交接文档

本文写给接手本项目的下一个会话。目标是让你在不重读全部上游源码的前提下，知道现在到哪了、哪些结论已经被字节码证实、哪些坑已经踩过。

**最近进展（2026-12-26，与上游 BetterQuesting GTNH 3.10.2 完整对齐主线）**：
- **M0**（`e7fe1c4`、`113dfe3`）：仓库清理、`.gitignore` 锚定、升级 `FishModLoader 3.4.3` + `RustedIronCore 1.5.7`。
- **M1（`api2.client.gui` 核心框架 + 美术资源 + 8 套主题）** 已全部完成：
  - Batch 1（`203adc9`、`87dfa2f`）：复制 `betterquesting` / `bq_standard` / `questbook` / `cb4bq` 4 域上游贴图/音效/语言/8 套 `bq_themes.json` 主题，移植 `BigItemStack`、`GuiJsonHelper`、`TextFormattingUtils`、`QuestTranslation`、`MiteResourceLocations`、`RenderUtils`、几何/颜色/线条/贴图/10 工厂与 `client.themes.ThemeRegistry`。
  - Batch 2（`fe2a64e`，`4885 / 0 / 0 / 3`）：移植 `BQ_Settings`、`GuiScreenCanvas`、`GuiContainerCanvas`、`GuiScreenTransitionMixin`、事件/上下文/面板/进度条/富文本/滚动搜索/控件/全部 8 个弹窗。
  - Batch 3（`ac2a7e8`，`4896 / 0 / 0 / 3`）：移植 `PropertyTypeItemStack`、`QuestViewContext`/`ClientQuestViewBridge`、`PanelButtonQuest`、`CanvasQuestLine`（Tessellator 批处理、无 1.7.10 FBO）、`CanvasQuestDatabase`/`Search`/`Bookmarks`/`ItemDatabase`/`EntityDatabase`/`FileDirectory`、`PanelEntityPreview`/`PanelPlayerPortrait`、`TextEditorAction*`、`HelpRegistry`。
- **M2（Tier 1 玩家核心 GUI、通知横幅与 Stage 5 旧版玩家界面切换清理）** 已全部完成：
  - Batch 1（`6e10a21`，`4901 / 0 / 0 / 3`）：移植 `INeedsRefresh`、`ClientSettingsStorage`（Gson 2.2.2 + `AtomicFileStorage`）、`NoticeConfig` + `betterquesting:notification` S2C 通道 + ManyLib `RenderEventHandler` 版 `QuestNotification` 经典横幅、`betterquesting:quest_action` C2S 通道（`DETECT` 含 `QuestPollingBridge.pollNow` + `CLAIM_ALL` 复用共享限流器与服务端活性校验）、`BQSTextures`、`ItemSpecResolver`、`ClientQuestPanelRegistry`、全部 12 个任务面板与 7 个奖励面板。
  - Batch 2（`7d8a11d`，`4904 / 0 / 0 / 3`）：移植 `ClientGuiRefresh`、`QuestBookProgress`、扩展 `QuestViewContext`/`ClientQuestViewBridge`（权威 `QuestClaimSession` 与 `questCompletion`、书签持久化返回值、`HomeSplash` 多人同步），移植全部 8 个 Tier 1 界面（`GuiHome`、`GuiQuestLines`、`GuiQuest`、`GuiQuestSearch`、`GuiBookmarks`、`GuiThemes`、`GuiQuestHelp`、`GuiNotificationSettings`）并接入 `WorldLoadHandler` 跨世界状态清理。
  - Batch 3（`4513 / 0 / 0 / 3`，443 份 JUnit XML）：将 `QuestListScreenOpener` 切换至新版 `GuiHome`/`GuiQuestLines`（严格对齐上游 `EventHandler.java:108-122`：`useBookmark` 复用书签并清空 `previousScreen`、`useBookmark && skipHome` 打开包裹 `HOME` 的 `GuiQuestLines`、否则打开 `PresetGUIs.HOME`）；清理被替换的 45 个 Stage 5 扁平任务书主源码及 35 个旧版测试文件，解耦并保留 `PartyPanel`/`MitePartyScreen`/`GuiSubmitStation`（M3 替换）及 `network/quest/*`/`QuestEdit*Wiring`（M4 复用）；更新 `QuestListScreenWiringTest` 与 `LangKeyAudit`。注：`src/guiEvidence/`（仅 `-PbqEvidenceRun` 启用）仍引用旧 Stage 5 类，待后续按新版 `api2`/`gui2` 重写。
- **M3（Tier 2 队伍、提交站、战利品箱物品、额外生命三形态、指南书、创造栏、完整命令集与 ManyLib 统一配置）** 已全部完成：
  - Batch 1（`deb4f1b`，`4398 / 0 / 0 / 3`，428 份 JUnit XML）：移植 `betterquesting:party_action` 通道与服务端限流/权限/邀请门控、解耦 `PartySyncClientWiring`/`InviteSyncClientWiring`、支持 `MEMBER_LIVES`（`LifeDatabase.peekLives`），落地新版 `GuiPartyCreate`/`GuiPartyManage`/`GuiPartyInvite` 与邀请横幅；清理最后 58 个 Stage 5 残留文件（32 主源码 + 5 资源 + 21 测试）。
  - Batch 2（`76df62d`，`4394 / 0 / 0 / 3`，428 份 JUnit XML）：新增 `CreativeTabQuesting`、`ItemGuideBook`、`MiteExtraLifeItem` 三形态（full/half/quarter + 6 条转换配方），移除非上游 `LootChestBlock` 栈（6 主源码 + 2 测试 + 2 Mixin），移植 `ItemLootChest` + `bq_standard:loot_claim` + `GuiLootChest` 与 `MiteItemLookup.LEGACY_ALIASES`；升级 `TileSubmitStation`/`ContainerSubmitStation`/`SubmitStationWindow` 与新版 `GuiSubmitStation`（`GuiContainerCanvas`）。
  - Batch 3（`31877ae`，`4407 / 0 / 0 / 3`，431 份 JUnit XML）：移植 `ServerConfigStorage`（`config/betterquesting-server.json`，Gson 2.2.2 + `AtomicFileStorage`）、`QuestDefaultsIo`（严格路径校验 + 先校验 NBT 类型再暂存切换 + 导出 `template.lang` 转义 `%`）、完整命令集（`/bq_admin` 13 子命令、`/bq_user` 4 子命令、`/bq_copyquests`、`/bqs_loot`、`/bq_client show <uuid>` + `ClientCommandChatMixin`）以及 ManyLib `SimpleConfigs` 三页签统一配置（`general`/`notifications`/`hotkey`），补全 29 个新配置项 EN/ZH 译文并通过独立只读子代理交叉审核修复 P0–P3 全部问题（含 `loadStartup()` 避免 ManyLib 过期 JSON 覆盖 `ClientSettingsStorage`、`reset`/`delete` 禁无参清库、移除 `/bq_admin` 中 `QuestEditors.txt` 越权、`/bq_user recover` 在健康存档下拒领并持久化、移除 `/bqs_loot` 的 `unrestrictAdminCommands` 绕过、`options.on/off` 本地化、`handleLives` 空安全、`migrateprogress` 如实提示不支持、结构变更调用 `QuestSyncServerWiring.sendAll` 与 `CommonBootstrap.refreshLootCatalog`）。
  - 启动崩溃修复（本提交，`4409 / 0 / 0 / 3`，432 份 JUnit XML）：实机 `runClient` 暴露 MITE 1.6.4 类初始化环陷阱——入口点直接调用继承 `net.minecraft.Item` 的类（`ItemGuideBook` / `ItemLootChest`）的静态方法会提前触发 `Item.<clinit>` -> `ItemShovel` -> `Block.<clinit>` -> `StatList` -> `AchievementList` -> `ItemStack(null)` NPE。已将两者的注册与客户端回调迁至非 `Item` 宿主类 `MiteStandardItems`，并新增 `EntrypointInitOrderTest` 字节码回归锁；独立只读审核无 P0/P1。
- **M4（Tier 3 核心编辑器）** 已全部完成：
  - Batch 1（`0f05de4`，`4417 / 0 / 0 / 3`）：编辑器网络协议与服务端/客户端接线（`betterquesting:edq` / `betterquesting:edc` 等分片传输、服务端权限校验与增量同步）。
  - Batch 2（`7595e5e`，`4433 / 0 / 0 / 3`）：移植可视化任务设计器 `GuiDesigner`、`PanelToolController` 与全部 12 个工具箱工具（`ToolboxTabMain` / `ToolboxRegistry`）。
  - Batch 3（`4447 / 0 / 0 / 3`，436 份 JUnit XML）：移植 `TextEditorSyntaxHighlighter`、`GuiTextEditor`（注册 `PresetGUIs.EDIT_TEXT`）、`GuiQuestLinesEditor`（修复上游 `btnVis` 未即时 `editChapter` 与 `btnDesign` 重叠缺陷）、`GuiQuestLineAddRemove`、`GuiQuestEditor`、`GuiPrerequisiteEditor`、`GuiTaskEditor`、`GuiRewardEditor`、`GuiQuestNotificationSettings`（并补齐 `NoticeConfig.fromQuest` 的 `COMPLETION_PARTICLE`/`COMPLETION_ANIMATION`/`PARTICLE_COUNT` 与 `QuestNotification.previewNotice`/`wouldShow`），接入 `GuiHome` / `GuiQuestLines` / `GuiQuest` Tier 1 `canUserEdit()` 入口。经独立只读子代理交叉审核修复全部 P1–P3 问题（`GuiQuestLinesEditor` 子界面返回防旧快照覆盖及未选中时禁用输入框/按钮，`EditorQuestServerWiring` 删除孤儿任务引用时标记 `chaptersChanged` 并保存广播，清除 `CONFETTI_ICON`/`ICON` 时走 `removeProperty`，`GuiTextEditor` 确认放弃关闭跳过回调，`GuiPrerequisiteEditor` 禁止自前置，`GuiTaskEditor`/`GuiRewardEditor`/`GuiPrerequisiteEditor` 在 `initPanel()` 刷新任务引用）。
- **M5（Tier 4 高级编辑器、选择器、导入器与 `bq_standard` 专用编辑器）** 已全部完成：
  - Batch 1（`4ab6ab4`，`4457 / 0 / 0 / 3`，437 份 JUnit XML）：`PopMessage` 对比度修复、`GuiNbtEditor`、`PanelScrollingNBT`（同质 `NBTTagList` 元素类型锁定）、`GuiNbtAdd`、`GuiNbtType`、`GuiItemSelection`（打开时拷贝 + `stackSize >= 1` + 通配符 `32767`）、`GuiEntitySelection`，并注册 `PresetGUIs.EDIT_NBT` / `EDIT_ITEM` / `EDIT_ENTITY`。
  - Batch 2（`fc0347b`，`4464 / 0 / 0 / 3`，438 份 JUnit XML）：`GuiFileBrowser`、`ImporterRegistry`、`NativeJsonImporter`（防符号链接逃逸、支持 `FORMAT 3.1.0` 与旧整型 ID、不含 HQM）、`GuiImporters`、`betterquesting:imp` 分片同步通道（缓冲前权限校验、导入挂载 `DirtyPlayerSink`、全量线格式预检），并注册 `PresetGUIs.FILE_EXPLORE`。
  - Batch 3（本提交，`4474 / 0 / 0 / 3`，439 份 JUnit XML）：移植 `GuiEditTaskHunt`、`GuiEditTaskMeeting`、`GuiEditTaskScoreboard` 并注册至 `ClientQuestEditorRegistry`；新增 `betterquesting:edl` 分片战利品编辑通道（不触碰 `LootSyncServerWiring` 既有 ASM 调用边）；移植 `GuiEditLootGroup`、`GuiEditLootEntry`；通过 `MiteStandardItems` 接入 `ItemLootChest` 子类型 `102` 客户端 OP/单人房主门控回调。经独立只读子代理交叉审核修复全部 P1–P3 问题（`ItemLootChest` 102 客户端非 OP 拦截与服务端对齐 `EditorLootServerWiring.isAuthorized`、`GuiEditLootGroup`/`GuiEditLootEntry` 在 `initPanel()` 重解析数据库引用、`RequestSync` 登录令牌门控、新建组/条目后立即刷新权重百分比）。
- **M6（生态对齐：CB4BQ 4 个物理红石方块 + `retroEMI-MITE` 可选插件）** 已全部完成：
  - Batch 1（`d426544`，`4486 / 0 / 0 / 3`，440 份 JUnit XML）：移植 `BlockDLB`、`BlockDSB`、`BlockHSB`、`BlockREB`（共享 `BlockCb4BqBase` 与 `Cb4BqActions`，实现红石上升沿触发、OP/命令方块开关门控与可写生命周期守卫）；按安全策略设为创造/管理员专属、不可破坏且无掉落、无生存合成配方，防止非 OP 玩家制作或恶意触发。
  - Batch 2（本提交，`4494 / 0 / 0 / 3`，441 份 JUnit XML）：以严格可选 `compileOnly`（`transitive = false`）接入 `retroEMI-MITE` `1.1.27`（避免将 EMI 运行时 `Gson 2.10.1` / `FastUtil` 泄漏进编译classpath），`fml.mod.json` 仅注册 `"emi"` 入口与 `"suggests"`（不入 `"depends"`）；新增纯数据 `QuestEmiRecipeData`（防剧透、基于 `QuestDatabase.copyForDefinitionEdit()` 同步快照、4×4 / 16 槽位上限）、零 EMI 依赖懒加载桥 `EmiCompat`/`EmiLookupBridge`（缺 EMI 无崩溃）、`BqEmiPlugin` 与 `compat/emi/client/EmiQuestRecipe`（居中下划线可点击标题、独立 `setDirectPreviousScreen` 不污染 `GuiHome.bookmark` 链路、标题 `startY` 钳位与 GL 颜色复位）；`PanelItemSlot` 支持 `R`/`U` 查询并经交叉审核补齐 `IVolatileScreen`/聚焦文本框/修饰键/150ms 过期悬停守卫；补全 EN/ZH `emi.category.betterquesting.quests` 与 `bq_standard.nei.*` 译文。
- **客户端实体 NBT UUID 崩溃修复**（`4497 / 0 / 0 / 3`，441 份 JUnit XML）：新增 Mixin 访问器 `EntityUniqueIdAccessor` 并注册至 `betterquesting.mixins.json`；加固 `NbtEditorHelpers.entityToNbt` / `nbtToEntity` / `copyWithoutEntityUuid`（客户端 `entityUniqueID == null` 时临时赋值并在 `finally` 中恢复 `null` 与剥离 `UUIDMost`/`UUIDLeast`，读入预览或创建客户端实体时剥离 UUID 标签且统一传递拷贝），并将 `GuiEditTaskHunt`、`GuiEditTaskMeeting` 与 `PanelTaskHunt`（含 `PanelTaskMeeting` / `PanelTaskInteractEntity` 预览复用）统一迁至安全助手，补全回归测试并通过交叉审核。
- **任务界面卡片空白与任务检测/编辑模式对齐修复**（本提交，`4507 / 0 / 0 / 3`，443 份 JUnit XML）：修复 `GuiQuest.refreshTaskPanel()` 任务卡片在 `card.initPanel()` 清空前添加子面板导致的空白卡片，修复 `refreshRewardPanel()` 以 `CanvasEmpty` 包装避免 `scrollBounds` 双计 `yOffset` 与 `(0,0)` 裁剪，并对齐 `updateButtons()` 在 `EDIT_MODE` / `LOCKED_PROGRESS` / 已领可重复任务下的 `btnDetect` 启用规则；对齐创造模式与 `EDIT_MODE` 任务推进/检测语义（`Actor.canProgress()` 放开创造模式、`QuestActionServerWiring` 与 `MiteQuestEvents.detectQuests`/`beforeCraftPickup` 移除 `EDIT_MODE`/创造提前返回、`QuestEventBridge` 支持 `ignoreLock` 手动检测与 `onManualDetectCompleteCheck` 完成锁定 0 任务/预满足任务，且严格将 `allowCompleteAlreadySatisfied` 限定于 `advanced` 任务以免误重完无关已领 `LOCKED_PROGRESS` 任务）；新增 `MiteInventoryListener`（对齐上游 `PlayerContainerListener.java:16-62`，槽位 `9..44` 过滤、容器更换重挂、去重排空），非消耗快照检测改走同步 `shareImmediate`（配合 `hasEligibleDetectTask` 前置守卫，避免 32 任务 tick 预算溢出至 `pending` 并饿死 `autoConsume`）；经 `javap` 核实 `SlotCrafting.canPlayerCraftItem` 与 `ContainerPlayer.transferStackInSlot` 字节码后补齐 shift-click 全额消耗合成兜底（`resolveCraftStack` + `canPlayerCraftDrainedResult` + `captureCraftStack`）。新增 `GuiQuestLayoutTest` 与 `PassiveInventoryAndEditModeTest`，交叉审核发现的 P0/P1/P2 全部清零。
- **命令奖励默认策略与 `viaPlayer` 执行支持**（本提交，`4509 / 0 / 0 / 3`，443 份 JUnit XML）：`MiteRewardCommands` 未配置 `bq.reward.commandAllowlist`（含空白/`null`）时默认放行安全命令，保留小写动词、`[\p{Cc}\p{Zl}\p{Zp};|&]` 防注入与 `BLOCKED` 危险命令黑名单校验，显式配置时恢复前缀白名单且全无效/黑名单项 fail-closed，`editorAllowlist()` 始终返回有效策略谓词；`MiteRewardClaimTarget` 对齐上游 `RewardCommand.java:63-79` 与 `AdminExecute.java:12-48` 补齐 `viaPlayer` / `AdminExecuteSender` 提权代理支持；经 `javap` 核实 MITE `CommandHandler.executeCommand` 字节码（非选择器分支正常递增返回值、`CommandServerSay` 返回 `1`），同时确认非开发模式（`!Minecraft.inDevMode()`）仍硬编码拦截 `CommandTime`/`CommandGameMode`/`CommandDifficulty`/`CommandDefaultGameMode`/`CommandToggleDownfall`/`CommandWeather`/`CommandXP`/`CommandEffect`/`CommandEnchant`/`CommandGameRule`/`CommandClearInventory`/`CommandGive` 共 12 个指令（含 `give`/`xp`/`effect`，与 `ICommandSender` 权限无关）。更新/新增 `RewardClaimServerWiringTest` 回归锁，独立只读审核 PASS（0 P0 / 0 P1 / 0 P2）。
- **额外生命物品 MITE 合成难度修复**（本提交，`4510 / 0 / 0 / 3`，444 份 JUnit XML）：在 `MiteExtraLifeItem.Heart(int id)` 构造器中设置 `setCraftingDifficultyAsComponent(25.0F)` 与 `setLowestCraftingDifficultyToProduce(25.0F)`，消除 6 条循环转换配方引发的 19 条 MITE 启动配方报错（核实 `QuestBookItem`/`ItemGuideBook`/`ItemLootChest` 均未作为配方原料引用，无需改动）；新增 ASM 字节码回归锁 `MiteExtraLifeItemBytecodeTest`（直接读取 `.class` 资源避免触发 `Item.<clinit> -> Block.<clinit>`）。独立只读审核 PASS（已对照 MITE `Item`、`RecipeHelper`、`CraftingManager` 与 `RustedIronCore` `CraftingManagerMixin` 核实）。
- **本地 `runClient` 可选 EMI 运行时依赖配置**（本提交，`4510 / 0 / 0 / 3`，444 份 JUnit XML）：在 `build.gradle` 保留 `compileOnly("com.github.MinecraftIsTooEasy:EMI:1.1.27") { transitive = false }` 不变，新增默认启用、可经 `-PwithEmi=false` 关闭的 `localRuntime` 依赖（`EMI:1.1.27` + `FastUtil:8.5.12`，严格隔离于 `compileClasspath`/`testCompileClasspath`/`testRuntimeClasspath`/`publishing`），并移除 `run/mods/EMI-1.1.27+1.6.4-MITE+fish.jar` 重复副本。刻意省略会被 `gson:2.2.2` 遮蔽的 `Gson:2.10.1`（字节码扫描确认 EMI 仅无关的 `RunegateCalculatorScreen` 持久化调用 `JsonArray.add(String)`，符合运行时 Gson 2.2.2 约定）。`runClient` 实机启动至主菜单加载 9 个模组、`extra_life` 配方告警清零且无 `NoClassDefFoundError`/`NoSuchMethodError`；记录 EMI 自身捕获的 `EmiConfig.loadConfig` NPE（相对路径 `config` 的 `getParent()` 为 `null`）。独立只读交叉审核无 P0/P1，仅清理冗余 `Gson:2.10.1`。
- **手动确认任务（`TaskCheckbox`）编辑/重复/锁定点击与编辑器提示修复**（`4514 / 0 / 0 / 3`，444 份 JUnit XML）：`StandardChannelServerWiring` 新增 `BooleanSupplier editMode`（`PRODUCTION` 读取 `QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE)`，保留 5 参测试构造器默认 `() -> false`），更新 `canClick` 对齐 `EDIT_MODE`（任意未完成 `TaskCheckbox` 可点，匹配上游 `NetTaskCheckbox.java:60-77`）、`LOCKED_PROGRESS` 与未领取可重复任务（`!quest.isComplete(player) || quest.canSubmit(player)`）；`QuestEventBridge.onTaskChanged` 新增 `ignoreLock` 重载并在 `finish` 中加入 `alreadyFinalized` 守卫（保留 `isPartyRewardExcluded` 与 `GLOBAL` 语义），防止 `EDIT_MODE` 勾选已领取/不可重复已完成任务时重置 `claimed` 为 `false`，同时复用局部 `completionInfo == null`；`PanelTaskCheckbox` 按钮启用态与服务端规则对齐（`ClientQuestViewBridge` 沿用 `QuestViewContext.isUnlocked`）；`RewardClaimServerWiring.receive` 在单笔领取返回 `CLAIMED`/`ALREADY_CLAIMED` 后补调 `QuestSyncServerWiring.sendProgress(player, Set.of(res.questId()))`，确保远程客户端即时同步 `claimed == true`；`GuiTaskEditor` 对 `TaskCheckbox` 点击拦截并弹出 `bq_standard.msg.checkbox_no_config` 提示（替代空 `GuiNbtEditor`），补齐 `en_US`/`zh_CN` 语言键。新增 `StandardChannelServerWiringTest` 3 项回归用例与 `GuiQuestLayoutTest` 按钮启用矩阵用例；独立只读交叉审核 PASS（0 P0 / 0 P1，P2 与两处 P3 已全数收口）。注：本次全量验证时用户 `runclient` 进程占用 `build/tmp/.cache/expanded/expanded.lock`，`clean` 清空其余全部目录后改跑 `build --rerun-tasks --console=plain`（8 任务全量执行）未终止用户客户端。
- **Batch 1 P0 缺陷修复（命令奖励、任务删除重启阻塞、编辑器误退与槽位提示空指针）**（本提交，`4520 / 0 / 0 / 3`，445 份 JUnit XML）：`MiteRewardClaimTarget` 新增包级 `dispatchCommand` 直接查表 `ICommandManager.getCommands()` 并按目标玩家逐个 `try/catch`（绕开 MITE `CommandHandler.executeCommand` 在非玩家 `TileEntityCommandBlock` 下无判空调用 `ServerPlayer.isZevimrgvInTournament()` 的 NPE，并校验 `canCommandSenderUseCommand` 与 `PlayerSelector` 展开），`AdminExecuteSender` 权限封顶 `level <= 2` 防提权至 3–4，`MiteRewardCommands.BLOCKED` 扩充 `bq_copyquests`、`bqs_loot`、`setidletimeout`、`clear`、`gamemode`、`spreadplayers`、`gamerule`、`bq_cb`、`bq_user`、`bq_skip`；`TaskStorage`/`QuestInstance` 的 `getUsersWithProgressData` 补齐任务部分进度（`TaskBase`/`TaskProgressableBase`/`TaskOptionalRetrieval`/`TaskPlaceholder`），`QuestDatabase` 在 `removeLocked`/`retireAllAndClear`/`replaceDefinitions`（用 `super.entrySet()` 与 `retiredQuestIds.removeIf(super::containsKey)` 保留 `QuestTooltipTest` 扫描计数并避免恢复已退役 ID 时污染 `miteRetiredQuests`）及新增 `replaceDefinitionsAndMarkDirty`（供 `QuestDefaultsIo.load` 使用，保持 `QuestEditTransaction` 先落盘后标脏与回滚语义）中退役被删 ID 并标脏受影响玩家，`BqAdminCommand.handleDelete("all")` 改走 `retireAllAndClear()`；`GuiScreenCanvas`/`GuiContainerCanvas` 补齐 `IVolatileScreen`、活跃弹窗与退格键拦截（`canNavigateBack()` 默认 `!isVolatileScreen()`，`navigateBack()` 与退格改走 `openScreen(parent)`，热键关闭置 `used = true`）；`PanelItemSlot.getTooltip` 补齐 `baseStack`/`mc`/`thePlayer`/`gameSettings` 空值与 `NullPointerException` 守卫。新增 `GuiScreenCanvasAndSlotSafetyTest` 并扩展 `RewardClaimServerWiringTest`/`QuestDatabaseTest`；独立交叉审核发现的 1 P1 + 2 P2 + 3 P3 已全部收口，全量 `clean build --rerun-tasks --console=plain`（9 任务）通过。
- **Batch 2 P1 缺陷修复（EMI 通配符与并发快照、`NbtCompat` 漏网、恢复命令与编辑器回滚）**（本提交，`4536 / 0 / 0 / 3`，448 份 JUnit XML）：`ItemSpecResolver` 修复通配符 `32767` 与空 NBT 匹配，`MiteItemLookup.findTaskItem` 补齐 `null` 守卫；`QuestEmiRecipeData`（4 阶段不可变快照与可见性/前置逻辑解耦）/ `QuestSyncClientSession`（`viewerCompletion`/`syncedTasks`/`hasAppliedProgress` 全同步、`database -> viewerCompletion` 统一锁序并收紧 `accept` 与 `completedQuestIds` 原子快照）/ `QuestSyncApplier`（全流程 `synchronized (database)`）/ `QuestDatabase.removeRequirement`（补齐 `synchronized (quest)` 消除与 `QuestEmiRecipeData` Phase 3 的 `HashSet` 竞态）/ `QuestSyncClientWiring`（`session`/`connection` 改为 `volatile` 并在 `completedQuestIds` 与 `questCompletion` 先捕获局部变量防断线 TOCTOU NPE）完成多线程并发安全收口；对 13 个类补齐 `NbtCompat`/`NbtNumbers` 窄数值与类型标签漏网加固（含 `TaskPlaceholder`/`RewardPlaceholder` 与 `TaskScoreboard.unitConversion` 改走 `NbtNumbers.readAsFloat` 并同步更新 Javadoc）；修复 `/bq_user recover` 写锁方向；`GuiScreenCanvas.hasActivePopup` 与 `GuiQuestEditor`/`GuiQuestLinesEditor`/`GuiEditTask*`/`GuiEditLoot*` 补齐放弃修改回滚，`SceneController` 清空非场景状态，`GuiPartyInvite` 防返回死循环，补齐 `zh_CN.lang` `bq_standard.trade_unlock` 译文。新增 `QuestEmiRecipeDataTest`、`NbtHardeningBatch2Test` 与 `Batch2GuiRollbackAndNavTest` 并更新 `TaskScoreboardTest`、`M3Batch3CommandsTest`；通过两轮独立只读审核并全量收口，全量 `clean build --rerun-tasks --console=plain`（9 任务）通过。
- **Batch 3A（去重提交站注册、复选框队内共享/任务完成同步、同步限流、载荷预检与客户端渲染复位）**（`abdf260`，`4548 / 0 / 0 / 3`，450 份 JUnit XML）：`BetterQuestingMod` 移除重复的 `TileSubmitStation` 注册（统一保留 `BetterQuestingRegistry.onTileEntityRegistry`）；`QuestEventBridge.onCheckboxClicked` 补齐复选框队内共享（尊重 `canProgress`、`LOCKED_PROGRESS` 与 `ignoreLock`，单人行为不变）并在 `StandardChannelServerWiring.applyClick` 接入；`RewardClaimServerWiring.syncTargetsForClaim` 连带收集 `RewardQuestCompletion` 目标任务 ID，同步覆盖单笔领奖与 `QuestActionServerWiring.handleClaimAll`；`QuestSyncServerWiring` 新增 `qreq` 登录令牌门控与 per-player 限流（`RejectionThrottle(1s, 4, 40, 256)`，停服 `resetLimits()`）；`EditorQuestServerWiring` 对 `EditQuests`/`CreateQuests` 在写入实时 `QuestDatabase` 前完成暂存与 `QuestSyncTransportPackets.PAYLOAD_LIMITS` 全量载荷预检；`BqsLootCommand` 与 `QuestDefaultsIo` 增加防符号链接（`NOFOLLOW_LINKS` + `isSymbolicLink`）与 `16 MiB` 体积上限，`/bqs_loot default load` 改为暂存解析并通过 `CommonBootstrap.publishQuestLootGroups`（复用 `refreshLootCatalog` 保持 `LootSyncServerWiringTest` ASM 契约）在空注册表时也可发布；`MiteExtraLifeItem.readOrAssignSerial` 校验字符串标签类型（id 8）并捕获非法 UUID；客户端侧 `RenderUtils` 补齐 GL 状态复位，`QuestNotification.restorePendingScreen` 不覆盖已打开界面，`ItemLootChest` tooltip 读取同步编辑模式且消除非 OP 双端重复红字，`EmiQuestRecipe.TitleClamp` 长标题截断至 2 行。新增 `Batch3ServerFixesTest` 与 `Batch3ClientHygieneTest`；双路独立只读交叉审核均 **PASS**（0 P0 / 0 P1 / 0 P2），全量 `clean build --rerun-tasks --console=plain`（9 任务）通过。
- **Batch 3B（实体交互/熔炉/铁砧任务钩子与服务端配置开关接线）**（本提交，`4567 / 0 / 0 / 3`，452 份 JUnit XML）：`TaskInteractEntity` 接入右键/左键服务端钩子（`EntityPlayerInteractEntityMixin`、`NetServerHandlerQuestEventMixin`、`QuestEventBridge.onInteractEntity`）；`TaskCrafting` 补齐熔炉 `allowSmelt`（`SlotFurnaceQuestMixin`/`ContainerFurnaceQuestMixin`）与铁砧 `allowAnvil`（`ContainerRepairOutputMixin`/`ContainerRepairQuestMixin`，含 shift-click 计数；已知注记：非空光标合并边界后续仍可细化）；新增 `StarterBookState` 与 `ServerPlayerStarterBookMixin`，实现 `ServerConfigStorage.spawnWithBook` 玩家 NBT 持久化与登录发放；`BQ_Settings.noRewards` 全链路生效（`RewardClaimExecution.isRewardDisabledByServerConfig`、`RewardClaimExecution.prepare`/`check` 跳过禁用奖励并保留 `RewardPlaceholder` fail-closed、`QuestActionServerWiring.buildClaimSelections` 跳过禁用选择、`QuestDatabaseQuestSyncSource` 对齐上游 `NetQuestSync.java:135-137` 剥离 `"rewards"`）；`CommonBootstrap.maybeLoadDefaultsOnStartup` 接线 `BQ_Settings.loadDefaultsOnStartup` 与首次建档（`ABSENT`）自动加载 `DefaultQuests.json`（强制关闭 `EDIT_MODE`，`QUARANTINED` 与缺失文件安全跳过，保留 `LOADED` 现有进度与 `EDIT_MODE`）；同步刷新 `plan.md` §0 与 `## 已知限制` 表。新增 `Batch3BGameplayHooksTest` 与 `Batch3BServerConfigTest`；双路独立只读交叉审核问题已全部闭环，全量 `clean build --rerun-tasks --console=plain`（9 任务）通过。
- **指南文本换行与中文命令/帮助文案修复**（本提交，`4568 / 0 / 0 / 0`，452 份 JUnit XML）：`QuestTranslation.translate` 在无参数 `I18n.getString` 结果上调用 `decodeLegacyLineBreaks`，把 `.lang` 沿用的 `%n` 转成换行并正确处理 `%%`（有参数 `I18n.getStringParams` 路径不二次解码，避免误拆动态参数中的字面 `%n`）；`MiteQuestTooltips.translate` 改走 `QuestTranslation.translate`；重写 `zh_CN.lang` 的 `help.page1`–`page8`（去掉重复 `§l§n§l§n`、修正明显机翻与失效的 migrateprogress 描述）、`btn.help7` 改「本地化」、`cmd.reset.*`/`cmd.complete`/`cmd.complete_all` 改为自然中文且保持参数顺序；新增 `TextFormattingAndTranslationTest.questTranslationDecodesLegacyPercentNLineBreaksOnly`（含反转验证：临时把解码体改为恒等返回时该用例失败，恢复后通过）。经独立只读 agy 交叉审核 0 P0/P1（P2/P3 已全部修正）。全量离线测试 `clean test --rerun-tasks` 实测 **4568 / 0 / 0 / 0**，452 份 JUnit XML。
- **遗留/推迟项（刻意排除/保持现状）**：
  - `QuestLoot.json` 在磁盘上仍保持只读（经 `betterquesting:edl` 导入的内存编辑通过 `/bqs_loot default save` 写入 `DefaultLoot.json`）。
  - HQM 导入器与 Fluid 语义解析/流体选择器（`GuiFluidSelection`）仍按约定排除/保持不透明占位与迁移报告。
  - GTNH 专属可选依赖（`VendingMachine` / `CraftPresence` / `DuraDisplay` / `GTNHLib`）按约定不接入。
  - `GuiTextEditor` Swing 图片文件选择器继续推迟（保持 `PopMessage` 兜底）。
  - `src/guiEvidence/`（仅 `-PbqEvidenceRun` 启用）仍引用已删除的 Stage 5 类，待后续按新版 `api2`/`gui2` 重写。
  - `ServerConfigStorage` 当前运行时生效：`unrestrictAdminCommands`、`defaultDir`、`noRewards`、`loadDefaultsOnStartup`、`spawnWithBook`；其余 3 项（`logNullQuests`、`syncQuestRewards`、`hideUpdates`）目前仅持久化，待后续接线。
  - `NameSyncClientWiring` 使用全量回包（邀请接受时无 NameCache 增量推送）。
- **交叉审核协议变更（用户明确指示）**：后续每个批次改用**独立只读 `research` 子代理**做对抗式交叉审核，不再调用 `codex`。M2 Batch 1/2/3、M3 Batch 1/2/3、M4、M5 与 M6 均按此执行。
- **待办里程碑（M0–M6 全部里程碑已落地，等待用户 `runClient` 实机验收）**：
  - M0–M6 主线开发与全量单测已收口；后续仅需用户 `runClient`（含装/不装 `retroEMI-MITE` 两种环境）及专服实机验收。

**早期批次记录**在干净副本 `07fdaae` 上接通目标和奖励的条目保存，见 §12.191。最近真机批次为基于 `e6b3c03` 的 Mac 点节点与领奖取证，字节码、截图、收发日志及两次变异见 §12.188。

**早期交接记录**：HEAD 为 `feat(questing): 增加自动领奖的选择与批量领取`（本条 docs 提交之前共 233 个提交，含本条为 234）。若 `git log --oneline | wc -l` 已明显大于 144，说明本文可能又落后了——本文档曾一次性落后 23 个提交、漏掉整个阶段 4，随后又落后 16 个提交、漏掉整个阶段 5 客户端 GUI 栈（见 §12），第三次停在 993ee36 之前、漏掉平台绘制目标与任务列表两个批次（见 §12.7），第四次停在 1415/0 基线、漏掉滚轮滚动（见 §12.10），第五次停在 1423/0 基线、漏掉搜索数据层（见 §12.11），第六次停在 1451/0 基线、漏掉打开路径的接线回归锁（见 §12.12），第七次停在 1453/0 基线、漏掉真机游戏内证据与面板居中修复（见 §12.13），第八次停在 1471/0 基线、漏掉面板底修正与专服客户端类隔离锁（见 §12.14），第九次停在 1476/0 基线、漏掉查询编辑与键盘接线（见 §12.15、§12.16），第十次停在 1487/0 基线、漏掉键盘接线与主题值类型（见 §12.16、§12.17），第十一次停在 1643/0 基线、漏掉 Hunt 计数边界收口（见 §12.24），第十二次停在 1647/0 基线、漏掉 NBT 标签匹配工具（见 §12.25），第十三次停在 1678/0 基线、漏掉 BlockBreak 任务（见 §12.26），第十四次停在 1771/0 基线、漏掉物品规格匹配（见 §12.27），第十五次停在 1831/0 基线、漏掉 InteractItem 任务（见 §12.28），第十六次停在 1918/0 基线、漏掉 InteractEntity 任务（见 §12.29），第十七次停在 2002/0 基线、漏掉 Retrieval 任务（见 §12.30），第十八次停在 2066/0 基线、漏掉 OptionalRetrieval（见 §12.31），第十九次停在 2114/0 基线、漏掉 Scoreboard 任务（见 §12.32），第二十次停在 2163/0 基线、漏掉 XP 任务（见 §12.33），第二十一次停在 2210/0 基线、漏掉物品与经验奖励（见 §12.34），第二十二次停在 2251/0 基线、漏掉命令与计分板奖励（见 §12.35），第二十三次停在 2297/0 基线、漏掉完成任务与选择奖励（见 §12.36），第二十四次停在 2368/0 基线、漏掉 Crafting 任务（见 §12.37），第二十五次停在 2453/0 基线、漏掉任务存储层往返锁（见 §12.38），第二十六次停在 2462/0 基线、漏掉奖励存储层往返锁（见 §12.39），第二十七次停在 2470/0 基线、漏掉进度 merge 语义锁（见 §12.40），第二十八次停在 2490/0 基线、漏掉 canSubmit（见 §12.41），第二十九次停在 2503/0 基线、漏掉解锁判定（见 §12.42），第三十次停在 2516/0 基线、漏掉状态机（见 §12.43），第三十一次停在 2537/0 基线、漏掉状态机分支覆盖（见 §12.44），第三十二次停在 2553/0 基线、漏掉任务逻辑求值（见 §12.45），第三十三次停在 2566/0 基线、漏掉 BlockBreak/Hunt 事件入口（见 §12.46），第三十四次停在 2587/0 基线、漏掉 Interact 事件入口（见 §12.47），第三十五次停在 2615/0 基线、漏掉物品流入入口（见 §12.48），第三十六次停在 2642/0 基线、漏掉 Scoreboard/XP 事件入口（见 §12.49），第三十七次停在 2657/0 基线、漏掉 Location/Meeting 事件入口（见 §12.50），第三十八次停在 2674/0 基线、漏掉经验曲线（见 §12.51），第三十九次停在 2716/0 基线、漏掉 tick 轮询分发（见 §12.52），第四十次停在 2739/0 基线、漏掉 tick 限流工具（见 §12.53），第四十一次停在 2759/0 基线、漏掉奖励领取接口（见 §12.54），第四十二次停在 2779/0 基线、漏掉四个奖励领取（见 §12.55），第四十三次停在 2810/0 基线、漏掉整单领取（见 §12.56），第四十四次停在 2829/0 基线、漏掉领取帧编解码（见 §12.57），第四十五次停在 2842/0 基线、漏掉领取分发（见 §12.58），第四十六次停在 2860/0 基线、漏掉领取限流（见 §12.59），第四十七次停在 2871/0 基线、漏掉领取服务端入口（见 §12.60），第四十八次停在 2889/0 基线、漏掉自动领奖选择（见 §12.61），第四十九次停在 2911/0 基线、漏掉队伍邀请簿（见 §12.62），第五十次停在 2952/0 基线、漏掉队伍权限门槛（见 §12.63），第五十一次停在 2963/0 基线、漏掉队伍共享进度同步（见 §12.64），第五十二次停在 2988/0 基线、漏掉命令路由（见 §12.65），第五十三次停在 3025/0 基线、漏掉并发编辑版本号（见 §12.66），第五十四次停在 3047/0 基线、漏掉复制任务进度（见 §12.67），第五十五次停在 3063/0 基线、漏掉复制进度测试的质量收紧与队伍踢人编排（见 §12.68、§12.69），第五十六次停在 3637/0 基线、漏掉队伍同步报文（见 §12.96），第五十七次停在 3693/0 基线、漏掉队伍邀请同步报文（见 §12.97），第五十八次停在 3752/0 基线、漏掉名称缓存同步报文（见 §12.98），所以**先核对基线再信任内容**，并在完成新批次后回头更新本文。

阅读顺序：

1. `CLAUDE.md`（仓库根目录）——不可违背的硬规则短表，会被自动加载。它只列规则、不讲原因，原因在本文。
2. 本文——执行状态、踩坑记录、交叉审核协议。
3. `plan.md`——总体移植计划，**在仓库根目录，不在 `docs/` 下**（本文其余各处提到的 `plan.md` 同理，曾有会话按 `docs/plan.md` 查找未果而误判该文件不存在）。阶段划分与验收标准以它为准，本文只记执行状态；两者冲突时以 `plan.md` 为权威并回头修本文。
4. `docs/platform-probes.md`——平台事实与 blocker，字节码级证据。
5. `docs/source-migration-ledger.md`——上游源码台账，需要排期时再查。

## 已知限制

| 项 | 现状与影响 |
|---|---|
| 客户端小功能 | 书签、外观选择、按键绑定存本地（`config/betterquesting-*.json`），不跨设备、不跨玩家同步。这是刻意选择，不是遗漏。 |
| 主题贴图 | 已于 M1 Batch 1 复制上游 `betterquesting` / `bq_standard` / `questbook` / `cb4bq` 4 域美术资源与音效，并接入 `bq_themes.json` 8 套完整主题。 |
| 编辑器 | 已于 M4/M5 完成可视化设计器 `GuiDesigner`（12 工具箱）、`GuiQuestLinesEditor`、`GuiQuestEditor`、`GuiPrerequisiteEditor`、`GuiTaskEditor`、`GuiRewardEditor`、`GuiQuestNotificationSettings`、`GuiNbtEditor`、`GuiItemSelection`、`GuiEntitySelection`、`GuiFileBrowser`、`GuiImporters`、`GuiEditTask*` 与 `GuiEditLoot*`；仅 `GuiTextEditor` Swing 图片文件选择器推迟（保持 `PopMessage` 兜底），Fluid 选择器按约定排除。 |
| 多人验证 | 并发的领奖、提交站、任务编辑、任务线排序已做 8–16 线程 × 20 轮取证；**未做**长时间多人在线压力（数小时、并行玩法混合）。 |
| 玩家进度 | 单人/集成服读 `QuestDatabase`，远程读登录快照 + `quest_sync`；两者语义已分别验证，但「单人世界中其他玩家进度」不适用（单机无此场景）。 |
| 兼容模块 | 任务书物品、可配置合成、CB4BQ 4 个物理红石方块（`BlockDLB`/`BlockDSB`/`BlockHSB`/`BlockREB`）与命令方块 `/bq_cb` 已接；可选 `retroEMI-MITE 1.1.27` 插件（`BqEmiPlugin`/`EmiQuestRecipe`/`QuestEmiRecipeData` 及槽位 `R`/`U` 查询）已于 M6 Batch 2 接入（缺失 EMI 时零崩溃）。 |
| 平台取证 | Mac 真机全量对照已补到 `4b042b4`：隧道于 2026-12-07 08:08 恢复后自动跑出 **4784 / 0 / 0 / 0**，专服 `Done (2.661s)` 并注册 setting_sync / party_sync / invite_sync / claim / loot_sync 五条通道。M0–M6 最新 `runClient` 实机验收（含装/不装 `retroEMI-MITE` 两种环境）与专服复验待执行。 |
| 服务器运维 | 硬核生命、命令方块扩展、队伍共享奖励与 `noRewards` 默认均为关闭，`loadDefaultsOnStartup` 默认开启；均已接入运行时逻辑。 |

## 当前真实基线

最新一轮（2026-01-02，指南文本换行与中文命令/帮助文案修复）：**4568 / 0 / 0 / 0**，452 份 JUnit XML（`./gradlew --offline clean test --rerun-tasks --console=plain` 实测）。

目标和奖励保存批次从 **4826 / 0 / 0 / 0** 增至 **4854 / 0 / 0 / 0**，两次基线各汇总 468 份 JUnit XML。最终运行 `./gradlew --offline test --rerun-tasks --console=plain`。原有的 13 项未解析任务迁移测试全部通过。拒绝用例、进度重载和反转证据见 §12.191。

代码健康度巡检的干净副本及三批清理后各做了一次离线全量重跑，每次 468 份 JUnit XML，均为 **4826 / 0 / 0 / 0**。删除了无引用的 `ScoreSyncCodec.TAG_COMPOUND` 与 `LegacyQuestProgressImporter.requireCompleteState()`，并合并画布坐标计算、登录快照校验、连接令牌检查和任务进度数组 NBT 读写。生产 Java 从 75065 行减到 75001 行。用 `javap -public` 核对原有类的公开签名一致。

Claude 的 OK 探针返回 `403 Insufficient account balance`，Gemini 的 Neon 与 Carbon 探针返回 `403 PERMISSION_DENIED`。异源审核待补。

Mac 真机点击批次在干净副本 `e6b3c03` 和交付前各跑一次 `./gradlew --offline clean test --rerun-tasks --console=plain`。两次均为 **4826 / 0 / 0 / 0**，各 468 份 JUnit XML。真机断言单独运行，见 §12.188。

队伍同步移除旧回包从 `bea01b9` 的 **4823 / 0 / 0 / 0** 增至 **4826 / 0 / 0 / 0**。清理构建产物后运行 `./gradlew --offline test`，汇总 468 份 JUnit XML。协议和反转记录见 §12.187。

Mac 专服任务书取证批次的离线全量重跑汇总 468 份 JUnit XML，结果为 **4823 / 0 / 0 / 0**。真机像素断言单独运行，见 §12.186。

队伍同步成员个人完成数从干净副本 `4ad81da` 的 **4814 / 0 / 0 / 0** 增至 **4823 / 0 / 0 / 0**。离线全量重跑汇总 468 份 JUnit XML。协议兼容、10 人计时和两次反转见 §12.185。

队伍面板成员完成进度从干净副本 `07fcb2a` 的 **4802 / 0 / 0 / 0** 增至 **4814 / 0 / 0 / 0**。离线全量重跑汇总 468 份 JUnit XML。快照数据边界、栅格断言和三次反转见 §12.184。

存档损坏恢复与备份轮转从干净副本 `aec568b` 的 **4794 / 0 / 0 / 0** 增至 **4802 / 0 / 0 / 0**。离线全量重跑汇总 467 份 JUnit XML。存档恢复、断点复测和三次反转见 §4.3。

阶段 5 详情面板逐目标进度从干净副本 `9c79b09` 的 **4784 / 0 / 0 / 0** 增至 **4794 / 0 / 0 / 0**。离线全量重跑汇总 466 份 JUnit XML。两种进度来源、栅格断言和三次反转见 §12.182。

任务库加载优化从干净副本 `29ad831` 的 **4781 / 0 / 0 / 0** 增至 **4783 / 0 / 0 / 0**。离线全量重跑汇总 463 份 JUnit XML。原基准与阈值见 §12.179，优化复测和两次反转见 §12.180。

阶段 9 编辑器目标与奖励条目增删从干净副本 `83b35e0` 的 **4767 / 0 / 0 / 0** 增至 **4777 / 0 / 0 / 0**。离线全量重跑汇总 462 份 JUnit XML。栅格、状态及三次反转见 §12.178。

阶段 9 编辑器撤销与重做从干净副本 `5cc6d94` 的 **4753 / 0 / 0 / 0** 增至 **4767 / 0 / 0 / 0**。离线全量重跑汇总 462 份 JUnit XML。栅格、状态及三次反转见 §12.177。

阶段 10 任务书配方变体从干净副本 `4be2c24` 的 **4732 / 0 / 0 / 0** 增至 **4753 / 0 / 0 / 0**。离线全量重跑汇总 461 份 JUnit XML。配置、六次专服验证及三次反转见 §13.3。

任务描述富文本从干净副本 `c489d2e` 的 **4721 / 0 / 0 / 0** 增至 **4732 / 0 / 0 / 0**。离线全量重跑汇总 461 份 JUnit XML。颜色、样式、截断和两次反转见 §12.175。

任务线地图总览从干净副本 `76eeb43` 的 **4711 / 0 / 0 / 0** 增至 **4721 / 0 / 0 / 0**。离线全量重跑汇总 460 份 JUnit XML。交互、200 节点的命令预算及两次反转见 §12.174。

阶段 5 任务页签搜索与完成状态筛选从干净副本 `3cb111b` 的 **4699 / 0 / 0 / 0** 增至 **4711 / 0 / 0 / 0**。离线全量重跑汇总 459 份 JUnit XML。输入、索引刷新、画布跳转与三次反转见 §12.173。

阶段 9 编辑器批量操作从干净副本 `e7689a4` 的 **4686 / 0 / 0 / 0** 增至 **4699 / 0 / 0 / 0**。离线全量重跑汇总 457 份 JUnit XML。交互、原子写入与三次反转见 §12.172。

阶段 5 背包物品提示从干净副本 `f585e59` 的 **4679 / 0 / 0 / 0** 增至 **4686 / 0 / 0 / 0**。离线全量重跑汇总 457 份 JUnit XML。平台探针、两类数据源与两次反转见 §12.171。

阶段 5 本地任务书签从干净副本 `607ff51` 的 **4664 / 0 / 0 / 0** 增至 **4679 / 0 / 0 / 0**。离线全量重跑汇总 456 份 JUnit XML。交互、持久化和三次反转见 §12.170。

阶段 5 多主题与本地外观切换从干净副本 `6adcedd` 的 **4645 / 0 / 0 / 0** 增至 **4664 / 0 / 0 / 0**。离线全量重跑汇总 454 份 JUnit XML。资源回退、栅格断言、持久化和三次反转见 §12.169。

阶段 9 任务线创建向导与图标选择器从干净副本 `c2833fd` 的 **4634 / 0 / 0 / 0** 增至 **4645 / 0 / 0 / 0**。离线全量重跑汇总 453 份 JUnit XML。资源扫描、请求回执与两次反转见 §12.168。

阶段 7 奖励选择弹窗从干净副本 `d79bdf1` 的 **4559 / 0 / 0 / 0** 增至 **4574 / 0 / 0 / 0**，离线全量重跑汇总 451 份 JUnit XML。选项栅格、领取回包和两次反转见 §12.166。

阶段 7 队伍成员界面与邀请通知从干净副本的 **4552 / 0 / 0 / 0** 增至 **4559 / 0 / 0 / 0**，离线全量重跑汇总 451 份 JUnit XML。已接通的交互、队伍动作通道缺口及三次反转见 §12.165。

阶段 7 领奖并发与恢复取证从干净副本 `04002af` 的 **4472 / 0 / 0 / 0** 增至 **4552 / 0 / 0 / 0**。离线全量复跑汇总 450 份 JUnit XML。首次全量的单次深层 JSON 用例失败、领奖复现及反转见 §12.164。

阶段 5 主题贴图、章节图标与书签空态从干净副本 `0990175` 的 **4454 / 0 / 0 / 0** 增至 **4472 / 0 / 0 / 0**。离线全量重跑汇总 449 份 JUnit XML，资源路径、像素和三次变异见 §12.163。

阶段 10 命令方块进度从 `59964c8` 的 **4443 / 0 / 0 / 0** 增至 **4454 / 0 / 0 / 0**。运行 `./gradlew --offline clean test --rerun-tasks --console=plain` 后汇总 449 份 JUnit XML。语法、三次变异和 Mac 专服红石取证见 §13.2。

阶段 7 硬核生命接线从干净副本的 **4430 / 0 / 0 / 0** 增至 **4443 / 0 / 0 / 0**。执行 `./gradlew --offline clean test --rerun-tasks --console=plain` 后汇总 448 份 JUnit XML，接线与三次变异见 §12.161。

阶段 10 任务书物品与平台探针从干净副本的 **4425 / 0 / 0 / 0** 增至 **4430 / 0 / 0 / 0**，由离线全量重跑的 447 份 JUnit XML 汇总。物品、合成、专服开关及三次变异见 §13.1。

阶段 9 任务线管理与章节切换从干净副本的 **4414 / 0 / 0 / 0** 增至 **4425 / 0 / 0 / 0**，由离线全量重跑的 446 份 JUnit XML 汇总。章节协议、草稿保护及取证见 §12.159。

阶段 9 任务树结构编辑从干净副本的 **4396 / 0 / 0 / 0** 增至 **4414 / 0 / 0 / 0**。离线全量重跑汇总 445 份 JUnit XML。画布、请求顺序、回滚与变异记录见 §12.158。

阶段 7 战利品组奖励与队伍共享发放从 `98326c0` 的 **4385 / 0 / 0 / 0** 增至 **4396 / 0 / 0 / 0**。离线全量重跑汇总 443 份 JUnit XML。发放规则、两次变异及专服联机日志见 §12.157。

任务编辑 GUI 第 2 片从 **4375 / 0 / 0 / 0** 增至 **4385 / 0 / 0 / 0**，离线全量重跑汇总 441 份 JUnit XML。真实按键、条目草稿、字段校验与三次反转见 §12.156。

任务编辑 GUI 从干净副本 `a7d8c40` 的 **4362 / 0 / 0 / 0** 增至 **4375 / 0 / 0 / 0**。离线全量重跑汇总 441 份 JUnit XML。权限、无头栅格、保存回包和两次反转见 §12.155。

阶段 7 奖励发放与续领从干净副本的 **4345 / 0 / 0 / 0** 增至 **4362 / 0 / 0 / 0**。离线全量重跑汇总 440 份 JUnit XML。四类执行路径、两次反转和 Mac 专服取证见 §12.154。

阶段 6 轮询与物品流入事件桥从干净副本的 **4325 / 0 / 0 / 0** 增至 **4345 / 0 / 0 / 0**。离线全量重跑汇总 440 份 JUnit XML。七类入口、两次反转与 Mac 专服取证见 §12.153。

阶段 6 方块破坏、击杀和持物交互从干净副本 `c1f5716` 的 **4310 / 0 / 0 / 0** 增至 **4325 / 0 / 0 / 0**。离线全量重跑汇总 438 份 JUnit XML。事件入口、专服日志和两次反转见 §12.152。

GUI 任务详情与领奖从干净副本 `8a04d8a` 的 **4294 / 0 / 0 / 0** 增至 **4310 / 0 / 0 / 0**，离线全量重跑汇总 437 份 JUnit XML。栅格、状态和三次变异见 §12.151。

GUI 物品槽、图标与拖拽从干净副本 `78b1bf1` 的 **4274 / 0 / 0 / 0** 增至 **4294 / 0 / 0 / 0**，离线全量重跑汇总 436 份 JUnit XML。默认资源包验证、栅格断言和三次变异见 §12.150。

GUI 任务线数据接入从干净副本 `8efac8a` 的 **4264 / 0 / 0 / 0** 增至 **4274 / 0 / 0 / 0**，离线干净重跑汇总 433 份 JUnit XML。数据来源、栅格及两次变异见 §12.149。

GUI 页签、按钮与鼠标命中从干净副本的 **4250 / 0 / 0 / 0** 增至 **4264 / 0 / 0 / 0**，离线干净重跑汇总 433 份 JUnit XML。接线、栅格和两次变异见 §12.148。

GUI 任务线布局与滚动裁剪从干净副本的 **4235 / 0 / 0 / 0** 增至 **4250 / 0 / 0 / 0**，离线全量重跑汇总 431 份 JUnit XML。绘制入口、栅格和变异证据见 §12.147。

GUI 主题与面板骨架从干净副本的 **4215 / 0 / 0 / 0** 增至 **4235 / 0 / 0 / 0**。`./gradlew --offline test --rerun-tasks --console=plain` 的全量结果来自 429 份 JUnit XML。资源接线、像素断言和三次反转见 §12.146。

`loot_sync` 从干净副本 `0f2f7cb` 的 **4183 / 0 / 0 / 0** 增至 **4201 / 0 / 0 / 0**。全量离线重跑汇总 424 份 JUnit XML。接线、联机与变异证据见 §12.144。观察站切片从干净的 `0f2f7cb` 的 **4183 / 0 / 0 / 0** 增至 **4197 / 0 / 0 / 0**，离线全量重跑共 424 份 JUnit XML。接线、专服重载和三轮变异见 §12.145。

`score_sync` 与 `task_checkbox` 接线批次从干净副本的 **4160 / 0 / 0 / 0** 增至 **4183 / 0 / 0 / 0**，共 421 份 JUnit XML。协议、存档和反转证据见 §12.143。

`station_edit` 批次从干净副本 `ac9cb20` 的 **4143 / 0 / 0 / 0** 增至 **4160 / 0 / 0 / 0**，离线全量重跑汇总 418 份 JUnit XML。接线及变异证据见 §12.142。

`invite_sync` 真实通道批次从干净副本的 **4125 / 0 / 0 / 0** 增至 **4143 / 0 / 0 / 0**。离线全量重跑汇总 417 份 JUnit XML，专服与两个无头连接的往返证据见 §12.141。

`quest_edit` 服务端批次从干净副本的 **4102 / 0 / 0 / 0** 增至 **4125 / 0 / 0 / 0**。离线干净重跑汇总 415 份 JUnit XML，见 §12.140。

`Loot Chest` 在干净的 `6e6c327` 上从 **4075 / 0 / 0 / 0** 增至 **4089 / 0 / 0 / 0**。方块、原生窗口、持久发放和取证记录见 §12.138。 提交站批次从干净副本的 **4075 / 0 / 0 / 0** 增至 **4088 / 0 / 0 / 0**，离线全量重跑并汇总 409 份 JUnit XML，见 §12.139。

`party_sync` 本批实测 **4064 / 0 / 0 / 0**，接线与运行时证据见 §12.136；`setting_sync` 从干净副本的 4049 / 0 / 0 / 0 增至 **4060 / 0 / 0 / 0**，证据见 §12.137。`feat/claim-wiring` 的基线见 §12.135。`fix/name-sync-mutation` 的基线见 §12.134。

本节数字由 2026-12-02 在 **Linux aarch64 载体**（`carrier`，仓库已从 Mac 迁到 `~/code/BetterQuesting-MITE`）实测，每条都给了复现命令。**接手后第一件事是重跑这些命令核对**，不要假设它们仍然成立。

| 项 | 值 | 复现命令 |
|---|---|---|
| 提交数 | 450（2026-12-07 11:1x 实测） | `git log --oneline \| wc -l` |
| HEAD 提交信息 | `docs: 补基线增量链并记录重复子卡处置（§12.101）`（其前两个是 `docs: 夜间串行循环收尾（§12.100）` 与 `docs: 同步基线到 3865/0 并记录 bq_standard 两条通道（§12.99）`） | `git log -3 --format=%s` |
| 分支与远端 | 写作时 `origin/main == 3ed6cda`，本地只领先本条 docs 提交；本条 push 后 `main` 与 `origin/main` **一致**（0 领先 / 0 落后） | `git status -sb; git rev-list --left-right --count origin/main...HEAD` |
| 工作树 | 本条 docs 提交**只含 `docs/`** | `git status --porcelain` |
| 主源码 | 510 个文件 | `find src/main/java -name '*.java' \| wc -l` |
| 测试源码 | 291 个文件 | `find src/test/java -name '*.java' \| wc -l` |
| 测试基线 | **4783 个测试、0 failure、0 error、0 skipped**（§12.180 离线 `clean test --rerun-tasks` 实测，463 份 XML）。§12.179 为 4781 个测试。12-05 夜间 3865→4250，12-06 4250→4686（每个数据点均为当日 `./gradlew --offline clean test` 实测，下列为增量链；`1500 → 1507` 主题值类型 +7（§12.17），`1507 → 1531` Checkbox 任务纯逻辑 +24（§12.18），`1531 → 1537` 存储层保存重载 +6（§12.19），`1537 → 1559` Location 配置与纯几何 +22（§12.20），`1559 → 1583` Meeting 配置与实体类型匹配 +24（§12.21），`1583 → 1608` 计数任务基类 +25（§12.22），`1608 → 1643` Hunt 计数 +35（§12.23），`1643 → 1647` Hunt 计数边界与空安全 +4（§12.24），`1647 → 1678` NBT 标签匹配工具 +31（§12.25），`1678 → 1771` BlockBreak 任务 +93（§12.26），`1771 → 1831` 物品规格匹配 +60（§12.27），`1831 → 1918` InteractItem 任务 +87（§12.28），`1918 → 2002` InteractEntity 任务 +84（§12.29），`2002 → 2066` Retrieval 任务 +64（§12.30），`2066 → 2114` OptionalRetrieval +48（§12.31），`2114 → 2163` Scoreboard 任务 +49（§12.32），`2163 → 2210` XP 任务 +47（§12.33），`2210 → 2251` 物品与经验奖励 +41（§12.34），`2251 → 2297` 命令与计分板奖励 +46（§12.35），`2297 → 2368` 完成任务与选择奖励 +71（§12.36），`2368 → 2453` Crafting 任务 +85（§12.37），`2453 → 2462` 任务存储层往返锁 +9（§12.38），`2462 → 2470` 奖励存储层往返锁 +8（§12.39），`2470 → 2490` 进度 merge 语义锁 +20（§12.40），`2490 → 2503` canSubmit +13（§12.41），`2503 → 2516` 解锁判定 +13（§12.42），`2516 → 2537` 状态机 +21（§12.43），`2537 → 2553` 状态机分支覆盖 +16（§12.44），`2553 → 2566` 任务逻辑求值 +13（§12.45），`2566 → 2587` BlockBreak/Hunt 事件入口 +21（§12.46），`2587 → 2615` Interact 事件入口 +28（§12.47），`2615 → 2642` 物品流入入口 +27（§12.48），`2642 → 2657` Scoreboard/XP 事件入口 +15（§12.49），`2657 → 2674` Location/Meeting 事件入口 +17（§12.50），`2674 → 2716` 经验曲线 +42（§12.51），`2716 → 2739` tick 轮询分发 +23（§12.52），`2739 → 2759` tick 限流与批量分发 +20（§12.53），`2759 → 2779` 奖励领取接口 +20（§12.54），`2779 → 2810` 四个奖励领取 +31（§12.55），`2810 → 2829` 整单领取 +19（§12.56），`2829 → 2842` 领取帧编解码 +13（§12.57），`2842 → 2860` 领取分发 +18（§12.58），`2860 → 2871` 领取限流 +11（§12.59），`2871 → 2889` 领取服务端入口 +18（§12.60），`2889 → 2911` 自动领奖 +22（§12.61），`2911 → 2952` 队伍邀请簿 +41（§12.62），`2952 → 2963` 队伍权限门槛 +11（§12.63），`2963 → 2988` 队伍共享进度同步 +25（§12.64），`2988 → 3025` 命令路由 +37（§12.65），`3025 → 3047` 编辑版本号 +22（§12.66），`3047 → 3063` 复制任务进度 +16（§12.67），`3063 → 3063` 复制进度测试质量收紧（只改测试，§12.68），`3063 → 3084` 队伍踢人编排 +21（§12.69），`3084 → 3096` 队伍操作报文编解码 +12（§12.70），`3096 → 3103` 队伍创建/接受邀请编排 +7（§12.71），`3103 → 3113` 队伍六动作分发 +10（§12.72），`3113 → 3133` 硬核生命规则 +20（§12.73），`3133 → 3147` 战利品加权抽取 +14（§12.74），`3147 → 3171` 战利品组存储 +24（§12.75），`3171 → 3179` 额外生命道具规则 +8（§12.76），`3179 → 3187` 战利品箱元数据分发 +8（§12.77），`3187 → 3199` NBT 字符串替换 +12（§12.78），`3199 → 3207` 奖励物品变量替换 +8（§12.79），`3207 → 3210` 变量替换抽公共实现 +3（§12.80），`3210 → 3214` 提交站物品入口 +4（§12.81），`3214 → 3224` 编辑字段校验 +10（§12.82），`3224 → 3260` 提交站状态对象 +36（§12.83），`3260 → 3282` 数值 NBT 窄化表回归锁 +22（§12.84），`3282 → 3298` 硬核生命执行层 +16（§12.85），`3298 → 3334` 战利品展示报文编解码 +36（§12.86），`3334 → 3338` 物品规格值语义与别名消除 +4（§12.87），`3338 → 3399` 提交站 tick 决策 +61（§12.88），`3399 → 3439` 生命命令纯逻辑 +40（§12.89），`3439 → 3477` 观察站入口链 +38（§12.90），`3477 → 3510` 战利品数据库编辑/导入报文判定 +33（§12.91），`3510 → 3556` 任务编辑报文编解码 +46（§12.92），`3556 → 3588` 提交站编辑报文编解码与判定 +32（§12.93），`3588 → 3610` 任务设置同步报文 +22（§12.94），`3610 → 3637` 任务增量同步请求与合并策略 +27（§12.95），`3637 → 3693` 队伍同步报文 +56（§12.96），`3693 → 3752` 队伍邀请同步报文 +59（§12.97），`3752 → 3817` 名称缓存同步报文 +65（§12.98），`3817 → 3865` bq_standard 两条小通道线格式 +48（§12.99）。此前负载敏感的 `LoginSyncBulkSyncOrchestratorTest:340` 时序断言已在提交 `2ab60bf` 修复（测试缺陷，非产品缺陷；见下方「已修复：会话拆除测试的时序竞态」） | `./gradlew --offline clean test`，XML 求和命令见 §12.13.1 |


- Windows 上若无权限创建符号链接，以下三个拒绝路径会自动跳过：`LegacyQuestProgressImporterTest` 的 `preExistingProgressDirectorySymlinkIsRejected`、`preExistingPlayerOutputSymlinkIsRejected`，以及 `QuestLootPersistenceTest` 的 `sourceAndWorldRootLinksPresentAtStartAreRejected`。macOS 与本次 Linux 基线均为 0 skipped；这仍意味着 Windows 上没有这些 symlink/reparse 路径的测试覆盖，只有能建 symlink 的平台上跑才算验证过。
- `FishModLoader/` 是本地克隆的参考仓库，已进 `.gitignore`；构建实际用 Maven 坐标 `FishModLoader:3.4.2`，不引用该目录。
- 不要把具体易变化的 HEAD hash 写入交接文档，提交信息可以记录。

#### 已修复：会话拆除测试的时序竞态（提交 `2ab60bf`，2026-12-02）

`LoginSyncBulkSyncOrchestratorTest.bulkPublicationCallbackCanWaitForConcurrentSessionTeardown` 曾是载体上唯一的失败：`assertFalse(teardown.get().isAlive())`（第 340 行）间歇性 `expected false, was true`，第 338 行 outcome 断言通过、第 341 行因此未执行。**负载相关性是概率性的，不是单调的**：实测在负载 2.4 单独跑该类即复现，负载 17 单独跑却通过；修复前反转 6 次中 1 次命中。

测试结构：publication 回调里起一个 daemon 线程执行 `clientSession.close()`，**返回后**再 `countDown()`；回调用 `closeFinished.await(1, SECONDS)` 等它。`countDown()` 到 `await()` 返回之间只有单向 happens-before，线程在 `countDown()` 之后还要真正退出；因此「回调已返回 ⇒ teardown 线程已 `isAlive()==false`」是没有同步保证的假设。

归因为**测试缺陷而非产品缺陷**的依据：`accept()` 返回 `CLOSED` 由 `LoginSyncSession.lifecycleLock` 保护（`close()` 在锁内写 `state=CLOSED`，`accept()` 在同一锁内读），与线程终止是两件事；修复后在 `join(1000)` 之后断言，连续 8 次运行（类 5 次 + 全量 3 次）都没有出现 join 后仍存活——若是 `close()` 路径的可见性问题，join 后仍会 alive。codex（`-s read-only`）异源审核同样结论。

修法只动测试：在 `assertFalse(isAlive())` 前 `teardown.get().join(1000L)`，断言本身不变（仍要求 1 秒内终止且随后 `isAlive()==false`），无 sleep、无放宽、无排除。修复后载体全量 `--rerun-tasks` 连续 3 次 **1403/0/0/0**。该测试属 `network/sync`（阶段 4），不影响 §12 阶段 5 的任何结论。**未做的一步**：原计划「先在 Mac 上重跑确认仍绿」没有执行（本轮无 Mac 访问），修复只改测试同步点、不改产品代码，Mac 上应仍绿，但这是推断不是实测——下次在 Mac 上跑全量时顺手核对。

---

## 1. 硬要求：先核实状态，再交叉审核

**这不是建议，是硬要求。**

上游有 510 个 Java 文件、约 5.8 万行。如果你自己逐文件读源码，上下文会在两三个批次内耗尽。耗尽的表现不是报错，而是**静默的记忆虚构**：忘记既有决定、重复修已修过的 bug、把想象当成已落盘的事实。

本会话真实发生过一次。连续几轮里出现了"已完成属性层""已提交 6 个提交"这类叙述，但 `git log` 和磁盘上都不存在——那是上下文腐烂产生的虚构。发现方式是主代理重新跑了一次 `git log --oneline` 和 `git ls-files`，与叙述对不上。

所以工作方式固定为：

- **每个批次开始前，先用少量精确命令确认当前真实状态**（`git log`、`git status`、`git ls-files`、`wc -l`、测试 XML 汇总、`javap`），不依赖上一轮的记忆，也不依赖本文档写着的数字。
- **主 Claude 是唯一写入者**，负责切分批次、写代码、核实关键事实、决策取舍、提交。
- **只读探查可以外派**：需要在上游 510 个文件里横扫时，派 `Explore` 或 `general-purpose` 子代理，让它们消耗自己的上下文、只回结论。
- **每个批次完成后必须过一次异源审核**（见 §2），不能只靠自己复读一遍。

注意这与本文档早期版本记录的分工不同：当时的 harness 把实现派给 GPT writer 子代理、由 Claude reviewer 审。现在写入方是 Claude、审核方是 GPT，方向翻转但**跨模型家族这一性质不变**，而那才是有效的部分。

### 但外部代理的报告不可全信

这一条对只读探查子代理和 §2 的 codex 审核员同等成立。历史上出现过的具体问题：

- **测试数报错**：报告"81 个测试"，实际 101 个。
- **虚构不存在的字段**：报告称 `NativeProps.BG_IMAGE` 上游不存在，实际在上游第 154 行。
- **声称与上游一致但实际收窄了行为**：`readProgressFromNBT` 只 catch `IllegalArgumentException`，注释写"matching upstream"，而上游 catch 的是 `Exception`。
- **把上游缺陷当正确行为照搬**，也出现过反向情况：主动修了缺陷但没说明也没测试。

核实成本很低，收益很高。主 Claude 必须独立核实的项：测试总数、存档字段字面量、任何"上游如此"的断言、任何 `net.minecraft` 成员的存在性。**codex 提出的问题同样要先自己核实再动手改**，它也会虚构行号和成员。

### 验证修复是否真的生效

标准做法：**临时把修复改回缺陷状态，跑测试，确认恰好是那几个测试失败，然后恢复。**

没有这一步，你无法区分"测试锁住了行为"和"测试只是自证实现"。本项目已用这招验证过的修复（每条都记了反转后恰好失败的测试数，1:1 归因）：

- `UuidDatabase` 身份相等 → 反转后 6 个测试失败
- `removeQuest` null 守卫 → 反转后 1 个测试失败
- `PartyInstance` UUID 值相等 → 反转后 2 个测试失败
- `hostMigrate` 已有 OWNER 早退 → 删掉后 1 个测试失败
- access widener 的 `getWorldDirectory` 规则 → 移除后编译恰好在两处调用点报 protected 错误
- `appendLine` 的 LF 分帧守卫 → 移除后恰好 2 个分帧测试失败
- `list` 的 `malformed_`/`.DS_Store` 排除、`read` 的父目录检查、reader 返回 null 抛 `IOException`、`delete` 拒绝目录 → 四项一次性反转，恰好 4 个对应测试失败，1:1 归因

反转时注意：**不要用 `sed` 改多行 Java 代码**，本会话用 `sed` 反转 `QuestInstance` 时损坏了方法体（丢了一行、注释错位）。用 `edit` 工具做精确替换。反转后**必须先核实文件真实内容再恢复**：本会话有一次假设的恢复文本与实际不符，`edit` 直接报错；若当时用的是模糊匹配，就会把反转状态留在树里。

### 反转法证明不了的事

反转只证明"测试锁住了这个行为"，**不证明"这个行为是对的"**。这两件事本会话真的分开过。

`appendLine` 初版有个测试 `appendPreservesEveryExistingByteIncludingIncompleteTail`，断言崩溃残片 `incomplete` 后追加 `next` 得到 `incompletenext`。反转 APPEND 语义时它确实失败，看起来"锁住了行为"——但它锁住的行为本身是缺陷：`incompletenext` 是一条语法完整、无任何残缺标记的行，读侧无法把它和真实审计记录区分，等于允许伪造审计条目。

发现者是异源 reviewer，不是反转法。**两者不能互相替代**：反转法防"假测试"，交叉审核防"测试把缺陷固化成规范"。

---

## 2. 交叉审核协议（Claude Code + codex）

### 角色与不可变约束

| 角色 | 身份 | 权限 |
|---|---|---|
| 写入者 | 主 Claude（本会话） | 唯一可写 `src/`、`docs/`、构建文件 |
| 异源审核员 | `codex` CLI → `gpt-5.6-sol` | **只读**，必须带 `-s read-only` |
| 只读探查 | `Explore` / `general-purpose` 子代理 | 只读，只回结论 |

**同一时刻只能有一个写入者。** codex 绝不能以 `workspace-write` 或 `--dangerously-bypass-approvals-and-sandbox` 运行——它和主 Claude 并发写同一工作目录会互相覆盖。

### 已验证的通路

本轮会话实测：`codex` CLI **v0.148.0**，`~/.codex/config.toml` 为 `model = "gpt-5.6-sol"`、`model_reasoning_effort = "high"`、自定义 provider `https://ps.air-outer.com/v1`（`wire_api = "responses"`、`requires_openai_auth = true`），`~/.codex/auth.json` 用单个 `OPENAI_API_KEY`。烟测命令与预期输出：

```sh
codex exec -s read-only --ephemeral -o /tmp/codex-smoke.md "只回复 OK" < /dev/null
# 末尾应打印 OK，且 /tmp/codex-smoke.md 内容为 OK（2 字节）
```

**`< /dev/null` 不是可选的。** 省掉它，`codex exec` 会打印 `Reading additional input from stdin...` 然后在 Claude Code 的 Bash 工具下**无限阻塞**——本轮首次烟测因此 3 分钟超时被 SIGTERM 杀掉（exit 143）、`-o` 文件根本没生成，表现与「渠道挂了」完全一样。误判代价是白跑一轮 provider 排查。判定前先看输出里有没有这行 stdin 提示。

**provider 会被用户换，核对基线时要连它一起核。** 本文此前记录的是 `https://freeapi.furry.vg/v1`，本轮实测已变成 `ps.air-outer.com`，`model_reasoning_effort` 也从 `max` 降为 `high`。这两项都不在移植端控制范围内，所以**不要照着本文的域名判断通路是否正常**，直接读 `~/.codex/config.toml`。换 provider 会触发下方「外发数据边界」的重新授权。

**每个新会话首次派审核前先跑这条烟测。** 通路会坏，坏法见下方「渠道级失败」。

### 三种审核调用方式

```sh
# 1) 批次审核（推荐）：对比 base 分支的全部改动
codex exec review --base main --title "<批次名>" < /dev/null

# 2) 单提交审核：已提交后回头审
codex exec review --commit <sha> < /dev/null

# 3) 未提交改动审核：提交前审，最常用
codex exec review --uncommitted --title "<批次名>" < /dev/null

# 4) 自定义提示词 + 报告落盘：需要指定审核重点时（这条本来就喂 stdin，不加重定向）
codex exec -s read-only -o /tmp/bq-review-<批次>.md - < /tmp/review-prompt.md
```

前三条的 `< /dev/null` 与烟测同理，省掉会在 Claude Code 的 Bash 工具下阻塞至超时；第 4 条用 `-` 从 stdin 读提示词，那是有意的。

`codex exec` 的有用开关：`-o <file>` 把末条消息落盘、`--json` 打印 JSONL 事件流（诊断用）、`-C <dir>` 指定工作根、`--ephemeral` 不持久化会话、`-m <model>` 显式换模型。

**报告落盘路径要在仓库外**（如 `/tmp/`）。写进 `docs/.review/` 之类的仓库内路径有两个问题：该目录不存在会让命令直接失败；即便手动建了，报告文件会变成未跟踪改动，污染下一次 `codex exec review --uncommitted` 的审核范围。

### 审核提示词模板

审核员不了解本项目的证据规矩，必须在提示词里给它。以下内容按批次裁剪后使用：

```text
你在审核 BetterQuesting 从 Minecraft 1.7.10 Forge 到 1.6.4-MITE + FishModLoader 的移植。
只读审核，不要修改任何文件。按 CRITICAL / HIGH / MEDIUM / LOW 分级，每条给出文件:行号。

本项目的硬约束，违反即为缺陷：
1. 任何「上游如此」的断言必须能在仓库内 BetterQuesting-master/ 的源码里指到具体行号。
   指不到就是虚构，请标为缺陷而不是接受。
2. 任何 net.minecraft / MITE API 的存在性断言必须来自 javap 打 loom 重映射中间 jar
   的结果（路径见 docs/handoff.md §4.2d）。原始 1.6.4-MITE.jar 是混淆的，
   按名字 grep 零命中不构成「该能力不存在」的证据。
3. 运行时 Gson 只有 2.2.2 的 API 面。JsonObject.keySet/size、JsonArray.remove/isEmpty、
   JsonParser.parseString 等一概不存在，用了就是运行时 NoSuchMethodError。
4. 领域层禁止 fastutil / Trove / 任何不在运行时 classpath 上的库。编译通过不等于运行时可用。
5. Packet250CustomPayload 可用载荷上限是 32766 字节，不是 32767（收发侧比较符不对称）。
   接收侧必须先判 data == null。
6. 领域层不得用 ResourceLocation 作逻辑 ID（它会登记进资源校验队列并在单人 HUD 刷红字），
   统一用 api/util/ResourceKey。
7. 服务端包处理本来就在主线程，不要建「跳回主线程」的队列；但后台线程只能做文件 I/O
   或不可变数据编码。
8. 客户端提供的完成状态、UUID、奖励数量、权限结果一律不可信。

请特别关注：
- 测试是否只是自证实现（反转被测行为后是否恰好有对应测试失败）。
- 是否有测试把上游缺陷固化成了规范。
- 存档字段字面量、tag 类型、键序假设是否与上游一致。
- 是否存在静默失败：吞异常、把「存储损坏」报告成「数据不存在」、缺省值覆盖真实数据。

本批次改动范围：<在此填写>
本批次需要重点确认的语义：<在此填写>
```

### 为什么必须换模型家族（实证，不是原则）

早期 harness 是 GPT 写、Claude 审。前两轮用 GPT 审 GPT 的实现，都**没有发现** `PropertyTypeEnum` 大小写敏感会导致玩家设置被静默重置为默认值。第三轮换 Claude 家族后立刻发现。

这是同源盲区的直接证据。现在极性翻转成 Claude 写、GPT 审，跨家族这一性质不变，结论照样成立：**不要用同一家族的模型审自己写的代码**，无论方向。

另有一个只有异源审核能发现的类别，反转法查不出来：`appendLine` 初版有个测试断言崩溃残片 `incomplete` 后追加 `next` 得到 `incompletenext`。反转 APPEND 语义时它确实失败，看起来"锁住了行为"——但被锁住的行为本身是缺陷，等于允许伪造审计条目。发现者是异源 reviewer。详见 §1「反转法证明不了的事」。

### 渠道级失败必须与「审了但没发现问题」区分

**这是最容易出错的地方。** 通路挂掉时 codex 会返回非零退出码和错误文本，但如果只看「有没有报缺陷」，会把失败误读成审核通过。

本轮实测遇到过的失败形态，原样记录以便识别：

```
ERROR: Reconnecting... 1/5 .. 5/5
ERROR: unexpected status 403 Forbidden: 该用户已被禁用 (request id: ...), url: https://freeapi.furry.vg/v1/responses
```

此时 `-o` 指定的文件是**空的**。判定规则：

- `codex exec` 退出码非 0，或 `-o` 文件为空 → **审核未发生**，不得记为通过。
- 出现 `Reconnecting...` / `403` / `429` / provider 域名相关错误 → 渠道问题，不是代码干净。

处置顺序：

0. **先排除 stdin 阻塞**：输出里有 `Reading additional input from stdin...` 且再无后续事件，就是漏了 `< /dev/null`，不是渠道故障。本轮踩过，见上方「已验证的通路」。
1. 重跑烟测确认是通路还是单次抖动。
2. 用 `--json` 看事件流定位卡在哪一步。事件流应依次出现 `thread.started` → `turn.started` → `item.completed` → `turn.completed`；停在 `turn.started` 之前是连接问题，停在之后是生成问题。
3. `-m <model>` 显式换模型（当前 catalog 只有 `gpt-5.6-sol` 一项，见 `~/.codex/cc-switch-model-catalog.json`，所以换模型这条实际可能无路可走）。
4. 通路确实不可用时，**告知用户**，由用户修复 codex 认证或另开 GPT 会话人工转交 diff。不要静默跳过异源审核，也不要用「自己再读一遍」冒充它。

历史上同类教训：配置文件里写了 `fallbackModels` 不等于中途断连有保护——旧 harness 的 fallback 只覆盖启动失败，运行到第 6 个 turn 断连时回退链根本没触发。**任何「配置了兜底」的说法都要用实际失败验证过才算数。**

### 外发数据边界

codex 会把被审代码发送到 `~/.codex/config.toml` 里配置的 provider，**当前是 `https://ps.air-outer.com/v1`**（第三方代理，非 OpenAI 官方端点；此前是 `freeapi.furry.vg`）。本项目其余部分的威胁模型是「宿主进程与本地用户受信任」，而这条通路是**外发**，不在那个模型覆盖范围内。

**已核实的授权范围**：本仓库源码按 MIT 许可发布、带 CurseForge/Modrinth 发布 workflow，即 `src/`、`docs/`、构建文件本就面向公开，把它们送去审核不构成泄露。仓库内也不含凭据——`build.gradle:143-144` 的 `nexusUsername`/`nexusPassword` 走 `project.findProperty`，实际值在**用户级** `gradle.properties`（`$GRADLE_USER_HOME`）里，不在仓库中。所以 §2 的「每批次必过异源审核」对这三类内容是**已授权的默认动作**，不需要每次问。

**超出该范围必须先问用户**：任何未打算公开发布的内容（凭据、私有笔记、他人未公开代码、玩家真实存档数据），以及切换到其他 provider 时。判断标准很简单——**这批内容将来会不会进公开发布？** 不会，就先确认再派审核。

**授权是绑定到具体 provider 的，不随配置变更自动延续。** 本轮发现 provider 已从 `freeapi.furry.vg` 换成 `ps.air-outer.com` 后，重新向用户确认并获得授权：`src/`、`docs/`、构建文件可发往当前端点。下次再发现 `~/.codex/config.toml` 的 provider 与本节记录不一致时，**照样要重新问一次**，并回头更新本节的域名。


---

## 3. 当前状态

最近一次实测基线（2026-12-02，载体 Linux aarch64）：**121 个测试类、1415 个测试，0 failure、0 error、0 skipped**（`clean test --rerun-tasks`）。2026-12-01 时曾有 1 个失败——阶段 4 的 `LoginSyncBulkSyncOrchestratorTest.bulkPublicationCallbackCanWaitForConcurrentSessionTeardown`，已在 `2ab60bf` 修复，详见「当前真实基线」末尾的「已修复：会话拆除测试的时序竞态」。在 macOS 上同一套代码此前为 1360/0（阶段 5 投影裁剪批次）；1360→1403 的 43 个来自 §12.7 的三个批次，1403→1409 的 6 个来自 §12.8 的打开接线批次，1409→1415 的 6 个来自 §12.9 的热键批次。

取数方式固定为下面两条命令，**不要用 Gradle 退出码或 `BUILD SUCCESSFUL` 当证据**——本项目已出现过全部 task `UP-TO-DATE` 的缓存命中，那种"成功"对当前代码状态零信息量：

```sh
./gradlew clean test --rerun-tasks --console=plain
ls build/test-results/test/*.xml | wc -l
grep -ho 'tests="[0-9]*"\|failures="[0-9]*"\|errors="[0-9]*"\|skipped="[0-9]*"' build/test-results/test/*.xml \
  | awk -F'"' '{s[$1]+=$2} END{for(k in s) printf "%s%s\n", k, s[k]}'
```

在载体上还要先 `export JAVA_HOME=~/.local/opt/jdk-17.0.21.1+2 PATH=$JAVA_HOME/bin:$PATH`，否则 `gradlew` 直接报 `JAVA_HOME is not set`；`1.6.4-MITE.jar` 若缺失见 §9。

注意 `build/test-results/` 会残留上一次运行的产物。若不加 `--rerun-tasks`，你读到的可能是几天前的 XML——本文档此前的基线（「34 个测试类、485 个测试」）就是这样过期了 8 天而没人发现。

身份层基线见 §4.1，存储层基线见 §4.2 与 §4.2b，网络层见 §4.4，依赖运行时可用性见 §5.5。

### 已完成

**阶段 0**：平台能力探针。专服生命周期、双向 custom payload 已验证；container GUI 是已知 blocker，见 `docs/platform-probes.md`。

**阶段 1**：工程骨架、元数据、包名。`com.example` 模板已清除，ManyLib 2.3.1 已作为必需依赖接入。

**阶段 2**：数据内核，分五个批次完成：

| 批次 | 内容 | 位置 |
|---|---|---|
| 1 | 枚举、UUID 编解码、注册表、数据库与查找策略 | `api/enums`, `api/util`, `api/registry`, `api/storage` |
| 2 | `ResourceKey` 逻辑 ID、属性容器层 | `api/util/ResourceKey`, `api/properties`, `storage/PropertyContainer` |
| 3 | quest graph 纯数据层、NBT 存储接口 | `api/questing`, `questing/QuestLine*`, `api/storage/INBT*` |
| 4 | quest 实体、任务/奖励存储、placeholder、registry | `questing/QuestInstance`, `questing/tasks`, `questing/rewards` |
| 5 | party 模型与角色迁移矩阵 | `api/questing/party`, `questing/party` |

### 阶段 2 剩余

`NameCache` 已完成（存储生命周期 + 登录自动更新，见 §4.2c 末尾「`NameCache` 登录消费」）。**只剩 `QuestCache`，目前零实现**（`grep -rn "QuestCache" src/main/java` 只在 `IQuest` 的注释里命中）。它阻塞阶段 5 GUI 与阶段 7 权限，见 §4.3 第 9 项。

**阶段 3**：存档、身份与迁移，已完成，分批次记录在 §4.1–§4.2f 与 §4.3。

**阶段 4**：安全网络最小闭环，**进行中**。S2C 登录同步链路已闭合（含 `quest` 全局定义快照 `5fe7f5b`）；C2S 方向已有完整的变更框架（第 7 项去重接线、第 9 项拒绝限频、第 5 项的 `NbtFieldAllowlist` 接缝均已完成）但生产零业务 handler、权限为 `DENY_ALL`。剩余：第 8 项真实变更（阶段 7/9 的范围）与真实客户端连专服验证。详见 §4.4。

**阶段 5**：只读任务 GUI，**已开始、未完成**。逻辑层（§12.1–12.5）、平台绘制目标与 Screen 生产路径、一个只读任务列表 canvas（§12.7）、唯一打开入口（§12.8）、以及唯一的触发入口 `openQuests` 热键（§12.9，默认 `B`）均已提交；但**整条链路从未在 runClient 中执行过**，游戏内仍然没有显示过一帧。theme/资源域/按钮/滚动条/物品槽、搜索/滚动输入均未做。逐条对表见 §12.6。

**阶段 6–10**：未开始。

---

## 4. 阶段 3 与阶段 4 执行状态

§4.1–§4.3 是阶段 3（存档、身份、迁移，已完成），§4.4 是阶段 4（安全网络，进行中），§4.5 是下一会话首轮动作，§4.6 是已知残余风险。

### 4.1 身份服务（已完成）

`PlayerIdentityService` 批次已实现、提交并经过 Claude 家族异源初审；问题修正后复审结论为 `No blocking issues`。实际文件如下：

- `src/main/java/com/github/postyizhan/betterquesting/platform/api/PlayerIdentity.java`
- `src/main/java/com/github/postyizhan/betterquesting/platform/api/PlayerIdentityResolution.java`
- `src/main/java/com/github/postyizhan/betterquesting/platform/api/PlayerIdentitySource.java`
- `src/main/java/com/github/postyizhan/betterquesting/platform/api/PlayerIdentityService.java`
- `src/main/java/com/github/postyizhan/betterquesting/platform/api/IdentityMappingConflictException.java`
- `src/main/java/com/github/postyizhan/betterquesting/core/identity/DeterministicPlayerIdentityService.java`
- `src/main/java/com/github/postyizhan/betterquesting/platform/fml/MitePlayerIdentityAdapter.java`
- `src/test/java/com/github/postyizhan/betterquesting/core/identity/DeterministicPlayerIdentityServiceTest.java`

已实现语义：规范化后的保守 ASCII 用户名使用固定 namespace 派生 RFC 4122 UUIDv5；旧档真实 UUID 默认隔离，不按用户名或派生 UUID 自动认领；管理员显式 `map`/`merge`/`replace` 才能建立或改变映射，冲突显式报错；`merge` 只能指向已有 legacy 映射。解析结果保留 legacy UUID、identity、source、decision 四字段值语义。MITE adapter 只调用已由 `javap` 验证的 `EntityPlayer.getEntityName()`。

验证：`./gradlew clean build --console=plain` 通过，22 个测试类、156 个测试全绿（0 failure、0 error、0 skipped）；RFC 4122 UUIDv5 向量另经 Python `uuid.uuid5` 核对；异源复审为 `No blocking issues`。（此处的测试数是该批次当时的历史基线，当前基线见「当前真实基线」。）

关键身份契约：MITE 字节码显示 `NetLoginHandler` 只调用 `stripControlCodes`；`ServerConfigurationManager` 在线玩家比较使用 `equalsIgnoreCase`；`SaveHandler` 按原始名称拼接 `.dat`。因此 `Locale.ROOT` 小写折叠是 Windows 存档与在线身份契约，但不能声称它能让大小写敏感文件系统自动兼容两份仅大小写不同的历史存档。规则外运行时名称返回 `UNSUPPORTED_USERNAME` unresolved 结果；管理员 `map`/`merge`/`replace` 操作对规则外名称抛出 `IllegalArgumentException`，两类行为不能混淆。

保留决定：继续使用 `Locale.ROOT` 折叠；用户名下界保持 1 字符，不猜测 3 字符；`PlayerIdentityService` 继续放在 `platform/api`。这些放置与边界均来自 plan.md §4.2 的平台能力接口设计。null adapter 仍以 `<null>` 隔离并报告。

生产映射现由 world-bound `PersistentPlayerIdentityService` 持久化到 `identity/LegacyIdentityMappings.txt`，并把显式管理员决定追加到 `identity/IdentityAudit.log`；重启后会重新加载。只有当前 server owner 的 binding 可用于 identity-keyed 消费，unresolved 结果仍必须隔离。`merge` 只能指向已有 legacy 映射，不能借此创建隐式目标。

#### 已实现的身份解析细节

- MITE `EntityPlayer` 上**没有** `GameProfile`，也没有 UUID 访问器。
- MITE 1.6.4 早于 Mojang 的 UUID 迁移，可验证身份**只有用户名**。
- 上游 `QuestingAPI.getQuestingUUID()` 依赖的类和方法在 MITE 上不存在。
- 派生 UUID 不是真实 Mojang UUID；玩家改名会形成新的逻辑身份，必须由管理员显式映射/合并。
- 导入上游 1.7.10 存档时，档里的真实 UUID 与派生 UUID 之间没有可计算映射，故默认隔离。

### 4.2 `WorldStorage`（已完成）

提交 `feat: 建立世界目录解析与原子写入存储层`。落地文件：

- `platform/api/WorldStorage.java` — 纯写侧边界接口
- `platform/fml/MiteWorldStorage.java` — 世界目录解析与禁用分支
- `core/storage/AtomicFileStorage.java` — tmp → sync → replace 事务
- `core/storage/StoragePaths.java` — 纯 JVM 路径边界守卫
- `src/test/.../core/storage/AtomicFileStorageTest.java` — 12 个测试
- `src/main/resources/betterquesting.accesswidener` — 新增 1 条规则

主代理独立 `javap` 复核得到的字节码事实（全部证实）：

- Forge 的 `DimensionManager` 在 MITE 不可用。
- `MinecraftServer.worldServers` 是 public 数组。
- `World` 有 public `ISaveHandler getSaveHandler()`，无需开放其 protected `saveHandler` 字段。
- `ISaveHandler` 不声明 `getWorldDirectory()`；它声明的是 public `getWorldDirectoryName()` 和 `flush()`。
- 具体类 `SaveHandler` 有 protected `File getWorldDirectory()`。
- 不要用 `MinecraftServer.getFile()` 拼 `saves/<name>`——专服与集成服务器下语义不同。
- `SaveFormatOld.getSaveLoader` 返回 `SaveHandler`，`AnvilSaveConverter.getSaveLoader` 返回继承自它的 `AnvilSaveHandler`。所以 `instanceof SaveHandler` 在专服与集成服正常路径都成立，禁用分支是真防御分支。`SaveHandlerMP` 不继承 `SaveHandler`。

最终实现路径：`worldServers[0].getSaveHandler()` → `instanceof SaveHandler` 检查 → cast → access widener 开放的 `getWorldDirectory()`。规则原文，descriptor 已从当前 mapped JAR 核对：

```text
accessible method net/minecraft/SaveHandler getWorldDirectory ()Ljava/io/File;
```

运行时接线由 `fml.mod.json` 的 `"accessWidener"` 键提供。**该规则已用反转法验证**：移除后编译恰好在两处 `getWorldDirectory()` 调用点报 protected 访问错误。

#### 本批次交叉审核修正的两个 High

审核由 Claude 家族异源审核员完成。**注意这条是旧 harness 时期的记录**（当时主模型中途断连两次，回退链不覆盖运行中断连——教训已抽象进 §2「渠道级失败」，那些渠道名在当前工作流下不存在，不要照着调用）。两条都已修并被测试锁住：

**H1 隐式备份**：初版 `write()` 每次都无条件生成带毫秒时间戳的 `.bak`，永不覆盖也不清理。已核对上游：`JsonHelper.WriteToFile2` 正常保存路径**完全没有备份**，只有 tmp → readback 校验 → move；备份只出现在解析失败（固定名 `malformed_<name>.json`）与版本升级两处。按 dirty-player 模型，每玩家每 autosave 周期新增一个完整副本会直接耗尽磁盘。该批次将 `backup()` 改为显式独立 API。反转验证：加回按时间戳累积的备份恰好 1 个测试失败。当前滚动一份的策略见 §4.3。

**H2 `flush()` 转发 vanilla**：初版转发 `ISaveHandler.flush()`。字节码证实 `AnvilSaveHandler.flush()` = `ThreadedFileIOBase.waitForFinish()` + `RegionFileCache.clearRegionFileReferences()`，即 BQ 一次 flush 会阻塞 vanilla 区块 IO 线程并关闭全部 region 文件句柄——BQ 无权代 vanilla 做这个决定。`SaveHandler.flush()` 本身是空方法体（`0: return`）。现在 `flush()` 只保证 BQ 自身语义，`saveHandler` 字段已删除（顺带解除对 `MinecraftServer` 对象图的强引用）。

#### 已知未做，接线时必须处理

- **无 readback 校验**。上游 move 前会把 tmp 重新 `GSON.fromJson` 解析一遍，失败则放弃替换。当前只有 TODO 注释，钩子位置留给 serializer 批次决定。
- **`WorldStorage` 是纯写侧**。上游加载路径需要 read/exists/list/delete（`SaveLoadHandler` 要读 6 个文件并列 `QuestProgress/` 目录）。补读侧时会改接口，越晚接线越贵。
- **`MiteWorldStorage` 是世界生命周期绑定对象**，不能静态缓存。集成服务器每次进入世界都新建 server 与 save handler，缓存会让第二个世界继续写第一个世界的目录。且 `worldServers` 只在 `loadAllWorlds` 中赋值，在 world load 前调用 `resolve()` 会**永久固化为禁用**，无重试路径。
- **路径守卫只做词法 `normalize()`**，不解析符号链接。`betterquesting/` 下的符号链接可绕出目录。一旦 `relativePath` 来自客户端数据包，必须改成白名单或 `toRealPath()`。
- **`MiteWorldStorage` 的真实游戏集成仍未运行验证**。`MiteWorldStoragePathTest` 已覆盖 world-root/data-directory 分流、注入式 production adapter 和以 Minecraft 类型替身执行 mapped overload；真实 `MinecraftServer`/save handler 初始化及禁用分支仍未做端到端测试。
- **POSIX 权限未实测**。已改回上游的 `FileOutputStream` 建 tmp（走 umask）而非 `Files.createTempFile`（owner-only 0600），但结论来自 javadoc 推断，需 Linux smoke test。

### 4.2b `WorldStorage` 读侧与追加写（已完成）

提交 `feat: 补齐世界存储读侧枚举与追加写能力` 与 `fix: 追加写分帧隔离崩溃残片并补齐审计日志读侧`。这是为下一批次的追加审计做的前置。`core/storage/WorldDataStorage.java` 是纯 JVM 实现，`MiteWorldStorage` 只做委派。

新增接口：`exists`、`read`、`readLines`、`list`、`delete`、`appendLine`。七个入口全部经 `StoragePaths.resolveWithin`，逃逸与绝对路径各有一个覆盖全部入口的测试。

#### 交叉审核修掉的 Blocker：追加写会产生伪造审计记录

初版 `appendLine` 只做纯追加。崩溃残片 `incomplete` 后追加 `next` 得到 `incompletenext`——一条语法完整、读侧无法识别为残缺的行。对审计日志而言等于允许伪造条目。修法三件套，缺一不可：

1. **LF 分帧守卫**：已有非空文件末字节不是 LF 时先补一个 LF，残片因此独占一行。
2. **写循环**：`while (buffer.hasRemaining()) channel.write(buffer)`，不再假设单次 write 写完。
3. **truncate 回滚**：记录打开时 `channel.size()`，写入或 force 失败时截回，回滚失败用 `addSuppressed` 附加而不掩盖原异常。

**分帧守卫只保证隔离，不保证识别。** 残片独占一行后仍是一条"完整"的行，`readLines` 无法判断它是垃圾。所以下一批次的**审计记录格式必须自校验**，解析器必须拒绝不合法的行。这条已写进 `appendLine` 与 `WorldStorage` 的 javadoc，不要指望存储层替你识别。

#### 由主代理实测锁定的 NIO 边界（Windows / Java 17）

- `FileChannel.open(path, APPEND, READ)` 抛 `IllegalArgumentException`，两选项不能组合。所以末字节检查必须先开独立 READ channel 再开 APPEND channel。这中间有 check-to-append 竞态，只在同路径串行化前提下安全。
- APPEND channel 上 `position()` 与 `truncate(long)` 均可用（实测 4 字节截到 2 字节内容正确），所以回滚方案可行。
- `Files.newInputStream(目录)` 抛 `AccessDeniedException`（**不是** `NotDirectoryException`）；`Files.newInputStream(普通文件/子路径)` 抛 `NoSuchFileException`；`Files.list(普通文件)` 抛 `NotDirectoryException`；`deleteIfExists(空目录)` 返回 true 并真的删掉。

第 3 条导致两个真实缺陷已修：`read` 里的 `NotDirectoryException` catch 是死代码，而"路径中间段是普通文件"会被静默转成 `Optional.empty()`，把"存储布局损坏"报告成"数据不存在"；`delete` 会静默删空目录。

**Linux 上第 3 条的异常映射未实测。** `NoSuchFileException` 在 Linux 可能是 `FileSystemException: Not a directory`。部署到 Linux 前应复跑探针。

#### 与上游的有意偏离

上游 `JsonHelper.ReadFromFile` 用 `contains(".DS_Store")` 和 `contains("malformed_")` 在**读取阶段**跳过文件（注意是 contains，不是前缀匹配）。移植端没有对应的读侧跳过层，所以把这两个 contains 过滤合并进了 `list` 枚举边界。否则从 1.7.10 迁移来的世界里已有的 `malformed_<uuid>.json` 会被当成正常玩家进度去解析。

#### 已知未做

- **无父目录 fsync**。Java 无跨平台方案，Windows 尤其做不到。`appendLine` 新建文件后目录项持久性取决于文件系统；`AtomicFileStorage` 的 `Files.move` 同理。javadoc 已把承诺降级到与实际一致，不要再声称 forces to stable storage。
- **无短写/force/truncate 故障注入测试**。`WorldDataStorage` 直接开真实 `FileChannel`，没有可注入的 seam。加抽象会扩大批次范围，故只做了真实文件系统端到端覆盖。
- **同路径并发无内部锁**。两个类的 javadoc 都声明必须在服务端主线程调用或由调用方串行化。上游靠 `BQThreadedIO` 单线程队列做这件事，移植端取消了那层队列却没有替代物。若下一批次要从网络线程写审计，必须改成按路径加锁。
- `list` 的 `Files.isRegularFile` 会把 stat 失败当作非普通文件静默省略，上游则会交给读取阶段并至少记日志。已在 javadoc 登记。

### 4.2c 身份映射持久化与追加审计（已完成）

提交 `feat: 持久化身份映射并建立自校验追加审计`。这是 §4.3 第 2 项。

落地文件：`core/identity/` 下 `IdentityRecordCodec`、`IdentityRecordFields`、`IdentityRecordFormatException`、`FramedLines`、`IdentityAuditOperation`、`IdentityAuditRecord`、`IdentityAuditReport`、`IdentityRecordRejection`、`IdentityAuditLog`、`LegacyMappingStore`、`CorruptIdentityMappingException`、`PersistentPlayerIdentityService`；`core/storage/DirectoryWorldStorage`；`platform/fml/ServerIdentityContext`。`DeterministicPlayerIdentityService` 新增 `restoreMappings` 与 `requireDerivedIdentity`，`MiteWorldStorage` 改为委派 `DirectoryWorldStorage`，`CommonBootstrap` 接线 bind/retire。

**格式是纯文本自校验行，不用 JSON**，因此完全不碰 Gson 2.2.2 的限制。审计日志 `identity/IdentityAudit.log` 为 magic `BQIDAUDIT1` 加 10 个 `|` 分隔字段，末字段 CRC32；映射文件 `identity/LegacyIdentityMappings.txt` 为 `BQIDMAP1|<recordCount>|<crc32>` header 加逐条 `BQIDMAPREC1|...`，按 legacy UUID 排序以保证字节稳定。校验六道：字段数、magic、校验和、转义合法性、字段规范形式、重编码一致性。header 记录数校验是**整行删除唯一的检测手段**，逐行校验和查不出这种篡改。

基线：28 个测试类 **239** 个测试全绿。

#### 异源审核修掉的两个 Blocker

reviewer 用 Claude 家族，两条都是 writer（GPT 家族）自查没发现的，再次印证同源盲区。两条都由主代理独立核实后修掉并用反转法 1:1 归因。

**Bk1 审计序列号在「完整记录仅丢失末尾 LF」后被重用**。危险残片不是截断记录（那些必然栽在字段数检查上），而是校验和完全合法、只缺末尾 LF 的完整记录——正是 `appendLine` 分帧守卫存在的那个场景。后果链：重启时该行进 rejections、`highest` 跳过它 → 下次写入重用同一序号 → `appendLine` 补的 LF 恰好把残片终结成合法行 → 此后每次读取都接受崩溃期那行、**永久拒绝新写入的合法记录**。快照里有该映射，审计日志却永远不展示它。一次掉电即可触发，无需篡改。现 `initializeSequenceFromStorage` 一并遍历 `rejections()` 并用 `lenientSequence` 从被拒行解析序号。反转验证：恰好 1 个测试失败。

**Bk2 `restoreMappings` 不校验 identity UUID 与用户名的派生一致性**。`<bob 的派生 UUID> | "alice"` 可零拒绝加载，进度按 identity UUID 记到 bob 名下而所有界面显示 alice；自映射同样被接受。可达路径除手改文件外还有两条：后续 writer/迁移工具构造出不一致的字段对；**派生规则（namespace 或折叠规则）一旦变更**，旧文件静默保留旧 UUID 而 `resolveUsername` 返回新 UUID，同一玩家裂成两个身份——现在这种情况会显式报错而非静默，属破坏性存档格式变更，需显式迁移。现新增 `requireDerivedIdentity` 做跨字段校验。反转验证：恰好 2 个测试失败。

多对一映射**仍然接受**，因为 `mergeLegacy` 不调 `requireUnusedIdentity`，它是合法产物（已核实上游行为）。自映射也保留，理由是只在读路径拒绝会让 `mapLegacy` 接受的映射在重启后无法加载。

#### 同批修正的测试缺陷

三处测试把 `test_player` 的派生 UUID `536d10cf-c585-5a3e-9060-f818e26945f6` 当作 `alice` 的身份。主代理用 Python `uuid.uuid5` 以代码里的 namespace 独立验算：`test_player` → `536d10cf…`、`alice` → `defc59df-21a5-5a2d-b766-35e73bfb50ec`、`bob` → `e30601a1-c438-5ade-af4d-f7e0d601a30f`。这批 round-trip 测试**依赖 Bk2 的缺陷才通过，把缺陷固化成了规范**——修好 Bk2 后它们会变红。这是反转法查不出、只有异源审核能发现的那类问题，与 §1 记录的 `appendLine` 案例同源。`DeterministicPlayerIdentityServiceTest` 里配 `test_player` 的三处用法本来就对，未动。

#### 已知未做

- **写序缺口**：审计 append 先于快照 save。审计失败回滚内存；快照失败但审计已成功时内存已应用、审计有记录、磁盘陈旧，抛 `UncheckedIOException`，调用方吞掉即内存/磁盘分歧。选这个方向是因为反序会让崩溃窗口产生「无审计记录的已应用变更」。下一次成功 mutation 会整份重写快照，分歧可自愈。
- **`ServerIdentityContext` 的纯 JVM 生命周期测试源码覆盖**：不同临时 world store、同 world 重启加载、`retire(A)` 后 `bind(B)` 的 clean rebind、matching-owner retirement、引用身份所有权、旧 owner 的 stale retire 与 bind 均不清除/替换新 binding、不同 owner 的损坏存储 bind 在加载前被拒且保留新 binding，以及同 owner 加载失败后保持 unbound。实际 `MinecraftServer` storage resolution、RIC server-started 是否确实在 `loadAllWorlds` 之后触发、world delete/unload 与 server stop callback 的运行顺序仍**未经 runtime smoke 验证**。
- **header-only 且 `count=0` 的文件与合法空快照字节完全相同**，从新世界复制一个过来即可静默清空全部映射并绕过 CRC。reviewer 建议启动时按 sequence 重放审计得净效果与快照对账——这也是目前审计日志唯一能发挥作用之处，否则它是只写的。
- CRC32 只防意外损坏与截断，**不防篡改**，对有文件写权限者无效。
- 无并发测试。靠 `synchronized` 加 javadoc 声明主线程；`WorldStorage` 仍无按路径内部锁。
- Linux 未测，异常映射可能与 Windows 不同。

#### `NameCache` 登录消费（已完成）

RIC `PlayerLoggedInEvent` 现会通过 `MitePlayerIdentityAdapter` 解析玩家，并只在 `ServerPlayer.mcServer` 同时匹配当前 identity binding 与可写的 `NameCacheLifecycle` binding 时更新 `NameCache`。key 是规范化用户名派生的 identity UUID，value 保留玩家本次报告的原始大小写；已有 `isOP` bit 原样保留，不从 MITE 权限 API 推断。规则外名称只记录 warning 并跳过，不生成 fallback UUID、不修改 identity mapping。更新不立即写盘，沿用既有 world save/server stop 路径持久化。

纯 JVM 测试覆盖 UUID/key、大小写、幂等、OP 保留、规则外隔离、binding/写禁用 gating，以及 world save 后重启加载。剩余风险仅是 runtime smoke：RIC 登录事件是否在目标整合环境按预期触发、回调与 server/world 生命周期的实际时序，以及映射后的 `ServerPlayer.mcServer` 所有权检查尚未在游戏内验证。

### 4.2d JSON 序列化层（已完成）

提交 `feat: 建立 NBT 与 JSON 互转层并接入替换前 readback 校验`。这是 §4.3 第 3 项的序列化部分。

落地：`core/storage/json/` 下 `NbtJsonCodec`、`JsonDocuments`、`JsonDocumentStore`、`JsonSchemaFields`、`MalformedJsonDocumentException`、`NbtJsonDiagnostics`；`NbtNumbers` 从 `api/properties/basic/` 移到 `api/util/` 并公开（git 识别为重命名）；`NbtCompat` 新增 `sortedKeys`/`elements`；`AtomicFileStorage` 补 readback 钩子。基线 **31 个测试类 292 个测试**全绿。

#### 上游类型标记约定（存档兼容基准，证据 `NBTConverter.java:202-319`）

- `format=true`：compound 每个 key 编码为 `"<key>:<tagId>"`（`:272`），key 先经 `TreeSet` 排序（`:267`）；**list 不再是数组而是对象**，元素 key 为 `"<index>:<tagId>"`（`:221-225`）。
- **上游有两套写侧，格式基准取哪套要分清**：`JsonObject` 版（`:202/:262`，带 `:267` 的 TreeSet 排序）只被 `/bq_admin default` 导出命令（`QuestCommandDefaults.java:208/255/272/320/343`）和 `bq_standard` loot（`LootSaveLoad.java:47`）使用；**真实存档写侧走的是流式 `JsonWriter` 版**（`:139/:182`），`SaveLoadHandler.java:314/341/349/357/369` 写 QuestDatabase/Parties/NameCache/Lives 全部经它，而它在 `:185` 直接遍历 `func_150296_c()` **不排序**。故"TreeSet 排序是存档格式约定"是错的，排序只是导出命令的行为；我们两条路径都排序属 §4.2d 记录的有意偏离，因 JSON 成员顺序无语义、上游读侧 `:289` 按 `entrySet()` 遍历且 `setTag(key,…)` 与顺序无关。
- **上游真实存档的 compound 键序不只是"未排序"，而是不确定**（javap 核实，非推测）：`NBTTagCompound.tagMap` 声明类型为 `java.util.Map`，但两个构造器均 `new java/util/HashMap`，故 `func_150296_c()` = `tagMap.keySet()` 是 hash 序。推论有两条硬约束：(a) **多 key compound 不存在字节级上游基准**，任何断言精确序列化字符串的测试只在验证我方约定，不构成上游兼容性证据，不得如此宣称；(b) 差分/预言机测试比对 compound 必须按解析后结构比，比字符串会假失败。我方 TreeSet 排序因此不是引入分歧，而是把本就无契约的顺序收紧为确定值。
- **list 索引数字被读侧丢弃，顺序靠成员次序承载**（继承上游缺陷，非我方引入）：两侧读 list 都只解析 id 后缀、按 `entrySet()` 出现顺序 `appendTag`（上游 `:377-389`，我方 `NbtJsonCodec.java:352-365`），不看索引数字。写侧按自然循环序 `0,1,2…` 输出、Gson 保序，故自产文件正确；但 ≥10 元素的 list 一旦被外部工具按字典序重排 key（`"10:4"` 排到 `"1:4"` 与 `"2:4"` 之间），元素会**静默乱序且无任何报错**。改为按索引数字排序会在上游自己能读的文件上与上游分歧，故保持原样，风险由 `NbtJsonCodecTest` 的 `listIndicesPastNineKeepNaturalOrderNotLexicographicOrder` 与 `lexicographicallyReorderedListKeysSilentlyPermuteElements` 两例钉住。
- `format=false`：裸 key（`:274`）、普通数组（`:230-238`），类型信息丢失。
- 数值 tag（id 1..6）一律 `JsonPrimitive`（`:207-209`）；`NBTTagByteArray`/`NBTTagIntArray` **无论 format 都是普通数组**（`:240-255`），类型只能靠外层后缀恢复。
- null 或不识别类型返回空 `JsonObject`（`:203-205`、`:256-258`）。

**类型后缀必须按最后一个冒号切分**，上游 `:300` 用的就是 `key.lastIndexOf(':')`。不能改成首个冒号：属性 key 自身含冒号，`"betterquesting:editmode:1"` 必须切成 `betterquesting:editmode` 与 tagId `1`。上游 `:305-312` 的怪异分支（后缀解析失败时只在 `tags.hasKey(key)` 为真才 `continue`，否则以 `id=0` 落回裸 key）已复刻，以保证读上游存档行为一致。

#### 平台差异

上游 `:267` 用 `func_150296_c()` 取 key 集合，**MITE 的 `NBTTagCompound` 没有任何 key-set 方法**，只有返回裸 `Collection` 的 `getTags()`（`tagMap.values()` 活视图）。MITE 上枚举 key 的唯一路径是遍历 `getTags()` 再对每个 `NBTBase` 调 `getName()`（已 javap 核实为 `public final String`）。上游 `:409`、`:518-531` 反射访问 `NBTTagList.tagList`，MITE 有 public `tagCount()`/`tagAt(int)` 可直接用（javap 核实 `tagList` 为 private `java.util.List`，构造器 `new ArrayList`；无参构造器置 id=9、name=`""`；`setTag` 先调 `NBTBase.setName(key)` 再 `Map.put`）。

**javap 探针只能打重映射后的 loom 中间 jar。** 两个位置都有可用的中间 jar（本轮实测存在），不要手打路径，用下面的命令定位：

```sh
# 用户级 Gradle 缓存（首选）
find ~/.gradle/caches/fml-loom/minecraftMaven -name '*.jar' | grep intermediate
# 项目级 loom 缓存（备选，hash 目录名会随构建变化）
find .gradle/loom-cache/minecraftMaven -name '*.jar'
```

首选路径形如：

```
~/.gradle/caches/fml-loom/minecraftMaven/net/minecraft/minecraft-merged-empty-intermediate/
  1.6.4-MITE-loom.mappings.1_6_4_MITE.layered+hash.1614893260-v2/
  minecraft-merged-empty-intermediate-…-v2.jar
```

打原始 `~/.gradle/caches/fml-loom/1.6.4-MITE/1.6.4-MITE.jar` 或同目录的 `minecraft-merged.jar` 会得到空输出：原始 jar 是**混淆**的（7208 个 `a.class`/`aa.class` 形态的条目），按名字 grep 或 javap 全部零命中，而**零命中不构成"MITE 没有该能力"的证据**——这个坑已踩过两次（`NBTTagCompound`、`fluid`）。

`docs/platform-probes.md` §证据基线 里写的是项目级路径 `.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-676ab05589/...`，与这里指的是同类中间 jar 的不同副本，不是两套证据；两处都有效，但目录里的 hash 段会随构建变化，所以永远用 `find` 定位而不是复制路径。

#### `fallbackTagId` 不复刻数组扫描是**安全**的（上游该扫描是死代码）

上游 `:474-508` 的 `fallbackTagID` 看似对 `JsonArray` 扫元素定类型（全落 byte → `7`，全落 int → `11`，否则 `9`），但 **`:510` 的 `tagID = 9;` 位于循环闭合（`:508`）之后、`isJsonArray()` 分支之内，无条件执行**，把扫描结果全部覆盖。故上游所有 `JsonArray` 一律解析为 tagID `9`，那 30 行扫描是死代码。我方 `NbtJsonCodec.fallbackTagId` 直接 `return TAG_LIST` 与之逐位等价，属安全偏离（省掉死代码），非行为分歧。

**不要"修"它。** 复刻扫描会让我方在上游产出 `NBTTagList` 的地方产出 `NBTTagByteArray`/`NBTTagIntArray`，反而制造真分歧。曾有一轮误判此处为"静默丢数据的不安全偏离"（commit `5f9026a`），错因是只读 `:454-470` 与尾部片段、把 `:510` 当成空数组分支；`NbtJsonCodecOracleDiffTest` 的差分已证明两侧此路径一致。

可达性（顺带核实，结论仍有效）：上游全仓 **23 个调用点（11 个 `JSONtoNBT_*` + 12 个 `NBTtoJSON_*`）一律传 `format=true`**，无任何 `format=false` 调用者，故 plain 方言在上游是死代码——这解释了 `:167-171` 缺 `endArray()` 为何能潜伏至今。`fallbackTagId` 在 `format=true` 下仍可达（经 `:305-312` 后缀解析失败落回 `id=0`，即手改档）。

#### `format` / `build` 上游语义（已由主代理独立核实）

- **`format`** = `"3.1.0"`，定义在 `BetterQuesting.java:57`。只写在 `QuestCommandDefaults.java:207`、`:342`、`SaveLoadHandler.java:307`，**全仓无读取点**——上游没有任何 format 版本分支，它纯粹是标记。移植端原样保留。
- **`build`** 写在 `SaveLoadHandler.java:309`、读在 `:197`，是上游**唯一**的版本分支：`equalsIgnoreCase` 不匹配时把五个数据库复制进 `backup/<storedVersion>/`。因为只有 `saveConfig` 写它，默认任务包只有 `format` 没有 `build`，所以**缺失 `build` 必须视为需要升级**。
- **`mitePortFormat`** 新增，值 `"1"`，仅在移植端布局变更时递增；缺失即表示文件由上游写出。

#### Gson 2.2.2 的数值陷阱（新发现）

`LazilyParsedNumber.intValue()`/`longValue()` 回退到 **`BigInteger`** 而非 `BigDecimal`。因此解析出的 `"count:3": 1.5` 或 `"count:4": 1E3` 会**抛异常**而非截断，codec 把该成员降级为空字符串 tag、**值丢失**。上游 `instanceNumber` 同样失败，故未"修"（修了会让移植端写出的文件与上游分歧）。推论：`1E3` 不含小数点，`fallbackTagId` 会判成 long 然后丢值，**手工编辑这些文件时不能用指数记法**。

#### 已知未做

- **生产接线状态**：`JsonDocumentStore`/`JsonSchemaFields` 已由 B4.1-B4.6 接入各数据库生命周期；严格 completion-only 的旧 `QuestProgress.json` copy migration 也已接入生产启动路径并永久保留原件，见 §4.3。带 task progress 或无法证明无损的数据仍会 fail closed，完整 task-bearing 迁移语义尚未实现。`stamp(root, build)` 的 build 串仍靠参数传入，因为还没有解析 mod 版本的途径（上游用 `Loader.instance().activeModContainer().getVersion()`，需要 FML 侧 supplier）。
- **从未用真实上游 1.7.10 世界写出的 `QuestDatabase.json` 验证过**。往返只在自产文档上证明，格式规则逐条对着上游行号复刻。这是唯一能闭合兼容性声明的检查，缺 1.7.10 世界做不了。
- `format=false` 下 byte[] 与 int[] 真正不可区分，都降级为 long list。
- quarantine 是 copy 而非 move（与上游一致），重复失败会覆盖上一份隔离副本；且用 `writeAtomically` 复制会整文件进内存。
- `NbtJsonDiagnostics.IGNORE` 是默认，异常在游戏内目前静默，需平台接线传入 logger。
- `mitePortFormat` 无迁移分支，`readMitePortFormat` 生产未用。

#### 有意偏离上游

streaming 路径也排序 key（上游 streaming 走 1.7.10 `HashMap` keySet 无序，而 `SaveLoadHandler.java:314` 用的正是 streaming 路径，故上游实际产出是 hash 序；JSON 成员顺序无语义，上游仍可读）；plain 模式的 list 补上 `endArray()`（上游 `:166-171` 调了 `beginArray()` 却从不 `endArray()`，会让其后每个 tag 错位，因唯一 streaming 调用方传 `format=true` 而潜伏）；`fallbackTagId` 不复刻上游 `:474-510` 的数组扫描（扫完在 `:510` 无条件覆盖为 `9`，不可观测）；非 object 文档拒绝而非静默返回空（上游对空文件返回 null 并让调用方走默认值，会让截断的数据库在下次保存时被空库替换）；null NBT 载荷降级为空值（MITE 单参构造器留 null，1.7.10 不可达）。

### 4.2f B3 golden fixture 套件（已完成）

本批次只新增测试与资源，不接线生产数据库，也不实现 `LegacyQuestImporter`、网络、GUI 或 Fluid Task。资源总数为 **33**：`fixtures/database/` 13 个（4 个空数据库、典型任务库/任务线与 parties、旧单文件和分玩家进度、缺失 item/entity/dimension/fluid placeholder 各 1）；`fixtures/malformed/` 18 个；`fixtures/lenient/` 2 个。超大输入不提交多 MB 文件：测试生成 250,000 元素（约 1.6 MB）数组并验证往返，另以 20,000 层嵌套记录 Gson 2.2.2 的拒绝/栈溢出边界；当前生产 codec 没有字节大小上限，因此这不是“超限文件被生产代码拒绝”的兼容性声明。

字段证据来自仓库内 `BetterQuesting-master` 1.7.10 源码：`SaveLoadHandler` 的文件/根键和流式 `NBTConverter` 路径；`QuestDatabase`、`QuestLineDatabase`、`QuestInstance`、`TaskStorage` 的 ID/进度形状；`TaskRetrieval` + `BigItemStack.writeToNBT` 的 `id`/`Count`/`Damage`/`OreDict`/`tag`；`TaskHunt` 的 `target`/`targetNBT`；`TaskLocation` 的 `dimension`/坐标；`TaskFluid` 与 `JsonHelper.FluidStackToJson` 的 `FluidName`/`Amount`/可选 `Tag` 及 `ignoreNBT`/`consume`/`groupDetect`/`autoConsume`。缺失内容测试只验证 codec/oracle 的不透明保留，不实例化目标平台对象、不静默替换。

`DatabaseFixtureTest` 对 13 个文件逐一做 JSON→NBT、NBT→JSON oracle 差分和往返；compound 按结构比较而非字符串成员顺序，list 按自然索引顺序比较。所有 fixture 都是按源码字段手工构造，仓库没有可运行的真实 1.7.10 世界导出物；因此明确为**未由真实运行产物验证**，不能声称字节级上游兼容。真实上游 `QuestDatabase.json` 世界写出仍是未闭合风险。

### 4.3 存档/迁移剩余

第 1、4 项已完成（见 §4.2）；读侧与追加写前置已完成（见 §4.2b）。以下项目均未完成，不得在后续报告中声称已落地：

1. ~~完成 `WorldStorage` 世界目录解析及所需 access widener 或 invoker/accessor。~~ 已完成。
2. ~~持久化身份映射并建立追加审计；迁移报告必须记录身份来源和管理员决定。~~ 已完成，见 §4.2c。
3. 序列化层与字段语义已完成，见 §4.2d；剩余部分是把 codec 接到各数据库的读写路径（批次 B4）。
4. ~~实现原子文件写入与带时间戳备份。~~ 已完成，但备份改为显式调用而非每次写入隐式生成（对齐上游，见 §4.2 H1）。替换前的 readback 校验已于 §4.2d 补齐。
5. ~~建立 JSON/NBT golden fixture：空库、典型任务线、旧单文件进度、分玩家进度、缺失物品/实体/维度/**流体**、损坏/截断/超大文件。~~ B3 已完成，见 §4.2f：13 个 database fixture、18 个 malformed、2 个 lenient；超大输入为生成式压力样本，当前生产 codec 无字节大小上限。

流体一类不可跳过，已核实：上游存在 `bq_standard/tasks/TaskFluid.java`、`api/placeholders/FluidPlaceholder.java`、`api/questing/tasks/IFluidTask.java`，共 17 个文件引用 `FluidStack`/`FluidRegistry`，所以**真实上游存档里可能带流体任务数据**。序列化形状（`TaskFluid.java:70-81`）：`requiredFluids` 是 compound 列表，每项由 Forge `FluidStack.writeToNBT` 写出（`FluidName` 字符串 + `Amount` int + 可选 `Tag` compound），同层还有 `ignoreNBT`/`consume`/`groupDetect`/`autoConsume` 四个 boolean；进度侧 `data` 是 TAG_INT 列表（`:124`）。`FluidStack` 是 Forge 类型而 MITE 无 Forge，故阶段 3 对流体只能**不透明保留 + placeholder + 迁移报告**（对应 `plan.md` 工作项 9），不得静默替换成其他物品，语义解析留待后续阶段。

**探针方法警告**：不要用 `unzip -l 1.6.4-MITE.jar | grep -i fluid` 之类按名字搜 jar 来判断平台是否支持某概念。该 jar 是**混淆**的（条目形如 `a.class`/`aa.class`/`aaa.class`，7208 个文件），任何可读类名都搜不到，零命中不构成"不存在"的证据。同样的坑先前在 `NBTTagCompound` 上踩过一次，见 §5.2 与记忆条目。
6. ~~实现 `LegacyQuestImporter`；旧 `QuestProgress.json` 转换为逐玩家文件后必须保留原件。~~ 已完成；实现为 `LegacyQuestProgressImporter` 的 completion-only copy migration，原件永不删除，协议和限制见下文。
7. ~~周期 autosave、world save、server stop 均触发 flush；server stop 必须等待待处理 I/O 完成。~~ 已完成。`MinecraftServerLifecycleMixin` 在 `saveAllWorlds` 的 RETURN 与 `stopServer` 的 HEAD 注入，转发到 `CommonBootstrap.onWorldSave` / `onServerStopping`；周期 autosave 与显式 world save 都经 `saveAllWorlds`，故一个 seam 覆盖两者。settings、questDatabase、questProgress、partyManager、nameCache、lifeDatabase、questLoot 七条生命周期均已接线并带 `isRetryOnWorldSave` 重试语义。「等待待处理 I/O」这一条是**结构上满足**而非另做了 join：`AtomicFileStorage` 是同步写（见 §6 偏离表），没有异步队列可等。若后续为性能引入异步写，必须同时让 `WorldStorage.flush()` join 该队列，否则 stop 会静默丢数据。运行时触发时序仍未做游戏内 smoke 验证。
8. 目标平台缺失物品、实体、维度等内容时生成 placeholder 和迁移报告，不得静默替换成其他内容。
9. `NameCache` 的存储生命周期与登录自动更新已接回；仍需接回 `QuestCache`。`IQuestSettings.canUserEdit` 的 OP/编辑权限策略尚未处理，不能让网络/GUI 假设权限检查已存在。

`QuestLoot.json` 在阶段 3 **只做识别、备份/损坏证据留存和不透明保留**；语义解析仍属于阶段 7 的 LootRegistry。B4.6 的存储威胁模型与本 mod 其余基于路径的 world persistence 一致：宿主进程和本地用户受信任。操作开始时已经存在的意外 symlink/reparse point、非常规 source、恶意文件 bytes、截断、超限、深度攻击、普通 I/O 失败、命名碰撞和部分写入属于范围内；恶意本地参与者在操作期间并发替换父目录、junction 或预留文件不属于范围内。实现不会也不得声称父路径遍历 race-free。

#### `QuestProgress.json` completion-only copy migration（已完成）

迁移入口在 progress load 之前运行，但 quest database 必须已经加载；现有启动顺序仍是 `loadQuestDatabases` 后 `loadQuestProgress`。world save 与 server stop 仍先落 progress 再落 database，未改变两处顺序约束。legacy UUID 原样保留，不做用户名、在线身份或 identity mapping 推断。

识别先从 canonical BetterQuesting data root 直接捕获最多 8 MiB + 1 byte 的 source，要求 root/source/既有 marker/backup/output directory/output 都是 non-symlink、non-reparse 的预期类型，并在操作开始时验证 canonical containment。捕获前后复验 source/root identity。bytes 使用 REPORT 模式严格 UTF-8 decode，再由 strict `JsonReader` 做最大 128 层的结构解析；comments、单引号、unquoted token、trailing comma、重复 raw member、typed-key conflict、非连续 list index、非 canonical number，以及 string value/member name 中的 unpaired UTF-16 surrogate 都在 NBT 转换前拒绝；合法 surrogate pair 保留。legacy 根必须没有 canonical `mitePortFormat`，且只能有 `questProgress:9`；每条 quest 只能有一个 `questID:3` 或完整 `questIDHigh:4` + `questIDLow:4`、必需的 `completed:9` 和 `tasks:9`。current/future canonical `mitePortFormat:8` 保持 `BLOCKED`，不进入 legacy 分支。

自动转换只接受 tasks 为空且每条 quest 至少有一个 canonical UUID completion owner 的记录。重复 quest ID、同 quest 重复 completion UUID、case-variant UUID、dual quest ID、unknown quest、越界/非 integral 数值均拒绝。root/quest 层任何 opaque 字段以及 empty completion quest 都无法证明归属，故 `BLOCKED`；不会把它们复制给所有玩家。completion 内的 owned opaque 字段只有在其完整 typed NBT 形状可无损转换时才保留；byte/short/int/long、string、compound、formatted list、byte[] 和 int[] 有逐值范围检查，float/double 因不能证明十进制 JSON 到 binary NBT 的精确性而拒绝。已验证的 legacy numeric quest ID 会先用当前 `QuestDatabase` 已知映射解析，再只写 `questIDHigh:4`/`questIDLow:4`，生成文件不残留冲突的 `questID:3`。初次迁移最多生成 4096 个 player files、总计 64 MiB，marker 最多 1 MiB；每个 planned player document 先在 8 MiB bounded buffer 中完整序列化，等于 8 MiB 可发布，多 1 byte 即在创建 backup/output/marker 前 fail closed。

固定 artifact 位于同一 data root。原件 `QuestProgress.json` 保留，原字节副本为 `QuestProgress.json.legacy-migration.bak`，prepared marker 为 `QuestProgress.legacy-migration.prepared`，complete marker 为 `QuestProgress.legacy-migration.complete`，live split outputs 位于 `QuestProgress/<canonical-uuid>.json`。prepared marker 记录 source/backup digest 和初始 split plan。迁移创建的 marker、backup 和 output 均先以 `CREATE_NEW` 写临时文件，再同步文件、在同一文件系统以 `ATOMIC_MOVE` 发布，最后在 provider 支持时同步父目录。complete marker 最后发布。

startup 忽略保留的 source 前，严格校验 source、prepared marker、原字节副本以及 complete marker 中每个 live output 的 path/size/SHA-256。完成迁移后，摘要变化的玩家文件只有通过下方的损坏恢复流程才能更新清单，仍可解析的外部改写继续 `BLOCKED`。仅有 valid prepared marker 的 partial transaction 会在 startup 恢复：exact artifact 复用，缺失或 digest 不符的 transaction-owned partial artifact 从仍验证通过的 source 重建，然后发布 complete。ordinary failure 尝试逆序清理；第一次 cleanup delete/sync 失败即停止删除更早的 recovery dependencies，suppressed exception 与 prepared marker/backup/source/尚存 outputs 一起保留。若 complete marker 的 rollback delete 失败，则不再删除它依赖的 outputs/backup；restart 要么完整验证该 complete state，要么确定性 fail closed。若断电只留下尚未发布的 prepared temp，无法证明该 collision 属于本次事务，startup 有意 `BLOCKED`，不自动删除。

迁移完成后的正常 player save/delete 在无 dirty window 时复验 source/prepared/backup/current complete 与全部现有 output digest。写前先 bounded-serialize 并记录本 lifecycle 准备发布的 player digest；写后刷新会 canonical-parse 旧 complete marker，把每个 non-dirty live output 与旧 manifest 比较，并要求每个 dirty output 精确等于本 lifecycle 已知 save digest 或已知 delete。refresh 失败后的 retry 仍执行同一比较，故不能顺带认可其他玩家的外部修改、删除或新增；随后才 sync `QuestProgress/`，并以 file fsync + required atomic replace + root-directory sync 刷新 current complete marker。因此后续 restart 仍逐 output 验 digest。若进程在 live file 已变更而 complete marker 尚未刷新时终止，startup 有意 fail closed，不把无法区分的合法更新与篡改自动归类；只有同一仍存活 lifecycle 持有上述 known dirty state，才能安全 retry。原件和 exact backup 始终存在，故该窗口不丢 legacy source，但 lifecycle 消失后可能需要管理员确认。

运行证据仅覆盖 macOS + Java 17 default provider。directory fsync 在 Windows 分支跳过，在其他 provider 只忽略明确的 `UnsupportedOperationException`；Windows/junction 行为未做运行测试。trusted-local-host 模型与 QuestLoot 相同：操作期间恶意本地并发替换路径不在范围内，也不声称 race-free containment。SHA-256 marker 是完整性/状态一致性校验而非针对受信任本地管理员的认证，未使用 secret 或 MAC。

#### `QuestLoot.json` opaque recognition（已完成）

生产路径使用 Windows/macOS 默认 Java provider 均提供的普通 NIO API：立即把非符号链接 world root 解析为 canonical root，确认固定的直接子项 `QuestLoot.json` 仍受该 root 包含，以 `NOFOLLOW_LINKS` 读取属性并只接受 regular file。source channel 优先以 `READ + NOFOLLOW_LINKS` 打开；provider 不支持该 open option 时才退回 `READ`，并在打开前后按上述 trusted-local-host 模型复验 source/root identity。B4.6 的这套实际路径实现只在 macOS/Java 17 上做过运行测试；Windows 分支只使用可移植 API 并保留 provider fallback，但本轮未在 Windows 上运行，不能把旧的 Windows 追加写探针当成这条路径的运行证据。每次 lifecycle/start 只捕获一次 immutable bytes，最多读取 8 MiB + 1 byte；严格 UTF-8 decode 后，深度上限 128 的保守预检在进入 Gson 2.2.2 前识别双/单引号、三种 lenient comment。token 边界逐项对齐 Gson 2.2.2：`nextNonWhitespace` 只跳过 ASCII tab/LF/CR/space，unquoted literal 另把 form feed 当 delimiter；U+2003 等非 ASCII whitespace 仍属于 unquoted token，因此其后的 quote/backslash 会在 Gson 递归前按歧义 token 拒绝。正确引用字符串内的普通 Unicode 仍有效。

缺失报告 `ABSENT`。上游 `groups:9` legacy envelope、当前 `mitePortFormat:8="1"` 和 future canonical positive integer 版本均报告 opaque `BLOCKED`，但仅在从捕获 bytes 生成 exact-byte `*.recognized.bak` 后返回。畸形、非 object、类型错误、词法歧义、非法 UTF-8 或深度超限仅在 exact-byte `*.corrupt.evidence` 成功后报告 `QUARANTINED`。两类副本都在 source 旁以 `CREATE_NEW` 直接预留最终名称并通过同一 channel 写入捕获 bytes，随后 file fsync，并在 provider 支持时 parent fsync；不再把 temp atomic-move 到已存在的 reservation，因此兼容 Windows 默认 provider。既有 source/backup/evidence 不被覆盖，碰撞使用数字 suffix，普通写入或 sync 失败会清理本次不完整目标，清理失败作为 suppressed exception 保留。这不是 atomic publication：最终路径从 `CREATE_NEW` 起可见，成功返回前其他观察者可能读到增长中的文件；进程崩溃或断电可能留下不完整目标，阶段 3 不做 power-loss recovery，后续重试会把残留视为碰撞并使用数字 suffix。副本失败时 lifecycle fail closed 且不缓存成功；同一 lifecycle 的后续 start 会在无成功缓存时重试，成功后只缓存/绑定一次。超过 8 MiB 报告 `OVERSIZED`，source 原样保留且不生成副本；阶段 3 没有任何 QuestLoot serialization/writeback 路径。重复同 owner start 返回已完成分析和同一副本，world delete/server stop 会清理绑定，跨 world rebind 会关闭旧 lifecycle。

#### 存档损坏恢复与备份轮转

`WorldStorage` 的快照写入先写入并同步同目录临时文件，需要回读校验的 JSON 在此时验证。已有主文件时，先用原子替换更新唯一的 `<name>.bak`，随后原子替换主文件。不支持原子改名时保存报错。中断发生在备份更新之后、主文件改名之前时，两份都保留仍生效的旧版本。

任务与任务线、逐玩家进度、队伍、生命、设置及名称缓存共用读取恢复流程。主文件损坏时先验证 `.bak`。备份通过原有内容校验时，原件改名隔离，再按原字节恢复主文件并保留备份。两份均损坏时分别隔离并回退为空库或默认值。主文件缺失且有可用备份时同样恢复。主文件通过校验时直接使用它，下一次有效写入会更新备份。

隔离文件名为 `<name>.corrupt-<UTC yyyyMMdd-HHmmss-SSS>`，同毫秒撞名追加数字后缀。备份、隔离文件、临时文件均不作为规范玩家文件枚举。逐玩家进度仍对本次启动的加载结果做事务校验。分文件迁移完成后，若玩家输出确实损坏，核对其他输出及迁移证据后先更新 complete marker，再应用恢复，因此改名中断后可继续处理。无迁移状态的旧单文件使用原严格读器验证备份后才转换。原字节迁移副本以及奖励和战利品发放记录各自保留完整性校验。

服务端每次启动通过现有 logger 输出一行汇总。发生恢复或隔离时，明细另存入 `StorageRecoveryReport.json`，记录所用文件、隔离路径、载入条目数和可确认的弃用条目数。弃用数按被拒绝的当前代次计算，备份与同一份主文件的记录不重复计算。无法读取条目数时记录为 unknown，并在汇总单独计数。

离线全量以 `./gradlew --offline test --rerun-tasks --console=plain` 运行。三次反转均用相同命令加 `--tests` 选取对应类，确认失败后逐项还原源码，最后重新汇总全量 XML。

| 临时变异 | XML 四元组 | 失败证据 |
|---|---|---|
| 跳过写前备份 | 17 / 2 / 0 / 0 | `AtomicFileStorageTest.rotatesThePreviousVersionIntoOneBackup` 和 `interruptionAfterStagingKeepsTheOldPrimaryReadable` 都找不到 `.bak`。 |
| 有可用备份时直接覆盖主文件 | 4 / 1 / 0 / 0 | `WorldSaveRecoveryTest.restoresSixProductionSnapshotsWithTheirPreviousRecords` 检出隔离文件从 6 个变为 0 个。 |
| 在原子改名前直接写主文件 | 17 / 1 / 0 / 0 | `AtomicFileStorageTest.interruptionAfterStagingKeepsTheOldPrimaryReadable` 在中断点读到新内容 `staged`，预期为 `current`。 |

Linux aarch64 隔离专服使用合成世界。首次启动从任务库备份载入 1 条定义，主备皆坏的队伍库回退为空。启动汇总为恢复 1 个文件、隔离 3 个文件、弃用 2 条、1 个文件条数未知，并写入对应报告。正常停服后重启，四项汇总均为 0，上一份报告字节一致。

异源审核待补。Claude CLI 两次烟测返回 403 余额不足。已配置的两条 Gemini 网关路由返回 `model_not_found`，Antigravity CLI 返回账户服务 403。

### 4.4 阶段 4：安全网络最小闭环（进行中）

从 `feat: 建立有界网络包信封` 到 `feat: 接入有界登录章节快照` 共 23 个提交（其中两个 `fabric bye bye` 是清理提交）。实测规模：生产代码净增 **8318 行 / 45 个新文件**，含测试净增 **16338 行 / 另加 29 个新测试文件**（`git diff --numstat <首提交>~1..HEAD -- 'src/main/java/*'`）。**本节此前完全没有文档**，接手时不要以为项目还停在阶段 3。

#### 已落地的分层

| 层 | 文件 | 状态 |
|---|---|---|
| 包信封与上限 | `network/QuestingPacket`、`QuestingPacketCodec`、`PacketLimits` | 已用于探针与登录同步 |
| 有界 NBT 准入 | `network/NbtLimits`、`NbtBounds`(616 行)、`BoundedNbtWireCodec`(376 行) | 已被 chapter/name 快照 codec 使用 |
| 分片 | `network/fragment/`：`QuestingFragment`+`Codec`、`BoundedFragmenter`、`BoundedFragmentAssembler`(411 行)、`FragmentAssemblyLimits` | 已接入 bulk 传输 |
| 握手状态机 | `network/handshake/`：`HandshakeHello`+`Codec`、`HandshakeCapabilities`、`HandshakeLimits`、`HandshakeNegotiation`、`HandshakeSession`(210 行) | 已接入登录同步 |
| 会话操作去重 | `network/operation/OperationDeduplicator`(298 行) + `OperationDeduplicationLimits` | **已接线**（见下方「C2S 变更框架」） |
| C2S 变更框架 | `network/operation/` 另 9 个文件：`MutationProtocol`、`MutationRequest`、`MutationResult`、`MutationRejectionReason`、`MutationCodec`(211)、`ServerMutationDispatcher`(203)、`ServerMutationHandler`、`MutationPermissionPolicy`、`MutationTransportPackets`(252) | 已接线，生产零 handler |
| 变更接线 | `platform/fml/MutationServerWiring`(292) | 已接线 |
| 登录同步 | `network/sync/`（18 个文件，含 `LoginSyncBulkSyncOrchestrator` 702 行、`LoginSyncSession` 573 行、`LoginSyncConnectionOwner` 452 行） | 已接线，仅 S2C |
| 服务端接线 | `platform/fml/LoginSyncServerWiring`(611)、`CommonBootstrap`(972)、mixin `NetServerHandlerLoginSyncMixin` | 已接线 |
| 客户端接线 | `platform/fml/client/LoginSyncClientWiring`(701)、mixin `client.NetClientHandlerLoginSyncMixin`、`client/state/` 四个状态持有者 | 已接线 |

`OperationDeduplicator` 曾长期零调用方，现已由 `MutationServerWiring` 接线（对应 plan.md 阶段 4 第 7 项，**已完成**）。接线细节、边界与残余风险见下方「C2S 变更框架（第 7 项，已完成）」。

#### 协议形状（源码常量，改动前先读 `LoginSyncProtocol`）

- `PROTOCOL_VERSION = 1`、`DATA_FORMAT_VERSION = 4`。
- `LoginSyncFrame` 四型：`CLIENT_HELLO`、`SERVER_HELLO`、`SETTINGS`、`BULK_FRAGMENT`。前三型单帧，只有 `BULK_FRAGMENT` 走分片。每帧带 `connectionToken`（UUID）。
- `LoginBulkPayload` 是**闭集三变体**：`chapter` / `life` / `name`，构造器强制恰好一个非 null。加新变体要同时改 record、codec 与两侧接线。
- 分片边界：`MAX_TRANSFER_BYTES = 8 MiB`、`MAX_CONCURRENT_TRANSFERS = 2`、`MAX_RESERVED_BYTES = 40 MiB`、`MAX_TRACKED_TRANSFER_IDS = 128`、`FRAGMENT_IDLE_TIMEOUT = 30 s`。`MAX_FRAGMENT_BYTES` 由 `PacketLimits.MAX_ENVELOPE_BYTES` 扣掉帧头与分片头算出，**不要手写常量**。
- 这套分片正是 `docs/platform-probes.md`「上游分片缺失的安全边界」要求补的：上游 `PacketAssembly` 只有 `size`/`index`/`end`/`data` 四字段、无 transfer ID、服务端按玩家单槽、客户端单全局缓冲，登录连发多类包即静默串包。

**别把 `DATA_FORMAT_VERSION` 和 `mitePortFormat` 搞混**：前者是线协议版本（握手协商用），后者是存档 schema 标记（写在 JSON 文件里）。两者独立演进。

#### C2S 方向：有框架，零业务 handler

登录同步链路仍然只有 S2C。**变更（mutation）方向现在有了完整的框架，但生产侧注册零业务 handler**，所以真实游戏里任何变更请求都被拒。这是 plan.md 阶段 4 验收第 3 条的有意范围：那一条只要求用**测试用** mutation handler 验证去重、权限拒绝与原子提交框架，真实编辑/领奖/队伍并发验收在阶段 7 与 9。

登录同步的客户端仍只做三件事：发 `CLIENT_HELLO`、接收 `SETTINGS`、组装 `BULK_FRAGMENT` 并落进 `client/state/` 的四个只读状态持有者（settings / life / name / chapter）。**没有客户端 mutation 发起方**（属阶段 5 GUI），客户端只注册了惰性的 result reader，用于安全丢弃并保证 channel 已知。

因此 plan.md 阶段 4 的这些工作项**尚未落地**，不要在后续报告里声称已完成：

| plan.md 阶段 4 工作项 | 状态 |
|---|---|
| 1. 高层 `QuestingPacket` + 自有 transport/codec | 已完成 |
| 2. 握手交换协议版本、数据格式版本、feature bits | 已完成（`HandshakeCapabilities` 的两个 feature bit 位当前都是 `0L`） |
| 3. 第一批：登录 bulk sync、chapter/settings/name/life 同步 | 已完成；`quest`/`cache` 同步未做（`QuestCache` 零实现） |
| 4. 分片协议的 transfer ID、上限、超时、并发、乱序清理 | 已完成 |
| 5. 每个 C2S handler 的方向/身份/登录态/权限/存在性/状态转移/大小校验 | **部分完成**：方向、身份、登录态、operationType 存在性、字符串与载荷大小已做；**目标对象存在性与状态转移未做**（无业务对象可校验）；**NBT 字段白名单未做** |
| 6. 客户端不得指定可信 UUID/完成状态/奖励数量/权限结果 | 已完成且结构性成立：身份由服务端从 `EntityPlayer` 解析，权限策略只接受服务端解析的身份与操作类型，载荷对框架不透明 |
| 7. 会话内 operation ID 去重与原子提交后缓存 | **已完成**（见「C2S 变更框架」） |
| 8. 编辑/领奖/队伍/提交在主线程执行并幂等 | **未开始**（框架保证主线程与幂等语义，但无真实业务 handler） |
| 9. 对拒绝请求限频记录 | **已完成**（见「拒绝请求限频记录」） |

验收侧同理：plan.md 阶段 4 验收第 1 条（登录同步、断线重连、大库分片）**只在纯 JVM 测试里成立，从未做真实客户端-专服连接验证**；第 2 条（未知 ID、错误方向、超长畸形包、伪造 UUID 安全拒绝）在 codec/session 层有测试但无端到端；第 3 条明确只要求用**测试用 mutation handler** 验证去重/权限拒绝/原子提交框架，真实编辑与领奖并发验收在阶段 7/9——不要借第 3 条把范围扩大到真实业务 handler。

#### C2S 变更框架（第 7 项，已完成）

提交 `feat: 接线操作去重并建立 C2S 变更框架`。生产新增 10 个文件 / 1386 行，测试新增 4 个文件 / 1049 行，测试数 1129 → 1193。

**协议形状**（改动前先读 `MutationProtocol` 与 `MutationCodec`）：

- 两个 channel：`betterquesting:mc2s` / `betterquesting:ms2c`（各 19 字符，3 参 `ResourceLocation(..., false)`）。
- 两型帧：`MutationRequest`（C2S）与 `MutationResult`（S2C），各自独立 codec，当前 `MutationProtocol.MUTATION_WIRE_VERSION = 2`。新增拒绝原因或改变帧语义必须递增该版本；decoder 对旧版本 fail closed，不按新 ordinal 猜测。
- **方向绑定在方法层面**——`decodeRequest` 只认 C2S 帧、`decodeResult` 只认 S2C 帧，且方向字节仍与类型字节交叉校验，单独翻转任一个都会被拒。
- `MAX_REQUEST_PAYLOAD_BYTES` 由 `PacketLimits.MAX_ENVELOPE_BYTES` **反算**（不手写常量），使最大合法请求帧恰好 32766 字节；`MutationCodecTest` 有一例钉住这个等式。
- `MAX_RESULT_PAYLOAD_BYTES = 4096`，**故意远小于请求上限**。dispatcher 在进入 handler 前按该上界预留总字节预算；去重器先计算达到 max-entry 所需的最老条目淘汰，但只在 handler 成功且精确 sizing 成功后提交淘汰与新条目。无法保证预算时返回 `RESULT_BYTE_BUDGET_EXCEEDED`，handler 不会被调用；负数、超上界或 sizing 失败是服务端契约错误，不会伪装成可重试的预算拒绝。条目过期、断线、server close 或正常淘汰都会释放已记账字节。
- operationId / operationType 限于 `[a-zA-Z0-9_.:/-]`（含 `/`，因 operationType 是 `quest/complete` 这种路径形状，与 `QuestingPacket.isPathCharacter` 一致），各 64 字节上限。解码逐字节校验字符集而**不经 charset 解码**——后者会把非法字节静默替换成替换字符而非拒绝整帧。

**校验顺序**（`ServerMutationDispatcher.dispatch`，全部 fail closed）：连接已 bound 且 serverOwner 匹配 → 身份已解析 → login token 存在且与请求 token 相等 → operationType 已注册 → 权限放行 → 才进 `session.execute`。**权限步骤之前不触碰去重缓存**，所以任何拒绝都不消耗缓存配额、不产生可缓存副作用。反转法已 1:1 锁定这一点。

**「登录态」怎么判定**：要求请求携带的 `connectionToken` 等于本连接 login-sync 的 token（经 `LoginSyncServerWiring.currentConnectionToken` 查询，注入式接口以便纯 JVM 测试）。**token 不是秘密也不是凭据**——客户端在自己的 hello 里选定它。它成立的推理是：服务端只有在握手建立了 token 之后才持有它，所以「服务端持有的 token 与请求相符」证明本连接握手已完成。玩家是谁仍只来自服务端解析的身份。异源审核明确指出过这一点，不要把它误当认证。

**权限**：`MutationPermissionPolicy` 为必需注入参数，生产用 `DENY_ALL`。真实策略需要 `IQuestSettings.canUserEdit`，而它**尚不存在**（硬规则 15），所以在权限层落地前 C2S 面是全拒的。策略只接受服务端解析的身份与操作类型，看不到载荷，故客户端无法自称有权。

**会话生命周期**：session 在 **PlayerLoggedIn** 时开（`openSession` 需要已解析的 `PlayerIdentity`，而那要等 player 存在），登出与 server stop 时关闭并清掉该 session 的缓存条目。身份在登录时解析一次并沿用整个连接——管理员中途改映射需玩家重连才生效，这样 session 的缓存键与请求身份不会分裂。**server stop 故意不 close deduplicator**：`close()` 不可逆，而集成服务器可能在同 JVM 里再开一个世界。

**幂等边界（plan.md 第 7 项末句）**：重连开新 session，旧 operationId 不再命中缓存，**同一请求会真的再执行一次**。业务幂等必须由 handler 自己按已保存的领取/提交状态保证，不能依赖 operation ID 缓存。已有测试钉住「新 session 不复用旧结果」。

**异源审核**（codex / gpt-5.6-sol）报 3 条、无 CRITICAL/HIGH，全部经本方独立核实后处理：

- clock 读取原先在 `try` 内，时钟源抛 `IllegalStateException` 会被映射成客户端可见的 `CLOSED`，把服务端故障伪装成协议拒绝。**已修**（clock 移出 try），并加测试 + 反转法 1:1 锁定。
- 同一 handler 实例跨 serverOwner 重绑定会关闭旧 session。核实后判定**行为正确**（`IdentityHashMap` 以 handler 实例为键，一个连接对象不可能同属两个 server，跨 owner 碰撞只能是 handler 被复用即旧连接已死），但原先既没表达该不变量也没测试覆盖。**已加注释 + 加测试**，并反转法验证。
- transport 的 `apply` 静默吞掉 receiver 异常。吞是**必需**的（RIC 不隔离 `apply`，异常会 unwind 进 vanilla 包处理），但静默会让未来 receiver 的 bug 消失，**已改为记 warn**；receiver 只可能被已过 codec 的帧触达，故客户端无法用它刷日志。

顺带清掉三处死代码（`MutationRequest.payloadLength()`、`MutationProtocol.PROTOCOL_VERSION`、`ServerMutationDispatcher.deduplicator()`）。

**反转法归因**（每条都恰好命中，无连带失败）：移除 token 校验 → 3 个；权限检查移到去重之后 → 2 个；handler 异常吞成成功 → 2 个；clock 读回 `try` 内 → 1 个；`bind` 不关闭被顶掉的 session → 2 个。

#### 拒绝请求限频记录（第 9 项，已完成）

提交 `feat: 为拒绝请求加入有界限频记录`。生产新增 3 个文件 / 275 行，测试新增 1 个文件 / 264 行，测试数 1193 → 1215。

分三层，便于纯 JVM 测试：`RejectionThrottle`（限频决策，不含日志）→ `MutationRejectionReporter`（注入式接口，带 `DISABLED`）→ `ThrottledRejectionReporter`（生产实现 = throttle + LOGGER）。`ServerMutationDispatcher` 新增 5 参构造器并**保留 4 参重载**（默认 `DISABLED`），所以既有调用方与测试不受影响。

**两级预算，per-key 先判**。per-key 每窗口 3 条、全局每窗口 30 条、窗口 10 秒、跟踪键上限 256（LRU）。顺序很关键：先扣 per-key，通过后才扣全局——这样单个刷屏玩家被自己的配额挡住，不会吃掉其他玩家的诊断额度。

**全局预算不是冗余，它关闭了一条真实的洪泛路径**（异源审核报为 HIGH，与本方自查独立命中同一处）：per-key 表是 LRU 有界的，攻击者若轮换超过 256 个身份，被淘汰的条目会以**全新窗口**重建，于是每个请求都能拿到完整配额。而轮换身份不需要同时在线——反复用不同用户名登录即可，offline-mode 服务器尤其廉价。只有全局兜底能挡住它。已用反转法 1:1 锁定。

**抑制计数不静默丢失**：超额的拒绝累计计数，在下次允许上报时随日志带出（`suppressed=N`）；键被 LRU 淘汰时其待报计数**折进全局桶**而非丢弃；`ThrottledRejectionReporter` 在 `LOGGER.warn` 抛异常时把已消费的计数（含当前这条）**退还** throttle，因为额度在写日志之前就已消费。选择「带出」而非「窗口末尾汇总」是因为后者需要定时器，而这一层不该拥有定时器。

**日志内容只有 throttle key + reason + suppressed**。key 只来自服务端解析的规范化用户名（未解析归入 `<unresolved-identity>`、未绑定归入 `<unbound-connection>`），**不含任何客户端可控文本**——否则客户端既能把任意文本塞进日志行，又能通过制造无限多的 key 来绕过限频。operationId / operationType 被有意省略：它们虽已被 codec 限死在 `[a-zA-Z0-9_.:/-]`（无换行、无控制字符，做不成日志注入），但相对 reason 没有聚合价值。

**其他两项审核修正**：`refuse()` 原先连 `Error` 一起吞，现改为只吞 `RuntimeException`——`OutOfMemoryError`、`LinkageError` 不是可恢复的日志故障，静默转成普通拒绝会掩盖 JVM 级故障，现在它们传播到 wiring 的 catch 去记录。另外 `RejectionThrottle.pendingSuppressed` 原用 `windows.get()`，而该 map 是 access-order 的，一个只读诊断方法会因此扰动 LRU 淘汰顺序，已改为迭代 `entrySet()`。

**时钟策略与去重器有意不一致**：`OperationDeduplicator` 对时间回退抛 `IllegalArgumentException`，而 `RejectionThrottle` 把回退当作新窗口。理由是日志绝不该因时钟故障变成异常路径；时间源是服务端的、客户端无法控制，所以这份宽容不构成攻击面。

**反转法归因**（各自恰好命中）：移除 per-key 限频 → 6 个；抑制计数不带出 → 1 个；权限拒绝绕过上报 → 1 个；移除全局兜底 → 3 个。

#### 已知未做

- **无真实业务 mutation handler**，生产注册表为空、权限为 `DENY_ALL`。plan.md 第 8 项（编辑/领奖/队伍/提交）未开始。
- **NBT 字段白名单 seam 已落地（本批）**：`network/NbtFieldAllowlist` 是服务端构造的闭集 schema，复用 `BoundedNbtWireCodec`/`NbtBounds` 做有界、完整、 detached 解码，再拒绝未知字段、类型/必填错误、重复或冲突字段、保留的客户端身份/权限字段以及语义谓词失败；`network/operation/NbtMutationPayloadHandler` 在业务 delegate 前执行准入，拒绝时不会进入 delegate，也不会让 dispatcher 的 operation cache 发布结果。生产仍注册零业务 handler，权限仍为 `DENY_ALL`；这只是可复用的第一个 NBT C2S handler 接缝，不是假定已有业务 schema。
- **限频的默认参数未经真实负载调优**：per-key 3/10s、全局 30/10s、跟踪键 256 是工程判断值，没有真实服务器数据支撑。若日志仍嫌吵或嫌少，先调这三个常量而不要改结构。
- **客户端侧线程语义已由 mapped JAR `javap` 核实**：`Minecraft.runGameLoop()` 每 tick 调 `runTick()`；`runTick()` 的 pending-connection 分支直接调用 `myNetworkManager.processReadPackets()`；`NetClientHandler.processReadPackets()` 只调用 `netManager.processReadPackets()`，未发现额外线程切换或异步队列。结合 RIC 两侧 mixin 在 `handleCustomPayload` 返回点同步调用 `packet.apply(...)`，客户端 reader/apply 与游戏 tick 排空点处于同一客户端线程。该结论仍不是运行时 smoke。
- **channel 名发送侧长度已验证，但 guard 仍 blocked**：RIC `Packet.toVanilla()` → `Packet250CustomPayload.writePacketData` → `Packet.writeString` 的 sources/javap 证据表明发送侧允许最多 32767 个 UTF-16 code units，`getChannel() == null` 会在 `toString()` 前失败；但 RIC/MITE 均没有 channel 字符语法，无法在不臆造协议的情况下定义并实现“invalid channel name”拒绝规则。现有 channel 仍保持 20 字符内以兼容未应用 RIC 接收侧 mixin 的对端。
- **无真实连接验证**。所有测试都是纯 JVM 替身，没有跑过客户端连专服的登录同步或变更请求。
- **`HandshakeCapabilities` 的 feature bits 全为 0**，协商机制存在但还没有任何 feature 用它。
- **`ProbePackets` 仍在 `CommonBootstrap` 里接线**，它是阶段 0 的 transport 探针，不是业务协议。真实 handler 不得照搬它（无长度校验、无权限校验、无异常隔离）。

### 4.5 下一会话首轮动作

1. **核对基线**：`git status`、`git log -1 --format=%s`，然后按 §3 的两条命令实测测试数。不要相信本文档写的数字。在载体上预期 **1415/0**（2026-12-02 §12.9 起；此前长期存在的 1 个时序失败已在 `2ab60bf` 修复）；若出现任何失败，先查清再动手，不要默认它是「已知失败」。
2. **跑 codex 烟测**（§2），确认异源审核通路可用，命令必须带 `< /dev/null`。同时 `cat ~/.codex/config.toml` 核对 provider 是否仍是 §2 记录的那个——换了就要重新向用户取外发授权。通路坏了先告知用户，不要静默跳过审核。
3. ~~**阶段 4 第 7 项：把 `OperationDeduplicator` 接到第一个 C2S mutation handler。**~~ 已完成，见 §4.4「C2S 变更框架」。生产仍是零业务 handler + `DENY_ALL`，这是 plan.md 验收第 3 条的有意范围，**不要**顺手实现真实编辑或领奖（那是阶段 7/9）。
4. ~~**阶段 4 第 9 项：拒绝请求限频记录。**~~ 已完成，见 §4.4「拒绝请求限频记录」。默认参数（per-key 3/10s、全局 30/10s、跟踪键 256）是工程判断值未经真实负载调优，嫌吵或嫌少就调这三个常量，不要改结构。
5. ~~**阶段 4 第 5 项余下部分：NBT 字段白名单。**~~ 已建立可复用的 server-authored `NbtFieldAllowlist` + `NbtMutationPayloadHandler` seam（本批）；生产仍无业务 handler，后续真实 mutation 必须提供其明确 schema，不能把本 seam 当作业务实现。
6. ~~**闭合客户端线程假设**：本批已用 mapped JAR `javap` 确认 MITE `NetClientHandler` 排空点与游戏 tick 同线程（见 `docs/platform-probes.md`），RIC 侧也已由源码排除自身切线程。~~ 已完成证据核实；该结论仍需真实客户端运行时 smoke 才能成为端到端验收证据。
7. **`QuestCache` 与 `IQuestSettings.canUserEdit`**（§4.3 第 9 项）。两者阻塞阶段 5 GUI 与阶段 7 权限，越晚做越贵。`canUserEdit` 现在还多了一个下游：mutation 的 `MutationPermissionPolicy` 生产实现是 `DENY_ALL` 占位，等它落地才能替换。
8. **阶段 5 的下一步**（§12.6 对表后最紧的缺口，按依赖顺序）：(a) ~~把 `MiteCanvasScreen` + `QuestListScreenContent` 接到真实入口（ManyLib `openQuests` 热键）~~ 已完成（§12.8 打开入口、§12.9 热键）；(b) 现在最紧的是**跑一次 `runClient`**：按 `B` 让屏幕真的显示，把 `MiteCanvasDrawTarget` 的 GL 调用执行一次并留单帧证据——它至今零执行，后面所有视觉工作都压在「它能不能跑」上；(c) 补 §12.1–12.7 阶段 5 历史提交的异源审核（§12.6 末尾；§12.8/§12.9 已审）。**不要**先做 theme/资源迁移——那是在没验证过渲染链路之前先堆工作量。
9. ~~**修掉「基线上的一个已知失败」**（`LoginSyncBulkSyncOrchestratorTest:340` 时序断言）。~~ 已完成（`2ab60bf`，2026-12-02）：归因为测试竞态（非产品可见性问题），只改测试（`join(1000)` 后原断言不变），反转法 6 次中 1 次命中，修复后全量 1403/0 连续 3 次；codex 异源审核通过。记录见「当前真实基线」末尾。

每个批次的收尾固定为：主 Claude 核实 `javap` owner/字段/descriptor 与测试结果 → 反转法验证关键修复并 1:1 归因 → codex 异源审核 → 自己核实审核结论 → 提交。

**不要提前动**：阶段 5 GUI、EMI 集成（§11）、Fluid 语义解析（阶段 3 只做不透明保留）。

### 4.6 已知残余风险

身份映射已持久化、追加审计已有调用方（§4.2c），但该批次自身的残余风险见 §4.2c「已知未做」——其中**写序缺口**与 **header-only 文件可静默清空全部映射**两条最值得下一批次关注。

仍然存在的：`MitePlayerIdentityAdapter` 尚未用真实 `EntityPlayer` 做测试；`ServerIdentityContext` 有纯 JVM 生命周期测试源码，但实际 `MinecraftServer` storage resolution、RIC server-started 排序和生命周期 callback 仍未经 runtime smoke 验证；container GUI blocker 仍存在。

`WorldStorage` 的残余风险分两处：§4.2「已知未做」（无 readback 校验、生命周期绑定未接线、符号链接可绕过词法守卫、真实 Minecraft server/save handler 集成未运行验证、POSIX 权限未实测）与 §4.2b「已知未做」（无父目录 fsync、无故障注入测试、同路径并发无内部锁、Linux 异常映射未实测）。`MiteWorldStoragePathTest` 现已覆盖纯路径分流、production adapter 与 mapped overload 类型替身；§4.2 的「纯写侧接口」一条已由 §4.2b 解决。

阶段 4 的残余风险（详见 §4.4「已知未做」）：`OperationDeduplicator` 已接线并有 `maxResultBytes` **aggregate byte budget**；它在回调外预留上界、提交时按当时的 live cache 重算淘汰，并在过期、断线、server close 或淘汰时释放已记账字节。剩余风险是该预算与 sizing 仍是进程内状态，未持久化、未跨进程共享，且真实客户端连专服路径尚未验证；C2S 校验层已建但**目标对象存在性、状态转移与 NBT 字段白名单未做**；生产**零业务 mutation handler** 且权限为 `DENY_ALL` 占位；拒绝请求限频已落地但**默认参数未经真实负载调优**；客户端侧包处理线程语义已由 mapped JAR `javap` 核实为与游戏 tick 排空点同线程（RIC 侧已由源码排除自身切线程），但仍未做真实客户端运行时 smoke；整条登录同步与变更链路**从未做真实客户端连专服的端到端验证**。

跨阶段的一条：**symlink/reparse 拒绝路径在 Windows 上零测试覆盖**（3 个相关测试被自动跳过，见「当前真实基线」）。存储层与迁移器有多处声称拒绝符号链接，这些声称在当前开发机上没有被验证过。

---

## 5. 平台关键事实

完整证据链对 §5.1、§5.4 与 §5.5 成立，证据在 `docs/platform-probes.md`。§5.2/§5.3 的结论由当前代码注释、测试及本项目字节码核实记录锁定，但尚未整理进 `docs/platform-probes.md`。这里是最容易踩的五条。

### 5.1 `ResourceLocation` 不能当逻辑 ID（blocker）

MITE 的 `ResourceLocation` 构造器会把实例登记进静态待校验队列，集成服务器每 20 tick 校验一次资源文件是否存在，缺失时在客户端 HUD 上持续渲染红字 `Resource not found: xxx`。专服不跑这个校验。

上游把 `ResourceLocation` 当纯逻辑标识用（属性 key、factory ID、注册表 key），照搬会让每个逻辑 ID 都变成一条虚假报错——仅 `NativeProps` 就有 53 个。

**领域层统一用 `api/util/ResourceKey`。** 它保持 `domain:path` 文本形式与 MITE 的 domain 解析规则（按首个 `:` 切分、`indexOf > 1` 时取前缀、domain 小写化、缺省 `minecraft`），所以存档与 factory ID 的文本表示与上游一致。只有客户端真正加载纹理/声音等实际资源文件时才转成 `ResourceLocation`，并在该处显式决定是否参与校验。

注意一处继承自 MITE 的不对称：`parse()` 会小写化 domain，双参构造器不会。所以 `new ResourceKey("BetterQuesting","name")` 与 `ResourceKey.parse("BetterQuesting:name")` 不相等。已有测试锁定。

### 5.2 MITE NBT 差异统一走 `api/util/NbtCompat`

不要每处重写兼容代码。已有四个 helper：

| helper | 替代的 Forge API |
|---|---|
| `isNumeric(nbt, key)` | `hasKey(key, 99)` |
| `getTagId(nbt, key)` | `func_150299_b(key)`，key 缺失返回 0 |
| `getListOrEmpty(nbt, key)` | typed `getTagList(key, type)` |
| `getCompoundAt(list, i)` | `getCompoundTagAt(i)` |

`getListOrEmpty` 不只是去重：**MITE 的 `getTagList` 遇到类型不匹配会抛 `ClassCastException` 崩游戏**，上游返回空列表。这个 shim 把行为拉回上游。

已由字节码确认的 tag ID，与 Forge `Constants.NBT` 完全一致：BYTE_ARRAY=7、STRING=8、LIST=9、COMPOUND=10、INT_ARRAY=11。

另两条字节码结论：

- `NBTTagCompound.setTag(key, tag)` 会先调用 `tag.setName(key)` 覆盖 tag 名，所以构造 tag 时传空串占位是安全的。
- `getCompoundTag(key)` 对缺失 key 返回**游离的**新 compound（未插入 map），所以 `setProperty` 末尾必须显式 `setTag` 回写。
- `getTags()` 返回 `tagMap.values()` 的**活视图**，遍历中删除必须先快照名字。

### 5.3 数值窄化必须按源 tag 类型分支

上游 1.7.10 的 `NBTPrimitive` 访问器语义不统一：**浮点 tag 转整型用 `MathHelper.floor`（向下取整），整型 tag 用强转加掩码（向零截断）**。所以 `-3.7` 读成 int 是 `-4` 而不是 `-3`。

第一版实现统一经 `Double` 中转，同时搞错了负小数取整方向和大 long 精度。现在 `api/util/NbtNumbers` 按源 tag id 分支复刻（该文件最初在 `api/properties/basic/`，§4.2d 批次移到 `api/util/` 并公开，git 识别为重命名）。**新增数值属性类型时必须按类型分别处理，不能套用统一规则。** 特别注意 `NBTTagFloat` 的 long 访问器用直接强转，而 `NBTTagDouble` 用 floor——两者不同。

### 5.4 `ChatAllowedCharacters` 字段名陷阱

后续做文件名安全化时必读，已写入 `docs/platform-probes.md`。

MITE 的 `ChatAllowedCharacters.allowedCharacters` 是 **`String`**，内容来自客户端资源 `/font.txt`。字符数组字段叫 `allowedCharactersArray`，而它的内容其实是 **15 个禁用字符**（字段名有误导性）：`/`、`\n`、`\r`、`\t`、`\0`、`\f`、`` ` ``、`?`、`*`、`\`、`<`、`>`、`|`、`"`、`:`。

上游 `JsonHelper.makeFileNameSafe` 遍历的是 1.7.10 中 `char[]` 类型的 `allowedCharacters`，对应 MITE 的 `allowedCharactersArray`，**不是**同名 String 字段。照搬会同时犯两个错：把客户端 `/font.txt` 资源依赖引进服务端，以及用完全错误的过滤集。该禁用集也不含 Windows 保留设备名，`StoragePaths` 另行拒绝了 `CON`/`NUL`/`AUX`/`PRN`/`COM1-9`/`LPT1-9`。

### 5.4b custom payload 长度边界与包处理线程（阶段 4 必读）

完整证据在 `docs/platform-probes.md` 的「Custom payload 长度边界与包处理线程」。三条结论：

1. **`Packet250CustomPayload` 收发侧比较符不对称。** 构造器 `if_icmple 32767`（允许等于），`readPacketData` `if_icmpge 32767`（拒绝等于）。恰好 32767 字节能发出去，但对端跳过 `readFully`、`data` 留 null，**静默丢整个包体**。可用上限是 **32766**。`length` 由有符号 `readShort()` 读取，失败分支不消费声明字节数，所以接收侧必须先判 `data == null` 显式拒绝，否则声明 `length` 为 0/负数/≥32767 即可触发 NPE。channel 名的发送侧另有独立上限：`Packet.writeString` 最多 32767 个 UTF-16 code units；当前没有证据支持额外的 invalid-name 字符规则，见 `docs/platform-probes.md` 的 RIC 发送路径条目。
2. **服务端包处理本就在主线程**（`MinecraftServer` tick → `NetworkListenThread.networkTick()` → `NetServerHandler.networkTick()` → `processReadPackets()` → `handleCustomPayload` → RIC mixin → `Packet.apply`）。上游的 `scheduleServerTask` 是为 netty 网络线程准备的，MITE 上没有这个问题；`MinecraftServer` 也无 `callable`/`FutureTask`/queue 成员、不实现 `IThreadListener`。**不要新建服务端主线程队列。** 仍需确认客户端侧排空点与 RIC 是否自带线程切换。
3. **上游分片无 transfer ID。** `PacketAssembly.java:35` 的 `bufSize = 20480`，容器只有 `size`/`index`/`end`/`data` 四字段；服务端按玩家单槽、客户端仅一个全局缓冲，登录连发 8 类包时交错即静默串包。

### 5.5 编译期成功不等于运行时可用（已踩一次）

**这是一整类风险，不是单个 bug。** 完整证据在 `docs/platform-probes.md` 的「依赖运行时可用性」。

本会话发现阶段 2 已提交的 `NaiveLookupLogic` 在用 fastutil 的 `Int2ObjectOpenHashMap`，而 fastutil **完全不在运行时 classpath 上**：不在游戏 jar、不在 launcher libraries、不在 FishModLoader/RustedIronCore/ManyLib，我们的产物 jar 里也是 0 个类。这会在首次 quest 批量查找时 `NoClassDefFoundError`。已改为 JDK `HashMap`。

为什么能溜进来：`build.gradle` 用 `implementation` 声明了 fastutil，编译通过、测试全绿（测试跑在完整 Gradle classpath 上），但玩家侧根本没有这个库。**测试绿不能证明运行时可用。**

为什么不能靠打包解决：本项目只有 `jar` 任务、**没有 `remapJar`**，而 Fabric 的 jar-in-jar 嵌套发生在 remapJar 阶段，所以 Loom 的 `include` 配置在当前构建下不生效。ModdedMITE maven 上的 `FastUtil:8.5.12` 也只有空壳 POM、没有 jar。

同一次排查还发现 Gson 是**版本**错配而非缺失：编译期解析到 2.11.0，运行期只有 2.2.2（`JsonObject.members` 字段类型为 `internal.StringMap` 锁定，且 launcher libraries 声明 `gson:2.2.2`）。已把 `build.gradle` 固定为 2.2.2，让编译器直接拦住不存在的 API。**阶段 3 序列化批次必须先读 `platform-probes.md` 的 2.2.2 可用 API 清单**，上游 1.7.10 用到的 `JsonParser.parseString`、`JsonArray.remove/isEmpty`、`JsonObject.keySet/size` 等一概不能照搬。

已核实的全部外部包提供者（新增依赖前照此格式先核实）：

| 外部包 | 运行时提供者 | `fml.mod.json` 已声明 |
|---|---|---|
| `huix.glacier.*`、`moddedmite.rustedironcore.*` | RustedIronCore | 是 |
| `net.fabricmc.api`、`net.xiaoyu233.fml`、`org.apache.logging.log4j`、`org.spongepowered.asm.mixin` | FishModLoader | 是 |
| `com.google.gson` | 游戏 jar 内嵌 2.2.2 | 平台提供 |
| `net.minecraft.*` | 游戏 jar | — |

注意 `org.apache.logging.log4j` 由 FishModLoader 提供，**不是** MC 1.6.4 自带（vanilla 1.6.4 用的是 `ILogAgent`，log4j2 是 1.7.x 才进 Minecraft 的）。

---

## 6. 有意偏离上游的地方

每处都在代码注释里标了原因并有测试锁定。**同步上游时不要无意改回去。**

| 位置 | 偏离 | 原因 |
|---|---|---|
| `api/storage/UuidDatabase.java` | 覆写 `equals`/`hashCode` 为对象身份 | 本移植继承 `AbstractMap` 复用视图代码，会带来结构相等；而子类（如 `QuestLine`）本身作为 value 存进另一个 `UuidDatabase`，该类强制 value 唯一，结构相等会让两个空 quest line 被判重复而拒绝插入。上游 `UuidDatabase` 委派 `HashBiMap` 字段、不继承 `AbstractMap`，天然是身份相等。 |
| `api/storage/ArrayCacheLookupLogic.java` | `bulkLookup` 同时检查下界 | 上游只检查上界，小于 offset 的 key 会抛 `ArrayIndexOutOfBoundsException`，而 `SimpleDatabase.getValue` 对非法 ID 返回 null，两者不一致。 |
| `questing/QuestLineDatabase.java` | `removeQuest` 加 null 守卫；`readFromNBT` 不把 null 写入 `lineOrder` | 上游无条件解引用会 NPE，而 null 是被支持的 map 状态。 |
| `questing/QuestInstance.java` | `readFromNBT` 开头 `prereqTypes.clear()` | 上游不清，重复读入同一实例会留下陈旧类型，把存档语义为 NORMAL 的前置报告成 HIDDEN/IMPLICIT，并写回存档。 |
| `questing/party/PartyInstance.java` | `setStatus`/`hostMigrate` 用 `equals` 比 UUID；改角色映射时显式快照迭代 | 上游用 `!=` 引用比较，只在 UUID 都来自同一 map key 时才碰巧有效；一旦传入从 NBT 或网络包解析出的等值不同实例就误判。 |
| `api/questing/IQuest.java` | `RequirementType` 去掉 `PresetIcon`，`getTranslationKey()` 返回原始 key | 图标属客户端阶段 5。ordinal 与 byte id 保持不变以维持存档格式。上游 lang key 的拼写错误 `visbility` 也保留。 |
| `core/storage/AtomicFileStorage.java` | 写入**同步**完成，`writeAndSync` 额外做 `getFD().sync()` | 上游走 `BQThreadedIO.DISK_IO`（4 线程池）异步写且不 fsync。移植端先同步以保证 server stop 不丢数据。若后续为主线程性能引入异步队列，`WorldStorage.flush()` 必须 join 该队列，否则 stop 会静默丢数据。 |
| `core/storage/AtomicFileStorage.java` | 备份仅在显式调用 `backup()` 时产生，名为带 UTC 时间戳的 `<file>.<ts>.bak` | 上游正常保存路径（`JsonHelper.WriteToFile2`）完全不备份，只在解析失败时写固定名 `malformed_<name>.json`、版本升级时写 `backup/<ver>/`。移植端保持正常写入不备份，以免每玩家每 autosave 周期堆积无上限副本；但备份名改为时间戳，避免覆盖历史证据。 |
| `core/BetterQuestingConstants.java` | 探针 channel 用 3 参 `ResourceLocation(..., false)` 显式跳过资源校验 | 2 参构造器字节码 `iconst_1` 证明默认 `verify=true`，会把实例登记进 `resources_to_verify`；集成服务器每 20 tick 校验，而 channel 不是真实资源文件，故单人模式 HUD 会持续渲染红字。文本值不变，wire 兼容性不受影响。见 §5.1。 |
| `core/storage/json/NbtJsonCodec.java` | streaming 路径也排序 key；plain 模式 list 补 `endArray()`；`fallbackTagId` 不复刻数组扫描（**安全**：上游该扫描被 `:510` 无条件覆盖，是死代码，勿"修"，见 §4.2d 同名小节）；null 载荷降级为空值 | 详见 §4.2d「有意偏离上游」。其中 `endArray()` 是修上游真缺陷（`NBTConverter.java:166-171` 会让其后每个 tag 错位，因唯一 streaming 调用方传 `format=true` 而潜伏）。 |
| `core/storage/json/JsonDocuments.java` | 非 object 文档抛异常拒绝，不静默返回空 | 上游 `fromJson` 对空文件返回 null 并让调用方走默认值，会让截断的数据库在下次保存时被空库替换。 |
| `core/identity/` 全体 | 映射快照与审计日志用纯文本自校验行，非 JSON | 上游没有身份映射与审计的对应物（1.7.10 有可验证的 Mojang UUID），故这是新增而非偏离。选纯文本是为规避 Gson 2.2.2 的 API 缺失面，见 §4.2c。 |
| `core/storage/StoragePaths.java` | 非法路径抛 `IOException` 拒绝，不做字符替换 | 上游 `JsonHelper.makeFileNameSafe` 把非法字符替换成 `_`，静默改名。存储边界宁可拒绝也不静默改写玩家进度文件名。另额外拒绝 Windows 保留设备名，上游禁用集不含这些，见 §5.4。 |
| `network/fragment/` 全体 | 分片新增 transfer ID、片数上限、并发 transfer 上限、预留字节上限、空闲超时；单片大小由信封上限反算而非沿用上游的 `bufSize = 20480` | 上游 `PacketAssembly` 的分片容器只有 `size`/`index`/`end`/`data` 四字段、无 transfer ID，服务端按玩家单槽、客户端单全局缓冲，登录连发多类包时交错即静默串包。这是必须偏离项，见 `docs/platform-probes.md`「上游分片缺失的安全边界」与 plan.md 阶段 4 第 4 项。 |
| `network/PacketLimits`、`NbtBounds` | 载荷上限按 **32766** 而非 32767 核算；接收侧先判 `data == null` | `Packet250CustomPayload` 收发侧比较符不对称（构造器 `if_icmple 32767`、`readPacketData` `if_icmpge 32767`），恰好 32767 字节能发出去但对端跳过 `readFully` 并把 `data` 留 null，**静默丢整个包体**。见 §5.4b。 |
| `network/operation/` 的 mutation 框架 | 上游没有对应物：上游 `PacketQuesting` 是单一 handler 按 ID 分发、无 operation ID 去重、无权限策略抽象。本移植拆成「codec + dispatcher + handler 接口 + 权限策略」四层 | plan.md 阶段 4 第 5/6/7 项要求方向/身份/登录态/权限校验与会话内去重，上游结构承载不了。属新增而非偏离。 |
| `network/operation/MutationTransportPackets` | `Packet.apply` 的 catch 内**记 warn**，而 `network/sync/LoginSyncTransportPackets` 同位置完全静默 | 吞异常是必需的（RIC 不隔离 `apply`），但静默会让 receiver 的 bug 无声消失。异源审核指出后改的；未回头改 LoginSync 是为不扩大批次范围，值得后续统一。 |

### 关于 `UuidDatabase` 的 `Map` 契约不对称

审核员曾提 High 说这破坏了 `Map` 契约，建议改成组合。**已核实并驳回，不要重新纠结：**

上游 `IUuidDatabase extends BiMap<UUID,T>`（→ `Map`），且上游 `UuidDatabase` 与 `QuestLine` 都不覆写 `equals`。所以 `hashMap.equals(db)` 为真、反向为假这个不对称**是从上游继承的，不是移植引入的**。建议的改法会让 `QuestLine` 仍然不对称，等于把问题搬家。

真实的下游风险是阶段 3 的变更检测和阶段 4 的集合键，到那时再具体处理。

---

## 7. 推迟的成员

分布在 7 个文件：`api/properties/NativeProps`、`api/questing/IQuest`、`api/questing/rewards/IReward`、`api/questing/tasks/ITask`、`api/storage/IQuestSettings`、`questing/QuestLine`、`questing/party/PartyManager`。

注意标注文本**不统一**——`deferred`、`TODO stages 6/7`、`TODO: Add ... after`、`TODO: Restore ... when` 都用过。要找全推迟点，用宽一点的模式：

```sh
grep -rln -i "eferred\|TODO" src/main/java
```

统一标注文本是个值得顺手做的小改进。

**推迟的接口成员是直接删签名并标注所属阶段，不是留返回假值的占位实现。** 否则会误导后续代码以为权限检查已存在。

| 推迟项 | 依赖 | 目标阶段 |
|---|---|---|
| `IQuest.getState`/`update`/`detect`/`canSubmit`/`isUnlocked`/`isUnlockable`/`canClaim`/`canClaimBasically`/`claimReward` | `EntityPlayer`, `QuestCache`, `ParticipantInfo`, `PartyManager` | 6/7 |
| `ITask.detect` | `ParticipantInfo` | 6 |
| `ITask.getTaskGui`/`getTaskEditor`、`IReward.getRewardGui`/`getRewardEditor` | 客户端 GUI | 5 |
| `IReward.canClaim`/`claimReward` | 玩家身份、参与者信息 | 7 |
| `IQuestSettings.canUserEdit` | 玩家身份、OP 权限、`NameCache`；随 `NameCache` 后续处理，不得遗漏。现在还多一个下游：mutation 的 `MutationPermissionPolicy` 生产实现是 `DENY_ALL` 占位，等它落地才能替换 | 3/7 |
| `PartyManager.SyncPartyQuests` × 3 + `SyncPlayerContainer` | 玩家、`QuestCache`、`NameCache` | 7 |
| `PartyInvitations` | 阶段 4 网络处理器 | 4 |
| `PropertyTypeItemStack`、`NativeProps.ICON`/`CONFETTI_ICON` | `BigItemStack` | 后续 |

### 两条不能照搬的

**`PartyManager.SyncPartyQuests`**：上游用裸 `new Thread(...)` 在后台线程直接改任务完成状态，违反 plan.md §4.3 的主线程约束。必须改为服务端主线程调度或 EventBridge 派发。已写进 `PartyManager` 类注释。

**`IQuestSettings.canUserEdit`**：后续网络层和 GUI 层**不能假设这个权限检查已经存在**。

`NativeProps` 里 `betterquesting:icon`、`betterquesting:confetti_icon`、`betterquesting:frame` 三个存档 key 已在注释和 `NativePropsTest` 的常量清单中保留，`BigItemStack` 落地后按此恢复。

---

## 8. 已知架构债

领域层直接暴露 `net.minecraft.NBT*`。这符合 plan.md 阶段 2 的验收标准（只禁 Forge/FML/客户端类），但代价会在后续显现：

**阶段 3**：golden fixture 测试必须带 Minecraft classpath 跑，不能作为纯 JVM 单元测试独立运行。旧存档解析还要处理 JSON↔NBT 转换。

**阶段 4**：网络 codec 必须自己实现 NBT 的深度、总字节数、字符串长度、集合项数上限。**不能把任意客户端 NBT 直接交给 `readFromNBT`**，那会绕过大小限制和服务端字段授权。

受限 NBT 解码器这一半**已经落地**：`network/NbtLimits` + `NbtBounds` + `BoundedNbtWireCodec` 就是它，目前被 chapter/name 快照 codec 使用（见 §4.4）。**字段白名单那一半仍未做。** 阶段 4 第 7 项的 mutation 框架**回避**了这个问题而非解决它：请求载荷是**不透明有界字节**，框架只保证大小与信封完整性、完全不解释语义，语义校验写进了 `ServerMutationHandler` 的契约。所以第一个真正吃 NBT 载荷的 handler 落地时必须同时建白名单——**不要因为 `NbtBounds` 已存在就认为输入面安全**，大小受限的 NBT 仍然可以携带服务端不该接受的字段。

`PropertyNbtCodec` 单一适配层的建议**仍未实施**。阶段 3 的 B4 批次没有引入它，各数据库直接用 `JsonDocumentStore` + 自己的 persistence 类。这条债还在。

另一条线程契约（已写进 `IPropertyContainer` 注释）：`writeToNBT` 返回的对象经过深拷贝，可以安全交给其他线程编码；`readFromNBT` 修改共享状态，必须在服务端主线程调用。

---

## 9. 环境注意事项

**Claude Code**（Mac 上的原始工作环境；载体上由 Hermes 的 kanban worker 承担同一角色，GateGuard 等 hook 不存在）：

- Bash 工具跑的是 **Git Bash（POSIX sh）**，不是 cmd.exe 或 PowerShell。用 `/dev/null` 而非 `NUL`、正斜杠、`$VAR` 而非 `%VAR%`。
- 会话内**首个 Bash 命令与首次 Edit/Write 会被 GateGuard hook 拦一次**，要求先陈述事实再重试同一操作。照做即可，不是错误。两者要求的事实**不同**：Bash 只要「用户请求是什么 / 这条命令验证什么」两条；Edit/Write 要四条——① 全树搜出所有引用该文件的地方、② 受影响的公共函数/类、③ 若读写数据文件则给出字段名与结构（用脱敏值）、④ 逐字引用用户当前指令。改 Markdown 文档时 ②③ 不适用，照实说明「无代码符号／无程序读取者」即可，但 ① 仍要真的 grep 一遍。
- 需要绕过时可用 `ECC_GATEGUARD=off` 或把 `pre:bash:gateguard-fact-force` / `pre:edit-write:gateguard-fact-force` 加进 `ECC_DISABLED_HOOKS`，但正常批次不建议关。
- 工作目录在 Bash 调用间保持，但 shell 状态（环境变量、函数）不保持。复合命令里 `cd` 可能触发权限提示。
- 优先用 Read/Grep/Glob 而不是 `cat`/`grep`/`find`，输出更可控。
- 派 codex 审核时必须 `-s read-only`，且必须 `< /dev/null`——否则 `codex exec` 等 stdin 等到超时，表现和渠道故障一样。两条都见 §2。

**Windows + Git Bash**：

- 用 `;` 分隔命令比 `&&` 稳定，长命令容易被截断，拆开执行。
- **不要用 `2>nul` 这类 Windows 重定向**。会在工作目录生成名为 `nul` 的文件，而 `nul` 是保留设备名，`rm` 和 `del` 都会 PermissionError。清理方式：`cmd //c "del \\\\?\\<绝对路径>\\nul"`。历史上审核员踩过。
- 源码是 LF，Git 提示 `LF will be replaced by CRLF` 是正常的。
- `.gitignore` 本身是 CRLF，用 `edit` 改它要注意行尾匹配，必要时用 append。
- 符号链接需要管理员权限或开发者模式，所以 3 个 symlink 拒绝测试会被自动跳过，见「当前真实基线」。

**载体（Linux aarch64，Debian，仓库在 `~/code/BetterQuesting-MITE`）**——2026-12-01 从 Mac 迁入后首次在机器上构建，踩到的全是环境坑，不是代码坑：

- **JDK 位置**。机器上唯一的 JDK 是 `~/.local/opt/jdk-17.0.21.1+2`（Temurin 17.0.21.1+2）。2026-12-02 已把 `java`/`javac`/`jar`/`javap` 软链到 `~/.local/bin`，交互式登录 shell 直接 `java -version` 可用；但 **gradle 仍要求显式 `JAVA_HOME`**，非交互环境（如 kanban worker）也未必有 `~/.local/bin` 在 PATH 里。稳妥写法：每条 gradle 命令前先 `export JAVA_HOME=~/.local/opt/jdk-17.0.21.1+2 PATH=$JAVA_HOME/bin:$PATH`。
- **`1.6.4-MITE.jar` 必须手工预置**。fml-loom 0.1（`MinecraftProvider`）不会自己下载它，缺失时报 `Cannot find the 1.6.4-MITE jar file, please make sure the jar file is at: ~/.gradle/caches/fml-loom/1.6.4-MITE/1.6.4-MITE.jar`。迁移时 `~/.gradle` 没带过来，所以这是干净机器上的**必踩坑**。来源是 build.gradle 里声明的 ModdedMITE maven（直连可达）：
  ```sh
  mkdir -p ~/.gradle/caches/fml-loom/1.6.4-MITE
  curl -4 -o ~/.gradle/caches/fml-loom/1.6.4-MITE/1.6.4-MITE.jar \
    'https://maven.limingzxc.top/repository/maven-public/com/mojang/minecraft/1.6.4-MITE/minecraft-1.6.4-MITE.jar'
  ```
  取回后校验：sha1 `071c5084458ace97b767a7cb48699765b4b736b4`（与 maven ETag 一致），6225997 字节，2757 个条目 / 1868 个 class，其中 1561 个是 `a.class`/`aa.class` 形态的混淆名——按名搜 `NBTTagCompound` 零命中是**正常**的，这正是硬规则第 3 条说的那个混淆 jar，不是下错了文件。
- 预置后首次构建会重建 loom 缓存并重映射中间 jar（`Found existing cache lock file, rebuilding loom cache`），约 1 分钟；之后全量 `test --rerun-tasks` 约 40 秒。
- ~~**有一个负载敏感的时序测试**，与载体平台相关而非环境坑。~~ 已修复（`2ab60bf`，见「当前真实基线」末尾）。但它留下的教训仍成立：**并发时序测试不能靠一次绿就算过**——那个测试实测在负载 2.4 单独跑会失败、负载 17 单独跑却通过，负载相关性是概率性的，判定修复是否有效必须反复跑并用反转法对照。
- `strings`、`docker`（当前用户不在 docker 组）在本机不可用；需要看 class 常量池时用 python 的 `re.findall(rb'[\x20-\x7e]{6,}', data)` 代替 `strings`。
- **`runClient` 在载体上不可能成功：LWJGL 2.9.0 的本地库全是 x86/x86-64，aarch64 加载不了**（2026-12-02 §12.9 后实测）。`./gradlew runClient` 会在 `org.lwjgl.Sys.<clinit>` 抛
  `java.lang.UnsatisfiedLinkError: …/loom-cache/natives/1.6.4-MITE/liblwjgl.so: wrong ELF class: ELFCLASS32`，
  并且 `liblwjgl64.so` 的 ELF `e_machine = 0x3e`（x86-64），同样不能在 aarch64 上加载——依赖来自 `org.lwjgl.lwjgl:lwjgl-platform:2.9.0:natives-linux`，这个 artifact 本身只有 x86 版本。因此**本机不只是缺 X 显示**：即使装了 Xvfb + Mesa 软件渲染，客户端仍然起不来。要取 runClient 单帧证据，必须在**带图形会话的 x86_64 环境**（MacBook + Rosetta 下的 x86_64 JVM、或 x86_64 VM）上跑，或者先解决 aarch64 LWJGL2 本地库（大工程，未评估）。本机 `DISPLAY` 为空、没有 Xvfb/Xvnc/xdotool，也印证了这一点。

**Gradle**：

- 默认吞掉测试的 stdout。要看测试内部输出就写文件再读，不要指望 `--info`。
- **javac 的中文警告在 Git Bash 里会显示成乱码**（JVM 按 GBK 输出、终端按 UTF-8 解码），形如 `ע: ĳЩ�����ļ�...`。这是编码问题不是构建错误，实测内容是 deprecation 与 unchecked 提示。判断构建结果看 task 状态与测试 XML，不要试图读这些乱码。
- 不加 `--rerun-tasks` 时 `test` 任务会 `UP-TO-DATE`，`build/test-results/` 留的是上一次的 XML。本文档的测试基线就曾因此过期 8 天。

**仓库约定**：

- 上游参考源码 `BetterQuesting-master/`、`ManyLib-main/` **已提交**（README 有链接引用）。
- `retroEMI-MITE-master/`、`FishModLoader/`、`logs/`、`.pi-subagents/` **不提交**，已在 `.gitignore`。`.pi-subagents/` 是旧 harness 的运行产物残留，当前工作流不再产生它，可以忽略，也不要清理（内含历史审核报告）。
- 提交信息：`type: 中文描述`，英文半角冒号后一个空格，不加 AI 署名。
- 常用 type：`feat`、`fix`、`test`、`docs`、`chore`。

---

## 10. 一次操作失误的记录

会话中途 `git status` 显示 `plan.md` 被删除，我执行了 `git checkout -- plan.md` 恢复它。如果当时用户正在编辑该文件，这条命令可能覆盖了未保存的改动。

事后确认 `plan.md` 里用户添加的 EMI 集成优先级内容完整，并已随 `7a86bfc` 提交。但如果后续发现 plan.md 有内容缺失，从这里查起。

**教训**：工作树出现意料之外的变化时，先 `git diff` 看清楚或先备份，不要直接 `checkout` 恢复。文件"消失"也可能是用户或其他进程正在操作。

---

## 11. EMI 集成

用户已在 `plan.md` 把 EMI 集成标为高优先级，替代原 NEI 集成，参考代码在 `retroEMI-MITE-master/`（不提交）。

但这属于阶段 10 可选兼容模块，**不要提前动**。plan.md §3.2 和 §6 阶段 10 的约束仍然有效：独立 feature flag、运行时模组存在性检查、核心代码无静态引用、缺失不阻止数据库加载和服务器启动。

---

## 12. 阶段 5：客户端 GUI 逻辑层（`client/gui`）

`ea55d27`..`d252b0b` 共 16 个提交建起了这一层，本文档此前**完全没有提到它**——这是本文第二次成规模落后（第一次漏掉阶段 4）。之后 `9ec1f80` 修了投影裁剪并回写本文，再往后 `2ffdf44`/`993ee36`/`422812f` 三个提交（平台绘制目标、屏幕生产路径、只读任务列表）落地时本文又没跟上——第三次落后，已在 §12.7 补齐。

范围界定：§12.1–§12.5 交付的是**纯逻辑层加一个平台适配壳**，全部由 JVM 单元测试覆盖。**没有任何运行时或视觉验证发生过**：没跑 `runClient`、没在游戏内看过一帧。§12.7 之后 `CanvasDrawTarget` 已有真实 MITE 实现，但它同样**从未在 GL 上下文里执行过**。下面每条都是从源码和测试读出来的，不是从运行中观察到的。

### 12.1 分层清单（按提交顺序）

| 提交 | 新增/修改 | 职责 |
|---|---|---|
| `ea55d27` | `GuiScreenCanvasAdapter`、`CanvasAdapterListener`、`CanvasModel`、`CanvasCommand`、`CanvasRect`、`CanvasRectCommand`、`CanvasTextCommand` | Screen/Canvas 适配层与命令值类型；`CanvasModel` 上限 `MAX_COMMANDS = 256`，`CanvasRect` 上限 `MAX_COORDINATE = MAX_DIMENSION = 16384` |
| `ec5cefc` | `CanvasScrollTransform`、`CanvasPoint` | 有界滚动/缩放变换，内容↔局部↔屏幕三空间互转；坐标上限 `MAX_COORDINATE = 1e9` |
| `bad22dd` | `PanelLayoutSnapshot` | 不可变面板布局：自身 canvas + 变换 + 至多 `MAX_CHILDREN = 256` 个直接子节点，子节点变换的 viewport 必须等于其 bounds |
| `596c80d` | `PanelInputHitRoute`、`PanelInputEvent` | 纯命中路由：绝对屏幕坐标，插入顺序即绘制顺序，最后插入者为最上层目标 |
| `f447885` | `CanvasCommandComposition`（改 `CanvasModel`） | 命令合成与裁剪选择：矩形按正面积相交、文本按锚点包含、右/下边半开 |
| `ce1faf7` | `PanelFocusModel` | 不可变焦点状态，给定顺序即导航顺序，畸形请求原值返回 |
| `1a7f424` | `PanelActivationIntent` | 只记录激活意图，不派发 handler、不改焦点 |
| `0facfc1` | `PanelNavigationModel` | 导航意图与当前面板分离，只记录 back/forward/switch 请求 |
| `9aa868c` | `PanelHistoryModel` | 有界历史 + 游标，回退后新增会丢弃前向分支（浏览器语义） |
| `9847a6e` | `PanelHistorySnapshotAdapter` | 只读历史快照 + 受保护的纯导航跃迁 |
| `c0df0e4` | `PanelInteractionState` | 聚合焦点/激活/导航/历史四个值模型 |
| `4865911` | `PanelRenderProjection` | 从一个 state 派生只读绘制命令投影，带每个子节点的 `VisualState` |
| `e961851` | `PanelInteractionController` | 把监听器回调映射为 state 跃迁并发布投影；持有唯一一个 `volatile Snapshot` 可变格 |
| `d70dc96` | 改 `GuiScreenCanvasAdapter` | 把 controller 与 renderer 两个角色接线，输入先给 controller、再给 renderer，都不消费才落到父类 |
| `1802be9` | `CanvasDrawTarget`、`CanvasRenderAdapter` | 绘制接缝（int 坐标 + 打包 ARGB）与最薄渲染适配器 |
| `d252b0b` | 改 `PanelRenderProjection`、`CanvasRenderAdapter` | 投影改为发布**已解析屏幕绘制坐标**，渲染器自身不做任何坐标运算 |

### 12.2 平台依赖边界

`client/gui` 里**只有一个文件**碰平台：`GuiScreenCanvasAdapter.java` 第 5 行 `import net.minecraft.GuiScreen`（`extends GuiScreen`）。其余 22 个文件零 `net.minecraft` / `org.lwjgl` / `GL11` / `FontRenderer` / `Tessellator` 引用，因此不需要游戏客户端就能测。复现：

```sh
grep -rn 'net\.minecraft\|org\.lwjgl\|GL11\|FontRenderer\|Tessellator' \
  src/main/java/com/github/postyizhan/betterquesting/client/gui/
```

`CanvasDrawTarget` 是绘制接缝：只有 `beginClip`/`endClip`/`fillRectangle`/`drawText` 四个方法，全 int 坐标 + 打包 ARGB（与上游 `GuiColorStatic` 的打包一致，主题常量可直接搬）。真实实现在 **platform 层**：§12.7 的 `MiteCanvasDrawTarget`，`client/gui` 本身仍不碰平台。

`ClientPackageIsolationTest` 反向锁死边界：`src/main/java` 里非 `client/`、非 `mixin/` 的源码不得出现 `GuiScreenCanvasAdapter`、`client.gui` 包名、`net.minecraft.GuiScreen`、`org.lwjgl.opengl` 等字样。**§12.7 的 `platform/fml/client/MiteCanvas*` 能通过这条规则是因为路径过滤是 `contains("/client/")`**，`platform/fml/client/` 天然命中——该测试自 `ea55d27` 起未改过，没有单独的豁免清单。代价是这条规则对 `platform/fml/client/` 下的客户端类零约束；若将来要把隔离测试收紧到按包名而非路径子串，先确认这三处仍能通过。

### 12.3 坐标契约

三个坐标空间：**content**（未缩放画布空间，命令的作者空间）→ **local**（相对 viewport 左上角）→ **screen**（绝对屏幕，y 向下，原点屏幕左上）。

**两套上限不同，这一点是坑的根源**：

| 层 | 上限 | 用途 |
|---|---|---|
| `CanvasRect.MAX_COORDINATE` / `MAX_DIMENSION` | `16384` | 整数绘制网格能表达的范围 |
| `CanvasScrollTransform.MAX_COORDINATE` | `1e9` | 变换与选择阶段的浮点算术范围 |

职责划分：

- **选择**归 `CanvasCommandComposition`，且只归它——矩形正面积相交、文本锚点包含、右/下边半开。投影不改变哪些命令被选中，只重写几何。
- **投影**（`PanelRenderProjection`）负责把命令从各自面板的 content 空间经**该面板自己的** `contentToScreen` 映射成已解析绘制坐标。子节点的 `Entry.bounds()` **不再平移**，因为面板 bounds 本身就是变换 viewport，已是屏幕坐标。
- **渲染**（`CanvasRenderAdapter`）不做任何坐标运算，只按模型自带顺序派发，并为同一个 clip 开**至多一个** scissor scope，`finally` 关闭。
- 文本裁剪归 scissor 而不归模型：选择只看锚点，因为量字形需要字体度量，而那只有平台有。

### 12.4 投影裁剪决策（已提交为 `9ec1f80`）

`d252b0b` 之后一次独立只读审核（外部代理）报出三个问题，`9ec1f80` 修的就是它们，与本文回写一起提交。**结论要记住的是决策，不是过程**：

**缺陷**：`toDrawSpace` 对平移后的四条边逐个取整并校验 `CanvasRect` 的 `±16384`，任一边越界就抛异常、丢掉**整个矩形**。但选择层用的是 `1e9`。于是"确实与 clip 相交、只是延伸到 16384 之外"的几何被整块抹掉——典型表现是**满视口背景填充静默消失**：viewport 不在原点，或 `内容宽 × scale > 16384`（比如缩放后的任务地图）就会触发。

**决策：先裁剪到当前 clip，再取整，顺序不能反。**

- 为什么视觉等价：clip 自身就是合法 `CanvasRect`（故裁剪后必然落在 `±16384` 内），而 `CanvasRenderAdapter` 本来就为**同一个** clip 开 scissor，所以裁剪后的填充覆盖的像素与超大填充完全一致。
- clip 要**传进平移步骤**（`toDrawSpace(commands, transform, clip)`），不能就地用全局边界代替：裁到 `±MAX_COORDINATE` 会发布 `(0,0,16384,16384)`、`(15000,-1000,1384,3000)` 这类远超 clip 的几何，已由测试锁死（见 §12.5 反转 2）。
- **仍然丢弃**的唯一情形：裁剪并取整后没有面积（整体不足一个绘制单位，如 scale 0.01 下 20 内容单位 = 0.2 绘制单位）。绘制接缝承诺严格正的宽高。

**文本锚点不裁剪**，这是有意的取舍。锚点是字形盒原点而不是延伸量，移动它会让整行**重排**而不是被裁短；取整因此可能把锚点留在 clip 半开右/下边外**至多半个绘制单位**。这个容差已在 `PanelRenderProjection` 类 javadoc 里明写，与 `CanvasDrawTarget#beginClip` 早就写明的"锚点在 clip 内、字形仍可溢出、由 clip scope 兜住"是同一个容差——半个单位严格小于它。备选方案（取整后重新判 clip、越界即丢）会让 `commands()` 与合成层的选择结果发生分歧，而"选择只归合成层"是这一层的基本不变量，代价大于收益。

两条连带的文档更正：

- `drawCoordinate` 的非有限与越界两个 guard 现在都是**不可达的纵深防御**：`CanvasScrollTransform` 只返回有限坐标；矩形边已裁到 clip 内、文本锚点由选择保证在 clip 内，而 clip 是 `CanvasRect`。保留它们是为了将来哪天这两个性质被破坏时**响亮地丢一条命令**而不是静默发布垃圾。同理 `toDrawSpace` 的 `catch`：选择层用同一个变换算同样的角点，已经排除了会溢出的几何。
- 合成命令上限（256）现在约束的是**平移后存活**的命令数：平移发生在 `append` 之前，所以在平移里被丢掉的命令不计入上限。类 javadoc 原先说"裁剪结果超上限则失败关闭为 `empty()`"，措辞已改为按已发布命令计。

### 12.5 `9ec1f80` 批次验证记录（macOS 上的历史数字）

改动文件只有三个：`client/gui/PanelRenderProjection.java`、`client/gui/PanelRenderProjectionTest.java`、本文。命令与数字是该批在 **macOS** 上实测，**不是当前基线**（当前见「当前真实基线」；载体上 `client/gui` 已增至 117 个测试，`PanelRenderProjectionTest` 仍为 14 个）：

```sh
bash ./gradlew --no-daemon test --rerun-tasks --console=plain
grep -ho 'tests="[0-9]*"\|failures="[0-9]*"\|errors="[0-9]*"\|skipped="[0-9]*"' \
  build/test-results/test/*.xml | awk -F'"' '{s[$1]+=$2} END{for(k in s) printf "%s%s\n", k, s[k]}'
```

- **先写测试（RED）**：3 个失败，实际值分别是 `[]`（满 clip 背景整块消失）、`[]`（viewport 在 x=16000 时同样整块消失）、`CanvasRect[x=-1,y=-1,width=102,height=83]`（scale 1.2 下四条边全部向外取整、越出 clip）。期望值分别是 `CanvasRect[0,0,100,80]`、`CanvasRect[16000,0,200,80]`、`CanvasRect[0,0,100,80]`。
- **修复后（GREEN）**：`tests=1360, failures=0, errors=0, skipped=0`，113 个测试类；`client/gui` 占 102 个测试。
- **反转 1**（把 `confined` 改成恒等，即退回缺陷行为）：恰好那 3 个测试失败，无其他连带失败 → 测试确实锁住了裁剪行为。
- **反转 2**（裁到 `±CanvasRect.MAX_COORDINATE` 而非 clip）：同样 3 个失败，实际值 `CanvasRect[0,0,16384,16384]`、`CanvasRect[15000,-1000,1384,3000]`、`CanvasRect[-1,-1,102,83]` → 测试锁的是"裁到 clip"，不是"裁到全局边界"。
- 反转后均用 Edit 精确恢复并核实过文件真实内容（不用 `sed` 改多行 Java，硬规则第 4 条）。

`PanelRenderProjectionTest` 现有 14 个测试。其中 `publishesATextAnchorAtItsNearestDrawUnitEvenOnTheClipsHalfOpenEdge` 是**特征化测试**（characterization test）：它在修复前后都通过，锁的是 §12.4 那条被选择为"文档化容差"而非"越界即丢"的行为，不要把它当成回归证据。

### 12.6 阶段 5 尚未做的验证与缺口（按 `plan.md` 阶段 5 对表，2026-12-01）

**不要把下面任何一条写成已完成**。以下按 `plan.md`「阶段 5：只读任务 GUI MVP」的工作项与验收逐条对表；`plan.md` 是权威，本表只记状态。

| plan.md 条目 | 状态 | 落点 / 缺口 |
|---|---|---|
| 工作 1：保留 canvas/panel/theme 架构，不以 ManyLib 替换 | **部分** | canvas/panel 逻辑层与坐标契约已落地（§12.1–12.3）；**theme/resource registry 尚未迁移**，上游 `GuiColorStatic` 等主题常量一个都没搬 |
| 工作 2a：`GuiScreenCanvas`、scene、transform、rectangle | 已完成（逻辑层） | `GuiScreenCanvasAdapter`、`CanvasScrollTransform`、`CanvasRect`；`MiteCanvasScreen` 提供生产 Screen 子类 |
| 工作 2b：基础 canvas/panel、文本、按钮、滚动条、物品槽 | **文本 + 面板底色/边框（矩形填充）** | `CanvasTextCommand`/`CanvasRectCommand`；面板 chrome 由 `CanvasPanelChrome` 直发（`33e1ae5`，真机未复验）；**按钮、滚动条、物品槽尚无命令类型**，`CanvasCommand` 是闭集，加类型要同时改 `CanvasCommandComposition` 与 `PanelRenderProjection` |
| 工作 2c：theme/resource registry | **未开始** | 见工作 1 |
| 工作 2d：主页、任务线、任务详情、搜索、书签 | **只读任务列表已能在真机打开（空库）**；搜索只有数据层 | §12.7 的 `QuestListCanvasModel`：标题 + 每任务三行，无交互；§12.11 加了 `QuestListSearch` 过滤与 canvas 重载，但**没有键盘输入接线**，游戏里还输不进查询（**本条已被 §12.15/§12.16 覆盖：逻辑层与屏幕接线已合入，真机仍未验**）；任务线/详情/书签均无。真机只画过「Quest Lines / No quests」（§12.13），**真实任务行从未在游戏里显示过** |
| 工作 2e：任务书打开热键 | **已实现，并在真机验证** | ManyLib `ConfigHotkey`（`betterquesting.openQuests`，默认 `B`，INGAME + PRESS）经 client entrypoint 在 ManyLib handler 阶段注册，回调只调用唯一的 `QuestListScreenOpener.openQuestList()`；见 §12.8/§12.9。2026-12-02 22:3x（两张截图入库时间 22:34:44 / 22:34:46）在 Windows RTX 5080 + 真实单人世界里**真人按 B 成功打开**（画面与边界见 §12.13）。仍未验证：其他按键配置、ManyLib 配置页是否显示这一项、多人/专服环境 |
| 工作 3：Tessellator/GL11/剪裁/字体/tooltip/输入/缩放/纹理封装在客户端适配层 | **剪裁、字体与鼠标滚轮已封装，其余未做** | `MiteCanvasDrawTarget` 封装了 `GL11.glScissor`、`Gui.drawRect`、`FontRenderer.drawString`、`ScaledResolution` 换算；`MiteCanvasScreen.handleMouseInput` 读 `Mouse.getEventDWheel`（§12.10）。**tooltip、纹理绑定、键盘文本输入、物品渲染未封装**；缩放逻辑层有（`CanvasScrollTransform`）且滚轮已接到它的 `scrollBy`，但键鼠事件之外的输入源（拖拽滚动条、键盘翻页）未接 |
| 工作 4：注册 `betterquesting`/`bq_standard` 资源域，迁移纹理、声音、语言文件 | **未开始** | `QuestListCanvasModel.DEFAULT_TITLE` 是英文字面量而非 translation key，javadoc 明写「Lang files are not migrated yet」 |
| 工作 5：不迁 designer、NBT 编辑器、importer、完整 party editor | 符合（范围内） | 这四个都没碰 |
| 工作 6：ManyLib 配置页、`openQuests` 组合热键、基础搜索/滚动/文本输入、HUD 通知 | **部分** | `openQuests` 热键已接入（§12.9），滚轮滚动已接入（§12.10），搜索有数据层但无输入（§12.11，后续 §12.15/§12.16 已补逻辑与接线，真机未验）；HUD 通知未做。`plan.md` §7.3 禁止依赖 ManyLib 未接通的分发 |

验收侧：

| plan.md 验收 | 状态 |
|---|---|
| 854×480、1280×720 与多个 GUI scale 下可查看、滚动、搜索任务 | **部分验证（仅「打开并画出一帧空列表」）**。2026-12-02 在 Windows 真机 854×480（GUI scale 2）+ 单人世界里按 B 打开过一帧（§12.13）；但画面只有「Quest Lines / No quests」，**没有真实任务行、没有滚动、没有搜索输入**，1280×720 与其他 GUI scale、其他分辨率都未试过。逻辑层仍由 `CanvasScrollTransform` + §12.10 滚轮 + §12.11 搜索过滤支撑 |
| 中英文无关键缺失 key，长文本可换行或滚动 | **未开始**。没有语言文件；`QuestListCanvasModel.MAX_LINE_LENGTH = 96` 是 UTF-16 码元上限而非像素宽度，**不换行、不测量**，溢出靠 clip 兜住 |
| 服务端状态变化会刷新客户端任务状态 | **未做**。`LoginQuestSnapshot` 是登录时一次性快照；`network/sync` 没有后续 quest 变更推送，`QuestListScreenContent` 也没有订阅任何变更源 |
| 专用服务器不会加载任何 GUI、GL 或 Minecraft 客户端类 | **纯 JVM 测试覆盖，未做专服 smoke**。`ClientPackageIsolationTest` 锁住非 `client/` 路径不出现客户端类字样，但 `platform/fml/client/` 天然被 `/client/` 子串豁免（§12.2）；`MiteCanvasDrawTarget` 静态引用 `org.lwjgl.opengl.GL11`，**若被任何 common 代码路径触碰会在专服 `NoClassDefFoundError`**。目前没有 common 代码引用它，这一点没有任何测试锁住 |

跨条目的硬缺口（上面表里反复出现的）：

- **运行时验证：2026-12-02 部分解除**。真机按 B 打开过一帧空任务列表（§12.13，证据等级 A）；容器内用软件 GL + 注入快照画出过一屏演示任务（等级 B）。**仍属未验证**：真实任务行（登录同步当前送来的是空快照）、滚动、搜索输入、其他分辨率/GUI scale、多人/专服。
- **视觉验证：只在「文字能按坐标画出来」这一层成立**。scissor 是否真的把字形挡住、裁剪后的填充是否与预期像素一致、缩放下是否有半像素缝、`Gui.drawRect` 结尾 `glDisable(GL_BLEND)` 对后续文本的实际影响——全部未观察（最后一条见 `docs/platform-probes.md`「仍然只能靠运行时确认的」）。真机那帧没有填充矩形，所以 `fillRectangle` 在真机上仍是零观察。
- **`MiteCanvasDrawTarget` 的 GL 调用：已真实执行过（文字）**。真机帧证明 `requireClient()`/`requireFontRenderer()`/`FontRenderer.drawString` 这条链在真实客户端里跑通；但 `fillRectangle`、scissor 深度、状态恢复仍未被单独取证。JVM 测试里它依旧无法构造（`MiteCanvasScreenTest` 用注入的假 target），所以「渲染适配器 → 真实绘制目标 → 屏幕」这条链路只剩「非文字绘制」部分未跑通。
- **异源审核状态**：§12.1–12.7 的**所有**阶段 5 提交，提交信息里都没有 codex/审核记录——无法从 Git 判断哪些批次过了硬规则第 6 条的异源审核。handoff 原文对 §12.4–12.5 曾写「本批未过异源审核」，对 §12.1–12.3 没有提及。接手时若要补审，用 `codex exec review --base <阶段起点> --title stage5`；**在补审前不要把这批当成审过的**。**§12.8 与 §12.9 是例外**：两批都由 `gemini-4-hydrogen-sonar` 只读审过实际 diff（写稿是 GLM，异源），结论 `VERDICT: PASS`，记录在各自小节里。
- **与 `plan.md` 对表方法**：本表是按 `plan.md` 条目逐条打勾的，不是按提交数推断；以后每批收尾时更新本表，而不是只改 §12.x 的叙述。

### 12.7 平台绘制目标、屏幕生产路径与只读任务列表（`f887214`..`422812f`）

本文第三次落后漏掉的批次，共 5 个提交（2 个 docs、3 个 feat）。**测试 1360 → 1403，新增 43 个，恰好等于下列六个新测试类之和**（载体 XML 实数）：`ScissorGeometryTest` 11、`ScissorScopeStackTest` 9、`CanvasDrawGeometryTest` 6、`MiteCanvasScreenTest` 2、`QuestListCanvasModelTest` 9、`QuestListScreenContentTest` 6。

| 提交 | 新增 | 职责 |
|---|---|---|
| `f887214` | `docs/platform-probes.md`「2026-09-01 阶段五绘制 API 探针」 | 只读字节码取证，定下四个绘制操作各自的平台落点（下表）。**没写任何绘制代码** |
| `d927a95` | 同上 | 去掉尾部空行 |
| `2ffdf44` | `platform/fml/client/`：`MiteCanvasDrawTarget`(137)、`ScissorGeometry`、`ScissorScopeStack`(96)、`CanvasDrawGeometry`、`ScissorBox`、`PriorScissorState` | `CanvasDrawTarget` 的真实 MITE 实现，+ 3 个纯逻辑类及其测试 |
| `993ee36` | `platform/fml/client/MiteCanvasScreen`(51) + 测试 | 生产 Screen 子类：`extends GuiScreenCanvasAdapter`，每屏一个 `MiteCanvasDrawTarget`，包私有构造器可注入假 target |
| `422812f` | `client/gui/QuestListCanvasModel`(161)、`QuestListScreenContent`(68) + 两个测试 | 把 `LoginQuestSnapshot` 渲染成只读任务列表 `CanvasModel`；`PanelInteractionState` 初始内容。**是 cherry-pick（原提交 `3390010c`）** |

**平台落点（字节码证据在 `platform-probes.md`，这里只记结论）**：

| `CanvasDrawTarget` 操作 | 实现 | 已知平台陷阱 |
|---|---|---|
| `fillRectangle(x,y,w,h,argb)` | `CanvasDrawGeometry.fillCorners` 换算成两角点 → `Gui.drawRect` | `drawRect` 忽略 `zLevel` 恒画 z=0；**离开时 `GL_BLEND` 关、`GL_TEXTURE_2D` 开且不还原**——未 workaround，对后续文本的实际影响未观察 |
| `drawText(x,y,text,argb)` | `FontRenderer.drawString(text,x,y,argb)`（无阴影重载） | **alpha 0–3 被平台强制不透明**：`isTextVisible` 为假时**丢弃**该命令而不是交给平台（否则半透明文本会画成实心）。接缝里没有阴影/格式化状态，所以选 plain 重载 |
| `beginClip(x,y,w,h)` | `ScaledResolution` 每个作用域**重新取**（缩放会随窗口/设置变，缓存 scale 会把框放错位置）→ `ScissorGeometry.toDeviceScissor` 翻转 y 轴并乘 scale → `ScissorScopeStack.begin` → `GL11.glEnable/glScissor` | MITE 全 jar **没有任何 scissor 设施**，这是自建的；GL 坐标系原点左下、单位是设备像素，而 GUI 是左上原点、缩放后单位，所以必须翻转 + 乘 scale |
| `endClip()` | `ScissorScopeStack.end()` → 恢复父框或 `glDisable(GL_SCISSOR_TEST)` | 嵌套时子框被限制在父框内；**只有最外层作用域进入时读一次 GL 状态**（`glGetInteger` 要求 16 个 int 余量，所以查询 buffer 容量是 16 而不是 4），因为 GL 状态读会 stall pipeline |

`MiteCanvasDrawTarget` 是**最薄的壳**：所有算术与决策都在 `CanvasDrawGeometry`/`ScissorGeometry`/`ScissorScopeStack` 三个纯类里，它们各有 JVM 测试；壳本身只剩平台调用，**在 JVM 测试里无法构造，从未执行过**（见 §12.6）。`requireClient()`/`requireFontRenderer()` 在 client/font 缺失时抛 `IllegalStateException` 而不是回退——这是接线错误不是绘制输入，没有正确的回退矩形。`ScissorScopeStack` 的 `Action` 是三值闭集（`ENABLE_AND_SET`/`SET`/`DISABLE`），`apply` 的 `default` 分支抛 `IllegalStateException`。

**`QuestListCanvasModel` 的契约（`client/gui`，零平台依赖）**：

- 输入是 `LoginQuestSnapshot`——「captured for **one login transfer**」的一次性快照，按其 canonical UUID 序输出；相同快照必产出相同命令列表（每个坐标/颜色/字符串都只由快照与类常量决定）。
- 每条任务 3 行：名称、UUID、描述；`MAX_VISIBLE_QUESTS = (256−2)/3 = 84`，超出保留前 84 条并用一行 notice 报告剩余数——**不静默丢任务**。空快照/null 渲染标题 + `No quests`，不抛。
- fail-closed 细节：控制字符压成空格（一个字段不能变成多行或孤 CR）；空白字段渲染 `-` 而不是空文本命令（接缝禁止）；超 `MAX_LINE_LENGTH = 96` 码元截断加 `...`，**回退一个 UTF-16 代理对**而不是劈开它；省略号用三个 ASCII 点而非 U+2026（平台字体表未必有）。
- **有意不做**：无字体度量，所以 96 是码元上限不是像素宽度，**不换行、不测量**，溢出靠 clip 兜住；§ 格式化码原样透传（上游任务文本作者有意使用）；**不做可见性过滤**——`SECRET`/`HIDDEN` 需要客户端尚不持有的每玩家进度，半正确的过滤比不过滤更糟；标题是英文字面量 `Quest Lines`，不是 translation key。
- `QuestListScreenContent` 把 canvas 装进 `PanelInteractionState` 的根 panel（无子节点、无可聚焦项、无可激活项——这个 MVP 只画文本）；`bounds` 由调用方给因为只有平台知道缩放后的 GUI 尺寸；`tryOf` 对非法 bounds 返回 `Optional.empty()`。**不打开屏幕、不读资源、不绑热键、不碰完成/编辑/奖励**。
- 提交信息明确列出**没做**的：ManyLib hotkey、`Minecraft.displayGuiScreen`、真实资源/字体度量、GL、网络、任务完成/编辑/奖励。该批次结束时**没有任何代码路径会真的把这个 Screen 显示出来**——`MiteCanvasScreen` 与 `QuestListScreenContent` 各自存在，但没有把它们接起来并调 `displayGuiScreen` 的 wiring。**这一条已由 §12.8 改变**：现在存在唯一打开入口 `QuestListScreenOpener.openQuestList()`，但它仍无调用方（无热键），游戏内依旧从未显示过一帧。

本批**没有改任何 `src/main` 下非 `client/`、`platform/fml/client/` 的文件**，`client/gui` 仍是 §12.2 的零平台依赖；隔离靠 `ClientPackageIsolationTest` 的 `/client/` 路径子串（§12.2 已说明其弱点）。

### 12.8 只读任务列表屏幕的打开接线（`7adcc0f`）

把 §12.7 两个「各自存在、从未接起来」的类接上 `Minecraft.displayGuiScreen`。**本批测试 1404 → 1409，新增 5 个，全部在 `QuestListScreenOpenerTest`**（其中 `nullScreenFromFactoryOpensNothing` 是异源审核指出 fail-closed 漏洞后补的）；全量 XML 汇总 1409/0/0/0，120 个测试类。

| 文件 | 职责 |
|---|---|
| `platform/fml/client/QuestListScreenOpener`（新增，148 行） | 四个可注入 seam：`SnapshotSource`、`BoundsSource`、`ScreenFactory`、`ScreenSink`。`open()` 的决策链：无快照 → false（不触碰尺寸/工厂/sink）；`QuestListScreenContent.tryOf` 为空（null 或非正尺寸）→ false；工厂返回 null → false；否则 `sink.open(screen)` 并返回 true。生产入口 `openQuestList()` 用 `ClientQuestState.INSTANCE::current`、`scaledBounds(client)`、`MiteCanvasScreen::new`、`client::displayGuiScreen` 组装。 |
| `QuestListScreenOpenerTest`（新增，5 个用例） | 无快照 / 零尺寸 / null 尺寸 / 工厂返回 null 都不打开且不触碰 sink；正常路径断言打开的是 `MiteCanvasScreen`、`model()` 与 `QuestListScreenContent.of(...).canvas()` 一致、headless `initGui()` 后 `controller.clip()` 等于同一 `bounds`。 |

**关键契约**：bounds 与 `GuiScreen.initGui` 的 `width`/`height` 同源——`scaledBounds` 用 `new ScaledResolution(client.gameSettings, client.displayWidth, client.displayHeight)`，平台在 `displayGuiScreen` → `setWorldAndResolution` 里用同一个构造算出 `width`/`height`。这样内容 `CanvasScrollTransform` 的 viewport 与 `PanelInteractionController` 的投影 clip 必然是同一个矩形，不会出现「内容按 A 布局、clip 按 B 裁剪」。`scaledBounds` 对 `gameSettings == null` 或非正尺寸返回 null（fail closed，不臆造矩形）。

**证据等级**：JVM 测试只覆盖「选哪个 snapshot / 是否打开 / 打开哪个 Screen / clip 是否与 bounds 一致」；`displayGuiScreen` 的真实跳转、`MiteCanvasDrawTarget` 的 GL 调用仍**没有**在 runClient 中观察过——类 javadoc 已如实写明，不要把它读成「GUI 已能显示」。`openQuestList()` 目前**没有调用方**，plan.md 阶段 5 的「任务书打开热键」仍未做。

> **§12.13 更新（2026-12-02 23:xx）**：本节末的「未验证」已被真机证据改变——`displayGuiScreen` 跳转与文字绘制在 Windows 真机上真实发生过（证据等级 A，见 §12.13）；「`openQuestList()` 没有调用方」也已由 §12.9 的热键补上。本段保留为 `7adcc0f` 当时的真实状态。

**异源审核**：写稿 = opencode/GLM 5.4，审稿 = `gemini-4-hydrogen-sonar`（只读，实际 diff 全文经本机 Agent2API 网关送审）。第一轮 `VERDICT: PASS` 但指出 `screens.create(...)` 返回 null 会变成 `displayGuiScreen(null)`（关闭当前界面）却仍返回 true 的 fail-closed 漏洞；本批内已修并加测试锁定，第二轮复审 `VERDICT: PASS`，无阻塞问题。审核输出首轮因 `max_tokens=4000` 被截断（`finish_reason=length`），未把截断的结论当通过，扩到 8000 重跑取到完整 verdict。

### 12.9 ManyLib 打开热键（`cefefae`）

plan.md 阶段 5 工作 2e「任务书打开热键」的最小实现：默认 `B` 键，经 ManyLib 的 `ConfigHotkey` 调 §12.8 的唯一打开入口。**测试 1409 → 1415（+6）**，全量 XML 1415/0/0/0，121 个测试类。

| 文件 | 职责 |
|---|---|
| `platform/fml/client/BetterQuestingClientMod`（新增，20 行） | client-only 入口：`fml.mod.json` 的 `"client"` 列表 → FML 的 `ClientEntrypointMixin` 在客户端调用 `onInitializeClient()`（javap：`invokeEntrypoints("main", ModInitializer)` 之后再 `invokeEntrypoints("client", ClientModInitializer)`）。它只做一件事：把 `QuestListHotkeys::register` 交给 ManyLib 的 `InitializationHandler`。 |
| `platform/fml/client/QuestListHotkeys`（新增，94 行） | `ConfigHotkey("betterquesting.openQuests", "B", …)` + 一个 `SimpleConfigs` 子类（config 名 `betterquesting`）。`register()` 有一次性守卫，做两件事：`ConfigManager.getInstance().registerConfig(CONFIGS)`（同时成为 ManyLib 配置页的数据源）和 `OPEN_QUESTS.getKeybind().setCallback(...)`。回调 `(action, key) -> action == PRESS && openQuestList()`：只有真的打开成功才返回 true 取消按键，否则把按键留给平台。 |
| `QuestListHotkeysTest`（新增，6 个用例） | 配置名/热键名/默认键为 `B`；`PRESS` 打开一次并取消按键；`RELEASE` 不打开；打不开时不取消按键；`register()` 幂等；`registerBindsAReplacingCallbackToTheHotkey` 用 ManyLib 公开的 `KeybindMulti.getCallback()`（不是反射）断言回调真的绑在 `openQuests()` 的 keybind 上，且第二次 `register()` 不换回调。 |

**为什么必须在 ManyLib handler 阶段注册**：ManyLib 在客户端 `Minecraft.startGame` 返回时（它自己的 `MinecraftMixin.onStartGameComplete`）依次调用各 `IInitializationHandler.registerModHandlers()`，**随后**才调用 `InputEventHandler.getKeybindManager().updateUsedKeys()` 重建 key→keybind 映射。更早注册（mod entrypoint 时）没有 `getKeybindManager()` 的 context，更晚注册则 keybind 不在 used-key 刷新之外，按键不会命中。`KeybindSettings.DEFAULT` 的 context 是 `INGAME`（有界面打开时不触发），activateOn 是 `PRESS`。

**专服隔离**：两个新类都在 `platform/fml/client/`，唯一触达路径是 `fml.mod.json` 的 `"client"` entrypoint；common 代码零引用。`ClientPackageIsolationTest` 的 `/client/` 子串豁免照旧（§12.2 的弱点仍在），所以这里靠的是 entrypoint 的 side 语义，不是那个测试。

**证据等级**：JVM 测试只覆盖「注册了什么、回调决策、是否绑定到 keybind」；**没有跑过游戏**，`B` 键在真实客户端里能否打开屏幕、ManyLib 配置页是否真的显示这一项，均未观察。类 javadoc 已如实写明。

> **§12.13 更新（2026-12-02 23:xx）**：`B` 键已在 Windows 真机 + 单人世界里真人按下并成功打开任务列表（证据等级 A）；ManyLib 配置页是否显示这一项仍未观察。

**异源审核**：写稿 = opencode/GLM 5.4，审稿 = `gemini-4-hydrogen-sonar`（只读，实际 diff 全文）。两轮均 `VERDICT: PASS`，无阻塞问题；第一轮的非阻塞建议（测试没证明回调真的绑上 keybind）已用公开 getter 补测锁定，并用反转法确认删掉 `setCallback` 后恰好该测试失败。

### 12.10 鼠标滚轮滚动只读任务列表

plan.md 阶段 5 验收里「可滚动」的最小实现：滚轮事件换算成 content 单位后改写根面板的 `CanvasScrollTransform`，投影随之重新派生。**测试 1415 → 1423（+8，全在 `PanelScrollTransitionTest`）**，全量 XML 1423/0/0/0，122 个测试类。

| 文件 | 职责 |
|---|---|
| `client/gui/PanelLayoutSnapshot.withTransform`（新增） | 返回换了 transform、其余字段不变的等价 layout；viewport 仍须等于 bounds（Builder 校验）。 |
| `client/gui/PanelFocusModel.relayout`（新增） | 把焦点值重绑到新 layout，保留 focusable 列表与 focused id；null 或等价 layout 返回 this。滚动不是用户意图，所以不改焦点。 |
| `client/gui/PanelInteractionState.scrollContentBy`（新增） | 在 Y 轴按 content 单位滚动：非有限/0 delta 返回 this；transform 未变（短内容或已在边界）返回 this；activation/navigation/history 原样保留；`IllegalArgumentException` fail closed 返回 this。 |
| `client/gui/CanvasAdapterListener.onScroll`（新增默认方法） | 默认不消费。 |
| `client/gui/GuiScreenCanvasAdapter.handleScroll`（新增） | 只做路由：controller 先、renderer listener 后，都不消费返回 false。**明确禁止从 `drawScreen` 调用**，保持「绘制不改交互状态」。 |
| `client/gui/PanelInteractionController.onScroll`（实现） | null model、非有限或 0 delta 直接 false；否则进唯一的 `publish()` 门，未附着/无变化都返回 false。 |
| `platform/fml/client/MiteCanvasScreen`（改） | 覆写 `handleMouseInput()`：`super` 先处理同一事件的按键/点击/拖拽，再读 `Mouse.getEventDWheel()`；非滚轮事件为 0，所以不会误触发。正 wheel = 向列表顶部滚动（`scrollY` 减小），传负 delta。`CONTENT_UNITS_PER_WHEEL_NOTCH = 3 * LINE_HEIGHT = 30`（略小于任务块 34）；按事件符号每次步进一个 notch，**不**按 `Math.abs(wheel)/120` 归一化多格事件，这是最小通路的有意取舍。 |

**为什么滚轮读取必须在平台层**：javap `net.minecraft.GuiScreen`（混淆名 `awe`）显示 `handleMouseInput()`（`d()`）只处理点击/释放/拖拽，**完全不读 `Mouse.getEventDWheel()`**；1.6.4 的 `GuiSlot`（`awg`）是在自己的 `drawScreen` 里 `Mouse.next()` + `getEventDWheel()` 轮询的。`handleInput()` 的轮询循环按事件调用 `handleMouseInput()`，所以在平台壳里 override 它是唯一不破坏「绘制不改状态」不变量、也不重复消费事件的接入点。`client/gui` 仍只有 `GuiScreenCanvasAdapter` 碰 `net.minecraft`，滚轮的 LWJGL 读取只在 `platform/fml/client/`。

**边界语义（测试锁定）**：滚到顶部后再向顶部滚返回 false 且 state 原样（`scrollBy` clamp 后与旧值 equals）；滚到底后同理；短内容 `maxScrollY()==0` 时任何方向都不消费；滚出 clip 的文本行锚点按既有契约被丢弃（不是本批引入），测试用滚动后仍可见的行断言位移。

**证据等级**：JVM 测试覆盖位移与投影同步、上下边界、短内容、未附着、零/非有限 delta、焦点保留、适配器路由；**没有跑过游戏**——滚轮在真实客户端能否滚动、一 notch 30 单位的手感、多格事件表现，均未观察。`MiteCanvasScreen` 的 javadoc 已如实写明「未在真实客户端验证」。

**异源审核**：写稿 = opencode/GLM 5.4，审稿 = `gemini-4-hydrogen-sonar` 只读审实际 diff 全文，`VERDICT: PASS`，无阻塞问题。三条非阻塞建议：① javadoc 的滚动方向措辞易读反，已改成「正 wheel 向列表顶部（`scrollY` 减小）」；② 多格滚轮未按 120 归一，已在注释里写明是取舍；③ 超大 delta 走 fail-closed 而不是 clamp，对正常滚轮步长无影响。

### 12.11 只读任务列表的搜索过滤模型

plan.md 阶段 5 验收里「可搜索」的**数据层**（`9f1e83e`）：一个规范化的查询值 + `QuestListCanvasModel` 的过滤重载。**本批不接键盘输入，也不改任何 Screen**，所以游戏内还不能输入查询。**测试 1423 → 1438（+15，全在 `QuestListSearchTest`）**，全量 XML 1438/0/0/0，123 个测试类。

| 文件 | 职责 |
|---|---|
| `client/gui/QuestListSearch`（新增） | 不可变查询值。`of(raw)`：控制字符→空格、strip、`Locale.ROOT` 小写、**最后**截到 `MAX_QUERY_LENGTH=64`（顺序不能反：`İ` 小写展开成 `i`+U+0307，先截后小写会把长度顶到 127）。`matches(quest)` 对 name/description 先按渲染口径展平控制字符再小写包含；`filter(snapshot)` 保持快照顺序、返回不可变列表。空查询匹配一切；null quest 不匹配非空查询（纵深防御）。 |
| `client/gui/QuestListCanvasModel`（改） | `of(snapshot, search)`：只改变画哪些任务，不改变每任务三行的坐标契约；标题变成 `Quest Lines [query] 匹配数`（经 `line()` 限长 96）；零命中渲染 `NO_MATCH_LABEL = "No matching quests"`；溢出提示按**过滤后**数量算。`contentHeight/visibleQuestCount/hiddenQuestCount` 各加一个 search 重载，单参版本一律委托到空查询，行为不变。 |

**为什么 null 字段的容错是「纵深防御」**：`LoginQuestSnapshot.Quest` 的规范构造器用 `validateText` 对 name/description 做 `Objects.requireNonNull`，合法快照里不存在 null 字段；测试用 `assertThrows(NullPointerException)` 锁住这个上游不变量，而 `QuestListSearch.contains` 的 null 分支只防将来有人绕过校验。

**命令上限仍然成立**：标题 1 + 最多 84 个任务 × 3 + 溢出提示 1 = 254 ≤ `MAX_COMMANDS=256`；过滤只减少不增加任务数，标题变长由 `line()` 截到 96 码元，所以不会击穿上限。

**证据等级**：JVM 测试覆盖规范化顺序、`İ` 小写展开后的长度上限、代理对边界、控制字符展平匹配、零命中文案、过滤后 contentHeight/visible/hidden、单参等价性、命令上限 254。**没有键盘输入接线，也没有跑过游戏**——搜索从未在真实客户端里显示或输入过。

**异源审核**：写稿 = opencode/GLM 5.4，审稿 = `gemini-4-hydrogen-sonar` 只读审实际 diff 全文。第一轮 `VERDICT: PASS` 但指出「先截断再小写会突破 64 码元上限」与「匹配用原始字段、渲染用展平字段，口径不一致」；本批内已修（顺序改为小写后再截断，匹配前按渲染口径展平）并加两个测试锁定，第二轮复审 `VERDICT: PASS`，无阻塞问题。剩余非阻塞建议都是重复过滤的性能问题（快照很小，未处理）。

**§12.11 追加（查询编辑，`ae3b438`）**：`QuestListSearch` 增加了 `appended(char)` 与 `withoutLastCharacter()`，为下一步键盘接线做纯值基础。规则：控制字符与孤立代理忽略（回车/Tab 不进查询；单 `char` 无法构成代理对）；追加按单码元小写、再按与 `of()` 相同口径截到 64；结果整体为空白退回共享空查询；退格按 **Unicode 码点**（代理对整体删、组合附加符逐个删），删到空返回共享空值。两处有意取舍写在 javadoc：单 `char` 无法输入补充平面字符；追加的单码元小写与 `of()` 的全串 `Locale.ROOT` 小写在 `İ` 上不完全等价。测试 1438 → 1451（+13）。

### 12.12 打开路径生产接线的回归锁（`4cf7f97`）

**先纠正一个容易误判的前提**：本批次接到的任务描述写「`src/main` 内没有任何 `displayGuiScreen` 调用，`MiteCanvasScreen` 与 `QuestListScreenContent` 未接线」，那是 **§12.8/§12.9 之前**的状态。截至 `360de29`，唯一打开入口已存在且已接线——`QuestListScreenOpener.openQuestList()` 用 `ClientQuestState.INSTANCE::current` 取快照、`scaledBounds(client)` 取视口、`MiteCanvasScreen::new` 造 Screen、`client::displayGuiScreen` 显示，`open()` 用 `QuestListScreenContent.tryOf(snapshot, bounds)` 造内容。接手先 `grep -rn displayGuiScreen src/main` 核对，别照抄旧结论。

**真正缺的是锁，不是接线**：`QuestListScreenOpenerTest` 与 `MiteCanvasScreenTest` 都注入假工厂/假 sink，验证的是 seam 行为；把生产入口里的 `MiteCanvasScreen::new` 或 `client::displayGuiScreen` 删掉、把视口换成 `() -> null`，1451 个测试仍全绿。无头 aarch64 JVM 造不出真实 `Minecraft`（`Minecraft.<clinit>` 还要初始化 `org.lwjgl.opengl.DisplayMode`，本地库加载即失败），所以只能做源码级锁——与既有 `ClientPackageIsolationTest` 同一做法。

| 锁住的东西 | 断言 | 反转法（真实执行过） |
|---|---|---|
| 唯一显示入口 | `src/main/java` 下只有 `QuestListScreenOpener.java` 提到 `displayGuiScreen`；该文件必须有一行 `strip()` 后**恰好等于** `client::displayGuiScreen`（注释行不算） | 删掉 sink 改成 `screen -> { }` → FAILED；保留 `// client::displayGuiScreen` 注释且真代码改空 lambda → FAILED |
| 内容 → Screen 工厂 | `QuestListScreenContent.tryOf(`、`MiteCanvasScreen::new` | 同左 |
| 快照来源 | `ClientQuestState.INSTANCE::current` | — |
| 视口来源 | `() -> scaledBounds(client)`（第 4 个实参，第一轮审核指出原先漏锁） | 改成 `() -> null` → FAILED |

**刻意不做的事**：不为 `MiteCanvasDrawTarget` 造假桩，也不声称「GUI 已能在游戏里显示」。类 javadoc 写明真实 `displayGuiScreen` 跳转仍未观察过，本测试只钉住源码接线。**接线锁是有意设计**：有意改接线（重命名 sink、改写为 lambda、新增第二个界面入口）必须同步改这个测试。

**证据等级**：
- 测试（真实执行）：全量 `clean test --rerun-tasks` = **1453 tests / 0 failures / 0 errors / 0 skipped**，124 个测试类（基线 1451 +2）。
- 反转验证（真实执行）：上表三次反转各自命中对应断言，随后 `git checkout --` 恢复并重跑全绿。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff 两轮，均 `VERDICT: PASS`；第一轮的非阻断意见（漏锁视口参数、注释可绕过）已按最小改法修掉，第二轮确认。
- **未验证**：`displayGuiScreen` 真实跳转、`MiteCanvasDrawTarget` 的 GL 调用、热键在真实客户端按键——都还没在 `runClient` 里出现过。§12.6 里「跑一次 runClient」仍是阶段 5 最紧的缺口。

> **§12.13 更新（2026-12-02 23:xx）**：本条「未验证」已被真机证据覆盖（`displayGuiScreen` 跳转 + 文字绘制 + 真人按 B，证据等级 A）。但仍不要读成「GUI 已好用」：真机只画过空列表的一帧，面板背景/边框与真实任务行都还没有。

**第二轮审核留下的已知残余风险**（低，未处理）：块注释内单独成一行的 `client::displayGuiScreen`（无 `*` 前缀）仍能让逐行匹配通过；`openerWiresQuestListContentThroughTheCanvasScreenFactory` 里另外 4 条是子串匹配，理论上可被注释绕过。进一步收紧（正则剥离注释）会误伤字符串字面量，收益不抵成本。**另有两个同类上游缺口**（第二轮审核提出，属后续独立小批次）：`BetterQuestingClientMod` 向 ManyLib 注册 `QuestListHotkeys::register` 没有测试；`QuestListHotkeysTest` 只断言回调非空，没锁住绑定的目标是 `QuestListScreenOpener::openQuestList`。

### 12.13 运行时证据与 2026-12-02 的基线快照（`33e1ae5`）

本节把「阶段 5 到底验证到哪一步」固化成可复现的基线。**本节不含代码改动**，只记录已提交的事实；数字全部在快照提交上重新测过，不引用旧基线。

写作时的现场：同一工作区正被另一批次连续提交（`0cb70d7` 面板居中、`33e1ae5` 面板背景/边框），两次提交都落在本轮真机取证之后。所以本节**不在工作区跑测试**，而是按提交 `git archive` 到仓库外再测——否则测到的是「某次提交 + 当时未提交改动」的混合状态，数字无法对应任何提交。

#### 12.13.1 基线（可复现）

| 项 | 值 |
|---|---|
| 快照提交 | `33e1ae5`（`feat(gui): 任务列表面板加实底背景与边框`），2026-12-02 23:07 |
| 测试基线 | **1471 tests / 0 failures / 0 errors / 0 skipped**，126 个测试类（2026-12-02 23:11 实测） |
| 主源码 / 测试源码 | 233 / 132 个 `.java`（按提交内容计数） |
| 远端 | 写作时 `origin/main == 33e1ae5`；本地只领先本条 docs 提交，push 后回读一致 |
| 测试数演进 | `1451 → 1453`（`4cf7f97` 打开路径接线锁 +2）→ `1464`（`0cb70d7` 面板居中 bounds +11）→ `1471`（`33e1ae5` 面板背景/边框 +7） |

为什么用隔离副本：工作区在写作期间被另一个批次连续提交，直接 `./gradlew test` 可能测到「某次提交 + 当时未提交改动」的混合状态。做法是 `git archive <commit>` 到仓库外的空目录再跑全量，然后从 `build/test-results/test/*.xml` 逐文件求和 `tests/failures/errors/skipped`：

```sh
git archive 33e1ae5 | tar -x -C /tmp/bqmite-baseline-33e1ae5
cd /tmp/bqmite-baseline-33e1ae5
JAVA_HOME=~/.local/opt/jdk-17.0.21.1+2 PATH=$JAVA_HOME/bin:$PATH \
  bash ./gradlew --no-daemon test --rerun-tasks --console=plain   # BUILD SUCCESSFUL in 38s
python3 - <<'PY'
import glob, xml.etree.ElementTree as ET
tot = [0, 0, 0, 0]
for f in glob.glob('build/test-results/test/*.xml'):
    r = ET.parse(f).getroot()
    for i, k in enumerate(('tests', 'failures', 'errors', 'skipped')):
        tot[i] += int(r.get(k, 0))
print(len(glob.glob('build/test-results/test/*.xml')), tot)   # 126 [1471, 0, 0, 0]
PY
```

#### 12.13.2 `displayGuiScreen` 接线状态与面板几何

- **唯一显示入口**仍是 `QuestListScreenOpener.openQuestList()`（`src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestListScreenOpener.java:127-137`）：`ClientQuestState.INSTANCE::current` → `scaledBounds(client)` → `MiteCanvasScreen::new` → `client::displayGuiScreen` 四个生产实参。`4cf7f97` 的源码级锁（`QuestListScreenWiringTest`）仍有效：删掉任一条实参都会 FAILED（三次反转当时都真实执行过）。
- **面板几何已改**（`0cb70d7`）：`scaledBounds` 原来是整屏 `new CanvasRect(0, 0, width, height)`，现在委托 `panelBounds(w, h)`——`margin = max(6, min(w, h) / 8)`、四边等距、宽高被边距吃光时返回 `null`（沿用原有 fail-closed，不臆造矩形）。新增 `QuestListScreenPanelBoundsTest`（+11，基线 1453 → 1464）。该提交信息记录 `gemini-4-hydrogen-sonar` 只读审两轮 PASS；**我复核的是「代码内容与测试数一致、全量全绿」，没有逐条复核那轮的审核意见**。
- **真机两帧早于 `0cb70d7`**（截图入库 22:34，提交 23:03），所以画面里文字仍从屏幕左上角起画；**「居中带边距之后」的画面还没有人看过**。
- **面板底色与边框已提交**（`33e1ae5`，晚于真机两帧）：新增纯逻辑 `CanvasPanelChrome.frame(rect)`——1 条全幅背景 `0xE0101010` + 4 条 1 单位边框 `0xFF3C3C3C`（上/下/左/右），null 或非正尺寸返回空列表；`MiteCanvasScreen.drawScreen` 用 controller 已发布的 clip 作为面板矩形，先把 chrome 直发到本屏 `CanvasDrawTarget`，再 `super.drawScreen` 委托内容（detached 控制器不画 chrome）。**该批次没有改 `CanvasRenderAdapter` 的选择/裁剪契约**，JVM 测试 1464 → 1471（+7）；真机画面未复验。

#### 12.13.3 runClient 可启动性与所需前置（三种环境，结论不同）

| 环境 | 结论 | 前置 / 依据 |
|---|---|---|
| 本机载体 Linux **aarch64 原生** | **不可启动** | LWJGL 2.9.0 的 `natives-linux` 只有 i386（`ELFCLASS32`）与 x86-64（`e_machine=0x3e`）本地库，客户端在 `org.lwjgl.Sys.<clinit>` 抛 `UnsatisfiedLinkError`。`./gradlew runClient` 仍以 `BUILD SUCCESSFUL` / exit 0 结束——**退出码是假阳性**，判据要看 `run/logs/latest.log`。证据 `docs/evidence/runclient-2026-12-02/00-native-aarch64-lwjgl32-failure.log` |
| Linux **x86_64 容器**（qemu binfmt / `--platform linux/amd64` + Xvfb + Mesa llvmpipe） | **可启动、可出帧** | 两个必需 workaround（都实测过）：① LWJGL 2.9.0 在该环境里选了 **32 位** `liblwjgl.so`，须把 64 位 natives 覆盖成 32 位文件名并用 `java.library.path` / `org.lwjgl.librarypath` 指过去；② 资产目录里 1120 个 macOS `._*` 文件（父批次实测计数）会让 `SoundPool.addSound` 抛 `StringIndexOutOfBoundsException`，须用跳过点号文件的干净 assets 镜像。§9 里「装 Xvfb 也没用」只对**原生 aarch64** 成立 |
| **Windows + 真实 GPU**（RTX 5080） | **可启动、可出帧、按 `B` 能打开任务列表** | 主人手动跑开发客户端 → 单人世界 → 按 `B`；2026-12-02 22:3x。**这是目前唯一拿到「热键 → 打开 → 画出一帧」的证据环境** |

容器路线拿不到「进世界按 B」的证据：注入的 X11 鼠标/键盘事件（XTEST、XSendEvent，有/无 openbox，焦点确认在游戏窗口）全部不被客户端处理，点击后画面仍是标题画面（`02-after-singleplayer-click.png` 是阴性对照）。要么有真实输入源，要么上真机。

#### 12.13.4 单帧画面证据（路径 / 等级 / 能证明什么）

下表的文件都在 `docs/evidence/runclient-2026-12-02/` 下（`git ls-files docs/evidence` 可核）。

| 文件 | 尺寸 · md5 | 证据等级 | 能证明 / 不能证明 |
|---|---|---|---|
| `03-ingame-b-press1-win5080.png` | 854×480 · `71839cdb377cc8cb53c69cd1be040cdb` | **A：真机游戏内**（真实 GPU、真实单人世界、真人按键、生产代码路径，**无取证 harness**） | 证明 `B` → ManyLib 热键 → `openQuestList()` → `MiteCanvasScreen` → `MiteCanvasDrawTarget` 全链路成立，画面是任务列表标题「Quest Lines」+ 空列表文案「No quests」。**不能**证明真实任务行、滚动、搜索、多人 |
| `04-ingame-b-press2-win5080.png` | 854×480 · `9fbca1be37bd736a05945230c9697c7b` | 同上（第二次按下、不同帧） | 第二帧内容与第一帧不同（世界/光影变化），说明是实时渲染而非静态图 |
| `05-container-questlist-injected-snapshot.png` | 640×360 · `3a68d514ca793749f50a3bd8a5d092f5` | **B：软件 GL + 注入快照**（Xvfb + llvmpipe；`-Dbq.evidence.demoQuestList=1` 注入演示快照，`-Dbq.evidence.autoOpen=1` 的 mixin 调**生产入口**） | 证明渲染路径在非真机上也能画出 3 条演示任务。**不能**证明登录同步真的送来快照，**不能**证明按键分发。provenance 见同目录 `05-container-evidence-harness.diff`（该 harness 只存在于 `/tmp` 取证副本，从未进仓库） |
| `01-title-screen-real-frame.png` | 854×480 · `74fd66b7bf00696731863832645283dd` | B：软件 GL，仅标题画面 | 客户端能真实出帧、资源加载完成；与任务列表无关 |
| `02-after-singleplayer-click.png` | 854×480 · `9680cd202fd9da522f8b8b7d66476633` | 阴性对照 | 容器里注入的点击不被处理，点击后仍是标题画面 |

**对真机证据做了独立像素核对**，不只依赖目视转述：854×480 下 GUI scale = 2，白色标题实测落在像素 `x=12..125, y=12..25`（宽度 113 px ≈ Minecraft 字体「Quest Lines」11 字符 × 6 px × 2），其下方 `y=40..53, x=12..109` 是 `0xFF808080` 的「No quests」（97 px ≈ 9 字符 × 6 px × 2）。坐标与「bounds 原点 (0,0) + `PADDING=6`，×GUI scale 2」的几何完全吻合——既证明这两行确实是本项目的 canvas 文本，也证明该帧用的是**整屏原点**那版 bounds（`0cb70d7` 之前）。

**真机帧不能证明的（不要读成「GUI 已经好用」）**：

- 空任务列表：**没有任何真实任务行**被画过，也没有画过滚动后的内容；
- 这两帧里面板没有背景/边框（文字直接压在世界画面上）；`0cb70d7` 的居中与 `33e1ae5` 的背景/边框都在截图之后才提交，**修后的画面未复验**；
- `fillRectangle` 在真机上仍是零观察：这两帧只画文字，而画矩形的 chrome 是 `33e1ae5` 之后才有的，它的真机表现还没人看过；
- scissor 是否真的截住字形、alpha 门限、`Gui.drawRect` 结尾 `glDisable(GL_BLEND)` 对后续文本的影响，**都没有逐项观察**；
- 854×480 之外的尺寸、其他 GUI scale、滚轮、搜索输入，均未在真机上出现。

#### 12.13.5 阶段 5 剩余缺口（按 `plan.md`「阶段 5」顺序，不进入阶段 6-10）

| `plan.md` 条目 | 状态 | 缺口 |
|---|---|---|
| 工作 1：保留 canvas/panel/theme 架构 | 部分 | canvas/panel 与坐标契约已落地；**theme/resource registry 未迁**，上游 `GuiColorStatic` 等主题常量一个没搬 |
| 工作 2a：`GuiScreenCanvas`/scene/transform/rectangle | 逻辑层完成，真机画过一帧 | 无（就本条而言），但只覆盖文字 |
| 工作 2b：基础 canvas/panel、文本、按钮、滚动条、物品槽 | 文本 + 面板底色/边框（真机未复验） | **按钮、滚动条、物品槽没有命令类型**；`CanvasCommand` 是闭集，加类型要同时改 `CanvasCommandComposition` 与 `PanelRenderProjection` |
| 工作 2c：theme/resource registry | 未开始 | 同工作 1 |
| 工作 2d：主页、任务线、任务详情、搜索、书签 | 只读列表可在真机打开（空库）；搜索的数据层 + 键盘接线已合入（§12.15/§12.16），但**真机未验** | 任务线/详情/书签均无；真实任务行从未显示；查询输入未在客户端观察 |
| 工作 2e：任务书打开热键 | **已实现并真机验证** | 其他键位配置、ManyLib 配置页是否显示该项、多人/专服未验证 |
| 工作 3：Tessellator/GL11/剪裁/字体/tooltip/输入/缩放/纹理封装 | 剪裁、字体、滚轮已封装 | **tooltip、纹理绑定、键盘文本输入、物品渲染未封装**；拖拽滚动条/键盘翻页未接 |
| 工作 4：注册 `betterquesting`/`bq_standard` 资源域，迁移纹理/声音/语言 | 未开始 | `DEFAULT_TITLE` 是英文字面量，javadoc 明写「Lang files are not migrated yet」 |
| 工作 5：不迁 designer/NBT 编辑器/importer/party editor | 符合 | 都未碰 |
| 工作 6：ManyLib 配置页、`openQuests` 组合热键、基础搜索/滚动/文本输入、HUD 通知 | 部分 | 热键、滚轮、文本输入逻辑与键盘接线已接（真机未验）；HUD 通知未做；配置页未验 |
| 验收：854×480 / 1280×720 / 多 GUI scale 可查看、滚动、搜索 | **部分**：854×480 打开过一帧空列表 | 其他分辨率/scale、滚动、搜索全未验 |
| 验收：中英文无关键缺失 key、长文本换行或滚动 | 未开始 | 无语言文件；`MAX_LINE_LENGTH = 96` 是码元上限，**不换行、不测量** |
| 验收：服务端状态变化刷新客户端 | 未做 | `LoginQuestSnapshot` 是登录一次性快照，无后续推送，Screen 未订阅变更源 |
| 验收：专服不加载任何 GUI/GL/Minecraft 客户端类 | 纯 JVM 源码锁（§12.14 已补），无专服 smoke | common 引用 `platform/fml/client/` 类型已有测试锁住；**专服真实启动仍未验证** |

跨条目的真实硬缺口，按「下一步最该做」排序：① **真实任务数据从未进过画面**——登录同步链路是通的（`LoginSyncServerWiring` 的 `requiredQuestPayloadSource` → `CommonBootstrap.captureLoginQuestSnapshot`，服务端在玩家登录时发送；单人世界里屏幕能打开，本身就证明客户端收到了一个快照），但那个快照是**空**的，所以只画出 `No quests`；要验证真实列表，需要带任务定义的存档/专服。② 键盘接线已完成并有 JVM 测试（§12.16），但真实按键分发未观察；③ 专服客户端类隔离的源码锁已补（§12.14），但专服 smoke 仍未跑；④ 面板视觉（居中 + 背景/边框）代码已提交但**真机零观察**，`fillRectangle` 首次进入真机路径同样未观察。

> 顺手纠正一条上游备注：`t_c8c47166` 的取证备注写过「登录同步的服务端发送端还不存在」，与现场代码不符（`CommonBootstrap.captureLoginQuestSnapshot` 与 `LoginSyncServerWiring` 都已接线并有测试）；当时的 demo harness 只是绕开了「世界没有任务」这一点，不是绕开「没有发送端」。不要引用那句话。

#### 12.13.6 本节证据等级

- 测试（真实执行）：快照 `33e1ae5` 的隔离副本 `test --rerun-tasks` = **1471/0/0/0**，126 类；XML mtime 2026-12-02 23:11。
- 画面（真实存在、已入库）：A 级两帧 + B 级两帧，md5 见上表；A 级帧的文本位置经像素核对。
- 未验证（明确列出）：居中 + 背景/边框之后的画面、真实任务行（登录同步送来的是空快照，非空快照从未验证）、滚动、搜索输入、其他分辨率、真机 `fillRectangle`、专服 smoke。

### 12.14 专服客户端类隔离的源码锁（`ee839d6`，2026-12-03 00:1x）

`plan.md` 阶段 5 验收第 4 条要求「专用服务器不会加载任何 GUI、GL 或 Minecraft 客户端类」。此前只有 `ClientPackageIsolationTest`，它遍历 `src/main/java` 但**跳过路径含 `/client/` 或 `/mixin/` 的文件**；`platform/fml/client/` 下的 `MiteCanvasScreen`、`MiteCanvasDrawTarget`、`QuestListScreenOpener`、`QuestListHotkeys`、`BetterQuestingClientMod` 全在这个被跳过的路径里，所以 common 类引用它们时测试仍绿，只有专服加载到那个类才 `NoClassDefFoundError`。

新增 `src/test/java/com/github/postyizhan/betterquesting/platform/fml/ClientOnlyTypeIsolationTest.java`：

- `nonClientSourcesDoNotReferenceClientOnlyTypes()`：与既有测试**同一豁免口径**扫描 `src/main/java`，禁止未豁免文件出现 `MiteCanvas`、`QuestListHotkeys`、`BetterQuestingClientMod`、`QuestListScreenOpener`、`org.lwjgl`、`net.minecraft.client`；失败信息带文件路径与 token。带三条正对照防真空通过：源根 `>= 200` 个 java 文件（实测 233）、`platform/fml/client/` 里确实有文件且含 `MiteCanvas`、豁免后实际扫描 `>= 100`（实测 185）。
- `clientEntrypointLivesUnderTheClientPackage()`：锁 `fml.mod.json`——`client` entrypoint 仍是 `BetterQuestingClientMod`、该类文件确实在 `platform/fml/client/`、`main`/`registry` 段落不得指向客户端包（点号 `.client.` 与斜杠 `/client/` 两种写法都查，点号那条是异源审核指出的补丁）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1476 tests / 0 failures / 0 errors / 0 skipped**，127 个测试类（基线 1474 +2）。
- 反转（真实执行，两次都命中）：在 `CommonBootstrap.java` 末尾追加一行含 `MiteCanvasScreen` 的注释 → `nonClientSourcesDoNotReferenceClientOnlyTypes()` FAILED；把 `BetterQuestingClientMod` 同时塞进 `main` entrypoint → `clientEntrypointLivesUnderTheClientPackage()` FAILED。两次改动都已 `git checkout` / 备份还原，工作树回到只剩新测试文件。
  - 操作教训：`./gradlew test --tests <类>` 在「只改源码字节、没改测试输入」时可能被判 UP-TO-DATE（实测 1s `BUILD SUCCESSFUL`，实际没跑）；做实反转验证必须加 `--rerun-tasks`。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff：BLOCKING 无；一条非阻断（`/client/` 对点号全限定名永远不命中）已修并复审 `VERDICT: PASS`。
- **未验证**：专服从未真正启动过；这是源码级锁，不是运行时证明。`ClientPackageIsolationTest` 的 `/client/` 豁免口径本身没有改动。

### 12.15 查询编辑 → 画布重建（键盘接线第 1 片，`250467b`，2026-12-03 00:5x）

阶段 5 验收要求「可搜索」。搜索的**数据层**（`QuestListSearch`）与**画布过滤**（`QuestListCanvasModel.of(snapshot, search)`）早已合入（§12.11），但缺一条把编辑后的查询变成新画布的通路，所以游戏里既输不进查询、也没有内容替换入口。本片只做纯逻辑，**不碰任何 Screen/平台类，也不改 `onKeyTyped` 的键位映射**：

| 新增 | 语义 |
|---|---|
| `PanelInteractionState.withContent(CanvasModel, int contentHeight)` | 换根面板画布 + 按 `max(视口高, contentHeight)` 重算 transform（视口/宽度/scale 不变），焦点/激活/导航/历史原样保留；**滚动重置到顶部**；`null` 画布、非正高度、任何 `IllegalArgumentException` 都 fail-closed 返回原状态 |
| `PanelInteractionController.replaceContent(CanvasModel, int)` | 唯一内容替换入口，走既有 `publish` 门：detached / null / 相等都返回 `false` 且不改状态、不刷新投影 |
| `QuestListQueryState` | 纯值会话（snapshot + bounds + query）：`appended(char)` / `withoutLastCharacter()` / `cleared()` 返回新实例或 `this`，`canvas()` / `contentHeight()` / `visibleQuestCount()` 按需派生，`tryOf` 对不可用 bounds fail-closed |

**决策**：查询变化后滚动**重置到顶部**，不保留旧 offset——过滤改变了可见集合，旧 offset 会指向无关行。javadoc 与测试都写明了这一点。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1487 tests / 0 failures / 0 errors / 0 skipped**，128 个测试类（基线 1476 +11，全在新增 `QuestListQueryContentTest`）。
- 反转（真实执行，两次都命中）：`withContent` 保留旧 scroll → `filteringToStillTallContentStillResetsScroll` FAILED；把 `contentHeight <= 0` 放宽成 `< 0` → `withContentRejectsNullAndNonPositive` FAILED。两次改动都已还原。
  - 教训：`typingFiltersTheCanvasAndResetsScrollToTop` 单独并不足以证明「重置」——过滤后内容短于视口时构造器自己会 clamp 到 0，保留旧 scroll 也只得到 0。真正区分重置与 clamp 的用例必须让新内容**仍然高于视口**（`filteringToStillTallContentStillResetsScroll`）。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff：BLOCKING 无，VERDICT PASS；三条非阻断中两条已采纳（`==` 取代 `equals`、补 `tryOf`/`cleared` 用例），第三条（超大 bounds）不成立——`CanvasRect` 构造器自身就限制 `MAX_DIMENSION=16384`。
- **未验证**：键盘仍未接到游戏，游戏内**仍然输不进查询**；`MiteCanvasScreen.keyTyped` / `GuiScreenCanvasAdapter` / `QuestListScreenOpener` 一个都没改；查询编辑在真实客户端里的输入法、键位、字符集表现全部未观察。

**下一片（已定）**：把键盘接到平台壳——`MiteCanvasScreen.keyTyped` 对可打印字符走 `QuestListQueryState.appended` + `controller.replaceContent`，退格走 `withoutLastCharacter`，并把 `QuestListQueryState` 从 `QuestListScreenOpener` 传进屏幕；另加一条源码级接线锁（照 `QuestListScreenWiringTest` 的口径），因为真实按键分发无法在 headless JVM 里验证。

### 12.16 键盘接线（`34a7d7c`，2026-12-03 01:2x）

§12.15 只做了纯逻辑，屏幕不接键盘，游戏里依旧输不进查询。本片接上，并把「按键 → 新查询会话」抽成可测的纯解析层：

| 组件 | 变化 |
|---|---|
| 新增 `client/gui/QuestListKeyInput` | `apply(state, character, keyCode)`：可打印字符 → `appended`，keyCode 14 → `withoutLastCharacter`，ESC / 控制字符 / 空查询退格 / 孤立代理 / 查询未变化一律 `Optional.empty()`（=「这个键不归搜索管」，调用方必须继续走平台默认处理） |
| `MiteCanvasScreen` | 新增可选 `QuestListQueryState` 构造器（既有构造器全部保留、传 `null` 保持只读）与 `keyTyped` 覆写：编辑成功才 `replaceContent` 安装新画布并吞键；`replaceContent` 返回 `false`（控制器 detached 或状态相等）时不保留新会话、不吞键，继续交 `super` |
| `QuestListScreenOpener` | `ScreenFactory` 新增 4 参 `default` 方法（既有 3 参抽象方法不动，`@FunctionalInterface` 保持），`open()` 构造 `QuestListQueryState.tryOf(...)` 并交给工厂，失败即 `null`（屏幕只读）；生产接线仍是 `MiteCanvasScreen::new` |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1500 tests / 0 failures / 0 errors / 0 skipped**，129 个测试类（基线 1487 +13：`QuestListKeyInputTest` 8、`MiteCanvasScreenTest` +3、`QuestListScreenOpenerTest` +2）。
- 反转（真实执行，2/2 命中）：删掉 `keyTyped` 里的 `QuestListKeyInput.apply` 调用（等价于无接线）→ `typedCharacterRefiltersTheProjectionAndKeepsTheScreenOpen` FAILED；改成无条件吞键 → `typedCharacterOnDetachedControllerFallsThroughAndKeepsTheSession` FAILED。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审 diff：BLOCKING 无、VERDICT PASS；一条非阻断（`open()` 传递 query 无直接覆盖）已补两个用例后复测全绿。
- **已知冗余（诚实记录）**：`KEY_ESCAPE` 分支与 `character < ' '` 可打印门是第二层防御——ESC=0x1B 与 DEL=0x7F 本来就被「非可打印」拦下，控制字符也会被 `QuestListSearch.appended` 忽略。实测把可打印门放宽后相关测试仍绿，所以这两条**没有独立测试能锁住**；保留只为让「什么算文本输入」在解析层可见。
- **未验证**：真实按键分发（GUI 内按 B 再打字）从未在客户端观察；渲染行为一律未改；输入法/中文/特殊键未验。

### 12.17 主题值类型 QuestListTheme（`de5177e`，2026-12-03 02:0x）

`plan.md` 阶段 5 工作 1「保留并移植 canvas/panel/theme 架构」与工作 2c「theme/resource registry」此前未做：任务列表文本色与面板底色/边框色都是硬编码 int。上游 `GuiColorStatic` 依赖 OpenGL 颜色调用，不能直接搬进零平台依赖的 `client/gui`，所以只取任务列表需要的部分：

| 组件 | 变化 |
|---|---|
| 新增 `QuestListTheme` | 不可变值类型（background / border / borderThickness / title / name / id / description / notice）；`DEFAULT` 数值**严格等于**旧常量（纯重构），`LIGHT` 是已定义但**没有任何入口能选中**的浅色变体；紧凑构造器校验 `borderThickness >= 1` |
| `CanvasPanelChrome.frame(panel, theme)` | `null` 主题回退 `DEFAULT`；颜色与厚度取自主题；命令顺序 background→top→bottom→left→right、正尺寸、空列表语义不变。`frame(panel)` 委托 `DEFAULT` |
| `QuestListCanvasModel.of(snapshot, search, theme)` | `null` 主题回退 `DEFAULT`；颜色取自主题；坐标、命令数、`contentHeight` 契约一律不变；两个旧重载委托 `DEFAULT` |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1507 tests / 0 failures / 0 errors / 0 skipped**，130 个测试类（基线 1500 +7，全在新增 `QuestListThemeTest`）。
- 反转（真实执行，命中）：让 `frame(panel, theme)` 忽略传入主题（一律 `DEFAULT`）→ `lightThemeChangesColorsButNotGeometry` 与 `aThickerBorderWidensEveryStripAndKeepsTheCommandOrder` 双双 FAILED，随后还原。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff：BLOCKING 无、VERDICT PASS；两条非阻断注释意见（javadoc 重复词、1x1 面板「one-unit」措辞）已改并复测全绿。
- **流程偏差（如实记录）**：本片先 commit 才补跑异源审核（顺序违规），审核结论 PASS、随后按意见微调注释并 `--amend` 同一提交；没有把未审内容当成已审内容对外宣称。
- 过程中修掉两个真实失败（未放宽断言）：①`QuestListTheme` javadoc 里出现 `org.lwjgl.opengl.GL11` 字面量，被既有 `CanvasRenderAdapterTest.theDrawSeamKeepsNoPlatformRenderingDependency` 的源码扫描抓到（`client/gui` 禁止该字面量，注释也算）；②`LIGHT` 的 border 与 `DEFAULT` 同色，导致「浅色主题确实不同」断言失败。
- **未验证**：没有主题切换、配置项或资源包；Screen 仍只使用默认主题；真机未复验。

### 12.18 Checkbox 任务的纯逻辑（阶段 6 第 1 片，`7f05d81`，2026-12-03 00:4x）

`plan.md` 阶段 6 第 1 项是任务类型。上游 `bq_standard` 的 `TaskBase` / `TaskCheckbox` / `FactoryTaskCheckbox` 在此之前一行都没有移植。本片按 `plan.md` §2.1 的包映射（`bq_standard.*` → `com.github.postyizhan.betterquesting.standard.*`）只做**纯逻辑**，不碰 GUI、网络、detect、奖励：

| 新增 | 语义 |
|---|---|
| `standard/tasks/base/TaskBase` | `TreeSet<UUID> completeUsers`（自然序，输出字节稳定）；`isComplete(null)` 视为未完成不抛；`setComplete(null)` 忽略；`resetUser(null)` = 清空全部；`writeProgressToNBT(nbt, users)`：`users == null` 写全部、否则只写 `users.contains(uuid)` 的，键 `completeUsers`，**空集合也写 tag**；`readProgressFromNBT(nbt, merge)`：`merge == false` 先清空、`true` 合并，非字符串元素 / `data == null` / 空串 / 非法 UUID 一律跳过不抛 |
| `standard/tasks/TaskCheckbox` | 无配置任务：`writeToNBT` 原样返回、`readFromNBT` 空实现；`getUnlocalisedName()` = `bq_standard.task.checkbox`；`getFactoryID()` 取工厂 |
| `standard/tasks/factory/FactoryTaskCheckbox` | 单例 `INSTANCE`，`ID = ResourceKey.parse("bq_standard:checkbox")`，`createNew()` / `loadFromData()` |
| `standard/tasks/StandardTaskFactories` | `register()` 用 `getFactory(id) == null` 先判再注册（`TaskRegistry.register` 重复即抛 `IllegalArgumentException`），可重复调用；纯 common 侧 |
| `CommonBootstrap.initialize()` | 在 `MutationServerWiring.registerReader()` 之后加一行 `StandardTaskFactories.register();`，不动 `initialized` 幂等语义 |

**决策**：

1. **写字符串必须用双参构造**。MITE 的 `NBTTagString(String)` 把参数当**标签名**且 `data` 留 null（`javap -p` 实测两个构造器），上一轮同一片 4 个读回断言全部拿到 `null` 就是栽在这里。现在统一 `new NBTTagString("", uuid.toString())`，并在测试里留了回归哨兵 `miteStringTagRequiresTwoArgumentConstructorToCarryAValue` 锁住这条语义。
2. **工厂声明成 `IFactoryData<ITask, NBTTagCompound>`**（与上游一致），`createNew()`/`loadFromData()` 返回类型仍写 `TaskCheckbox`（协变返回）。第一稿写成 `IFactoryData<TaskCheckbox, NBTTagCompound>` 直接编译失败：Java 泛型不变，`TaskRegistry.register` 只收 `IFactoryData<ITask, NBTTagCompound>`。
3. **任务不持有 `DirtyPlayerSink`**。`QuestInstance.setComplete/resetUser` 已经在 quest 层 `dirtyPlayers.markDirty(...)`，任务对象再报一次会重复；本片不做持久化脏标记，也没有声称接通。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1531 tests / 0 failures / 0 errors / 0 skipped**，131 个测试类（基线 1507 +24，全在新增 `standard/tasks/TaskCheckboxTest`）。
- 反转（真实执行，`--rerun-tasks`，都命中）：① 写侧改回单参 `new NBTTagString(uuid.toString())` → `progressRoundTripsThroughNbt`、`writeProgressWithSubsetWritesOnlySubset`、`readProgressWithoutMergeRebuildsFromScratch`、`readProgressWithMergeKeepsExistingPlayers` 四个 FAILED，还原后全绿；② `StandardTaskFactories.registerIfAbsent` 去掉 `getFactory == null` 判断 → `registrationIsIdempotent` FAILED。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff 两轮，BLOCKING 均为无、`VERDICT: PASS`。第一轮三条非阻断：已采纳两条（`TreeSet.contains(null)` 在非空集合抛 NPE → `isComplete` 加 null 门 + 新用例；`TAG_STRING_ID=8` 魔数+强转 → 改 `instanceof`），未采纳一条（非法 UUID 静默跳过不打日志：本类没有 logger 约定，javadoc 已写明跳过语义）。第二轮另提 `nbt == null` 未防御——与仓库既有约定一致（调用方保证非 null），不改。
- **未验证**：真实存档里的进度 NBT 从未由本类写过或读过（`TaskStorage`/`QuestProgressPersistence` 尚未接 `bq_standard:checkbox` 的端到端存档流转）；`detect()`、奖励、网络同步、客户端 GUI 全部未开始；专服未启动。

**下一片建议**：`plan.md` 阶段 6 的第二个任务类型（`TaskRetrieval`/`TaskHunt` 一类）的纯逻辑，或先给 `TaskStorage.readProgressFromNBT` 补一条 Checkbox 端到端回读（工厂 → 任务 → 进度 → 再读回），把本片与存储层真正串起来。两者都不需要画面。

### 12.19 Checkbox 的存储层保存重载（`e5a85f0`，2026-12-03 01:1x）

§12.18 只证明任务自身的 NBT 往返；阶段 6 验收要的是**保存重载**，即经 `TaskStorage` 的 `taskID` + `index` 信封能把真实任务类型重新构造出来。本片**只新增测试**（`standard/tasks/TaskCheckboxStorageTest`，6 个用例），产品代码零改动：

| 用例 | 锁定内容 |
|---|---|
| `configRoundTripsThroughStorageEnvelopes` | 配置信封里 `taskID == "bq_standard:checkbox"`、`index` 原样；重读后 `getValue(3)` 是 `TaskCheckbox` 而不是 `TaskPlaceholder` |
| `progressRoundTripsThroughStorageEnvelopes` | 两名玩家的进度写→读后都完成、第三人 false（重载 = `readFromNBT` 配置 + `readProgressFromNBT` 进度） |
| `progressSubsetOnlyCarriesListedPlayers` | `users = List.of(A)` 只写 A，重载后 B 未完成 |
| `progressMergeKeepsPlayersAbsentFromIncomingList` | `merge=true` 在已有 B 上合入 A，A/B 都完成 |
| `progressReplaceDropsPlayersAbsentFromIncomingList` | `merge=false` 用只含 A 的列表替换，B 被清掉 |
| `progressWithUnknownIndexIsIgnored` | 进度信封 `index=9` 在只有 index 3 的 storage 上被忽略、不抛、不改状态 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1537 tests / 0 failures / 0 errors / 0 skipped**，132 个测试类（基线 1531 +6，全在新增 `TaskCheckboxStorageTest`）。
- 反转（真实执行，命中）：把 `TaskBase.readProgressFromNBT` 的 `merge == false` 清空分支停掉（改成 `!merge && false`）→ `progressReplaceDropsPlayersAbsentFromIncomingList` FAILED，还原后全绿。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff：BLOCKING 无、`VERDICT: PASS`；两条非阻断均未采纳——① `register()` 提到 `@BeforeAll`（每个用例显式注册与既有 `StorageCompatibilityTest` 口径一致，且不依赖执行顺序）；② 辅助方法硬编码 `completeUsers` 键（同包测试，键名本身就是被测契约，改名应当让测试红）。
- **未验证**：真实存档文件（`QuestProgressPersistence` 落盘 → 重启 → 读回）未跑；本片只到 `TaskStorage` 这一层。专服未启动。**注意**：`TaskStorage` 的进度读只在 `task.getFactoryID().equals(id)` 时才生效，若真实存档里出现别的工厂 ID，会走 placeholder 分支——这条路径本片未覆盖。

### 12.20 Location 任务的配置与纯几何（`872070c`，2026-12-03 01:4x）

`plan.md` 阶段 6 第 2 组是 `Location / Meeting / Hunt`。上游 `TaskLocation` 的 `internalDetect` 里混着平台对象（世界 provider、结构查找、视线 ray trace、发放完成）与纯几何两部分，本片只搬**配置 codec + 位置判定**，`detect` 一律不做（本仓库 `ITask` 也没有 `detect`）。

| 新增 | 语义 |
|---|---|
| `standard/tasks/TaskLocation` | 12 个字段与默认值照上游：`name`（`New Location`）、`structure`、`biome(-1)`、`x/y/z`、`dim`、`range(-1)`、`visible`、`hideInfo`、`invert`、`taxiCab`；`writeToNBT` **总是写满全部键**（`biome` 即使 -1、布尔即使 false）；`readFromNBT` 兼容旧键 `invertDistance`，`biome` 只在数值标签时才读 |
| `distanceTo(x,y,z)` | `taxiCab == false` 欧氏距离；`true` 为 `|dx|+|dy|+|dz|` |
| `isWithinRange(dim,x,y,z)` | 只覆盖上游「`dimension == dim` 且（`range <= 0` 或距离 `<= range`）」，边界含等号 |
| `standard/tasks/factory/FactoryTaskLocation` + `StandardTaskFactories` | 单例工厂 `bq_standard:location`，幂等注册里加一行 |

**决策 / 已知语义**：

1. **空 / 残缺 compound 读出来是「同维度无限范围」**，不是「半径 0 的精确点」：上游用 `getInteger`，缺 `range` 键得 `0`，而 `range <= 0` 在判定里就代表无限。javadoc 明确写了「无限判断必须统一用 `range <= 0`，不能用 `range == -1`」，避免后续 UI/校验两套口径。
2. **`isWithinRange` 只是检测的一部分**，biome / structure / `visible` 视线 / `invert` 取反 / 发放完成全部未实现，检测也还没接到游戏循环——`true` 不代表游戏里能完成。javadoc 与提交信息都写明了这一点。
3. **发现并修掉一个平台 bug**：MITE 的 `NBTTagCompound.getInteger` 在 1 号 byte / 2 号 short 标签上抛 `ReportedException: Reading NBT data`，而 `NbtCompat.isNumeric` 认 1..6 号数值标签——两者口径不一致。`biome` 读取改为 `NbtCompat.isNumeric(...) ? NbtNumbers.readAsInt(nbt.getTag("biome")) : -1`（`NbtNumbers` 是仓库里既有的、按 tag id 分派的唯一收窄实现）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1559 tests / 0 failures / 0 errors / 0 skipped**，133 个测试类（基线 1537 +22，全在新增 `TaskLocationTest`）。
- 反转（真实执行，`--rerun-tasks`，两条都命中）：① 去掉 `isWithinRange` 的维度比较 → `differentDimensionIsRejectedEvenWithUnlimitedRange` FAILED；② `biome` 改回 `nbt.getInteger("biome")` → `nonNumericBiomeIsTreatedAsUnset` 与 `readingEmptyCompoundYieldsUpstreamDefaultsInsteadOfFieldDefaults` 双双 FAILED（正是这个反转暴露了上面第 3 条平台 bug，修复后全绿）。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff 两轮，BLOCKING 均无、`VERDICT: PASS`。第一轮三条非阻断：已采纳两条（`range == 0` 语义写进 javadoc；补 byte/short 数值 `biome` 用例——正是这条用例炸出了平台 bug），未采纳重复命名建议（复核认为 `isWithinRange` + javadoc 足以限定范围）。第二轮两条非阻断未采纳：① 只测 byte/short/int 三种数值标签（long/float/double 的收窄行为由 `NbtNumbers` 自身既有测试覆盖）；② `loadFromData` 断言 `instanceof` 冗余（保留为「工厂返回具体类型」的显式契约）。
- **未验证**：`Location` 从未在游戏里创建、检测、完成或存档；biome/结构/视线三项判定完全没有实现；专服未启动。

**下一片建议**：`TaskMeeting`（同组第二个）的配置 + 纯判定（上游按 `range` 内是否有其他玩家计数），同样不需要画面；之后是 `TaskHunt`（需要实体类型与击杀计数，仍是纯值语义，但事件桥留待后续）。

### 12.21 Meeting 任务的配置与实体类型匹配（`15d9fac`，2026-12-03 01:5x）

阶段 6 第 2 组的第二个成员。上游 `TaskMeeting.detect` 同样混着平台对象（`getEntitiesWithinAABBExcludingEntity`、`EntityList.stringToClassMapping`、`ItemComparison.CompareNBTTag`），本片只做**配置 codec + 候选过滤的纯值部分**。

| 新增 | 语义 |
|---|---|
| `standard/tasks/TaskMeeting` | `idName`（`Villager`）、`range(4)`、`amount(1)`、`ignoreNBT(true)`、`subtypes(true)`、`targetTags`；NBT 键 `target`/`range`/`amount`/`subtypes`/`ignoreNBT`/`targetNBT` |
| `matchesEntityType(id, assignable)` | `subtypes == true` 只看平台的子类型判定、`false` 只认 ID **完全相等**（区分大小写）；`null` ID 一律 false |
| `reachedBy(count)` | `count >= max(1, amount)`，对齐上游 `if (++n >= amount)`——计数先自增再比较，所以 `amount <= 0` 也至少需要 1 个匹配 |
| `FactoryTaskMeeting` + 注册 | 单例工厂 `bq_standard:meeting` |

**平台防御（本片新增的一类约定）**：

- `range`/`amount` 走 `NbtCompat.isNumeric` + `NbtNumbers.readAsInt`：`getInteger` 在 byte/short 标签上抛 `ReportedException`（§12.20 实测），读数不能直接用它；非数值 → 0（与上游空 compound 同义）。
- `subtypes`/`ignoreNBT` 走「仅 1 号 byte 标签才 `getBoolean`，否则 false」：`getBoolean` 在 int 标签上同样会抛。
- `targetNBT` 先判 10 号复合标签；`writeToNBT` 对 `idName`、`targetTags` 为 `null` 兜底（公开字段会被编辑器直接写）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1583 tests / 0 failures / 0 errors / 0 skipped**，134 个测试类（基线 1559 +24，全在新增 `TaskMeetingTest`）。
- 反转（真实执行，`--rerun-tasks`，三条都命中）：① `matchesEntityType` 的两个分支对调 → 5 个匹配用例 FAILED；② `target` 去掉 8 号标签判断 → `missingTargetKeyKeepsDefaultTarget` 与 `nonStringTargetKeyKeepsDefaultTarget` FAILED；③ `readNumericOrZero` 改回 `getInteger` → `numericRangeAndAmountAcceptByteAndShortTags` FAILED。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff 三轮。第一轮 **BLOCK**（`range`/`amount` 未做标签类型防御，会崩在 byte/short 上）+ 三条非阻断；全部采纳后第二轮 PASS，另提 `idName == null` 兜底（第三轮前修掉）。非阻断里未采纳的没有。
- **未验证**：`detect` 完全未实现（没有实体查询、没有 NBT 比较、没有发放完成）；`TaskMeeting` 从未在游戏里创建或完成；专服未启动。

**下一片建议**：`TaskHunt`（同组第三个，需要实体类型 + 击杀计数，纯值语义仍可测），或 `TaskRetrieval` 的物品计数规则。两者都不需要画面。

### 12.22 带每玩家计数的任务基类（`797d1f0`，2026-12-03 02:1x）

阶段 6 第 3 组（Hunt）的前置。上游 `TaskHunt`/`TaskRetrieval` 都继承 `TaskProgressableBase<T>`，本片只搬基类，**不含任何具体任务**。

| 新增 | 语义 |
|---|---|
| `standard/tasks/base/TaskProgressableBase<T>` | `TreeMap<UUID,T> userProgress`；`setUserProgress` 忽略 null uuid/value；`getUsersProgress` 抽象（子类缺省 0）；`resetUser` 覆盖后同时清完成集合与计数（`null` = 全部） |
| 进度持久化 | 在父类 `completeUsers` 列表之外再写 `userProgress` 列表（每条 compound：`uuid` 字符串 + 子类定义的值键，Hunt 将是 `value`）；`merge=false` 清空、`true` 合并；只写 `users` 子集；空列表也写 tag |
| 批量接口 | 用 `Map<UUID,T>`（`LinkedHashMap`，保持传入顺序）替代上游 `List<Tuple2<UUID,T>>`——本仓库没有 `Tuple2`，也不新建 |
| 坏条目策略 | 非 10 号元素、`uuid` 非 8 号标签、`UUID.fromString` 的 `IllegalArgumentException`、子类值读取的 `IllegalArgumentException | net.minecraft.ReportedException` 四道门跳过；**`NullPointerException` 等实现缺陷不吞** |

**决策**：

1. `readProgressFromNBT` 走 `setUserProgress` 而不是直接 `put`：子类返回 `null` 时被忽略，否则 `getUsersProgress` 的「`containsKey` 区分有无记录」语义会被破坏，且写回时会把 null 交给子类（拆箱 NPE）。
2. 脏标记仍不做：`QuestInstance` 在 quest 层 `markDirty`，任务对象再加一层会重复。
3. catch 收窄到 `ReportedException`（MITE 的 NBT 读取异常）而不是 `RuntimeException`，避免把子类缺陷当成坏数据吞掉。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1608 tests / 0 failures / 0 errors / 0 skipped**，135 个测试类（基线 1583 +25，全在新增 `TaskProgressableBaseTest`，用一个内部 `CountingTask` 子类驱动）。
- 反转（真实执行，`--rerun-tasks`，两条都命中）：① 去掉 `merge == false` 时对 `userProgress` 的清空 → `readProgressWithoutMergeDropsExistingProgress` FAILED；② 子集过滤取反（`!users.contains(uuid)`）→ `writeProgressWithSubsetWritesOnlyThatSubset` 与 `writeProgressOmitsPlayersNotInSubset` FAILED。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff 两轮。第一轮 **BLOCK**（`readProgressFromNBT` 绕过 `setUserProgress`，子类返回 null 会污染映射）+ 两条非阻断（`catch RuntimeException` 过宽、`bulkProgress` 未防御 null）；全部采纳后第二轮 PASS。
- **未验证**：没有任何具体任务使用它；玩家计数从未在游戏里增减；专服未启动。

**下一片建议**：`TaskHunt`（`idName`/`damageType`/`required` + 击杀计数规则 `Math.min(required, current+1)`），纯值可测；`detect` 与击杀事件桥留待后续。

### 12.23 Hunt 任务的击杀计数（`e7f8cf5`，2026-12-03 02:4x）

阶段 6 第 3 组的第一个任务类型，接在 §12.22 的 `TaskProgressableBase<Integer>` 上。

| 新增 | 语义 |
|---|---|
| `standard/tasks/TaskHunt` | `idName("Zombie")`、`damageType("")`、`required(1)`、`ignoreNBT(true)`、`subtypes(true)`、`targetTags`；进度值键 `value`（int） |
| `acceptsDamageType(String)` | `damageType` 为空 → 任何来源（含 `null`）都接受；否则 `null` 拒绝、非 null `equalsIgnoreCase` |
| `matchesEntityType(id, assignable)` | `subtypes` → 只看子类型；否则只认 ID 完全相等；`null` ID false |
| `advancedCount(int)` | `Math.min(required, Math.max(0, current) + 1)`——负值先归零，且不越过 `required` |
| `reachesRequired(int)` | `count >= required`，`required <= 0` 时第一次击杀即达标（上游 `Math.min` + `np >= required` 同义） |
| `FactoryTaskHunt` + 注册 | `bq_standard:hunt`，与 checkbox/location/meeting 一样幂等注册 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1643 tests / 0 failures / 0 errors / 0 skipped**，136 个测试类（基线 1608 +35，全在新增 `TaskHuntTest`）。
- 反转（真实执行，命中）：`advancedCount` 去掉 `Math.min(required, ...)` → `advancedCountNeverExceedsRequired` 与 `nonPositiveRequiredIsReachedByTheFirstKill` 双双 FAILED，还原后全绿。
- 审核（真实执行）：写稿 opencode/GLM 5.4，`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮：BLOCKING 无、`VERDICT: PASS`。
- **已知未修（审核指出的非阻断，本片预算内未动，下一片应处理）**：① `advancedCount(Integer.MAX_VALUE)` 的 `+1` 溢出，应改饱和处理；② `writeUserProgressToNBT` 对 `null progress` 会拆箱 NPE；③ `TaskHunt` 里有一行中文注释与其它英文 javadoc 风格不一致；④ `getUsersProgress(null) == 0` 目前是子类特例，审核建议收口到基类契约。
- **未验证**：击杀事件桥（`onKilledByPlayer`）完全未实现，Hunt 在游戏里永远不会推进；专服未启动。

### 12.24 Hunt 计数边界与空安全收口（`a8cb39c`，2026-12-03 03:1x）

本片只做 §12.23 异源审核列出的四条非阻断项，不新增任务类型：

| 改动 | 语义 |
|---|---|
| `TaskHunt.advancedCount` | 改为 `if (required <= 0 \|\| currentCount >= required) return required;`，其余 `Math.max(0, currentCount) + 1`。消除 `currentCount == Integer.MAX_VALUE` 时 `+1` 溢出为负的路径；`required <= 0` 时任何计数都直接返回 `required`，与上游 `Math.min(required, current + 1)` 同义 |
| `TaskHunt.writeUserProgressToNBT` | `progress == null` 写 `0`，不再拆箱 NPE（基类 `bulkProgress` 本身不存 null，此项只防外部/子类传入） |
| `TaskProgressableBase.progressOf(uuid, zero)` | 新增 `protected final` 统一入口：`uuid == null` 返回调用方给的零值，否则委托 `getUsersProgress`；抽象方法 javadoc 写明「子类必须对 null 返回零值、不得直传 `TreeMap`（自然序 `get(null)` 抛 NPE）」 |
| 注释语言 | `TaskHunt.getUsersProgress` 上方中文注释改成英文 javadoc，与同文件其余注释统一 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1647 tests / 0 failures / 0 errors / 0 skipped**，136 个测试类（基线 1643 +4）。新增用例：`advancedCountSaturatesAtIntegerMaxValue`、`advancedCountWithNonPositiveRequiredReturnsRequiredForBelowTargetCount`、`writeUserProgressWithNullProgressWritesZero`、`progressOfReturnsZeroForNullUuid`。
- 审核（真实执行）：写稿 opencode/GLM 5.4；`gemini-4-hydrogen-sonar` 只读审实际 diff。**第一轮 `VERDICT: BLOCK`**——指出 `required <= 0 && currentCount < required`（如 `required=0, currentCount=-1`）会返回 1 而非 `required`，与旧实现/上游不符；按建议改成 `required <= 0 ||` 并补用例后，**第二轮 `VERDICT: PASS`**。
- 未修的非阻断（第二轮指出，留给后续片）：① `getUsersProgress` javadoc 里「`progressOf` relies on this」表述不准（`progressOf` 对 null 已短路），且 `progressOf` 是 `protected`，外部调用方用不到；② `advancedCountSaturatesAtIntegerMaxValue` 可再补 `currentCount == Integer.MAX_VALUE - 1` 一例。
- **未验证**：击杀事件桥仍未实现，Hunt 在游戏内不会推进；专服未启动。本片无任何画面产出。

### 12.25 任务判定的 NBT 标签匹配工具（`c7acec3`，2026-12-03 04:0x）

上游 `ItemComparison.CompareNBTTag(NBTBase required, NBTBase sample, boolean partial)` 是 Hunt / BlockBreak / Interact / Retrieval 判定的公共底座（「期望标签 vs 实际标签」）。本片只移植这个纯工具，不接任何任务类。

| 文件 | 内容 |
|---|---|
| `api/util/NbtTagComparison` | `compare(required, sample, partial)` + `compareCompounds(required, sample, partial)`；私有分支：空门、类型门、compound、list、int 数组、byte 数组、字符串、数值、兜底 `equals` |
| `api/util/NbtTagComparisonTest` | 31 个用例，覆盖每条分支正反例、槽位消耗、空门对称性、键名无关的字符串比较、数值拓宽 |

**语义要点**（逐条对齐上游 `ItemComparison.java:50-172`）：

- 空门先于类型门：null / 空 compound / 空 list 都算 empty，**两个空标签不论种类都相等**；一空一不空直接 false。
- compound：required 的键必须都在 sample 中且递归匹配，sample 多余的键忽略，`partial` 在该层不起作用。
- list：长度门（`partial` 时允许 sample 更长），required 每个元素只需在 sample 中找到匹配，顺序无关、样本元素**可复用**。
- int/byte 数组：同一长度门，但样本槽位**一次性消耗**（`used[]`），所以 `[1,1]` 不匹配 `[1]`、也不匹配 `[1,2]`。
- 字符串：按 `((NBTTagString) t).data` 比较。MITE 的 `NBTBase.equals` 会把标签 name 一并比较，双方来自不同 compound 时 name 是各自键名，直接 `equals` 会误判不等；1.7.10 的 `NBTTagString.equals` 只比 data。
- 数值：任一侧 float/double → `doubleValue()` 比较，否则 `longValue()` 比较（int 1 == byte 1 == short 1 == long 1 == float 1.0）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1678 tests / 0 failures / 0 errors / 0 skipped**，137 个测试类（基线 1647 +31）。
- 反转（真实执行，命中）：删掉 int 数组分支里的 `!used[j] &&` → `intArraySlotIsConsumedOnce` FAILED（31 tests completed, 1 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 共四轮——R1 指出数值本该按上游拓宽而我方按自然类型比较（实现已改回上游规则）、R2 指出 `compareCompounds` javadoc 与空门矛盾且 list 复用用例长度写错、R3 指出数组槽位用例的正例写反、R4 `VERDICT: PASS`。**期间还真实跑出两处测试期望错误**（空 compound vs 空 list 应为 true；`[1,1]` 对 `[1,2]` 应为 false）并当场修正断言，没有放宽任何断言。
- **未验证**：没有任何任务类使用它（下一片接 BlockBreak）；专服未启动；无画面产出。

### 12.26 BlockBreak 任务的配置、每规格计数与匹配（`99db9bf`，2026-12-03 04:5x）

阶段 6 第 3 组第一个任务类型。上游 `TaskBlockBreak` 的纯逻辑部分：配置读写、每规格计数、匹配规则；**事件桥（`onBlockBreak` 的方块/坐标/TileEntity 采集）与完成授予仍未接**。

| 新增 | 语义 |
|---|---|
| `standard/tasks/BlockTypeSpec` | 上游 `NbtBlockType` 的纯值类型：`blockId`(默认 `""`)、`meta`(默认 -1)、`amount`(默认 1)、`oreDict`(默认 `""`)、`tags`(空 compound)；读写 `blockID`/`meta`/`nbt`/`amount`/`oreDict`。**空 compound 读出的是 `meta=0`/`amount=0`**（上游 `getInteger` 默认值），不等于字段默认值 |
| `BlockTypeSpec.matches` | `meta < 0 \|\| meta == 32767`（`OreDictionary.WILDCARD_VALUE`）为通配；命中 =（声明了 oreDict 且调用方判定命中）或（blockId 相等且 meta 条件成立），两条路径都必须再过 `NbtTagComparison.compareCompounds(tags, candidateTags, true)` |
| `TaskBlockBreak` | `blocks` 为 spec 列表；读时先 clear，再读 `blocks`，最后在 `blockID` 为 string 时**无条件追加**旧键规格（上游行为）；写时只写 `blocks`（空也写） |
| `TaskBlockBreak` 进度 | `int[]` 长度 = 规格数；`getUsersProgress` 返回副本（长度不符/无记录/`null` → 全 0）；读支持 `data` 为 int 列表（legacy）与 int 数组两条路径，截断补零不抛 |
| `advance` / `isSatisfied` | 单次破坏只推进**第一个**匹配规格（上游 `break`），已满返回 false 且不改数组、不穿透后续规格；`isSatisfied` 要求所有规格 `progress[i] >= amount`，空规格列表视为满足 |
| `FactoryTaskBlockBreak` + 注册 | `bq_standard:block_break`，`StandardTaskFactories.register()` 幂等注册 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1771 tests / 0 failures / 0 errors / 0 skipped**，145 个测试类（基线 1678 +93；`TaskBlockBreakTest` 内 8 个 `@Nested` 组：spec codec 25、任务配置 17、匹配 2、进度数组 8、进度 NBT 11、advance 15、isSatisfied 8、工厂 7）。
- 反转（真实执行，4/4 命中）：把 `advance` 的 `progress[i] >= amount` 改成 `>= amount + 1` → `fullSpecReturnsFalseAndDoesNotAdvance`、`repeatedAdvancesStopAtAmount`、`fullFirstMatchDoesNotFallThroughToLaterSpec`、`zeroAmountSpecNeverAdvances` 四条 FAILED（93 tests completed, 4 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 两轮。R1 `VERDICT: PASS`，两条非阻断（`WILDCARD_META` 的 javadoc 措辞把「负数或 32767」说成「this value or below」、一处 `assertFalse(a && b)` 写法不直观）已修；R2 复核两处改动未改变语义、`VERDICT: PASS`。
- **本片自定的一处实现细节**：`readUserProgressFromNBT` 在调 `getIntArray` 前先判 `data` 的 tag id 是否为 11——javap 实测 MITE 的 `getIntArray` 类型不符时抛 `ReportedException` 而不是返回空数组，与「进度读入不得抛」的目标冲突。
- **未验证**：`onBlockBreak` 事件桥完全未接（游戏里打方块不会推进任务）；方块注册表未参与，新建任务的默认规格 `blockId` 为空、永远匹配不上；专服未启动；本片无画面产出。

### 12.27 物品规格的存档格式与匹配规则（`878a60d`，2026-12-03 05:2x）

上游 `BigItemStack` + `ItemComparison.StackMatch`/`OreDictionaryMatch` 的纯逻辑移植，是 Interact / Retrieval 任务的物品匹配底座。不引用 `Item`/`ItemStack`/`OreDictionary`。

| 内容 | 语义 |
|---|---|
| 字段与默认值 | `itemId=""`、`meta=0`、`amount=0`、`oreDict=""`、`tags`（空 compound，可被置 null） |
| codec | `id`（字符串；数值标签 1..6 读成十进制串）、`Count`、`Damage`、`tag`、`OreDict` 全部无条件写；`tag` 只在 id 10 时读，否则空 compound；`OreDict` 只在 id 8 时读（MITE 防御性改写） |
| 负 Damage | 读时归一化为 `32767`（上游 `loadItemStackFromNBT:177`），写回存 32767 而不是原负数 |
| `matches` | 复刻 `StackMatch(target, candidate, !ignoreNbt, partial)`：id 精确相等 → 损伤门 `meta == candidateMeta \|\| damageable \|\| meta == 32767`（**只认 target 侧**）→ `ignoreNbt` 直接过，否则 `NbtTagComparison.compareCompounds(tags, candidateTags, partial)` |
| `matchesOreDict` | 复刻 `OreDictionaryMatch`：`candidateOreDictMatch && (ignoreNbt \|\| compareCompounds(candidateTags, tags, partial))`，即 **candidate 的 tags 是 required、规格的 tags 是 sample**，与 `matches` 方向相反 |
| `hasOreDict` | `oreDict != null && !oreDict.isEmpty()` |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1831 tests / 0 failures / 0 errors / 0 skipped**，149 个测试类（基线 1771 +60，`ItemTypeSpecTest` 四个 `@Nested` 组：codec 20、matches 25、matchesOreDict 12、hasOreDict 3）。
- 反转（真实执行，命中）：`matches` 的损伤门去掉 `damageable ||` → `damageableTargetIgnoresMeta` FAILED（60 tests completed, 1 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 两轮。R1 `VERDICT: PASS` + 三条非阻断（`OreDict` 未判标签类型、参数名 `candidateDamageable` 与实际语义易混、缺一条空 tags 拒绝用例），全部已修并补测试；R2 复核无语义变化、`VERDICT: PASS`。
- **真实测试抓出 3 处测试期望错误**（用 `new ItemTypeSpec()` 的空 id 去匹配 STONE、以及空 tags 双向比较的期望写反），已按实现语义修正，未放宽断言。
- **未验证**：尚无任务类使用它（下一片 `TaskInteractItem` 配置 + 规则）；物品注册表未参与；专服未启动；无画面产出。

### 12.28 InteractItem 任务的配置、命中门与计数（`409abb1`，2026-12-03 05:5x）

阶段 6 第 3 组的第二个任务类型，接在 §12.26、§12.27 的两个纯值类型（`BlockTypeSpec`、`ItemTypeSpec`）上。**事件桥（`onInteract` 的方块/物品/TileEntity 采集与 `detect`）仍未接。**

| 内容 | 语义 |
|---|---|
| 配置键 | `item`（BigItemStack compound，缺失/空 id/空白 id → 不限制物品）、`block`（NbtBlockType compound，缺失时按空 compound 读出默认值）、`ignoreNbt`、`partialMatch`、`requiredUses`、`onInteract`、`onHit` |
| `shouldCount(isHit)` | 复刻上游 `(!onHit && isHit) || (!onInteract && !isHit)` 的取反：只统计配置允许的事件类型 |
| `matchesBlock(...)` | `targetBlock.blockId` 为空 → 放行（含被交互对象不是方块）；有方块限制且 `blockId == null` → false；否则委托 `BlockTypeSpec.matches` |
| `matchesItem(...)` | `targetItem == null` → 放行；声明了 oreDict → 只走 `ItemTypeSpec.matchesOreDict`（不再比 id/meta），否则 `ItemTypeSpec.matches` |
| `advancedCount` / `reachesRequired` | 与 §12.24 Hunt 同口径：`required <= 0 \|\| current >= required` 直接返回 `required`，否则 `Math.max(0, current) + 1`；`count >= required` 才算达标（负计数不满足） |
| 工厂 | `bq_standard:interact_item`，`StandardTaskFactories` 幂等注册 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **1918 tests / 0 failures / 0 errors / 0 skipped**，156 个测试类（基线 1831 +87，`TaskInteractItemTest` 七个 `@Nested` 组）。
- 反转（真实执行，多次命中）：把 `block` 读取改回「缺失即保持默认」→ 恰好两个锁定用例 FAILED；把「空白 id 视为无物品」改回只看 key 存在 → `blankItemIdReadsAsNullTargetItem` FAILED；还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，三条非阻断（空串 `id` 应视为无物品、测试方法名笔误、缺 `partialMatch=false` 透传用例）全部修完并补测试。
- **真实测试抓出 2 处测试期望错误**：`reachesRequired(-1)` 被当成满足（应为 false，上游只做 `>=`）；以及「block 键缺失保持字段默认」与上游读空 compound 不一致（实现已改成上游语义）。
- **未验证**：`onInteract` 事件桥完全未接（游戏里右键/左键不会推进任务）；物品与方块注册表未参与；专服未启动；无画面产出。

### 12.29 InteractEntity 任务的配置、命中门与计数（`abd20f2`，2026-12-03 06:1x）

阶段 6 第 3 组的最后一个任务类型，与 §12.28 的 `TaskInteractItem` 结构对称。**事件桥（`onInteract` 的实体/物品采集与 `detect`）仍未接。**

| 内容 | 语义 |
|---|---|
| 配置键 | `item`、`ignoreItemNBT`、`partialItemMatch`、`targetID`、`targetNBT`、`ignoreTargetNBT`、`targetSubtypes`、`requiredUses`、`onInteract`、`onHit` |
| `shouldCount(isHit)` | 与 InteractItem 同义（取反上游 `(!onHit && isHit) || (!onInteract && !isHit)`） |
| `matchesEntity(id, assignable, tags)` | `id == null`（未注册实体）→ false；`targetSubtypes` 为真 → 只认调用方算好的 `assignable`；为假 → 只认 `targetID` 完全相等；通过后 `ignoreTargetNBT` 为真直接 true，否则 `compareCompounds(targetNBT, tags, true)`（targetNBT 为 required） |
| `matchesItem(...)` | 与 InteractItem 同义：null 放行、`hasOreDict()` 优先走 `matchesOreDict`，否则 `matches` |
| `advancedCount`/`reachesRequired` | 与 §12.24 Hunt 同口径 |
| 工厂 | `bq_standard:interact_entity`，`StandardTaskFactories` 幂等注册 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2002 tests / 0 failures / 0 errors / 0 skipped**，163 个测试类（基线 1918 +84，`TaskInteractEntityTest` 七个 `@Nested` 组）。
- 反转（真实执行，3/3 命中）：把实体 NBT 门改成恒 `true` → `nbtMismatchIsRejectedWhenNbtIsChecked`、`missingSubjectTagsIsRejectedWhenRequiredTagsAreNonEmpty`、`entityGateRebuiltFromNbtBehavesTheSame` 三条 FAILED（84 tests completed, 3 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，一条非阻断（缺 `partialItemMatch` 透传用例）已补并跑通。
- 本片无自造语义：实体注册表查询被显式外提为 `assignableToTargetClass` 参数，javadoc 写清「目标类不存在时调用方传 false」对应上游的直接 return。
- **未验证**：`onInteract` 事件桥完全未接（游戏里右键/左键实体不会推进任务）；实体/物品注册表未参与；专服未启动；无画面产出。

### 12.30 Retrieval 任务的配置、每物品计数与达标判定（`5f74264`，2026-12-03 07:0x）

阶段 6 第 4 组的第一个任务类型。**库存扫描与消耗（`detect` / `canAcceptItem` 的玩家背包部分）仍未接。**

| 内容 | 语义 |
|---|---|
| 配置键 | `requiredItems`（compound 列表，每条 = `ItemTypeSpec` 的 `id`/`Count`/`Damage`/`tag`/`OreDict`）、`partialMatch`、`ignoreNBT`、`consume`、`groupDetect`、`autoConsume`、`requireOnlyOneItem` |
| 默认值 | 字段默认 `partialMatch`/`ignoreNBT` 为 true（与上游声明一致），但 `readFromNBT` 用 `getBoolean` 读空 compound 得 false——两种情况都有测试锁定 |
| 进度 | `int[]` 长度 = 条目数；`data` 支持 int 列表（legacy）与 int 数组两种读法，先判 tag id 再读（MITE 的 `getIntArray` 类型不符会抛）、截断补零、非数值元素按 0 |
| `isSatisfied` | 复刻 `checkAndComplete`：`requireOnlyOneItem` 为真 → 任一条达标即 true（空列表 → false）；为假 → 全部达标才 true（空列表 → true） |
| `matchesRequired` | 复刻上游 `StackMatch \|\| OreDictionaryMatch` 的**或**关系（先 oreDict 分支再 id/meta 分支），**注意**与 §12.28/§12.29 的二选一结构不同——那两处上游自己就是 if/else |
| `firstUnfilledMatchingIndex` | 返回第一个「未满且匹配」的下标，否则 -1；上游 `canAcceptItem` 只给布尔，这是为调用方定位计数器做的细化 |
| 工厂 | `bq_standard:retrieval`，`StandardTaskFactories` 幂等注册 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2066 tests / 0 failures / 0 errors / 0 skipped**，170 个测试类（基线 2002 +64，`TaskRetrievalTest` 七个 `@Nested` 组）。
- 反转（真实执行，命中）：`isSatisfied` 的 any 分支把 `|=` 改成 `&=` → `anySpecAtAmountSatisfiesWhenRequireOnlyOneItemIsTrue` FAILED（64 tests completed, 1 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，无阻断、无非阻断项（仅提示可选补一条 `partialMatch=false` 透传用例）。
- **本片自查修正了一处我写错的规格**：最初把 `matchesRequired` 写成「声明 oreDict 就只走 oreDict」，与上游 `StackMatch || OreDictionaryMatch` 不符，已改成或关系并补两条用例锁定。
- **未验证**：库存扫描/消耗/提交站（`canAcceptItem`/`consume`）完全未接；物品注册表未参与；专服未启动；无画面产出。

### 12.31 OptionalRetrieval 可选任务（`feeea3e`，2026-12-03 07:4x）

`TaskOptionalRetrieval extends TaskRetrieval`，上游只在这三处不同：

| 覆盖 | 值 |
|---|---|
| `getUnlocalisedName()` | `bq_standard.task.optional_retrieval` |
| `getFactoryID()` | `bq_standard:optional_retrieval`（工厂 `FactoryTaskOptionalRetrieval`，幂等注册，与 `retrieval` 共存） |
| `ignored(UUID)` | 恒 `true` |

配置、进度、`isSatisfied`/`matchesRequired`/`firstUnfilledMatchingIndex` 全部继承 `TaskRetrieval`，没有第二份实现。`ignored` 的真实语义已对照上游 `QuestInstance.java:127-131`（`isComplete || ignored` 一起计入 done）与 `360-365`（完成时对 ignored 任务 `setComplete`），所以 javadoc 写的是「视为已完成、不阻塞完成判定」，不是「不参与判定」。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2114 tests / 0 failures / 0 errors / 0 skipped**，177 个测试类（基线 2066 +48）。
- 反转（真实执行，命中）：把 `ignored` 改回 `false` → `IgnoredTest`/`FactoryTest`/`RegistryTest` 共 6 个用例 FAILED，还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，无阻断、无非阻断项（确认「子类只覆盖三处、无复制粘贴」「工厂协变返回符合接口契约」「继承对照测试同时断言与父类一致和具体预期值」）。
- **未验证**：`ignored` 在上层任务图/完成判定里的实际接线（本仓库的 QuestInstance 逻辑尚未移植到这一层）；库存扫描未接；专服未启动；无画面产出。

### 12.32 Scoreboard 任务的配置与比较判定（`7bf576f`，2026-12-03 08:0x）

阶段 6 第 6 组的记分板任务纯逻辑部分。**计分板读取（`WorldScoreboard`/`ScoreObjective`）与 `detect` 未接。**

| 内容 | 语义 |
|---|---|
| `ScoreOperation` | 独立枚举：`EQUAL("=")`、`LESS_THAN("<")`、`MORE_THAN(">")`、`LESS_OR_EQUAL("<=")`、`MORE_OR_EQUAL(">=")`、`NOT("=/=")`；`getText()` 给编辑器显示；`checkValues(n1, n2)` 逐常量比较；`parseOrDefault(name)` 用 `valueOf`（**大小写敏感**，不加 `toUpperCase`），`null`/未知/空串一律回退 `MORE_OR_EQUAL` |
| `TaskScoreboard extends TaskBase` | 配置 7 键：`scoreName`（读后把**所有空格**替换成下划线，不 trim、不改大小写）、`scoreDisp`、`type`（只有字符串标签才读，否则 `"dummy"`）、`target`、`unitConversion`（float，只有 float 标签才读，否则 0F）、`unitSuffix`、`operation`（非字符串标签/未知值 → `MORE_OR_EQUAL`） |
| `isSatisfied(int points)` | `operation.checkValues(points, target)`——比较**原始分数**；`conversion` 只参与显示（上游 `detect` 就是这样比的） |
| 工厂 | `bq_standard:scoreboard`，`StandardTaskFactories` 幂等注册 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2163 tests / 0 failures / 0 errors / 0 skipped**，182 个测试类（基线 2114 +49）。
- 反转（真实执行，命中）：把 `checkValues` 的 `EQUAL` 改成 `n1 <= n2` → `CheckValues > equal` FAILED（49 tests completed, 1 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，无阻断。三条非阻断中两条是**补测建议**（`scoreName` 首尾空格/大小写保留、`unitConversion` 非数值标签与缺失键回退），本片未补，留给后续片。
- **未验证**：`detect` 与计分板读取完全未接（游戏内不会推进）；专服未启动；无画面产出。

### 12.33 XP 任务的配置、Long 进度与消耗判定（`a16febd`，2026-12-03 08:5x）

阶段 6 第 6 组的经验任务纯逻辑部分。**玩家 XP 的读取/扣减（`XPHelper`）、`detect` 与 `tickTask` 未接。**

| 内容 | 语义 |
|---|---|
| 配置 | `amount`（**只有存在数值标签时才读**，否则保持 30——与其它任务读空 compound 得 0 不同）、`isLevels`、`consume`；空 compound 下两个布尔读作 false，与字段默认 true 不同 |
| 进度 | `Long`，键 `value`；读时接受任意数值标签（1..6），`NbtNumbers.readAsNumber(...).longValue()` 复刻 1.7.10 `getLong` 的窄化（float/double 向零截断），非数值回退 0；写时 `null` 写 0 |
| `costToConsume(rawXp, progress, availableXp)` | `Math.min(rawXp - progress, availableXp)`，**照抄上游含 `progress > rawXp` 时返回负数**（会把进度往回减）的怪癖，javadoc 写明调用方需保证 `progress <= rawXp` |
| `afterConsuming` / `isSatisfied` / `syncedProgress` | `progress + cost`；`progress >= rawXp`；非 consume 模式直接同步玩家当前 XP |
| 工厂 | `bq_standard:xp`，`StandardTaskFactories` 幂等注册 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2210 tests / 0 failures / 0 errors / 0 skipped**，188 个测试类（基线 2163 +47）。
- 反转（真实执行，命中）：`isSatisfied` 的 `>=` 改成 `>` → `isSatisfiedIsInclusive`、`isSatisfiedWithZeroTarget`、`costThenAfterMatchesRemaining` 三条 FAILED（47 tests completed, 3 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，无阻断，三条非阻断（一个测试名与实际断言不符、数值标签判断写法与 `NbtCompat.isNumeric` 不统一、可直接复用常量）未改。
- 本片改过一次实现口径：最初进度只读整数标签（float/double 读 0），经确认上游 `getLong` 会向零截断，已改成接受 1..6 并补浮点截断用例。
- **未验证**：XP 读取/扣减、`detect`、`tickTask` 全部未接（游戏内不会推进）；`levels → rawXp` 的等级换算公式（`XPHelper.getLevelXP`）未移植；专服未启动；无画面产出。

### 12.34 物品与经验奖励的配置与工厂注册（`eab548b`，2026-12-03 09:2x）

阶段 7 奖励顺序的前两项（Item、XP）的**纯配置片**。本仓库已有奖励基础设施（`IReward`、`RewardRegistry`、占位工厂），本片补两个真实奖励类型的 codec 与注册；**发放（`claimReward`/`canClaim`）、背包交互、`AbstractReward` 基类未移植**。

| 内容 | 语义 |
|---|---|
| `RewardItem` | `items`（`ItemTypeSpec` 列表）+ `ignoreDisabled`；上游列表键是 **`rewards`**（不是 `items`）；跳过非 compound 元素；写出时对每个元素的 `tag` 做 `copy()`，隔离 MITE `setTag` 的引用语义（写完再改 `spec.tags` 不会污染已写出的 NBT，实测由 `writeToNbtDoesNotAliasItemTagsIntoTheList` 锁定） |
| `RewardXP` | `amount`（缺失/非数值 → 0，上游 `getInteger`）、`levels`（键 `isLevels`）、`ignoreDisabled` |
| `ignoreDisabled` | 两个奖励都按上游 `AbstractReward.getDefaultIgnoreDisabled()` 处理：缺失或非 byte 标签 → false（`tagId == 1` 才读，规避 MITE `getBoolean` 抛异常） |
| 工厂与注册 | `bq_standard:item`、`bq_standard:xp`（逐字符对照上游 `ResourceLocation(MODID, "item"/"xp")`）；`StandardRewardFactories.register()` 幂等，`CommonBootstrap` 在任务注册之后调用 |
| 物品序号细节 | `meta = -1` 的规格**写出的是 -1**，读回时由 `ItemTypeSpec.readFromNBT` 归一化成 32767（上游 `NbtBlockType.writeToNBT` + `loadItemStackFromNBT` 同一口径），测试同时锁定两段 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2251 tests / 0 failures / 0 errors / 0 skipped**，192 个测试类（基线 2210 +41）。
- 反转（真实执行，5/5 命中）：把 `StandardRewardFactories.registerIfAbsent` 的「已存在就跳过」去掉 → `registrationIsIdempotent`、`registryCreatesItemRewardById`、`registryHoldsItemFactoryUnderItsId`、`bothFactoryIdsAreDistinctAndResolvableFromRegistry`、`registrationIsIdempotentTogetherWithRewardItem` 五条 FAILED，还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 两轮——R1 PASS（三条非阻断：冗余 `instanceof`、两处 `readBooleanOrFalse` 重复、后续可收拢到 `AbstractReward`），R2 PASS（确认 tag 副本防御不改变上游可观察序列化格式）。剩余未修的一条非阻断：`element.getTag("tag")` 目前假定一定存在，建议加空值判断以防未来 `ItemTypeSpec` 省略空 tag。
- **真实测试抓出的两处问题**：① 测试把「写 meta=-1」期望成写出 32767（实为读时才归一化）；② `writeToNBT` 直接把 `spec.tags` 交给 `setTag`，MITE 存引用导致写出后被污染。②是**产品缺陷**，已改成每个元素写副本。
- **未验证**：奖励发放、`canClaim`、背包满/掉落处理、命令奖励、`AbstractReward` 的 `ignoreDisabled` 门都未接；专服未启动；无画面产出。

### 12.35 命令与计分板奖励的配置（`6508b7f`，2026-12-03 10:0x）

阶段 7 奖励顺序的第三、五项（Command、Scoreboard）的纯配置片。**命令执行、计分板写入与 `claimReward` 全部未接。**

| 内容 | 语义 |
|---|---|
| `RewardCommand` | `command`、`hideCommand`、`viaPlayer`、`ignoreDisabled`；非字符串 `command` 用 `tagId == 8` 守卫读成 `""` |
| `RewardScoreboard` | `score`、`type`、`value`、`relative`、`ignoreDisabled`；字段默认对齐上游 `score="Reputation"`/`type="dummy"`/`value=1`/`relative=true`；**写出时 `type` 硬编码 `"dummy"`**（上游 `RewardScoreboard.java:102` 行为，读入值不写回，测试 `nonDummyTypeIsWrittenBackAsDummy` 锁定） |
| `ignoreDisabled` 差异 | 这两个奖励上游都覆写 `getDefaultIgnoreDisabled()` 返回 **true**（RewardCommand.java:49-52、RewardScoreboard.java:52-55），所以默认 true、键缺失 → true；与 §12.34 的 `RewardItem`/`RewardXP`（默认 false）不同 |
| 工厂 | `bq_standard:command`、`bq_standard:scoreboard`；`StandardRewardFactories.register()` 幂等，四个奖励 ID 互不覆盖 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2297 tests / 0 failures / 0 errors / 0 skipped**，196 个测试类（基线 2251 +46）。
- 反转（真实执行，命中）：把 `RewardScoreboard.writeToNBT` 的硬编码 `"dummy"` 改成写回 `type` → `nonDummyTypeIsWrittenBackAsDummy` FAILED（24 tests completed, 1 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 三轮——R1 PASS（三条非阻断，其中「`ignoreDisabled` 默认值应与上游覆写一致」被证实是我给的规格错误）、R2 PASS（确认默认值已按上游改） 、R3 PASS（确认补测只收紧断言）。已补的测试：往返把 `ignoreDisabled`/`relative` 取与默认相反的 `false`（防实现写死 true）、`loadFromData` 空 compound 断言 `type == ""`。
- **未修的非阻断**：`ignoreDisabled` 键存在但非 byte 标签时回退 `true`（上游 `hasKey ? getBoolean : default` 在错类型时会得到 `false`），已在 javadoc 显式记录。
- **未验证**：命令执行身份/权限、计分板写入、`claimReward`/`canClaim` 全部未接；专服未启动；无画面产出。

### 12.36 完成任务与选择奖励的配置（`c672bbf`，2026-12-03 11:0x）

阶段 7 奖励顺序的第四、六项（Quest Completion、Choice）的纯配置片。**发放（把目标任务标记完成、给出所选物品）未接。**

| 内容 | 语义 |
|---|---|
| `RewardQuestCompletion` | `questNum`（UUID）+ `isSilent` + `ignoreDisabled`（默认 **true**，上游覆写 `getDefaultIgnoreDisabled`）；quest id 读法：`NbtUuid.UuidValueType.QUEST.tryReadIdString`（键 `questID`，Base64-url 编码）优先，其次 legacy `quest` 整数 → `UuidConverter.convertLegacyId`，都没有 → `null`；写出 `questID` 空串表示 null |
| `RewardChoice` | `choices`（`ItemTypeSpec` 列表，键 `choices`）+ `ignoreDisabled`（默认 false，未覆写）；`selected`（`TreeMap<UUID,Integer>`）**只在内存里，不写 NBT**（上游同样不持久化） |
| `isSelectionClaimable` | 复刻上游 `canClaim`：`uuid == null` 或**没有选择记录 → false**；再判 `choices.isEmpty() \|\| (index 在 [0, size))`。注意顺序——空列表也必须先有选择记录才可领取 |
| 写出细节 | `choices` 列表里每个元素的 `tag` 做 `copy()`（MITE `setTag` 存引用，理由同 §12.34 的 RewardItem） |
| 工厂 | `bq_standard:questcompletion`、`bq_standard:choice`（逐字符对照上游），`StandardRewardFactories` 幂等注册；六个奖励 ID 互不覆盖 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2368 tests / 0 failures / 0 errors / 0 skipped**，202 个测试类（基线 2297 +71）。
- 反转（真实执行，2/2 命中）：把 `isSelectionClaimable` 的 `!selected.containsKey` 短路去掉（改成 `getOrDefault(-1)`）→ `emptyChoicesNeedARecordedSelectionToBeClaimable`、`clearingChoicesMakesRecordedUuidClaimableAgain` 两条 FAILED（43 tests completed, 2 failed），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 两轮——R1 `VERDICT: BLOCK` 声称「应当先判 `choices.isEmpty()`」，但该前提与上游原文不符（`RewardChoice.java:101-107` 第一行就是 `if (!selected.containsKey(...)) return false;`）；R2 在给出上游原文后 `VERDICT: PASS`，确认实现顺序与上游一致。**错的是我给写稿方的规格与一个测试**（`emptyChoicesAreClaimableForAnyUuid` 期望 true），已按上游改成 `emptyChoicesNeedARecordedSelectionToBeClaimable`。
- **未验证**：目标任务完成、事件通知、物品发放、客户端选择界面全部未接；`selected` 的跨会话语义（上游靠客户端缓存重建）未实现；专服未启动；无画面产出。

### 12.37 Crafting 任务的配置、每物品计数与达标判定（`85cfe62`，2026-12-03 11:4x）

阶段 6 第 5 组的合成任务纯逻辑部分（结构对照 §12.30 的 Retrieval）。**合成事件桥（`onItemCrafted` 的玩家事件、熔炉/铁砧统计）与 `detect` 未接。**

| 内容 | 语义 |
|---|---|
| 配置 | `requiredItems`（`ItemTypeSpec` 列表）+ `partialMatch`/`ignoreNBT`（**无条件**读，空 compound → false）+ `allowCraft`/`allowCraftedFromStatistics`/`allowSmelt`/`allowAnvil`（**仅在 `hasKey` 时读**，缺省保留字段默认 `true`/`false`/`true`/`false`；键存在但非 byte → 读 false，避免 MITE `getBoolean` 抛 `ReportedException`） |
| 进度 | `int[]` 长度 = 条目数；`data` 支持 int 列表（legacy）与 int 数组，先判 tag id、截断补零、非数值按 0；`getUsersProgress` 返回副本 |
| 判定 | `isSatisfied` 要求所有条目达标（空列表 → true，`null`/长度不符 → false）；`matchesRequired` 复刻上游 `onItemInternal` 的 `StackMatch \|\| OreDictionaryMatch`（或关系）；`firstUnfilledMatchingIndex` 跳过已满条目返回首个匹配下标 |
| 工厂 | `bq_standard:crafting`，`StandardTaskFactories` 幂等注册 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2453 tests / 0 failures / 0 errors / 0 skipped**，209 个测试类（基线 2368 +85）。
- 反转（真实执行，3/3 命中）：`isSatisfied` 的 `&=` 改成 `|=` → `boundaryIsInclusive`、`missingOneAmongManyIsNotSatisfied`、`satisfiedDoesNotDependOnAllowFlags` 三条 FAILED，还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，两条非阻断（缺一条 `partialMatch` 透传用例、javadoc 里两分支的书写顺序与上游源码顺序相反但逻辑等价）未改。
- **未验证**：合成/熔炉/铁砧事件桥、`detect` 的统计补数、`allow*` 旗标在真实事件里的作用、专服启动全部未接；无画面产出。

### 12.38 标准任务类型的存储层往返锁（`fa624b2`，2026-12-03 12:2x）

**只加测试，不改产品代码。** 用真实 `TaskStorage` 的 `taskID`/`index` 信封，把本轮新增的八个任务类型做「配置 + 进度」保存/重载端到端覆盖：

| 类型 | 覆盖点 |
|---|---|
| `TaskBlockBreak` | 两个规格（含 oreDict）逐字段 + `int[]{1,0}` 进度 + `isSatisfied` |
| `TaskRetrieval` | 六旗标（`partialMatch`/`ignoreNBT` 取与默认相反的 false）+ 列表 + `int[]` 进度 |
| `TaskCrafting` | `allowSmelt=false`、`allowAnvil=true`、`allowCraftedFromStatistics=true`、`partialMatch=false`、`ignoreNBT=false`，`allowCraft` 保持默认 true——验证 `hasKey` 条件读取在存储层也成立 |
| `TaskInteractItem` | `targetItem`/`targetBlock`/`ignoreNBT=false`/`onHit=true`/`required=3` |
| `TaskInteractEntity` | `entityID`/`entityTags`/`targetItem`/`entitySubtypes=false`/`ignoreEntityNBT=false`/`ignoreItemNBT=true`/`partialItemMatch=false`/`onInteract=false`/`onHit=true` |
| `TaskScoreboard` | 信封里 `scoreName` 是原样的 `my score`、读回后归一化成 `my_score`（替换发生在**读侧**） |
| `TaskXP` | `Long` 进度 `9876543210L`（超出 int 范围）、`amount=123`/`levels=false`/`consume=false` |
| `TaskOptionalRetrieval` | 重建实例仍是 `TaskOptionalRetrieval`（不是父类）、`ignored(任意 UUID)` 为 true |
| 未知类型 | 读回为 `TaskPlaceholder`，`getTaskConfigData()` 保留原始字段，二次写出为 `betterquesting:placeholder` + `orig_data` |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2462 tests / 0 failures / 0 errors / 0 skipped**，218 个测试类（基线 2453 +9）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，三条非阻断——已采纳两条（Crafting 与 InteractEntity 组原本只翻一个旗标，默认值会让漏写漏读仍然通过，现已逐字段翻转并断言），第三条（三个进度辅助方法可合并）未改。
- **真实测试抓错一处**：最初断言信封里的 `scoreName` 已是 `my_score`，实际归一化只在读侧（上游 `readFromNBT` 的 `replaceAll`），已改为「信封原样、读回归一化」。
- 本片无产品代码变更，因此没有反转验证；它的价值是「存储层真的能把新类型存进去再读回来」这一层此前完全没有覆盖。

### 12.39 标准奖励类型的存储层往返锁（`7520fda`，2026-12-03 12:5x）

**只加测试，不改产品代码。** 用真实 `RewardStorage` 的 `rewardID`/`index` 信封覆盖六个标准奖励的保存/重载：

| 类型 | 覆盖点 |
|---|---|
| `RewardItem` | 两条物品（含 tags `a=1` 与 oreDict）+ `ignoreDisabled=false`，逐字段 |
| `RewardXP` | `amount=42`、`levels=false`、`ignoreDisabled=true` |
| `RewardCommand` | `command`/`hideCmd`/`viaPlayer`/`ignoreDisabled` |
| `RewardScoreboard` | `score`/`value`/`relative=false`/`ignoreDisabled=true`，读回后 `type` 仍是 `"dummy"`（写死） |
| `RewardQuestCompletion` | 固定 UUID、`isSilent=true`、`ignoreDisabled=false`（与默认相反），信封里 `questID` 是字符串 |
| `RewardChoice` | 两条 `choices`、`ignoreDisabled=true`，读回后 `getSelection(任意) == -1`（选中态不落盘），信封键名集合恰好 `choices/ignoreDisabled/index/rewardID` |
| 未知类型 | 回落到 `RewardPlaceholder` 并保留原始字段（口径同 `StorageCompatibilityTest`） |
| 注册 | 六个 ID 都能从 `RewardRegistry` 取到，`register()` 连调两次不抛 |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2470 tests / 0 failures / 0 errors / 0 skipped**，226 个测试类（基线 2462 +8）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，两条非阻断——已采纳一条（信封键数断言改成键名集合断言，更稳健），另一条（`assertItemSpec` 补 `hasNoTags()`）未改。
- **真实编译/测试抓错两处**：`itemSpec` 调用少传第四个参数（编译失败）；`getTags().size()` 断言改为键名集合。
- 本片无产品代码变更，因此没有反转验证。

### 12.40 每玩家进度的写入子集与 merge 语义锁（`093b870`，2026-12-03 13:2x）

**只加测试，不改产品代码。** 针对 `TaskProgressableBase` 的进度持久化契约，在四种进度形态上各覆盖 5 条语义：

| 形态 | 类型 |
|---|---|
| `int[]` 按规格 | `TaskBlockBreak`（两条 `BlockTypeSpec`） |
| `int[]` 按条目 | `TaskRetrieval` / `TaskCrafting`（两条 `ItemTypeSpec`） |
| `Long` | `TaskXP` |

5 条语义：① `writeProgressToNBT(nbt, null)` 写全部、`(nbt, List.of(ALICE))` 只写 ALICE；② `merge=true` 叠加时其它玩家进度不丢；③ `merge=false` 覆盖成只剩读到的玩家；④ 同一 uuid 再读新值 → 替换而不是累加；⑤ 空进度列表在 `merge=true` 下保持原状、`merge=false` 下清空。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2490 tests / 0 failures / 0 errors / 0 skipped**，230 个测试类（基线 2470 +20）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，两条非阻断——已采纳一条（uuid 列表断言改成集合断言，避免依赖 `TreeMap` 的迭代顺序；虽然 `userProgress` 是 `TreeMap` 顺序其实稳定，测试不该依赖它），另一条（部分用例补「写出 NBT 的值」断言）未改。
- **关键点**：`getUsersProgress` 对无记录玩家返回全零数组，所以「清空」不能用值判定，本片一律用「完整写出的 uuid 集合」断言，避免零值回退造成的恒真断言。
- 本片无产品代码变更，因此没有反转验证。

### 12.41 可重复任务的重置提交判定（`0db28cd`，2026-12-03 14:x）

阶段 6/7 TODO 里的 `canSubmit`，本片只做 `QuestInstance.canSubmit(UUID)`（不接玩家对象）：

| 分支 | 结果 |
|---|---|
| `uuid == null` | `false`（fail-closed） |
| 无 completion entry（还没完成过） | `true` |
| 有 entry 且 `!claimed && REPEAT_TIME >= 0`（已完成、未领取、可重复） | `tasks.size() <= 0` → `true`；否则统计 `isComplete(uuid) || ignored(uuid)` 的任务数，返回 `!LOGIC_TASK.getResult(done, total)`——**取反**：只有任务侧当前不再满足才允许重置提交 |
| 其它（已领取，或不可重复） | `false` |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2503 tests / 0 failures / 0 errors / 0 skipped**，231 个测试类（基线 2490 +13）。
- 审核（真实执行）：写稿 opencode/GLM 5.4；提交后补做的 `gemini-4-hydrogen-sonar` 只读审实际 diff（`git diff 3cc0ba8 0db28cd`）一轮 **`VERDICT: PASS`**，无阻断；两条非阻断（`qInfo.getProperty` vs 上游 `getProperty` 的等价性、`task != null` 防御）均确认不改变行为。
- **规格纠正过程（都是我自己写错规格）**：① 初版按「任务满足即可提交」实现，与上游不符；② 读上游后改成 `canSubmit(EntityPlayer)` 的分支结构（entry==null→true、可重复未领取时取反）；③ 两个测试期望写错（`hasClaimed` 在无奖励时恒 true；1/2 完成时取反应为 true），已按上游语义改正。
- **未验证**：`canSubmit` 的调用方（重置流程、命令、网络包）都没接；`isUnlocked`/`isUnlockable`/`getState` 仍未移植（需要跨任务完成查询）；专服未启动；无画面产出。

### 12.42 前置任务的解锁与可解锁判定（`abfd27e`，2026-12-03 05:4x）

上游 `QuestInstance.isUnlocked` / `isUnlockable` 需要 `QuestDatabase` 全局单例去查其它任务是否完成；本仓库没有这个单例，所以把这一步做成**注入的 `Predicate<UUID>`**：

| 方法 | 语义 |
|---|---|
| `isUnlocked(UUID, Predicate<UUID>)` | 前置为空 → true；否则统计 `preRequisites` 中谓词为 true 的个数，返回 `LOGIC_QUEST.getResult(complete, total)` |
| `isUnlockable(UUID, Predicate<UUID>)` | 前置为空 → true；`LOGIC_QUEST.isTrivial()`（AND/OR）→ true；否则返回 `LOGIC_QUEST.isUnlockable(complete, total)` |
| 谓词为 `null` | 抛 `IllegalArgumentException`——这是调用方漏传的编程错误，不能被「空前置」短路掩盖 |

`IQuest` 接口未改；另把 `canSubmit` javadoc 里「`isUnlocked` 尚未移植」的过期表述改掉。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2516 tests / 0 failures / 0 errors / 0 skipped**，233 个测试类（基线 2503 +13）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 `VERDICT: PASS`，无阻断；非阻断为「`EnumLogic` 边界用例可再补 NAND/NOR/XNOR 与 OR 的 trivial 短路断言」，本片未补（`EnumLogic` 自身已有单测）。
- **未验证**：这两个方法还没有调用方（解锁流程、`getState`、命令、网络包都未接）；前置任务完成度的真实来源（QuestDatabase）仍未移植；专服未启动；无画面产出。

### 12.43 任务状态机与基本领取判定（`a068ee7`，2026-12-03 05:4x）

| 方法 | 语义 |
|---|---|
| `canClaimBasically(UUID)` | `getCompletionInfo(uuid) != null && !hasClaimed(uuid) && !canSubmit(uuid)`；`uuid == null` → false |
| `getState(UUID, Predicate<UUID>)` | 已完成 → `canClaimBasically` ? UNCLAIMED : (`REPEAT_TIME > -1 && !hasClaimed` ? REPEATABLE : COMPLETED)；未完成 → `isUnlocked(...)` ? UNLOCKED : LOCKED。`null` uuid **不走专用分支**，按未完成路径处理：无前置时 UNLOCKED，有未满足前置时 LOCKED |

未改 `IQuest` 接口；跨任务完成查询仍由注入的 `Predicate<UUID>` 提供。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2537 tests / 0 failures / 0 errors / 0 skipped**，235 个测试类（基线 2516 +21）。
- 反转（真实执行，命中）：把 `canClaimBasically` 里的 `!hasClaimed` 改成 `hasClaimed` → `completedRepeatableQuestWithoutRewardsIsStillCompleted` FAILED，还原后全绿。
- 审核（真实执行，事后补做）：`gemini-4-hydrogen-sonar` 只读审 `git show a068ee7` 一轮 **`VERDICT: PASS`**，无阻断；非阻断指出「`null` uuid 实际按未完成路径走（无前置 → UNLOCKED），与本文早先写法不符」——已按代码与测试改正本文表格。
- **覆盖缺口（必须知道）**：`UNCLAIMED` 与 `REPEATABLE` 两个分支目前**没有测试锁定**。原因：`hasClaimed` 在 `rewards.size() <= 0` 时恒为 true，要造出「未领取」必须有一个真实 `IReward` 实现（`RewardStorage` 里放一个 stub 奖励）。这两条是最容易回归的分支，下一片应优先补。
- **过程如实记录**：本片第一次写出 6 个失败用例（测试前置条件与 `hasClaimed` 语义冲突：辅助方法给 quest 加了奖励 stub），整片改动已回滚后重做；重做时让写稿方自己跑测试到全绿。回滚与重做的痕迹只在会话里，仓库历史只有最终提交。

### 12.44 锁定 getState 的未领取与可重复分支（`7eb2da5`，2026-12-03 05:3x）

**只加测试，不改产品代码**，专门补 §12.43 记下的缺口：`hasClaimed` 在 `rewards.size() <= 0` 时恒 true，只有在 quest 里放真实 `IReward` stub 后它才会去读 completion entry 的 `claimed`，`UNCLAIMED` / `REPEATABLE` 才可能被走到。

| 新用例 | 覆盖 |
|---|---|
| UNCLAIMED | 有奖励 + 已完成未领取 + 不可重置提交 |
| REPEATABLE | 有奖励 + 已完成未领取 + `REPEAT_TIME=0` 且任务侧已满足 |
| 已领取 → COMPLETED | `setClaimed` 之后即使有奖励也是 COMPLETED |
| 移除最后一个奖励后的对照 | 同一 quest 上 `hasClaimed` 由「读 entry」回到「恒 true」 |

**额外发现（上游语义，非移植缺陷）**：`GLOBAL` 任务的 `isComplete` 看「有任意 entry」，但 `canClaimBasically` 仍要求**本人** entry（对照上游 `QuestInstance.java:235-240` 逐字一致）。测试按实际行为断言并写了注释。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2553 tests / 0 failures / 0 errors / 0 skipped**，236 个测试类（基线 2537 +16）。
- 审核（真实执行，事后补做）：`gemini-4-hydrogen-sonar` 只读审 `git show 7eb2da5` 一轮 **`VERDICT: PASS`**，无阻断；非阻断只有两条文字建议（测试注释里残留「earlier draft」过程记录、本文对 REPEATABLE 的表述顺序）。
- 本片无产品代码变更，无反转验证。

### 12.45 任务逻辑求值与 ignored 剔除（`854d799`，2026-12-03 06:2x）

上游 `QuestInstance.update(EntityPlayer)` 里那段计数循环（约 168-198 行）抽成三个公共方法（不动 `IQuest`）：

| 方法 | 语义 |
|---|---|
| `taskLogicDone(UUID)` | 遍历任务，`isComplete` 计 1；若 `ignored` 则**先扣回**已完成的那 1 |
| `taskLogicTotal(UUID)` | `tasks.size()` 减掉所有 `ignored` 的任务 |
| `isTaskLogicSatisfied(UUID)` | `total <= 0 \|\| LOGIC_TASK.getResult(done, total)` |

三者共享一次遍历的私有 `countTaskLogic` + 私有 record，避免三处遍历不一致。

**关键差异（已写进 javadoc 与测试）**：`canSubmit` 把 `ignored` 任务**算作完成**（`isComplete \|\| ignored` 计入 done），本片按上游 `update` 的口径把 `ignored` 从 done 与 total **同时剔除**。两个口径用途不同，不能互相替代。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2566 tests / 0 failures / 0 errors / 0 skipped**，237 个测试类（基线 2553 +13）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，三条非阻断（测试里 `null` 断言写错了对象、`isComplete` 在 ignored 分支被调用两次与上游一致、`isTaskLogicSatisfied` 的 `@param` 说明可更显式）均未改。
- **未验证**：这三个方法还没有调用方（`update` 本身仍依赖玩家/`detect`/`QuestCache`，未移植）；专服未启动；无画面产出。

### 12.46 BlockBreak / Hunt 的事件应用入口（`1691622`，2026-12-03 06:3x）

这两个任务从此有了「平台层采集好事件 → 任务自己推进度并置完成」的入口，平台监听不再需要自己拼进度：

| 方法 | 语义 |
|---|---|
| `TaskBlockBreak.applyBlockBreak(UUID, String blockId, int meta, boolean oreDictMatch, NBTTagCompound tags)` | `null` / 已 `isComplete` → false；`advance` 不命中或已满 → false 且**不写回**；命中 → 写回进度，`isSatisfied` 时 `setComplete` |
| `TaskHunt.applyKill(UUID, String entityId, boolean assignable, String killedDamageType, NBTTagCompound entityTags)` | 门槛顺序 = 伤害类型 → 实体类型 → （`!ignoreNBT` 时）`compareCompounds(targetTags, entityTags, true)`；通过后 `advancedCount` 写回、`reachesRequired` 置完成 |

`TaskHunt` 的 NBT 方向：**`targetTags` 是 required、传入的实体 NBT 是 sample**（与上游 `onKilledByPlayer` 一致）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2587 tests / 0 failures / 0 errors / 0 skipped**，239 个测试类（基线 2566 +21，`TaskBlockBreakTest$Apply` 与 `TaskHuntTest$Apply` 两个新组）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，无阻断；三条非阻断中「两个玩家隔离用例的目标数应为 2」已采纳并加强（A 完成后再打返回 false、B 停在 1/2 再打才完成），另两条（`oreDictMatch` 的 javadoc 口径、`advance` 不原地修改的依赖）保留。
- **未验证**：平台层的真实事件监听（方块破坏事件、击杀事件）仍未接——这两个入口目前**没有调用方**；`detect` 未移植；专服未启动；无画面产出。

### 12.47 两个 Interact 任务的事件应用入口（`0420c7b`，2026-12-03 06:5x）

| 方法 | 门顺序 |
|---|---|
| `TaskInteractItem.applyInteract(player, itemId, itemMeta, itemDamageable, itemOreDictMatch, itemTags, blockId, blockMeta, blockOreDictMatch, blockTags, isHit)` | null/已完成 → false；`shouldCount(isHit)`；`matchesBlock(...)`；`matchesItem(...)`；全通过 → `advancedCount` 写回、`reachesRequired` 时 `setComplete` |
| `TaskInteractEntity.applyInteract(player, itemId, …, subjectEntityId, assignableToTargetClass, subjectTags, isHit)` | null/已完成 → false；`shouldCount`；`matchesEntity(...)`；`matchesItem(...)`；同上 |

`shouldCount` 必须先于两个匹配门（上游 `onInteract` 的第一道门），返回 false 的所有分支都在写回之前。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2615 tests / 0 failures / 0 errors / 0 skipped**，241 个测试类（基线 2587 +28，两个 `ApplyTest` 组）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，无阻断；两条非阻断都是测试可读性（`hit(...)` 辅助方法命名、`assertTrue(... == 0)` 写法），未改。
- **未验证**：平台层真实右键/左键事件仍未接，这两个入口和 §12.46 的两个一样**没有调用方**；`detect` 未移植；专服未启动；无画面产出。

### 12.48 Retrieval / Crafting 的物品流入入口（`b416467`，2026-12-03 07:0x）

两个任务都能接收「已采集好的一个物品栈」，但**上游语义不同，不能统一**：

| 方法 | 语义 |
|---|---|
| `TaskRetrieval.applyItem(player, itemId, meta, damageable, oreDictMatch, tags, available)` | 复刻上游 `Detector.run` 的 `remCounts`：按 `requiredItems` 顺序，把 `available` 分配给「未满且 `matchesRequired`」的条目（各取 `min(缺额, 剩余)`），**一个栈按顺序喂多个条目**；返回实际吃掉的数量 |
| `TaskCrafting.applyCrafted(player, itemId, meta, damageable, oreDictMatch, tags, produced)` | 复刻上游 `onItemInternal`（219-250）：**每个匹配条目各得全额 `produced`**（各自 `min(缺额, produced)` 封顶），**不在条目之间分配**；返回是否有变化 |

两者都：`player == null` / 数量 `<= 0` / 已完成为真时不动；有变化才 `setUserProgress`，`isSatisfied` 时 `setComplete`；`consume` 不在这里处理（调用方按返回值决定扣物品）。Crafting 的加法用差额写法 `+= min(amount - progress, produced)` 避免 `int` 溢出。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2642 tests / 0 failures / 0 errors / 0 skipped**，243 个测试类（基线 2615 +27，两个 `Apply*` 组）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，无阻断；两条非阻断——「Crafting 的加法有 `int` 溢出风险，应改成差额写法」已采纳并改，「两处测试可顺带断言零写回」未改。
- **规格纠正（我自己写错）**：初版把 `applyCrafted` 写成「条目间共享 `produced`」（那是 Retrieval 的语义），按上游 `onItemInternal` 改成「每个条目各得全额」后才正确；这一差异现在写在 javadoc 与测试里。
- **未验证**：背包扫描（`InventoryPlayer` 遍历）与合成事件监听仍未接——这两个入口没有调用方；`consume` 的实际扣减未做；专服未启动；无画面产出。

### 12.49 Scoreboard / XP 的事件应用入口（`61d6a7f`，2026-12-03 07:2x）

| 方法 | 语义 |
|---|---|
| `TaskScoreboard.applyScore(UUID, int points)` | null/已完成/未达标 → false；`isSatisfied(points)` → `setComplete` + true（该类没有每玩家进度） |
| `TaskXP.applyPlayerXp(UUID, long playerXp, long rawXp)` | `consume`：`costToConsume(rawXp, progress, playerXp)`，`cost != 0` 才写回 `afterConsuming(...)`（**负 cost 也写回**，上游怪癖：进度 120 / rawXp 100 / playerXp 50 → 写回 100）；非 `consume`：`syncedProgress(playerXp)` 与当前不同才写回；随后 `isSatisfied(progress, rawXp)` 置完成；返回「进度或完成态有变化」 |

**注意**：进度已达标但未完成（`cost == 0`）时，上游因 `setComplete` 把 `changed` 置 true，所以方法返回 `true`；重复调用返回 `false`。玩家 XP 的读取与真实扣减（`XPHelper`）仍由调用方负责。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2657 tests / 0 failures / 0 errors / 0 skipped**，245 个测试类（基线 2642 +15）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，无阻断；两条非阻断（`TaskXP` 内部重复调用 `getUsersProgress` 可优化、一条测试可再显式断言 `costToConsume(...) == 0`）未改。
- **未验证**：计分板读取与 XP 的 `XPHelper` 仍未接，两个入口没有调用方；`levels → rawXp` 的等级折算公式仍未移植；专服未启动；无画面产出。

### 12.50 Location / Meeting 的事件应用入口（`c19b25f`，2026-12-03 07:4x）

| 方法 | 语义 |
|---|---|
| `TaskLocation.applyPosition(UUID, int dim, double x, double y, double z)` | null/已完成 → false；`matched = isWithinRange(...)`；`invert` 为 true 时取反；matched → `setComplete` + true |
| `TaskMeeting.applyMeeting(UUID, String candidateEntityId, boolean assignable, int matchedCount)` | null/已完成 → false；`matchesEntityType` 不过 → false；`reachedBy(matchedCount)`（`max(1, amount)`）→ `setComplete` + true；**未达标不写任何状态**（本任务没有每玩家计数） |

**上游怪点（已按原样复刻并用测试锁定）**：`TaskLocation.internalDetect` 里 `flag` 初始 false，只有「维度相同且距离满足」才置 true，最后 `if (flag != invert)` 才完成——所以 **`invert=true` 的任务在其它维度也会完成**。这看起来反直觉，但确实是上游行为，`invertedTaskCompletesInDifferentDimension` 锁住了它；将来若要改，属于有意偏离，需要单独决策。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2674 tests / 0 failures / 0 errors / 0 skipped**，247 个测试类（基线 2657 +17）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，无阻断；两条非阻断（`subtypes=false` 时非空不匹配 id 的用例、`invert + range<=0` 的组合）未补。
- 至此 **除 `TaskCheckbox`（上游就是手动勾选、无自动事件）与 `TaskFluid`（能力未确认、按 plan 推迟）外，所有已移植任务类型都有「平台采集事件 → 任务推进/完成」的入口**。
- **未验证**：这些入口仍然**没有调用方**——平台层的事件监听（方块破坏、击杀、右键、背包扫描、计分板、XP tick、玩家位置）全部未接；专服未启动；无画面产出。

### 12.51 原版经验曲线与 XP 任务折算（`42e92a4`，2026-12-03 08:x）

上游 `XPHelper` 的原版经验曲线搬成纯函数，补上了 handoff 一直记着的「`levels → rawXp` 未移植」：

| 方法 | 语义 |
|---|---|
| `XpCurve.barCap(level)` | 原版三段：`<16: 2L+7`、`<31: 5L-38`、否则 `9L-158` |
| `XpCurve.levelXp(level)` | 0..level-1 累加，用 **O(1) 闭式**：`level<=16 → L²+6L`；`17..31 → 352 + 5·Σ(16..L-1) − 38·(L−16)`；`≥32 → 2062 + n(9n−307)/2`（`n=L-1`，先除二防 long 溢出） |
| `XpCurve.levelForXp(xp)` | 在精确范围 `[0, 1_431_655_783]` 上二分（O(log) 次 O(1) 调用）；`xp<=0 → 0`，超出精确范围饱和到最大精确等级 |
| `TaskXP.requiredXp()` | `levels ? XpCurve.levelXp(amount) : max(0, amount)`（复刻上游 `rawXP`） |

**性能事故与修复（实测）**：初版 `levelXp` 是 `for (i<level)` 循环，`levelForXp` 的二分每步都调它，`levelForXp(Long.MAX_VALUE)` 因此跑了十几亿次循环、**整轮 `clean test` 600 秒超时**。改成闭式后同一套测试 17 秒跑完、全量 2716 测试正常。教训：纯函数被放进二分/搜索里时，复杂度必须一起设计。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2716 tests / 0 failures / 0 errors / 0 skipped**，251 个测试类（基线 2674 +42）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，逐段核对了三段闭式与「先除二」的奇偶正确性、二分边界与 javadoc 的一致性；一条非阻断（`levels=true` 且 `amount<0` 的用例）未补。
- **未验证**：MITE 是否改过经验曲线——本片只保证与上游 `XPHelper` 公式逐行一致，需要运行期数据核对；`XPHelper.addXP` 的实际扣减仍未接；专服未启动；无画面产出。

### 12.52 玩家 tick 快照的轮询分发（`230a3e7`，2026-12-03 08:x）

背景：MITE 的 RIC 事件 API 只有 `PlayerLoggedIn/Out` 与各类注册事件，**没有**方块破坏/实体交互/计分板/位置事件，这些任务只能周期性 tick 轮询。本片只做纯分发，不碰平台层。

| 方法 | 语义 |
|---|---|
| `QuestInstance.applyPlayerTick(UUID player, int dimension, double x, double y, double z, long playerXp, Map<String, Integer> scoreboardPoints)` | 遍历任务：`TaskLocation` → `applyPosition(...)`；`TaskXP` → `applyPlayerXp(player, playerXp, task.requiredXp())`；`TaskScoreboard` → `applyScore(player, scoreboardPoints.getOrDefault(task.scoreName, 0))`；其它类型跳过（事件驱动）。任一任务有变化 → true（用 `\|=` 聚合，**不短路**） |

`player == null` → false；`scoreboardPoints == null` 当空 map。

**契约（测试锁定）**：计分板分值的 key 必须是任务里**规范化后**的 `scoreName`（`readFromNBT` 会把空格换成下划线）。测试同时锁了「手动 set 成含空格名时用原名能取、用下划线名取不到」这一现状，并注明生产环境里任务都来自 NBT 读取，所以契约成立。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2739 tests / 0 failures / 0 errors / 0 skipped**，256 个测试类（基线 2716 +23）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**；三条非阻断中两条已采纳（`java.util.Map` 全限定名改 import、补「`requiredXp()-1` 时不完成」与「前任务 false 不遮蔽后任务 true」两条更严格的用例），第三条（`Mixed` 顺序组合）已由第二条覆盖。
- **未验证**：平台层每 N tick 的调用、快照采集（玩家坐标/经验/计分板）都未接；`applyPlayerTick` 没有调用方；专服未启动；无画面产出。

### 12.53 tick 限流与批量分发工具（`f563f4d`，2026-12-03 08:x）

平台层以后要周期性把玩家快照喂给 `QuestInstance.applyPlayerTick`，本片先把「多久跑一次」与「对一组 quest 跑」做成纯逻辑：

| 类型 | 语义 |
|---|---|
| `TickThrottle.shouldRun(tick, interval)` | `interval <= 0` 或 `tick < 0` → false；否则 `tick % interval == 0` |
| `TickThrottle.ticksUntilNext(tick, interval)` | `interval <= 0` → -1；负 tick 先夹到 0（所以 `ticksUntilNext(-3, 20) == 0`，这是与「距离下一个 true」字面说法略有张力的一处，javadoc 已按夹到 0 写清） |
| `QuestTickDriver.applyToAll(quests, player, dim, x, y, z, playerXp, scoreboardPoints)` | null 集合/null 玩家 → 0；跳过 null 元素；返回**有变化的 quest 数**（同一 quest 多个任务同时变化只算 1） |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2759 tests / 0 failures / 0 errors / 0 skipped**，259 个测试类（基线 2739 +20）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**；三条非阻断全部采纳（`ticksUntilNext` 的 javadoc 与负 tick 契约对齐、补 `interval==1` 与 `Long.MAX_VALUE` 边界、补 `scoreboardPoints == null` 用例）。
- **未验证**：没有任何平台层调用（Mixin/tick 钩子未接）；`applyToAll` 的 quest 来源（QuestDatabase）未接；专服未启动；无画面产出。

### 12.54 奖励领取的平台无关接口（`4aa5d0a`，2026-12-03 09:x）

上游 `IReward.canClaim(EntityPlayer, Entry)` / `claimReward(...)` 依赖玩家对象；本仓库把它们抽成平台无关版本：

| 类型 | 语义 |
|---|---|
| `RewardClaimTarget`（新接口） | `playerId()`、`playerName()`、`giveItem(itemId, meta, amount, tags)`、`grantXp(xp)`；**全部默认方法、默认「做不到」**，所以奖励若需要未被实现的能力，`claim` 返回 false 而不是假装成功 |
| `IReward.canClaim(UUID)` | 默认 `true`（上游多数奖励也是 true） |
| `IReward.claim(UUID, RewardClaimTarget)` | 默认 `false`（未实现不得假装发放） |
| `RewardItem.claim` | 逐物品 `giveItem`；**任一失败 → 返回 false（部分成功语义）**，已成功的不会回滚；`items` 为空 → true |
| `RewardXP.claim` | `grantXp(levels ? XpCurve.levelXp(amount) : max(0, amount))`；`levelXp` 对负数返回 0，所以负数等级奖励等价于不发放 |

**两处有意偏离上游（都写进 javadoc）**：

1. 上游 `RewardXP.claimReward0` 对负 `amount` 不钳制（会扣经验），本片钳到 0——这是我们新 API 的安全默认。
2. 上游对放不下的物品是「丢地上」且从不报失败；本片 `giveItem` 返回 false 即整体 false，更严格。真实平台实现在实现 `RewardClaimTarget` 时要自己决定「丢地上算不算全部给出」，否则玩家会看到奖励报失败。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2779 tests / 0 failures / 0 errors / 0 skipped**，262 个测试类（基线 2759 +20）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**；四条非阻断里两条已修（`RewardClaimTarget` 的 javadoc 残留、补负数等级用例），另两条（部分失败的重领风险、上游丢地语义）保留为设计注记。
- **未验证**：`RewardClaimTarget` 没有任何真实实现（平台层未接）；其余四个奖励（Command/Scoreboard/QuestCompletion/Choice）的 `claim` 还没写；`claim` 没有调用方；专服未启动；无画面产出。

### 12.55 四个奖励的领取实现（`f04c20e`，2026-12-03 09:x）

承接 §12.54 的 `RewardClaimTarget`，把剩下四个奖励的 `claim` 补齐：

| 奖励 | 调用 | 前置条件 |
|---|---|---|
| `RewardCommand` | `target.runCommand(command, viaPlayer)` | null 参数 |
| `RewardScoreboard` | `target.setScore(score, value, relative)` | null 参数 |
| `RewardQuestCompletion` | `target.completeQuest(questNum, target.nowMillis())` | null 参数、`questNum == null`（`isSilent` 只影响通知，不处理） |
| `RewardChoice` | `target.giveItem(choices.get(idx)…)` | null 参数、`!isSelectionClaimable(playerId)`、下标不在 `[0, size)` |

**设计决定**：`RewardChoice.claim` 的下标来自**本类内存态 `getSelection(playerId)`**（GUI 设置），而不是让 `RewardClaimTarget` 提供——`selected` 本来就是「客户端选中、服务端据此发放」的语义；曾短暂实现成 target 提供下标，已回退（避免两处状态）。四个 claim 的失败路径都在调用 `target` 之前短路，不会出现「报失败但已经发了」的情况（`RewardItem` 的部分失败语义是唯一例外，见 §12.54）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2810 tests / 0 failures / 0 errors / 0 skipped**，266 个测试类（基线 2779 +31）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**；三条非阻断都是文档/缩进级（Javadoc 链接参数名、两处缩进、一条用例没记录 `nowMillis()` 调用次数），未改。
- **未验证**：`RewardClaimTarget` 仍然**没有任何真实实现**；`claim` 没有调用方（发放流程、幂等、`canClaim` 的奖励级联检查都没接）；专服未启动；无画面产出。

### 12.56 奖励可领判断与整单领取（`c7082df`，2026-12-03 09:x）

把 §12.54–§12.55 的 `IReward.canClaim/claim` 串到 quest 层：

| 方法 | 语义 |
|---|---|
| `QuestInstance.canClaimAll(UUID)` | 复刻上游 `canClaim`：`canClaimBasically` 短路 → 逐个 `IReward.canClaim`；跳过 null 条目；**无奖励时整体 false**（`hasClaimed` 在无奖励时恒 true，与上游结果一致） |
| `QuestInstance.claimRewards(UUID, RewardClaimTarget)` | null 参数 → false；`!canClaimAll` → **发放前**短路；按存储顺序逐个 `claim`，失败只记录**不中断、不回滚**；仅全部成功才 `setClaimed(playerId, target.nowMillis())` 并返回 true |

**事实风险（javadoc + 测试已锁）**：部分失败时不标记已领取 → 玩家可重试 → **已经成功发放的奖励会被再次发放**。这是上游「不中断、不回滚」语义的直接后果，不是本片引入的 bug；要改需要单独决策（例如先全部 `canClaim` 预检 + 事务式发放）。测试 `retryAfterPartialFailureCallsEveryRewardAgain` 把这个现状固定在代码里。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2829 tests / 0 failures / 0 errors / 0 skipped**，273 个测试类（基线 2810 +19）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，确认顺序、短路时机与「不中断不回滚」忠实复刻上游；三条非阻断都是测试命名/覆盖建议（其中「未覆盖 null 奖励条目」保留为已知缺口）。
- **未验证**：`RewardClaimTarget` 仍无真实实现；`claimRewards` 没有调用方（网络同步与 GUI 都没接）；专服未启动；无画面产出。

### 12.57 奖励领取帧的严格定界编解码（`c1245b2`，2026-12-03 10:x）

网络层第一片，照抄 `MutationCodec` 的线格式约定（`network/claim/` 新包，**不注册任何通道**）：

| 类型 | 内容 |
|---|---|
| `RewardClaimRequest` | `UUID questId` + `int choiceIndex`（`-1` = 无选择，`< -1` 非法，构造即抛） |
| `RewardClaimStatus` | `CLAIMED / ALREADY_CLAIMED / NOT_CLAIMABLE / PARTIAL_FAILURE / REJECTED`，wireCode 0..4，**javadoc 警告改顺序即破坏线协议** |
| `RewardClaimResult` | `UUID questId` + `RewardClaimStatus status`（两者非空） |
| `RewardClaimCodec` | 7 字节头（magic 4 + version 1 + type 1 + direction 1）；`MAX_ENCODED_REQUEST_BYTES=27`、`MAX_ENCODED_RESULT_BYTES=24`；解码要求长度**精确相等**，magic/version/type/direction 全对，否则 `Optional.empty()` |

方向绑定在方法层：`decodeRequest` 只接受 `(type=0, direction=0)`，`decodeResult` 只接受 `(type=1, direction=1)`，交叉喂入必然失败。golden-bytes 测试锁死了 magic 为 ASCII `BQC1` 与 UUID 高位在前——这既是契约也是防误改字节序的护栏。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2842 tests / 0 failures / 0 errors / 0 skipped**，274 个测试类（基线 2829 +13）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，逐条核对 fail-closed 矩阵、双检方向绑定与「不存在吞异常后静默成功解码」；两条非阻断（golden-bytes 是否需要这么紧——判为合理契约；`isPresent()` 与 `isEmpty()` 风格）未改。
- **未验证**：编解码没有注册到任何 RIC 通道，也**没有调用方**；`RewardClaimRequest` 到 `QuestInstance.claimRewards` 的服务端分发未接；专服未启动；无画面产出。

### 12.58 领取请求到结果的服务端分发（`e7df874`，2026-12-03 10:x）

纯分发，不引入 RIC/Packet 依赖，门序固定：

| 门 | 条件 | 结果 |
|---|---|---|
| 1 | `request == null` | 零 UUID + `REJECTED`（无 quest 上下文的占位，不应回写客户端） |
| 2 | `playerId` / `lookup` / `target` 为 null | `REJECTED` |
| 3 | `lookup.find(questId)` 返回 null **或抛 `RuntimeException`** | `REJECTED`（查询来自存储层，异常必须 fail-closed） |
| 4 | `quest.hasClaimed(playerId)` | `ALREADY_CLAIMED` |
| 5 | `!quest.canClaimAll(playerId)` | `NOT_CLAIMABLE` |
| 6 | `quest.claimRewards(playerId, target)` | `CLAIMED` / `PARTIAL_FAILURE` |

所有拒绝路径都在触碰 `target` 之前返回，测试用「计数所有 6 个 target 方法」证明零调用。

**一个既有语义的边界（已锁定）**：`QuestInstance.hasClaimed` 在「无奖励」时恒 true，所以**无奖励的 quest 走门 4 返回 `ALREADY_CLAIMED`**，而不是 `NOT_CLAIMABLE`。分发器按门序如实实现，测试 `noRewardQuestReportsAlreadyClaimed` 钉住；若将来协议层要区分「无奖励可领」，必须在门 4 之前显式判奖励数量。

**过程说明**：审核提出「`request.questId()` 可能为 null → 结果构造器 NPE」，我先加了门 + 用 `sun.misc.Unsafe.allocateInstance` 造非法实例的测试；复查发现 `RewardClaimRequest` 是 record、紧凑构造器已 `requireNonNull(questId)`，这条门是死代码、Unsafe 是不该引入的脆弱依赖，**两者都已撤回**，改为在 javadoc 说明「questId 非空由记录自身保证」。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2860 tests / 0 failures / 0 errors / 0 skipped**，280 个测试类（基线 2842 +18）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**（三条非阻断：null questId 门、无奖励语义、覆盖质量；第一条经我复查后判定为死代码并撤回，第二条保留为协议层决策，第三条为肯定）。
- **未验证**：`dispatch` 没有通道注册、没有调用方；`RewardClaimTarget` 仍无真实实现；专服未启动；无画面产出。

### 12.59 领取请求的限流与去重（`805a769`，2026-12-03 10:x）

`ClaimAttemptLimiter(maxPlayers, windowTicks, maxAttemptsPerWindow)`，纯逻辑、无 RIC/Packet 依赖：

| 规则 | 行为 |
|---|---|
| 构造参数非正 | `IllegalArgumentException`（四个参数各自校验） |
| `playerId`/`questId` 为 null 或 `tick < 0` | 拒绝，**不记账** |
| 同窗口去重 | 同一 `(playerId, questId)` 在 `[tick-window+1, tick]` 内已放行 → 拒绝，且不改变已记的窗口起点 |
| 每窗口次数上限 | 该玩家窗口内放行次数 `>= maxAttemptsPerWindow` → 拒绝 |
| 窗口翻篇 | `tick - lastAllowedTick >= windowTicks` 时历史清零（去重与计数一起重置） |
| 玩家表满 | **先清理窗口过期的玩家**，仍满则拒绝（fail-closed，不淘汰活跃玩家） |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2871 tests / 0 failures / 0 errors / 0 skipped**，281 个测试类（基线 2860 +11）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，逐条核对了「窗口翻篇不误拒」「满表只清过期者」「拒绝不记账」；两条非阻断（单任务时间戳不随玩家静默期间清理、满表用例可再断言活跃玩家历史保留）保留为已知边界。
- **过程说明**：首轮 `playerLimitSweepsOnlyExpiredPlayers` 失败，原因是用例自己把「19 − 0 = 19 ≥ 10」当成未过期写错；修正后 11 用例全绿。实现未改。
- **未验证**：限流器没有调用方，通道注册与服务端接线未做；专服未启动；无画面产出。

### 12.60 领取服务端入口（`c84f57e`，2026-12-03 10:x）

`RewardClaimService.handle(playerId, frame)` 把「解码 → 限流 → 分发 → 编码」串成单一可测入口，限流器与时钟都由构造器注入：

| 步骤 | 条件 | 行为 |
|---|---|---|
| 1 | `frame` 或 `playerId` 为 null | 丢弃（`Optional.empty()`） |
| 2 | 解码失败（坏帧） | 丢弃且**不记账**（无法取得可信 questId，回包只会放大协议） |
| 3 | `limiter.allow(playerId, questId, tick)` 为 false | 编码 `REJECTED` 回包——这是限流的可观测信号 |
| 4 | 其余 | `RewardClaimDispatcher.dispatch` 后编码结果 |
| 5 | 编码抛 `RuntimeException` | 丢弃（fail-closed） |

**为什么坏帧丢弃、限流却回 `REJECTED`**：坏帧解不出可信 `questId`，回包没有语义、还会放大协议；限流拒绝时 `questId` 是合法的，回 `REJECTED` 能给客户端明确终止信号，避免无脑重试。限流在解码之后，所以伪造不同 `questId` 的**合法**帧仍按玩家维度计费（测试锁定），无法绕过。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2889 tests / 0 failures / 0 errors / 0 skipped**，287 个测试类（基线 2871 +18）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，确认坏帧/限流两种失败的可观测性设计合理、限流无法被伪造 questId 绕过；一条非阻断（`encodeResult` 抛异常的兜底分支未覆盖）保留为已知缺口。
- **未验证**：`handle` 没有通道注册（RIC 通道未接）、没有真实 `RewardClaimTarget`；专服未启动；无画面产出。

### 12.61 自动领奖的选择与批量领取（`b02fca5`，2026-12-03 10:x）

`autoClaim` 这个标志早在快照里就有，但一直没有实现；本片补上上游 `update()` 自动领取的纯部分：

| 方法 | 语义 |
|---|---|
| `AutoClaimSelector.select(quests, playerId, autoClaim)` | null 输入 → 空列表；跳过 null 元素；保留「`autoClaim` 为真 && `!hasClaimed` && `canClaimAll`」，**保持输入顺序** |
| `AutoClaimSelector.claimAll(selected, playerId, target)` | null 参数 → 0；逐个 `claimRewards` 统计成功数；单个 quest 抛 `RuntimeException` → 跳过继续（自动领奖不能让一个坏 quest 阻断其它） |

**已知风险（javadoc + 两条测试锁定）**：抛异常的 quest 不会被标记已领取，所以下次 `select` 会再次选中它 → 若它在抛异常前已部分发放，重试会**重复发放**。这是 §12.56「部分失败不回滚」的延伸；测试 `skippedQuestIsSelectedAgainAfterTheFailure` 把它钉住，调用方若不接受重复发放需自行处理。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2911 tests / 0 failures / 0 errors / 0 skipped**，289 个测试类（基线 2889 +22）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，确认重复发放路径被实测验证、三重过滤与上游 `QuestCache.updateCache` 语义一致；一条非阻断（未单独测「奖励 canClaim=false」「无奖励」两种不可领边界）保留为已知缺口。
- **未验证**：没有调用方（tick 循环与登录同步都未接）；`autoClaim` 仍只存在于快照；专服未启动；无画面产出。

### 12.62 队伍邀请簿（`3055a23`，2026-12-03 10:x）

阶段 7 队伍侧第一片：上游 `PartyInvitations` 的纯逻辑移植（`questing/party/PartyInvitations`）。时钟与队伍成员查询**从构造器/方法参数注入**，本类不引用 `PartyManager`、`QuestDatabase`、`EntityPlayerMP` 或任何网络包，因此可在 JVM 上直接验证。不落盘（上游同样只在内存里，NBT 仅用于同步收件箱）。

| 方法 | 语义 |
|---|---|
| `postInvite(playerId, partyId, duration, lookup)` | `playerId`/`lookup` 为 null、`partyId < 0`、`duration <= 0`、`lookup` 返回 `null` 或抛异常、**队伍不存在**、**玩家已有角色** → false 且不记录；否则记录 `now + duration`，同 `(player, party)` 覆盖 |
| `acceptInvite(playerId, partyId)` | 无条目 → false；**有条目则不论是否过期都消费**，返回 `expiry > now` |
| `revokeInvites(playerId, partyIds...)` / `purgeParty(partyId)` | 指定撤销 / 队伍删除时跨玩家清空 |
| `invitesFor(playerId)` | 不可变列表，`expiryMillis` 升序、再按 `partyId` 升序 |
| `cleanExpired()` | 删除 `expiry <= now`，返回被删项（同排序），供调用方按玩家发撤销包 |
| `writeToNBT(nbt, subset)` / `readFromNBT(nbt, merge)` | 上游字段名与类型（`uuid`/`invites`/`partyID`/`expiry`）；输出确定性排序；坏数据跳过 |

**三处有意偏离（javadoc 已写，评审已认）**：

1. `deadline` 用饱和加法：duration 来自网络，裸加会回绕成负数并被当成「已过期」。
2. `cleanExpired` 用 `expiry <= now`，与 `acceptInvite` 的 `expiry > now` 对齐；上游用 `< now`，会留下「既不有效也不清理」的条目。
3. `writeToNBT` 玩家按 UUID 字符串、邀请按 partyId 排序（上游迭代 `HashMap`，输出顺序不稳定）。

**本片修掉的两处审核阻断（第一轮 `VERDICT: BLOCK`）**：

- 原设计把「队伍不存在」与「玩家无角色」都映射成 `null`，导致**向不存在的队伍也会记录邀请**；改为 `record Membership(boolean partyExists, EnumPartyStatus status)` 三态，`postInvite` 分别拒绝。
- `readFromNBT(merge=true)` 原用 `computeIfAbsent`，旧邀请残留；上游是 `compute(..., new HashMap<>())`，即**逐玩家替换收件箱**（NBT 里没出现的玩家保留原状态）。已改并补三条用例。

另有两处自查修正：`exactFitDurationDoesNotSaturate` 原本断言 `Long.MAX_VALUE`，与饱和分支结果相同（无法证伪），改为断言 `MAX-1`；NBT 比较原用 `NBTTagList.toString()`，MITE 只输出「N 个某类型元素」，断言恒真，改为 `NbtJsonCodec` 规范化 JSON 比较。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2952 tests / 0 failures / 0 errors / 0 skipped**，290 个测试类（基线 2911 +41，`PartyInvitationsTest` 41 用例）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审两轮——R1 `VERDICT: BLOCK`（4 条阻断：三态成员判定、merge 替换、两条无法证伪的断言）、R2 `VERDICT: PASS`（2 条非阻断：`UUID.fromString(null)` 的 NPE 与 `cleanExpired` 的重复判空，均已修）。
- **未验证**：没有任何调用方（网络通道、`PartyManager` 生命周期、tick 清理都未接）；`PartyManager` 里没有 `purgeInvites` 的调用点；专服未启动；无画面产出。

### 12.63 队伍动作的权限等级与门槛（`031d6b1`，2026-12-03 11:x）

上游把队伍权限写死在网络 handler 里（`NetPartyAction.getPermission` 与 `onServer` 的 switch）。本片抽成 `questing/party/PartyAccess`，**纯静态函数、无 UUID/IParty 参数**，调用方负责把玩家解析成等级：

| 方法 | 上游对应 | 结果 |
|---|---|---|
| `levelOf(status, operator)` | `getPermission` | OP → 4（优先于角色）；`null` → 0；MEMBER/ADMIN/OWNER → 1/2/3 |
| `canDeleteParty(level)` | `ACTION_DELETE` | `>= 3` |
| `canEditParty(level)` / `canInvite(level)` | `ACTION_EDIT` / `ACTION_INVITE` | `>= 2` |
| `canKick(sender, target, self)` | `ACTION_KICK` | `self` → true（退出队伍）；否则 `target < sender` |
| `canAcceptInvite()` | `ACTION_ACCEPT_INVITE` | 恒 true（上游无门槛，保留显式 API 防止调用方发明规则） |

**两个必须记住的边界**：
1. `levelOf(null, true) == 4`，但上游在**队伍不存在**时把 `senderPermission` 直接置 0（连 OP 也不例外，`getPermission` 根本不会被调用）。所以调用方必须先确认队伍存在；javadoc 已写这条前置条件。
2. 「目标等级 0（不是成员）也能被 MEMBER 踢」是上游严格比较的直接结果（`0 < 1`）；`kickUser` 会因 `getStatus == null` 什么都不做。矩阵测试把这条钉住，别把它当成权限漏洞去改。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2963 tests / 0 failures / 0 errors / 0 skipped**，291 个测试类（基线 2952 +11，`PartyAccessTest` 11 用例，含 25 组 `self=false` 矩阵与 25 组 `self=true` 矩阵）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审一轮 **`VERDICT: PASS`**，三条非阻断（队伍不存在时 OP 的前置条件、`canAcceptInvite` 仍需调用方校验邀请有效性、self=true 矩阵未全覆盖）——前两条补进 javadoc，第三条补了 25 组矩阵用例与负值用例。
- **过程如实记录**：写稿方指出我们给的 spec 里「`canKick(1, 0, false)` 应为 false」与严格比较规则矛盾，按规则实现为 true 并留了 `canKick(0, 0) == false`；这是 spec 写错，不是实现错。
- **未验证**：没有任何调用方（`NetPartyAction` 未移植、通道未注册）；`kickUser` 的「队伍空了就删队伍 + 清邀请」编排未做；专服未启动；无画面产出。

### 12.64 队伍共享进度的同步计算（`673c149`，2026-12-03 11:x）

阶段 7「队伍共享进度」的纯计算部分（`questing/party/PartyQuestSync`）。上游 `PartyManager.SyncPartyQuests` 是后台线程 + 网络通知 + 计算三段混在一起，本片只取计算：

| 语义 | 说明 |
|---|---|
| 时间戳来源 | 按 `partyMembers` 顺序取**第一个**有完成记录的成员：扫描到即停，不从后面的成员补 |
| 复制规则 | 每个未完成的目标写 `setComplete(target, timestamp)`；`markClaimed` 为真再 `setClaimed(...)`；已完成的目标**不改写**（原时间戳保留） |
| 返回值 | `LinkedHashMap<UUID,Integer>`：按 `targets` 首次出现顺序列出每个目标被同步的 quest 数（0 也列出，重复 id 只出现一次） |
| 空/坏输入 | 三个列表任一为 `null` → 空 map；列表内 `null` 元素跳过；`partyMembers` 为空 → 全部计数 0、不改任何进度 |

**三条与上游的差异（javadoc 已写）**：

1. **`-1` 哨兵**：上游 `completionTime` 初始化为 `-1`，取到记录后再判 `== -1` 跳过；本实现显式写 `if (!found || timestamp == -1L) continue;`，因此「成员 1 的记录是 `-1`」也不会落到成员 2 去取——与上游 `break` 后判哨兵的行为一致。
2. **非 long 时间戳**：MITE 的 `getLong` 对错类型标签抛 `ReportedException`（javap 已核实：缺失键返回 0，`ClassCastException` 包装成 `ReportedException`）。本实现用 `tagId == 4 ? getLong : 0`，把错类型当缺失处理。
3. **GLOBAL 任务**：`QuestInstance.isComplete` 对 GLOBAL 任务「任一 entry 存在即为真」，所以只要队伍里有人完成过，该任务对所有目标都会被跳过，一条也复制不出去——这是既有 `isComplete` 语义，不是本方法的判断。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **2988 tests / 0 failures / 0 errors / 0 skipped**，292 个测试类（基线 2963 +25，`PartyQuestSyncTest` 25 用例）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 两轮——R1 `VERDICT: BLOCK`（`memberOnly` quest 没进 `quests` 列表，`assertFalse(...)` 恒真）、R2 `VERDICT: PASS`。R1 的两条非阻断（`-1` 哨兵、重复目标用例无法证伪）一并修掉并补测。
- **过程如实记录**：R2 指出 `nullQuestMemberAndTargetAreSkipped` 里有两行与前面重复的断言，主 worker 直接删了这两行（只动测试、未走写稿方），随后重跑该类与全量均绿。
- **未验证**：没有调用方（`PartyManager` 未接、登录/入队事件未接、网络通知与 dirty 标记都由调用方负责）；专服未启动；无画面产出。

### 12.65 命令路由与权限门（`50bcfce`，2026-12-03 12:x）

阶段 7「迁移管理员、用户和客户端命令」的第一片：`questing/commands/QuestCommandRouter` 把 `BQ_CommandAdmin` / `BQ_CommandUser` 的分发骨架抽成纯逻辑，**不引用任何 Minecraft 命令类型**，平台层负责解析发送者身份后调用 `route(...)`。

| 判断顺序 | 规则 | 上游对应 |
|---|---|---|
| 1 权限 | `ADMIN`：OP 或 `unrestrictAdminCommands`；`USER`：恒放行 | `getRequiredPermissionLevel() == 2` + `canCommandSenderUseCommand`；`BQ_CommandUser` 覆写等级 0 与恒真检查 |
| 2 参数 | `args` 为 null/空、`args[0]` 为 null → `WRONG_USAGE` + 根 usage | `processCommand` 首行 `args.length < 1` |
| 3 匹配 | 按注册顺序、`equalsIgnoreCase` 取第一个命中 | `for (QuestCommandBase c : coms)` |
| 4 参数校验 | `validArgs` 真 → `DISPATCH`；假 → `WRONG_USAGE` + **子命令文本** | `c.validArgs(args)` / `c.getException(this)` |
| 5 未命中 | `WRONG_USAGE` + 根 usage | 循环后 `throw new WrongUsageException(getCommandUsage)` |

**两种 usage 文本不能混**：`rootUsage()` 是 `/bq_admin <name>[ <suffix>], ...`（`getCommandUsage` 的展示文本，带前导 `/`）；而参数不合法时的文本按 `QuestCommandBase.getException` 是 `bq_admin <name>[ <suffix>]`（**不带** `/`）。审核第一轮就是拿这条把我们挡下来的。

**一处有意偏离（javadoc 已写）**：`validArgs` 抛 `RuntimeException` 时按参数不合法处理（fail-closed），上游不捕获。理由：`validArgs` 是调用方注入的谓词，第三方实现的缺陷不该让命令系统崩溃。

**附带说明**：`ADMIN_PERMISSION_LEVEL = 2` 是给平台层注册命令时用的参考常量，路由本身只接受 `senderIsOperator` 布尔值。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3025 tests / 0 failures / 0 errors / 0 skipped**，297 个测试类（基线 2988 +37，`QuestCommandRouterTest` 37 用例）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 两轮——R1 `VERDICT: BLOCK`（子命令 WRONG_USAGE 文本多了前导 `/`）、R2 `VERDICT: PASS`。R1 的四条非阻断（恒真用例、`validArgs == null` 用例名不副实、默认谓词里的死条件、`try/catch` 未注明偏离）全部修掉。
- **过程如实记录**：R2 又指出两处措辞/冗余（javadoc 说 `BQ_CommandUser` 不覆写权限检查其实覆写了、`subCommandUsage` 重复调用 `suffixOf`），这两处是主 worker 直接改的（注释 + 局部变量缓存，无行为变化），改后重跑该类与全量均绿。
- **未验证**：没有任何调用方（RIC 命令注册未接、`bq_admin`/`bq_user` 未注册）；每个子命令的 `validArgs` 与执行逻辑未移植；专服未启动；无画面产出。

### 12.66 并发编辑的版本号与冲突拒绝（`6f14cc0`，2026-12-03 12:x）

阶段 9「对象版本…避免后写静默覆盖」的原语（`questing/edit/EditVersionGuard<K>`）。没有上游对应类，判定标准是 plan.md 的要求与自身 javadoc 契约。

| 规则 | 行为 |
|---|---|
| 初始版本 | 未出现过的键为 `0`，因此「没读过也能先创建」= `commit(key, 0)` 一次成功 |
| 提交 | `expectedVersion == 当前版本` → 版本 +1、`APPLIED`；否则 `STALE` 且**版本不变**（这就是防覆盖的保证） |
| 非法请求 | `key == null` 或 `expectedVersion < 0` → `REJECTED`，状态不变 |
| 饱和 | 版本到 `Long.MAX_VALUE` 后不再增长但仍 `APPLIED`（现实不可达，宁可饱和也不回绕） |
| 删除 | `forget(key)` 后版本回到 `0` |
| 并发 | 全部方法 `synchronized`，可从非主线程调用；到达顺序仍由调用方保证 |

`isCurrent(key, version)` 与 `commit` 的判定对齐：`key == null` 或 `version < 0` 返回 `false`（第一版返回了 `true`，审核指出与 `REJECTED` 语义不一致，已改）。

**已知限制（javadoc 已写）**：`forget` 之后复用同一个键会让版本从 0 重来（ABA），旧客户端持有的版本号可能命中新对象；调用方应使用单调 ID 或额外代际字段。饱和分支同理。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3047 tests / 0 failures / 0 errors / 0 skipped**，304 个测试类（基线 3025 +22，`EditVersionGuardTest` 22 用例，含 100 次连续提交与「两个客户端拿到同一版本、后到者 STALE」）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 一轮 **`VERDICT: PASS`**，四条非阻断（`isCurrent` 与 `commit` 的空键语义不一致、ABA、并发用例实为单线程、一处重复断言）——前两条已改/已写入 javadoc，第三条保留为已知覆盖缺口（`synchronized` 未真正并发压测），第四条已删。
- **未验证**：没有调用方（编辑请求、网络包、`QuestDatabase` 保存路径都没接）；`forget` 需要对象删除路径来调用；专服未启动；无画面产出。

### 12.67 管理员复制任务进度（`500e38b`，2026-12-03 13:x）

`/bq_copyquests` 的计算核心（`questing/commands/QuestProgressCopier`）。上游把「找可复制的任务 → 复制 → 网络同步 → 回聊天文本」写在一个 `processCommand` 里（`BQ_CopyProgress.java`），本片只取计算：

| 规则 | 说明 |
|---|---|
| 判定 | `quest.isComplete(from) && !quest.isComplete(to)` → `setComplete(to, timestamp)`，任务 id 按**输入迭代顺序**进结果 |
| 时间戳 | 由调用方给定，原样写入（0 与负数都不做范围校验） |
| 返回 | `Result(List<UUID> copiedQuestIds, int count)`，不可变列表 |
| 空/坏输入 | `quests`/`from`/`to` 任一为 null → 空结果且不改任何任务；`null` key / `null` value 跳过 |

**三条必须在 javadoc 里记住的语义**：

1. `setComplete` 会把该玩家的 `claimed` 复位为 false，所以复制来的完成状态**需要重新领取**；
2. GLOBAL 任务的 `isComplete` 是「任一 entry 存在即为真」，`from` 完成后 `to` 也会被判定为已完成 → **不复制**（上游同样如此）；
3. 同一玩家（`from` 与 `to` 相同）不复制任何东西。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3063 tests / 0 failures / 0 errors / 0 skipped**，305 个测试类（基线 3047 +16，`QuestProgressCopierTest` 16 用例）。写稿方另做了反转（去掉 `isComplete(from)` → 2 条失败）。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 一轮 **`VERDICT: PASS`**；三条非阻断都是**测试质量**问题，已如实保留为缺口（本轮迭代预算到点，未再派修）：
  1. `copiedCompletionResetsClaimedFlag` 里 `quest` 对 `BOB` 原本没有记录，新建记录的 `claimed` 天然是 false，无法证明「复位已有 claimed」；且 `other` 在复制后没有断言；
  2. `doesNotCopyWhenBothComplete` 与 `doesNotCopyWhenTargetAlreadyComplete` 前置条件重复、断言更少；
  3. `nullSourceOrTargetLeavesQuestsUntouched` 断言了没有传进 `copy` 的 `BOB` 状态，应改为对 `ALICE` 先 `setClaimed` 再验证。
- **未验证**：没有命令注册与参数解析（`bq_copyquests` 未注册）、没有网络同步与聊天回执；`from`/`to` 的解析（UUID / 在线名 / profile 缓存）属平台层；专服未启动；无画面产出。

### 12.68 复制任务进度测试的三处空断言收紧（`8cfd55f`，2026-12-03 10:x）

§12.67 的异源审核留下三条「测试质量」欠账，本片只改测试、不改产品代码，把三处「看起来在验、实际恒真」的断言换成能证伪的断言：

| 原用例 | 问题 | 现在 |
|---|---|---|
| `copiedCompletionResetsClaimedFlag` | 目标的完成记录**本来就不存在**，新记录的 `claimed` 天然为 `false`，证明不了「复位已有 claimed」；`other` 只在复制前断言 | 改名 `copiedCompletionIsUnclaimedAndLeavesOtherQuestsAlone`：先用一个独立 `QuestInstance` 锁定机制（`setComplete` → `setClaimed`(claimed=true) → 再 `setComplete` → claimed=false），再断言复制后目标条目未领取、`other` 复制后仍 claimed 且时间戳不变 |
| `doesNotCopyWhenBothComplete` | 与 `doesNotCopyWhenTargetAlreadyComplete` 前置重复、断言更少 | 改名 `skippedQuestDoesNotStopTheRestOfTheRun`：map 放「双方已完成 / 只源完成 / 只源完成」，断言只复制后两个且顺序正确，被跳过任务的 BOB 时间戳与 `NBTTagCompound` 实例都未被改写 |
| `nullSourceOrTargetLeavesQuestsUntouched` | 断言了从未传进 `copy` 的对象 | 复制前先 `setClaimed(ALICE, 50L)`，两次 `copy` 后都断言真正传入的 quest 的 `timestamp` 与 `claimed` 完全未变 |

**一条顺带确认的语义**：`QuestInstance.setClaimed(uuid, ts)` 会把 **ts 写进完成记录的 `timestamp`**（不只是 `claimed`），所以用例里 `setComplete(ALICE,10)` 后再 `setClaimed(ALICE,50)` 的期望值是 `50L` 而不是 `10L`——写稿方按实际行为修正了期望，没有放宽断言。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3063 tests / 0 failures / 0 errors / 0 skipped**，305 个测试类（用例总数不变，只改了三个用例的内容）。
- 反转（真实执行）：在 `QuestProgressCopier.copy` 里插入「from 与 to 都已完成就 break」的探针 → `skippedQuestDoesNotStopTheRestOfTheRun` 单独 FAILED（`16 tests completed, 1 failed`），随后还原探针、`git status` 只剩测试文件。
- 审核（真实执行）：opencode/GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审实际 diff 一轮 **`VERDICT: PASS`**，两条非阻断（机制段落可补 `assertSame`/时间戳断言、`copiedQuestIds().contains(Q1)` 与整体相等断言重复）——第一条超出该用例名所声称的范围，第二条无害，均按原样保留。

### 12.69 队伍踢人与退队的编排（`PartyRemoval`，未提交前先按 `NetPartyAction.kickUser` 复核）

阶段 7「队伍邀请、加入、退出、踢人、owner 转移」里「踢人/退队」的纯逻辑：`questing/party/PartyRemoval.remove(...)`，对应上游 `NetPartyAction.kickUser`（NetPartyAction.java:223-272）与 `getPermission`（274-299）。本类**只做判定 + 调用 `IParty.kickUser` + 报告后续动作**，不做网络 I/O、不删数据库、不清邀请，全部交给调用方按 `Result` 的旗标执行。

| 判断顺序 | 结果 | 副作用 |
|---|---|---|
| `party == null` | `NO_PARTY` | 无 |
| `targetId == null` | `UNKNOWN_TARGET` | 无（上游先解析玩家再动状态） |
| `leave == (targetId.equals(senderId))`；`PartyAccess.canKick` 为假 | `INSUFFICIENT_PERMISSION` | 无（上游在权限门前不同步） |
| 允许但目标不是成员 | `NOT_A_MEMBER` | 不改状态，`syncParty = true`（上游「desync 也要告诉客户端」） |
| 移除后队伍非空 | `LEFT` / `REMOVED` | `syncParty = true`；`notifyTarget = targetOnline` |
| 移除后队伍为空 | `PARTY_DELETED` | `partyDeleted = true`：调用方须 `PartyManager.removeID` + `PartyInvitations.purgeInvites` + `ACTION_DELETE` 广播，**不发 quickSync** |

**输入全部预先解析**：`senderLevel` / `targetLevel` 由调用方用 `PartyAccess.levelOf` 算出并自行施加 OP=4 规则（上游 `getPermission` 对在线 OP 直接返回 4，且队伍不存在时 `onServer` 把发送者权限置 0 而根本不会走到 `getPermission`）。本类不查 status、不查 OP 标志，只比较两个数字。

**两条被测试刻意锁住的怪语义（都是上游行为，不是缺陷）**：① MEMBER（1）可以「踢」一个非成员（0）——什么都不删，只发一次 sync；② `senderId == null` 时一律按「踢人」而不是「退队」处理。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3084 tests / 0 failures / 0 errors / 0 skipped**，306 个测试类（基线 3063 +21，`PartyRemovalTest` 21 用例）。
- 审核（真实执行）：`gemini-4-hydrogen-sonar` 只读审 `PartyRemoval.java` + `PartyRemovalTest.java` 全文与上游 `kickUser`/`getPermission` 原文，**`VERDICT: PASS`**；一条非阻断（javadoc 的 `{@link PartyAccess#levelOf(EnumPartyStatus, boolean)}` 参数类型未 import，只影响 javadoc 生成，不影响编译）按原样保留。
- **左手残留说明**：这两个文件是上一 run（`09:57` crash）未提交的产物；本轮先核对 diff 与上游逐分支对齐，发现 `assertFullPartyWithPeers` 误调 `assertFullParty`（后者断言恰好 3 名成员，而该用例有 5 名）导致 2 个用例失败，已改成逐条状态断言；产品代码未改。
- **未验证**：没有调用方（`NetPartyAction` 未移植、通道未注册、`PartyManager.removeID` 与邀请清理未接）；专服未启动；无画面产出。

### 12.70 队伍操作报文的消息与 NBT 编解码（`PartyAction` / `PartyActionMessage` / `PartyActionCodec`）

阶段 7「队伍邀请、加入、退出、踢人、owner 转移」的**网络编解码**第一片。上游 `NetPartyAction` 用一个 NBT payload + 6 个 `ACTION_*` 常量承载全部队伍操作；本片只做「值对象 ↔ NBT payload」的严格转换，不做分发、不碰 `PartyManager`/`PartyInvitations`。

| 动作 | wire code | 负载键 |
|---|---|---|
| CREATE | 0 | `action`、`partyID`、`name` |
| DELETE | 1 | `action`、`partyID` |
| EDIT | 2 | `action`、`partyID`、`data` |
| INVITE | 3 | `action`、`partyID`、`username`、`expiry` |
| ACCEPT_INVITE | 4 | `action`、`partyID` |
| KICK | 5 | `action`、`partyID`、`username` |

**decode 的 fail-closed 矩阵（全部返回 `Optional.empty()`）**：payload 为 null；`action` 缺失/非数值/不在 0..5；`partyID` 存在但非数值（缺失按上游默认 -1）；CREATE 的 `name` 非字符串或超 64 字符（缺失为 `""`）；INVITE/KICK 的 `username` 缺失、非字符串、空白或超 64 字符（**上游会在 `getString` 后解析失败并打日志，这里直接拒绝，属有意收紧**）；INVITE 的 `expiry` 存在但非数值（缺失为 0，与上游 `getLong` 默认一致）；EDIT 的 `data` 存在但非 compound（缺失为空 compound，返回时深拷贝）。未知多余键**忽略**并在 javadoc 说明由调用方校验自己用到的字段。

**encode 与 decode 的不对称是有意的**：encode 对超长 name/username、空白 INVITE/KICK username 抛 `IllegalArgumentException`（本地构造错误是调用方 bug），decode 对不可信输入一律 `Optional.empty()`。`PartyActionMessage` 不实现 `equals/hashCode`（内嵌可变 NBT），`data()` 返回深拷贝、构造器也拷贝入参，测试用「构造后改原 compound / 改 `data()` 返回值再编码」两条锁住。

**两处上游怪点的处理**：① `PartyActionMessage.create` 的 `partyId` 用 -1（上游 `requestCreate` 根本不发 `partyID`，服务端按 -1 处理；本编解码总是写 `partyID`，用 -1 保持文档不变式）；② `readNumericAsLong` 对非 long 数值标签按 int 投影再拓宽，浮点标签的极值行为与上游 `getLong` 不完全一致——`expiry` 在真实客户端永远是 long，属已知边界（审核记为非阻断）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3096 tests / 0 failures / 0 errors / 0 skipped**，307 个测试类（基线 3084 +12，`PartyActionCodecTest` 12 用例）。
- 反转（真实执行，1/1 命中）：删掉 `readRequiredUsername` 的 `username.isBlank()` 判断 → `usernameRequiredForInviteAndKick` FAILED（`12 tests completed, 1 failed`），还原后全绿。
- 审核（真实执行）：opencode/GLM 5.4 写稿（本机 opencode 未安装，改用同一 Agent2API 网关的 glm-5.4）；`gemini-4-hydrogen-sonar` 只读审四个文件全文 + 上游 `NetPartyAction` 原文，**`VERDICT: PASS`**。4 条非阻断里采纳 2 条（CREATE 的 partyId 改 -1、encode 拒绝空白 username 并补测），保留 2 条（浮点 expiry 的 int 投影、`data()` 多一次拷贝——无害）。
- **编译期踩坑（MITE）**：`NBTTagCompound.copy()` 返回 `NBTBase`，必须显式转 `(NBTTagCompound)`；`new NBTTagInt/NBTTagLong/NBTTagByte/NBTTagShort/NBTTagString(...)` 的单参构造器只设**标签名**，写值必须用双参 `(name, value)` 或 `compound.setInteger/setLong`。
- **未验证**：没有分发与调用方（`NetPartyAction.onServer` 未移植、通道未注册）、`PartyActionCodec` 未接入任何 packet、专服未启动、无画面产出。

### 12.71 队伍创建与接受邀请的编排（`PartyJoin`）

阶段 7 队伍生命周期里「创建」与「接受邀请」的纯规划：`questing/party/PartyJoin`，对应上游 `NetPartyAction.createParty` 与 `NetPartyAction.acceptInvite` + `PartyInvitations.acceptInvite`。本类只返回「调用方要执行哪些效果」的 `Result`，不做任何副作用。

| 场景 | Outcome | 效果旗标 |
|---|---|---|
| 创建，玩家已在队伍 | `ALREADY_IN_PARTY` | 全 false（上游静默返回） |
| 创建，玩家不在队伍 | `CREATED` | 仅 `syncPartyState`（上游 `NetPartySync.sendSync` 给创建者）；id 分配、建队、命名、设 OWNER 都归调用方 |
| 接受，玩家已在队伍 | `ALREADY_IN_PARTY` | 仅 `syncInviteInbox`；**注入函数不得被调用**（上游在消费邀请前返回） |
| 接受，邀请被拒 | `INVITE_REJECTED` | 仅 `syncInviteInbox`；注入函数恰好调用一次 |
| 接受，邀请有效 | `JOINED` | 全部 true：`inviteConsumed`、`resetProgress`、`syncPlayerQuests`、`setMemberRole`、`syncPartyQuests`、`syncPartyState`、`syncNames`、`syncInviteInbox` |

**注入函数的契约（异源审核第一轮 BLOCK 的点，已写进 javadoc）**：`BooleanSupplier` 只能「消费邀请条目」，不得重置进度、改角色、同步队伍或发包——仓库里的纯 `PartyInvitations.acceptInvite` 正是这个语义。上游把「重置全部任务进度 → 推送任务快照 → 设 MEMBER → `SyncPartyQuests`」捆在 `PartyInvitations.acceptInvite` 里，本类把它们留在调用方，用旗标按上游顺序表达。若传入一个已经完成加入动作的函数，重置/角色/同步会执行两次。

**另一条必须由调用方兜的差异**：上游 `PartyInvitations.acceptInvite` 用 `party != null` 守住「加入侧」效果，但无论队伍是否存在都会消费邀请；本仓库的纯缝没有 `PartyManager` 依赖，所以指向已删除队伍的邀请也会被消费并返回 true。javadoc 已写明：应用 `JOINED` 效果前调用方必须确认队伍仍存在，否则按 `INVITE_REJECTED` 处理（不重置、不授角色）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3103 tests / 0 failures / 0 errors / 0 skipped**，308 个测试类（基线 3096 +7，`PartyJoinTest` 7 用例）。
- 反转（真实执行，1/1 命中）：删掉 `accept` 的 `playerAlreadyInParty` 早返回 → `acceptWhileAlreadyInPartyDoesNotTouchSupplier` FAILED（`7 tests completed, 1 failed`），还原后全绿。
- 审核（真实执行）：GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审两轮——**R1 `VERDICT: BLOCK`**（注入函数的消费/加入语义含混，可能让调用方重复执行重置与授权），改为「只消费 + 明写契约」并补 `syncPlayerQuests` 旗标后 **R2 `VERDICT: PASS`**；R2 三条非阻断（javadoc 残留旧参数名、测试多余 import、`party == null` 守卫）已全部修掉。
  - 本轮 R1 的改动与 R2 的三处修复由主 worker 直接改（不是写稿方），如实记录；只动 javadoc、记录组件与测试断言，产品逻辑无第二个实现。
- **未验证**：`PartyJoin` 没有调用方（`NetPartyAction` 未移植、`PartyManager` 未接、`NetPartySync`/`NetNameSync`/`NetQuestSync` 未接）；「重置全部任务进度」只以旗标表达，真实 `QuestDatabase` 复位未执行；专服未启动；无画面产出。

### 12.72 队伍六动作的服务端分发（`PartyActionRouter`）

阶段 7 队伍侧最后一块纯逻辑：`network/party/PartyActionRouter`，把上游 `NetPartyAction.onServer` 的权限分支抽成纯函数，输入是已解码的 `PartyActionMessage` + 调用方解析好的 `Context(partyExists, senderLevel, playerAlreadyInParty)`，输出 `Route`（`CREATE/DELETE/EDIT/INVITE/ACCEPT_INVITE/KICK`，或 `IGNORED`）。

| 动作 | 路由规则 |
|---|---|
| CREATE | 恒 `CREATE`（上游不按权限拦创建；是否已在队伍由 `PartyJoin.create` 决定） |
| DELETE | 有效权限 >= 3（`PartyAccess.canDeleteParty`）否则 `IGNORED` |
| EDIT | >= 2（`canEditParty`）否则 `IGNORED` |
| INVITE | >= 2（`canInvite`）否则 `IGNORED` |
| ACCEPT_INVITE | 恒放行（`PartyAccess.canAcceptInvite`，上游唯一 OP 也不能强制的动作） |
| KICK | 恒 `KICK`（权限门在 `PartyRemoval.remove`，因为自踢=退队永远允许且需要目标等级） |

**有效权限**：`partyExists ? senderLevel : 0`——上游在队伍不存在时直接把发送者权限置 0（OP 也一样，`getPermission` 根本不会被调用）。本类不解析 status/OP，只应用这条规则；`message == null` 或 `context == null` 一律 `IGNORED`（对不可信输入的 fail-closed 收紧，上游会打日志）。`IGNORED` 表示「什么都不做、什么都不发」。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3113 tests / 0 failures / 0 errors / 0 skipped**，309 个测试类（基线 3103 +10，`PartyActionRouterTest` 10 用例：6 动作 × 权限 0..4 × partyExists 两态矩阵、null 输入、负权限、`Route` 与 `PartyAction` 一一对应）。
- 审核（真实执行）：GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审路由 + 测试 + `PartyAccess` + 上游 `onServer` 原文，**`VERDICT: PASS`**。4 条非阻断采纳 2 条（`ACCEPT_INVITE` 改走 `PartyAccess.canAcceptInvite`；测试失败消息对 null message 做空安全并补负权限用例），保留 2 条（`Context.playerAlreadyInParty` 暂未被路由读取——为后续接线保留并已在 javadoc 注明；`action == null` 分支不可达但保留为 fail-closed）。
- **未验证**：没有调用方（`NetPartyAction` 未移植、通道未注册、`PartyManager`/`PartyRemoval`/`PartyJoin` 未接线）；专服未启动；无画面产出。

### 12.73 硬核生命的死亡与重生规则（`HardcoreLives`）

阶段 7「Hardcore/lives 设 feature flag；验证 MITE 的死亡、重生、封禁和世界删除行为后再默认启用」的纯规则部分：`questing/lives/HardcoreLives`，对应上游 `EventHandler.onLivingDeath` 与 `onPlayerRespawn`。只算「扣不扣命、重生该做什么」，踢人/封禁/删世界/发消息全部留给调用方。

| 输入 | 结果 |
|---|---|
| `onDeath(hardcore=false, n)` | `livesChanged=false`，`livesAfter=n`（不扣） |
| `onDeath(true, n>0)` | 扣一命，`livesAfter=n-1` |
| `onDeath(true, n<=0)` | `livesChanged=false`，`livesAfter=0`（上游 `setLives` 的 `[0,max]` 下界在此表达，上界归 `LifeDatabase`） |
| `onRespawn(!hardcore 或 conqueredEnd)` | `IGNORED`（上游 `!playerConqueredTheEnd` 守卫） |
| `onRespawn(true, lives<=0)` | 单人+服主 → `DELETE_WORLD_AND_KICK`（上游先踢再删世界停服）；其余 → `BAN_AND_KICK` |
| `onRespawn(true, lives=1)` | `ANNOUNCE_LAST_LIFE` |
| `onRespawn(true, lives>1)` | `ANNOUNCE_REMAINING` |

**文本逐字复刻**：`"This is your last life!"`、`String.format("%d lives remaining!", lives)`（无单复数，`1 lives remaining!` 也照原样）、`"You have died. Game over, man, it's game over!"`（踢人文本；封禁的 reason 是 `"Death in Hardcore"`、`bannedBy` 是 `"(You just lost the game)"`）。`IGNORED` 返回空串表示不发消息。javadoc 说明上游在 `lives<=0` 分支还有 `server == null` 早返回，属调用方前置条件。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3133 tests / 0 failures / 0 errors / 0 skipped**，310 个测试类（基线 3113 +20，`HardcoreLivesTest` 20 用例）。
- 审核（真实执行）：GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审类 + 测试 + 上游 `onPlayerRespawn`/`onLivingDeath` 原文，**`VERDICT: PASS`**；4 条非阻断全部采纳（`MESSAGE_REMAINING` 未被使用 → 改 `String.format`；`bannedBy` 与 reason 的措辞；`DELETE_WORLD_AND_KICK` 的顺序与 `server != null` 前置；补 `respawnMessage(null)` 的 NPE 用例）。
- **未验证**：没有调用方（死亡/重生事件未接、`LifeDatabase` 未接、`QuestSettings.HARDCORE` 未接）；`ItemExtraLife` 的加命路径未移植；专服未启动；无画面产出。

### 12.74 战利品组的加权抽取算法（`WeightedSelector`）

阶段 7 第 7 项「Loot group/chest」里唯一可以先做纯逻辑的部分：上游 `bq_standard.rewards.loot.LootGroup.getRandomReward/getTotalWeight` 的加权抽取。因为 `LootGroup`/`LootRegistry` 还依赖 `BigItemStack`（本仓库尚无该类），本片先把**算法**抽成泛型工具 `questing/loot/WeightedSelector`，等战利品组真正移植时直接复用，避免第二份实现。

| 方法 | 语义 |
|---|---|
| `totalWeight(candidates)` | 按列表顺序做普通 `int` 求和；`null`/空列表返回 0；元素为 `null` 抛 NPE（跳过会移动索引） |
| `selectIndex(candidates, roll)` | 精确复刻 `r = roll * total; cnt += weight; if (cnt >= r) return i;`，没有候选命中返回 `-1` |

**刻意保留的上游怪点（都被测试锁住）**：① `roll=0` 时阈值 0，第一个权重大于等于 0 的候选胜出；`[-1,-2]` 返回 -1。② 权重为负不拒绝，运行和可以下降。③ `[0,0]` 与 `[0,-5]` 在 `roll=0.5` 都返回索引 0，`[-1,1]` 返回索引 1。④ `NaN` 永不满足比较，返回 -1；`total==0 × 无穷` 也是 NaN。⑤ `int` 求和会回绕，`float` 比较在超过 2^24 时丢整数精度——javadoc **不再**把映射描述成精确半开区间，只声明算法本身是规范。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3147 tests / 0 failures / 0 errors / 0 skipped**，311 个测试类（基线 3133 +14，`WeightedSelectorTest` 14 用例）。
- 审核（真实执行）：GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审 **五轮**——R1/R2/R3/R4 都是 javadoc 断言过强（区间端点、`roll==0` 的边界、`total<=0`、`int` 溢出与 `float` 精度），逐条改成「只声明算法与举例」后 **R5 `VERDICT: PASS`**。这五轮全是文档精确性，产品算法自第一版就未变。
- **未验证**：没有调用方（`LootGroup`/`LootRegistry` 未移植、`BigItemStack` 不存在、抽取未接入奖励发放）；专服未启动；无画面产出。

### 12.75 战利品组的存储与抽取（`LootEntry` / `LootGroup` / `LootRegistry`）

阶段 7 第 7 项「Loot group/chest」的纯存储层：`standard/loot/LootEntry`、`LootGroup`、`LootRegistry`，对应上游 `bq_standard/rewards/loot/` 三个类。抽取委托 §12.74 的 `WeightedSelector`，不复制循环。

| 类 | 规则 |
|---|---|
| `LootEntry` | `weight`（读取时 `max(1, n)`）+ `List<ItemTypeSpec> items`；`items` 列表逐元素 `ItemTypeSpec.readFromNBT` |
| `LootGroup` | `name`（缺省 `"Loot Group"`）、`weight`（`max(1,n)`）、`SimpleDatabase<LootEntry>`；`getRandomReward(roll)` 走 `WeightedSelector`，无命中返回 `List.of()`；`"rewards"` 列表里有效 `ID` 直接登记，缺失/非法 ID 排队后用 `nextID()` 追加 |
| `LootRegistry` | `SimpleDatabase<LootGroup>`；`getWeightedGroup(weight, roll)` 复刻上游稀有度公式 `roll*total/4 + weight*total*0.75`，按 group weight **升序**做运行和；`"groups"` 列表有效 `ID` **就地更新**（不存在才 `createNew`），非法 ID 追加 |

**与上游的四处已知差异（javadoc 已写）**：① 物品用 `ItemTypeSpec`（仓库无 `BigItemStack`），元素形状是 `id/Count/Damage/OreDict/tag`；② `name` 缺失时回退默认值 `"Loot Group"`（上游读成空串）；③ 同一个 group 内部重复 `ID` 跳过而不是抛异常（注册表层的重复 ID 按上游就地更新，后写覆盖）；④ 没有 `updateUI` 字段（UI 刷新属平台层）。

**审核抓出并修复的真实缺陷**：初版注册表 `readFromNBT(merge=true)` 对已存在的 `ID` 直接 `continue`，导致合并时**更新被丢弃**（上游是复用实例就地读）。已改成 `getValue(id)`/`createNew(id)` 复用并补 `mergeWithOverlappingIdUpdatesTheExistingGroupInPlace`、`duplicateIdInOneListUpdatesInPlaceLastWins` 两个用例；同时修了 `LootGroup` 复用实例时 `name` 残留的问题，并给注册表读写补 `synchronized`。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3171 tests / 0 failures / 0 errors / 0 skipped**，313 个测试类（基线 3147 +24，`LootGroupTest` + `LootRegistryTest`）。
- 审核（真实执行）：GLM 5.4 写稿；`gemini-4-hydrogen-sonar` 只读审五个文件 + 上游原文。**R1 `VERDICT: BLOCK`**（合并丢更新）→ 修复并补测 → **R2 `VERDICT: PASS`**，两条非阻断（新用例可见性风格、缺 `updateUI` 字段）按原样保留。
- **未验证**：没有调用方（`LootChest`/奖励发放/UI 未接）；`ItemTypeSpec` 的物品注册表查询未参与；专服未启动；无画面产出。

### 12.76 额外生命道具的使用规则（`ExtraLifeRules`）

阶段 7 硬核生命线的补充：上游 `betterquesting.items.ItemExtraLife.onItemRightClick` 的判定部分，`questing/lives/ExtraLifeRules`。只决定「扣不扣道具、生命变几」，缩栈/放音效/发消息/写库全部归调用方。

| 输入 | 结果 |
|---|---|
| `meta != 0` | `IGNORED`，生命不变、不扣道具 |
| `meta == 0 且 !hardcore` | `DISABLED`，生命不变、**不扣**道具（上游只在 hardcore 分支缩栈） |
| `hardcore` 且 `lives >= maxLives` | `FULL_LIVES`，生命不变，`consumeItem = !creative`（**已满仍扣**，上游先缩栈后判满） |
| `hardcore` 且 `lives < maxLives` | `ADDED`，`livesAfter = lives + 1`（无额外夹取，负数也照加），`consumeItem = !creative` |

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3179 tests / 0 failures / 0 errors / 0 skipped**，314 个测试类（基线 3171 +8，`ExtraLifeRulesTest` 8 用例）。
- 审核（真实执行）：`gemini-4-hydrogen-sonar` 只读审类 + 测试 + 上游 `onItemRightClick` 原文，**`VERDICT: PASS`**；两条非阻断（`lives > max` 未显式覆盖、两处未断言 `consumeItem`）已补断言。
- **写稿过程如实记录**：写稿模型 glm-5.4 本次连续两次返回截断产物（一次只输出 javadoc + `ExtraExtraLifeRulesPlaceholder`，一次 429/503 重试 5 次后失败），本片产品代码与测试**由主 worker 直接编写**（约 60 行，逐条对照上游），异源审核仍按流程执行。这是本夜间循环第一次因上游网关不可用而绕过写稿方，已记录在此。
- **未验证**：没有调用方（道具注册、右键事件、`LifeDatabase`/`HARDCORE` 设置未接）；专服未启动；无画面产出。

### 12.77 战利品箱道具的元数据分发（`LootChestRules`）

阶段 7「Loot group/chest」的道具侧纯规则：`standard/loot/LootChestRules`，对应上游 `bq_standard.items.ItemLootChest.onItemRightClick` 的分支选择（发放、掉落、开 GUI 仍归调用方）。

| meta | Mode | 消耗 | 打开编辑器 |
|---|---|---|---|
| 104 | `FIXED_LIST`（栈内 NBT 固定清单） | `!creative` | 否 |
| 103 | `LOOT_TABLE`（原版战利品表，1..7 次） | `!creative` | 否 |
| `>= 102`（103/104 之后，含 105、200） | `EDITOR` | **从不消耗**（上游该分支提前 return） | `canEdit` |
| 其它（含负数） | `RANDOM` | `!creative` | 否 |

**稀有度**：`RANDOM` 分支里 `meta == 101` 用调用方给的 `random.nextFloat()`，其余把 meta 夹到 `[0,100]` 再除以 100；`randomRoll` 不做夹取。`tableRolls(nextInt7)` = `1 + clamp(nextInt7, 0, 6)`，上游信任 `nextInt(7)`，这里是**有意的防御性偏离**（javadoc 已写）。

**两条给调用方的注意事项（审核意见）**：① 上游在客户端/非 MP 玩家一侧也会扣栈，但只在服务端真正发放；本计划只表达「扣不扣」，`world.isRemote` 与 `instanceof EntityPlayerMP` 由调用方判断；② `EDITOR` 分支无论权限是否允许都不消耗。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3187 tests / 0 failures / 0 errors / 0 skipped**，315 个测试类（基线 3179 +8，`LootChestRulesTest` 8 用例）。
- 审核（真实执行）：`gemini-4-hydrogen-sonar` 只读审类 + 测试 + 上游 `onItemRightClick` 原文，**`VERDICT: PASS`**，三条非阻断（客户端门/`tableRolls` 偏离/边界断言）按原样保留，前两条已在 javadoc 写明。
- 写稿：glm-5.4 网关连续 429/503 不可用（重试 5 次耗尽），本片产品代码与测试由主 worker 直接编写（约 90 行），沿用 §12.76 记录的方式。
- **未验证**：没有调用方（道具注册、右键事件、`LootRegistry`/背包/掉落未接）；专服未启动；无画面产出。

### 12.78 NBT 字符串替换（`NbtStringReplacement`）

`RewardItem` / `RewardChoice` 发放物品时要把栈内 NBT 里的 `VAR_NAME` / `VAR_UUID` 换成领取玩家的名字与 UUID——上游用 `bq_standard.NBTReplaceUtil.replaceStrings`，本仓库一直缺这个工具（此前 javadoc 标着 "not done here"）。本片补上：`api/util/NbtStringReplacement.replace(tag, pattern, replacement)`，递归 compound/list，对每个字符串值执行 `String.replaceAll`。

| 语义 | 说明 |
|---|---|
| 模式 | `pattern`/`replacement` 直接交给 `replaceAll`，因此是**正则**、`$`/`\` 有特殊含义；非法正则抛 `PatternSyntaxException`、引用不存在的组抛 `IndexOutOfBoundsException`（与上游一致） |
| 非字符串 | 原样 `copy()`，结果树与输入不共享状态 |
| 空值 | `tag == null` → `null`（不再校验其它参数，与上游顺序一致）；MITE 单参构造的字符串标签 `data == null`，按空串处理且不执行正则（比上游宽松，javadoc 已写） |
| 名称 | 保留根标签/列表元素的 `name`；`setTag` 会把子标签改名为键名，这是 NBT 本身的行为（测试已锁定） |

**与上游的唯一有意差异**：上游就地修改 compound/list 并返回原标签；MITE 的 `NBTTagList` 没有元素 setter，忠实就地实现也要重建列表，因此本实现**返回新树、从不改输入**，模板可复用。调用方需要写回时自行 `setTag(...)`。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3199 tests / 0 failures / 0 errors / 0 skipped**，316 个测试类（基线 3187 +12，`NbtStringReplacementTest` 12 用例）。
- 审核（真实执行）：`gemini-4-hydrogen-sonar` 只读审类 + 测试 + 上游 `NBTReplaceUtil` 原文，**`VERDICT: PASS`**；5 条非阻断中采纳 3 条（保留标签名、`data == null` 语义写清、参数校验顺序写清），保留 2 条（泛型返回、列表 detachment 用例未单列）。
- 写稿：glm-5.4 网关持续 429/503，本片由主 worker 直接编写（约 70 行），同 §12.76/§12.77 记录。
- **未验证**：`RewardItem`/`RewardChoice` **还没有调用它**（发放接线未做）；专服未启动；无画面产出。

### 12.79 奖励物品的 VAR_NAME / VAR_UUID 替换（`RewardItem.claim`）

§12.78 补上了替换工具，本片把它接进 `RewardItem.claim`，补掉类 javadoc 里长期挂着的 "substitution deferred"。上游 `claimReward0` 对每个栈做 `VAR_NAME` → 玩家名、`VAR_UUID` → UUID 的替换，本实现完全相同，但作用在**副本**上且做了两处收紧：

1. `Matcher.quoteReplacement(name/uuid)`：`NbtStringReplacement` 暴露上游 `replaceAll` 语义，名字里的 `$`/`\` 必须按字面量处理，否则会抛异常或改写错误；
2. `target.playerName()` 为 `null`/空、`playerId` 为 `null` 时**跳过**对应替换（上游会写 `"null"`/空串）；`claim` 本身已拒绝 `null` playerId，`playerId` 守卫是防御性的。

`spec.tags` 模板永不被修改（`NbtStringReplacement` 返回新树），同一奖励可被多个玩家重复领取；`tags == null` 仍按 null 透传（与上游「没有 tag 就不替换」一致）。

**对既有测试的影响**：`RewardClaimTest.allItemsGivenReturnsTrueAndForwardsEveryArgument` 原来 `assertSame` 断言同一个 tags 实例，现改为 `assertEquals`（结构相等），因为它现在收到的是换过 token 的副本——行为变更本身是这片的目的，已在测试注释里写明。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3207 tests / 0 failures / 0 errors / 0 skipped**，317 个测试类（基线 3199 +8，`RewardItemTagSubstitutionTest` 8 用例）。
- 审核（真实执行）：`gemini-4-hydrogen-sonar` 两轮——**R1 `VERDICT: BLOCK`** 只因为审核包里漏了被修改的既有测试文件；补齐三个文件后 **R2 `VERDICT: PASS`**（javadoc 与 `playerId` 守卫的措辞、`null` 名字用例已在 R1 非阻断里修掉）。
- 写稿：glm-5.4 网关仍 429/503，本片由主 worker 直接编写（约 40 行改动 + 测试）。
- **未验证**：`RewardClaimTarget` 的真实实现（背包/掉落）未接；`RewardChoice` 的同一替换**尚未接**（下一片）；专服未启动；无画面产出。

### 12.80 奖励变量替换抽公共实现并接入 `RewardChoice`（`RewardTagSubstitution`）

§12.79 把替换接进 `RewardItem` 后，`RewardChoice.claim` 还是旧的「交给平台处理」——两处需要同一份语义，于是把 `substituteTags` 抽成 `api/questing/rewards/RewardTagSubstitution.substitute(tags, playerId, target)`，`RewardItem` 与 `RewardChoice` 都委托它，不再有第二份实现。

**契约（javadoc 已写）**：输入永不被修改；**即使没有任何 token 被替换，也返回 detached 副本**（R1 审核指出的坑：早先版本 `result == tags` 时直接返回原实例，违反公开 API 契约）；`tags == null` 返回 null；`target == null` 且有 tag 时抛 NPE；名字/UUID 用 `Matcher.quoteReplacement` 按字面量替换；空名/空 id 跳过对应 token。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3210 tests / 0 failures / 0 errors / 0 skipped**，318 个测试类（基线 3207 +3：`RewardChoiceTagSubstitutionTest` 3 用例，另含既有 `RewardClaimTest` 的 `assertSame` → `assertEquals` + `assertNotSame`）。
- 审核（真实执行）：`gemini-4-hydrogen-sonar` 两轮——**R1 `VERDICT: BLOCK`**（`RewardChoice` javadoc 仍写「not done here」、`substitute` 在无替换时返回原实例）；两处修复后 **R2 `VERDICT: PASS`**，两条 minor（`{@link #getSelection(UUID)}` 写法、detached 分支用例未直接覆盖）也一并修掉。
- 写稿：glm-5.4 网关仍 429/503，本片由主 worker 直接编写。
- **未验证**：`RewardClaimTarget` 的真实实现（背包/掉落）未接；专服未启动；无画面产出。

### 12.81 提交站的物品提交入口（`TaskRetrieval.submitItem`）

阶段 8「Submit Station」里唯一能先做的纯逻辑：上游 `TaskRetrieval.submitItem`（手动把物品塞进提交站）在 `consume` 为假或任务已完成时原样退回，否则跑检测器并把没吃掉的留给调用方。本仓库已有 `applyItem`（检测器路径），本片补 `submitItem(player, itemId, meta, damageable, oreDictMatch, tags, available)`：仅在 `consume` 为真时委托 `applyItem`，返回**被吃掉的数量**（调用方用 `available - returned` 保留余量）。

**与上游的差异（javadoc 已写）**：① 返回 `int` 而不是 stack 对象（仓库任务层没有 `ItemStack`）；② 上游用 `ParticipantInfo` 写全队进度，本层不做 party 共享，交给平台事件层，与 `applyItem` 一致。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3214 tests / 0 failures / 0 errors / 0 skipped**，319 个测试类（基线 3210 +4，`TaskRetrievalTest.SubmitTest` 4 用例；另补 `-1` 数量、`null` 物品 id、不匹配物品三条断言）。
- 审核（真实执行）：`gemini-4-hydrogen-sonar` 只读审 `submitItem` + 测试 + 上游原文，**`VERDICT: PASS`**；4 条非阻断全部采纳（party 进度范围、负数/`null` id 用例、完成前置断言）。
- 写稿：glm-5.4 网关仍不可用，产品与测试由主 worker 直接编写。
- **未验证**：没有调用方（提交站方块/TileEntity 未移植、`canAcceptItem` 未接、背包槽位未接）；专服未启动；无画面产出。

### 12.82 编辑字段的统一校验（`EditFieldLimits`）

plan.md 阶段 9「所有编辑请求经服务端权限、对象版本和字段上限验证」的最后一块基础件。上游 BetterQuesting 对名称/描述等文本**没有任何长度校验**，所以这里没有可抄的常量；本类**不决定上限**，由调用方传入 `Limits(maxChars, allowLineBreaks)`，只把校验规则统一。

| 顺序 | 结果 | 条件 |
|---|---|---|
| 1 | `NULL_VALUE` | `value == null` |
| 2 | `BLANK` | `isBlank()`（空串或纯空白）——先于长度 |
| 3 | `TOO_LONG` | `length()` 超过上限（按 Java `char` 计，不按码点；含代理对的 emoji 占 2） |
| 4 | `CONTROL_CHARACTER` | 含 `< U+0020` 的字符，`allowLineBreaks` 为真时放行 `\n`/`\r`/`\t` |
| 5 | `OK` | — |

`Limits` 构造器拒绝 `maxChars < 1`；`limits == null` 抛 NPE。**已知边界（审核记录）**：`U+007F`（DEL）与 C1 控制符 `U+0080–U+009F` 目前不在拒绝范围，javadoc 只承诺 `< U+0020`；若主人要求把它们也挡在存档/网络之外，需要单独决策并改这里。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3224 tests / 0 failures / 0 errors / 0 skipped**，320 个测试类（基线 3214 +10，`EditFieldLimitsTest` 10 用例，含代理对计长、单独 `\r` 拒绝、顺序性）。
- 审核（真实执行）：`gemini-4-hydrogen-sonar` 只读审类 + 测试，**`VERDICT: PASS`**；两条非阻断（DEL/C1 未拒绝、代理对与 `\r` 用例缺失）——前者作为已知边界记录，后者已补测。
- 写稿：glm-5.4 网关仍不可用，产品与测试由主 worker 直接编写。
- **未验证**：没有调用方（编辑器/网络编辑请求未接，`EditVersionGuard` 与它尚未串联）；上游无对应实现，上限数值属待定的服务端策略；专服未启动；无画面产出。

### 12.83 提交站状态对象的槽位与 NBT 规则（`SubmitStationState`）

阶段 8「Submit Station」在纯逻辑侧的第二片。上游 `TileSubmitStation`（`BetterQuesting-master/src/main/java/betterquesting/blocks/TileSubmitStation.java`，449 行）里**不含平台类型**的那一半被抽成 `questing/station/SubmitStationState`：槽位常量、stack limit、玩家可用性、槽位可插入/可提取、`setup`/`reset` 与 NBT 读写。ItemStack 由平台层翻译成裸 compound 传入传出，本类不引用 `ItemStack`/`TileEntity`/`IItemTask`，任务判定的四个布尔（是否有物品任务、输入槽是否已占、任务是否已完成、任务是否接受该物品）由调用方预先算好。

| 上游成员 | `SubmitStationState` |
|---|---|
| `SLOT_INPUT/SLOT_OUTPUT/SIZE_INVENTORY/SLOTS_FOR_FACE` | `SLOT_INPUT`/`SLOT_OUTPUT`/`SLOT_COUNT`/`accessibleSlotsFromSide()`（每次返回新数组） |
| `isValidSlot` | `isValidSlot(int)`（静态） |
| `getInventoryStackLimit`：未 setup → 0；fluid → 1；item → 64；否则 0 | `inventoryStackLimit(hasFluidTask, hasItemTask)`，fluid 优先 |
| `isUseableByPlayer`：`(owner == null || player.equals(owner)) && distanceSq < 256` | `isUseableByPlayer(player, distanceSq)`，边界严格小于 |
| `isItemValidForSlot`：非输入槽 false；否则 `t != null && 槽空 && !complete && canAccept` | `isItemValidForSlot(slot, hasItemTask, inputOccupied, taskComplete, taskAccepts)`；`canInsertItem` 委托它 |
| `canExtractItem`：只有输出槽 | `canExtractItem(slot)` |
| `setupTask` 的「无效则 reset」 | `setup(owner, questId, taskId)`：任一无效 → `reset()` 并返回 false |
| `isSetup`：`owner != null && questID != null && taskID >= 0` | 同名同义 |
| `readFromNBT`/`writeToNBT` | 同名：`owner` 字符串（null 写 `""`）、`NbtUuid.UuidValueType.QUEST` 的高/低键、`task` int、`input`/`output` 空槽写空 compound |

**逐条复刻的上游怪点（测试都锁住了）**：① `reset()` 只清 owner/questID/taskID，**不清物品槽**；② `readFromNBT` 先装物品再解析 owner，owner 解析失败走 reset 后**已读到的物品槽仍然保留**。

**有意的 fail-safe 加固（javadoc 已写明，属偏离上游之处）**：上游 `convertLegacyId(getInteger("questID"))` 遇到负数会抛 `IllegalArgumentException` 把读档打断，这里 `catch` 后置空 quest 并走「未 setup → 清元数据」；`task`/`questID`/`owner` 的标签类型不符时按「缺失」处理（用 `NbtCompat`），而不是像上游那样让 `getInteger`/`getString` 直接 ClassCastException；`readFromNBT(null)` 清空全部状态。这些只在畸形存档路径上生效，正常存档行为与上游一致。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3260 tests / 0 failures / 0 errors / 0 skipped**，323 个测试类（基线 3224 +36，`SubmitStationStateTest` 的 Storage 6 / Access 15 / Nbt 15 三组）。
- 反转（真实执行，1/1 命中）：`isUseableByPlayer` 的 `distanceSq < USE_DISTANCE_SQ` 改成 `<=` → `distanceExactlyAtLimitIsNotUsable` FAILED，还原后全绿。
- 审核（真实执行）：glm-5.4 写稿（网关本轮恢复，仍有 429 重试），`gemini-4-hydrogen-sonar` 只读审两文件全文 + 上游节选 = **`VERDICT: PASS`**；4 条非阻断采纳 4 条：`isItemValidForSlot` 的 javadoc 补「未 setup 时调用方必须传 `hasItemTask == false`」、`writeDoesNotMutateStateAndReadDoesNotMutateInput` 改为比对副本的具体键值、owner 失败的用例改成从「已绑定」对象起读（否则无法证明是清除而非未写入）、补 `not-a-uuid` 与非字符串 owner 两个用例、补 `setOutput/outputTag` 的对称用例。
- **未验证**：没有调用方（`TileSubmitStation` 未移植，`BlockSubmitStation`/`ContainerSubmitStation`/`ISidedInventory` 未接，任务判定的四个布尔没有真实来源）；`getCompoundTag` 的畸形类型路径只有单元测试覆盖，未在真实存档上验证；专服未启动；无画面产出。

### 12.84 数值 NBT 窄化表的回归锁（`NbtNumbersTest`）

`api/util/NbtNumbers` 是 §5.3「MITE 数值 NBT 差异」的唯一窄化实现，被 30 多个类使用（属性类型、JSON 编解码、任务与奖励的 NBT 读取、队伍报文），但此前**没有任何直接测试**——只有 `NbtJsonCodecTest`/`TaskXPTest`/`TaskProgressableBaseTest` 的间接覆盖。本片只加测试，不改产品代码，把整张窄化表钉住：

| 源标签 | `readAsByte` | `readAsInt` | `readAsFloat` | `readAsDouble` |
|---|---|---|---|---|
| byte / short / int / long | 掩码截断（**不是符号扩展**）：short `0x1234` → `0x34`=52，int `0x12345678` → 120，long `0x…F0` → -16 | 低 32 位按补码重解释（long `0x…9ABCDEF0` → -1698898192） | 直接宽化 | 直接宽化 |
| float / double | `(int) Math.floor(x) & 255` | `(int) Math.floor(x)`：`-1.5` → -2（不是 -1），超出 int 范围**饱和**到 `MAX_VALUE`/`MIN_VALUE` | float 保持；double 转 float 丢精度（`1.9d` → `1.9f`，`Double.MAX_VALUE` → `+∞`） | double 保持；float 精确宽化 |
| NaN | `(int) NaN` = 0 → byte 0 | 0 | NaN | NaN |

另外锁住 `readAsNumber` 的「按源类型装箱、不窄化」（Byte/Short/Integer/Long/Float/Double，`1.9f` 经它读 double 必须是 `1.899999976158142` 而不是 `1.9`）、`isNumeric` 对 null/字符串/列表返回 false，以及非数值标签与 null 的异常类型（`IllegalArgumentException` / `NullPointerException`）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3282 tests / 0 failures / 0 errors / 0 skipped**，327 个测试类（基线 3260 +22，`NbtNumbersTest` 的 Numbers 4 / IntegralNarrowing 7 / FloatingPointNarrowing 8 / Rejections 3 四组）。
- 反转（真实执行，1/1 命中）：把 `readAsInt` 的 float 分支从 `(int) Math.floor(data)` 改成 `(int) data` → `negativeFloatFloorsDownNotTowardsZero` FAILED，还原后全绿。
- 审核（真实执行）：glm-5.4 写稿（网关 429 重试 3 次后成功），`gemini-4-hydrogen-sonar` 只读审实现 + 测试全文 = **`VERDICT: PASS`**；2 条非阻断采纳 2 条（补负向饱和 `Integer.MIN_VALUE` / `0x80000000 & 255 = 0` / `Double.MAX_VALUE → +∞` 与 NaN 用例；把「sign-extended」措辞改成「低 32 位按补码重解释」并改方法名），第 3 条（用十六进制浮点字面量代替 `(float) literal`）保留不改，因为强转表达式本身就是确定值且更易读。
- **未验证**：`NbtNumbers` 本身未被修改，因此没有「实现是否符合上游」的新证据——本片只证明「现有实现的行为被测试锁住」；真实存档里的极端数值（NaN/∞/超界）没有实际样本。

### 12.85 硬核生命的执行层（`HardcoreLifeService`）

§12.73 的 `HardcoreLives` 只做决策不碰数据库，§12.76 的 `ExtraLifeRules` 也只返回判定，两者因此都没有调用方。本片补上最小的执行层，把上游 `EventHandler` 里的两段代码接起来（上游位置：`onLivingDeath` 与 `onPlayerRespawn`）：

| 上游 | `HardcoreLifeService` |
|---|---|
| `onLivingDeath`：非 hardcore / 客户端 → 直接 return；玩家死亡 → `getLives` 后 `setLives(lives - 1)`（**总是写**，数据库自己把负数夹到 0） | `applyDeath(lives, playerId, hardcore)` → `OptionalInt`：非 hardcore 返回 empty **且零数据库访问**（上游连 `getLives` 的默认建档副作用都不发生）；hardcore 时读 → `HardcoreLives.onDeath` → **总是**写回 → 返回新值 |
| `onPlayerRespawn`：非 hardcore 或已征服末地 → return；否则读生命，`<=0` 分支决定删世界/封禁，`1` 与 `>1` 决定文本 | `planRespawn(lives, playerId, hardcore, conqueredEnd, singlePlayer, serverOwner)` → `Optional<RespawnPlan>`：被忽略时 empty 且零访问；否则只读不写，返回 `action` + 逐字 `message` + `lives`，并用 `kicksPlayer()/bansPlayer()/deletesWorld()` 把三个副作用判定收在一处 |

真正的踢人、封禁、删世界停机与聊天消息仍由平台层执行——本类只负责「读库 → 规则 → 写库或给计划」。**规则没有第二份实现**：生命扣减与文本全部来自 `HardcoreLives`。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3298 tests / 0 failures / 0 errors / 0 skipped**，330 个测试类（基线 3282 +16，`HardcoreLifeServiceTest` 的 Death 4 / Respawn 8 / Arguments 4 三组，含零访问断言与只读断言）。
- 反转（真实执行，1/1 命中）：把「总是写」改成「只在 `livesChanged` 时写」→ `hardcoreEnabledStillWritesWhenAlreadyZero` 与 `hardcoreEnabledClampsCorruptNegativeDataToZero` 两条 FAILED，还原后全绿。
- 审核（真实执行）：glm-5.4 写稿（网关 429 重试），`gemini-4-hydrogen-sonar` 只读审服务类 + 测试 + `HardcoreLives` 全文 = **`VERDICT: PASS`**；非阻断采纳 3 条（`@return` 的「clamped」改成「lower-clamped」并在测试注释里说明下界由 `HardcoreLives` 先夹、写入值本来就是 0；补 `getCalls` 断言；补 `singlePlayer=true 但非服主` 的封禁用例与 `message` 断言）。
- **未验证**：没有平台调用方（死亡/重生事件未接、`QuestSettings.HARDCORE` 开关未接、踢人/封禁/删世界未执行）；`LifeDatabase` 的上界夹取没有在本片的断言里出现（`HardcoreLives` 只夹下界）；专服未启动；无画面产出。

### 12.86 战利品展示报文的严格编解码（`LootClaimFrame`）

上游 `bq_standard/network/handlers/NetLootClaim` 的 `sendReward` 把 `title` 与 `rewards`（每个元素是 `BigItemStack` 的 compound）写进 payload 发给客户端，客户端据此打开 `GuiLootChest`。上游对标题长度、列表大小、元素类型一律不校验，畸形包会在 GUI 层炸掉。本片把这条报文做成不可变值对象 + 严格 NBT 编解码（阶段 8「Loot Chest」的网络面）：

| 项 | 行为 |
|---|---|
| 键名 | `"title"`（String 8）、`"rewards"`（List 9，元素 Compound 10），与上游一致；未知多余键在解码时忽略 |
| 上限（本仓库加固，上游没有） | `MAX_TITLE_CHARS = 128`（按 Java char）、`MAX_REWARDS = 54`（双箱格数）；`of` 超限抛 `IllegalArgumentException`，`decode` 超限返回 empty |
| 编码前校验 | `itemId` 为 null/空白、`amount < 0` 属调用方 bug → 抛 `IllegalArgumentException`，且**在写入任何键之前**完成校验（失败不留下半包） |
| 解码 fail-closed | null、缺键、`title` 非 String、`rewards` 非 List、列表超限、元素非 Compound、`itemId` 空白、`amount < 0`、任何 `RuntimeException` → `Optional.empty()` |
| 不可变性 | `of` 深拷贝入参、`rewards()` 返回不可修改列表且元素也是深拷贝、`writeToNBT` 从副本写出 |

**审核抓到的真实缺陷（R1 `VERDICT: BLOCK`，已修）**：`ItemTypeSpec.writeToNBT` 把 `spec.tags` **按引用**挂进输出 compound（详见 §12.34 修复 `RewardItem` 时的同类问题），`readFromNBT` 又直接持有源 compound 的 `"tag"` 子标签引用。因此最初只靠 `write→read` 做的「深拷贝」仍与调用方共享 NBT 树：修改入参 spec 的 tags、修改 `rewards()` 返回值的 tags、修改 `writeToNBT` 输出里的 `"tag"`、修改 `decode` 入参里的 `"tag"`，四种路径都能污染已构造的 frame。修复方式是在 `deepCopy`、`decode`、`writeToNBT` 三处显式 `copy()` 那个 compound（不在本片改 `ItemTypeSpec`，避免波及全部任务/奖励的既有测试——但它按引用写 tags 的行为仍是待单独处理的债务）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3334 tests / 0 failures / 0 errors / 0 skipped**，334 个测试类（基线 3298 +36，`LootClaimFrameTest` 的 Build 9 / RoundTrip 6 / DecodeRejections 12 / DefensiveCopies 9）。
- 反转（真实执行，2/2 命中）：① `decode` 的列表上限改成 `MAX_REWARDS + 1` → `oversizedRewardsListYieldsEmpty` FAILED；② 去掉 `deepCopy` 里的 tags `copy()` → `mutatingInputSpecTagsDoesNotAffectFrame`、`mutatingReturnedSpecTagsDoesNotAffectFrame`、`mutatingWrittenTagDoesNotAffectFrame` 三条 FAILED。两次均已还原并复测全绿。
- 审核（真实执行）：glm-5.4 写稿，`gemini-4-hydrogen-sonar` 只读审两文件 + `ItemTypeSpec` 全文：**R1 `VERDICT: BLOCK`**（tags 共享引用，见上）→ 修复并补 4 条隔离用例 + 2 条 id 畸形用例 + 2 条边界/未知键用例 + 原子性用例 → R2 复核 PASS。
- **未验证**：没有发送方与接收方（`NetLootClaim` 未移植、通道未注册、`GuiLootChest` 未移植）；上限数值 128/54 是本仓库约定，不是上游常量；专服未启动；无画面产出。

### 12.87 物品规格的值语义：`ItemTypeSpec` 自己分离 NBT 树

§12.86 的审核把「`ItemTypeSpec.writeToNBT` 按引用写 `tags`、`readFromNBT` 按引用持有源 `"tag"` 子标签」记为**独立债务**（当时只在 `LootClaimFrame` 内部补了三处拷贝）。本片把债务从根上清掉：

| 位置 | 改动 |
|---|---|
| `ItemTypeSpec.writeToNBT` | `setTag("tag", (NBTTagCompound) tags.copy())`；`tags == null` 仍写一个新的空 compound |
| `ItemTypeSpec.readFromNBT` | 读到 compound 时 `getCompoundTag("tag").copy()`；缺失/非 compound 仍赋新的空 compound |
| `LootClaimFrame` | `decode` 的 `spec.tags.copy()`、`deepCopy` 里的 `copy.tags.copy()`、`writeToNBT` 的 `deepCopy(spec)` 全部删除（`deepCopy` 仍为 `of`/`rewards()` 克隆值字段）；三处注释改成「由 `ItemTypeSpec` 分离」 |
| `LootEntry.readFromNBT` | 不再对 list 元素 `copy()`，直接传 `element` |
| `RewardItem.writeToNBT` / `RewardChoice.writeToNBT` | 删掉 `element.setTag("tag", element.getTag("tag").copy())` 的补丁，javadoc 同步 |

这是相对 vanilla `NBTTagCompound#setTag` / `getCompoundTag` 引用语义的**有意偏离**：`ItemTypeSpec` 自称纯值类型，而全仓 4 个调用方此前都在为它写防御性拷贝。改完以后读写两侧都不再与调用方共享 NBT 树，`tags == null`、缺失键、非 compound、`meta` 负数归一化、`OreDict` 防御读、`Count`/`Damage` 宽度、`writeToNBT` 返回原 `nbt` 全部不变。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3338 tests / 0 failures / 0 errors / 0 skipped**，335 个测试类（基线 3334 +4，`ItemTypeSpecTest.AliasingTest` 的写侧分离、读侧分离、嵌套 compound 深拷贝、两次写互不影响）。
- 反转（真实执行，11/11 命中）：把 `ItemTypeSpec` 两处 `copy()` 还原成引用语义 → `ItemTypeSpecTest.AliasingTest` 4 条、`LootClaimFrameTest.DefensiveCopies` 5 条、`RewardItemTest`/`RewardChoiceTest` 各 1 条共 11 条 FAILED（说明调用方拷贝删掉后隔离性确实由根修复承担），已还原并复测全绿。
- 审核（真实执行）：glm-5.4 写稿，`gemini-4-hydrogen-sonar` 只读审 diff + 上游 `BigItemStack` 原文 = **`VERDICT: PASS`**；两条非阻断均采纳（`LootClaimFrame.writeToNBT` 里已多余的 `deepCopy(spec)` 去掉；`readFromNbtDetachesTagsFromTheSource` 的 `"added"` 用不同值断言）。
- **未验证**：这些都是编解码值语义，没有平台调用方需要验收；专服未启动；无画面产出。

**顺带发现（未改，另开批次）**：MITE 的 `getCompoundTag` 在键缺失时返回一个**未挂到父节点**的新 compound，`x.getCompoundTag("k").set…` 这种依赖副作用的写法不会写回。本片新测试时踩到过一次，全仓是否有同类写法值得单独排查。

### 12.88 提交站 tick 的平台无关决策（`SubmitStationPump`）

上游 `TileSubmitStation.updateEntity()`（248-314 行）除了槽位与 NBT（已由 §12.83 的 `SubmitStationState` 覆盖）以外，还有三块纯判定：10 tick 节流 + owner 门 + 每 20 tick 清任务缓存、提交分支、tick 尾部。本片把它们抽成无平台类型的 `SubmitStationPump`（`questing/station/`），与 `TaskRetrieval.submitItem` 串起来就是完整的提交链路：

| API | 上游位置 | 内容 |
|---|---|---|
| `plan(clientSide, setup, editMode, totalWorldTime, ownerPresent, questPresent, taskPresent, inputPresent, outputPresent, canAccept)` | 249-289 | 门控（SKIP）→ `refreshQuestCache = wtt % 20 == 0`（只在 10 tick 到点且 owner 存在后计算）→ 四项前置（IDLE）→ `canAccept ? SUBMIT : MOVE_TO_OUTPUT`；`canAccept` 在 IDLE/SKIP 时被忽略 |
| `afterSubmit(taskComplete, inputChanged)` | 270-285 | 完成 → reset+广播+needsUpdate 三者同真；否则只有 `needsUpdate = inputChanged` |
| `postTick(needsUpdate, questPresent, questCachePresent, taskPresent, taskComplete)` | 292-312 | `markQuestDirty = needsUpdate && q != null && qc != null`；`resetStation = broadcast = taskPresent && taskComplete` |

**锁进代码的三个上游怪点**（都在类 javadoc 里写明）：

1. 缓存重置（253 行）在 owner 判定之后，所以无 owner 的站在 20 的倍数上也不刷新；
2. `reset()`（271、301 行）清元数据但**不清物品槽**，与 `SubmitStationState.reset()` 的怪点一致；
3. SUBMIT→完成 的路径上，`afterSubmit` 已经在 271-281 行 reset + 广播一次，同一 tick 的尾部（300-312 行）因为 `t.isComplete(owner)` 仍为真会**再 reset 一次、再广播一次**；重复是上游真实行为，测试用 `submitCompletionTicksTwice` 系列锁定，不允许「优化」掉。

**接线期必须注意的一条**（javadoc 已写）：SUBMIT 完成时调用方先 `reset()`，`questID` 已被清空，上游 296 行把清空后的值传给 `qc.markQuestDirty(questID)`，因此**完成那次 tick 的脏标记实际上是丢的**。平台层若希望补上，必须保留 reset 之前的 `questID` 快照；本类只回答「该不该标记」。

负数 world time 用 Java `%` 原样计算（`-10 % 10 == 0` 算到点、`-30 % 20 == -10` 不刷新），javadoc 只声称「与上游表达式一致」，不声称运行时等价。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3399 tests / 0 failures / 0 errors / 0 skipped**，342 个测试类（基线 3338 +61：`SubmitStationPumpTest` 的 Gates / Refresh / Steps / AfterSubmit / PostTick / Boundaries / ValueSemantics 七组）。
- 反转（真实执行，3/3 命中）：① 把 `refresh` 计算挪到 owner 判定之前 → `missingOwnerDoesNotRefreshEvenOnMultipleOf20` 失败；② 去掉 `postTick` 的 `taskPresent &&` → 5 条失败；③ 去掉 `needsUpdate &&` → 4 条失败。三次均已还原并复测全绿。
- 审核（真实执行）：glm-5.4 写稿（两轮，第二轮补 tick 尾部），`gemini-4-hydrogen-sonar` 只读审完整 diff + 上游 `updateEntity` 原文 = **`VERDICT: PASS`**；三条非阻断全部采纳（类注释 Two→Three、补 `questID` 生命周期 caveat、测试名改用 `…Skips` 并修末行缩进）。
- **未验证**：没有平台调用方（`TileSubmitStation`/`BlockSubmitStation`/容器/GUI 均未移植），`canAcceptItem`/`submitItem`/`isComplete`/`getQuest`/`playerQuests` 全部未接线；专服未启动；无画面产出。

### 12.89 生命命令的纯逻辑（`LivesCommand`）

上游 `/bq_admin lives [add|set|max|default] <value> [username|uuid]`（`QuestCommandLives.runCommand`，57-156 行）除了写库/写设置/发包以外，全部是纯判定。本片把它抽成 `questing/commands/LivesCommand`，与 §12.85 的 `HardcoreLifeService`、§12.65 的 `QuestCommandRouter` 拼起来，生命这条线的参数面就齐了：

| API | 上游 | 内容 |
|---|---|---|
| `parse(action, valueText, targetGiven)` | 62-77、104、145、149、154 | 四个动作大小写不敏感（`lives` 本身不是动作，会被拒绝）；`Integer.parseInt` 的失败面（null/空白/小数/溢出）全部 `Optional.empty()`；`SET`/`MAX`/`DEFAULT` 取 `max(1, v)`，**`ADD` 不夹取** |
| `Invocation` | 79-92、106-144 | `action` / `scope`（无 username → `ALL`，只覆盖在线玩家；有 → `PLAYER`，可离线，上游仍写库只跳过同步）/ `value` / `writesLives` / `writesSetting` / `syncsLives` |
| `message(invocation, playerName, livesAfter)` | 83-153 | 八条消息键与参数：SET 的 `set_player`(name,value)/`set_all`(value)、ADD 的 `add_player`(value,name,lives)/`remove_player`(abs,name,lives)/`add_all`(value)/`remove_all`(abs)、`max`(value)、`default`(拼接键) |

**两条上游怪点原样保留并被测试锁定**：

1. `default` 的消息键是 `"betterquesting.cmd.lives.default" + value`（字符串拼接、没有参数），因此游戏里永远匹配不到 lang 条目；本仓库照抄，javadoc 标明是上游笔误、修它需要在接线批次里作为「有意偏离」单独登记。
2. `ADD` 负值用 `Math.abs(value)` 报告数量，`Integer.MIN_VALUE` 取绝对值后仍是负数；不扩宽 `long`、不特判，与上游一致。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3439 tests / 0 failures / 0 errors / 0 skipped**，347 个测试类（基线 3399 +40：`LivesCommandTest` 的 Parse / Clamp / ScopeAndFlags / Messages / Boundaries 五组）。
- 反转（真实执行，1/1 命中）：`remove_player`/`remove_all` 的参数从 `Math.abs(value)` 改成 `value` → `addPlayerNegativeReportsAbsoluteValue` FAILED，还原后全绿。
- 审核（真实执行）：glm-5.4 写稿，`gemini-4-hydrogen-sonar` 只读审 diff + 上游原文 = **`VERDICT: PASS`**；两条非阻断，采纳 1 条（补 `add -0`… 即 `ADD ALL 0` 走 `add_all` 的对称用例），另 1 条（`message(null,…)` 显式 `requireNonNull`）未采纳——契约已写「must not be null」，NPE 已足够。
- **未验证**：没有平台调用方（`BQ_CommandAdmin` 未移植、`LifeDatabase`/`QuestSettings`/`NetLifeSync` 未接），专服未启动；无画面产出。

### 12.90 观察站的入口链（`TaskRetrieval.retrieveItems` + `ObservationStationPump`）

上游还有一条「不取走物品」的检测入口，观察站与登录扫描都走它。本片把这条链的两端补上：

| 位置 | 上游 | 内容 |
|---|---|---|
| `TaskRetrieval.retrieveItems(player, itemId, meta, damageable, oreDictMatch, tags, available)` | `TaskRetrieval.java:252-263` | `if (consume) return 0; return applyItem(...)`：**只在 `consume == false` 时**工作，与 `submitItem`（只在 `consume == true`）互补；复用 `applyItem`，没有第二份计数实现。返回值是**计入的数量**（上游返回 `void` 且从不执行 consumer），调用方不得当「移除量」用 |
| `ObservationStationPump.shouldScan(ownerPresent, editMode, worldPresent, clientSide, totalWorldTime)` | `TileObservationStation.java:43-46` | 五门短路（owner → 编辑模式 → world 非空 → 非客户端 → `% 20 == 0`）；Java `%` 原样，负数不修正 |
| `shouldDispatch(itemsPresent, fluidsPresent)` | 85 行 | `!(items.isEmpty() && fluids.isEmpty())` |
| `dispatchItemTasks(itemsPresent)` / `dispatchFluidTasks(fluidsPresent)` | 98、101 行 | `!isEmpty()` 那半；`instanceof IItemTask/IFluidTask` 与迭代顺序（数据库顺序）留给调用方 |

**两条已知差异写进 javadoc，不假装复刻**：

1. 上游 `Detector` 在非 consume 模式下会把「部分填充」的计数**清零**（`TaskRetrieval.java:309-325`），所以上游观察站是「当下在场物品」的快照；`applyItem` 没有这个重置（§12.48 已声明），因此 `retrieveItems` 现在是只增不减。接真实观察站 tile 前必须决定：调用方做重置，还是扩展 `applyItem`。
2. 玩家离线（上游 `getPlayerByUUID` 返回 null）与 `questDB == null` 是第六、第七道门，本类不建模，由调用方检查——`shouldScan` 为真不等于可以分发。

实际观察站接线及批量 `retrieveItems` 快照见 §12.144。单物品入口沿用本节的增量语义。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3477 tests / 0 failures / 0 errors / 0 skipped**，353 个测试类（基线 3439 +38：`TaskRetrievalTest.RetrieveItemsTest` 与 `ObservationStationPumpTest`）。
- 反转（真实执行，1/1 命中）：把 `retrieveItems` 的 consume 门从 `if (consume)` 反过来 → `RetrieveItemsTest` 至少 8 条 FAILED（含 `consumeEnabledNeverCountsAnything`、`agreesWithApplyItemForTheSameInputs`），还原后全绿。
- 审核（真实执行）：glm-5.4 写稿，`gemini-4-hydrogen-sonar` 只读审 diff + 上游两处原文 = **`VERDICT: PASS`**；两条非阻断：两个 `dispatch*` 是恒等函数（保留，作为与上游逐行对应的命名点，测试锁的就是这一面）、一条测试名与实际断言不符（已改名 `countsItemsAndStopsCountingOnceComplete`）。
- **未验证**：没有平台调用方（`TileObservationStation`/`BlockObservationStation` 未移植，相邻方块扫描、`ParticipantInfo`、`questDB.filterKeys` 均未接），流体侧 `IFluidTask.retrieveFluids` 完全未移植；专服未启动；无画面产出。

### 12.91 战利品数据库编辑/导入报文的判定与信封（`LootDatabaseSync`）

上游 `bq_standard` 有两个「整库覆盖」频道：`NetLootSync`（`bq_standard:loot_database`）与 `NetLootImport`（`bq_standard:loot_import`）。两者除了拒绝日志的动词、以及成功后是否打一条 INFO 之外完全同构。本片把这段抽成 `network/loot/LootDatabaseSync`，接在 §12.75（组存储）、§12.77（箱子元数据）、§12.86（展示报文）之后：

| API | 上游 | 内容 |
|---|---|---|
| `decide(kind, sender, payload)` | `NetLootSync.onServer` / `NetLootImport.onServer` | 判定顺序与上游逐行一致：`kind`/`sender` 为 null → `IGNORE`；`!serverPresent` → `IGNORE`（**即使不是 OP 也不发消息**，上游先 `return` 再查权限）；`!operator` → `REJECT_NOT_OPERATOR`（逐字 WARN + `\u00a7c` 聊天）；信封缺 `"data"`/非 compound → `REJECT_BAD_PAYLOAD`；否则 `APPLY_AND_BROADCAST`，只有 `EDIT` 才带 `Player <name> edited loot chests` 的 INFO |
| `encode(registry)` | `sendSync` | 每次从 registry 重新 `writeToNBT(new NBTTagCompound(), null)`，不缓存；广播（`sendSync(null)`）与单人同步（`sendSync(player)`）共用同一个信封 |
| `apply(registry, payload)` | 服务端/客户端共同的 `readFromNBT(data, false)` | 整库替换；信封畸形时返回 `false` 且**完全不动** registry |

**两处偏离/边界都被 javadoc 与测试锁定**：

1. 上游 `data.getCompoundTag("data")` 对缺失键返回一个**空** compound，随后 `readFromNBT(empty, false)` 会 `reset()` 掉整库再把空库广播给所有人——一个畸形包就能让 OP 清空战利品数据库。本仓库改为 `REJECT_BAD_PAYLOAD`，不动库、不广播。
2. 但**空的 `{"data":{}}` 仍是合法信封**（等价于「清库」），因为这是 `readFromNBT(..., false)` 的替换语义、也是 OP 的正当操作；测试 `applyEmptyGroupsClearsRegistry` 把这个行为固定住，防止有人顺手把「空数据」也当成畸形拒掉。

**客户端共用同一套 fail-closed**：上游 `onClient` 收包后直接 `readFromNBT(..., false)` 并置 `updateUI = true`；本仓库的 `LootRegistry` 没有 `updateUI` 字段（§12.75 审核时已记），所以 `apply` 返回 `true` 时由平台层自行刷新，且畸形广播包同样保留旧库而不是清空——这条偏离已写进 `apply` 的 javadoc。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3510 tests / 0 failures / 0 errors / 0 skipped**，358 个测试类（基线 3477 +33：`LootDatabaseSyncTest` 的 `DecideGatingAndMessages` 12 / `DecideMalformedEnvelope` 4 / `Encode` 5 / `Apply` 11 / `DecidePurity` 1）。
- 反转（真实执行，3/3 命中）：① 把信封检查提到权限检查之前 → `nonOperatorIsRejectedBeforePayloadIsInspected` FAILED；② `apply` 改用 `readFromNBT(..., true)` → `applyReplacesWholeRegistry` 与 `applyEmptyGroupsClearsRegistry` FAILED。两处均已还原并复测全绿。
- 审核（真实执行）：glm-5.4 写稿（`opencode` 1.19.6 + 本机 agent2api 网关），`gemini-4-hydrogen-sonar` R1 **`VERDICT: BLOCK`**——`decideDoesNotMutateRegistry` 断言的是一个从未传入被测方法的局部 `LootRegistry`，恒真；已删除该用例，并采纳其余 3 条非阻断（去掉重复断言、`Apply` 补 `NBTTagList` 型 `"data"`、`applyDoesNotMutatePayload` 改整串比较）与 2 条 javadoc 补充；R2 **`VERDICT: PASS`**，R2 的 2 条非阻断（`decideDoesNotMutatePayload` 加整串比较、空信封用例补消息断言）也已采纳。
- **未验证**：没有频道注册与调用方（`NetLootSync`/`NetLootImport`/`PacketSender` 均未移植），`LootRegistry` 的真实收发未接线；专服未启动；无画面产出。

只读生产频道及联机验证见 §12.144。

### 12.92 任务编辑报文的严格编解码（`QuestEditPayload` + `QuestEditCodec`）

上游 `betterquesting:quest_edit`（`NetQuestEdit`）是编辑器的整条写路径：四个动作 `EDIT=0` / `DELETE=1` / `COMPLETE=2` / `CREATE=3`，三个键面 `"data"`（条目 list）、`"questIDs"`（id list）、`"state"`（布尔）。本片只做**线格式**，不做服务端执行（`editQuests`/`deleteQuests`/`completeQuests`/`createQuests` 的副作用仍在平台层）：

| API | 上游 | 内容 |
|---|---|---|
| `QuestEditPayload(action, entries, questIds, complete)` | `writeQuestList` / `request*` | 值对象：`Entry`（可空 id + 可空 config，双向深拷贝）、不可变列表；构造器按 action **静默规范化**不适用字段（非 EDIT/CREATE 清 entries、非 DELETE/COMPLETE 清 ids、非 COMPLETE 强制 `false`），javadoc 说明理由 |
| `QuestEditCodec.encode(payload)` | 四个 `request*` | 与上游逐键一致：空集合 → `Optional.empty()`（上游「不发包」）；EDIT/CREATE 只写 `action`+`data`，DELETE/COMPLETE 只写 `action`+`questIDs`，只有 COMPLETE 写 `state` |
| `QuestEditCodec.decode(payload)` | `onServer` 的读取面 | fail-closed：action 缺失/非数值/越界、`data`/`questIDs` 非 list、元素非 compound、`config` 非 compound、`questIDHigh`/`questIDLow` 缺失或非数值、`state` 非 byte 全部 `Optional.empty()`；空 list 与未知多余键放行 |

**两处比上游更严格，而且这两处正是收紧的价值所在**（javadoc 明确列出，不含「不改变上游行为」的错误断言）：

1. `COMPLETE` 缺 `state` 或 `state` 非 byte 时，上游 `getBoolean` 读成 `false` → `completeQuests` 走 `quest.resetUser(playerID, true)`，**一个畸形包就把玩家进度清零**；本仓库拒绝该包。
2. `EDIT` 条目的 `config` 非 compound 时，上游 `getCompoundTag` 返回空 compound → `quest.readFromNBT(空)`，**用空配置覆盖任务**；本仓库拒绝该包。
3. 其余畸形形状（`data`/`questIDs` 缺失或非 list、元素非 compound）在上游本来就是空循环或 `ClassCastException`，属于真正的 no-op。

另外，`readEntries` 现在区分两种「没有 id」：**两个 id 字段都不存在** → `questId() == null`（上游 CREATE 的「由服务端生成新 id」形状）；**只有一半存在或非数值** → 直接拒绝（半残 id 不等于省略 id）。EDIT 的 `null` id 如何处置仍由调用方决定。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3556 tests / 0 failures / 0 errors / 0 skipped**，364 个测试类（基线 3510 +46：`QuestEditCodecTest` 的 `Encode` 10 / `RoundTrip` 4 / `Malformed` 14 / `DefensiveCopy` 4 / `Boundary` 3 / `ReviewFollowUps` 11）。
- 反转（真实执行，4 组命中）：① `Entry` 构造器与 `config()` 去掉 `copy()` → 2 条 DefensiveCopy 用例 FAILED；② `decode` 的 action 越界检查改成 `.orElse(Action.EDIT)` → `outOfRangeActionIsRejected` FAILED（该用例原本没有带合法 `data`，本轮已改成携带合法 `data`，否则它只会被 `data` 校验挡住而恒真）；③ 去掉半残 id 判定改回 `tryReadId(...).orElse(null)` → 3 条半残 id 用例 FAILED。均已还原复测全绿。
- 审核（真实执行）：glm-5.4 写主类；写稿工具产出的测试文件被写坏（路径大小写错误 `betterQuesting` + 语法残缺），已删除并用 deepseek-v4.1-flash 重写测试。`gemini-4-hydrogen-sonar` R1 **`VERDICT: BLOCK`**：① 构造器没有兑现「不适用字段为空」的 javadoc 承诺；② 类注释错误声称「收紧不改变上游会执行的动作」（实际会阻止上面两类真实副作用）。两条都已修，另采纳 4 条非阻断（半残 id 拒绝、`encode(null)`、编码侧隔离用例、DELETE 的不可变用例与 doc 对齐）。R2 **`VERDICT: PASS`**。
- **未验证**：没有频道注册与调用方（`NetQuestEdit`/`PacketSender`/`QuestDatabase` 均未接线），四个动作的服务端执行语义（含 `completeQuests` 的 `resetUser` / 任务补全顺序）不在本片范围；专服未启动；无画面产出。

### 12.93 提交站编辑报文的编解码与判定（`StationEditPayload` / `StationEditCodec` / `StationEditRouter`）

上游 `betterquesting:station_edit`（`NetStationEdit`）是提交站/观察站「把某个任务绑定到方块」的写路径：`RESET=0`（清空）、`SETUP=1`（绑定 quest + task）。本片把线格式与判定抽出来，方块解析与 `setupTask`/`reset` 仍留在平台层：

| API | 上游 | 内容 |
|---|---|---|
| `StationEditPayload` | `resetStation` / `setupStation` | 值对象（action / questId / taskId / x / y / z）；RESET 静默规范化（`questId == null`、`taskId == 0`），SETUP 的 `questId` 非 null（null → NPE） |
| `StationEditCodec.encode` | 两个 `request*` | RESET 只写 `action` + 三坐标；SETUP 另写 `questIDHigh`/`questIDLow` 与 `taskID` |
| `StationEditCodec.decode` | `onServer` 的读取面 | fail-closed：action 缺失/非数值/越界、三坐标任一缺失或非数值、SETUP 的 id 半残/非数值或 `taskID` 缺失/非数值全部 `Optional.empty()`；未知多余键忽略，RESET 包里多余的 id/taskID 也忽略 |
| `StationEditRouter.decide(payload, usable, questAndTaskResolved, unlockedAndComplete)` | `onServer` 分支 | `null`/不可用 → `IGNORE`；`RESET` → `RESET`（不看后两个布尔）；`SETUP` 且 quest/task 未解析 → `IGNORE`；`SETUP` 且已解析 → `SETUP`，`warnSuspicious = !unlockedAndComplete` |

**三处必须写清的行为**（javadoc 与测试都锁定）：

1. **坐标缺失在上游会静默变成 0**：`payload.getInteger("tilePosX")` 缺键给 0，等于把包指向 `(0,0,0)` 的方块；本仓库改为拒绝。数值宽度仍按上游 `getInteger` 语义窄化（byte/short/long 都收）。
2. **`warnSuspicious` 不是拒绝**：上游打 `SuspiciousPackets` 警告之后**仍然** `setupTask`；调用方必须先记警告再执行，不能把 flag 当成禁止条件。`unlockedAndComplete` 由调用方把 `isUnlocked` 与 `isComplete` 合并成一个布尔传入，因此日志只能写「locked or incomplete」。
3. **`usable` 的门槛与上游一致**：方块存在、类型是 `TileSubmitStation`、`isUseableByPlayer` 通过——这三件都在平台层解析（§12.83 的 `SubmitStationState` 已有对应的 owner/距离判定），本类不碰 world。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3588 tests / 0 failures / 0 errors / 0 skipped**，370 个测试类（基线 3556 +32：`StationEditCodecTest` 的 `Encode` 3 / `RoundTrip` 2 / `Malformed` 9 / `Boundary` 2 / `ReviewFollowUps` 9，与 `StationEditRouterTest` 7）。
- 反转（真实执行，5 条命中）：① `readInt` 对缺失/非数值改成返回 0 → `missingCoordinateIsRejected`、`nonNumericCoordinateIsRejected`、`setupMissingTaskIdIsRejected` FAILED；② 去掉 Router 的 `!questAndTaskResolved → IGNORE` → `setupWithMissingQuestOrTaskIsIgnored`、`warnSuspiciousIsNeverTrueForResetOrIgnore` FAILED。均已还原复测全绿。
- 审核（真实执行）：glm-5.4 写全部三文件与测试；`gemini-4-hydrogen-sonar` R1 **`VERDICT: BLOCK`**（类注释声称 `questId` 永不为 null，与构造器对 RESET 的规范化矛盾）→ 修正不变量并采纳 8 条非阻断（构造器 NPE/规范化、非数值 `taskID`、非数值 id 字段、缺 X/Z、数值宽度窄化、`decode` 不改入参、测试变量改名）→ R2 **`VERDICT: PASS`**，两条纯排版建议也已修。
- **未验证**：没有频道注册与调用方（`NetStationEdit`/`PacketSender`/`TileSubmitStation` 未接线），`setupTask`/`reset` 的真实副作用与 `SuspiciousPackets` 日志未执行；专服未启动；无画面产出。

### 12.94 任务设置同步报文的信封与判定（`SettingSync`）

上游 `betterquesting:setting_sync`（`NetSettingSync`）承载**整份任务设置**：客户端 `requestEdit` 把 `QuestSettings.writeToNBT` 的结果塞进 `"data"`，服务端判定后 `readFromNBT(data)` + 标脏 + 广播。本片只做信封与判定，设置内容对我们是**不透明 compound**（不解析任何设置键）：

| API | 上游 | 内容 |
|---|---|---|
| `encode(settings)` | `requestEdit` / `sendSync` | `"data"` 信封，`copy()` 取快照；请求、单人回弹、全体广播共用同一个信封 |
| `decode(payload)` | `onClient`/`onServer` 的 `getCompoundTag("data")` | `null`/缺键/非 compound → empty；返回 detached 副本 |
| `decide(sender, payload)` | `onServer` | null sender → `IGNORE`；非 OP → `REJECT_NOT_OPERATOR`（逐字 `Player <name> (UUID: <uuid>) tried to edit settings without OP permissions!`，**没有聊天消息**）+ `resyncSender=true`；信封畸形 → `REJECT_BAD_PAYLOAD`；否则 `APPLY_AND_BROADCAST`（上游成功后无日志，所以本类也不返回 INFO） |

**两条容易接错的地方**（javadoc + 测试锁定）：

1. 非 OP 的处置是「**只把当前设置回弹给该玩家**」，不是静默丢弃，也不是发聊天；`Outcome.resyncSender` 就是这条。若平台层把 `REJECT_NOT_OPERATOR` 当纯拒绝处理，客户端的设置面板会一直停在过期值。
2. 上游 `getCompoundTag("data")` 缺键返回空 compound，`QuestSettings.readFromNBT(空)` 会把**全服设置恢复默认**并广播出去——一个畸形包就能重置设置。本仓库改为拒绝；但空的 `{"data":{}}` 仍是合法写入（OP 主动恢复默认），`operatorAcceptsEmptySettingsCompound` 固定这个边界。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3610 tests / 0 failures / 0 errors / 0 skipped**，372 个测试类（基线 3588 +22：`SettingSyncTest` 的 `EncodeDecode` 12 / `Decide` 10）。
- 反转（真实执行，5 条命中）：① `decode` 去掉 compound 类型检查（只判 null）→ `decodeRejectsMissingData`、`decodeRejectsNonCompoundData`、`operatorWithMissingDataIsRejectedSilently`、`operatorWithNonCompoundDataIsRejectedSilently` FAILED；② `decide` 把信封校验提到权限检查之前 → `nonOperatorIsRejectedEvenForNullPayload` FAILED。均已还原复测全绿。
- 审核（真实执行）：glm-5.4 写 `SettingSync`，deepseek-v4.1-flash 写测试（GLM 那一轮渲染超时只写出主类）；`gemini-4-hydrogen-sonar` **一轮 `VERDICT: PASS`**，3 条非阻断全部采纳（补 `decide(op, null)` 用例、嵌套 compound 的编码/解码隔离各一条、类注释补 `decode` 一步）。
- **未验证**：没有频道注册与调用方（`NetSettingSync`/`PacketSender`/`QuestSettings` 未接线）；专服未启动；无画面产出。

只读频道的生产接线与后续验证见 §12.136。

### 12.95 任务增量同步报文的请求与合并策略（`QuestSyncRequest` / `QuestSyncRequestCodec` / `QuestSyncMerge`）

上游 `betterquesting:quest_sync`（`NetQuestSync`）有两个方向：客户端 `requestSync` 请求一段任务数据，服务端 `sendSync` 回包并用 `merge`/`resetCompletion` 决定客户端如何应用。本片只做**请求面**与**合并布尔代数**，回包构造与客户端写入数据库留给平台层：

| API | 上游 | 内容 |
|---|---|---|
| `QuestSyncRequest(getConfig, getProgress, requestIds[, idsSpecified])` | `requestSync` | 值对象；`idsSpecified == false` 表示线上没有 `requestIDs` 键（请求全库） |
| `QuestSyncRequestCodec.encode/decode` | `requestSync` / `onServer` 的读取面 | 两个 flag 总是写 byte；`requestIDs` 只在 `idsSpecified` 时写（含空 list）；decode 对 flag 缺失/非 byte、`requestIDs` 非 list、元素非 compound、id 缺 High/Low 全部 fail-closed |
| `QuestSyncMerge.mergeFlag(config, idsProvided)` | `sendSync` 的 `!config || questIDs != null` | 服务端回包的 merge 标志 |
| `QuestSyncMerge.clearsBeforeApply(merge)` | `onClient` 的 `if (!merge) clear()` | 应用前是否清库 |
| `QuestSyncMerge.mergesProgress(merge, resetCompletion, integratedServer)` | `onClient` 的 `readProgressFromNBT(..., !resetCompletion && (merge \|\| isIntegratedServerRunning()))` | 进度是合并还是覆盖 |
| `QuestSyncMerge.sendsNothing(config, progress, idsProvided, idsEmpty)` | `sendSync` 的早退 | `(!config && !progress) \|\| (idsProvided && idsEmpty)` |

**一条被审核抓出来的真实语义错误（本片差点做错）**：空 `requestIDs` 列表**不等价于**「请求全部」。上游客户端在集合非 null 时就写这个键，服务端 `questIDs != null && questIDs.isEmpty()` 会**直接不发包**；只有键**缺失**才是「请求全库」。因此 `QuestSyncRequest` 保留 `idsSpecified` 标志：`decode` 把「缺键」解成 `requestsEverything()`，把「空 list」解成显式空限制（`idsSpecified == true`、零 id），`encode` 也只在 `idsSpecified` 时写该键（包括空 list）。若照最初实现把空 list 当「全部」，一个「请求 0 个任务」的包会被静默升级成全服任务同步。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3637 tests / 0 failures / 0 errors / 0 skipped**，376 个测试类（基线 3610 +27：`QuestSyncRequestCodecTest` 的 `Encode` 4 / `Decode` 8 / `Malformed` 10，`QuestSyncMergeTest` 5）。
- 反转（真实执行，2 条命中）：`mergeFlag` 改成 `!config` → `mergeFlagTable` FAILED；`mergesProgress` 去掉 `!resetCompletion` → `mergesProgressTable` FAILED。均已还原复测全绿。
- 审核（真实执行）：glm-5.4 写全部五文件（自称用真实 jar + JUnit 跑过 25/25，仍由本 run 用 gradle 复核）；`gemini-4-hydrogen-sonar` **R1 `VERDICT: BLOCK`** 两条：① 空 `requestIDs` 语义与上游相反且 javadoc 失实；② `sendsNothing` 真值表有 2 组重复、2 组合缺失。两条都已修（`idsSpecified` 标志、javadoc 改写、补空 list 往返用例、补缺失组合），修复后全量 3637/0 实测通过。
- **未验证**：没有频道注册与调用方（`NetQuestSync`/`PacketSender`/`QuestDatabase` 未接），回包的 `data`/`merge`/`resetCompletion` 构造与客户端 `readProgressFromNBT` 调用不在本片；专服未启动；无画面产出。

### 12.96 队伍同步报文的请求、回包与纯判定（`PartySync*`）

上游 `betterquesting:party_sync`（`NetPartySync`）是队伍配置的唯一同步通道，此前只有队伍「动作」报文（§12.70）与服务端分发（§12.72），配置同步完全没做。本片补上请求面、回包面与三条判定，`PartyManager` 的真实读写、频道注册与发包仍在平台层：

| API | 上游 | 内容 |
|---|---|---|
| `PartySyncRequest(partyIds, idsSpecified)` | `requestSync` | 值对象；构造器与 `partyIds()` 都做防御拷贝；`everything()` = 线上没有 `partyIDs` 键 |
| `PartySyncRequestCodec.encode/decode` | `requestSync` / `onServer` | 只在 `idsSpecified` 时写 `"partyIDs"` int 数组（**空数组也写**）；decode 对 null、非 11 号 int 数组 fail-closed；缺键 → `everything()`，空数组 → 显式空限制 |
| `PartySyncPayload` / `PartySyncEntry` | `sendSync` | 每条 = `partyID` + 不透明 `config` compound（进出深拷贝）；`of(entries, idsProvided)` 服务端用，`fromWire(entries, merge)` 解码侧用 |
| `PartySyncPayloadCodec` | `sendSync` / `onClient` | `"data"` list + `"merge"` byte，总是写；decode 六处整包拒绝 |
| `PartySyncRules` | `sendSync` / `onClient` | `sendsNothing` / `mergeFlag` / `clearsBeforeApply` |

**两条必须接对的地方**（javadoc + 测试锁定）：

1. **缺键 ≠ 空数组**：`partyIDs` 缺失 = 请求全部队伍（回包 `merge=false`，客户端先 `reset()` 清库重灌）；空数组 = 服务端 `partyIDs.length == 0` 提前返回、**一个包都不发**。把空数组折叠成「全部」会让一个「什么都不发」的请求变成全量清库。
2. **解码整包 fail-closed**：`merge` 必须 byte、`data` 必须 list、元素必须 compound、元素必须有数值型 `partyID`、必须有 compound 型 `config`。上游对缺 `partyID` 的元素是 `continue`（畸形包被当成部分更新），对缺 `config` 的元素是 `getCompoundTag` 给空 compound 后 `readFromNBT(空)` **清空该队伍**，两者都不可接受。

**一处实测出来的 MITE 差异**：`partyID` 允许任意数值标签，但必须用 `NbtNumbers.readAsInt` 读。MITE 的 `NBTTagCompound.getInteger` 对 byte/short/long/float/double 标签抛 `ReportedException: Reading NBT data`（临时探针测试实测四种全抛），第一版实现用的正是 `getInteger`，测试直接抓出；上游 1.7.10 是 `hasKey(..., TAG_ANY_NUMERIC)` + `NBTPrimitive.func_150287_d()`，所以 `readAsInt` 的窄化表（整数直接窄化、浮点先 floor）才是等价语义。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3693 tests / 0 failures / 0 errors / 0 skipped**，379 个测试类（基线 3637 +56：`PartySyncTest` 的 `RequestCodec` 14 / `Rules` 8 / `PayloadCodec` 34）。
- 反转（真实执行，7 条命中）：① `NbtNumbers.readAsInt(...)` 改回 `element.getInteger(...)` → 6 条数值窄化用例全部 FAILED（byte/short/int/long 两条/float/double）；② `sendsNothing` 去掉 `(playersProvided && playersEmpty)` 项 → `emptyPlayersSendsNothing` FAILED。均已还原复测全绿。
- 审核（真实执行）：glm-5.4 写全部七文件；`gemini-4-hydrogen-sonar` 一轮 **`VERDICT: PASS`**，非阻断建议采纳 8 条（`short` 用例、真正的 long 截断 `0x1_0000_0007`、负 double floor、`decode` 空列表两种 merge、`encode(null)`/`fromWire(null)`、未知键忽略、私有构造器去掉 `mergeAlreadyComputed` 布尔、类 javadoc 收紧清单与 `decode` 对齐并删掉无法核实的 `ClassCastException` 断言）。
- **未验证**：没有频道注册与调用方（`NetPartySync`/`PacketSender`/`PartyManager` 未接线），`PartyManager.reset()` 与 `IParty.readFromNBT` 的真实副作用未执行；专服未启动；无画面产出。

### 12.97 队伍邀请同步报文的编解码与应用判定（`InviteSync*`）

上游 `betterquesting:invite_sync`（`NetInviteSync`）是服务端把「某玩家收到的队伍邀请」推给客户端的通道，只有客户端 handler，没有服务端 handler。队伍侧此前已做完邀请簿（§12.62）与动作报文（§12.70），但这条推送完全没做：

| API | 上游 | 内容 |
|---|---|---|
| `InviteSyncMessage` | `sendSync` / `sendRevoked` | 两个互斥形状（`INBOX` action 0 / `REVOKED` action 1）；不属于当前形状的一半返回空 list / 空数组而不是 null；`inbox` 用 `NBTTagList.copy()` 深拷贝 |
| `InviteSyncCodec.encode/decode` | 两个发送方法 / `onClient` | INBOX 写 `"action"` + `"data"`；REVOKED 写 `"action"` + `"IDs"`（**空数组也写**）；另一半形状的键不写。decode 对 null、`action` 缺/非 int/非 0-1、`data` 缺/非 list、`IDs` 缺/非 int 数组全部 fail-closed |
| `InviteSyncOutcome` | `onClient` | `plan`（APPLY_INBOX / REVOKE / IGNORE）、`mergesInbox()` 恒 true（上游 `readFromNBT(..., true)`）、`notifiesDatabase()` 恒 true（两个分支都 post `Update(PARTY)`，含空 `data` / 空 `IDs`） |

**三处写清的决定**（javadoc + 测试）：

1. **未知 `action` 拒绝**：上游 `if (action == 0) ... else if (action == 1)`，其它值静默忽略；本仓库认为未知动作码意味着对端协议版本不同、同包其余键也不可信，直接整包拒绝。
2. **`data` 元素类型不检查**：邀请簿形状由 `PartyInvitations.readFromNBT` 负责（它跳过非 compound 与坏 UUID），本层只做不透明搬运。这是本仓库**唯一**一处故意不在 codec 层收紧的字段，测试专门锁定「元素是 string 也接受」。
3. **行为等价只针对状态、不针对事件**：上游对 action 0 缺 `data`、action 1 缺 `IDs` 的畸形包，`readFromNBT(空)` / `revokeInvites(空)` 是 no-op，但**仍会 post `DatabaseEvent.Update`**；本实现整包拒绝后不再触发任何事件。javadoc 明说这一点，免得接线方以为连事件也等价。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3752 tests / 0 failures / 0 errors / 0 skipped**，382 个测试类（基线 3693 +59：`InviteSyncTest` 的 `Message` 12 / `Codec` 41 / `Outcome` 6）。
- 反转（真实执行，7 条命中）：把 `InviteSyncMessage.copyOf` 里的 `source.copy()` 改回直接复用 `source`（退回浅拷贝）→ `inboxCopiesInputList`、`inboxCopiesElementsIndependentlyOfInput`、`inboxReturnsFreshCopyOnEachAccess`、`inboxReturnedCopyDoesNotShareElementsWithMessage`、`encodeOutputDoesNotShareListContainerWithMessage`、`decodeInboxDoesNotShareListContainerWithInput`、`decodedInboxDoesNotShareElementsWithPayload` 共 7 条 FAILED，已还原复测全绿。
- 审核（真实执行）：glm-5.4 写四文件；`gemini-4-hydrogen-sonar` **R1 `VERDICT: BLOCK`** 三条：① `revokeNeedsEmptyGuard` 命名自相矛盾、把「空 REVOKED 要不要发事件」推给接线方；② `decodeDoesNotMutatePayload*` 用 `toString()` 断言，而 MITE 的 `NBTTagIntArray.toString()` 只输出长度、`NBTTagList.toString()` 只输出条目数，这些断言对共享实现恒真；③ `action` 非 int 只测了 byte，缺 short/long/float/double。修法：删除该方法、改用逐值断言并补两条畸形输入不修改 payload 的用例、补 7 条宽度/类型拒绝用例；另采纳深拷贝（`NBTTagList.copy()` 实测是逐元素 `NBTBase.copy()`）与 javadoc 补充。**R2 `VERDICT: PASS`**，两条非阻断（重复 import、可补一条对称的 `encodeOutputDoesNotShareElementsWithMessage`）由主 worker 直接改（纯测试与 import，无产品逻辑）。
- **未验证**：没有频道注册与调用方（`NetInviteSync`/`PacketSender`/`PartyInvitations` 未接线），`readFromNBT` / `revokeInvites` 的真实副作用未执行；专服未启动；无画面产出。

### 12.98 名称缓存同步报文的编解码与纯判定（`NameSync*`）

上游 `betterquesting:name_sync`（`NetNameSync`）同时承担两个方向：客户端按 uuid / 名称请求名称缓存，服务端回传 `NameCache.writeToNBT` 的结果。队伍侧三条通道（`party_sync` §12.96、`invite_sync` §12.97）与它形状相同，差别在筛选维度是两个可独立缺省的列表：

| API | 上游 | 内容 |
|---|---|---|
| `NameSyncRequest` | `sendRequest` | 每个维度一个 `*Specified` 旗标；`everything()` / `of(uuids, names)` / `byIds` / `byNames`；列表不可变、不含 null |
| `NameSyncRequestCodec.encode` | `sendRequest` | 只在 `*Specified` 时写该键（空列表也写）；**与上游一样跳过空名称**；uuid 写 `toString()` |
| `NameSyncRequestCodec.decode` | `onServer` | fail-closed：null、非 list、元素非 string、`NBTTagString.data == null`、非法 UUID 全部拒绝 |
| `NameSyncEntry` / `NameSyncPayload` / `NameSyncPayloadCodec` | `sendNames` / `onClient` | 条目是不透明 compound（`uuid`/`name`/`isOP` 由 `NameCache` 负责），进出深拷贝；回包 `merge` 必须 byte、`data` 必须 list、元素必须 compound |
| `NameSyncRules` | `sendNames` / `onClient` | `hasSelection` / `mergeFlag` / `clearsBeforeApply` |

**三处比上游更严格**（javadoc 逐条列出上游行为）：

1. **非法 UUID 字符串整包拒绝**：上游 `catch (Exception ignored)` 后把 `null` 留在数组里，`NameCache.writeToNBT(users = 含 null 的列表)` 只是永远不匹配，等于静默丢弃坏值。
2. **`uuids` / `names` 存在但不是 list**：上游 `hasKey(k, TAG_LIST)` 为 false → 当成缺键（该维度不筛选）；本层拒绝。
3. **列表元素不是 string**：上游 `getTagList(k, TAG_STRING)` / `getStringTagAt` 会给出空列表或空串，等于静默丢弃；本层拒绝。

**两处刻意不收紧**：`names` 的空字符串放行（上游服务端本就不过滤，`NameCache.getUUID("")` 匹配不到只是返回 null）；回包条目内部键名不检查（不透明，`NameCache.readFromNBT` 自己跳过坏 uuid、缺键取默认）。

**一条写进 javadoc 的接线约束**：服务端必须按 `hasSelection` 决定传给 `NameCache.writeToNBT` 的 `idList` 是 `null` 还是非 null 空列表；**查无结果时不能退化成 `null`**，否则「按名称一个都没查到」会变成 `merge = false` 的全量清库回包。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3817 tests / 0 failures / 0 errors / 0 skipped**，385 个测试类（基线 3752 +65：`NameSyncTest` 的 `RequestCodec` 34 / `Rules` 7 / `PayloadCodec` 24）。
- 反转（真实执行，2 组命中）：① 删掉 `encode` 的空名过滤 → `encodeByNamesSkipsEmptyNames` FAILED；② 写稿方自测：去掉两处 `data == null` 判断 → `uuidElementWithNullDataIsRejected`、`nameElementWithNullDataIsRejected` FAILED。均已还原复测全绿。
- 审核（真实执行）：glm-5.4 写六文件（第一次写入损坏，全部重写后由本 run 用 gradle 复核）；`gemini-4-hydrogen-sonar` **R1 `VERDICT: PASS`**，五组非阻断全部采纳：encode 补空名过滤（上游 `StringUtils.isNullOrEmpty` 行为）、`toString()` 改为读 `NBTTagString.data` 并判 null、decode javadoc 把三处收紧标全、删除恒等转发的 `NameSyncRules.resolvesNamesForIds` 并补接线约束、补 5 条不透明/单维空/fromWire 用例；**R2 `VERDICT: PASS`**。
- **未验证**：没有频道注册与调用方（`NetNameSync`/`PacketSender`/`NameCache` 未接线），`NameCache.writeToNBT` / `readFromNBT` 的真实副作用与 `DatabaseEvent.Update(NAMES)` 未执行；专服未启动；无画面产出。

### 12.99 bq_standard 两条小通道的线格式（`score_sync` / `task_checkbox`）

bq_standard 有两条与主库形状不同的小通道，此前都没有移植。本片只做线格式与判定：

| API | 上游 | 内容 |
|---|---|---|
| `ScoreSyncPayload` / `ScoreSyncCodec` | `NetScoreSync.sendScore` / `onClient` | `"data"` 是不透明分数条目 list（内部键由 `ScoreboardBQ` 负责）、`"merge"` 为 byte；decode 对 null、merge 缺/非 byte、data 缺/非 list、元素非 compound 整包拒绝 |
| `CheckboxClick` / `CheckboxClickCodec` | `NetTaskCheckbox.requestClick` / `onServer` | `questIDHigh`/`questIDLow` 必须是 4 号 long、`taskID` 必须是 3 号 int 且非负；负 taskId 在构造期就抛 |
| `StandardChannelRules` | 两条通道 | `scoreSyncMerges(playerSelected)`、`clearsBeforeApply(merge)`、`acceptsCheckboxClick(questResolved, taskIsCheckbox, taskId)` |

**两条 MITE 陷阱**（都是写稿方用临时探针实测出来的）：

1. `getInteger` 对非 int 数值标签抛 `ReportedException`，所以 `taskID` 必须先判 `getTagId == 3` 再读；
2. 更隐蔽的一条：仓库既有的 `NbtUuid.tryReadId` 内部是 `isNumeric + getLong`，而 **MITE 的 `getLong` 对 byte/short/int/float/double 也全抛**，所以 `questIDHigh`/`questIDLow` 必须先在 codec 层判 `getTagId == 4`，否则一个 int 型 id 字段会让 `decode` 抛异常而不是返回 empty。**这条是既有 codec 的潜在同款缺陷**（`QuestEditCodec`、`QuestSyncRequestCodec`、`StationEditCodec` 都直接调 `tryReadId`），已作为独立债务记录，建议单独开片排查。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3865 tests / 0 failures / 0 errors / 0 skipped**，388 个测试类（基线 3817 +48：`StandardChannelTest` 的 `ScoreSync` 20 / `Checkbox` 21 / `Rules` 7）。
- 反转（真实执行，2 组命中）：拿掉 `ScoreSyncCodec` 的 merge 类型守卫 → 4 条 FAILED；拿掉 Checkbox 的 long 前置守卫 → `intIdFieldIsRejectedWithoutThrowing` FAILED。均已还原复测全绿。
- 审核（真实执行）：glm-5.4 写六文件；`gemini-4-hydrogen-sonar` **`VERDICT: PASS`**（第一次调用因思考占满 token 返回空正文，提高 `max_tokens` 后正常），非阻断建议包括「`ScoreSyncCodec` 的 `TAG_COMPOUND` 常量未使用」「`fromWire` 可补 null 列表用例」「`NbtUuid.tryReadId` 的潜在同款缺陷」——前两条为清理项，第三条已转独立债务。
- **未验证**：没有频道注册与调用方（`NetScoreSync`/`NetTaskCheckbox`/`ScoreboardBQ`/`QuestDatabase` 未接线），`TaskCheckbox.setComplete` 与标脏的真实副作用未执行；专服未启动；无画面产出。

### 12.100 夜间串行循环收尾（卡 `t_912e9140`，watchdog 2026-12-04 06:00）

本卡是「单 worker 串行、只做纯 JVM 可验证的非 GUI 逻辑小片」的夜间循环。到点后由新 run 收尾，收尾前重新跑了完整复核链：`git status`、`git log -1 --oneline`、`git rev-list --left-right --count origin/main...HEAD`、`./gradlew --offline clean test` 并解析 `build/test-results/test/*.xml` 求和。

**收尾实测基线**：工作树干净，`origin/main == 本地 HEAD == 3ed6cda`（`0	0`），**3865 tests / 0 failures / 0 errors / 0 skipped**（388 个测试类）。

**覆盖范围**：本卡跨多个 run，累计从 §12.14 的 1476/0 推进到 §12.99 的 3865/0（`b6ceec0..HEAD` 共 177 个提交，其中 75 个 `feat`）。下表是本卡最后一段（§12.69–§12.99，31 片）的索引，逐片细节仍在各自小节：

| 片 | feat | docs | 内容 | tests |
|---|---|---|---|---|
| N56 | `0270171` | `652355f` | 队伍踢人编排（权限门、空队伍删除、后续动作旗标） | 3063 → 3084 |
| N57 | `03da012` | `4c9e5b7` | 队伍操作报文 `party_action` 的 NBT 编解码 | 3084 → 3096 |
| N58 | `9d4a7e3` | `5310800` | 创建/接受邀请编排与加入时效果旗标 | 3096 → 3103 |
| N59 | `77d12ca` | `4d58236` | 六个 `ACTION_*` 的服务端分发 | 3103 → 3113 |
| N60 | `eae0c5a` | `35405a1` | 硬核生命死亡/重生规则 | 3113 → 3133 |
| N61 | `85e5fa4` | `861fc5e` | 战利品加权抽取 `WeightedSelector` | 3133 → 3147 |
| N62 | `ff0d6b0` | `e950eab` | 战利品组存储与抽取 | 3147 → 3171 |
| N63 | `453bdce` | `98912b9` | 额外生命道具使用规则 | 3171 → 3179 |
| N64 | `589f181` | `41b638d` | 战利品箱元数据分发 | 3179 → 3187 |
| N65 | `2d9977b` | `c555bbd` | 递归 NBT 字符串替换 | 3187 → 3199 |
| N66 | `68e9499` | `cdc7d5e` | 奖励物品变量替换 | 3199 → 3207 |
| N67 | `43ea434` | `f2e42b3` | 奖励变量替换抽公共实现并接入选择奖励 | 3207 → 3210 |
| N68 | `b7a02b3` | `45b0143` | 提交站手动提交入口 | 3210 → 3214 |
| N69 | `944e242` | `79b8e01` | 编辑字段统一校验 `EditFieldLimits` | 3214 → 3224 |
| N70 | `fa69a6c` | `0f5017d` | 提交站状态对象（槽位、容量、NBT） | 3224 → 3260 |
| N71 | `87c9647` | `7d7d6cd` | 数值 NBT 窄化与饱和语义回归锁 | 3260 → 3282 |
| N72 | `2b7a238` | `e59af33` | 硬核生命执行层 `HardcoreLifeService` | 3282 → 3298 |
| N73 | `f2298e0` | `57a397c` | 战利品展示报文 `LootClaimFrame` | 3298 → 3334 |
| N74 | `5f464a8` | `b9173e9` | `ItemTypeSpec` 改为 NBT 值语义并收敛调用方 | 3334 → 3338 |
| N75 | `ccd9305` | `a50946c` | 提交站 tick 决策 `SubmitStationPump` | 3338 → 3399 |
| N76 | `25508f7` | `38cd25a` | `bq_admin lives` 命令纯逻辑 | 3399 → 3439 |
| N77 | `461505e` | `08a28d8` | 观察站入口链（不消耗检测 + tick 门控） | 3439 → 3477 |
| N78 | `35bfd7f` | `35aeffc` | 战利品库编辑/导入报文判定与信封 | 3477 → 3510 |
| N79 | `89bc04d` | `6f187aa` | 任务编辑报文四动作严格编解码 | 3510 → 3556 |
| N80 | `d0e44ec` | `88c8bdf` | 提交站编辑报文 RESET/SETUP 编解码与判定 | 3556 → 3588 |
| N81 | `19fce76` | `b84b894` | 设置同步报文信封与非 OP 回弹 | 3588 → 3610 |
| N82 | `fb72c28` | `4701ff9` | 任务增量同步请求与四个合并策略 | 3610 → 3637 |
| N83 | `d2fcb69` | `f6e2772` | `party_sync` 请求/回包与三条纯判定 | 3637 → 3693 |
| N84 | `edeea53` | `42a351b` | `invite_sync` 两形状编解码与应用判定 | 3693 → 3752 |
| N85 | `403ac8e` | `2fd8417` | `name_sync` 请求/回包与缓存合并判定 | 3752 → 3817 |
| N86 | `6f18da4` | `3ed6cda` | `score_sync` 回包与 `task_checkbox` 点击线格式 | 3817 → 3865 |

**每片固定流程（全部真实执行）**：GLM 5.4 写稿 → `gemini-4-hydrogen-sonar` 只读审实际 diff 与上游原文（多片出现真实 BLOCK，均已修）→ 至少一次真实反转命中 → 全量 `clean test` XML 四元组 → 中文 Conventional Commit（作者 `postyizhan <185839426@qq.com>`）→ 快进 push → 回读 `0	0` → 本文件与本仓库 `plan.md` 指针同步。写稿网关不可用期间（N63–N72 的部分片、N79 的测试重写）由主 worker 直接编写，已在对应小节注明。

**停点与下一批建议（按优先级）**：

1. **`NbtUuid.tryReadId` 收紧**：MITE 的 `getLong` 对 byte/short/int/float/double 全部抛 `ReportedException`，而 `QuestEditCodec`、`QuestSyncRequestCodec`、`StationEditCodec` 三个既有 codec 直接调它 → 一个 int 型 `questIDHigh` 会让 `decode` 抛异常而不是返回 `empty`。纯 JVM 可修可验，建议先做（§12.99 已记录）。
2. 剩余两条报文：`bq_standard:reward_choice`（`NetRewardChoice`）与 `betterquesting:notices`（`NetNotices`），只做线格式与判定，仍在夜间范围。
3. 之后进入**运行时验收段**（本卡硬边界禁止）：通道注册、`PacketSender`/`RewardClaimTarget`/`PartyManager`/`NameCache`/`ScoreboardBQ` 真实接线、专服 smoke、GUI 画面验收。

**整夜未验证清单**：所有新类都没有生产调用方；频道未注册；专服未启动；无画面产出；「行为等价」结论只覆盖纯逻辑层，平台副作用（事件投递、数据库标脏、GUI 刷新）均未执行。GUI/图形验收按卡面规则整夜跳过并逐条注明「已跳过（需画面）」。

**遗留债务索引**：`TaskRetrieval.applyItem` 在非 consume 扫描前不清零（§12.90）；提交站完成 tick 的 `markQuestDirty` 需要 reset 前的 `questID` 快照（§12.88）；`ItemTypeSpec` 值语义是相对 vanilla 的有意偏离（§12.87）；MITE 的 `getCompoundTag` 缺键返回游离 compound，`x.getCompoundTag("k").set…` 不会写回（§12.87）；`LivesCommand` 的 `default` 拼接键与 `ADD` 不夹取是保留的上游怪点（§12.89）。

### 12.101 收尾后的重复子卡处置（2026-12-04 07:1x，只动文档与看板评论）

watchdog 收尾（§12.100）之后又有一个 run 被派发到同一张卡（父卡被 auto-decomposer 重新提升为 `todo`）。该 run **没有写任何业务代码、没有新增测试、没有新建子卡**，只做两件事：复核基线与处置同批重复子卡。

**复核（实测）**：工作树干净，`HEAD = f806c49`（§12.100 收尾提交），`git rev-list --left-right --count origin/main...HEAD` = `0\t0`，`./gradlew --offline clean test` = **3865 tests / 0 failures / 0 errors / 0 skipped**（388 类）。与 §12.100 记录一致，无漂移。

**问题**：4 张同批重复子卡仍是 `todo` —— `t_900c737e`（Checkbox 纯逻辑 `7f05d81`/`e5a85f0`）、`t_c3fde726`（N59 `PartyActionRouter` `77d12ca`）、`t_c275eeeb`（N62 战利品组 `ff0d6b0`）、`t_d7d14b6f`（Hunt 收口 `a8cb39c` + Retrieval `5f74264`）。四者的交付都已在提交历史里。按 `kanban_db.recompute_ready` 的实现，`todo` 子卡在父任务变为 `done`/`archived` 时会被提升为 ready（无父任务的空集同样满足 `all(...)`），**父卡一完成，这四张卡会同时被派发，等于多个 worker 并发写同一个仓库**——正是本卡串行纪律要避免的形态。

**处置**：worker 身份被限定在自己的卡上（`kanban_complete` 对其它卡返回 `worker is scoped to task t_912e9140; refusing to mutate`），所以状态变更与归档只能由主人执行。worker 能做的部分已做：四张卡各留一条 **verify-only 指令评论**——只在被派发时核对文件与 XML 四元组、用实测证据 `kanban_complete` 自己的卡，**不开新片、不写业务代码、不 push**。

**给主人的后续动作**：把 `t_900c737e`、`t_c3fde726`、`t_c275eeeb`、`t_d7d14b6f` 归档（或直接完成）；若希望继续推进纯逻辑段，按 §12.100 的下一批建议**重新开一张串行卡**（先做 `NbtUuid.tryReadId` 收紧，再接 `reward_choice`/`notices` 两条报文），不要沿用这四张过期卡面（它们的基线数字停留在 1507–3103，已全部作废）。

### 12.102 macOS 运行时自动化取证（2026-12-04 晚间，未改 `src/`）

**目标**：把「在世界里按 B 打开任务列表」从人工按键变成可重复执行的自动化，给阶段 5 补上机器可复现的运行时证据。

**三条结论**（按可行性排序）：

1. **专服冒烟可行**。MacBook（arm64，macOS 27.2.1，Zulu 17）上 `./gradlew runServer` 通过：世界生成 `Done (1.247s)!`，BetterQuesting 打印 `Dedicated/integrated server start probe observed` 并加载 `QuestDatabase.json`/`QuestingParties.json`/`QuestSettings.json`/`LifeDatabase.json`，进度目录缺失时按空进度兜底。说明服务端生命周期 mixin 与任务库加载在真实专服上成立。
2. **无头容器不可行**。Docker `--platform linux/amd64` + Xvfb + llvmpipe 下，`Minecraft.launchIntegratedServer` 会真的把服务端起起来（世界生成、区块落盘、实体 tick 都在跑），但客户端始终停在 `GuiMainMenu`，`theWorld` 恒为 null——该方法是「在调用线程自旋等 `serverIsInRunLoop()`、再建 NetClientHandler、再 displayGuiScreen」的阻塞流程，无头软件 GL 下走不完。**容器因此只用于渲染取证**（§12.6 那条路径仍然有效）。
3. **真实图形会话可行**。macOS Aqua 会话里由 LaunchAgent（`/bin/bash` + 脚本，日志打印 `session=Aqua`）或 Terminal 启动客户端，用 **x86_64 JDK 17（Rosetta）** 跑（LWJGL 2.9.0 的 macOS 原生库只有 x86_64），`autoWorld` 能正常挂上世界（`world=true`）。按键不走合成 X 事件，而走 ManyLib 自己的分发 `((InputEventHandler) InputEventHandler.getKeybindManager()).onKeyInput(48, 0, 1, -1)`：**`modifiers` 必须是 -1**，传 0 时 `handled=false`（实测 6 组参数，唯一成功组合见下）。返回 `handled=true` 且 `screen=com.github.postyizhan.betterquesting.platform.fml.client.MiteCanvasScreen`。

**证据（2026-12-04 22:24，MacBook 硬件 GL，无人工按键）**：

- `run/screenshots/2026-12-04_22.24.04.png`（按 B 前）：平坦世界 + HUD + 快捷栏，60 KB 级。
- `run/screenshots/2026-12-04_22.24.05.png`（按 B 后）：同场景，屏幕中央出现「Quest Lines」面板，深灰半透明背景，内容一行 `No quests`；底部有 `Saved screenshot as 2026-12-04_22.24.04.png` 提示。
- 日志：`[bq-evidence] pressB try key=48 scan=0 action=1 mods=-1 handled=true screen=...MiteCanvasScreen`。
- 证据等级：**真实单帧平台渲染**（硬件 GL，游戏自身截图通道），与 §12.6 的容器软件 GL 单帧证据互补；仍不是「真实键盘事件」，按键是 ManyLib 分发入口的等价调用。

**已知限制**：这套启动方式下 LWJGL 窗口不上屏（桌面截图里只有其他 App），但渲染、音效、输入分发、游戏内截图全部正常，因此**取证不需要窗口可见**；`-XstartOnFirstThread` 实测会让客户端直接退出，暂不采用。

**仓库影响**：主线一行未改。取证 mixin、`-Dbq.evidence.*` 开关只在 `/tmp` 副本；Mac 侧产物在 `~/bq/`、`~/Applications/BQClient.app`、LaunchAgent `com.postyizhan.bqclient`/`com.postyizhan.bqprobe`（均已卸载）。测试基线仍为 **3865 / 0 / 0 / 0**（`build/test-results` 时间 2026-12-03T23:28:42Z）。

**下一步**：把这套 harness 作为阶段 4（C2S handler）与阶段 7（通道注册）的默认验收手段——先在 Mac 上跑到 `screen` 变化/日志断言，再回填 handoff。

### 12.103 任务同步回包的编解码（`QuestSyncEntry` / `QuestSyncPayload` / `QuestSyncPayloadCodec`）

上游 `betterquesting:quest_sync`（`NetQuestSync.sendSync` / `onClient`）的回包此前完全没有移植：§12.95 只做了请求面与 merge 布尔代数。本片补上回包的线格式：

| API | 上游 | 内容 |
|---|---|---|
| `QuestSyncEntry` | `sendSync` 的每个元素 | 任务 ID + 可缺省的 `config` / `progress` 不透明 compound；构造与访问器都深拷贝，`equals` 不可靠（与 `PartySyncEntry` 一致） |
| `QuestSyncPayload` | `sendSync` 的 payload | `entries` + `merge` + `resetCompletion`；`of(entries, config, idsProvided, reset)` 用 `QuestSyncMerge.mergeFlag`，`fromWire` 原样保留线上值 |
| `QuestSyncPayloadCodec.encode` | `sendSync` | `data`(list) / `merge`(byte) / `resetCompletion`(byte) 三键总是写，空列表也写；元素写 `questIDHigh/Low`(long)，有哪个 compound 写哪个 |
| `QuestSyncPayloadCodec.decode` | `onClient` | 整包 fail-closed：null、merge/resetCompletion 缺或非 byte、data 缺或非 list、元素非 compound、任务 ID 非 4 号 long、config/progress 都缺、存在的那个非 compound → empty |

**一处 MITE 陷阱**：任务 ID 先判 `getTagId == 4` 再 `getLong`，不用 `NbtUuid.tryReadId`——MITE 的 `getLong` 对 byte/short/int/float/double 一律抛 `ReportedException`，而 `tryReadId` 内部是 `isNumeric(1..6)+getLong`（§12.99 记录的既有缺陷，本片绕开、未改公共工具）。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3904 tests / 0 failures / 0 errors / 0 skipped**（391 个 XML 类文件；基线 3865 +39，新增 `QuestSyncPayloadTest` 的 `Encode` 15 / `DecodeRejected` 16 / `DecodeAccepted` 8）。
- 反转（真实执行，写稿方在 scratch 副本）：逐条撤掉 decode 校验，每次恰好对应用例失败；撤掉 `getTagId == 4` 前置判断时 `questIdHighAsIntIsRejected` 以 `ReportedException` 失败。
- 审核（真实执行）：写稿 glm-5.4；**卡片指定的 `gemini-4-hydrogen-sonar` 当晚不可用**（下方 §12.106 记录网关 502 证据），改用 `deepseek-v4.1-flash-1017` 只读审实际 diff，`VERDICT: PASS`，4 条非阻断：① `QuestSyncEntry` javadoc 说 equals 不可靠但字段实际深拷贝 → 保留（与 `PartySyncEntry` 保持同一约定）；② `QuestSyncPayload.entries()` 二次 `List.copyOf` → 保留（防御性，开销可忽略）；③ encode 允许「两个 compound 都缺」的元素，会产出 decode 必拒的包 → 未改，发送侧 `QuestDatabaseQuestSyncSource` 不会构造这种元素（§12.105），decode 仍拒绝；④ `merge/resetCompletion` 未限制 byte 只能 0/1 → 与上游 `getBoolean` 非零即 true 一致，不改。
- **未验证**：本片没有频道注册与调用方（下一片 §12.104/§12.105），无专服、无画面。

### 12.104 任务同步双向通道注册与回包分片（`QuestSyncTransportPackets`）

本片把 `quest_sync` 接到 RIC 的真实注册表（`PacketReader.serverReaders` / `clientReaders`，key 为 `ResourceLocation.toString()`）：

| API | 内容 |
|---|---|
| `C2S_CHANNEL` | `betterquesting:qreq`（19 字符），单包请求 |
| `S2C_CHANNEL` | `betterquesting:qsync`（20 字符，正好等于接收侧上限） |
| `registerServer` / `registerClient` / `register` | 真正写入 RIC 注册表；重复注册不抛、后注册者胜 |
| `c2s(request)` | `BoundedNbtWireCodec.encode(QuestSyncRequestCodec.encode(...), REQUEST_LIMITS)` → 单 Packet；失败降级为 rejected |
| `s2c(payload)` | 先编码回包 NBT，再 `BoundedFragmenter.split`，每片 `QuestingFragmentCodec.encode` 放进一个 Packet；**一包一片，本类不重组** |
| `extractRequest` / `extractFragment` | 方向绑定地取回内容，供 wiring/测试使用 |

**通道名必须换短的理由**：上游 `betterquesting:quest_sync` 是 24 字符，而 1.6.4 的 `Packet250CustomPayload.readPacketData` 用 `readString(input, 20)`（docs/platform-probes.md 有字节码证据），原样使用会被对端截断成另一个频道。两个 ID 都用三参 `ResourceLocation(..., false)`，避免 MITE 把逻辑 ID 登记进资源校验队列刷 HUD 红字。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline test --tests '*QuestSyncTransportPacketsTest*'` = 20 / 0 / 0 / 0；全量见 §12.105 的 3948 四元组。测试**从真实注册表取 supplier**，断言两个通道各自只落在正确方向、超长帧被检出（压线 32766 + 1 字节）、交叉方向拒绝、receiver 异常不逃出 `apply`、分片经 `BoundedFragmentAssembler` 能拼回原 NBT。
- 审核（真实执行）：写稿 glm-5.4，`deepseek-v4.1-flash-1017` 只读审实际 diff，`VERDICT: PASS`；5 条非阻断（注册表清理、transferId 回绕、`register()` 覆盖语义、方向反转强度、注释措辞），其中「`register()` 会覆盖真实 receiver」已在 javadoc 写明，其余为测试加固项，未阻塞。
- **未验证**：没有调用方（`QuestSyncResponder` / 平台 wiring 是下一片），专服与真实客户端回环未跑。

### 12.105 任务同步端到端只读链路（`QuestSyncSource` / `Responder` / `Applier` / `ClientSession` + `QuestSyncLinkTest`）

这是本卡要求的「第一条端到端只读链路」，本片只做纯 JVM 层，未接 `platform/fml`：

| API | 上游 | 内容 |
|---|---|---|
| `QuestSyncSource.capture(request, recipient)` | `sendSync` 的数据面 | 接口；返回 null = 拒绝回包 |
| `QuestDatabaseQuestSyncSource` | `sendSync` | 全库或 `filterKeys`；每任务按请求写 config / progress（progress 只带 `viewerId` 一个用户）；`getProgress && viewerId == null` → null（不把全服进度发给未解析身份的玩家）；单任务编码异常 → 整体 null |
| `QuestSyncResponder.receive(recipient, request)` | `onServer` | `QuestSyncMerge.sendsNothing(...)` 早退；`source.capture` 后逐包发送；返回发送包数；sender 异常被吞并停止 |
| `QuestSyncApplier.apply(payload, database, integratedServer)` | `onClient` | `merge=false` 先 `clear()`；有 config 则不存在先 `createNew` 再 `readFromNBT`；有 progress 且任务存在则 `readProgressFromNBT(..., mergesProgress(merge, reset, integrated))`；返回更新任务数；**不 post 事件**（后续 wiring 负责） |
| `QuestSyncClientSession.accept(fragment)` | 分片重组 | `BoundedFragmentAssembler` + `BoundedNbtWireCodec` + payload codec + applier；`PENDING/APPLIED/REJECTED`；时钟由 `LongSupplier` 注入 |

**测试（真实执行）**：`QuestSyncLinkTest` 24 用例，全部通过 `PacketReader.serverReaders/clientReaders` 取 supplier，覆盖：单包与多分片端到端（40 个 2KB 描述的任务 → 多片 → 客户端 40 个任务齐全）、merge=false 清库、merge=true 保留、早退、身份缺失 fail-closed、坏分片/伪造元数据被 assembler 作废、`s2c` 超限返回空、applier 的 reset/merge 真值表。

**四处由主 worker 修正的测试期望**（写稿方原测试自身错误，非产品缺陷）：① 全库 config 同步 merge=false 先清库，客户端只剩 1 个任务；②③ progress-only + merge=false 在清库后找不到任务，元素必须同时带 config 才测得到进度覆盖；④ 伪造分片原写法在 `QuestingFragmentCodec.encode` 就被元数据校验挡掉，改为「同 transferId、count=1、totalLength=正文长度」才能进到 assembler 的 `METADATA_MISMATCH`。

**一条被如实记录的语义限制**：上游 `mergesProgress` 的 `isIntegratedServerRunning()` 项只在任务**未被清除**时有意义；`merge=false` 一定先 `clear()`，重建后的任务没有旧完成记录。因此本仓库不承诺「integratedServer=true 能在全量替换后保住本地进度」，测试 `integratedServerCannotRestoreProgressErasedByFullReplacement` 锁定这一可观察结果。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3948 tests / 0 failures / 0 errors / 0 skipped**（393 个 XML 类文件；基线 3865 +39 +20 +24）。
- 审核（真实执行，两轮）：写稿 glm-5.4，`deepseek-v4.1-flash-1017` 只读审实际 diff。第一轮 `VERDICT: FAIL`，两条阻断：① `QuestSyncClientSession.accept` 吞掉 `apply` 的异常后返回 `REJECTED`，而 apply 可能已 `clear()`/部分写入，与 `REJECTED` 的「任务库不变」承诺矛盾；② `singlePacketEndToEnd` 没在服务端设置 `OTHER_PLAYER` 进度，断言不可证伪。修复：把 `apply` 移出受保护 try、让它向上传播（transport 层已隔离并记日志），并把 `REJECTED` 的语义改为「尚未触碰任务库」；测试补 `setComplete(OTHER_PLAYER)` 且保留客户端 `assertFalse`。第二轮针对修复单独补审，`VERDICT: PASS`。其余 5 条非阻断：resolver 只在请求进度时调用并吞异常已采纳；注释过度承诺、10c/10d 名不副实、apply 非事务、乱序/重复分片覆盖留在 assembler 既有测试；`QuestSyncResponder` 的「每一步失败都返回 0」措辞已改正，并给 `source.capture` 加了防御性 try/catch。
- **未验证**：`platform/fml` wiring 未接（注册入口仍是空的 `registerReaders` 调用者不存在），专服未启动、无真实客户端回环、无画面；`DatabaseEvent.Update(QUEST)` 未 post。这些留给后续接线片。

### 12.106 当晚审核通道故障（`gemini-4-hydrogen-sonar` 不可用）

- 现象：`opencode run --model agent2api/gemini-4-hydrogen-sonar` 返回 `Error: Antigravity 上游未接受本次请求`；直连本机 Agent2API 网关 `POST /v1/chat/completions` 返回 HTTP 502 `{"code":"proxy_error","message":"Antigravity 上游未接受本次请求"}`，`gemini-4-carbon` 同样是 502；期间还遇到 `routing_cooldown`（HTTP 429，`reset_at` 到期后仍 502）。
- 网关自身健康：`/health` = ok，`/v1/models` 正常列出模型；非 antigravity 路由（`glm-5.4`、`deepseek-v4.1-flash-1017`）可正常调用。
- 处置：§12.103–§12.105 的异源审核改用 `deepseek-v4.1-flash-1017`（与写稿模型 glm-5.4 异源、且未参与写稿），结论均为 `VERDICT: PASS`，替换原因写进了对应提交信息与本节。**没有把「未经审核」写成通过**。
- 待主人处理：antigravity 账号/会话需要重新授权（或换路由）后，可用 `gemini-4-hydrogen-sonar` 对 `2def62e`、`68a2bc8`、`e4ff13b` 与 §12.107 的 wiring 提交补审。§12.103–§12.105 由 deepseek-v4.1-flash-1017 异源审过；§12.107 由 deepseek 两轮审核通过（首轮 FAIL 一条 gate 语义，修复后复审判定阻断已解决）。

### 12.107 服务端任务同步接线（`QuestSyncServerWiring`）

把 §12.104 的通道注册和 §12.105 的应答器接进生产启动路径：

| 位置 | 内容 |
|---|---|
| `CommonBootstrap.initialize()` | 在 `LoginSyncServerWiring.registerReader()` 之后调用 `QuestSyncServerWiring.registerReader()`，`betterquesting:qreq` 的 C2S reader 不再是空实现 |
| `QuestSyncServerWiring` | `PRODUCTION` = `QuestSyncResponder(new QuestDatabaseQuestSyncSource(QuestDatabase.INSTANCE, resolveViewer), Network::sendToClient)`；`registerReader()` 异常兜底并记 error |
| `resolveViewer` | `ServerPlayer.mcServer` → `ServerIdentityContext.current` → `MitePlayerIdentityAdapter` → `PlayerIdentity.id()`；任一步缺失/异常返回 null，由 source 对进度请求 fail-closed |
| 数据库闸门 | `CommonBootstrap.questDatabaseActiveForSync(server)`：`server == questDatabaseServer && server != questDatabaseFailedServer && lifecycle != null`。任务库加载失败/被隔离/本会话 blocked 的路径都会把前两者置 null，所以闸门只在「确实加载成功」时放行；闸门不可用时一律不回包，避免 `merge=false` 的空回包把客户端本库抹掉 |
| 异常隔离 | gate 自身抛异常按不可用处理；`responder.receive` 抛 `RuntimeException`/`Error` 时返回 0 并记 error。RIC 直接从 `NetServerHandler.handleCustomPayload` 调 `apply`，异常不能逃出去 |

**测试（真实执行，8 个用例）**：`QuestSyncServerWiringTest` 覆盖 gate 放行时「发送 → 客户端 session 重组应用 → 客户端库出现任务且只带观看者进度」、gate 拒绝时不发送、三个 null 参数、source 抛异常、sender 抛 `Error`、gate 抛异常、身份解析不出时进度请求被拒但配置请求放行，以及 gate 纯逻辑的 6 条真值断言。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3956 tests / 0 failures / 0 errors / 0 skipped**（394 个 XML 类文件；3948 + 7 + 1）。写稿方另做过一次反转验证：把 gate 判断取反后恰好 3 个用例失败，恢复后重跑全绿。
- 审核（真实执行，两轮）：写稿 glm-5.4；`gemini-4-hydrogen-sonar` 仍不可用（本次探测从 502 变成无输出挂起），改用 `deepseek-v4.1-flash-1017` 流式审核。首轮 `VERDICT: FAIL` 一条阻断：gate 只检查 `lifecycle != null`，与「确实加载成功」的 javadoc 语义不符。修复：显式排除 `questDatabaseFailedServer`，并把判断拆成可单测的 `questDatabaseActive(...)` + 6 条真值断言；复审确认「阻断已解决，未引入新阻断」。5 条非阻断里：`Error` 捕获与仓库既有 wiring 一致（有意保留）；「分片中途失败导致客户端半截清库」不成立——客户端只在 assembler 判定整条完成后才 `apply`，半截传输会被超时丢弃。
- **未验证**：客户端还不发请求、不建会话（下一片 §12.108）；没有真实专服/客户端回环，没有画面；GUI 仍读登录快照，不读 `QuestDatabase`。

### 12.108 客户端任务同步接线（`QuestSyncClientWiring`）

把 S2C 侧接进客户端启动路径，让「登录 → 发请求 → 收分片 → 应用」在真实客户端成立：

| 位置 | 内容 |
|---|---|
| `BetterQuestingClientMod.onInitializeClient()` | 先调用 `QuestSyncClientWiring.registerReader()`；reader 与 tick handler 在这里注册，早于任何登录 |
| `QuestSyncClientWiring` | 登录时（mixin 的 `handleLogin` RETURN）关旧会话、建 `QuestSyncClientSession`、发一条 `QuestSyncRequest(true, true, List.of())` 全库请求；收到分片交给 session；每 20 tick `expireIdle()` |
| `NetClientHandlerLoginSyncMixin` | 在既有 login/terminate 注入点各加一行，调用 `onLogin` / `onTerminal`（注入点与方法签名未动） |
| 单人模式 | **不建会话、不发请求**：客户端与内置服共用 `QuestDatabase.INSTANCE`，`merge=false` 全量回包会先 `clear()`，把服务端权威进度（含其他玩家）抹掉。这是相对上游 `NetBulkSync` 的收紧 |
| 会话拆除 | 请求编码失败时关闭刚建的会话；`apply` 抛异常时也关闭会话，避免后续分片落在半应用状态上继续写 |
| 注册兜底 | reader 与 tick handler **各自** try/catch。tick handler 不再放静态块——静态块抛异常会变成 `ExceptionInInitializerError`，方法内 try/catch 拦不住（审核抓出的阻断） |

**测试（真实执行，8 个用例）**：`QuestSyncClientWiringTest` 覆盖「专用服登录恰好发一条全库请求」「单人发 0 条且不建会话」「服务端 responder 产生的分片被应用进客户端独立库」「`onTerminal` 后分片被忽略且不抛」「重复登录关闭旧会话并重建（旧会话后续分片被拒）」「tick 每 20 次才 expire 一次」「sender 抛异常不留会话」「apply 抛异常不逃出且会话被关闭」。

**证据等级**：

- 测试（真实执行）：`./gradlew --offline clean test` = **3964 tests / 0 failures / 0 errors / 0 skipped**（395 个 XML 类文件；3956 + 8）。
- 审核（真实执行，两轮）：写稿 glm-5.4；`gemini-4-hydrogen-sonar` 仍不可用，改用 `deepseek-v4.1-flash-1017` 流式审核。首轮 `VERDICT: FAIL` 一条阻断：`registerReader()` 的 try/catch 覆盖不到静态初始化块。修复后补审 `VERDICT: PASS`；非阻断的「请求编码失败关闭会话」「apply 异常关闭会话」已采纳。
- 写稿方另做过反转验证：去掉 `close()` 后用例 4/5 失败，去掉 tick 节流后用例 6 失败，翻转单人判断后用例 2 失败；每处恢复后复测全绿。
- **未验证**：`registerReader()` 本身没有单测（它触碰 ManyLib `TickHandler` 静态初始化，在 JVM 单测里注册会污染全局 handler；真实调用路径留给运行时取证）；没有真实专服 + 客户端回环，没有画面；GUI 仍读登录快照，不读 `QuestDatabase`。

### 12.109 运行时观察尝试（2026-12-05 02:15–02:25，未取得链路日志）

按技能 `bqmite-mite-runtime-testing` 在 MacBook 上做了真实运行时尝试，结论是**只有服务端启动级证据，没有拿到客户端链路日志**：

- 已做：`git archive` 源码同步到 Mac 的 `~/code/BetterQuesting-MITE`；`./gradlew --offline classes` 成功；把 `typical-quest-database.json`（3 个任务）放进 `run/world/betterquesting/QuestDatabase.json`（原空库备份到 `/tmp/QuestDatabase.empty.json.bak`）；`run/server.properties` 改 `online-mode=false`；以 arm64 JDK17 后台 `./gradlew --offline runServer`。
- 服务端实测日志（进程启动级）：`Dedicated/integrated server start probe observed`、`Loaded BetterQuesting QuestDatabase.json`、`Done (0.455s)!`，说明新代码在真实专服里完成启动与任务库加载；这**不能**证明 quest_sync 收发。
- 客户端：在 `/tmp` 侧写了 evidence-only mixin（`GuiMainMenuAutoConnectMixin`，主菜单绘制 60 帧后 `GuiConnecting` 到 `127.0.0.1:25565`），只复制到 Mac 的构建副本，未回主线。用 LaunchAgent（`session=Aqua`）+ x86_64 JDK17 启动 `runClient`；客户端日志停在 `Writing reference files... [ok]`（02:18:42）后不再增长，`BQ-EVIDENCE` 与 `quest sync applied` 均未出现，主菜单的 `drawScreen` 没有跑到第 60 帧。
- 处置：已 `launchctl unload` 并结束 client/server 进程；没有伪造截图或把「进程启动」写成「链路跑通」。
- 下一步（留给后续 run）：用 `jstack` 看客户端主线程卡点（怀疑主菜单渲染/资源加载在 Aqua 会话里停住），或改用容器内 x86 客户端连专服；拿到 `BetterQuesting quest sync applied; ... holds N quests` 才算端到端运行时证据。

### 12.110 运行时取证开关 `bq.debug.questsync`（2026-12-05 02:5x–03:2x）

**动机。** §12.108 的客户端接线只在失败时打日志，成功路径完全静默；监督者在 Mac 上跑真实客户端（世界加载 + 打开任务面板）后，日志里一条 questsync 记录都没有，无法从运行时证明端到端跑过。本片只加观测，不改业务语义。

**改动。**

| 位置 | 内容 |
|---|---|
| `QuestSyncDebug`（新） | 开关判定与输出。属性名 `bq.debug.questsync`，取值 `1` 或 `true`（忽略大小写与首尾空白）为开，其余（含未设置）为关。关闭时零输出；日志器自身抛 `RuntimeException`/`Error` 时吞掉 |
| `QuestSyncClientSession` | 新增 4 参构造器，多一个 `Consumer<QuestSyncPayload> onAssembled`：分片重组并解码成功后、`QuestSyncApplier.apply` 之前调用一次。钩子抛 `RuntimeException` 被吞掉，**不影响应用阶段**；原 3 参构造器委托为无操作钩子 |
| `QuestSyncClientWiring` | 注入 `DebugLog`（生产实现 `QuestSyncDebug::info`，测试注入收集器）；`SessionFactory` 多一个 `onAssembled` 参数并原样交给会话 |
| 四个观测点 | ①发送登录请求（config/progress/是否全库）②收到分片（index/count/transferId/totalLength）③重组并解码完成（entries/merge/resetCompletion）④应用成功（任务数） |

**行为边界。**

- 原有「应用成功」的 `LOGGER.info` **保持无条件输出**：`DebugLog` 只是额外一条，默认关闭时生产日志与改动前一致（首稿曾把这条 INFO 改成受开关控制，属行为回归，已在提交前自行恢复并在此记录）。
- 失败路径的 `warn` / `error`（请求编码失败、分片被拒、`apply` 抛异常、发送抛异常）不受开关影响，始终可见。
- 钩子只做观测：会话内 `onAssembled` 的异常被吞，`apply` 阶段的异常照旧向上抛给 transport 层。
- 未设置属性时不新增任何日志；`QuestSyncDebug.enabled()` 每次读一次系统属性，代价可忽略。

**测试（真实执行）。**

- `QuestSyncDebugTest`（2 个用例）：开启取值 `1`/`true`/`TRUE`/`" true "`；关闭取值 `null`/`""`/`0`/`yes`/`false`。
- `QuestSyncClientWiringTest#debugLogRecordsTheFourObservationPointsInOrder`：注入收集器，登录 + 一片回包后断言恰好 4 行、顺序为 sent → received → assembled → applied，且 assembled 行含 `entries`、applied 行含 `holds 1`。
- 全量：`./gradlew --offline clean test` = **3967 tests / 0 failures / 0 errors / 0 skipped**（396 个 XML 类文件；3964 + 3）。

**审核。** `gemini-4-hydrogen-sonar` 仍不可用（本次复测 HTTP 502 `Antigravity 上游未接受本次请求`）；按监督复核认可的降级继续用 `deepseek-v4.1-flash-1017` 流式只读审核，结论见提交信息与本节末尾。

**未做。** 没有真实运行时观察：本片只提供开关，Mac 上的「专服 1 任务库 → 客户端登录 → 请求 → 回包 → 应用 → 面板显示」由监督者用 `-Dbq.debug.questsync=1` 取证；`name_sync` 链路与奖励 claim 端到端仍未开始。

### 12.111 运行时观察：quest_sync 端到端在真实专服 + 真实客户端跑通（2026-12-05 03:24–03:32）

§12.109 缺的那条运行时证据，在 03:28 那一轮拿到了。**本 run 只做证据核对（读日志 / 截图 / 源码哈希），没有跑这次客户端**；运行由同一 profile 的监督者在 MacBook 上完成。

**构建源核对。** Mac 副本 `QuestSyncClientWiring.java` / `QuestSyncDebug.java` 的 `git hash-object` 与 `ff0d214` 里的 blob 完全一致（`6aa1478b…`、`009109b7…`），所以下面这条日志对应的是已入库代码，不是某个只在工作树里的版本。

**运行方式。** MacBook（macOS 27.2.1 arm64 宿主 + x86_64 zulu JDK17）：专服 `./gradlew --offline runServer`（LaunchAgent，03:24:42 起）；客户端 `./gradlew --console=plain runClient --args="--server 127.0.0.1 --port 25565"`，`JAVA_TOOL_OPTIONS=-Dbq.evidence.pressB=1 -Dbq.debug.questsync=1`。`--server/--port` 在 MITE 的 DevLaunchInjector 下可直接进服，不需要 evidence mixin 模拟主菜单点击。

**客户端日志（`~/bq/client-run.log`，逐行原文）。**

```
[03:28:32] [Minecraft main thread/INFO] (STDOUT) Connecting to 127.0.0.1, 25565
[03:28:33] [Minecraft main thread/INFO] (betterquesting) BetterQuesting questsync: sent login request (config=true, progress=true, all ids=true)
[03:28:33] [Minecraft main thread/INFO] (betterquesting) BetterQuesting questsync: received fragment 0/1 (transferId=1, totalLength=3658 bytes)
[03:28:33] [Minecraft main thread/INFO] (betterquesting) BetterQuesting questsync: assembled payload (3 entries, merge=false, resetCompletion=false)
[03:28:33] [Minecraft main thread/INFO] (betterquesting) BetterQuesting quest sync applied; the client quest database now holds 3 quests
[03:28:33] [Minecraft main thread/INFO] (betterquesting) BetterQuesting questsync: applied; the client quest database now holds 3 quests
```

**服务端侧（`run/logs/2026-12-05-7.log.gz`）。** `[03:24:42] [Server thread/INFO] (STDOUT) Done (0.422s)!` 与 `Loaded BetterQuesting QuestDatabase.json`：真实专服加载了含 3 个任务的库；`3658 bytes` 那一片是从 127.0.0.1:25565 这条真实连接上收下来的，不是同进程直调。

**界面侧（`run/screenshots/2026-12-05_03.28.35.png`）。** 按 B 打开 `MiteCanvasScreen` 后的一帧里，面板以文本列表列出三个任务：`First Steps` / `Hidden Path` / `The Convergence`（各自 UUID 与描述），与回包的 `3 entries` 对得上。

**证据等级：真实运行时观察（跨进程日志 + 单帧截图）。** 可证明的事：真实专服 → 真实客户端登录 → C2S 请求 → S2C 回包（分片）→ 重组解码 → 应用进客户端任务库 → 界面能读到这 3 个任务。

**边界（不要过度解读）。**

- 这一轮回包只有**一片**（3 个任务的库）；多片与乱序仍只有 `QuestSyncLinkTest` 的单测覆盖。
- 面板是**文本列表**呈现，不是图形化任务树连线；GUI 读的是登录快照/文本导出，不直接读 `QuestDatabase`（§12.108 已记录），所以这张图能证明「库里有 3 个任务且界面读得到」，不能当作图形 GUI 验收。
- `name_sync` 与奖励 claim 仍未接，仍未运行时验证。
- 03:28 那一轮起的专服与客户端进程在本 run 核对时仍在运行，未由本 run 关闭。

### 12.112 `name_sync` 传输层与纯 JVM 端到端链路（2026-12-05 04:3x）

**做了什么。** 把已入库的 `name` 报文层（§12.9x 的 `NameSyncRequest` / `RequestCodec` / `NameSyncPayload` / `PayloadCodec` / `NameSyncEntry` / `NameSyncRules`）接到真实 RIC 通道，并补一条与 `quest_sync` 同构的纯 JVM 端到端链路：

- `NameSyncTransportPackets`（384 行）：真实通道注册 `betterquesting:nreq`（C2S，19 字符）/ `betterquesting:nname`（S2C，20 字符）。上游 `betterquesting:name_sync` 22 字符会被 1.6.4 `Packet250CustomPayload` 接收侧的 20 字符上限截断，因此换名，理由与 `qreq`/`qsync` 同源（§12.104）。请求单包直发；回包先编成 NBT 字节，再走 `BoundedFragmenter` + `QuestingFragmentCodec` 切片，一包一片。分片器、codec 与 transferId 计数器都独立于 `quest_sync`，避免两套 assembler 的 retired-transferId 互相误伤。入站 `apply` 吞 `RuntimeException | Error` 并记 warn，因为 RIC 直接把 `apply` 挂在 `NetServerHandler.handleCustomPayload` 上；出站方法从不抛异常，失败降级为 rejected 包或空列表。
- `NameCacheNameSyncSource`：对齐上游 `NetNameSync.sendNames` 三种情况——无筛选时 `idList == null` → 全量、`merge=false`；带筛选时 `idList` 非 null，UUID 原样加入、名称经 `NameCache.getUUID` 解析，解析为 null 的名称跳过（不报错）、`merge=true`；「带筛选但一条都没查到」保持**非 null 空列表**，绝不退化成 `null`，否则会把全量缓存灌给只要一条记录的客户端。
- `NameSyncResponder`：`capture` → `s2c` → 逐包 `sender.send`；null 请求 / capture 抛异常 / capture 返回 null / 编码失败都返回 0 且不发包；发送中途失败停止并返回已发片数（客户端 assembler 凑不齐会超时丢弃，不会应用半截回包）。
- `NameSyncApplier`：只把条目与 `merge` 旗标交给 `INameCache.readFromNBT(list, merge)`，清库由 `readFromNBT` 内部完成，不重复 clear。与上游的唯一差异是不 post `DatabaseEvent.Update(NAMES)`（本仓库阶段 4 还没有这条事件通道），与 `QuestSyncApplier` 不投 `Update(QUEST)` 同源。
- `NameSyncClientSession`：`BoundedFragmentAssembler` 重组 → `BoundedNbtWireCodec` + `NameSyncPayloadCodec` 解码 → `NameSyncApplier` 应用；null / 拒绝 / 未完成 / 解码失败一律 REJECTED 且不碰缓存，只有 assembler 判定完成并成功应用才 APPLIED。应用阶段的异常**不**在会话层吞掉（apply 可能已清库或写入部分元素，返回 REJECTED 会谎称缓存未变），由 transport 的 receiver 包裹隔离。

**证据等级：单测（端到端链路 + 通道注册路径）。** `NameSyncLinkTest` 19 个用例覆盖：全量替换陈旧条目、按 UUID 增量合并、按名称解析、按名称全部未命中时返回 `merge=true` 空回包且不动缓存、空全量回包清库、三片回包只在到齐后应用、损坏分片被拒且缓存不变、时钟倒退与关闭后拒绝、空闲超时丢弃半截传输、responder 在 capture 拒绝/抛异常时不发包、sender 抛异常时停止、applier 的 merge 语义与 null 参数、source 对 null 请求返回 null、`extract*` 忽略 rejected/外来包、两个频道名长度不超过 20、超长请求降级为 rejected 包。全量实测 `./gradlew --offline clean test` = **3986 / 0 / 0 / 0**（397 个 XML 类文件，2026-12-05T04:35Z），比上一片 3967 多 19，与新增用例数一致。

**审核。** `gemini-4-hydrogen-sonar` 仍不可用：`opencode run` 只打印 `> build · gemini-4-hydrogen-sonar` 后挂起，直连网关 `gemini-4-hydrogen` / `gemini-4-neon` / `gemini-3-flash` 全部 `proxy_error: Antigravity 上游未接受本次请求`；`deepseek-v4-flash` / `qwen3.7-max` 返回 `lobsterai_upstream 40302`。按监督复核认可的异源降级，本次审核用 `kimi-k3`（网关 `/v1/chat/completions`，流式，`max_tokens` 12000）：**VERDICT: PASS / 无阻断**。两条非阻断：`NameSyncLinkTest` 第 9、11 个用例的 clocked 会话没有 close（单测内无害），`expireIdle()` 在守卫之外调用注入时钟（可接受）。未覆盖的检查点：`kimi-k3` 只看 diff 与上游语义描述，不编译、不跑测试、不核对 1.6.4 字节码。

**未做（下一片）。**

- 生产接线未做：`NameSyncTransportPackets.registerServer/registerClient` 目前只被测试调用，`CommonBootstrap.initialize()` 与客户端初始化都还没注册这两个频道，服务端也没有 `NameCacheNameSyncSource` + `NameSyncResponder` 的真实 reader。也就是说，**本片到「真实注册入口」为止，尚未在运行时占用频道**。
- 没有运行时观察：本片只有单测，没在 Mac 或容器里跑真实客户端/专服。
- 名称同步的触发时机（登录请求 / 玩家改名后刷新）与事件通知（`DatabaseEvent.Update(NAMES)` 等价物）未接。
- 奖励领取 claim 的端到端（幂等 + operation ID 去重）未开始。

### 12.113 `name_sync` 服务端生产接线（`NameSyncServerWiring`，2026-12-05 05:1x–05:3x）

**做了什么。** 把 §12.112 的 `nreq` 频道真正挂上生产启动路径：

- 新增 `platform/fml/NameSyncServerWiring`：`registerReader()` 把 `NameSyncTransportPackets.registerServer` 指向 `receiveFromRic`；生产实例放在嵌套 `Production` 持有类里**惰性**构造（`NameCacheNameSyncSource(NameCache.INSTANCE)` + `Network.sendToClient`），所以构造失败也发生在 `receiveFromRic` 的 try/catch 之内，而不是变成类初始化期的 `ExceptionInInitializerError` 把类毒化。
- `CommonBootstrap.initialize()` 在 `QuestSyncServerWiring.registerReader();` 之后加一行 `NameSyncServerWiring.registerReader();`，其余未动。
- `receive` 对 null 参数返回 0，`responder` 抛 `RuntimeException | Error` 时记 error 并返回 0；不解析身份、不做权限判断（名称缓存对所有玩家公开，与上游 `NetNameSync` 一致）。

**证据等级：单测（接线 + 通道注册路径），无运行时观察。** `./gradlew --offline clean test` = **3990 / 0 / 0 / 0**（398 个 XML，2026-12-05T05:32Z；比上一片 3986 多 4）。`NameSyncServerWiringTest` 4 个用例：正常请求把 responder 产生的每个包都交给 sender、null 收件人或 null 请求不发包、source 抛异常被吞且不发包、sender 在第一个包就抛异常时不逃出。

**审核（真实执行，两轮）。** `gemini-4-hydrogen-sonar` / `gemini-4-carbon` / `gemini-4-neon` / `gemini-3-flash` 全部 Antigravity `proxy_error`，`deepseek-v4-flash` / `qwen3.7-max` 全部 `lobsterai_upstream 40302`；改用 `kimi-k3` 流式只读审核。首轮 **VERDICT: FAIL** 三条：① 静态 `PRODUCTION` 在 `registerReader()` 的 try/catch 之前初始化，异常会毒化类 ← 已改为惰性持有类；② 断言 `instanceof` 模式匹配不可用 ← **不采纳**：本仓库是 Java 17，`QuestSyncServerWiring` 生产代码早已使用同一写法且编译通过；③ 双重注册用例污染全局 `PacketReader` 注册表 ← 已删除该用例。补审 **VERDICT: PASS / 无阻断**。

**未做。**

- **客户端侧没有接线**：`nname` 频道在客户端仍未注册，客户端也从不发 `nreq` 请求。本片只是「服务端听得到并会回包」，端到端链路在运行时仍不成立。
- `registerReader()` 本身仍无单测（触碰全局注册表，保留给运行时取证）。
- 名称同步的触发时机（登录后请求、玩家改名刷新）与 `DatabaseEvent.Update(NAMES)` 等价的通知未接；奖励 claim 未开始。

### 12.114 结论：单人/集成服务器不补任务同步填充路径（2026-12-05 05:3x）

监督复核要求对「单人世界客户端库永远为空」给出二选一结论。**结论：不补填充路径，改为明确记录限制并调整阶段 5 验收措辞。**

**依据（代码与既有记录，不是推断）：**

1. `QuestSyncClientWiring.login()` 在 `integratedServer.integratedServerRunning()` 时直接返回，这是 §12.108 明确写下的**有意行为**，不是遗漏：单人下客户端与内置服共用同一个 `QuestDatabase.INSTANCE`，而 `merge=false` 的全库回包会先 `clear()`，等于用服务端权威库（含其他玩家进度）去覆盖同一份内存库，只会搬起石头砸自己的脚。
2. 该行为已有可证伪单测：`QuestSyncClientWiringTest.integratedServerLoginSendsNothingAndBuildsNoSession`；把判断翻转，这个用例就会失败（§12.108 记录过反向验证）。
3. 单人里面板显示 `No quests` 的真正原因不在同步链路：GUI 读的是**登录快照/文本导出**，不直接读 `QuestDatabase`（§12.111 的边界记录）。所以即使补一条「本地填充」，只要 GUI 仍走快照路径，面板也不会变。

**因此阶段 5 的验收措辞应为：**「服务端状态变化能刷新客户端任务状态」限**专服 + 远程客户端**（§12.111 已用真实专服 + 真实客户端证明 quest_sync 链路成立）；单人世界的 GUI 快照刷新是**另一条独立的待办**，不在任务同步链路的范围内。

**仍未做的单人相关工作：** GUI 快照路径（`LoginNameSnapshot` 同类机制）如何刷新任务列表，尚未调查；这条要单独立项，不在本卡范围。

### 12.115 `name_sync` 客户端接线（`NameSyncClientWiring`，2026-12-05 05:2x–05:4x）

**做了什么。** 把 §12.113 的「服务端听得到」补成完整链路：客户端启动注册 S2C 读取器，登录发一条全量 `nreq`，回包分片交给 `NameSyncClientSession` 应用进客户端 `NameCache`，断开时关会话。

| 位置 | 内容 |
|---|---|
| `platform/fml/client/NameSyncClientWiring`（新） | `registerReader()` 注册 `nname` reader + tick handler（两者各自 try/catch，tick 只注册一次，不在静态块里初始化）；`onLogin` 建会话并发**一条** `NameSyncRequest.everything()`（不带筛选列表）；`receive` 把分片交给会话，`APPLIED` 只走调试日志，`REJECTED` 记 warn；建会话后发送失败/应用抛异常都关会话；`onTerminal` 幂等关闭；`tick` 每 20 tick 调一次 `expireIdle()`，自身 try/catch |
| `platform/fml/client/NameSyncDebug`（新） | 系统属性 `bq.debug.namesync`，取值 `1` / `true`（忽略大小写与首尾空白）开启；未设置时零输出；日志器抛 `RuntimeException`/`Error` 时吞掉 |
| `BetterQuestingClientMod.onInitializeClient` | 在 quest_sync 之后加一行 `NameSyncClientWiring.registerReader()` |
| `NetClientHandlerLoginSyncMixin` | `Packet1Login` 头注入与 `terminate` 各加一行 `NameSyncClientWiring.onLogin/onTerminal`，与 quest_sync 同点 |

**单人/集成服务器结论：同样早退，不建会话、不发请求。** 理由与任务同步同构但是独立成立的：单人下客户端与内置服在同一个 JVM，`NameSyncServerWiring` 的 source 读 `NameCache.INSTANCE`，客户端 applier 写的也是同一个实例；全量回包是 `merge=false`，应用时会先 `clear()` 再按同一份缓存的 NBT 序列化结果重灌。这是一次自我拷贝，只会因序列化往返丢条目，不可能带来新信息。本机玩家自己的名称走的是登录快照（`LoginNameSnapshot` / `ClientPlayerNameState`），不依赖这条链路。改动把判断放在 `login()` 里，与 `QuestSyncClientWiring` 保持同一位置；`login()` 先关旧会话再早退，所以「专服 → 单人」切换不会留下悬空会话。

**失败兜底。** 从原版包处理可达的路径（`receive`）里，`accept` 的应用异常被吞并记 error，随后关会话；`closeSession()` 自身也做了 try/catch —— 审计指出原先「应用异常的 catch 里再调 close」是唯一未兜底的出口，虽然当前 assembler 的 `close()` 只清集合、理论上不抛，但「异常不逃出」不应依赖它的实现细节。注册、登录、断开、tick 四个静态入口全部 try/catch，失败只记 error，不拖垮客户端启动或包处理。

**测试（真实执行）。** `./gradlew --offline clean test` = **3999 tests / 0 failures / 0 errors / 0 skipped**（400 个 XML 类文件，2026-12-05T05:33Z；比 §12.113 的 3990 多 9，与新增用例数一致）。

- `NameSyncClientWiringTest`（7 例）：专服登录恰好发 1 个包且解回 `requestsEverything()`、两个筛选列表都未指定；单人登录不发包、不建会话，随后送来的合法全量分片不改缓存；服务端 `NameSyncResponder` + `NameCacheNameSyncSource` 真实生成的分片被应用进客户端 `NameCache`（含 OP 旗标）；关闭会话后分片被忽略、缓存不变、重复关闭无害；sender 抛异常不逃出 `login()` 且不留会话；apply 抛异常被吞、会话关闭、后续分片不再写缓存；三个调试观测点按顺序各一行。
- `NameSyncDebugTest`（2 例）：`1` / `true` / `TRUE` / `" true "` 开启，`null` / 空串 / `0` / `yes` / `false` 关闭。
- 测试夹具不是手拼 NBT：分片一律由真实的 responder 对一条独立 `NameCache` 生成，再经 `extractFragment` 取出；「会话没关」用 `merge=false` 会先清库这一点做行为断言，不是只查 null。

**审核（真实执行）。** 先试 `gemini-4-hydrogen-sonar`：网关返回 HTTP 502 `proxy_error: Antigravity 上游未接受本次请求`（整晚同因），按既有降级用 `kimi-k3` 流式只读审核，输入为完整 diff + 上下游语义说明。结论 **VERDICT: PASS / 无阻断**；三条非阻断：① 应用异常分支里 `closeSession()` 未单独兜底 ← 已采纳并修；② 「断开后忽略」用例直接调 `closeSession()` 而不是静态 `onTerminal()`（静态方法只是同一调用的 try/catch 包装，`PRODUCTION` 在单测里不可达）← 记录不修；③ 「收到分片」调试日志在 `session == null` 时也会打 ← 有意保留，便于观察迟到的孤儿分片。`kimi-k3` 未覆盖：编译、测试执行、`QuestingFragment` / `INameCache` 等签名、Java 源级别、mixin 注入点在目标环境是否触发。

**流程说明。** 本片实现稿在上一轮 worker（输出超限崩溃）里已落到工作树；本轮没有用 `opencode run` 重写同一份代码，只做逐行核对、补 `closeSession()` 兜底、重跑全量与送审。这是对既有纪律的偏离，记录在此，不当作「按流程新写」。

**证据等级：单测（客户端接线 + 通道注册路径），无运行时观察。** 下一节记录 Mac 专服 + 客户端的运行时取证结果。

**未做。**

- `registerReader()` 本身仍无单测：它会写全局 `PacketReader` 注册表，保留给运行时取证（与 §12.113 同口径）。
- `DatabaseEvent.Update(NAMES)` 等价的通知未接：应用后不会主动刷新 GUI，等 GUI 下次读缓存才可见（§12.112 已记录）。
- 玩家改名后的增量刷新未接：本片只有登录时的一次全量请求。
- 没有真实运行时观察前，不能声称端到端在运行时成立。

### 12.116 运行时观察：`name_sync` 在真实专服 + 真实客户端跑通（2026-12-05 05:43–05:47）

§12.115 缺的那条运行时证据，在提交 `d235cbf` 上拿到了。**本 run 只做源码同步、启动、读日志与文件前后对比；客户端运行由 LaunchAgent 在 Mac 的 Aqua 会话里调起。**

**构建源核对。** Mac 副本没有 `.git`，用 `git archive d235cbf | ssh m 'tar -x -C ~/code/BetterQuesting-MITE'` 同步；同步后 `NameSyncClientWiring.java` 两端 sha256 都是 `5776ed69b886815017914936c5bd2fb40ed29a2de926a63a12640b13b6eda3b6`，与提交内容一致。Mac 侧 `./gradlew --offline classes` BUILD SUCCESSFUL（arm64 Zulu 17.0.21.1）。

**环境。** macOS 27.2.1 / arm64 宿主。专服用 arm64 Zulu 17（`/Library/Java/JavaVirtualMachines/zulu-17.jdk`）；客户端用 x86_64 Zulu 17.0.20.1，经 `launchctl load` 的 LaunchAgent 在 `session=Aqua` 里启动（与 §12.111 同法）。专服世界沿用 §12.111 的 `run/world`：`QuestDatabase.json` 3 个任务，`NameCache.json` 运行前只有 1 条 `Player816`（sha256 `a6360c893ff53a6d3ea7c2add1a0b1ec62ae8904ac8ff661babb5cdc739600ad`）。

**运行方式。**

- 专服：LaunchAgent `com.postyizhan.nsserver` → `./gradlew --offline --console=plain runServer`，日志 `~/bq/namesync-server.log`。05:43:24 `Done (0.394s)!`、`Loaded BetterQuesting QuestDatabase.json`、`Loaded BetterQuesting NameCache.json`，`lsof` 显示 `java` 在 `*:25565 (LISTEN)`。
- 客户端：LaunchAgent `com.postyizhan.nsclient` → `./gradlew --offline --console=plain runClient --args="--server 127.0.0.1 --port 25565 --username EvidenceClient"`，`JAVA_TOOL_OPTIONS=-Dbq.debug.namesync=1`，日志 `~/bq/namesync-client.log`。用新用户名是为了让专服在登录时新增一条名称，否则两边计数相同、看不出变化。

**客户端日志（逐行原文，`~/bq/namesync-client.log`）。**

```
[05:44:29] [main/INFO] (STDOUT) Setting user: EvidenceClient
[05:44:31] [Minecraft main thread/INFO] (STDOUT) Connecting to 127.0.0.1, 25565
[05:44:32] [Minecraft main thread/INFO] (betterquesting) BetterQuesting namesync: sent login request (everything)
[05:44:32] [Minecraft main thread/INFO] (betterquesting) BetterQuesting namesync: received fragment 0/1 (transferId=1, totalLength=174 bytes)
[05:44:32] [Minecraft main thread/INFO] (betterquesting) BetterQuesting namesync: applied; the client name cache now holds 2 names
```

**服务端侧（`~/bq/namesync-server.log`）。**

```
[05:44:31] [Server thread/INFO] (STDOUT) EvidenceClient[/127.0.0.1:59042] logged in with entity id 46 at (-140.5, 69.0, 90.5)
[05:44:33] [Server thread/INFO] (STDOUT) EvidenceClient sent a master hash that validated
```

**NameCache 前后对比（专服世界文件）。** 运行前 1 条（`Player816`），运行后 2 条（新增 `EvidenceClient`，uuid `99343679-d4d7-54ea-b4db-14b6078bbb9f`）。`diff NameCache.before.json run/world/betterquesting/NameCache.json` 的原文：

```diff
7a8,12
> 			"name:8": "EvidenceClient",
> 			"uuid:8": "99343679-d4d7-54ea-b4db-14b6078bbb9f"
> 		},
> 		"1:10": {
> 			"isOP:1": 0,
```

客户端日志里**没有** `Loaded BetterQuesting NameCache.json` —— 这份文件只在服务端 `loadNameCache(MinecraftServer)` 里加载，客户端启动时不读它，所以客户端 `NameCache` 是从 0 条开始的，应用后是 2 条；专服文件也在登录时从 1 条变成 2 条，两边一致。

**证据等级：真实运行时观察（跨进程日志 + 磁盘文件前后对比）。** 原始日志与前后文件已复制到 `docs/evidence/namesync-2026-12-05/`（含 sha256 与关键行摘录）。可证明：真实专服 → 真实客户端登录 → 客户端发出一条全量 `nreq` → 服务端回包（1 片 174 字节）→ 客户端重组解码并应用 → 客户端 `NameCache` 从空变成 2 条（`EvidenceClient` + `Player816`），专服侧也确实记录并持久化了这两条。

**边界（不要过度解读）。**

- 回包只有**一片**（2 条名称，174 字节）；多片、乱序、超时仍只有 `NameSyncLinkTest` / `NameSyncClientWiringTest` 的单测覆盖。
- 没有 GUI 截图：名称进入 `NameCache` 后没有 `DatabaseEvent.Update(NAMES)` 等价通知，界面不会自动刷新，本片也没有名称显示面板；证据是日志与文件，不是界面。
- 服务端成功路径没有日志（设计如此：失败才 warn/error），「有去有回」由客户端的两行日志 + 服务端登录行共同证明。
- `EvidenceClient` 是本次取证用的离线用户名，它作为一条真实缓存记录留在 Mac 的 dev 世界里；`NameCache.json` 没有回滚。取证结束后已 `launchctl unload` 两个 LaunchAgent、结束 runServer/runClient 进程，`lsof :25565` 无监听。
- 未覆盖：玩家改名后的增量刷新、`DatabaseEvent.Update(NAMES)` 通知、`registerReader()` 的重复注册/失败路径（本 run 只跑了成功路径）。

### 12.117 平台能力静态探针：阶段 6/8 需要的钩子与容器 API 在 MITE 里都存在（2026-12-05 06:5x）

监督者用 `javap` / `unzip -l` 对 MITE 映射 jar（`run/.fml/remappedJars/minecraft-merged-…-3.4.2.jar`，1868 个 named class）做的**静态**探针。目的：把「阶段 6 事件桥、阶段 8 容器」这两个未知从「不知道有没有」变成「知道在哪、叫什么」。**这是编译期证据，不是运行时证据。**

**阶段 6 需要的三个事件钩子（全部存在）：**

| 需要的语义 | MITE 实际 API | 备注 |
|---|---|---|
| 方块破坏 | `ItemInWorldManager.tryHarvestBlock(int, int, int)` | 另有 `onBlockClicked(int, int, int, EnumFace)` 可拿点击事件 |
| 物品/方块交互 | `NetServerHandler.handleRightClick(Packet81RightClick)` → `EntityPlayer.onPlayerRightClickChecked` | §12.152 复核发现 `XactivateBlockOrUseItem` 已是报错并返回 false 的旧入口 |
| 经验变化 | `EntityPlayer.addExperience(int)` / `addExperience(int, boolean)` | 还有 `getExperienceLevel(int)` |
| 合成产出 | `SlotCrafting`（`crafting_result` 字段 + `onCrafting` 族）、`InventoryCrafting`、`CraftingManager` | 与 vanilla 1.6.4 同构 |

`net.xiaoyu233.fml.reload.event` 主要提供注册、重载和登录类事件。§12.152 复核 RIC 1.5.0 的实际依赖，确认 `Handlers.EntityEvent` 提供 `onDeath`。方块成功移除和点击使用 Mixin，实体死亡优先使用 RIC 回调。

**阶段 8 需要的容器/方块实体 API（全部存在）：** `TileEntity` 及 `TileEntityChest` / `TileEntityAnvil` / `TileEntityDispenser` / `TileEntityDropper` / `TileEntityBrewingStand` / `TileEntityBeacon` / `TileEntityCommandBlock` …；容器侧有 `Container`、`ContainerChest`、`ContainerHopper`、`ContainerDispenser`、`ContainerWorkbench`、`ContainerRepair`，槽位有 `Slot` / `SlotCrafting` / `SlotArmor` 等，还有 `IInventory` 与 **`ISidedInventory`**。也就是说 MITE 保留了 1.6.4 的容器体系，`ContainerBridge` 不需要发明新接口。

**结论与下一步**：阶段 6/8 的阻塞是「接线工作量」，不是「平台缺能力」。建议顺序不变（奖励领取端到端 → ContainerBridge + 提交站 → 事件桥），但每片都要带运行时证据。

**仍未验证（本探针不覆盖）**：这些方法在真实游戏循环里的调用时机与参数语义（尤其 `XactivateBlockOrUseItem` 与 MITE 自定义方块交互的配合）、`ISidedInventory` 在 MITE 方块上的真实实现、漏斗/区块卸载时的容器行为。需要一次运行时探针（mixin 打点 + 真实操作）。

### 12.118 运行时探针：`tryHarvestBlock` 确实在真实循环里被调用（2026-12-05 08:13）

§12.117 的静态探针只证明方法存在。这一片补上运行时证据，全部在 `/tmp` 取证副本完成，主线未改一行。

**做法**：两个取证 mixin（只在 `~/.hermes/scripts/bq-overlay/` 与 Mac 副本里）

- `BreakTriggerMixin`：进世界后第 6 帧、无界面时，对玩家脚下方块调 `PlayerControllerMP.clickBlock(x, y, z, EnumFace.TOP)`——走的是真实破坏路径，不是合成键鼠事件。
- `HarvestProbeMixin`：`@Inject(method = "tryHarvestBlock", at = @At("HEAD"))`，打印坐标。

**证据（MacBook 硬件 GL，单人世界即集成服务器，`-Dbq.probe.break=1`）**：

```
[08:13:17] [Minecraft main thread/INFO] (STDOUT) [bq-probe] clickBlock requested at 667,4,905
[08:13:17] [Server thread/INFO] (STDOUT)  [bq-probe] tryHarvestBlock at 667,4,905
```

两行坐标一致、线程不同（客户端主线程 → 服务端线程），说明：客户端点击确实经由真实路径到达 `ItemInWorldManager.tryHarvestBlock`，且该 mixin 挂点可用。**阶段 6 的 BlockBreak 任务可以直接用这个挂点。**

**边界**：只验了「一次方块破坏、创造模式、单人」；未验 `XactivateBlockOrUseItem`（交互）、物品掉落/耐久、专服下的同一路径、以及任务判定所需的 TileEntity/方块元数据采集。

**过程中修掉的 harness 缺陷（值得记）**：取证脚本原先用 `cp ~/bq/*EvidenceMixin.java` 拷 mixin，新探针文件不匹配这个通配符导致 mixin 未找到；另外构建步骤用 `tail` 收尾会把 gradle 的非零退出吞掉，编译失败仍会启动客户端。两处都已修（改为 `*Mixin.java` + 显式 `exit $rc`）。

### 12.119 name_sync 收尾（1/8）：回包条目整包校验（2026-12-05 09:0x–09:3x）

**对应审核条目。** Codex 0.174.0 对 `d235cbf` 的第 3 条：`NameSyncClientSession.java:97` 解码放行非法 UUID / 缺失字段的条目，全量应用会先 `clear()` 再跳过坏条目，最后仍返回 `APPLIED`。

**改了什么。**

| 位置 | 内容 |
|---|---|
| `network/name/NameSyncPayloadCodec#decode`（改） | 应用前逐条校验：`uuid` / `name` 必须是 8 号 string，`isOP` 必须是 1 号 byte；`uuid` 解析后必须与规范文本一致（挡住 Java 17 `UUID.fromString` 接受的 `1-1-1-1-1` 缩写）；`name` 允许空串（旧存档可能存空名，服务端会原样写出）。任一元素非法 → 整包 `Optional.empty()`，与 `QuestSyncPayloadCodec` 的「先判类型再读」一致。 |
| `network/name/NameSyncEntry`（注释） | 从「条目对本层不透明、codec 不校验」改为「入站由 codec 校验三键类型与 UUID 规范性」。 |
| `NameSyncTest`（改） | 删除两个「opaque 条目照常接受」用例，新增缺失字段、错误类型、不可解析 UUID、缩写 UUID、空名接受、坏元素在好元素之后等 7 例。 |
| `NameSyncLinkTest`（改） | 新增 `invalidEntryRejectsWholePayloadBeforeAnyApply`（两种坏 UUID 经真实 RIC reader 到达会话 → `REJECTED`，缓存大小与原条目不变）与 `emptyStoredNameRoundTripsThroughTheRealServerCache`。 |

**首轮复审 FAIL 与修复。** Codex 指出两点并已采纳：① 拒收空名会误伤旧存档产生的正常回包 → 允许空串并补往返测试；② Java 17 `UUID.fromString("1-1-1-1-1")` 会成功 → 要求规范化文本一致，并补链路断言。

**测试四元组（真实执行）。** `./gradlew --offline cleanTest test` = **4007 tests / 0 failures / 0 errors / 0 skipped**（400 个 XML 类文件，2026-12-05T02:2xZ）。

**审核（真实执行）。** Codex 0.174.0 只读，`--sandbox read-only`，读真实文件并对照 `QuestSyncPayloadCodec` / `NameCache`：**VERDICT: PASS**，无阻断项。复核确认解码成功后才 `apply`，坏条目不会触达 `clear()`。

**未做。** 没有运行时观察；本片只改解码校验与单测。

### 12.120 name_sync 收尾（2/8）：远程回包改用连接级会话缓存（2026-12-05 09:4x）

**对应审核条目。** 第 1 条：`NameSyncClientWiring.java:66` 远程回包写进集成服持久化用的 `NameCache.INSTANCE`，退出单人后仍异步停服的旧服可能把远程条目保存进旧存档。

**改了什么。**

| 位置 | 内容 |
|---|---|
| `platform/fml/client/NameSyncClientWiring`（改） | 新增 `SessionCacheFactory`（生产 `NameCache::new`）；`login()` 为每条连接新建一份 `INameCache` 并交给会话，`sessionCache` 字段只在会话期间持有；`closeSession()` 同时置空 `session` 与 `sessionCache`，断开即释放。生产实例不再引用 `NameCache.INSTANCE`。 |
| 类 javadoc（改） | 写明隔离理由与单人早退的新依据：单人没有远程名称来源（服务端读本机存档的权威缓存，本机玩家名由 `LoginNameSnapshot` 携带），不是「共用 INSTANCE 的自我拷贝」。 |
| `NameSyncClientWiringTest`（改） | 全部改为工厂注入；新增断言：会话缓存 `assertNotSame(NameCache.INSTANCE)`、应用后 `INSTANCE.size()` 不变、断开后 `currentCache()==null` 且旧缓存不再被写入、单人登录不创建缓存、发送/应用失败后引用释放。 |

**测试四元组（真实执行）。** `./gradlew --offline cleanTest test` = **4007 tests / 0 failures / 0 errors / 0 skipped**（400 类，2026-12-05T02:4xZ）。

**审核（真实执行）。** Codex 0.174.0 只读：**VERDICT: PASS**。复核确认 `NameCache.INSTANCE` 只交给 `CommonBootstrap` 持久化层，远程路径没有写入它的边；四条失败/断开路径都走 `closeSession()`，重连拿到新缓存。两条非阻断观察：① 远程会话缓存目前没有 GUI 消费方（队伍/邀请界面移植时才接只读查询）——记录为后续接线，不在本片扩围；② 「发送失败」用例在迟到回包后只复查引用为 null，没有直接断言原缓存未被写——在 §12.126 的测试补强里一并处理。

**未做。** 没有运行时观察；`DatabaseEvent.Update(NAMES)` 与 GUI 消费方仍未接（§12.115 已记录）。

### 12.121 name_sync 收尾（3/8）：一条请求只接受一条全量回包 + 60s 截止

**对应审核条目。** 第 2 条：登录只发一次请求，应用成功后仍接收；无首片的会话永不过期。

**改了什么。** `NameSyncClientSession` 增加 `REQUEST_TIMEOUT_NANOS = 60s`、`completed` / `expired`；`accept` 先判状态再取时钟，超截止即 `expire()`，`apply` 成功后才置 `completed` 并关闭 assembler；`isExpired()` 覆盖「一片未收」；`expireIdle()` 在截止点自行 expire 并返回 0。接线在 APPLIED 后只释放接收会话、保留已同步缓存（**该行为已被 §12.127 推翻**：成功交付后连缓存引用一起释放，§12.121 其余部分仍然成立）；REJECTED 且已过期时立即 `closeSession()`；tick 每 20 tick 两次检查截止；生产与测试共用 `DEFAULT_SESSION_FACTORY`（严格 full-only）。

**测试四元组。** `8ca0d66` 上 `./gradlew --offline test` = **4019 / 0 / 0 / 0**（400 类，Codex 在其 clone 复跑同值）。

**审核。** 四轮 FAIL 后 PASS：前几轮修了缓存保留、严格 full-only、相对时钟/回绕、tick 同轮跨截止、日志顺序、默认工厂共享；最后一轮两条（状态检查先于取时、截止用例只推进 100ns）在 `8ca0d66` 修复。Codex 反转实验：删 `expireIdle` 截止检查仅 8g 失败，恢复先取时仅 8h 失败。**未做：** 运行时观察。

### 12.122 name_sync 收尾（4/8）：名称库加载失败/隔离时停止应答

**对应审核条目。** 第 7 条：名称库隔离或加载失败后仍发 `merge=false` 空快照，客户端会清缓存。

**改了什么。** `CommonBootstrap` 新增 `nameCacheLoadAllowsSync`（只允许 LOADED / ABSENT）、`bindNameCache`、`clearNameCacheBinding`，以及生产与测试共用的 `loadNameCacheFrom(server, lifecycle)`；`QUARANTINED` 与异常路径清空绑定并 `NameCache.INSTANCE.reset()`。`NameSyncServerWiring` 注入 `NameCacheGate`（生产 `CommonBootstrap::nameCacheActiveForSync`），gate 不可用/抛异常时不构造回包。

**测试四元组。** `f415ea0` 全量 4025 / 0 / 0 / 0（400 类）；`f7f752e` 全量 4033 / 0 / 0 / 0。

**审核。** 首轮 FAIL 两条：① 遗漏 QUARANTINED 仍登记；② 测试直接传 outcome、把 `loadNameCache` 恢复成无条件绑定仍全绿。已在 `f415ea0`（QUARANTINED 清绑定）与 `f7f752e`（共享 `loadNameCacheFrom` + 真实缺失/损坏文件驱动生产 gate：ABSENT 发空全量快照、QUARANTINED 停答）修复。**未做：** 只覆盖纯 JVM，不含真实开服 smoke。

### 12.123 name_sync 收尾（5/8）：拒绝与调试日志分别限频并汇总

**对应审核条目。** 第 6 条：每个被拒分片写 WARN，开调试后逐片 INFO，可被对端刷日志。

**改了什么。** `NameSyncClientWiring` 复用 `RejectionThrottle`：拒绝日志 60s 窗口 4 条、调试日志 20 条，固定 key；被抑制条数在下次放行时带出。出口抛错时 `restoreSuppressed(carried + 1)`，生产 warn 出口不再吞异常。

**测试四元组。** `1b7fc31` = 4025 / 0 / 0 / 0；`1e7a0d3` = 4033 / 0 / 0 / 0（400 类）。

**审核。** 首轮 FAIL：写日志前已清空汇总计数，出口抛错会丢 5 条 INFO / 6 条 WARN 汇总。已在 `1e7a0d3` 修复并加两条写失败用例。**未做：** 生产日志器真实故障注入。

### 12.124 name_sync 收尾（6/8）：服务端限频 + 筛选去重/索引查找

**对应审核条目。** 第 5 条：每个合法请求都重建回包、逐项遍历筛选，重复请求可拖慢整服。

**改了什么。** `NameSyncServerWiring` 复用 `RejectionThrottle`：10s 窗口、每连接 2 条、全服 20 条、跟踪 256 连接；gate 后、读缓存前判定；连接 key 用身份哈希。`NameCache` 增加惰性名称索引（大小写不敏感、歧义为 null、更新/读入/reset 失效），`writeToNBT` 筛选改 HashSet。`NameCacheNameSyncSource` 对 UUID/名称去重，查无结果仍 merge=true 非 null 空列表。

**测试四元组。** `901cfbd` = 4029 / 0 / 0 / 0（400 类）。

**审核。** 见卡片最终复审；反转断言：删限频、删索引失效、删去重都会让对应用例失败。

### 12.125 name_sync 收尾（7/8）：回包线上字节预算封顶

**对应审核条目。** 第 4 条：允许 2 MiB 回包并一次入队全部分片，可能超过 MITE 发送队列上限。

**改了什么。** 从 MITE `TcpConnection` 写入线程字节码确认 `sendQueueByteLength > 2097152` 即 `disconnect.overflow`；新增 `SEND_QUEUE_LIMIT_BYTES` 与 `MAX_REPLY_WIRE_BYTES = 2 MiB - 512 KiB`。`s2c` 累计所有分片帧（含分片头）线上字节，超预算整条拒发（客户端只会超时，不会半应用）。

**不修的部分与理由。** 「按连接剩余预算 / 与其他登录同步共用预算」无法实现：`TcpConnection.sendQueueByteLength` 是私有字段，`INetworkManager.packetSize()` 返回的是 chunk 包列表大小，RIC 与 MITE 都没有公开剩余预算；ManyLib 只有客户端 tick hook，没有服务端发送调度入口。因此本提交只保证单条名称回包自己不可能把空队列顶到上限；跨通道统一预算需要服务端发送调度器，列为后续项。

**测试四元组。** `fb1364b` = 4030 / 0 / 0 / 0（400 类）。**审核。** 见卡片最终复审。

### 12.126 name_sync 收尾（8/8）：断开/重连测试补强

**对应审核条目。** 第 8 条：删掉 `session = null` 后断开用例仍通过；缺重连/tick 用例。

**改了什么。** `NameSyncClientWiringTest` 新增 `disconnectReleasesReferencesAndReconnectReplacesTheSession`：`closeSession()` 后会话与缓存引用必须为 null、旧会话已关闭；重连必须新建会话与缓存，并能应用新回包。删除 `session = null` 或复用旧会话都会让用例失败。另补日志写失败归还配额用例（与 §12.123 同批）。该用例在 §12.128 改名为 `terminalHookReleasesReferencesAndReconnectReplacesTheSession` 并改走 mixin 终止钩子入口。

**测试四元组。** `1e7a0d3` = **4033 / 0 / 0 / 0**（400 类）。

**未做。** 真实客户端断线重连的运行时观察未做；本片只有纯 JVM。


### 12.127 name_sync 终审（1/3）：成功交付后释放会话缓存引用

**对应审核条目。** 终审第 1 条：`APPLIED` 后只释放接收会话，`sessionCache` 留到断开/重连，测试还明确断言「缓存保留到断线」。

**改了什么。**

| 位置 | 内容 |
|---|---|
| `NameSyncClientWiring`（改） | 新增 `AppliedCacheSink` 交付出口；`APPLIED` 分支先 `releaseAppliedSession()`（同时置空 `session` 与 `sessionCache`），再把本地强引用交给出口；出口抛异常只记 error，不重建引用。 |
| `NameSyncClientWiring`（改） | 生产出口 `NO_APPLIED_CACHE_CONSUMER` 为空实现；成功日志不再是「会话缓存仍持有 N 条」（§12.130 又把文案中性化）。 |
| `NameSyncClientWiringTest`（改） | 用例改名 `appliedReplyReleasesSessionAndCacheAfterDelivery`：应用后 `currentCache()` 必须为 null、缓存经出口交付、迟到回包不得改写或再次交付；`successLogFailureDoesNotDiscardTheAppliedCache` 改断言交付对象；新增交付出口抛异常的隔离用例。 |

**不修的部分与理由（终审第 4 条）。** 远程名称当前没有 GUI 消费方，本片也不接 GUI：生产交付出口是空实现，**远程名称只供后续查询面板使用**；面板接入时替换这一个注入点即可，不需要把缓存留在接线里等断线。上游 `DatabaseEvent.Update(NAMES)` 事件通道同样未接（§12.115 已记录）。

**测试四元组。** `593f5cf` = 4034 / 0 / 0 / 0（400 类）。

### 12.128 name_sync 终审（2/3）：断线/重连用例改走真实终止钩子入口

**对应审核条目。** 终审第 2 条：断开/重连用例直接调 `closeSession()`，没有经过 `NetClientHandler` 的终止钩子。

**改了什么。** `NameSyncClientWiring` 的 `onLogin` / `onTerminal`（mixin 注入点真正调用的静态入口）改为委派 `entryPoint`，默认 `PRODUCTION`；新增 `swapEntryPointForTest` 把入口临时指向注入实例（mixin 需要真实 `NetClientHandler` 与运行中的 Minecraft，单测无法应用，注入实例是 JVM 里驱动同一入口的唯一方式）。用例改名 `terminalHookReleasesReferencesAndReconnectReplacesTheSession`：`onLogin → onTerminal（含重复终止）→ onLogin`，验证引用释放、旧会话关闭、新会话/新缓存/新请求与重连后的回包应用。另加源码级锁 `theMixinBindsTheLifecycleHooksToTheseEntryPoints`（§12.130、§12.131 两轮收紧）。

**测试四元组。** `e123bff` = 4035 / 0 / 0 / 0（400 类）。反转：让 `onTerminal` 不关闭会话 → 该用例 FAILED。

### 12.129 name_sync 终审（3/3）：一好一坏混合包整包拒绝的端到端用例

**对应审核条目。** 终审第 3 条：坏条目整包拒绝已有覆盖，缺「一好一坏」混合包在真实链路上被整包拒绝、原缓存不变的用例。

**改了什么。** `NameSyncClientWiringTest` 新增 `mixedGoodAndBadEntriesAreRejectedAsAWholeOnTheRealLink`：登录建会话缓存并直接预置 `Alpha`；`NameSyncTransportPackets.s2c` 把 `merge=false`、含 `Bravo`（好）与 `not-a-uuid`（坏）的回包编成真实分片，经 `wiring.receive` 送入；好条目在前/在后两种顺序都断言缓存仍是 1 条 `Alpha`、无 `Bravo`、会话仍在等待合法回包。`merge=false` 提供判别力：若任一层先应用好条目，缓存会先清库导致 `Alpha` 丢失。

**测试四元组。** `455806a` = 4036 / 0 / 0 / 0（400 类）。反转：`NameSyncPayloadCodec.validEntry` 无条件放行 → 该用例 FAILED。

### 12.130 复审第 1 轮 FAIL 处置：源码锁注释绕过 + 被拒后会话仍可用

**对应审核条目。** Codex 对 `455806a` 的复审：源码锁只查「整份文件出现调用字符串」，把 mixin 的 `onTerminal(...)` 注释掉仍能通过；混合包用例只断言会话非空，若解码失败分支错误置 `completed` 仍会通过。

**改了什么。** 源码锁改为结构化检查：`codeOnly()` 剥掉注释与字符串/字符字面量，`methodBody()` 用花括号配对截取方法体，再断言注入点方法体内的调用。混合包用例补尾段：两条混合包被拒后再送一条合法全量回包，必须照常应用并替换缓存。成功日志改为中性的 `applied; the name cache holds N names`（出口抛异常时结果并未交付）。合并 `swapEntryPointForTest` / `restoreEntryPoint`。

**测试四元组。** `f6c954e` = 4036 / 0 / 0 / 0（400 类）。反转：注释掉 mixin 的 `onTerminal` 调用 → 源码锁 FAILED（改前可通过）。

### 12.131 复审第 2 轮 FAIL 处置：注入点逐方法锁定 + 生命周期入口去参

**对应审核条目。** Codex 对 `f6c954e` 的两条阻塞项：① 五个断线注入点共用一个「全文件 `terminate()` 计数 = 5」，把 `onKick` 的调用挪到 `onCleanup` 后踢出路径失去清理而用例仍通过；② 断线用例只传 `null`，在 `onTerminal` 开头加 `if (handler != null) return;` 后真实断线会被跳过而用例仍通过。

**改了什么。** ① 逐个注入点按方法体断言 `onQuit` / `onKick` / `onNetworkError` / `onDisconnect` / `onCleanup` 各自体内都有 `terminate();`，并保留全文件计数 = 5 锁住没有多余调用。② 根因是入口收了一个从不读取的参数：本接线不按连接绑定（客户端同一时刻只有一条连接），因此 `NameSyncClientWiring.onLogin()` / `onTerminal()` 去掉 `NetClientHandler` 参数，mixin 与用例改无参调用，「传 null 也能过」的假象消失。

**测试四元组。** `eabf803` = 4036 / 0 / 0 / 0（400 类）。反转：把 `onKick` 的 `terminate()` 挪到 `onCleanup` 再调一次（总数 6）→ 源码锁 FAILED。

### 12.132 复审第 3 轮 FAIL 处置：钉住注入目标、生产工厂与 RIC 回调

**对应审核条目。** Codex 对 `eabf803` 的三条阻塞项：① 源码锁不看 `@Inject` 目标方法（`onDisconnect` 改绑 `cleanup()V` 仍通过）；② 单例隔离断言绕过生产工厂（把生产工厂改回 `NameCache.INSTANCE` 仍通过）；③ 混合包/回调用例绕过 `receiveFromRic` 转发。

**改了什么。** ① 新增 `injectTarget()` 逐个读取注入方法前的 `@Inject(method = "…")` 目标签名。② 新增包级 `newProductionSessionCache()` 直接取生产 `cacheFactory` 产物，断言两次不同且都不是 `NameCache.INSTANCE`。③ `receiveFromRic` 改包级可见并转发 `entryPoint`，新增用例经它送分片。

**测试四元组。** `3a03dbf` = 4038 / 0 / 0 / 0（400 类）。反转：改绑 `@Inject`、生产工厂包 `INSTANCE`、删掉转发 —— 三项分别只有对应用例 FAILED。

### 12.133 复审第 4 轮 FAIL 处置：断言改读编译产物，不再匹配源码文本

**对应审核条目。** Codex 对 `3a03dbf` 的三条阻塞项：① 注释掉整行 `@Inject` 注解后文本锁仍命中；② 生产工厂断言只覆盖 `cacheFactory`（把生产**会话工厂**改成包 `NameCache.INSTANCE` 仍通过）；③ 混合包/回调用例绕过生产 `registerClient` 注册。

**改了什么。**

| 位置 | 内容 |
|---|---|
| `NameSyncClientWiringTest`（改） | 删除 `codeOnly` / `methodBody` / `injectTarget` / `countOccurrences` 等源码文本匹配。FishModLoader 3.4.2 的 `@Inject` / `@At` 均为 `RUNTIME` retention。用 ASM 从编译产物同时读取注解与方法调用，断言六个注入方法集合恰好一致、逐个 `method` / `at` 目标，以及 `onLogin→onLogin()V`、五个断线注入点→自身 `terminate()V`、`terminate()→onTerminal()V`。 |
| `NameSyncClientWiring`（改） | 新增 `withProductionConfig(integratedServer, nanoClock, sender)`：用生产接线的 `cacheFactory` / `sessionFactory` / 日志出口 / 交付出口构造实例，只替换发送、单机开关与时钟。用例应用真实回包后断言会话缓存不是 `NameCache.INSTANCE`、`INSTANCE` 的大小与内容都没变。 |
| `NameSyncClientWiring`（改） | `registerReader()` 拆出 `registerRicReader()`。当时用例直接调用后者，把分包经 `PacketReader.clientReaders` 的 `betterquesting:nname` key 投递（`toVanilla().data` → `readPacket` → `apply`）。 |
| `build.gradle`（改） | 新增 `testImplementation "org.ow2.asm:asm:9.6"`（离线缓存已有；只用于读注解，不进入运行时）。 |

**测试四元组。** `2fc05b0` = 4038 / 0 / 0 / 0（400 类）。反转：`@Inject` 目标改绑 `cleanup()V`、生产会话工厂包 `NameCache.INSTANCE`、注册路径不注册 —— 三项分别只有对应用例 FAILED。

### 12.134 name_sync 复审第 5 轮变异验证

`NameSyncClientWiringTest` 的注册用例调用公开的 `registerReader()`，通过 RIC 注册表投递真实回包。用例暂时使用已注册的 tick 状态，结束时恢复注册守卫、reader 和入口实例。注入用例从编译产物逐个检查六个钩子的 `@At.ordinal` 和 `@Inject.require`，两者均沿用注解默认值 `-1`。隔离用例在登录前给共享 `NameCache.INSTANCE` 写入一条带 OP 标记的 `LocalOwner`，先验证远程回包已应用到独立缓存，再验证本地条目未丢失，最后恢复原缓存数据。

| 临时变异 | 失败用例 | XML 中的断言结果 |
|---|---|---|
| 删除 `registerReader()` 内的 `registerRicReader()` | `theRegisteredReaderDeliversFragmentsToTheEntryPoint` | `betterquesting:nname` 的 reader 为 `null` |
| 登录注入的 `@At.ordinal` 改为 `1` | `theMixinInjectsTheLifecycleHooksIntoTheExpectedVanillaMethods` | 期望 `-1`，实得 `1` |
| 登录注入的 `@Inject.require` 改为 `0` | `theMixinInjectsTheLifecycleHooksIntoTheExpectedVanillaMethods` | 期望 `-1`，实得 `0` |
| 生产回包交付改为 `NameCache.INSTANCE.reset()` | `theProductionConfigurationNeverWritesTheSharedCache` | 期望 `LocalOwner`，实得缺失时回退的 UUID 字符串 |

从干净工作树运行 `./gradlew --offline clean test --rerun-tasks --console=plain` 得到 **4038 / 0 / 0 / 0**（400 类）。每个变异与恢复各跑一次 `./gradlew --offline test --rerun-tasks --console=plain`。四个变异的 XML 四元组均为 **4038 / 1 / 0 / 0**，逐个恢复后均为 **4038 / 0 / 0 / 0**。

### 12.135 奖励领取通道与持久去重

独立的 `betterquesting:claim` 通过 RIC 双向注册，沿用 `RewardClaimCodec` 的 27 字节请求与 24 字节回包。客户端入口是 `RewardClaimClientWiring.sendRequest`，可通过 reader 回调消费结果。服务端要求登录同步已经握手并使用当前连接玩家的服务端身份。任务库和进度生命周期必须已为当前世界启用，缺失时拒绝领取。策略只允许身份与发奖目标一致，Ghost 和死亡状态拒绝领取。任务与发奖条件从服务端的 `QuestDatabase` 查询。普通 mutation 通道继续使用 `DENY_ALL`。

先在当前世界原子创建 `QuestClaims/<playerId>/<questId>.claim`，再标记进度和发奖。标记以玩家与任务为键，独立于当前只支持 completion-only 的进度存档。近期重复请求可从限流窗口内的已结算结果返回 `ALREADY_CLAIMED`，重启时从持久标记判断。已有存档的 `claimed` 也可阻止重复发放。标记录盘后遇到部分发奖失败或进程中断，重复请求会返回 `ALREADY_CLAIMED`。因此中断时可能少发，已经发出的部分不会随重试再次发放。清理普通任务进度不会清理同一玩家与任务的持久标记。

发奖目标使用 MITE 的背包入库或掉落、原始经验值、玩家或命令方块权限、计分板和任务完成接口。物品支持 MITE 数值 ID（`mite:<id>`）与可唯一映射到 MITE 名称的 `minecraft:` ID。选择奖励要求服务端已记录有效选项，当前协议入口只接受 `NO_CHOICE`。未选的选择奖励及奖励占位符会在落盘前拒绝整单。

| 证据 | 实测 |
|---|---|
| 单测与接线测试 | Linux aarch64 上从 `ae6579a` 读到 **4038 / 0 / 0 / 0**，本批最终源码为 **4049 / 0 / 0 / 0**（402 套件）。使用 `./gradlew clean test --rerun-tasks --console=plain` 与 Gradle JUnit XML。 |
| 专服进程启动 | Linux 专服在 `[19:46:49]` 日志注册 `betterquesting:claim`，在 `[19:46:57]` 到达 `Done (5.369s)!`。Mac 待验证。 |
| 请求被处理 | Linux 专服探针用真实 MITE `ServerPlayer` 调用 `NetServerHandler.handleCustomPayload`，经 RIC reader 到生产 handler。网络出口用内存队列捕获。握手前丢弃，握手后两次请求回 `[CLAIMED, ALREADY_CLAIMED]`，经验增加 7，钻石增加 2 并合并到一个堆叠。重启探针读取持久标记，两次均回 `ALREADY_CLAIMED`，经验与钻石增量均为 0。Mac 待验证。 |

启动行与服务端实际处理行分开取证。可用临时探针构造玩家和连接，调用真实登录事件发送 `CLIENT_HELLO`，再从服务端线程通过 `NetServerHandler.handleCustomPayload` 投递两份 codec 生成的同一领取帧。探针核对回包、玩家奖励数量与世界目录的持久标记。

**变异验证。** 每次只改表中一项，用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*<类名>.<用例>'` 运行对应用例，从 XML 确认断言失败，再按字节恢复源文件。除客户端 reader 行外均为 `RewardClaimServerWiringTest`。

| 临时变异 | 失败用例 | 期望与实得 |
|---|---|---|
| 放宽身份相等检查 | `targetMustMatchTheSenderEvenWhenTheSenderCanClaim` | `REJECTED` → `CLAIMED` |
| 跳过对已有持久标记的处理 | `reservationSurvivesReloadWithoutSavingTaskProgress` | `ALREADY_CLAIMED` → `CLAIMED` |
| 跳过发奖前的持久提交 | `registeredReaderPaysTheSenderOnceAndPersistsBeforeGrantingXp` | 发奖时持久标记断言失败，缺少首个 `CLAIMED` 回包 |
| 让窗口内的重放结果提前过期 | `reservationSurvivesReloadWithoutSavingTaskProgress` | `ALREADY_CLAIMED` → `REJECTED` |
| 从持久路径去掉玩家维度 | `completionAndReplayAreScopedToTheSenderAndQuest` | 独立玩家应获 `CLAIMED`，实得 `ALREADY_CLAIMED` |
| 反转可领性门槛 | `completionAndReplayAreScopedToTheSenderAndQuest` | `NOT_CLAIMABLE` → `REJECTED` |
| 把库或任务缺失当作进度未满足 | `missingDatabaseOrQuestAndUnsupportedChoiceFailClosed` | `REJECTED` → `NOT_CLAIMABLE` |
| 忽略持久标记写失败 | `persistenceFailureLeavesCompletionUnchangedAndAllowsALaterRetry` | `REJECTED` → `CLAIMED` |
| 删除服务端 reader 注册 | `productionReaderIsRegisteredUnderTheClaimChannel` | reader 为 `null` |
| 删除客户端 reader 注册 | `RewardClaimClientWiringTest.senderAndRegisteredReaderUseTheClaimChannelAndValidateDirection` | reader 为 `null` |
| 只读定长前缀，忽略尾随字节 | `registeredReaderPaysTheSenderOnceAndPersistsBeforeGrantingXp` | 期望两份结果，实得三份 |
| 把部分失败报告为成功 | `partialPayoutCannotReissueTheSuccessfulReward` | `PARTIAL_FAILURE` → `CLAIMED` |
| 放行未就绪奖励 | `unresolvedRewardDoesNotReserveTheClaimOrIssueTheOtherRewards` | `NOT_CLAIMABLE` → `PARTIAL_FAILURE` |

**待完成。** Mac 的分块传输已达到两端 SHA-256 一致，解包时报连接中断，随后隧道 6001 持续返回 `Connection refused`。Mac 全量测试、启动和请求处理日志待隧道恢复后分别取证。Claude 烟测返回 `403 Insufficient account balance`，异源审核尚未执行。原工作树的 `.git` 为只读，执行授权申请被拒绝。代码与本节保存在基于 `ae6579a` 的独立 `feat/claim-wiring` 分支。

### 12.136 队伍只读同步的生产接线

`betterquesting:party_sync` 通过 RIC 双向注册。生产服务端要求登录握手完成，以当前连接的 `ServerPlayer` 解析身份。复用 `RejectionThrottle`，每 10 秒每连接 2 个请求、全服 20 个。成员收到当前队伍的配置、成员角色及已完成任务数，按至少有一名本队成员留有完成记录的任务去重计数。受邀者只收到本人有效邀请对应的队伍 ID、名称和到期时间。邀请簿随 `PartyManager` 重置清空。进度库未就绪时省略完成摘要。

传输层为现有 NBT 加上请求 ID 和回包结果，沿用原编解码器及 `PartySyncRules` 的合并判定。远程登录自动请求全量视图，`PartySyncClientWiring.view()` 与 `lastStatus()` 暴露连接内存中的快照和结果。断开时释放视图和未完成请求。单人世界直接持有本机权威队伍库。

| 场景 | 结果 |
|---|---|
| 显式空 ID 列表 | 按规则跳过数据投影，额外回 `EMPTY_SELECTION` 确认，保留现有视图 |
| 玩家无队伍或库为空 | 全量回 `NO_PARTY` 并替换视图，仍可包含本人的有效邀请 |
| 请求的 ID 已失效或不可见 | 回 `STALE_SELECTION`，更新仍可见的选中项，从视图移除其余选中 ID。成员为空、队伍缺失、他人私有队伍和邀请过期共用该结果 |
| 请求满 10 秒未完成 | 客户端报告 `EXPIRED` 并拒绝迟到的回包 |
| 世界队伍库不可用或回包超界 | 回 `UNAVAILABLE` 或 `TOO_LARGE`，保留现有视图。单包上限为 32766 字节 |

| 证据等级 | 实测 |
|---|---|
| 1. 单测与接线 | `./gradlew --offline test --rerun-tasks --console=plain`，JUnit XML 从 **4049 / 0 / 0 / 0** 到 **4064 / 0 / 0 / 0**，新增 15 个测试 |
| 2. 进程启动 | Linux aarch64 上以隔离运行目录启动 `./gradlew --offline runServer --args=nogui`。20:05:07 注册 `betterquesting:party_sync`，20:05:13 到达 `Done (3.671s)!` 并加载合成队伍和两份玩家进度 |
| 3. 真实请求往返 | 无头协议探针经 `127.0.0.1:25581` 完成 MITE 加密登录和 BetterQuesting 握手，以生产服务端进行 TCP 收发。生产客户端 reader 应用了 `SNAPSHOT`（仅队伍 17，2 名成员，1 项完成）和 `STALE_SELECTION`（请求不可见队伍 99），另一个连接收到 `NO_PARTY` 与 `EMPTY_SELECTION`。探针直接调用客户端生产登录与清理入口。图形客户端及其 Mixin 的运行时触发仍待实测 |

四项变异各自以 `./gradlew --offline test --rerun-tasks --console=plain --tests '<过滤器>'` 执行。每份 JUnit XML 均为 **1 / 1 / 0 / 0**。逐项校验并恢复源码后全量复测。

| 临时变异 | `--tests` 过滤器 | 断言期望 → 实得 |
|---|---|---|
| 删除断开时的视图清空 | `*PartySyncClientWiringTest.registeredReplyUpdatesOnlyTheRemoteViewAndDisconnectClearsIt` | 断开后的队伍 ID `[]` → `[1]` |
| 全量请求返回整库 | `*PartySyncServerWiringTest.registeredReadersCarryFilteredSnapshotsAndExplicitOutcomes` | 当前玩家的队伍 ID `[1]` → `[1, 2, 3]` |
| 超时判定由 `>=` 改成 `>` | `*PartySyncClientWiringTest.expiredReplyDoesNotPopulateTheViewAndARefreshCanSucceed` | 恰好 10 秒时 `EXPIRED` → `SNAPSHOT` |
| 每连接窗口配额由 2 改成 3 | `*PartySyncServerWiringTest.throttlesOneConnectionAndRestoresItsBudgetAfterTheWindow` | 第三次放行 `false` → `true` |

异源审核待补。Claude 烟测返回 `403 Insufficient account balance`，已配置的两个 Gemini 模型路由均返回 `404 model_not_found`。

### 12.137 `setting_sync` 只读频道接线

FishModLoader 3.4.2 上通过 RIC 双向注册 `betterquesting:setting_sync`。首次完成 BQ 登录握手后，服务端向当前玩家推送快照。客户端可用 `LoginSyncClientWiring.requestSettings` 主动刷新。两条路径都使用当前世界 `QuestSettings` 中的 12 个 `LoginSettingsSnapshot` 字段。客户端以登录连接令牌校验回包，仅刷新 `ClientQuestSettingsState`。断线清理该连接的缓存。

版本 1 报文以版本和类型各一字节开头。`READ`（1）总长两字节。`SNAPSHOT`（2）带登录连接 UUID 及最多 2048 字节的 `SettingSync` NBT `data` 信封。`WRITE`（3）只检查报文头并回复两字节 `READ_ONLY`（4）。所有已握手玩家的写入同样拒绝。警告每玩家每 60 秒最多一条，全局每 60 秒最多 20 条。主动读取每玩家每秒最多四次，全局每秒最多 40 次。

`QuestSettings.json` 缺失或损坏时使用默认设置并分别记录 INFO 或 WARN。损坏原件与隔离副本保留原始字节。旧登录帧与新频道共用快照构建。已加载的值超出同步字段约束时，发送默认快照并在当前世界生命周期内记录一次 WARN。

| 证据 | 实测 |
|---|---|
| 单测与接线测试 | `./gradlew --offline clean test --rerun-tasks --console=plain` 汇总 404 份 JUnit XML，得到 **4060 / 0 / 0 / 0**，较干净副本新增 11 项。首次全量发现引导测试注册的全局任务工厂干扰两条迁移测试。将该用例限定为注册设置 reader 后全量通过。 |
| 专服进程启动 | Linux aarch64 / Java 17 的 MITE 专服启动日志出现 `BetterQuesting registered server channel betterquesting:setting_sync` 和 `Done (3.738s)!`。缺失、损坏两个独立存档分别出现 `QuestSettings.json missing; using defaults` 与 `QuestSettings.json corrupt or incompatible; quarantined, using defaults`。 |
| 真实往返 | 无头客户端经本机 TCP 登录同一专服版本，使用生产客户端 reader 应用回包。正常、缺失、损坏三组均完成登录推送、主动读取和拒写后的再读。正常组收到 `Authoritative fixture` / `17`，另两组收到默认空包名 / `0`。每组三次写入均返回 `READ_ONLY`，专服各记录一条拒绝警告。客户端每次用真实回包覆盖缓存中的验证值，断线后缓存为空。损坏原件和隔离副本的 SHA-256 一致。 |

每次反转只改一处，使用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*<类名>'`，保存失败 XML 后还原源码，最终从全量 XML 复核。

| 临时变异 | 失败用例 | XML 摘要 |
|---|---|---|
| 移除非法同步值的默认回退，重新抛出验证异常 | `QuestSettingsLifecycleTest.invalidPersistedValuesFallBackToDefaultsForSync` | 8 测试，1 失败，`IllegalArgumentException: packVersion must be non-negative` |
| 跳过写入拒绝分支 | `SettingSyncServerWiringTest.authenticatedWritesReceiveAnExplicitRefusalAndOneLogPerWindow` | 3 测试，1 失败，首个窗口预期一条日志 `[0]`，实得 `[]` |

图形客户端验证待补。Claude CLI 两次烟测均返回 `403 Insufficient account balance`，异源审核待通路恢复。

### 12.138 Loot Chest 方块、原生容器与持久发放

上游 `ItemLootChest` 的加权分支在右键时选组、抽取并发放，随后发送展示报文。本片提供可放置的箱子和每个放置实例的持久结果。参考 [ItemLootChest.java](../BetterQuesting-master/src/main/java/bq_standard/items/ItemLootChest.java#L117) 与 [LootSaveLoad.java](../BetterQuesting-master/src/main/java/bq_standard/handlers/LootSaveLoad.java#L28)。

- `BetterQuestingRegistry` 注册方块及其 TileEntity，放置物品由 RIC 创建。区块 NBT 保存放置实例的 UUID，拆除即消耗该实例，历史记录随世界保留。
- 当前服务端从世界根的 `QuestLoot.json` 只读加载 `groups:9`。已有的结构验证和原件保全先执行，再用 `LootRegistry` 加载被保全的快照。首次开箱使用服务端 RNG 加权选组和抽取条目。组缺失、列表损坏或选中物品无法解析时存下空结果并记录原因。
- 首次有效领取把 `LootClaimFrame` 和领取者一起写入 `betterquesting/LootChests/<箱子 UUID>.json`，完成原子文件替换后调用 MITE 的背包入库或掉落。重开可预览原结果，每个服务端身份至多获发一次。发放中途失败时保留已经写入的领取记录。
- 原生窗口复用 `ServerPlayer.displayGUIChest` 和 `ContainerChest`。箱子区域使用只读 `ISidedInventory`，同步标题及最多 54 槽的物品类型、数量和损伤值。奖励的 NBT 留在实际发放栈上。方块实体存档、完整抽取记录与领取者清单留在服务端。注册、tick 和窗口字节码见 [platform-probes.md](platform-probes.md#2026-12-05-loot-chest-原生容器)。

| 证据 | 实测 |
|---|---|
| 全量 JUnit XML | `./gradlew --offline clean test --rerun-tasks --console=plain`，干净基线 407 份 XML 为 **4075 / 0 / 0 / 0**。最终 410 份 XML 为 **4089 / 0 / 0 / 0**，新增发放 8 项、容器与方块实体 3 项、组加载 3 项。 |
| 专服首次开箱 | 实际放置方块、创建 TileEntity 并调用右键入口。真实 `ServerPlayer` 获发 2 个苹果，`Packet100OpenWindow` 的 window ID 与服务端容器一致，`Packet104WindowItems` 的展示栈数量为 2 且无奖励 NBT。普通点击与 shift-click 均无法移动展示栈。包由探针的内存连接捕获。 |
| 专服重启 | 把配置数量改成 7 后重启，区块载入同一箱子 UUID。原玩家获发 0，另一玩家获发原抽取的 2，展示仍为 2。 |
| 缺失与损坏 | 缺失 `QuestLoot.json` 时落下空结果并记录缺组警告。用错误类型的 `rewards` 重启时记录具体错误，新放置的箱子打开为空，已有箱子保留快照。 |

变异逐项运行 `./gradlew --offline test --rerun-tasks --console=plain --tests '<类名和用例>'`。三次 XML 四元组均为 **1 / 1 / 0 / 0**。每次核对变异行和 XML 后按字节恢复源码，再执行上表的全量测试。

| 临时变异 | 失败用例 | 断言证据 |
|---|---|---|
| 跳过领取者检查 | `LootChestServiceTest.recordsEachClaimBeforePayingAndRejectsDuplicatesAcrossReloads` | 期望发放 1 次，实得 2 次 |
| 对已有记录再次走抽取分支 | `LootChestServiceTest.reopensTheOriginalRollWithoutDrawingAgain` | 重开已保存的箱子时再次调用 RNG |
| 允许拿取展示槽 | `LootChestInventoryTest.displaySlotRejectsPickupAndPlacement` | 期望 `canTakeStack` 为 `false`，实得 `true` |

图形客户端点击验证待补。异源审核通道故障，Claude CLI 两次烟测返回 `403 Insufficient account balance`，两个已配置的 Gemini 路由均返回模型不存在。

### 12.139 提交站方块、TileEntity 与容器

用 Fish 的 `TileEntityRegisterEvent` 注册存档 ID `submit_station`。用 RIC 的 `IGameRegistry` 注册方块和方块物品，MITE ID 由 `IdUtil` 分配，实际注册名为 `tile.betterquesting.submit_station`。TileEntity 用原生 `ItemStack` 供容器和漏斗操作，保存时将当前物品写入 `SubmitStationState` 的 `input`、`output`，与 owner UUID、quest ID 和 task index 一起写入区块 NBT。完成重置只清绑定。无法解码的旧槽位 compound 原样保留，直到槽位被替换。

服务端每十 tick 取当前任务定义，按 `SubmitStationPump` 提交或退回物品，完成时清除绑定。已打开的窗口使用原版槽位、光标和属性同步。漏斗沿用 `SubmitStationState` 的双槽枚举、空输入槽的任务匹配和输出槽的取出规则。上游参考位置为 `blocks/TileSubmitStation.java:248`、`:353`、`:387`、`:436`、`blocks/BlockSubmitStation.java:40` 及 `core/BetterQuesting.java:104`，均在 `BetterQuesting-master/src/main/java/betterquesting/` 下。

右键使用两字节 S2C `betterquesting:oss` 启动对应客户端容器。窗口 ID 来自 MITE 原版计数器。客户端做槽位布局上的点击预测，任务匹配、库存和光标以服务端为准。有效点击按原版事务运行，服务端对可能有预测差异的成功事务同步库存及光标。MITE 调用链及 Access Widener 目标见 [平台探针](platform-probes.md#container-gui-与提交站)。

真机保存最初重现 `QuestProgressPersistence` 拒绝非空任务进度。现在原生 Retrieval 计数以 `miteTaskProgressFormat:8` 版本 `1` 写入玩家进度文件。加载核对当前任务的索引、factory ID 和路径 UUID。版本适用的快照省略空任务记录，已迁移旧档使用原有 manifest 刷新流程。旧的 completion-only 格式和旧单文件迁移仍按原校验接收。

三轮反转分别使用 `./gradlew --offline test --rerun-tasks --console=plain --tests '<过滤条件>'`。核实源码与失败 XML 后逐项恢复。

| 临时变异 | XML 四元组 | 唯一失败用例 |
|---|---|---|
| 移除退回分支向输出槽写入 | 7 / 1 / 0 / 0 | `TileSubmitStationTest.rejectedStackWaitsForAnEmptyOutputThenMovesWithoutChangingProgress`，输出为 `null` |
| 移除输出槽的 NBT 写入 | 1 / 1 / 0 / 0 | `TileSubmitStationTest.reloadRestoresBothLiveStacksAndStationBinding`，恢复的输出槽为 `null` |
| 移除 Retrieval 计数的路径 UUID 校验 | 1 / 1 / 0 / 0 | `QuestProgressPersistenceTest.foreignCounterInNativePlayerFileIsRejectedBeforeApplication`，错误归属的写入未抛 `IOException` |

Linux aarch64 / Java 17 隔离专服用原版漏斗投入两颗钻石并完成任务，从另一个提交站的输出槽取走两根木棍、保留其输入槽的三颗钻石。拆站掉出两个槽的物品并保留标签。`save-all`、`stop` 后用同一存档重启，复读绑定的 owner、quest、task，三件带标签的输入、两件输出，以及计数为 `2` 的已完成任务。首次运行日志中的检查标记为 `HOPPER_TICK_DROP_OK`，同存档重启的标记为 `REOPEN_OK`。

专服运行探针向原版 `onPlayerRightClickChecked` 提供实际方块的命中结果，无头 TCP 客户端先收到 `betterquesting:oss`，随后收到同一窗口 ID 的 38 槽初始快照。专服原版点击和关闭 handler 验证越界槽和旧窗口 ID 被挡、输出只取出一次、光标持有四件物品、输出槽和未绑定输入槽拒绝写入，关闭后重新打开分配新 ID。日志分别使用 `OPEN_OK` 和 `WINDOW_CHECKS_OK` 标记。无头 TCP 证据覆盖开窗和初始库存，后续事务在专服包处理器内执行。

回归覆盖增加 7 项 TileEntity、2 项窗口帧及 4 项 Retrieval 进度持久化测试。`./gradlew --offline clean test --rerun-tasks --console=plain` 的最终 XML 为 **4088 / 0 / 0 / 0**。

`station_edit` 的生产接线见 §12.142。玩家在游戏内选择绑定目标、流体和图形客户端实机验证待后续。Claude CLI 两次只读烟测均返回 `403 Insufficient account balance`，异源审核未能执行。

### 12.140 `quest_edit` 服务端执行

`CommonBootstrap` 注册 RIC 服务端频道 `betterquesting:quest_edit`。`QuestEditRequest` 在现有方向绑定的 mutation 帧中携带连接 token、operation ID 和有界 NBT，NBT 的 `revision` 为非负 long。处理器使用当前登录连接已有的去重会话，成功后缓存回复，拒绝或存档失败后同一 operation ID 可以重试。版本号针对整个任务库，每次成功持久化递增并随任务库保存。版本冲突会在聊天中给出当前版本，成功、拒绝和 I/O 失败也通过服务器聊天回送。

- 集成服房主、原生 OP 和世界配置的管理员可编辑。Loom 重映射 jar 的 `javap -p -c` 显示 MITE 的 `ServerConfigurationManager.isPlayerOpped` 恒为 `false`，`DedicatedPlayerList.loadOpsList` 清空 OP 集合。`IntegratedPlayerList.allowUserToConnect` 会拒绝忽略大小写后匹配房主名的远程连接。专服管理员名单位于世界的 `betterquesting/QuestEditors.txt`，每行一个服务端解析出的标准小写 UUID，支持空行和 `#` 注释。名单在世界加载时读取，缺省为空。权限拒绝每次都回复玩家，日志由 `RejectionThrottle` 按身份及全局限频。RIC 1.5.0 的 `Packet250CustomPayLoadMixin` 将接收侧频道名长度放宽至 32767，包体仍遵循 32766 字节上限。
- `CREATE=3` 可在服务端分配缺失的任务 ID，并用可选的线路 UUID 将整个创建批次加入现有任务线。`EDIT=0` 接受任务属性及前置列表的补丁，复用服务端已有的任务、奖励与玩家进度。`DELETE=1` 同时移除该任务的各线成员资格和其他任务对它的前置引用。`SORT=4` 使用目标线路 UUID 和该线全部已知任务 ID 的排列，排序与现有坐标一起存盘。`COMPLETE=2` 保留编解码并在服务端返回明确拒绝。原动作编号见 `BetterQuesting-master/src/main/java/betterquesting/network/handlers/NetQuestEdit.java:48`，上游的章节排序见同目录 `NetChapterEdit.java:169`。
- 校验在工作副本完成。前置引用要求双方共享至少一条任务线，两个尚未归入任务线的任务也可以互相引用。批次中新创建的任务可以被同一批次引用。检测自环和经已有任务闭合的环，检查请求中的 UUID、重复项、字段白名单、类型、范围及长度。名称最多 128 个 UTF-16 单元，描述最多 4096 个，其他可编辑文本最多 256 个。已有任务和奖励表可原样随完整配置传回。
- `QuestDatabasePersistence` 在持有任务库和任务线锁时发布工作副本，由原世界存档写入器替换 `QuestDatabase.json` 一次。保存失败会在放锁前恢复原对象、线路顺序和删除记录，版本也保留原值。删除 ID 随任务库写入，玩家进度加载只过滤明确删除的任务，迁移源文件仍参与原有校验。这处理了任务库写入成功后、玩家文件下一次保存前重启的情况，并防止复用旧 ID 时恢复历史进度。

变异前定向 XML 为 **69 / 0 / 0 / 0**。两次分别执行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestEditTransactionTest' --tests '*QuestEditServerWiringTest' --tests '*QuestEditCodecTest'`，核对变异源码、失败 XML 和恢复后的文件 SHA-256。

| 临时变异 | XML 四元组 | 失败用例与观察 |
|---|---|---|
| 去掉保存异常后的原数据库恢复 | 69 / 2 / 0 / 0 | `QuestEditTransactionTest.failedSaveRestoresBothDatabasesAndKeepsDirtyPlayersUnchanged`、`QuestEditServerWiringTest.realWriteFailureLeavesOriginalFileAndLiveStateAndRetryCanCommit` 均期望原任务，实得 `null` |
| 去掉前置环检测调用 | 69 / 2 / 0 / 0 | `QuestEditTransactionTest.rejectsCycleThroughUneditedQuestsAndDiscardsTheWholeBatch`、`QuestEditTransactionTest.rejectsSelfCycleOnCreate` 均期望 `Rejected`，实际提交成功 |

恢复源码后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，415 份 JUnit XML 合计 **4125 / 0 / 0 / 0**，基线为 **4102 / 0 / 0 / 0**。

待接编辑器 GUI、客户端读取编辑版本与数据刷新、任务和奖励结构编辑，以及真实客户端对专服的联机验证。异源审核仍待补，Claude 烟测返回 `403 Insufficient account balance`，两个已配置的 Gemini 路由报告模型不存在，Gemini CLI 账户返回 `403`。

### 12.141 `invite_sync` 真实通道

RIC 双向注册 `betterquesting:invite_sync`。客户端用 `InviteSyncClientWiring.invite`、`accept`、`decline` 发请求。服务端从当前握手连接解析玩家身份，复用现有连接的 operation ID 去重。S2C 的收件箱和撤销沿用 §12.97 编解码器。客户端应用到连接内存视图后才回 ACK，服务端只确认同一连接的投递 ID。退出会清理客户端视图、结果和服务端投递记录，重连会收到该玩家仍有效的邀请。

| 路径 | 行为 |
|---|---|
| `POST` | 检查世界队伍设置、队伍存在性、邀请者角色、在线目标、MITE 玩家封禁名单和目标队伍成员关系。服务端入簿后向受邀连接推送 `INBOX`，向邀请者回 `SENT`。请求可提交最长五分钟的相对时长，绝对期限由服务端时钟计算。收件箱的 512 条上限用于约束同步包，现有队伍模型为不限人数。 |
| `DECLINE` | 消耗请求连接所属玩家的邀请，同时回 `DECLINED` 并撤销客户端条目。 |
| `ACCEPT` | 再查请求者当前队伍和邀请有效性。接受只提交 `MEMBER` 和消耗邀请，成员资格走既有世界保存周期。请求者收到 `ACCEPTED` 和撤销推送。 |
| 过期 | `expiry <= now`。服务端每 20 tick 清理并推送 `EXPIRED`。同一连接在清理后才提交的近期请求也回 `EXPIRED`。 |

`PartyInvitations.acceptInvite` 保留既有布尔契约。新增的 `statusOf` 与 `consumeInvite` 区分缺失、有效、过期，`writeActiveInbox` 只序列化指定玩家当前有效的邀请。拒绝日志按连接和全局限频，业务结果仍逐请求回送。

| 证据等级 | 实测 |
|---|---|
| 1. 单测与接线 | `./gradlew --offline clean test --rerun-tasks --console=plain`。417 份 JUnit XML 合计 **4143 / 0 / 0 / 0**，相比干净基线新增 18 个测试。 |
| 2. 进程启动 | Linux aarch64 / Java 17 上以隔离运行目录执行 `./gradlew --offline runServer --args=nogui`。22:40:07 注册频道，22:40:10 到达 `Done (1.665s)!` 并加载合成队伍存档。 |
| 3. 真实请求往返 | 两个无头连接经 `127.0.0.1:25583` 完成 MITE 加密登录和 BetterQuesting 握手。实测 `OFFLINE`、`SENT`、目标连接收到 `INBOX` 后回 ACK、旁路连接收到 `UNKNOWN_DELIVERY`、主动拒绝和服务端过期。重连恢复相同期限，接受后既有 `party_sync` 回报队伍 17 的两名成员。无头探针调用生产客户端 reader 和连接钩子，图形客户端中的 Mixin 自动触发待实测。 |

两项变异各自执行以下命令，核对失败 XML 后逐项恢复，两个源码文件的 SHA-256 与变异前一致。

```sh
./gradlew --offline test --rerun-tasks --console=plain \
    --tests '*InviteSync*' --tests '*PartyInvitationsTest' --tests '*PartySync*'
```

| 临时变异 | XML 四元组 | 用例与断言期望 → 实得 |
|---|---|---|
| 离线目标改用用户名派生身份继续入簿 | 189 / 1 / 0 / 0 | `InviteSyncServerWiringTest.offlineTargetGetsNoBookEntryAndSenderGetsAnExplicitResult`，`OFFLINE` → `SENT`，`[]` → 队伍 17 的邀请 |
| `statusOf` 跳过服务端过期判断 | 189 / 4 / 0 / 0 | `InviteSyncServerWiringTest.acceptAtDeadlineReturnsExpiredWithoutJoining`，`EXPIRED` → `ACCEPTED`。`PartyInvitationsTest.activeSnapshotUsesTheServerClockWithoutConsumingExpiredInvites`，`EXPIRED` → `PENDING`。`expiredInviteIsStillConsumed`、`nonNumericExpiryIsStoredAsExpiredAndCleaned`，`false` → `true`。 |

异源审核待补。Claude 烟测返回 `403 Insufficient account balance`，已配置的 `gemini-4-hydrogen-sonar` 与 `gemini-4-carbon` 均返回 `404 model_not_found`。

### 12.142 `station_edit` 提交站编辑通道

`CommonBootstrap` 注册 RIC C2S 频道 `betterquesting:station_edit`。`StationEditRequest` 复用 §12.93 的字段编解码，外层使用有界 mutation 帧、当前登录连接 token 与会话内 operation ID。服务器通过聊天返回结果，拒绝日志按玩家和全局限频。上游动作编号以及 `SETUP` 绑定发送者的依据见 `BetterQuesting-master/src/main/java/betterquesting/network/handlers/NetStationEdit.java:28–62`、`:65–94`。已解析但尚未解锁或完成的任务仍可绑定，按 `StationEditRouter` 的判定记录 `SuspiciousPackets` 警告。

- 复用 §12.140 的任务编辑权限。放置时写入服务端确认的 `stationOwner` UUID，队长权限根据该玩家在本世界的当前队伍判定。该 UUID 在解绑后仍保存在区块中，旧版已绑定提交站从旧 `owner` 恢复归属。无归属的提交站首次绑定需要任务编辑权限。提交进度的 `owner` 仍取发起绑定的玩家。
- 目标限定为发送者当前世界和交互距离内已加载的提交站方块。核对区块内方块类型、TileEntity 实例的世界及三个绝对坐标。映射 jar 的 `Chunk.getChunkBlockTileEntity` 可在读时创建 TileEntity，所以编辑查询直接读它使用的区块坐标键。目标缺失、坐标不符、无权限、两个槽任一有物品或 `SETUP` 的任务不存在都会在写入前收到拒绝。槽位检查也覆盖保留的旧档物品 NBT。空槽提交站可重置已失效的绑定。
- 请求成功路径通过当前区块加载器同步生成该区块的 Anvil NBT，然后交给原生写入队列。`javap -p -c` 核对了 `AnvilChunkLoader.saveChunk` 调用 `writeChunkToNBT` 和 `addChunkToPending` 的顺序，以及公共入口吞掉同步序列化异常的行为。编辑直接调用这两个方法并检查世界保存锁。入队前抛出的保存异常恢复原绑定。MITE 的区块 `Level.TileEntities` 是校验值，列表字段为 `Level.TileEntityData`。

定向基线为 **58 / 0 / 0 / 0**。两次反转各执行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*StationEdit*' --tests '*TileSubmitStationTest' --tests '*SubmitStationWindowTest'`。核对失败 XML 与变异源码后逐次恢复，校验源码与各实验前字节一致。

| 临时变异 | XML 四元组 | 失败用例与断言 |
|---|---|---|
| 移除槽位占用检查 | 58 / 3 / 0 / 0 | `occupiedSlotRejectsBothActionsWithoutChangingInventoryOrBinding` 的输入、输出用例均误返回绑定成功。`opaqueSavedItemAlsoPreventsReset` 误返回重置成功。 |
| 移除 TileEntity 三轴坐标比对 | 58 / 3 / 0 / 0 | `mismatchedTileCoordinatesRejectTheEdit` 的 X、Y、Z 三个用例均误返回绑定成功。 |

恢复后全量执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，418 份 JUnit XML 合计 **4160 / 0 / 0 / 0**。17 项新增回归覆盖注册、权限、旧档归属、拒绝原子性、绑定和重置 NBT 往返、会话去重及保存失败重试。

Linux aarch64 / Java 17 上以隔离存档运行 `./gradlew --offline runServer --args=nogui`。专服探针通过 MITE 放置入口放下两个队员提交站，再用真实 `NetServerHandler.handleCustomPayload`、RIC reader 和捕获发包的内存连接执行握手及编辑。队员收到拒绝，同队队长完成绑定。容器窗口属性依次发出 `[0, 1, 0]`，拒绝占用槽位的重置时原四件物品仍在输出槽，关闭区块保存时绑定回滚，恢复保存后同一 operation ID 可重试。`BIND_DISK_OK`、`RESET_DISK_OK` 和 `TWO_STATIONS_DISK_OK` 来自在全世界保存前直接读取 region NBT 的检查。正常停服后用同一存档重启，`RESTART_OK` 确认一站已绑定、一站解绑空槽，两站保留放置者 UUID。当前 TileEntity 的存档注册名是 `betterquesting:submit_station`。

图形客户端的任务选择界面与实机验收待后续。Claude 烟测返回 `403 Insufficient account balance`，Gemini 两个已配置的模型路由均报告模型不存在，Antigravity CLI 返回 `403`。同一已配置审核网关的 `qwen3.8-flash` 进行了两轮只读补审。补充放置时的服务端身份回退后，复审确认空槽重置与权限逻辑符合要求，对保存路径给出目标平台条件通过。其不同 Minecraft 版本与自定义区块加载器的兼容性顾虑超出本批目标，1.6.4-MITE 的实际保存路径已由上述专服探针验证。指定的 Claude/Gemini 审核待补。

### 12.143 `score_sync` 与 `task_checkbox` 接线

- 两个频道均由 RIC 双向注册，使用有版本和方向的外层信封，沿用 §12.99 的 NBT 读数和点击字段。服务端按当前登录连接确认 token 与玩家身份。客户端只将回包应用到匹配连接的内存视图，断开时清空读数与操作结果。
- `score_sync` 在握手回包之后推送，客户端也可主动刷新。读取玩家在原生显示槽及自己已解锁或完成的非隐藏任务中可见的已有分数。设为完成后可见的任务只在完成后纳入。Loom 重映射 jar 的 `javap -p -c` 核实 `Scoreboard.func_96510_d(name)` 查该玩家已有条目，缺失时返回一个未登记的空 map。分批按实际 modified UTF-8 字节数和条目数计算，覆盖恰好 32766 字节的回包，整行放不下的目标记限频日志。首包替换当前玩家完整视图，后续包合并，空视图可以清除旧读数。上游选人范围及 `merge` 依据见 `BetterQuesting-master/src/main/java/bq_standard/network/handlers/NetScoreSync.java:29–48`。内层分数格式见同一源码树的 `bq_standard/ScoreboardBQ.java:43–51` 和 `bq_standard/ScoreBQ.java:34–43`。
- `task_checkbox` 用 `StandardChannelRules` 校验任务类型、可点击状态和完成状态。所属任务须对当前玩家解锁、可查看且尚未完成。首次点击写入该玩家的 `completeUsers`，复用 `miteTaskProgressFormat:8` 版本 `1` 原子替换该玩家进度文件。文件替换前的保存失败恢复点击前状态并回 `SAVE_FAILED`。玩家文件已替换而旧迁移清单刷新失败时回 `SAVE_PENDING`，保留内存完成状态并在世界保存时重试。会话缓存内重发已提交的 ID 回 `DUPLICATE`。新 ID 点已选项回 `ALREADY_COMPLETED`，其他拒绝包括 `FORBIDDEN`、`UNKNOWN_TASK`、`NOT_CLICKABLE`。一次点击只变更当前玩家。
- 请求窗口为一秒。计分板每玩家 4 次、全局 40 次，checkbox 每玩家 8 次、全局 80 次。两频道共用既有拒绝日志上限，每十秒每玩家 3 条、全局 30 条。

变异前定向 JUnit XML 为 **15 / 0 / 0 / 0**。两次均执行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*StandardChannelServerWiringTest'`，核实源码 diff 和失败 XML 后恢复，校验和与变异前一致。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 用服务端当前 token 代替请求 token 校验 checkbox 归属 | 15 / 2 / 0 / 0 | `anotherConnectionsTokenCannotClick`、`bothChannelsLimitRequestsAndTheirRejectionLogsSharePlayerAndGlobalBudgets` 均期望 `FORBIDDEN`，实得 `CHECKED` |
| 移除已完成 checkbox 的拒绝分支 | 15 / 1 / 0 / 0 | `completedCheckboxStaysCheckedAndReturnsAnExplicitResultForANewClick` 期望 `ALREADY_COMPLETED`，实得 `CHECKED` |

`./gradlew --offline test --rerun-tasks --console=plain` 的 421 份 XML 汇总 **4183 / 0 / 0 / 0**。新增 23 项测试覆盖 RIC reader 往返、生产注册与生命周期调用点、只读可见性、计分板分批、限频、落盘重读及旧档迁移和重试。

图形客户端的 checkbox 面板接入和真实联机验收待后续。Claude 烟测两次返回 `403 Insufficient account balance`，两个已配置的 Gemini 路由均返回 `model_not_found`。对 Qwen 补审提出的疑点逐项复核，确认索引查询由 `Map.get` 处理，空快照清理旧读数，含 NUL 与代理对的回包符合字节上限，客户端结果缓存保留较新的 ID，迁移清单刷新失败时保留已提交进度。Claude/Gemini 异源审核待补。

### 12.144 `loot_sync` 战利品组清单接线

- `betterquesting:loot_sync` 由两侧 RIC reader 注册。服务端从世界启动时加载的 `QuestLoot.json` 生成只读清单，每组包含 ID、原名称和奖励条目数。握手回包后推送首片，客户端也可主动刷新。有效空库返回 `AVAILABLE` 和空清单，缺失、不可读取或无法解析的库返回 `UNAVAILABLE`。
- 读、续片、编辑和导入校验当前登录连接的 token。编辑和导入只读取请求头，每次有效请求回复 `READ_ONLY`，并共用每 60 秒每玩家 1 条、全局 20 条的拒绝日志预算。读和续片共用每秒每玩家 24 次、全局 480 次的请求预算。
- 清单总长上限为 16 MiB，单片连同两层头部最多 32766 字节。Loom 重映射 jar 中 `TcpConnection.processReadPackets` 超过 2 MiB 的发送队列会触发 `disconnect.overflow`。客户端每收一片续取下一片，完整校验后替换视图，30 秒无进展时释放未完成的组装。客户端收到 `UNAVAILABLE` 即发布空清单，断开时清理连接内存中的清单和分片。

Linux aarch64 / Java 17 专服与无头 TCP 探针通过生产 reader 往返。普通库返回两个组。缺失库和损坏库均完成登录并返回 `UNAVAILABLE`，有效空库完成登录并返回 `AVAILABLE`。四种场景都验证了主动刷新的结果和断开清理，每组 3 次编辑或导入均收到 `READ_ONLY`，专服各记录一条拒绝警告。另有 2,203,212 字节的回包经 68 片完整应用。四份存在的测试存档在运行前后的 SHA-256 一致，缺失的存档路径仍为空。

两次变异均用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*LootSync*Test'` 执行。定向基线为 **18 / 0 / 0 / 0**。核对源码和失败 XML 后恢复文件，两份源码校验和与变异前一致。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 断开时保留客户端视图 | 18 / 2 / 0 / 0 | `disconnectClearsTheAppliedSummaryAndPreventsLatePacketsFromRestoringIt`、`ignoresOldHandlersAndTokensAfterReconnect` 均仍可读到旧组 |
| 让 `EDIT` 绕过拒绝分支 | 18 / 1 / 0 / 0 | `editsAndImportsAlwaysReturnReadOnlyAndShareTheWarningBudget` 中两次编辑实得 `AVAILABLE`，两次导入仍为 `READ_ONLY` |

最终执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，424 份 JUnit XML 汇总 **4201 / 0 / 0 / 0**，较开工基线新增 18 项。

战利品浏览 GUI 待后续。Claude 两次烟测返回 `403 Insufficient account balance`，两个已配置 Gemini 路由均返回 `404 model_not_found`，指定异源审核待补。

### 12.145 观察站方块、六面扫描与展示帧

`BetterQuestingRegistry` 注册 `BlockObservationStation`、对应的方块物品和 `betterquesting:observation_station` TileEntity。实际放置时写入服务端解析的放置者 UUID，沿用上游的 `owner` 字符串 NBT。图标使用上游顶底与侧面纹理。上游对应位置为 `BetterQuesting-master/src/main/java/betterquesting/blocks/BlockObservationStation.java:22–56` 和同目录 `TileObservationStation.java:123–139`。

只有放置者的服务端右键会排入扫描。同一站只保留一个请求，按 `ObservationStationPump` 的 20 tick 周期就绪。`MinecraftServer.getTickCounter()` 把不同维度的观察站限制为每服务端 tick 一站。每站在一个 tick 内读完六面，避免两次 tick 之间的物品搬动重复计数。等待期间换世界、死亡、断开或离开使用距离会清除请求，拆除仍有请求的站会返回目标缺失。

只读直接相邻且允许该玩家使用的 `IInventory`，每个容器最多读取 128 槽。空容器、无可读容器、目标缺失、越过世界边界、未加载区块和槽数超限都能在结果中区分。未加载或超槽数时可展示已经读取的内容，任务分发等待有完整输入的扫描。世界边界之外的面从可扫描范围排除。上游的六面和非空门见 `TileObservationStation.java:42–65,85–105`，平台边界见 [平台探针](platform-probes.md#观察站方块相邻库存与展示帧)。

展示使用原版定向 `Packet3Chat`，服务端按物品、子类型和显示名称汇总数量，最多显示 24 行并报告剩余类数。状态与跳过原因提供中英文键，客户端用原版聊天 HUD 渲染。任务分发使用同一份完整物品快照，只给放置者的活跃 Retrieval 任务计数。部分进度按新快照重算，`groupDetect` 重算全部要求。依据 `BetterQuesting-master/src/main/java/bq_standard/tasks/TaskRetrieval.java:252–263,309–325`，计数不扣库存。只有任务进度持久层可写时才分发，变化通过 `QuestProgressLifecycle.markDirty` 进入既有保存流程。

Linux aarch64 / Java 17 隔离专服通过原版放置和 `onPlayerRightClickChecked` 触发观察站。捕获的内存连接帧证明同时请求的两站在第 20 和 21 tick 分别回包，空箱给出空结果，非放置者收到拒绝。重复扫描两颗钻石仍计两颗，第二个箱子加入一颗后合计三颗并完成任务，两箱原物品均保留。等待中的第二站拆除时返回目标缺失。同一世界重启后重新读出第一站的 TileEntity 注册名和放置者 UUID。日志标记为 `CADENCE_EMPTY_OK`、`RETRIEVAL_AND_REMOVAL_OK` 和 `REOPEN_OK`。

定向测试命令为 `./gradlew --offline test --rerun-tasks --console=plain --tests '*ObservationStation*'`，变异前 XML 为 **39 / 0 / 0 / 0**。每轮只替换一个条件，核对差异和 XML 后复原，复原源码与原副本逐字节相同。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 移除服务端每 tick 的扫描上限 | 39 / 1 / 0 / 0 | `sharedTickBudgetDefersSecondStationWithoutReadingItsTarget` 期望第二站等待，实得同 tick 返回的 `NO_CONTAINERS` |
| 移除目标存在判定 | 39 / 1 / 0 / 0 | `missingStationDoesNotLookUpAdjacentBlocks` 期望 `TARGET_MISSING`，实得 `CONTENTS` |
| 移除普通 Retrieval 的部分计数重算 | 39 / 2 / 0 / 0 | `repeatedScansOfSamePartialStackDoNotCreditItTwice` 的钻石计数从期望 `2` 变为 `3`，`aFreshScanRecomputesPartialCountsAndKeepsSatisfiedRequirements` 的木棍计数从期望 `1` 变为 `4` |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，424 份 XML 汇总 **4197 / 0 / 0 / 0**，较干净基线新增 14 项。四元组顺序为 tests / failures / errors / skipped。

待补图形客户端联机及单人验收。上游的队伍共享、流体读取和生存合成配方留到后续切片。Claude 烟测两次为 `403 Insufficient account balance`，两个配置的 Gemini 路由为 `404 model_not_found`，Antigravity CLI 为 `403 PERMISSION_DENIED`，Qwen 补审未产生报告。指定的异源审核待补。

### 12.146 阶段 5 第 1 片主题资源与面板骨架

打开任务书时，`QuestListScreenOpener.openQuestList()` 读取 `default`，需要指定主题的调用方传入 `openQuestList(themeId)`。`ThemeRegistry` 通过客户端当前资源管理器读取 `assets/betterquesting/themes/<id>.json`。主题 ID 接受小写字母、数字、下划线和连字符。颜色用 `#AARRGGBB`，布局尺寸用缩放后的 GUI 单位。可选的 `nineSliceTexture` 接受 `域:路径.png`，省略域时使用 `betterquesting`。主题缺失或损坏时发一行 WARN 并读取资源中的 `default`，该资源也不可用时使用 `BQTheme.DEFAULT`。

`QuestListPanelLayout` 复用居中面板的外部尺寸，按边框和内边距排出固定标题、三个装饰性页签和列表视口。列表使用原有滚动投影，绘制裁剪取列表视口与当前屏幕的交集。面板放不下列表时仍绘制外框。`CanvasNineSliceCommand` 在 MITE 目标通过 `TextureManager` 绑定纹理并用 `Tessellator` 绘制九块。纹理的每个轴须比两倍边框宽度多至少一像素。无可用贴图时用不重叠的四段纯色边框填充。贴图实装见 §12.163。

平台接线用 Loom 重映射中间 jar 的 `javap -p -s -c` 核对了 `Minecraft.getResourceManager`、`ResourceManager.getResource`、`Resource.getInputStream`、`ResourceLocation(String,String,boolean)`、`TextureManager.loadTexture/bindTexture` 和 `Tessellator.addVertexWithUV`。资源定位显式传 `verify=false`，由资源管理器处理读取失败。Gson 2.2.2 的 `JsonReader` 流式 API 也已核对。

无头测试用 JDK ZIP 适配器把主题资源交给 MITE 的 `FallbackResourceManager`，沿主题打开路径绘制到软件 ARGB 缓冲。默认主题四角为 `FF3C3C3C`，标题色覆盖 `x=42, y∈[19,35)`，内容背景边界为 `[19,93) × [57,77)`。自定义主题四角为 `FF6350AE`，标题占 `y∈[18,42)`，内容区为 `[18,94) × [58,78)`，且 `(42,20)` 的颜色随主题改变。`(92,63)` 的列表字迹为白色，`(93,63)` 保持面板底色，锁定列表裁剪右边界。文字在栅格器中以每个码点一个像素表示，客户端 GL 纹理分支待真机验收。

```sh
./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestListPanelRasterTest'
./gradlew --offline test --rerun-tasks --console=plain --tests '*ThemeRegistryTest.missingThemeLoadsPackDefaultAndWarnsOnce'
./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestListPanelRasterTest.listInkIsClippedToTheContentViewport'
```

| 临时变异 | XML 四元组 | 失败用例与断言 |
|---|---|---|
| 纯色回退边框固定为 1 | 7 / 2 / 0 / 0 | `customThemePaintsThickerBorderAndReflowsContent` 的 `(42,14)` 期望 `FF6350AE`，实得 `FF201A34`。`clippedFallbackDoesNotMoveTheBorderToTheClipEdge` 的 `(7,5)` 期望 `802468AC`，实得 `00000000` |
| 读取失败后抛异常 | 1 / 1 / 0 / 0 | `missingThemeLoadsPackDefaultAndWarnsOnce` 的 `assertDoesNotThrow` 收到 `IllegalStateException` |
| 列表只按整屏裁剪 | 1 / 1 / 0 / 0 | `listInkIsClippedToTheContentViewport` 的 `(93,63)` 期望 `E0101010`，实得 `FFFFFFFF` |

三次变异均在核对源码与 XML 后恢复。Qwen `qwen3.8-flash` 补审给出 `Approve with Comments`。复核确认纹理轴长度为 0 已被 UV 边界拒绝，并补充对应断言。窄边框按可用空间分摊，失败纹理记录随单个绘制目标销毁。Claude 两次烟测均返回 `403 Insufficient account balance`，两个 Gemini 路由报告模型不存在，Antigravity 返回 `403 PERMISSION_DENIED`。指定的 Claude/Gemini 审核待补。

恢复后运行 `./gradlew --offline test --rerun-tasks --console=plain`。429 份 XML 汇总 **4235 / 0 / 0 / 0**，其中主题注册 13 项、无头面板 7 项。四元组顺序为 tests / failures / errors / skipped。

### 12.147 阶段 5 第 2 片任务线布局与滚动裁剪

`QuestLineLayout` 以 UUID 和依赖构建任务线。迭代遍历将强连通分量归入同一列，沿分量间的最长前置路径计算列深，同列按 UUID 自然顺序排布。图外依赖跳过，每个含环的布局实例发一次 WARN。`project` 返回包括视口外节点在内的屏幕矩形。屏幕坐标等于视口原点加屏幕单位的有符号 pan，再加经 zoom 缩放的内容坐标。zoom 范围为 0.5–2.0。

`BQTheme` 与主题 JSON 提供 `nodeWidth`、`nodeHeight`、`columnGap`、`rowGap`，默认分别为 24、12、16、8。旧主题省略的字段逐项使用内置值。`QuestLineCanvasModel` 先画横后竖的主题边框色连线，再以 `accentColor` 或 `disabledColor` 画节点。填充在取整前与内容视口求交，和原任务列表投影共用矩形裁剪。深图测试以 12000 个节点验证了远端平移、跨入视口的连线及 600 条可见绘制命令。

`MiteCanvasScreen.forQuestLine` 接收布局、完成任务 ID 集合和视图变换，复用标题、装饰页签与内容背景。下一片可把章节数据和完成快照交给该入口，用同一屏幕投影实现命中检测、拖拽和缩放。

无头栅格走屏幕绘制路径。默认主题下，未完成节点中心 `(37,69)` 为 `FF686868`，已完成节点中心 `(77,89)` 和 `(117,69)` 为 `FF779AC5`。正交折点 `(64,69)` 和 `(104,89)` 为 `FF3C3C3C`，`(65,80)` 为内容底色 `FF1A1A1A`。同一节点在 pan `(7,-2)` 下从 `(32,61,24,12)` 缩为 `(29,58,12,6)`，两个矩形内全为 `FF686868`。视口外节点的整个 `[66,90) × [26,38)` 区域保持预填的 `FF1A1A1A`。平移时，标题栏 `(25,34)` 保持 `FF282828`，面板右内边距 `(141,108)` 保持 `E0101010`，面板外 `(148,108)` 为 `00000000`。

```sh
./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestLinePanelRasterTest'
./gradlew --offline test --rerun-tasks --console=plain \
  --tests '*QuestLineLayoutTest.ordersColumnsByLongestPrerequisitePathAndRowsByUuid' \
  --tests '*QuestLinePanelRasterTest.nodeCentersReflectCompletionInTopologicalColumns'
./gradlew --offline test --rerun-tasks --console=plain \
  --tests '*QuestLinePanelRasterTest.connectionStaysAttachedToSinglePixelNodesAtHalfZoom'
```

| 临时改动 | XML 四元组 | 失败用例与断言 |
|---|---|---|
| 删掉 `CanvasRect.clip` 的四边相交 | 6 / 3 / 0 / 0 | `keepsOffscreenNodePixelsAtTheContentBackground` 的 `(66,26)` 期望 `FF1A1A1A`，实得 `FF779AC5`。 `clipsPannedGraphAtTheTopAndLeftOfTheContent` 的 `(25,34)` 期望 `FF282828`，实得 `FF686868`。 `clipsPannedGraphAtTheBottomAndRightOfTheContent` 的 `(141,108)` 期望 `E0101010`，实得 `FF779AC5` |
| 用 UUID 遍历序号代替 `columns.get(id)` | 2 / 2 / 0 / 0 | `ordersColumnsByLongestPrerequisitePathAndRowsByUuid` 的根节点期望 `(26,36,24,12)`，实得 `(146,36,24,12)`。 `nodeCentersReflectCompletionInTopologicalColumns` 的 `(37,69)` 期望 `FF686868`，实得 `FF779AC5` |
| 新增半倍缩放断言时，线条上边沿仍从节点中线开始 | 1 / 1 / 0 / 0 | `connectionStaysAttachedToSinglePixelNodesAtHalfZoom` 的 `(1,0)` 期望 `FF3C3C3C`，实得 `FF1A1A1A` |

裁剪变异在新增单像素连线用例前运行。两次临时变异均核对源码和 XML 后恢复。半倍缩放用例通过把连线条带对齐到节点中线修复。

最终运行 `./gradlew --offline test --rerun-tasks --console=plain`。431 份 XML 汇总 **4250 / 0 / 0 / 0**，其中新增布局 6 项、无头栅格 7 项、主题注册 2 项。

Claude 烟测返回 `403 Insufficient account balance`，两个已配置 Gemini 模型返回 `404 model_not_found`，Antigravity 返回 `403 PERMISSION_DENIED`。指定渠道的异源审核待补。Qwen `qwen3.8-flash` 对布局和裁剪的只读补审质疑逆后序和极端坐标取整，生产 diff 的整批补审输出截断。使用独立可达性算法穷举 65536 个四节点有向图（含自环），节点矩形和 WARN 次数均与实现一致。另以五个极端坐标用例验证正面积交集先于整数转换，超出视口的几何丢弃。

### 12.148 阶段 5 第 3 片页签、按钮与鼠标命中

`BqButton`、`BqTab` 和 `BqControls` 在缩放后的屏幕坐标中处理控件状态。控件按列表顺序绘制，`hitTest` 逆序找第一个启用且包含该点的控件。主键按下后，只有在同一控件上抬起才产生一次 action ID。移出时清除按下外观，按住移回可恢复。`initGui` 和 `onGuiClosed` 清除指针状态，同一屏幕实例重新初始化后仍保留页签选择。

`QuestListPanelLayout` 生成任务、任务线与书签三个页签。任务列表和任务线屏幕分别选中对应页签，书签禁用。普通按钮可用同一个控件入口绘制和接收回调。生产 action 记录 DEBUG，页签切换只更新选中态。控件文案由 `I18n` 从当前语言表解析，`en_US` 和 `zh_CN` 均提供对应键。`CanvasTextCommand` 在各控件矩形内绘制文字。主题新增可选 `controlNormal`、`controlHover`、`controlPressed`，旧主题省略的字段各自取内置值。禁用与选中沿用 `disabledColor` 与 `accentColor`。选中页签悬停或按下时，底边保留一像素强调色。

用 Loom 重映射中间 jar 的 `javap -p -s -c` 核对了 `GuiScreen.handleInput()` 对 `Mouse.next()` 的轮询，以及 `handleMouseInput()` 对 `mouseClicked(III)V` 和 `mouseMovedOrUp(III)V` 的分派。`MiteCanvasScreen` 对无按键号的事件使用同一缩放公式 `eventX * width / displayWidth`、`height - eventY * height / displayHeight - 1` 更新悬停。绘制回调读取控件状态。`I18n.getString(Ljava/lang/String;)Ljava/lang/String;` 已由同一 jar 核对。

| 无头检查 | 断言 |
|---|---|
| 同一按钮中心 `(42,66)` | 普通 `FF404040`，悬停 `FF536982`，按下 `FF354D6B`，抬起回到 `FF536982` 并产生一次回调 |
| 页签中心 `(29,46)`、`(55,46)` | 默认分别为 `FF779AC5`、`FF404040`。点按第二个页签并移开鼠标后交换。第二个页签悬停底边 `(55,50)` 为 `FF779AC5` |
| 禁用按钮中心 `(42,66)` | `FF686868`，命中为空，点击无回调 |
| 矩形 `[14,34) × [20,38)` | 左边 `(14,29)`、上边 `(24,20)` 和最后一个像素 `(33,37)` 命中。右边 `(34,29)`、下边 `(24,38)` 排除 |
| 重叠点 `(42,66)` | 绘制为上层悬停色且只回调 `front`。模型用例另覆盖跳过禁用上层 |
| 文案 | 英文、中文资源分别绘制任务页签的六个、两个码点。长文案在控件右边界裁剪 |

两次变异分别运行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*BqControlsTest' --tests '*MiteCanvasControlsRasterTest'`。每次核对变异源码与失败 XML 后恢复，两个源码文件均与变异前逐字节一致。

| 临时变异 | XML 四元组（tests / failures / errors / skipped） | 失败用例及断言 |
|---|---|---|
| 右边界 `px < x + width` 改为 `px <= x + width` | 11 / 3 / 0 / 0 | `hitTestUsesHalfOpenScreenBounds` 的 `(34,29)` 从空变成 `button`。`zeroExtentControlsHaveNoHitArea` 误命中 `zeroWidth`。`releaseOnAnotherButtonOrWithAnotherMouseButtonCannotDispatch` 在右边界 `(60,66)` 松手时误触发 action |
| 悬停填充改用 `controlNormal` | 11 / 2 / 0 / 0 | `buttonCenterShowsNormalHoverAndPressedUntilRelease` 和 `lastDrawnButtonReceivesTheClickInAnOverlap` 的 `(42,66)` 均期望 `FF536982`，实得 `FF404040` |

最终运行 `./gradlew --offline clean test --rerun-tasks --console=plain`，433 份 XML 汇总 **4264 / 0 / 0 / 0**。新增控件模型 4 项、屏幕控件栅格 7 项、主题注册 2 项和中文页签栅格 1 项。

Claude 烟测两次返回 `403 Insufficient account balance`，两个已配置 Gemini 路由返回 `model_not_found`，Antigravity 返回 `403 PERMISSION_DENIED`。指定渠道审核待补。Qwen `qwen3.8-flash` 对生产补丁的补审提出 Y 轴换算和重初始化后的选中态疑点。`GuiScreen` 字节码确认 Y 轴换算与平台公式一致，同一屏幕实例重调 `initGui` 的栅格断言确认选中态保留。Qwen 的后续定向复核确认了这两条路径。

下一片可将滚轮缩放与拖拽平移接到任务线视口，按下时根据控件命中决定手势归属。图形客户端可验证多档 GUI scale 下的实际点击与文案裁剪。

### 12.149 阶段 5 第 4 片任务线真实数据

按 B 打开任务书时默认显示任务线。“任务”页签打开同一数据来源的文本列表，点击“任务线”可返回画布。`QuestLineSource` 交付不可变的章节名、任务依赖和完成 ID。`SnapshotQuestLineSource` 读取当前登录会话的 `LoginQuestSnapshot` 和 `LoginChapterSnapshot`，并从同一连接的 `quest_sync` 会话取得完成 ID。`DatabaseQuestLineSource` 按持久化的锁顺序读取内置服房主的 `QuestDatabase` 和 `QuestLineDatabase`，用项目的玩家身份 UUID 读取完成状态。两种来源都选第一个至少包含一个有效任务的章节，缺少有效章节时用本地化的“全部任务”显示任务图。

远程连接的来源固定为会话快照，快照尚未到达时显示空态。内置服房主直接读库，落实 §12.114 中记录的 GUI 待办。`quest_sync` 的远程副本与内置服权威库使用独立实例。服务端在既有的进度 compound 中提供可选的 `miteViewerCompleted`，使全局任务在由其他玩家完成后也能正确着色。进度记录仍按观看者范围发送。旧回包缺少标记时读取已同步的个人记录。

用 Loom 重映射中间 jar 的 `javap -p -s -c` 核对了 `Minecraft.getNetHandler()` 对 `thePlayer.sendQueue` 的读取、`isIntegratedServerRunning()`、`EntityPlayer.getEntityName()` 和 `I18n.getString()`。`Locale.translateKeyPrivate()` 在没有语言条目时返回原文字串，章节名可使用语言键或存档中的文字。RustedIronCore 1.5.0 的 `NetClientHandlerMixin.handleCustomPayload` 将 `Minecraft.thePlayer` 交给 `Packet.apply`。GUI 用当前 `sendQueue` 匹配已应用进度的会话。

| 无头检查 | 断言 |
|---|---|
| 快照与内置服数据库的三任务夹具 A→B→C | A、B、C 的方块左上角依次是 `(25,63)`、`(65,63)`、`(105,63)`，各为 `24×12`。内容区有 576 个未完成色像素 `FF686868` 和 288 个完成色像素 `FF779AC5`，只有 B 使用完成色。连线采样 `(57,69)` 与 `(97,69)` 均为 `FF3C3C3C`。标题文字命令取自对应章节。 |
| 远程缺少快照、房主空库 | 内容区节点像素为零，`(25,63)` 处只有一条本地化空态文字命令。英文为 `No quests are available.`，中文为 `当前没有可显示的任务。`。逐像素检查文案以外均为 `FF1A1A1A`。 |
| 来源抛出 `IllegalStateException` | 屏幕成功构建并绘制 `无法读取任务数据。`，内容区节点像素为零。JUnit XML 收到一行 `WARN: Could not load quest book data (IllegalStateException)`。 |
| 章节缺省、标签切换 | 有任务而缺少章节时标题为 `全部任务`。点“任务”看到任务文本，返回“任务线”恢复三列和 B 的完成色。 |

两次变异使用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestLinePanelRasterTest'`。正常对照组是 **14 / 0 / 0 / 0**。核对变异源码和失败 XML 后恢复，两个源码文件都与变异前逐字节一致。

| 临时变异 | JUnit XML（tests / failures / errors / skipped） | 失败用例及观察 |
|---|---|---|
| 远程也选数据库 | 14 / 2 / 0 / 0 | `remoteSnapshotSuppliesTheTitleAndThreeDependencyColumns` 预期 `Remote route`，`missingRemoteSnapshotShowsLocalizedEmptyTextEvenWithALocalDatabase` 预期 `Quest Lines`，两者均实得 `Host route`。 |
| 移除 `source.load()` 的异常捕获 | 14 / 1 / 0 / 0 | `sourceFailureReturnsALocalizedErrorScreen` 收到 `Unexpected exception thrown: java.lang.IllegalStateException: broken source`。 |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。433 份 XML 汇总 **4274 / 0 / 0 / 0**，较基线增加 7 个栅格用例、2 个任务同步用例和 1 个连接隔离用例。同步测试覆盖全局完成、旧回包的个人进度回退、重连后的迟到回包。

Claude 两次烟测返回 `403 Insufficient account balance`，两个已配置的 Gemini 路由返回 `model_not_found`，Antigravity 返回 `403 PERMISSION_DENIED`。指定的 Claude/Gemini 审核待补。Qwen `qwen3.8-flash` 的定向只读补审给出 `APPROVE WITH CAUTION`。复核确认快照发布、进度应用和打开任务书都在客户端主线程，缺章节时显示全部任务符合本片的选择规则。身份来自 `resolveUsername`，空身份会在调用 `isComplete` 前短路。

当前任务线在打开时取数据。下一片可接章节选择、平移与缩放，再验证 LAN 房主和远程客户端的实际画面及 GUI scale。

### 12.150 阶段 5 第 5 片物品槽、图标与拖拽

`ItemSlotView.grid` 按内容区排布能容纳的完整槽。默认槽为 20×20，间距为 4，图标四边内缩 2。主题资源可分别覆盖 `slotSize` 和 `slotGap`，旧主题使用默认值。槽的稳定 ID、交互标记、展示数量和 `ItemTypeSpec` 是独立值，规格及其 NBT 在槽中保存为快照。

`MiteCanvasScreen.forItemSlots` 提供带标题的独立画布。单击可交互槽会拿起其中的物品，画布清空源槽并记录其 ID。空间足够时，随光标绘制的预览避开源槽。单击另一可交互槽会放下物品，目标已有物品时交换两槽。回调收到更新后的源槽与目标槽。ESC、单击空白或原槽都会放回；重新初始化和关闭时也会放回。禁用交互的槽仍可显示物品提示。所有移动都由客户端画布持有。

通过本批构建使用的 Loom 重映射中间 jar 核对了 `Item.getIconIndex(ItemStack)` 对 `ItemStack.getItemSubtype()` 和 `Item.getIconFromSubtype(int)` 的调用。`Icon.getIconName()` 提供精灵名。MITE 创建的两张 `TextureMap` 分别读 `textures/blocks` 和 `textures/items`，按精灵名的资源域拼接 `.png`，由 `ResourceManager.getResource` 读取。`Item.getSpriteNumber()` 默认返回 1，`ItemBlock` 有专用物品图标时返回 1，其他情况返回 0。画布沿用该规则和现有纹理管理器。正方形图像直接绘制，纵向动画条取最上面一帧。缺图时用主题强调色和名称首字符回退。`ItemStack.getDisplayName()` 提供本地化名称及自定义名称，无法解析时使用规格 ID 的路径。头测用 `FallbackResourceManager` 和 `DefaultResourcePack` 读取并解码了 `items/iron_ingot.png` 与 `blocks/stone.png`。

数量大于 1 时在图标右下角绘制。悬停提示使用主题的边框色、标题底色和文字色。名称与数量分两行放置，内容区裁剪同时约束提示框和字形。

| 无头检查 | ARGB 与状态断言 |
|---|---|
| 槽底、贴图与数量 | 默认首槽左上 `(17,39)` 为 `FF404040`，首个图标像素 `(19,41)` 为夹具色 `FF229E96`，数量 `12` 的白色像素在 `(33,56)` 和 `(34,56)`。 |
| 缺图回退 | 请求图标后返回缺图时，`(19,41)` 和 `(25,48)` 为 `FF779AC5`，首字母 `D` 在 `(26,48)` 为 `FFFFFFFF`。 |
| 单件 | `(34,56)` 保持图标色 `FF229E96`，无数量绘制命令。悬停提示仍可显示 `×1`。 |
| 提示框边缘 | 内容区末列 `x=86` 的边框、框底和字形分别为 `FF3C3C3C`、`FF282828`、`FFFFFFFF`，相邻 `x=87` 的三个像素保持面板底色 `E0101010`。 |
| 拿起与放下 | 拿起后首槽图标区域显示空槽底，回调列表为空。放下后目标 `(43,41)` 为图标色，`(57,56)` 为数量文字色，回调只收到一次带有源、目标 ID 的变更。单槽面板拾取后 `(19,41)` 保持悬停底色 `FF536982`。 |

前两次变异用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*MiteCanvasItemSlotRasterTest'` 执行，第三次同时跑了三个图标资源用例。三次均核对真实源码差异和失败 XML 后恢复，恢复文件与变异前逐字节一致。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 移除提示框的裁剪范围 | 11 / 1 / 0 / 0 | `tooltipClipsItsBoxAndTextAtTheContentEdge` 在 `(87,54)` 实得 `FF3C3C3C`，预期 `E0101010`。 |
| 单件也绘制数量 | 11 / 1 / 0 / 0 | `singleItemDoesNotDrawCount` 在 `(34,56)` 实得 `FFFFFFFF`，预期 `FF229E96`。 |
| 允许随光标的预览覆盖源槽 | 14 / 1 / 0 / 0 | `carriedPreviewLeavesItsSourceEmptyInASingleSlotPanel` 在 `(19,41)` 实得 `FF229E96`，预期 `FF536982`。 |

恢复后执行 `./gradlew --offline test --rerun-tasks --console=plain`。436 份 XML 汇总 **4294 / 0 / 0 / 0**，比干净副本多 20 个用例，其中物品槽栅格组为 **11 / 0 / 0 / 0**。

Claude 两次烟测返回 `403 Insufficient account balance`，两个已配置的 Gemini 路由返回 `model_not_found`，Antigravity 返回 `403 PERMISSION_DENIED`。指定渠道审核待补。Qwen `qwen3.8-flash` 定向补审覆盖拖拽、提示框及图标。复核确认底部提示框按可见像素裁剪，取消后恢复同一栈快照。渲染复审确认缺失名称回退、两个目录的映射、GL 保存的属性和资源域解析。失败纹理由当前绘制目标记录，重开物品槽页面会重试。

图形客户端的 GL 画面和不同 GUI scale 下的视觉验收待补。下一片可将槽接入只读任务详情的需求物品和奖励预览。

### 12.151 阶段 5 第 6 片任务详情与奖励领取

按 B 打开任务线后，主键单击节点可选中任务，再点同一节点取消选中。默认完成填色为 `FF779AC5`，选中描边为主题的 `selectionColor`，默认 `FFE6B865`。内容宽度达到 280 个缩放单位时详情位于右侧，其余尺寸位于下方。标题和底部按钮固定，正文用绘制目标的字宽度量自动换行。滚轮在正文区滚动描述、目标和奖励，文本及只读奖励槽限制在正文裁剪区。远程详情读取现有 `quest_sync` 已应用的任务定义，内置服从任务库读取。同一选中任务的定义尚未到达时显示详情暂不可用，随后随定义出现而更新。

`RewardClaimClientWiring` 为每条连接持有一份 `QuestClaimSession`。选中有奖励的任务时，`betterquesting:claim` 的只读查询用请求 ID 配对回包，并从已握手的服务端玩家身份读取进度、持久领取标记和完成状态。查询有独立限流，领取仍由原发放服务处理。客户端收到 `CLAIMED` 或 `ALREADY_CLAIMED` 后标记已领，按钮与奖励槽同步换色。其它领取结果、发送失败、等待 10 秒超时和断线各自显示 lang 文案。领取超时后点击查询状态，读到未领取才可重新发领取请求。重连创建新会话并从服务端重新查询。

| 无头检查 | ARGB 与状态断言 |
|---|---|
| 底部按钮 | `(201,195)` 在未选中、选中且可领、领完时分别为 `FF3C3C3C`、`FF404040`、`FF779AC5`。未完成时为 `FF686868`。 |
| 节点命中与详情文字 | 点击节点后详情文字命令增加，首行是 `First quest`，随后有描述、目标、奖励和数量。节点边缘 `(26,63)` 变为 `FFE6B865`，内部 `(26,64)` 保持完成填色。再次点击恢复未选中。 |
| 领取回包 | 等待时槽底 `(201,117)` 为 `FF404040`。`CLAIMED` 和 `ALREADY_CLAIMED` 后槽底为 `FF779AC5`，物品图标仍在。回包前的重复点击和领完后的点击都只留下第一次请求。 |
| 文字换行与裁剪 | 英文长段落和连续中文均换行。长标题在 `(358,57)` 画出末列，`(359,57)` 是内容底色。正文滚动 1 个单位时，切过的字形在 `(201,67)` 可见，`(201,66)` 保持标题底色。向下滚可看到目标和奖励。 |
| 连接与服务端状态 | 新连接可用服务端的未领取状态覆盖上一连接的已领取显示。查询 ID 或任务 ID 不匹配的回包丢弃。重载存储后，只有持久标记的任务也能读到已领，查询期间进度保持原值。 |

三次变异都用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestDetailPanelRasterTest'`。核对临时源码与失败 XML 后逐字节恢复。

| 临时变异 | XML 四元组 | 失败证据 |
|---|---|---|
| 放行已领取按钮 | 12 / 3 / 0 / 0 | `completedClaimButtonDoesNotSendAgain` 和 `alreadyClaimedReplyAlsoSettlesSlots` 的发送次数从 1 变成 2。`claimedReplyRepaintsTheButtonAndRewardSlot` 的已领按钮像素从 `FF779AC5` 变成 `FF404040`。 |
| `ALREADY_CLAIMED` 不标为已领 | 12 / 2 / 0 / 0 | `alreadyClaimedReplyAlsoSettlesSlots` 和 `newerStatusStillOverridesALateClaimReply` 的槽底从 `FF779AC5` 变成 `FF404040`。 |
| 去除正文裁剪 | 12 / 1 / 0 / 0 | `longDescriptionWrapsAndScrollsInsideItsClip` 在 `(201,66)` 得到白色 `FFFFFFFF`，预期标题底色 `FF282828`。 |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。最终四元组为 **4310 / 0 / 0 / 0**，共 437 份 XML，其中详情栅格组为 **12 / 0 / 0 / 0**。

Claude 烟测两次返回 `403 Insufficient account balance`。两个 Gemini 路由返回 `model_not_found`，Antigravity 返回 `PERMISSION_DENIED`。指定渠道审核待补。GLM 5.4 定向补审确认了领取与查询分流、持久状态读取和回包配对，并建议将两种请求长度分别纳入传输边界，已采纳。界面复审核对了按钮命中和发送入口的双重门槛，以及内置服任务库与远程副本的隔离。缺少详情时，界面显示本地化文案并在客户端 tick 重试读取。栅格组覆盖了定义迟到后更新已选节点的详情。

下一片可接章节选择、画布平移与缩放，再用真实客户端验证任务线与详情在不同 GUI scale 下的画面。

### 12.152 阶段 6 方块破坏、击杀和持物交互

| 服务端入口 | 任务入口和采样 |
|---|---|
| `ItemInWorldManager.tryHarvestBlock` 内的 `removeBlock(III)Z` | 移除前采集方块 ID、元数据、TileEntity NBT。移除成功时交给 `TaskBlockBreak.applyBlockBreak`。每个服务端 tick 的维度与坐标只计一次。递归伐木对每个位置独立采样。 |
| RIC `Handlers.EntityEvent.onDeath`，以及 `ServerPlayer.onDeath` | `TaskHunt.applyKill` 接收致死伤害的责任实体和伤害类型。被动、敌对生物按注册 ID 和任务的 `subtypes` 匹配。玩家目标使用 `Player`。`ServerPlayer.onDeath` 不调用父类钩子，单独接入。 |
| `ItemInWorldManager.onBlockClicked`，以及 `NetServerHandler.handleRightClick` 内的 `onPlayerRightClickChecked` | `TaskInteractItem.applyInteract` 接收服务器的持有物与命中方块。左键走 `onHit`，右键按服务端执行结果和取消标记决定是否计入。实体交互留给独立任务。`XactivateBlockOrUseItem` 在平台字节码中会报错并返回 false。 |

桥接只在当前世界会话的服务端线程运行。操作者须存活、有相同世界的在线连接并能解析身份，模式须为生存或冒险，同时排除 MITE ghost。去重状态随服务端会话更换。当前队伍名册决定共享范围，成员各自检查前置和 `LOCKED_PROGRESS`。事件分发完毕后用 `isTaskLogicSatisfied` 与 `setComplete` 结算。同一次事件只分发给发生当时符合进度条件的任务。进度经 `QuestProgressLifecycle.markDirty` 保存，已有 `qsync` 给在线观看者发送增量，GLOBAL 完成经观看者标记传播。

命名的方块使用 RIC 注册键，并支持从 `tile.*` 派生的常见 `minecraft:*` 名称、数字 ID 和 `mite:` 数字 ID。多个别名同时匹配时，维持方块任务第一个匹配条目的语义。Forge 矿物词典以及完整的旧版方块改名映射待补。

原生每玩家进度格式 `miteTaskProgressFormat:8 = "1"` 沿用现有存档校验。`BlockBreak` 的 `data` 是 int 数组，`Hunt` 和 `InteractItem` 的 `value` 是 int。保存和加载继续核对任务索引、factory ID、路径 UUID 和计数类型。旧单文件的 completion-only 迁移边界沿用原校验。

两次变异均运行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestEventBridgeTest'`。确认实际变异源码和失败 XML 后逐字节恢复。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 放行同 tick 的重复坐标 | 15 / 1 / 0 / 0 | `repeatedBreakInSameTickCountsOnceEvenWithAnInterleavedBreak`。重复事件返回实际推进 1 人，预期 0 人。 |
| 移除创造模式过滤 | 15 / 1 / 0 / 0 | `creativePlayerCannotAdvanceBlockTasks`。创造模式实际推进 1 人，预期 0 人。 |

恢复后运行 `./gradlew --offline clean test --rerun-tasks --console=plain`。438 份 XML 合计 **4325 / 0 / 0 / 0**。

Mac 取证使用 `~/.hermes/scripts/bq-mac.sh` 的隔离目录，运行 FishModLoader 3.4.2 / MITE R196 专服。临时取证代码创建 `minecraft:dirt` 任务及其后续任务，TCP 客户端登录并握手后发送原生 `Packet85SimpleSignal` 挖掘包。临时探针只读回计数、完成和脏标记。实际事件使用生产 Mixin 和进度服务。

```text
[02:59:16] [Server thread/INFO] (STDOUT) Done (13.152s)! For help, type "help" or "?"
[03:00:43] [Server thread/INFO] (betterquesting) [event-runtime] ready block=minecraft:dirt registry=tile.dirt at (255,70,619) mode=SURVIVAL count=0 unlocked=false
[03:00:43] [Server thread/DEBUG] (betterquesting) BetterQuesting BlockBreak bridged tile.dirt at BlockPosition[dimension=0, x=255, y=70, z=619] for 1 player(s)
[03:00:43] [Server thread/INFO] (betterquesting) [event-runtime] BlockBreak count 0 -> 1 at (255,70,619); questComplete=true nextUnlocked=true dirty=true
[event-tcp] received quest progress sync fragment (446 bytes)
```

专服正常停止后，该取证玩家的进度文件记录了 `bq_standard:block_break` 和 `"data:11": [1]`。击杀和持物交互计数的实机行为待验证。Claude 烟测返回 `403 Insufficient account balance`，两个已配置的 Gemini 模型返回模型不存在，Antigravity 账户已禁用。指定渠道的异源审核待补。

### 12.153 阶段 6 轮询与物品流入事件桥

| 任务 | 服务端触发路径 |
|---|---|
| Location | RIC 服务端 tick 读取当前世界维度和玩家坐标，按任务半径、距离算法和反转标志判断。已接生物群系和原生视线查询。配置了结构条件时暂停推进，等平台提供结构归属查询。 |
| Meeting | 同一轮询读取玩家周围的实体包围盒，排除自身及死亡实体。按注册 ID 或子类、配置数量和可选 NBT 比较，玩家目标使用 `Player`。 |
| XP | 登录基线取 `EntityPlayer.experience` 和 `getExperienceLevel()`。轮询累计正增量，按配置区分原生点数与原生等级。消耗任务从本次连接中已获得且仍可用的经验扣款，扣款同步重设读数，等级进度换算为既有存档单位。 |
| Scoreboard | 以原生 `Scoreboard.getObjective` 和 `func_96510_d` 只读采样。实际分值变化后才执行配置的比较操作，首次连接读数仅作为基线。 |
| Retrieval | 原生窗口及漏斗往提交站输入槽供料，`TileSubmitStation.updateEntity` 经绑定任务调用 `TaskRetrieval.submitItem`。实际从站内扣除的数量用于共享，每位接收者单独检查前置。无预算时原物料留在输入槽等待下一次泵送。 |
| OptionalRetrieval | 可按同一提交路径交付；`/bq_skip <quest UUID> <task index>` 由服务端从发令玩家解析身份与可用任务，只有本人记录跳过。显式选择写入 `skippedUsers:9`，对应条目从本轮物品接收中退出，重置进度时一并清除。 |
| Crafting | `SlotCrafting.onPickupFromSlot` 捕获当前可取的原生结果槽物品、数量、子类型与 NBT。取用正常返回后才计数，按 `allowCraft` 和任务物品规格判定。 |

`TickThrottle` 每 20 tick 调度轮询，`QuestTickDriver` 在定义间轮转。每个玩家每个服务端 tick 最多访问或应用 32 个任务槽位，轮询和本片事件共享预算。需要延后应用的物品流入和共享事件保留采样结果，下次调度复核任务绑定、成员与前置。接收者各自检查 `canSubmit`、完成状态及前置，保留任务定义的 `LOCKED_PROGRESS`。编辑模式暂停玩法轮询和本片进度变更。

两种增量基线随断线清除，已获得的 XP 进度、分数任务完成标记及可选跳过状态仍由 `QuestProgressLifecycle` 保存。原生每玩家格式维持 `miteTaskProgressFormat:8 = "1"`。新增 XP 的 long `value`、Crafting 的 int 数组 `data` 与 OptionalRetrieval 的 UUID 列表校验；跳过条目的 UUID 必须与文件路径一致。完成和前置解锁后沿用 `qsync` 增量。

两项反转各用 `./gradlew --offline test --rerun-tasks --console=plain --tests` 重跑对应测试类，读取实际变异源码和 XML 后逐字节恢复。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 等级任务读取绝对等级 | 12 / 1 / 0 / 0 | `xpIgnoresAbsoluteLevelOnLoginAndAfterReconnect`，登录原有等级使进度实得 27，预期 0。 |
| 跳过只改内存，省略 NBT 写入 | 7 / 1 / 0 / 0 | `optionalSkipPersistsWithoutAQuestCompletionAndBlocksFurtherSubmission`，从每玩家文件重载后显式跳过实得 false，预期 true。 |

清理并运行 `./gradlew --offline clean test --rerun-tasks --console=plain` 后，440 份 XML 合计 **4345 / 0 / 0 / 0**。本片新增 20 个用例，其中 13 个覆盖轮询与 7 个覆盖物品流入。

Mac 取证使用 `bq-mac.sh` 的隔离专服与原生 TCP 客户端。临时服务端夹具关闭新世界默认的编辑模式，创建任务和真实配方，移动玩家、生成 Villager、改动原生经验与计分板读数。客户端登录后发送原生合成结果取用、`/bq_skip` 和提交站 shift-click。夹具读取生产路径产生的进度与脏标记。

```text
[03:25:16] [Server thread/INFO] (STDOUT) Starting minecraft server version 1.6.4-MITE-HDS (R196) DEV
[03:25:23] [Server thread/INFO] (STDOUT) Done (6.328s)! For help, type "help" or "?"
[03:26:06] [Server thread/INFO] (betterquesting) [event2-runtime] before native changes Location=false Meeting=false XP=false Scoreboard=false
[03:26:06] [Server thread/INFO] (betterquesting) [event2-runtime] native dimension=0 x=-51.5 Villager=true XP level 0 -> 1 Score=5
[03:26:09] [Server thread/INFO] (betterquesting) [event2-runtime] Location=true Meeting=true XP=true XP-progress=7 Scoreboard=true OptionalSkip=true Crafting=4/4 Retrieval=2 InputRemaining=null dirty=false
[event2-tcp] received quest progress sync fragment (444 bytes)
```

正常停止后检查实际进度文件，七类 `taskID` 均已保存，XP 为 `value:4 = 7`，Crafting 和 Retrieval 分别写入 `data:11 = [4]` 与 `[2]`。OptionalRetrieval 只写入该玩家的 `skippedUsers:9`，物品计数列表为空。重登基线和消费型 XP 的扣款已做 JVM 回归，图形客户端操作待实测。

异源审核待补。Claude 两次烟测返回 `403 Insufficient account balance`，已配置的 Gemini Carbon 和 Hydrogen Sonar 模型均返回模型不存在。

### 12.154 阶段 7 奖励发放与续领

`betterquesting:claim` 继续使用服务端从当前连接解析的玩家身份。服主可以通过 JVM 参数 `-Dbq.reward.allowAdminProxy=true` 开启 `/bq_claim_for <在线玩家> <任务 UUID>`。专服使用既有的世界编辑管理员名单 `betterquesting/QuestEditors.txt`，集成服房主沿用同一权限判定。开关默认关闭。目标必须在线、身份可解析且仍存活。管理员可以发起或续领，选择由受益玩家提交。

| 奖励 | 发放与失败行为 |
|---|---|
| XP | `RewardXP` 经 `MiteRewardClaimTarget` 调用 `EntityPlayer.addExperience`。MITE 的等级配置按 `getExperienceRequired` 折算从零开始的点数。负配置归零，超出原生等级上限、经验达到 `Integer.MAX_VALUE` 哨兵或附带计分溢出时拒绝，且本项无变更。 |
| 命令 | 用 JVM 参数 `-Dbq.reward.commandAllowlist` 配置逗号分隔的完整词前缀，例如 `-Dbq.reward.commandAllowlist="say,scoreboard players add"`。空名单拒绝。匹配检查覆盖展开 `VAR_NAME` 和 `VAR_UUID` 后的单条命令，禁用管理、委派和多命令分隔语法。拒绝时按玩家和任务记一条 WARN，并在本次发放产生玩家变更前返回。通过时以有坐标的服务端命令方块发送者执行，权限上限为 2。旧 `viaPlayer` 字段仍可读取，服务端统一执行身份。原生命令管理器无成功回执时保留结果不明记录。 |
| 计分板 | 读玩家所在世界的原生计分板。缺失的 objective 创建为 `dummy`。支持绝对分数与有符号相对加法，先用 `long` 算相对结果；只读 objective、名称超长和溢出时拒绝写入。 |
| 选择 | 第一次领取写入待选择状态，回包 `CHOICE_REQUIRED`。任务详情点击奖励物品并确认后发送奖励槽位和原始选项下标。在服务端逐槽校验并一次写入全部选择，续领使用该记录。缺项、越界和付款前更换已锁定选项都被拒绝。全部发完后重放返回 `ALREADY_CLAIMED`。 |

领取记录位于 `QuestClaims/<玩家 UUID>/<任务 UUID>.claim`。旧的一字节发放标记仍是终态。新记录绑定按奖励槽位排序的定义摘要，途中改动奖励定义会暂停续领，防止把旧游标套用到新奖励。服务端线程在每项原生调用前同步写入 `ISSUING`，以强制原子替换提交，成功返回后推进游标。物品奖励按物品栈记录。首项明确失败且尚未写下选择时删除本次记录。已有成功项或已锁定选择时保留记录并重试当前尚未发出的项。

原生调用与领取文件无法共同提交。若进程中断、调用抛异常或成功后的游标写入失败，留在 `ISSUING` 的项按结果不明处理。续领会略过该项、记录槽位及步骤，继续其他明确未发的项，最终报告 `INTERRUPTED`。该策略允许该项漏发，以避免重复发放。突然断电造成的文件系统目录回滚以及世界、玩家存档的保存窗口不在领取记录的原子替换范围内。

两次反转均用 `./gradlew --offline test --rerun-tasks --console=plain --tests` 运行对应单例，核对变异源码和 XML 后逐字节恢复。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 把 `ISSUING` 写入移到发放调用后 | 1 / 1 / 0 / 0 | `registeredReaderPaysTheSenderOnceAndPersistsBeforeGrantingXp`，XP 回调读到 `null`，预期 `ISSUING`。 |
| 去掉前缀白名单匹配 | 1 / 1 / 0 / 0 | `nonAllowlistedCommandLeavesTheWholePayoutAndPlayerUntouched`，返回 `CLAIMED`，预期 `REJECTED`。 |

恢复后运行 `./gradlew --offline clean test --rerun-tasks --console=plain`，440 份 XML 合计 **4362 / 0 / 0 / 0**，本批新增 17 个用例。

Darwin arm64 取证通过 `~/.hermes/scripts/bq-mac.sh server` 启动独立的回环端口和临时世界。辅助脚本的等待超时，专服日志确认启动完成。临时夹具准备任务、读取原生状态，真实 TCP 客户端通过生产 `claim` 通道领取。最终磁盘 marker 为字节 `1`。

```text
[10:46:32] [Server thread/INFO] (STDOUT) Starting minecraft server version 1.6.4-MITE-HDS (R196) DEV
[10:46:40] [Server thread/INFO] (STDOUT) Done (7.166s)! For help, type "help" or "?"
[10:47:17] [Server thread/INFO] (betterquesting) [reward-runtime] before claim XP=0 score=0 sticks=0 diamonds=0
[10:47:17] [Server thread/WARN] (betterquesting) BetterQuesting refused command reward player=8d7499ea-bcc1-51b7-92c7-fa5cc4687e4f quest=a782ab2a-b3d3-4a2a-a1a0-000000000018
[10:47:18] [Server thread/INFO] (betterquesting) [reward-runtime] native XP=0 -> 20 (delta=20), score=11, selected sticks delta=2, unselected diamonds delta=0, denied quest claimed=false
```

TCP 依次收到 `REJECTED`、`CHOICE_REQUIRED`、查询态 `CHOICE_REQUIRED`、`CLAIMED`、`ALREADY_CLAIMED`。图形任务书的选项坐标和发包由 JVM 栅格测试覆盖。

异源审核待补。Claude 烟测返回 `403 Insufficient account balance`。Antigravity 的 Gemini 帐号服务已禁用，已配置代理的两个 Gemini 型号均返回 404，代理模型清单没有 Claude 或 Gemini 项。烟测未发送改动。

### 12.155 任务编辑 GUI 第 1 片，只读检视与编辑入口

任务线选中任务后，详情面板逐组显示标题、描述、前置任务 UUID、目标和奖励。正文可滚动，奖励物品槽和领取按钮仍可在详情视图使用。编辑入口只在选中任务且收到当前连接的授权回包后绘制。服务端复用 `QuestEditServerWiring.isEditor` 判定内置服房主、原生 OP 和 `QuestEditors.txt` 管理员。登录握手的可选能力位 `QUEST_EDIT_GUI` 决定客户端是否发起权限查询，旧对端继续使用已支持的浏览和编辑协议。

打开编辑器时，服务端在同一 tick 读取当前任务库版本和未翻译的标题、描述。字段行支持单击聚焦和 Tab 循环。保存按钮构造单任务 `QuestEditPayload.Action.EDIT`，仅携带相对服务端快照变化的文字字段。当前界面的文字改动由无头测试通过 `replaceDraftText` 注入，正常界面支持检视和焦点移动。没有字段改动时，保存仍可发送空字段补丁，沿用现有事务的版本处理。

`quest_edit` 的 GUI 子操作复用原事务及去重命名空间，原 `quest/edit` 操作延续原有聊天回执。GUI 回执经有界分片传输，按连接 token 和 operation ID 匹配。最长登录描述的中文夹具已通过 2 片往返，单片均在 32766 字节以内。保存等待中禁用保存和取消。发送失败、10 秒超时、权限撤销和版本冲突均有本地化反馈并保留草稿。保存成功显示回执中的服务端值，远端另发已有的 `quest_sync` 单任务刷新请求。内置服沿用权威库视图。已核对 Loom 中间 jar 的 `GuiScreen.handleKeyboardInput → keyTyped(CI)V` 和 `Minecraft.getNetHandler()` 对 `EntityClientPlayerMP.sendQueue` 的读取。

| 检查 | 断言 |
|---|---|
| 无编辑权限 | `[307,359) × [195,209)` 每个像素为内容区底色 `FF1A1A1A`，悬停和单击后仍只有最初的权限查询。 |
| 有编辑权限 | 选中后 `(308,195)` 的按钮从 `FF404040` 变为悬停色 `FF536982`，未选中时是内容区底色。 |
| 字段焦点 | `(341,67)` 从只读底色 `FF1A1A1A` 变为首行焦点色 `FFE6B865`。Tab 依次移动到描述、前置、目标、奖励，再回到标题。正文换行、滚动裁剪和奖励槽有回归断言。 |
| 保存与取消 | `(201,195)` 在发送中为 `FF686868`，重复点击只产生一次保存请求。失败后显示 `保存失败`，绘制命令仍含 `Draft title` 和 `Draft description`，重试补丁相同。取消丢弃草稿，成功后标题和描述取服务端回执。 |
| 服务端与连接 | 检视请求不写存档也不预留去重条目。兼容的两种写请求共享同一 operation ID，重复请求只提交一次。过期版本被拒绝，任务和已完成状态保留。错误 token、错误 operation ID、超时和断开后的回执不触发刷新。 |

两次反转分别运行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestDetailPanelRasterTest'`。对照组为 **19 / 0 / 0 / 0**。反转后核对源码和 JUnit XML，再用 `cmp` 与 SHA-256 核对恢复文件。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 在按钮构造处移除授权判断 | 19 / 1 / 0 / 0 | `deniedPermissionLeavesTheEditAreaAsPanelBackgroundAndInert` 在 `(307,195)` 期望 `FF1A1A1A`，实际 `FF536982`。 |
| 收到保存失败时用初始快照重置草稿 | 19 / 1 / 0 / 0 | `failedSaveKeepsInjectedValuesAndUnlocksTheSamePatchForRetry` 的文本命令不再包含注入的草稿值。 |

恢复后运行 `./gradlew --offline clean test --rerun-tasks --console=plain`。441 份 XML 汇总 **4375 / 0 / 0 / 0**，包括 19 项详情栅格测试。

指定异源审核待补。Claude 烟测返回 `403 Insufficient account balance`，Antigravity 返回 `403 PERMISSION_DENIED`，已配置的两个 Gemini 路由返回 `model_not_found`。Qwen 与 GLM 的只读补审因超时或输出截断未形成报告。

真实图形客户端验收待补。文本输入与结构化条目草稿接线见 §12.156。

### 12.156 任务编辑 GUI 第 2 片，文本输入与目标、奖励条目草稿

任务线编辑模式从 `MiteCanvasScreen.keyTyped` 接收字符、退格、删除、方向键、Home、End 和 Tab。鼠标点击移动光标，Shift 扩展选区。单行 Enter 提交当前表单，描述框 Enter 换行，Esc 依次取消展开的类型列表、子编辑器或任务草稿。剪贴板由客户端适配层提供。映射中间 jar 的 `GuiScreen.handleKeyboardInput` 调用 `keyTyped(CI)V`，其自带剪贴板方法通过 AWT 访问系统剪贴板并吞掉访问异常。编辑器直接检查这项能力，缺失或读写失败时禁用相应操作并显示本地化提示。

标题和描述共用 `EditFieldLimits` 的 128 与 4096 UTF-16 码元上限。输入与粘贴按完整字符裁剪，客户端在生成补丁之前按字段校验。保存继续使用现有版本号和 `QuestEditPayload.editText`，失败的回执保留文本草稿。

已加载的目标和奖励定义提供脱离数据库的条目字段。目标子编辑器从 `TaskRegistry` 取类型候选，支持必需或可选、适用类型的数量，以及只读目标 ID 和 NBT 顶层标签数。奖励有物品、XP、命令、计分板及选择五种表单。物品验证走领取使用的旧版 ID 查找，命令模板复用本进程 `bq.reward.commandAllowlist` 的前缀规则。专服的运行时白名单配置待同步。字段标签与错误均有中英文 lang 键。

当时的 `QuestEditValidation.checkUnchangedTable` 要求随请求携带的 `tasks` 和 `rewards` 与服务端的现有表完全相同。子编辑器的「保存草稿」将改动保留在当前编辑会话。主表单显示草稿标记与提示，用户可丢弃条目修改后保存任务文本。后续保存接线见 §12.191。

| 检查 | 无头断言 |
|---|---|
| 光标与选区 | 标题的 `(214,85)` 从 `FFE6B865` 变为 Tab 后的 `FF282828`，描述末尾出现光标。选中末尾两个字符时 `(212,85)` 是光标色，`(213,85)` 是 `FF536982`。输入 `!` 后文本命令包含 `First que!`。 |
| 键盘与剪贴板 | Home、Delete、Backspace、方向键及字符输入产生确切的标题补丁 `Birst quest😀!`。多行 Enter 绘出新行且不触发发送。剪贴板缺失时 Ctrl+A/C/V 均给出提示，字段内容保留。可用时 Ctrl+C 复制选区，Ctrl+V 替换选区，退格删除完整的补充字符。 |
| 长度与文本校验 | 129 码元标题裁至 128，4097 码元中文描述裁至 4096，解码实际发送补丁核对两字段。空白标题禁用保存与 Enter，空描述可写入清空属性。 |
| XP 与无效字段 | `-1` 与 `abc` 时 `(201,195)` 为禁用色 `FF686868`，显示 `Use whole XP ≥ 0`，Enter 与点击都无法应用。`0` 恢复可用色 `FF404040`。应用只改变本地条目。命令前缀边界、白名单缺失、无效物品 ID 和小数分数均有断言。无头物品测试注入固定查找结果。 |
| 目标类型与摘要 | 手动确认初始无数量字段。切换到狩猎后出现 `Zombie`、NBT 标签数及数量。切换必需与可选会更新行，目标 ID 保持只读。第二个目标独立展示其 `Skeleton`、数量 `17` 与 NBT 标签数 `1`。 |
| 文本往返 | 真实按键替代第一片的草稿注入。失败保留字段，重试补丁相同，成功显示服务端回执值，Esc 可丢弃草稿。 |

三次反转使用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestDetailPanelRasterTest'`，定向对照组为 **29 / 0 / 0 / 0**。核对每次变异源码及失败 XML 后用 `cmp` 与 SHA-256 核实恢复。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 移除粘贴循环中的长度裁剪 | 29 / 1 / 0 / 0 | `pastedTitleAndDescriptionAreClippedToTheirValidationLimits` 的标题多出第 129 个字符 `Y`。 |
| 条目保存绕过字段有效性 | 29 / 3 / 0 / 0 | `invalidXpDisablesSaveDraftAndShowsTheFieldError`、`rewardFormsUseTheLocalCommandPrefixPolicyAndValidateItemIdsAndScores`、`commandDraftShowsWhenNoLocalPrefixPolicyIsConfigured` 的保存按钮在 `(201,195)` 从禁用色 `FF686868` 变为 `FF404040`。 |
| 临时去掉光标绘制 | 29 / 1 / 0 / 0 | `textInputDrawsACaretOnlyWhenFocusedAndRendersTheTypedValue` 在 `(214,85)` 得到输入框底色 `FF282828`。 |

恢复后用 `./gradlew --offline clean test --rerun-tasks --console=plain` 完整重跑。将 NBT 摘要提取移到 `questing/edit` 后，画布分层断言通过。441 份 XML 汇总 **4385 / 0 / 0 / 0**，含 29 项详情栅格测试。

待办为服务端条目持久化、专服命令白名单同步、图标和贴图选择器，以及真实图形客户端的键盘、剪贴板与注册表查找验收。指定异源审核待补。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity 返回 `403 PERMISSION_DENIED`，配置的 Gemini Carbon 与 Hydrogen Sonar 均返回 `model_not_found`。烟测仅发送 `OK` 探针。

### 12.157 阶段 7 战利品组奖励与队伍共享发放

任务奖励 `bq_standard:loot_group` 通过 `groupID` 引用世界 `QuestLoot.json` 中的组 ID，通过 `rolls` 指定抽取次数，缺省为 `1`，允许 `1` 至 `256`。每次依组内权重有放回地抽取一个条目并发放条目内每个物品栈。每单最多记录 4096 个物品规格栈，抽取快照上限为 8 MiB。旧数字物品 ID 和 `mite:` ID 走同一查找，抽中物品的通配损伤值取 `0`。发放复用物品奖励的 NBT 变量替换和 `InventoryPlayer.addItemStackToInventoryOrDropIt`。

```json
{"rewardID:8":"bq_standard:loot_group","index:3":0,"groupID:3":7,"rolls:3":2}
```

服务端在任何发奖副作用前保存完整抽取结果。有自选项时，在受益玩家的选项通过校验后抽取。续领读取有序物品栈并按物品栈推进 §12.154 的 `ISSUING` 游标。可重试的首栈拒绝保留抽取结果，重启后即使战利品库被替换也能续领。结果不明的栈继续按 §12.154 跳过并最终报告 `INTERRUPTED`。旧的领取记录和只含选择的活跃记录继续可读，完成记录仍使用原终态字节。

在世界的 `betterquesting/QuestingParties.json` 中为队伍设置 `properties:10` → `betterquesting:10` → `party_share_rewards:1` 为 `1` 可开启共享发放，缺省为 `0`。玩法完成和 Checkbox 完成走服务端事件桥。已有存档中缺少归属标记的完成记录沿用其领取资格。管理复制及奖励直接写入另一个任务完成的入口仍按原行为记录进度。

| 事件 | 受益者与动作 |
|---|---|
| 默认模式 | 完成者通过原 `claim` 通道领取。仅由其事件同步完成进度的队员没有本次奖励资格。 |
| 共享模式 | 完成事件发生时，在线且满足前置的同队成员各获一份。资格逐玩家保存，发放沿用各自的领取文件和游标。已有个人领取记录的队员仍使用该记录。 |
| 在线且具备资格，暂时不可直接发放 | 需要自选时各自确认。死亡或 Ghost 恢复后可用原通道领取。已有明确未发的部分按个人游标续领。 |
| 共享模式下离线 | 每名离线成员对本次完成记一条 `reason=offline`。进度同步仍可发生，随后上线也不会获得本次共享奖励。 |
| 未满足前置或队伍外 | 无本次共享奖励。 |

两个变异使用 `./gradlew --offline test --rerun-tasks --console=plain --tests` 定向运行。失败后先核对变异源码和对应 XML，再恢复并校验 SHA-256。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 续领的首栈处于 `READY` 时重新抽取 | 1 / 1 / 0 / 0 | `retryAtTheFirstStackUsesPersistedRollsAndCompletedReplayDoesNotDraw` 的抽取次数由 2 变成 4。 |
| 共享模式只保留完成者 | 1 / 1 / 0 / 0 | `sharedModePaysEveryOnlineMemberWhoMeetsThePrerequisite` 的在线队友经验由 7 变成 0。 |

恢复后运行 `./gradlew --offline clean test --rerun-tasks --console=plain`，443 份 JUnit XML 合计 **4396 / 0 / 0 / 0**。新增 11 项，覆盖同 seed 抽取、抽取结果续领、队伍配置存档往返、默认归属、共享前置、离线日志和独立游标。

Mac 曾能返回 `Darwin arm64`，同步与 `~/.hermes/scripts/bq-mac.sh server` 启动时转发端口 `127.0.0.1:6001` 持续返回 `Connection refused`。Mac 启动与联机取证待补。

Linux aarch64 的隔离专服以临时夹具准备任务、队伍和满背包。夹具在服务端线程通过生产事件桥提交原生方块移除。启动从世界的战利品库读取了数字钻石 ID `264`，两名无头客户端走真实 TCP、FishModLoader 登录及生产 `betterquesting:claim` 通道。默认任务对完成者回 `CLAIMED`，对队友回 `NOT_CLAIMABLE`。共享任务对两人各两次返回 `ALREADY_CLAIMED`。

```text
[12:09:21] [Server thread/INFO] (STDOUT) Starting minecraft server version 1.6.4-MITE-HDS (R196) DEV
[12:09:27] [Server thread/INFO] (STDOUT) Done (5.470s)! For help, type "help" or "?"
[12:10:10] [Server thread/INFO] (betterquesting) BetterQuesting skipped shared reward player=00000000-0000-0000-0000-000000000063 quest=00000000-0000-0000-0000-000000000012 reason=offline
[12:10:10] [Server thread/INFO] (betterquesting) [party-reward-proof] host inventory diamonds +4, full peer inventory diamonds +0, world drop diamonds +4, marks=CLAIMED/CLAIMED, offline claim=false
```

异源审核待补。Claude 两次烟测均返回 `403 Insufficient account balance`，Antigravity 的 Gemini 烟测返回 `403 PERMISSION_DENIED`。两个渠道仅发送了 `OK` 探针。

### 12.158 阶段 9 第 1 片任务树结构编辑

任务线标题栏提供「编辑任务树」。入口需要现有编辑授权和新增的可选登录能力 `QUEST_TREE_EDIT`。进入时通过 `quest_edit` 读取同一服务端 tick 的版本、当前线路成员顺序和全库前置图。正式任务线可以从空画布新建任务。程序为新任务生成空闲 UUID，并以 lang 键保存标题占位。复制从原任务的服务端定义初始化独立的属性、目标和奖励，前置与玩家进度从空开始。删除需要二次确认，提示全库直接依赖选中节点的其他任务数。

拖动节点右侧拉手从前置节点连向依赖节点，拖动节点主体调整同列顺序。控件复用原画布的按下、移动和释放回调。连线经过草稿中的完整前置图检查，包含其他任务线参与的路径，重复边、自连和闭环各有本地提示。草稿变化即时重画，拖动空白可平移，滚轮可纵向浏览。

保存按需顺序发送 `CREATE → DELETE → EDIT → SORT`，以每条回执的版本继续。复制的创建条目携带已有任务的 UUID，服务端从当前版本的定义初始化新节点。已有的权限、去重、字段校验和原子落盘路径负责每条请求。拒绝后清除尚未发送的步骤，将草稿和画布恢复到最后一条成功回执对应的状态，并显示本地化原因。版本冲突会在回滚后重新读取服务端图。排序依赖实际任务线的 UUID，超出单包限制的整线排序在发送前给出提示。

| 检查 | 栅格与状态断言 |
|---|---|
| 新建、复制 | 空线新建后节点数 0 → 1，`[26,44) × [64,74)` 为 `FF686868`，总览显示标题占位，保存前无写请求。复制出现在首列，服务端用例证明任务与奖励的 NBT 独立，进度与前置为空。 |
| 删除确认 | 界面提示 2 个直接依赖项，其中 1 个在画布外。取消保留 3 节点，确认后剩 2 个，原节点像素 `(72,68)` 从 `FF686868` 变为 `FF1A1A1A`。逻辑断言比对受影响 UUID，并检查服务端重载后的前置清理。 |
| 连线与拒绝 | 拖动中的预览在 `(40,97)` 为 `FFE6B865`，松手后折线在 `(52,69)`、`(64,80)`、`(64,89)` 为 `FF3C3C3C`。重复、自连及闭环操作后的图像逐像素等于原图，且有对应文案。 |
| 排序 | 完成节点的 `FF779AC5` 从 `(32,68)` 移到 `(32,88)`，实际报文携带整线排列与线路 UUID。跨列拖动无排序请求。同连接重开画布与服务端重载各有顺序断言。 |
| 回滚与回执 | 首条写入被拒时，节点数 1 → 2 → 1，逐像素恢复服务端画布。创建已确认而后续补丁被拒时，保留 3 个节点并移除未确认的边与排序。版本冲突先恢复到 2 节点，再接受并发修改后的 1 节点快照。分片和连续 80 个回执覆盖了请求关联及预算释放。 |

反转前定向用例为 **14 / 0 / 0 / 0**。每次只改一处生产代码，执行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestTree*Test'`，核对实际变异、失败 XML，并在恢复后用 `cmp` 和 SHA-256 比对源码。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 移除本地闭环检查 | 14 / 2 / 0 / 0 | `followsPrerequisitesOutsideTheVisibleLineWhenCheckingForCycles` 的结果从 `CYCLE` 变成 `ADDED`。`cyclicDropKeepsTheOriginalNodesAndEdgesAndShowsTheReason` 的 `(72,68)` 从节点色变为背景色。 |
| 移除拒绝回执后的回滚 | 14 / 3 / 0 / 0 | `rejectedSaveRestoresTheServerNodeCountAndRemovesTheDraftRectangle` 期望 1 节点，实得 2。`aLaterRejectionKeepsTheAcknowledgedCreationAndDropsUnsentSteps` 在 `(72,68)` 得到残留节点色。`aVersionConflictRollsBackThenLoadsTheConcurrentServerState` 在重读前期望 2 节点，实得 3。 |

最终执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。445 份 JUnit XML 汇总 **4414 / 0 / 0 / 0**，其中 11 项结构编辑栅格用例和 3 项草稿逻辑用例全部通过。复制测试只注册所需的狩猎目标和物品奖励工厂，避免影响未知工厂迁移用例。

真实图形客户端联机拖拽与 GUI 缩放验收待补。远端重连后的只读图仍采用登录快照的默认顺序，进入编辑器会读取已保存的线路顺序。指定异源审核待补。Claude 烟测返回 `403 Insufficient account balance`，Antigravity 返回 `403 PERMISSION_DENIED`，已配置的两个 Gemini 网关模型返回 `404 model_not_found`。这些请求只发送了 `OK` 探针。

### 12.159 阶段 9 第 2 片任务线管理与章节切换

章节操作使用 `betterquesting:quest_edit` 的会话令牌、operation ID 和长度限制。独立的 `QuestLineEditRequest` 用 `quest/line_edit` 标识任务线写入，章节参数与既有 `QuestEditPayload` 的任务节点数据分别编解码。`quest/line_inspect` 读取带版本的有序章节表。协商的可选能力 `QUEST_LINE_EDIT` 控制新界面入口，登录章节快照继续承载浏览数据与章节顺序。

| 动作 | 请求 | 成功 |
|---|---|---|
| `CREATE = 0` | 名称、图标标识、从 0 开始的插入位置。界面新建默认排在末尾 | `LINE_SAVED = 11`，新版本与服务端生成的章节 UUID |
| `RENAME = 1` | 章节 UUID 与新名称 | `LINE_SAVED = 11`，新版本 |
| `DELETE = 2` | 章节 UUID。存档中有任意成员记录即拒绝，含悬空任务引用 | `LINE_SAVED = 11`，新版本 |
| `MOVE = 3` | 章节 UUID 与排序后的最终位置，从 0 开始 | `LINE_SAVED = 11`，新版本 |
| `line_inspect` | 空请求体 | `LINE_READY = 10`，版本、有序章节 UUID、名称及成员 |

| 拒绝回包 | 原因 |
|---|---|
| `DENIED = 1` | 服务端权限判定拒绝 |
| `LINE_REJECTED = 12` | `LINE_NOT_EMPTY`、`UNKNOWN_LINE`、`INVALID_LINE_NAME`、`INVALID_LINE_ICON`、`INVALID_LINE_ORDER`、`TOO_MANY_LINES` |
| `LINE_REJECTED = 12` | `STALE_REVISION`、`SAVE_FAILED`、`DATABASE_UNAVAILABLE`、`CATALOG_UNAVAILABLE`、`MALFORMED_REQUEST`、`NOT_LOGGED_IN`、`OPERATION_UNAVAILABLE` |

章节与任务节点共用编辑版本、服务端权限与 `QuestDatabase.json` 原子替换。写入异常恢复原名称、成员和顺序，并保留原版本。创建接收最多 128 个 UTF-16 码元的名称以及最多 256 个码元的命名空间图标标识。`betterquesting:line_icon_id` 独立保存该标识并保留已有物品栈图标数据。新建、重命名与排序通过提交回执后的查询刷新当前连接。重新登录走原章节快照，从同一个持久状态读取名称与章节顺序。

任务书页签显示每章名称和存档成员数，含空章。溢出时可用前后箭头或滚轮浏览，拖动时可跨页。进入任务线管理可新建、重命名、删除空章和拖动排序。切换时重取所选章节的画布。任务树、任务属性和章节表单各自检查草稿，取消切换保留当前章与草稿，确认后切线。已发出的保存等待回执，防止切线期间替换保存中的状态。

**变异验证。** 定向对照组为 **170 / 0 / 0 / 0**，包含任务编辑、任务树、任务线和详情栅格。两次运行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestEdit*' --tests '*QuestTree*' --tests '*QuestLine*' --tests '*QuestDetailPanelRasterTest'`。分别检查了变异源码和 JUnit XML，恢复后的源码与各自备份通过 `cmp` 及 SHA-256 比对。

| 临时变异 | XML 四元组 | 唯一失败或失败组 |
|---|---|---|
| 允许删除有存档成员的章节 | 170 / 1 / 0 / 0 | `onlyAnEmptyLineCanBeDeletedEvenWhenANonemptyLineHasDanglingMembership` 期望 `LINE_REJECTED/LINE_NOT_EMPTY`，实得 `LINE_SAVED`。 |
| 跳过切线确认 | 170 / 2 / 0 / 0 | `switchingWithAnUnsavedTreePromptsAndCancelPreservesTheDraft` 与 `switchingWithATaskFormOrChapterRenameDraftRetainsTheEditedTextUntilConfirmed` 均找不到丢弃提示。 |

恢复后执行 `./gradlew --offline test --rerun-tasks --console=plain`。446 份 JUnit XML 汇总 **4425 / 0 / 0 / 0**。新增 11 项用例覆盖章节权限、写失败回滚、会话回执、重连、排序、滚动页签与草稿保护。握手用例核对了旧客户端和旧服务端的双向能力协商。

**运行时证据。** SSH 转发恢复后，在 Darwin arm64 上按 SHA-256 核对同步的源码，通过 `~/.hermes/scripts/bq-mac.sh server` 启动隔离专服。Linux aarch64 的隔离专服也通过了相同的验证。两端均使用 MITE R196、FishModLoader 3.4.2、RustedIronCore 1.5.0 和 ManyLib 2.3.1。管理员通过 `QuestEditors.txt` 配置。无头 TCP 客户端执行原生登录与生产 `quest_edit` 收发，重复发送同一创建请求只提交一次，未授权连接收到 `DENIED`。以下为 Mac 服务端日志与 TCP 回包。

```text
[13:04:54] [Server thread/INFO] (STDOUT) Done (10.381s)! For help, type "help" or "?"
[13:05:34] [Server thread/INFO] (betterquesting) BetterQuesting saved quest line edit action=CREATE line=eebbb466-5252-43de-8724-c6c28d80a93b revision=1
[13:05:36] [Server thread/INFO] (betterquesting) BetterQuesting saved quest line edit action=RENAME line=eebbb466-5252-43de-8724-c6c28d80a93b revision=3
[13:05:36] [Server thread/INFO] (betterquesting) BetterQuesting saved quest line edit action=MOVE line=adaed354-4b6e-4cbd-b6c6-7b404bd51aac revision=4
[13:05:37] [Server thread/INFO] (betterquesting) BetterQuesting saved quest line edit action=DELETE line=adaed354-4b6e-4cbd-b6c6-7b404bd51aac revision=5
[line-tcp] line-delete-populated -> LINE_REJECTED/LINE_NOT_EMPTY
[line-tcp] fresh login chapter=Renamed Alpha count=1 order=[eebbb466-5252-43de-8724-c6c28d80a93b]
```

图形客户端实机验收待补，交互已有无头栅格覆盖。Claude 两次烟测均返回 `403 Insufficient account balance`，Antigravity 的 Gemini 返回 `403 PERMISSION_DENIED`，已配置网关的 Gemini Carbon 与 Hydrogen Sonar 都返回 `model_not_found`。这些请求只发送了 OK 探针，指定异源审核待补。

### 12.161 阶段 7 硬核生命接线

`QuestSettings.json` 的 `betterquesting:10` 内将 `hardcore:1` 设为 1 可启用硬核生命。新旧存档默认关闭。初始数和上限沿用 `livesDef:3`、`livesMax:3`。 `LifeDatabase.json` 的 `lifeDatabase:10` 内用 `zeroLifeAction:8` 选择策略，旧存档缺该字段时用 `BLOCK_RESPAWN`。配置随世界加载，未知值会隔离原文件并禁用写入。

| 零命策略 | 当前连接 | 重登 |
|---|---|---|
| `BLOCK_RESPAWN` | 保留死亡状态，拒绝重生并提示联系管理员 | 恢复正数生命后允许 |
| `SPECTATE` | 用原生出生流程创建实体并进入 MITE ghost 旁观。可移动和转向，服务端拦截交互、聊天命令、物品及经验拾取 | 登录时从生命数重新判定，管理员恢复正数生命后退出旁观 |
| `KICK` | 死亡流程完成后踢出 | 恢复正数生命后允许 |

死亡事务对独立的生命库副本扣命，JSON 临时文件同步、校验和替换完成后才发布计数并继续原生死亡流程。写入失败时保留旧计数，中止原生死亡回调，将血量恢复到 1。每个死亡实体只提交一次。重生使用 MITE 对血量、营养、床位、出生点与实体替换的既有流程。BQ 启用时用普通死亡按钮发重生请求，零命的准入限制可通过管理员恢复生命解除。 [platform-probes.md](platform-probes.md#阶段-7-硬核生命的死亡重生和道具)

完整心形以 `betterquesting:extra_life` 注册。保存物品栈时写入序号，成功兑换时序号与生命数在同一份 `LifeDatabase.json` 提交，再消耗手持物品。已满命的生存玩家仍会消耗心形，创造玩家首次成功兑换保留手持栈，重复使用已经登记的序号只清理该物品。上游的完整心形判定和满命消耗见以下源码。 [BetterQuesting.java:99](../BetterQuesting-master/src/main/java/betterquesting/core/BetterQuesting.java#L99) · [ItemExtraLife.java:52](../BetterQuesting-master/src/main/java/betterquesting/items/ItemExtraLife.java#L52)

`/bq_admin lives get|reset [玩家名或 UUID]` 省略玩家时操作命令发送者，控制台需显式指定。 `set|add <数量> [玩家名或 UUID]` 省略目标时作用于在线玩家。 `max|default <数量>` 保存到世界的任务设置。权限沿用任务编辑和代领奖的服务端管理员判定，专服可在 `QuestEditors.txt` 授权。控制台与 RCON 读取随包提供的英文 lang。客户端收到带参数的翻译组件，`set` 显示夹取后的已保存值，`default` 传固定语言键及一个数值参数。原命令的四个动作见上游。 [QuestCommandLives.java:57](../BetterQuesting-master/src/main/java/betterquesting/commands/admin/QuestCommandLives.java#L57)

变异对照组为 **13 / 0 / 0 / 0**。每轮用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*HardcoreLifeWiringTest'` 取 JUnit XML。核对每轮变异源码与失败用例后，用 `cmp` 恢复并比对原文件。

| 临时变异 | 四元组 | 失败断言 |
|---|---|---|
| 死亡只修改内存 | 13 / 3 / 0 / 0 | `deathIsStoredBeforeItIsPublishedAndBeforeWorldSave` 重载读得 3，期望 2。 `deathWriteFailureKeepsPreviousCountAndAllowsOneRetry` 缺少写盘异常。 `zeroLifeRestrictionIsSelectedByEachSavedPolicy` 重载后的原计数未进入零命策略。 |
| 兑换忽略配置上限 | 13 / 1 / 0 / 0 | `aFreshHeartAtTheCapIsConsumedWithoutAddingLife` 返回 `ADDED`，期望 `FULL_LIVES`。 |
| 跳过已兑换序号检查 | 13 / 3 / 0 / 0 | `successfulHeartCannotCountAgainAfterRestartOrTransfer`、`creativeRetainsTheHeartButOneSerialAddsOnlyOneLife` 重放返回 `ADDED`，满命用例重放返回 `FULL_LIVES`，三者均期望 `ALREADY_USED`。 |

Linux aarch64、Java 17 上用隔离专服执行真实服务端玩家的致死伤害、重生和物品右键回调。取证覆盖一次死亡只扣一次、模拟写入错误保留计数并取消死亡、正数生命走原生重生、三项零命策略、普通玩家权限拒绝、英文控制台输出、满命消耗和同一心形的重复使用。重启同一存档时，零命玩家仍受准入限制，管理员重置后可恢复重生，重放序号也仍被拒绝。

两条无头 TCP 连接完成 FishModLoader 登录并检查原生死亡界面标志。零命连接的命令被拦截，重生倒计时信号仍有回包。另一位管理员读取 0 命并恢复到 2 命，原旁观连接随即可以执行管理命令，读取确认更新到 3 命。取证专服通过控制台停止。

图形客户端和内置服的实机验收待补。指定异源审核待补。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity 返回 `403 PERMISSION_DENIED`，已配置的 Gemini Carbon 与 Hydrogen Sonar 返回 `404 model_not_found`。各渠道只接收了 OK 探针。

### 12.163 阶段 5 主题贴图、章节图标和书签空态

默认主题从当前资源包解码 `assets/betterquesting/textures/gui/panel_default.png`。主题 JSON 的 `nineSliceTexture` 指定路径，`tileNineSliceCenter` 为 `true` 时平铺中心，省略或为 `false` 时拉伸。四角逐纹素映射，窄面板从外缘保留可用纹素，四边只沿边长伸缩。`MitePanelTexture` 由 `TextureManager` 管理，平铺模式上传独立的中心区域并以 `GL_REPEAT` 绘制。Loom 命名 intermediate jar 的 `javap` 核实了 `AbstractTexture.getGlTextureId`、`TextureManager.loadTexture/getTexture/bindTexture/onResourceManagerReload` 和 `TextureUtil.uploadTextureImageAllocate`。声明的图片缺失、损坏或尺寸不足时沿用纯色背景和边框，同一贴图配置连续失败期间只记一次 WARN，资源包重载会重试。没有声明贴图的主题直接使用纯色。

章节页签读取已有的 `betterquesting:line_icon_id` 物品标识，绘制图标、名称和节点数。内置服读取任务线库，远程会话通过可选能力 `CHAPTER_ICONS` 在登录章节和 `LINE_READY` 目录刷新时携带图标。旧端按原格式收发并使用默认图标，启用图标后如果登录快照触及原有字节上限，也会发送纯章节数据。缺失、无效、无法解析或纹理不可用的图标回退到随包的 `quest_book.png`。

`QuestBook` 路由书签页签到本地空态页面。`betterquesting.gui.bookmarks.empty` 在中文显示“暂无书签”，英文显示“No bookmarks yet.”。切换、绘制及更新该页时不读取任务数据或发送编辑、领奖请求。

无头栅格通过注入 ZIP 资源包的 `FallbackResourceManager` 打开真实 PNG，复用生产解码和切片几何。下表色值为 ARGB。

| 场景 | 坐标与色值 |
|---|---|
| 默认面板四角及中心区域 | `(12,12)=FF515151`、`(99,12)=FF484848`、`(12,83)=FF424242`、`(99,83)=FF3B3B3B`、`(42,48)=FF161616` |
| 9×9 测试 PNG 的外侧角像素 | `(4,4)=FF0000A0`、`(21,4)=FF0800A0`、`(4,19)=FF0008A0`、`(21,19)=FF0808A0` |
| 9×9 测试 PNG 的内侧角像素 | `(6,6)=FF0202A0`、`(19,6)=FF0602A0`、`(6,17)=FF0206A0`、`(19,17)=FF0606A0` |
| 测试 PNG 的四边 | `(12,6)=FF0402A0`、`(13,18)=FF0407A0`、`(6,12)=FF0204A0`、`(20,11)=FF0704A0` |
| 测试 PNG 的中心 | 拉伸 `(8,8)=FF0303A0`、`(10,10)=FF0304A0`、`(13,12)=FF0404A0`、`(18,16)=FF0505A0`。平铺同坐标依次为 `FF0404A0`、`FF0303A0`、`FF0305A0`、`FF0503A0` |
| 声明的贴图不可用 | 四角 `FF6350AE`，`(42,15)=FF201A34`。缺失、损坏、尺寸不足各验证 1 条 WARN |
| 章节图标和名称计数 | `(31,64)` 默认书图标 `FF161005`，指定的测试图标 `FFBC7234`。`(40,59)` 的 `Chapter (0)` 文字为 `FFFFFFFF` |
| 书签空态和选中态 | `(25,63)`、`(28,63)` 为 `FFFFFFFF`，`(29,63)=FF1A1A1A`。`(82,46)=FF779AC5` |

| 临时变异 | JUnit XML 四元组（tests / failures / errors / skipped） | 失败证据 |
|---|---|---|
| 将整张 PNG 拉伸为一个矩形 | 2 / 2 / 0 / 0 | `realTextureKeepsCornersAndEdgesAndUsesTheConfiguredCenter` 的两种模式都在 `(6,6)` 期望 `FF0202A0`，实际 `FF0101A0` |
| 图标标识为空时抛异常 | 7 / 3 / 0 / 0 | `chapterTabRendersTheItemIconOrFallsBackToTheQuestBook` 的缺字段、空值和非法格式用例收到 `IllegalStateException` |
| 点击书签仍停留当前页 | 1 / 1 / 0 / 0 | `bookmarksSwitchLocallyAndRenderTheChineseEmptyState` 的屏幕实例断言失败 |

三项变异均在核对源码和 XML 后恢复。执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，449 份 JUnit XML 汇总 **4472 / 0 / 0 / 0**，其中无头面板栅格 21 项。

图形客户端的 GL 绘制和 GUI 缩放验收待补，书签的数据接入留给后续切片。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity 返回 `403 PERMISSION_DENIED`，网关两条 Gemini 路由返回 `404 model_not_found`。这些渠道只收到 OK 探针。GLM 补审输出截断且报告为空，Qwen 补审未返回 HTTP 响应。指定的 Claude/Gemini 审核待补。

### 12.164 阶段 7 领奖并发与恢复取证

同一玩家争抢用 12 个线程，双人与队伍各用 2 个线程，中断恢复用 1 个线程。每组 20 轮，使用真实存档路径。每轮在独立的 JUnit 临时目录中运行。通过 `QuestProgressLifecycle` 使用真实 `QuestProgressPersistence` 和 `QuestClaimPersistence`，重建任务库并从 `QuestProgress/` 与 `QuestClaims/` 读取状态。`RewardClaimDispatcher.claimSharedReward` 进入 `RewardClaimExecution`。测试玩家的 `RewardXP` 回调将每笔经验通过同一个 `DirectoryWorldStorage` 落盘，再从 `TestPlayerXp/<玩家 UUID>.xp` 读取。队伍场景通过真实事件桥完成任务并为 A 自动发放，B、C 在线且发放时暂不可用，重读共享资格后同时领取。两名领取者均到达发放回调后才继续。 [RewardClaimConcurrencyEvidenceTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/RewardClaimConcurrencyEvidenceTest.java)

最小复现需要同一玩家、同一任务和两个线程。首个线程在 XP 回调处暂停，第二个线程调用同一个持久领取入口并立即收到 `REJECTED`。放行首个线程后返回 `CLAIMED`，磁盘上有一份奖励。12 线程取证中，原版每轮都得到 1 个 `CLAIMED` 和 11 个 `REJECTED`。修复在 `QuestClaimPersistence.begin` 内按玩家与任务等待结算，释放后由同一领取入口读取已提交状态。发放回调发生重入时，持有发放权的线程遇到忙键立即返回。既有的重入测试通过。 [QuestClaimPersistence.java](../src/main/java/com/github/postyizhan/betterquesting/storage/QuestClaimPersistence.java#L118)

| 场景 | 轮次 | 原版通过 | 反转通过 | 修复后每次通过 | 落盘结果 |
|---|---:|---:|---:|---:|---|
| 同人同任务争抢 | 20 | 0 | 0 | 20 | 7 XP 一笔。修复后每轮 1 个 `CLAIMED`、11 个 `ALREADY_CLAIMED`。 |
| 两人同任务 | 20 | 20 | 20 | 20 | 两人各一笔 7 XP，重读后各自为已领取。 |
| 队伍共享 | 20 | 20 | 20 | 20 | A、B、C 各一笔 7 XP，共 21 XP，三人逐一重放均为 `ALREADY_CLAIMED`。 |
| 中断恢复 | 20 | 20 | 20 | 20 | 第二笔写入后抛异常。重读 `ISSUING` 游标 1，续领仅写入第三笔，最终磁盘为 `[7, 13, 19]`，续领和终态重放均为 `INTERRUPTED`。 |

四元组顺序为 tests / failures / errors / skipped。原版和反转运行的第 1 至 20 轮各为 **4 / 1 / 0 / 0**，只失于同人争抢。修复后定向运行与两次全量运行的第 1 至 20 轮各为 **4 / 0 / 0 / 0**。反转仅恢复 `QuestClaimPersistence` 的原始 guard，检查 XML 后恢复修复并核对 SHA-256。定向命令为 `./gradlew --offline test --rerun-tasks --console=plain --tests '*RewardClaimConcurrencyEvidenceTest'`。

全量命令 `./gradlew --offline test --rerun-tasks --console=plain`。原始 HEAD 的开工与归档对照均为 **4472 / 0 / 0 / 0**。修复后首次全量为 **4552 / 1 / 0 / 0**，既有 `deeplyNestedDocumentIsRejectedNotSilentlyAccepted` 期望 20000 层 JSON 解析抛异常，实际解析返回。当前树全量复跑为 **4552 / 0 / 0 / 0**，触发条件待定位。 [DatabaseFixtureTest.java](../src/test/java/com/github/postyizhan/betterquesting/core/storage/json/DatabaseFixtureTest.java#L297)

指定的异源审核待补。Claude 烟测返回 `403 Insufficient account balance`，配置的两个 Gemini 路由均返回 `404 model_not_found`，Antigravity CLI 报告未登录。已配置网关的 DeepSeek 补审两次截断，Qwen 补审请求超时，均未形成报告。

### 12.165 阶段 7 队伍成员界面与邀请通知

游戏内默认按 `P` 打开队伍界面，可在 ManyLib 重绑。成员按队长优先、名称排序。在线名称来自原版玩家列表，离线名称来自当前连接的 `name_sync` 缓存或集成服务器的名称缓存，缺名时显示 UUID。显示已有的共享奖励属性和共享进度不可用原因。运行时接线复用 ManyLib 的 HUD 绘制和客户端 tick。原版 API 由 Loom 重映射中间 jar 的 `javap` 核实，`NetClientHandler.handlePlayerInfo` 按连接标志更新 `playerInfoList`。 [MitePartyScreen.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/MitePartyScreen.java)

`invite_sync` 的收件箱推送在 HUD 右上角提示，打开队伍界面后可接受、拒绝或忽略。每次显示持续 10 秒，同一连接内按队伍 ID 和到期时间去重。忽略只关闭通知。接受和拒绝发送现有请求并等待对应 operation ID 的回执，按 lang 键显示结果。接受回执触发一次队伍读取，成员只在 `party_sync` 快照到达后更新。队伍界面打开时每 5.1 秒尝试读取，符合现有单连接节流，收到 `NO_PARTY` 后首次绘制即为空态。 [InviteSyncClientWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/InviteSyncClientWiring.java) [PartySyncClientWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/PartySyncClientWiring.java)

当前启动只为队伍注册 `party_sync` 与 `invite_sync`。§12.70 的 `PartyActionCodec` 提供消息编解码，§12.72 的 `PartyActionRouter` 返回路由判定。生产动作处理器、操作结果回包和主动移出推送尚未接通，创建、踢人、转让及退队入口禁用。共享进度缺少队伍属性和变更动作，§12.157 的 `betterquesting:party_share_rewards` 控制奖励发放。 [CommonBootstrap.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/CommonBootstrap.java#L83) [PartyActionRouter.java](../src/main/java/com/github/postyizhan/betterquesting/network/party/PartyActionRouter.java#L134)

新栅格用例检查 3 行成员的顺序和像素、角色与在线标识、共享奖励状态、空态、通知命中与断线清理。接受用例验证回执与成员快照之间仍为空态，更新后成员数增加 1。原有服务端邀请往返用例也确认实际队伍人数增加 1。首次全量 **4559 / 1 / 0 / 0**，失败为原打开入口白名单遗漏 `MitePartyScreen`，补入该入口并断言它使用当前连接打开且只有一处调用后，全量 `./gradlew --offline clean test --rerun-tasks --console=plain` 的 451 份 XML 为 **4559 / 0 / 0 / 0**。 [PartyPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/PartyPanelRasterTest.java)

三项变异分别执行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*PartyPanelRasterTest'`，每次查看失败 XML 与变异源码后逐项恢复，三份源码的 SHA-256 与变异前一致。

| 临时变异 | XML 四元组 | 失败用例与实得 |
|---|---|---|
| 移除绘制踢人与转让时的队长门槛 | 7 / 1 / 0 / 0 | `nonLeaderKeepsKickAndTransferPixelsAsPanelBackground`，踢人位置由底色 `0xFF1A1A1A` 变为按钮色 `0xFF686868` |
| 收到 `NO_PARTY` 时保留旧成员快照 | 7 / 1 / 0 / 0 | `evictionSnapshotImmediatelyClearsRosterAndRendersEmptyState`，仍看到原来的两名成员 |
| 移除邀请去重 | 7 / 2 / 0 / 0 | `declinedInviteDisappearsAndSameDeadlineCannotOpenItAgain` 与 `repeatedPushDoesNotRestartTenSecondTimerAndIgnoreSendsNoResponse`，同一邀请在拒绝或超时后重弹 |

图形客户端实测和异源审核待补。Claude 烟测返回 `403 Insufficient account balance`，已配置的两个 Gemini 路由均返回 `model_not_found`。

### 12.166 提交站与任务编辑并发取证

提交站用同一玩家、8 个请求线程、每轮两波。任务字段和同一任务线的排序各用两名编辑者与 2 个请求线程。每组 20 轮，库存和定义变更按服务端线程模型执行。原版窗口事务逐笔回包，真实 Anvil 区块和 BQ 进度重载读到累计扣除并计入 8 颗钻石、输入剩 2 颗、输出为空。字段冲突后重读重试落盘，两份排序中只有胜者的完整顺序落盘。 [逐轮取证](evidence/concurrency-station-edit.md)

`./gradlew --offline test --rerun-tasks --console=plain` 从 **4552 / 0 / 0 / 0** 增至 **4612 / 0 / 0 / 0**。临时编译副本的两处变异使全部 60 个取证用例按预期失败。正式环境未证实产品缺陷。指定的 Claude 和 Gemini 渠道不可用。GLM‑5.4 只读补审及复核结果见取证报告。

### 12.167 阶段 7 奖励选择弹窗

领取回包或只读状态查询进入 `CHOICE_REQUIRED` 后，任务书弹出可滚动的选择面板，显示物品图标、名称和数量。每个自选奖励槽保留一项，多组在同一条 `betterquesting:claim` 请求里提交。请求沿用奖励槽位，过滤无效项后仍使用原始选项索引。待选择状态下按 ESC 关闭弹窗并丢弃草稿，在详情点击「选择奖励」可重新打开。提交中的请求仍由连接会话接收结果。 [RewardChoiceDialog.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/RewardChoiceDialog.java) [QuestDetailPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestDetailPanel.java)

等待回包时禁用确认。收到 `CLAIMED` 或 `ALREADY_CLAIMED` 后关闭弹窗并刷新详情槽。拒绝、发送失败和部分发放失败显示本地化原因，可以重试同一份选择。超时先查状态，服务端仍等待选择时可重新提交。查到未领取时可通过普通领取请求续发服务端已经锁定的选择。断线禁用确认。任何必选组没有有效选项时显示配置错误，覆盖服务端实际返回 `NOT_CLAIMABLE` 的情况。 [QuestClaimSession.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestClaimSession.java)

| 无头检查 | 栅格与状态断言 |
|---|---|
| 可选项 | 两个有效项各输出名称和图标。图标采样为 `FF229E96` 与 `FFBA743E`，数量 `×3` 和 `×1` 均有文字像素。滚动后可提交第八项。 |
| 按组选择 | 在同组选择第二项会取消第一项。两组填满后才启用确认，解出的提交帧为 `{7=2, 13=0}`。 |
| 等待与断线 | 确认底色为 `FF686868`。等待中多次点击共排队 1 次初始领取和 1 次选择提交。ESC 在待选择状态只保留初始领取包。 |
| 结束与空配置 | 两种成功回包都使弹窗消失，详情槽 `(201,167)` 变为 `FF779AC5` 且图标仍在。零选项显示中文错误文字像素并保持确认禁用。 |

两次变异用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestDetailPanelRasterTest'`。检查变异源码和 XML 后逐项恢复，SHA-256 与变异前一致。 [QuestDetailPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestDetailPanelRasterTest.java)

| 临时变异 | XML 四元组 | 失败证据 |
|---|---|---|
| 提交中仍允许确认和发送选择 | 44 / 2 / 0 / 0 | `pendingChoiceConfirmDrawsTheDisabledColor` 得到启用色 `FF404040`。`repeatedConfirmClicksQueueOnlyOneChoiceRequest` 从 2 个包增为 4 个。 |
| ESC 先确认再关闭 | 44 / 1 / 0 / 0 | `escapeDismissesWithoutSendingAndChoiceCanBeReopened` 从 1 个包增为 2 个。 |

干净副本首次离线全量为 **4559 / 2 / 0 / 0**，两例 8 MiB 边界测试写入 `/tmp` 时遇到设备空间耗尽。用 `JAVA_TOOL_OPTIONS` 将 `java.io.tmpdir` 指向 Gradle 目录下的临时目录后，基线为 **4559 / 0 / 0 / 0**。恢复变异后以相同设置执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，451 份 XML 汇总为 **4574 / 0 / 0 / 0**，详情栅格组为 **44 / 0 / 0 / 0**。

图形客户端实机验收和指定异源审核待补。Claude 两次烟测返回 `403 Insufficient account balance`。配置的两个 Gemini 路由报告模型不存在，网关模型清单无 Claude 或 Gemini，Antigravity 返回 `403 PERMISSION_DENIED`。审核渠道仅收到了 OK 探针。

### 12.168 阶段 9 任务线创建向导与图标选择器

「管理任务线 → 新建」打开向导。名称按 `EditFieldLimits.validLineName` 拦截，128 个 UTF-16 码元可保存，超过上限时显示本地化提示。初始位置从 1 开始，默认排在末尾。单行描述为可选项，保存到 `betterquesting:desc`。「编辑章节」可同时提交名称和图标。写入失败时，章节名称、图标和顺序采用最后确认的状态，向导草稿保留供重试。 [QuestLineManagement.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLineManagement.java)

选择器扫描 FishModLoader 提供的目录或 JAR 根路径中的 `assets/betterquesting/textures/gui/line_icons/*.png`，按路径排序并去重。运行时通过当前资源管理器绘制扫描到的内置图标。空扫描以任务书作为候选。无法绘制的图标显示叉形占位，已保存但未扫描到的图标也可保留在候选项中。选择「无图标」提交空的 `line_icon_id`，章节页签对空 ID 使用任务书兜底。 [MiteCanvasResources.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/MiteCanvasResources.java) [QuestLineIconPicker.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLineIconPicker.java)

`QUEST_LINE_DETAILS` 协商新增字段。新建和编辑沿用 `quest/line_edit` 的 `CREATE` 和 `RENAME`，扩展帧明确区分空图标和旧请求缺少图标更新字段的情况。旧创建仍要求合法的非空图标。名称、非空图标和位置沿用既有判定，新增描述使用现有描述长度上限。生产通道用例重载后验证 4096 个汉字的描述、初始顺序、图标更新及清除。 [QuestLineEditRequest.java](../src/main/java/com/github/postyizhan/betterquesting/network/quest/QuestLineEditRequest.java) [QuestEditServerWiringTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/QuestEditServerWiringTest.java)

| 无头检查 | 栅格与状态断言 |
|---|---|
| 名称长度 | 129 个 UTF-16 码元使保存底色为 `FF686868`，点击和回车均无写请求。改为 128 个码元后底色为 `FF404040`。 |
| 资源与高亮 | 六个 PNG 对应六个图标绘制项。罗盘背景采样 `FF17655F`，选中边框 `FFE6B865` 随点击移动。 |
| 滚动、占位和兜底 | 损坏 PNG 滚入后显示 `FF686868` 底色和 `FFFFFFFF` 叉形像素，仍可提交该 ID。空扫描只显示任务书候选和「无图标」按钮。 |
| 创建与编辑回执 | 创建写盘失败后名称、描述、位置和高亮均保留。重试的请求与第一次相同。编辑写盘失败后原页签图标为 `FF79273F`，重试成功后为 `FF17655F`，名称随成功回执刷新。 |

反转前定向测试为 **165 / 0 / 0 / 0**，其中任务线管理栅格组 **13 / 0 / 0 / 0**。两次反转均执行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestLineManagementRasterTest'`。核对变异源码和 XML 后逐项恢复，用 `cmp` 和 SHA-256 核对恢复后的文件。 [QuestLineManagementRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestLineManagementRasterTest.java)

| 临时变异 | XML 四元组（tests / failures / errors / skipped） | 失败断言 |
|---|---|---|
| 名称确认只检查非空 | 13 / 1 / 0 / 0 | `wizardDisablesConfirmationBeyondTheNameLimit` 的确认底色从 `FF686868` 变为 `FF404040`。 |
| 提交时将空图标替换为任务书 | 13 / 1 / 0 / 0 | `wizardSubmitsAnEmptyIconWithTheDescriptionAndRequestedPosition` 收到 `betterquesting:textures/items/quest_book.png`。 |

恢复后执行 `./gradlew --offline test --rerun-tasks --console=plain`，453 份 XML 汇总 **4645 / 0 / 0 / 0**。

图形客户端实机验收与指定异源审核待补。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity 的 Gemini 烟测返回 `403 PERMISSION_DENIED`。审核渠道只收到 OK 探针。

### 12.169 阶段 5 多主题与本地外观切换

任务书的「外观」页签从模组根目录和已启用资源包扫描 `assets/betterquesting/themes/*.json`。有效主题按 ID 去重排序，由当前资源管理器读取定义。默认主题排在首位，内置主题和控件提供中英文 lang 键。外部主题没有对应翻译时显示 ID。点选主题立即重绘面板，取消或切到其他页签会放弃预览。点击「应用」成功后以新主题返回原页签。 [QuestThemePicker.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestThemePicker.java)

玩家的选择存放在客户端游戏目录下的 `config/betterquesting-appearance.json`。应用经 `AtomicFileStorage` 替换文件，写入失败会保留预览及上次确认值并显示本地化错误。每个客户端进程首次打开任务书时读取配置，格式损坏时选用默认主题并记一条 WARN。已保存的主题暂时不可用时显示默认主题，同一不可用期间只记一条 WARN。 [QuestThemePreferences.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestThemePreferences.java)

新增 `dark_blue` 主题、独立九宫格 PNG 和 `titleFontSize`。缺字段逐项从当前资源包的 `default.json` 继承。声明的 PNG 无法读取时尝试默认 PNG，以默认 PNG 的源边框取样并保留当前主题的边框宽度、排版、标题色和字体大小。显式设置 `nineSliceTexture: null` 可使用纯色。Loom 重映射中间 jar 的 `javap` 核对了 `Minecraft.mcDataDir`、`getResourcePackRepository`、仓库条目与资源包文件名，以及 `FontRenderer.FONT_HEIGHT` 的初始值 9。 [ThemeRegistry.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/ThemeRegistry.java) [dark_blue.json](../src/main/resources/assets/betterquesting/themes/dark_blue.json)

无头栅格经 `FallbackResourceManager` 从 ZIP 读取真实 PNG，复用图像解码和九宫格几何。色值为 ARGB。

| 位置或场景 | 默认主题 | 深蓝主题 |
|---|---|---|
| 左上 `(12,12)`、右上 `(99,12)` | `FF515151`、`FF484848` | `FF62C4F4`、`FF59B8ED` |
| 左下 `(12,83)`、右下 `(99,83)` | `FF424242`、`FF3B3B3B` | `FF337DC4`、`FF2B66AB` |
| 标题栏底色 `(55,25)` | `FF282828` | `FF153E67` |
| 标题字形纵向采样 | `(25,22)=FFFFFFFF`，下一行恢复底色 | `(27,24)` 和 `(27,25)` 为 `FFE6F5FF`，下一行恢复底色 |
| 外观预览、取消、应用后的左上 `(30,30)` | 首次打开和取消为 `FF515151` | 点选、应用、重开任务书及新配置实例加载后为 `FF62C4F4` |

缺失、损坏或尺寸不足的自定义贴图均验证默认四角像素、自定义标题底色 `(42,18)=FF293F61` 与每次连续失败一条贴图 WARN。八类损坏配置分别验证默认主题与一条配置 WARN。 [QuestListPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestListPanelRasterTest.java) [QuestThemePreferencesTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestThemePreferencesTest.java)

反转前定向四组为 **64 / 0 / 0 / 0**。每轮以 `./gradlew --offline test --rerun-tasks --console=plain --tests` 定向运行，核对变异源码和失败 XML 后逐字节恢复，并核对 SHA-256。

| 临时变异 | XML 四元组（tests / failures / errors / skipped） | 失败断言 |
|---|---|---|
| 缺少 `panelBackground` 即丢弃自定义主题 | 1 / 1 / 0 / 0 | `sparseThemeInheritsOnlyMissingFieldsFromTheResourceDefault` 的标题底色期望 `FF123456`，实得 `FF282828` |
| 本次选择只在内存生效，磁盘写入上一次的 ID | 1 / 1 / 0 / 0 | `pickerPreviewsCancelsAndAppliesAcrossBookAndClientReopens` 在新配置实例打开后，`(30,30)` 期望 `FF62C4F4`，实得 `FF515151` |
| 跳过默认 PNG 回退 | 3 / 3 / 0 / 0 | `unavailablePanelTextureWarnsOnceAndKeepsTheCustomLayoutWithDefaultArt` 的三个参数在 `(12,12)` 均期望 `FF515151`，实得 `FF6350AE` |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，454 份 JUnit XML 汇总 **4664 / 0 / 0 / 0**，比基线增加 19 项。

图形客户端的 GL 绘制和 GUI 缩放待实测。Claude 三次 OK 探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，网关的两个 Gemini 别名返回 `404 model_not_found`。GLM 补审截断后重试超时，Qwen 定向补审超时。指定异源审核待补。

### 12.170 阶段 5 本地任务书签

任务详情标题右侧新增空心与实心星标，悬停显示「收藏」或「取消收藏」。书签页签以滚轮浏览任务标题、任务线名称和完成状态。点击有效条目打开对应任务线，通过同一节点投影选中任务并显示详情。节点超出视口时移动画布将其居中。任务迁移到其他任务线后，条目使用当前所属任务线。没有所属任务线时跳到「全部任务」画布。 [QuestDetailPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestDetailPanel.java) [QuestLinePage.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLinePage.java)

收藏存放于客户端游戏目录的 `config/betterquesting-bookmarks.json`，按登录玩家名（大小写折叠）及单人存档目录名或联机端点分区。不同步到其他设备/玩家。收藏、取消和清理通过 `AtomicFileStorage` 写入，成功后更新内存。写失败保留上次确认的列表。首次读取损坏文件回退为空列表并记一条 WARN，随后打开任务书复用该存储实例。Loom 重映射中间 jar 的 `javap` 核对了 `mcDataDir`、`getSession`、`getUsername`、`getIntegratedServer`、`getFolderName`、`getNetManager` 和 `getSocketAddress`。 [QuestBookmarks.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestBookmarks.java) [QuestListScreenOpener.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestListScreenOpener.java)

页面读取单人任务库或远程会话已收到的定义和完成状态，每 20 个客户端 tick 刷新，并在跳转及清理时复核。任务定义尚未同步时保留书签并提示等待。最新已收到的任务定义缺少某个 UUID 时，该行保留收藏时的标题并标为「已失效」。「清理失效书签」一次移除当前确认失效的条目。远程服上的其他玩家修改任务后，删除状态随现有定义同步或重连更新。 [QuestBookmarksPage.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestBookmarksPage.java) [SnapshotQuestLineSource.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/SnapshotQuestLineSource.java)

| 无头检查 | 栅格与状态断言 |
|---|---|
| 星标与书签数 | 星标内部 `(351,75)` 依次为 `FF404040 → FFE6B865 → FF404040`，悬停文案跟随状态。书签数 `0 → 1 → 0`，重新加载配置得到同样的收藏和取消结果 |
| 滚动与选中 | 滚到底部后点击深层任务，画布 `(104,134)` 为选中描边 `FFE6B865`，`(104,140)` 为完成填色 `FF779AC5`。再次点击同一位置取消选中，描边恢复为 `FF779AC5` |
| 失效与同步 | 条目标记 `(19,58)` 从完成色 `FF779AC5` 变为失效色 `FF686868`，显示「已失效」。点击该行留在书签页，清理后重新加载只剩有效 UUID。任务定义暂缺和清理抬键前失去定义均保留条目 |
| 设置文件 | 七类损坏输入各回退为空并记录一条 WARN。另验证多玩家及多存档隔离、插入顺序、重载和写失败保留原收藏 |

反转前定向测试为 **17 / 0 / 0 / 0**。每轮使用 `./gradlew --offline test --rerun-tasks --console=plain --tests` 定向运行，核对变异源码和 XML 后恢复。三个源码文件均用 `cmp` 与变异前的副本逐字节核对，并核对 SHA-256。 [QuestBookmarksRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestBookmarksRasterTest.java) [QuestBookmarksTest.java](../src/test/java/com/github/postyizhan/betterquesting/client/gui/QuestBookmarksTest.java)

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 收藏只更新内存，跳过写入非空列表 | 2 / 2 / 0 / 0 | `starTogglesPixelsAndBookmarkRowsAndPersists` 与 `savesByPlayerAndLocationAndPreservesOrderAcrossRestarts` 在重载时预期 1 条和 2 条，均读到空列表 |
| 渲染标题直接读取当前任务 | 3 / 2 / 0 / 0 | `deletedQuestUsesInvalidStyleAndClearRemovesOnlyDeletedBookmarks` 与 `missingSnapshotCannotInvalidateOrClearBookmarks` 在绘制时抛出 `NullPointerException`。迁移任务线用例通过 |
| 跳转移动画布后跳过选中 | 1 / 1 / 0 / 0 | `scrollingAndClickingBookmarkSelectsTheOffscreenNodeInItsOwnLine` 的 `(104,134)` 预期 `FFE6B865`，实得 `FF779AC5` |

恢复后运行 `./gradlew --offline test --rerun-tasks --console=plain`。456 份 XML 汇总 **4679 / 0 / 0 / 0**，其中新增栅格用例 6 项、存储用例 9 项。

图形客户端的 GL 绘制和 GUI 缩放待实测。指定异源审核待补。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，配置网关的 Gemini Carbon 和 Hydrogen Sonar 都返回 `404 model_not_found`。这些渠道只收到 OK 探针。

### 12.171 阶段 5 背包物品提示与任务进度

客户端通过 RIC 的 `onTooltipTail` 向背包原版列表追加最多三个任务条目及「还有 N 条」。标题先本地化，再截到最多 24 个 Unicode 码点，包含省略号。完成标记使用任务完成状态。缺失的观看者进度显示「未同步」，有记录的零值显示 `0/N`。探针从 Loom 重映射中间 jar 核对了列表的创建、原样返回及绘制。 [平台探针](platform-probes.md#物品提示框的尾部回调) [MiteQuestTooltips.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/MiteQuestTooltips.java)

索引覆盖 `Retrieval`、`OptionalRetrieval`、`Crafting`、物品奖励和选择奖励，使用解析后的物品 ID 与子类型归并精确及通配目标。同一物品关联同一任务占一行，匹配目标的计数合计。奖励条目附带奖励标记，仅为奖励时以任务完成位显示 `0/1` 或 `1/1`。绘制只查内存索引并格式化快照。对应数据线程在 tick 读取至多三条显示记录，首次悬停的计数在下个 tick 可用。 [QuestTooltipIndex.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestTooltipIndex.java) [QuestTooltipView.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestTooltipView.java)

单人由客户端环境的 Mixin 观察共享任务库提交，内置服 tick 读取该库并发布显示快照。联机索引随 `quest_sync` 完整定义首载、增量配置和全量替换重建，进度包只更新进度。断开或换连接后旧索引不可达。随机战利品组的联机清单只有组名和条目数，物品关联覆盖定义里明确列出的两类奖励。 [QuestSyncClientWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestSyncClientWiring.java) [LootSyncCodec.java](../src/main/java/com/github/postyizhan/betterquesting/network/loot/LootSyncCodec.java)

两轮使用 `./gradlew --offline test --rerun-tasks --console=plain --tests` 定向反转。反转前两组 XML 汇总 **18 / 0 / 0 / 0**，每轮检查源码和失败 XML 后恢复，用 `cmp` 和 SHA-256 确认源码与反转前逐字节一致。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 已就绪时每次追加提示前重建索引 | 1 / 1 / 0 / 0 | `appendUsesPublishedIndexAndSamplesOnlySelectedRows` 在首次悬停时检出对整个任务库的枚举 |
| 缺记录时回退到任务接口的默认计数 | 1 / 1 / 0 / 0 | `aMissingViewerRecordStaysUnsyncedButExplicitZeroIsShown` 预期「收集铁锭 · 未同步」，实得「收集铁锭 0/64」 |

恢复后运行 `./gradlew --offline clean test --rerun-tasks --console=plain`，457 份 XML 汇总 **4686 / 0 / 0 / 0**，新增用例 7 项。

头测中物品解析器使用固定映射，联机用例走真实 `quest_sync` 编解码和应用。图形客户端悬停及截图待验。Claude 两次 OK 探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，指定异源审核待补。 [QuestTooltipTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestTooltipTest.java)

### 12.172 阶段 9 编辑器批量操作

任务树编辑模式中，拖动空白处框选，Ctrl 点击追加或取消节点，Ctrl 框选可累加选区，Shift 拖动空白处平移。选中节点和框选矩形使用主题强调色，侧栏显示选中数。Loom 重映射中间 jar 的 `GuiScreen.handleMouseInput` 在 macOS 将物理 Ctrl 加左键改为次键再调用鼠标回调。任务树编辑器以 LWJGL 当前事件的物理键恢复左键选择，Command 也可切换选区。 [QuestTreeEditor.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestTreeEditor.java) [MiteCanvasScreen.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/MiteCanvasScreen.java)

批量删除的确认框分别显示画布内外受到影响的任务数和边数，统计对象是删后仍存在的直接依赖方。添加前置时从画布选一个节点，清除则可从侧栏选取已存在的前置，含画布外前置。添加会检查全库的传递路径，对成环和自连在确认前拒绝。已有关系的类型保留。 [QuestTreeDraft.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestTreeDraft.java)

将选中的多个节点拖到另一章节页签打开移动确认。移动保留任务 UUID、进度及组内依赖，追加到目标章现有顺序末尾，已在目标章的条目保留原位置。与未移动任务相连的边在移动后仍有共同章节时保留，其余按确认框显示的数量断开。服务端在同一份事务副本内处理两章成员和依赖，独立验证源章成员和目标容量。移动动作经可选 `QUEST_TREE_MOVE` 协商。 [QuestEditTransaction.java](../src/main/java/com/github/postyizhan/betterquesting/questing/edit/QuestEditTransaction.java) [QuestMoveRequirements.java](../src/main/java/com/github/postyizhan/betterquesting/questing/edit/QuestMoveRequirements.java)

每次确认发送一条写请求。删除复用多 ID `DELETE`，前置复用多条目 `EDIT`，移动通过同一 `quest/tree_edit` 发 `MOVE`。三者沿用服务端权限检查、会话内去重、版本检查和原子落盘。目标章和断边预览需要同版本章节目录时先做只读查询。前置编辑成功后可合并读取更新后的任务定义。单节点草稿需先保存或取消，超过单包限制的批次在确认前提示。拒绝后恢复最后确认的画布、选区和视口。版本冲突或回执结果不明确时重取服务端任务树，移动另重取章节目录。 [QuestEditClientWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestEditClientWiring.java)

| 验证 | 无头栅格与状态断言 |
|---|---|
| 多选 | 框选边 `(22,60)` 和 `(46,96)` 为 `FFE6B865`。释放后 A、B 边框同色，Ctrl 取消 B 后 `(25,83)` 恢复 `FF686868`，计数从 2 变为 1，再追加 C 回到 2。 |
| 删除 | 画布内外各有 1 个任务失去 2 条直接依赖，间接依赖未计入。取消保持 3 个节点，确认后 3 → 1。拒绝后回到 3 个且图像逐像素恢复。 |
| 移动 | 拖入目标页签显示强调线，确认列出两条断开的边。成功后源章只余 C，目标章为 `[D, A, B]`，B 的内部隐藏边和共享章依赖仍在。目标章栅格 `(32,95)`、`(32,115)`、`(72,95)` 均为节点色。拒绝保留两章旧归属，缺回执时先恢复预览，再读取两章状态。实际收包、写盘失败、同操作 ID 重试与重载测试验证了保存版本、成员、布局、前置类型和玩家进度。 |
| 前置 | 经画布外任务形成的环在确认前拒绝，图像和请求数保持原值。成功添加和清除各用一个 `EDIT`，仅包含发生变更的任务。生产收包测试分别走一条请求提交 60 项前置修改和 60 项删除。 |

定向对照组为 **229 / 0 / 0 / 0**，含 21 项任务树编辑栅格用例和 22 项服务端收包用例。每次反转后执行 `./gradlew --offline test --rerun-tasks --console=plain`，前两次以 `QuestTreeEditorRasterTest` 为过滤条件，第三次加上 `QuestEditServerWiringTest`。逐次核对变异源码及 JUnit XML，恢复后用 `cmp` 和 SHA-256 比对原文件。

| 临时变异 | 四元组（tests / failures / errors / skipped） | 失败断言 |
|---|---|---|
| 移除批量添加前置的传递闭环检查 | 21 / 1 / 0 / 0 | `batchPrerequisiteRejectsCyclesThroughOffChapterQuestsBeforeConfirmation` 缺少成环提示。 |
| 批量请求被拒时跳过草稿恢复 | 21 / 3 / 0 / 0 | `rejectedBatchDeleteRestoresEveryNodeDependencyAndSelection` 期望恢复 3 个节点，实得 1 个。移动拒绝和回执不明确用例在 `(25,91)` 得到 `FF686868`，期望 `FFE6B865`。 |
| 移动时断开所有组间边 | 43 / 2 / 0 / 0 | `droppingSelectedNodesOnAnotherTabConfirmsCutsAndPublishesBothMemberships` 的两条断边文案断言失败。`batchMoveIsAtomicAndPreservesProgressAndLinksSharingAChapterAfterReload` 重载后 B 的前置从预期的 A、D、E 减为 A。 |

全部恢复后运行 `./gradlew --offline clean test --rerun-tasks --console=plain`。457 份 JUnit XML 汇总 **4699 / 0 / 0 / 0**，比干净基线多 13 项。

图形客户端的鼠标输入、GUI 缩放和 GL 绘制待实机验收。指定异源审核待补。Claude 两次 OK 探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，配置网关的两个 Gemini 模型返回 `404 model_not_found`。 [QuestTreeEditorRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestTreeEditorRasterTest.java) [QuestEditServerWiringTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/QuestEditServerWiringTest.java)

### 12.173 阶段 5 任务页签搜索与完成状态筛选

「任务」页签顶部接入 §12.156 的 `QuestEditText` 和 `MiteQuestEditInput`。键入、删除和粘贴即时更新结果。输入上限沿用 64 个 UTF-16 码元，粘贴按完整码点截断。搜索按 Unicode 码点折叠大小写并匹配本地化标题、描述和任务线名中的子串。完成状态按钮按「全部 → 仅未完成 → 仅已完成 → 全部」切换。空态、输入法提示和剪贴板降级提示都有中英文 lang 键。Loom 重映射中间 jar 的 `javap` 复核了 `GuiScreen.handleKeyboardInput` 取 LWJGL 字符并分发到 `keyTyped(CI)V` 的路径。 [QuestEditText.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestEditText.java) [QuestSearchPage.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestSearchPage.java)

结果每个任务 UUID 一条，含标题、任务线和完成状态。任务属于多条任务线时，优先跳到名称命中的任务线，其余使用任务线顺序中的第一条。无所属任务线时跳到「全部任务」。点击结果复用书签的选中和居中路径。查询与完成状态筛选在同一个任务书会话中保留。浏览画布上已匹配的节点以主题文字色描边，其他节点用降低透明度的主题禁用色填充。选中节点继续使用主题选中色。 [QuestListScreenOpener.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestListScreenOpener.java) [QuestLineCanvasModel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLineCanvasModel.java)

索引缓存单码点和相邻码点对的候选，输入只在索引中查找并验证候选子串。搜索页及启用筛选的画布每 20 个客户端 tick 刷新。单人读取任务库与章节库的脱离快照，远程先用登录快照，在任务同步全量应用后按客户端定义版本复用或更新定义。定义或章节变化时重建索引，纯进度变化复用索引并刷新结果。释放鼠标时复核目标，避免在任务删除后打开移入同一行的其他任务。 [QuestSearch.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestSearch.java) [QuestSyncClientWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestSyncClientWiring.java)

| 验证 | 无头栅格与状态断言 |
|---|---|
| 即时匹配 | 默认 4 条，键入 `iron` 后立即剩 `Iron Tools`、`Steel Blade` 两条。`途探`、`铁砧` 分别命中标题、描述各一条，`作坊` 命中三条并给共用任务选择名称命中的任务线。 |
| 画布跳转 | 跨任务线跳转后，其他命中的 `(25,77)` 为 `FFFFFFFF`，所选节点的 `(25,97)` 为 `FFE6B865`，未命中的 `(25,117)` 为 `FF414141`。清空查询后恢复默认填色。15 条结果滚到底部后，深处节点居中，`(113,170)` 为选中描边。 |
| 状态筛选与更新 | 与 `iron` 叠加的未完成筛选先有一条。任务完成后自动变为零条，切到仅已完成显示两条。修改其中一条的描述后维持当前查询与模式，结果减为一条。远程进度包保留同一份定义缓存，定义更新替换缓存。 |
| 边界 | 无匹配时 `(25,73)` 为中文空态文字像素。不可用的 Ctrl+A/C/V 显示降级提示并保留原查询。超长粘贴截到 64 码元，退格一次删去末尾的补充字符。按下后被删除的条目无法打开其他任务。 |

反转用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestSearch*Test'`。两份 JUnit XML 的定向对照组为 **11 / 0 / 0 / 0**。每次先核对变异源码和失败 XML，再恢复并用 `cmp` 与 SHA-256 核对。 [QuestSearchRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestSearchRasterTest.java) [QuestSearchTest.java](../src/test/java/com/github/postyizhan/betterquesting/client/gui/QuestSearchTest.java)

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 每次查询改动都重读任务库 | 11 / 1 / 0 / 0 | `typingFiltersImmediatelyWithoutReadingTheQuestDatabase` 预期读库 1 次，实得 5 次。 |
| 关闭大小写折叠 | 11 / 6 / 0 / 0 | `iron` 从两条变成零条，跳转用例缺少目标行，完成筛选结果也为空。`checkpoint` 从 15 条减至零条，`IRON` 与补充平面码点的大小写匹配断言失败。 |
| 移除搜索结果描边 | 11 / 1 / 0 / 0 | `jumpingHighlightsOtherMatchesDimsNonmatchesAndKeepsTheQuery` 的 `(25,77)` 从 `FFFFFFFF` 变为 `FF686868`。 |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，459 份 JUnit XML 汇总 **4711 / 0 / 0 / 0**。新增 8 项栅格测试、3 项搜索逻辑测试及 1 项远程定义同步测试。

真实图形客户端的输入法、剪贴板、GUI 缩放和 GL 绘制待验收。指定异源审核待补。Claude 两次探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，已配置网关的 Gemini Carbon 和 Hydrogen Sonar 返回 `404 model_not_found`。探针仅提交 OK 请求。

### 12.174 任务线地图总览

「任务」页签的「总览」打开默认任务线。任务线和已加载的结构编辑器都可用标题栏按钮切换当前任务线的总览。总览复用对应画布的拓扑坐标，按章节栏下方可用区域等比适配，绘制最多 6 像素宽的方块。完成和未完成分别取主题强调色和禁用色，选中节点加描边。多选时显示选区第一项的任务名。重叠到同一像素时，点击优先命中画在最上层的节点。 [QuestLineOverview.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLineOverview.java) [QuestLinePage.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLinePage.java)

松开鼠标完成节点点击，回到原画布并单选、居中该节点。拖动总览时视口框随指针移动。滚轮按 1.25 倍步进调整原画布的缩放，范围 0.5 至 2.0，保持总览节点投影固定。结构编辑器使用当前草稿布局。交互接在原有的鼠标回调上，鼠标按下和松开的分发由 Loom 重映射中间 jar 的 `javap -p -c` 复核。 [QuestLineViewport.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLineViewport.java) [QuestTreeEditor.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestTreeEditor.java)

| 验证 | 断言 |
|---|---|
| 行列、配色与细线 | 同列的两个根节点在编辑画布为 `(37,69)`、`(37,89)`，在总览为 `(64,101)`、`(64,165)`。后续列的 `(192,101)` 为完成色 `FF779AC5`，其上方 `(192,97)` 为选中描边 `FFE6B865`。垂直连线 `(192,130)` 为 `FF3C3C3C`，右邻像素保持底色。画布内唯一文字为选中的任务名。 |
| 点击、拖动和滚轮 | 滚轮后地图的最后一格仍在 `(353,133)`。点击松开后，18 列样例的第 18 个节点在编辑视口中心 `(104,133)`，`(104,126)` 和 `(89,133)` 的描边锁定 1.25 倍尺寸。另锁定屏内节点居中、拖动时两个轴都平移、从节点上拖动不触发选中，以及缩放上下限。 |
| 入口与空态 | 中文「任务」页签按钮打开默认章节总览，点击节点后在浏览画布中心出现选中描边。空结构编辑器的总览只显示 lang 空态文字，地图中心保持底色。 |

200 节点压力样例为 20 列 × 10 行，含 19,000 条前置关系且节点全部选中。每个源节点的横向连线取同一起点的线段并集，每个目标节点的纵向连线取同一终点的线段并集。每节点最多两条线、一个方块和一层描边，外加最多四条视口边线和一个任务名，故地图绘制命令严格小于 **806**。Linux aarch64、Temurin 17 上实测 **785 条**（784 填充、1 文本）。适配及连线构建用时 **14.280 ms**。预热 400 帧后用计数绘制目标测量 1,000 帧，提交命令耗时 p50 **0.114 ms**、p95 **0.135 ms**。 [QuestLineOverviewTest.java](../src/test/java/com/github/postyizhan/betterquesting/client/gui/QuestLineOverviewTest.java)

两次反转均用 `./gradlew --offline test --rerun-tasks --console=plain` 和下表所列方法作 `--tests` 过滤。空态用例在两组都通过。每次核对变更源码和失败 XML 后恢复，`cmp` 与 SHA-256 均确认源码与反转前一致。 [QuestTreeEditorRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestTreeEditorRasterTest.java)

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 交换总览方块的 X/Y 内容坐标 | 2 / 1 / 0 / 0 | `overviewPreservesEditorColumnsAndRowsAndPaintsOnlyTheSelectedName` 的 `(64,101)` 从 `FF686868` 变成 `FF1A1A1A`。 |
| 点击节点时保留原视口位置 | 3 / 2 / 0 / 0 | `evenAnAlreadyVisibleNodeIsCenteredWhenChosenInTheOverview` 的 `(104,127)` 和 `clickingTheOverviewCentersAndSelectsAnOffscreenNodeAtTheNewEditorZoom` 的 `(104,126)` 均从 `FFE6B865` 变成 `FF1A1A1A`。 |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。460 份 XML 汇总 **4721 / 0 / 0 / 0**，新增 6 项无头栅格和 4 项逻辑用例。

指定异源审核和真实客户端的绘制、鼠标手势验证待补。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，已配置网关的 Gemini Carbon 和 Hydrogen Sonar 返回 `404 model_not_found`。Qwen 补审的两次请求均在收到正文前超时。

### 12.175 任务描述富文本

任务详情的描述先走现有的 lang 查找，再解析 `§0`–`§f` 的 16 色及粗体、斜体、下划线和删除线。颜色码清除已有样式，`§r` 恢复主题默认色和普通样式。`§k` 保留原字形，客户端首次遇见时记录一条 WARN。未知序列跳过并计数，保留相邻正文和显式换行。源文本超过 2048 个码点时，取前 2047 个码点并追加 `…`，截断点上的半个格式码直接丢弃。 [QuestDetailText.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestDetailText.java)

排版沿用 `BreakIterator` 断行、空行和正文裁剪。先按带样式的字宽换行，再按同色同样式的范围绘制。描述解析结果存入 64 项客户端 LRU，键保存有界文本和截断状态，哈希碰撞再按文本相等性区分。帧绘制使用已排好的行。Loom 重映射中间 jar 的 `javap -p -c -s` 核实了 `FontRenderer.drawString(Ljava/lang/String;III)I` 的样式重置、`§l/o/n/m` 的分派和粗体每个 UTF-16 单元的额外进位。 [QuestDetailPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestDetailPanel.java) [MiteCanvasDrawTarget.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/MiteCanvasDrawTarget.java)

| 验证 | 断言 |
|---|---|
| 两帧 ARGB | `(201,97)` 为 `FFFF5555`，`(202,97)` 为 `FF55FF55`，`(203,97)` 在 `§r` 后为 `FFFFFFFF`。逻辑用例另验证 `§r` 恢复非白色主题值 `C0123456`。 |
| 粗体换行与长文 | 158 像素正文内，79 个双宽字填满首行，第 80 个字在次行的 `(201,107)` 和 `(202,107)` 保持红色，绿色从 `(203,107)` 开始。滚动后可见中文和 `…`，栅格仍限制在正文区域。 |
| 非法输入和缓存 | 样例中的五个非法序列均计入计数，两个含 `§k` 的描述共触发一次 WARN。2048 个补充字符完整保留，超限时按码点裁剪。值相等的两个字符串重新排版时得到同一个解析对象，哈希碰撞的 `Aa` 和 `BB` 返回各自的文本。 |

变异前两组定向测试合计 **55 / 0 / 0 / 0**。每次反转使用 `./gradlew --offline test --rerun-tasks --console=plain` 和 `--tests`，核对实际源码及 JUnit XML 后用 `cmp` 和 SHA-256 验证恢复。 [QuestDetailPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestDetailPanelRasterTest.java) [QuestDetailTextTest.java](../src/test/java/com/github/postyizhan/betterquesting/client/gui/QuestDetailTextTest.java)

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 把格式码当普通字符 | 3 / 2 / 0 / 0 | `legacyDescriptionPaintsDifferentColorsAndResetOnEveryDraw` 的红色像素从 `FFFF5555` 变为 `FFFFFFFF`。`boldDescriptionWrapsUsingItsGlyphWidthAndKeepsItsStyle` 的首行末列变为底色 `FF1A1A1A`。长文滚动裁剪仍通过。 |
| 绕过解析缓存 | 9 / 2 / 0 / 0 | `secondLayoutReusesTheParseAndHashCollisionsKeepDistinctText` 和 `repeatedUseKeepsAParseCachedAsOlderEntriesAreEvicted` 的对象复用断言失败。 |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。461 份 JUnit XML 汇总 **4732 / 0 / 0 / 0**，本批新增 9 项逻辑和 2 项无头栅格用例。

真实客户端的字形和 GUI 缩放待验。指定异源审核待补。Claude 两次 OK 探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，已配置网关的 Gemini Carbon 与 Hydrogen Sonar 返回 `404 model_not_found`，网关目录无 Claude 或 Gemini 模型。

### 12.177 阶段 9 编辑器撤销与重做

任务树的撤销和重做恢复任务顺序、显式排序位置、全库有类型的前置边、待创建任务和待保存批次，同时恢复画布选区与视口。新建、复制、删除、连线和重排各记一步。批量删除、移动和前置变更的确认先应用到本地草稿，各记一步。跨章移动预览同时更新两个章节的任务数。点击保存后按顺序使用现有写请求和版本回执，成功步骤进入已确认状态，遇到拒绝时回滚其余草稿。版本不匹配的章节查询会提示冲突并保留已有的本地编辑。 [QuestTreeEditor.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestTreeEditor.java) [QuestTreeDraft.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestTreeDraft.java)

每个编辑草稿保留最近 50 步，首次淘汰最旧记录时显示提示。有效的新编辑截断重做分支。任务详情、目标和奖励条目、章节表单在字段失焦、切换字段或开始撤销时提交当前字段会话。同一字段连续键入、删除和粘贴合并为一步。目标或奖励子表单应用到父草稿时作为一步，章节图标选择也作为一步。工具栏按钮和 Ctrl+Z、Ctrl+Y、Ctrl+Shift+Z 共用历史。中英文文案说明保存会清空历史。Loom 中间 jar 的 `javap -p -c -s` 核实了 `GuiScreen.handleKeyboardInput()V` 调用 `keyTyped(CI)V`，快捷键沿用现有 Ctrl 与 Shift 输入路由。 [QuestEditHistory.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestEditHistory.java) [QuestEditor.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestEditor.java) [QuestLineDialog.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLineDialog.java)

| 验证 | 无头栅格与状态断言 |
|---|---|
| 删除 | 删除后 `(72,68)` 节点与 `(95,69)` 的边均为底色 `FF1A1A1A`。撤销后画布逐像素等于操作前，任务顺序、节点前置类型和画布外依赖完整恢复。 |
| 跨章移动 | 本地预览源章计数 3 → 1、目标章 1 → 3；撤销逐像素恢复画布，并恢复两章的成员和顺序及被截断的 `IMPLICIT` 边。重做恢复预览，显式保存后才发送原 `MOVE` 请求。 |
| 字段会话 | 连续输入 10 个字符并切换字段，一次撤销恢复原值，重做恢复全文。另有用例覆盖点击切换字段、清除重做分支、子表单类型及章节图标。 |
| 容量与按钮 | 第 51 步提示淘汰，继续编辑后不再提示。52 次创建仅能撤销最后 50 次，留下最早两个节点。可用按钮像素为 `FF404040`，禁用为 `FF686868`。 |
| 保存边界 | 栈双向可用时发起保存，等待回执时两个按钮禁用。成功回执后 Ctrl+Z、Ctrl+Y 和工具栏均保留已保存节点与画布。任务字段保存失败可继续撤销并重试，章节保存后关闭已确认草稿。 |

定向对照组 5 份 JUnit XML 合计 **102 / 0 / 0 / 0**。三项反转均使用 `./gradlew --offline test --rerun-tasks --console=plain` 和 `--tests`。逐项核对变异源码及失败 XML，恢复后的文件通过 `cmp` 和 SHA-256 比对。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 每次改字符后立即结束字段会话 | 1 / 1 / 0 / 0 | `typingTenCharactersAndLeavingTheFieldCommitsExactlyOneUndoStep` 撤销得到 `First quest012345678`，预期 `First quest`。 |
| 成功回执后保留历史 | 1 / 1 / 0 / 0 | `savingClearsBothStacksAndKeyboardAndButtonsCannotRestoreDrafts` 中 Ctrl+Z 后剩 0 个节点，预期保留已确认的 1 个。 |
| 只还原当前章节的节点定义 | 6 / 2 / 0 / 0 | 删除与移动的两个恢复用例分别在画布外任务 X 和 Y 上得到空前置，预期都保留指向 B 的 `IMPLICIT` 边。 |

全部恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。462 份 JUnit XML 汇总 **4767 / 0 / 0 / 0**，比干净基线多 14 项。

图形客户端的实体按键与 GUI 缩放验收待补。指定异源审核待补。Claude 两次 OK 探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`。已配置网关的两个 Gemini 路由返回 `model_not_found`，网关目录无 Claude 或 Gemini 型号。 [QuestTreeEditorRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestTreeEditorRasterTest.java) [QuestDetailPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestDetailPanelRasterTest.java) [QuestLineManagementRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestLineManagementRasterTest.java)

### 12.178 阶段 9 编辑器目标与奖励条目增删

目标候选取 `TaskRegistry.getAll()`，覆盖 `StandardTaskFactories` 注册的十二种标准类型。奖励候选取 `RewardRegistry.getAll()` 中有对应表单的物品、经验、命令、计分板、物品选择和战利品组六种。选择时用注册工厂的 `createNew` 进入子表单。默认列表为空时，首个方块或物品规格沿用 `BlockTypeSpec` 或 `ItemTypeSpec` 的构造值。物品规格的初始数量为 `0`，须填入正整数。战利品组沿用 `RewardLootGroup` 未选择的 `groupID=-1` 与 `rolls=1`，通过现有 `loot_sync` 连接清单选择组。物品选择奖励使用自己的 `choices` 表。 [QuestEditEntry.java](../src/main/java/com/github/postyizhan/betterquesting/questing/edit/QuestEditEntry.java) [QuestEditClientWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestEditClientWiring.java)

新增通过子表单校验后加入父草稿。删除先显示单条确认，再从草稿移除。两者各记一步。任务保存时仅为有增删的表构造补丁，保留余下条目的完整 NBT 配置并按草稿顺序写入从零开始的连续索引。已存在条目的字段草稿仍按 §12.156 处理。必填字段旁显示错误并禁用草稿保存，所选战利品组消失时也会禁用任务保存。 [QuestEditor.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestEditor.java) [QuestEditPayload.java](../src/main/java/com/github/postyizhan/betterquesting/network/quest/QuestEditPayload.java)

当时的 `QuestEditValidation.checkUnchangedTable` 对变更后的目标或奖励表返回 `INVALID_FIELD`。客户端在拒绝回执后恢复初始条目并清空当前历史，保留已输入的标题和描述供重试。条目持久化已在 §12.191 接线。 [QuestEditValidation.java](../src/main/java/com/github/postyizhan/betterquesting/questing/edit/QuestEditValidation.java) [QuestDetailPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestDetailPanel.java)

| 验证 | 无头栅格与状态断言 |
|---|---|
| 新增首个目标 | 从零条目标进入注册表类型选单。狩猎子表单显示工厂默认 `Zombie` 和数量 `1`，应用后出现一行草稿。解码请求得到一条 `bq_standard:hunt`，索引为 `0`，完整配置等于工厂构造结果。 |
| 删除与撤销 | 确认页禁用保存，Esc 取消确认。删除中间条目后 3 → 2，源索引 `[2, 7, 11]` 的条目表在请求中成为 `[0, 1]`，存活目标的自定义 NBT 得以保留。一次撤销逐像素恢复三行与顺序，重做再次删除。另有删除最后一项奖励后写入空表的断言。 |
| 战利品组校验 | 未选择时显示红色 `FFFF9090` 错误，保存按钮在 `(201,195)` 为禁用色 `FF686868`，点击或 Enter 均停在子表单。选择组 `42` 后变为可用色 `FF404040`，请求记录 `groupID=42` 与 `rolls=1`。另有清单迟到和组失效断言。 |
| 物品规格 | 新增收集目标、物品奖励及物品选择奖励须填写有效物品 ID 与正数量。解码核对收集规格以及奖励各自的物品列表。 |
| 服务端拒绝 | 将栅格测试中发送的请求交给真实 `QuestEditTransaction`，断言 `INVALID_FIELD` 且未调用写入器。拒绝回执恢复条目顺序，禁用撤销与重做，文本重试请求省略条目表。 |

三次反转都用 `./gradlew --offline test --rerun-tasks --console=plain --tests` 定向运行。每次核对变异源码和失败 XML，再恢复并用 `cmp` 与 SHA-256 核对。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 从第二个条目起让写出的索引偏移 `1` | 1 / 1 / 0 / 0 | `confirmedDeletionCompactsIndicesAndPreservesSurvivingDefinitions` 读到 `[0, 2]`，预期为 `[0, 1]`。 |
| 移除未选战利品组时的保存门槛 | 1 / 1 / 0 / 0 | `newLootRewardRequiresAGroupAndSendsTheChosenIdAndFactoryRolls` 在 `(201,195)` 读到 `FF404040`，预期为 `FF686868`。 |
| 拒绝回执跳过条目恢复 | 1 / 1 / 0 / 0 | `serverRejectionRestoresTheEntryDraftAndLeavesTextAvailableForRetry` 的三行恢复断言少了中间的 `Gain experience`。 |

全部恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。462 份 JUnit XML 汇总 **4777 / 0 / 0 / 0**，详情面板栅格用例 **59 / 0 / 0 / 0**，比干净基线多 10 项。

真实图形客户端验收待补。异源审核待补。Claude 探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，已配置网关的两个 Gemini 型号均返回模型不存在。网关目录列出的 108 个型号中没有 Claude 或 Gemini。仅发送了 `OK` 探针。 [QuestDetailPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestDetailPanelRasterTest.java)

### 12.179 大任务库性能基线

四个 JUnit 用例随默认 `test` 任务运行。样本由生产存档器写成 2,299,993 字节的 `QuestDatabase.json`，含 1000 个任务、200 条任务线、128 种物品和标准收集目标及物品奖励。最长任务线有 25 层、每层 20 个节点，非首层节点指向上一层的两个前置。存档加载走生产读取和迁移检查，随后建立搜索和 tooltip 索引。加载阶段边界由同一同步读取路径报告。 [QuestPerformanceFixture.java](../src/test/java/com/github/postyizhan/betterquesting/storage/QuestPerformanceFixture.java) [QuestDatabasePersistence.java](../src/main/java/com/github/postyizhan/betterquesting/storage/QuestDatabasePersistence.java)

在 Linux aarch64 Neoverse-N1、Temurin 17.0.21.1 上，以 `System.nanoTime()` 在预热后测三次取中位数。搜索涵盖标题、描述、任务线名、命中全部 1000 任务的单字符及无结果查询，分别对每种查询取中位数，并检查输入查询期间翻译调用数保持在建索引时的水平。tooltip 分别测一次精确命中、通配回退和未命中。阈值在本机三轮定向复跑的最大中位数基础上留 3 倍余量，按加载 10 ms、布局 1 ms、查询 1 ms、tooltip 1 µs 的单位向上取整。 [QuestPerformanceBaselineTest.java](../src/test/java/com/github/postyizhan/betterquesting/client/gui/QuestPerformanceBaselineTest.java)

| 场景 | 三轮校准最大中位数 | 全量中位数 | 阈值 | 阈值 / 全量中位数 |
|---|---:|---:|---:|---:|
| 加载及构建两种索引（1000 任务 / 200 线） | 100.427 ms | 118.517 ms | < 310 ms | 2.62× |
| 单线布局与投影（500 节点） | 2.149 ms | 1.061 ms | < 7 ms | 6.59× |
| 搜索单次（1000 任务，取最慢查询） | 0.267 ms | 0.252 ms | < 1 ms | 3.97× |
| tooltip 单次（取最慢路径） | 0.600 µs | 0.560 µs | < 2 µs | 3.57× |

阶段占比以一次加载、一次布局、一次搜索和一次 tooltip 查找的中位数之和 119.831522 ms 为分母。加载使用总时长居中的样本分段，搜索和 tooltip 取各用例中最大的中位数。

| 阶段 | 耗时（ms） | 占比 |
|---|---:|---:|
| 读盘、JSON 解析和 NBT 转换 | 59.696759 | 49.8172% |
| 存档格式与根结构校验 | 0.008600 | 0.0072% |
| 恢复定义、迁移检查与发布 | 42.849795 | 35.7584% |
| 搜索索引、快照及初始结果 | 11.253043 | 9.3907% |
| tooltip 索引 | 4.709115 | 3.9298% |
| 500 节点布局与投影 | 1.061448 | 0.8858% |
| 搜索查询（`q`） | 0.252202 | 0.2105% |
| tooltip 查找（最大中位数） | 0.000560 | 0.0005% |

内存以相同的已加载数据库和搜索快照为起点，每次保留 16 份索引，通过 `Runtime.totalMemory() - freeMemory()` 取显式 GC 后的增量，按份数折算并取三次中位数。搜索清空初始结果列表后再估算。全量运行估算搜索索引 378.84 KiB、tooltip 索引 48.13 KiB，合计约 427 KiB。数据库、共享快照及中间分配在测量范围之外。本机使用 G1，`ExplicitGCInvokesConcurrent=false`，`DisableExplicitGC=false`。三轮校准估算为搜索 378.84–378.87 KiB、tooltip 48.14–48.16 KiB。

两次变异均执行 `./gradlew --offline test --rerun --console=plain --tests '*QuestPerformanceBaselineTest'`。分别核对唯一失败的 JUnit XML，随后恢复源码并检查 SHA-256。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 在 `QuestSearch.setQuery` 的每次折叠查询变化时重建 `Index` | 4 / 1 / 0 / 0 | `queriesOneThousandQuestsWithoutRebuildingTheIndex` 中 `QUEST 0417` 为 2.581 ms，阈值 1.000 ms。翻译次数从预期的 2,201 增至 167,276。 |
| 在 `QuestLineLayout` 的节点循环中重新执行全图 `assignColumns` | 4 / 1 / 0 / 0 | `laysOutAndProjectsFiveHundredNodes` 为 58.580 ms，阈值 7.000 ms。节点数量和末列位置断言通过。 |

首次全量的两个迁移用例检出标准工厂注册串扰。样本现在仅在加载期间临时注册所需工厂，并在 `finally` 中恢复。注册与恢复在加载计时窗口之外。修正后基准和迁移用例的定向 XML 汇总为 **17 / 0 / 0 / 0**。 [UnresolvedTaskMigrationReportTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/UnresolvedTaskMigrationReportTest.java)

恢复两处变异后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。463 份 JUnit XML 合计 **4781 / 0 / 0 / 0**。性能用例含样本生成与堆估算共 1.775 秒。

可优化点是任务线排序。数据库发布与搜索快照都走 `getOrderedEntries`，比较器对每次比较调用 `lineOrder.indexOf`。按当前顺序生成 UUID 到下标的临时映射可减少较大任务包的重复线性查找。 [QuestLineDatabase.java](../src/main/java/com/github/postyizhan/betterquesting/questing/QuestLineDatabase.java) [QuestLineSorter.java](../src/main/java/com/github/postyizhan/betterquesting/questing/QuestLineSorter.java)

GLM 5.4 只读补审后，阶段计时改为显式检查回调到达，接受落在同一时钟刻度内的两个阶段，补审复核通过。指定 Claude/Gemini 审核待补。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，两个已配置 Gemini 网关路由均返回 `404 model_not_found`。

### 12.180 任务库加载优化

批次从干净副本 `29ad831` 开始。Linux aarch64 Neoverse-N1、Temurin 17.0.21.1 上，原 `QuestPerformanceBaselineTest` 首次定向重跑为 109.686 ms，读盘、JSON 与 NBT 为 39.295 ms，恢复与发布为 31.689 ms，两种索引为 38.692 ms。离线全量前测为 **4781 / 0 / 0 / 0**，加载及索引为 101.075 ms。

JFR 在预热后记录同一样本的 100 次加载。在 2,040 个执行采样栈中，82 个经过 `Byte.parseByte`，150 个经过构造期 `QuestInstance.setupProps`。分配采样也命中后缀字符串复制和构造期属性标签。

1. NBT 类型后缀直接在原键的字符范围内解析，保留有符号字节范围、正负号和十进制数字规则。无效后缀仍走原有的推断与冲突处理，列表仍按 JSON 成员顺序恢复。差分样本覆盖带符号、前导零、Unicode 数字和越界后缀。 [NbtJsonCodec.java](../src/main/java/com/github/postyizhan/betterquesting/core/storage/json/NbtJsonCodec.java) [NbtDiffFixtures.java](../src/test/java/com/github/postyizhan/betterquesting/core/storage/json/NbtDiffFixtures.java)
2. 存档加载在临时数据库内恢复新任务，略过随后会被属性读入第一步清除的构造期默认值。`readFromNBT` 仍复制属性并应用同一套缺省和规范化规则。重复 ID 仍重读同一实例，公开的合并和新建入口仍使用 `createNew`。临时库通过原有校验和迁移检查后发布。旧档测试同时覆盖整数 ID、双 long ID、稀疏属性及重复记录的前置任务行为。 [QuestDatabase.java](../src/main/java/com/github/postyizhan/betterquesting/questing/QuestDatabase.java) [QuestInstance.java](../src/main/java/com/github/postyizhan/betterquesting/questing/QuestInstance.java) [QuestDatabasePersistenceTest.java](../src/test/java/com/github/postyizhan/betterquesting/storage/QuestDatabasePersistenceTest.java)

每个版本运行五轮原基准，使用 `./gradlew --offline test --rerun --console=plain --tests '*QuestPerformanceBaselineTest'`。逐项取五个 JVM 报告值的中位数。阈值沿用 §12.179。 [QuestPerformanceBaselineTest.java](../src/test/java/com/github/postyizhan/betterquesting/client/gui/QuestPerformanceBaselineTest.java)

| 指标 | 优化前 | 仅后缀解析 | 再略过构造期默认值 | 阈值 |
|---|---:|---:|---:|---:|
| 加载及索引 | 105.154 ms | 99.693 ms | 95.673 ms | < 310 ms |
| 读盘、JSON 与 NBT | 39.853 ms | 54.687 ms | 38.468 ms | — |
| 定义恢复与发布 | 47.342 ms | 31.285 ms | 27.789 ms | — |
| 搜索与 tooltip 索引 | 14.255 ms | 16.142 ms | 17.680 ms | — |
| 500 节点布局与投影 | 2.183 ms | 2.177 ms | 2.134 ms | < 7 ms |
| 最慢搜索查询 | 0.223 ms | 0.243 ms | 0.232 ms | < 1 ms |
| 最慢 tooltip 查找 | 0.560 µs | 0.560 µs | 0.560 µs | < 2 µs |

原基准的短预热分段存在波动，加载总时长范围分别为 95.736–148.709 ms、83.548–113.857 ms、71.798–100.195 ms。补测复用 `QuestPerformanceFixture.load()` 的生产路径和阶段边界，JVM 堆固定为 512 MiB，预热 40 次后测 45 次取中位数。每种配置运行三个 JVM，再取逐项中位数。优化前与两项优化交替运行。分配字节由 `ThreadMXBean.getThreadAllocatedBytes` 在加载线程测得。 [QuestPerformanceFixture.java](../src/test/java/com/github/postyizhan/betterquesting/storage/QuestPerformanceFixture.java)

| 预热后的存储加载 | 优化前 | 仅后缀解析 | 两项优化 |
|---|---:|---:|---:|
| 读盘、JSON 与 NBT | 27.233 ms | 26.452 ms | 26.141 ms |
| 恢复与发布 | 19.667 ms | 18.021 ms | 13.624 ms |
| 存储加载总时长 | 47.307 ms | 44.534 ms | 40.302 ms |
| 加载线程分配 | 33.225 MB | 29.523 MB | 26.851 MB |

两次独立变异从两项优化的版本出发，各自重跑五轮原基准和三轮预热对照。各轮 XML 均为 **4 / 0 / 0 / 0**。短预热下两组整链中位数分别为 86.281 和 84.854 ms，均通过 310 ms 门槛。

| 单项变异 | 原基准对应分段 | 预热对应分段 | 预热存储总时长 | 加载线程分配 |
|---|---:|---:|---:|---:|
| 恢复 `Byte.parseByte(substring)` | 38.468 → 43.602 ms | 26.141 → 28.271 ms | 40.302 → 43.796 ms | 26.851 → 30.718 MB |
| 恢复构造期默认值 | 27.789 → 38.085 ms | 13.624 → 17.806 ms | 40.302 → 43.990 ms | 26.851 → 29.464 MB |

定向测试合计 **220 / 0 / 0 / 0**。原版本与优化版本分别读取再保存 2,299,993 字节的样本，四份内容逐字节相同，SHA-256 为 `cd0505a1df626b4c1bd906a3f2cf0d335b58d98461ebd0ae149a06728ebda57a`。源码在反转恢复后通过 SHA-256 核对。最终执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，463 份 JUnit XML 合计 **4783 / 0 / 0 / 0**，全量运行内的加载及索引为 101.671 ms。

GLM 5.4 通过已配置网关完成只读补审，报告未发现语义回归。复核了 `createNew` 的构造和插入行为。指定 Claude/Gemini 审核待补。两次 Claude 探针返回 `403 Insufficient account balance`，Antigravity Gemini 报未登录，网关的两个 Gemini 型号返回 `404 model_not_found`。

### 12.182 阶段 5 详情面板逐目标进度

详情复用画布的数据源选择。单人从共享任务库读取当前玩家在各目标实例上的进度。远程用登录快照显示任务线，详情从当前连接已应用的 `quest_sync` 数据读取定义与进度。客户端以任务 UUID 和存储中的目标索引跟踪已收到的进度。目标定义被替换时清除旧记录。选中任务在绘制时读取当前目标列表，内容变化时更新详情正文并保留滚动位置，任务搜索继续使用现有索引。 [DatabaseQuestLineSource.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/DatabaseQuestLineSource.java) [QuestSyncClientSession.java](../src/main/java/com/github/postyizhan/betterquesting/network/questsync/QuestSyncClientSession.java) [QuestDetailPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestDetailPanel.java)

已同步的未开始目标显示 `0/需求`，未知值显示 `—`。完成的消耗型目标在提交量达到要求时显示「已提交」，可选目标带「可选」标注。被任务完成逻辑自动标记的跳过目标保留其实际进度。多项全选目标按各项需求封顶后合计，任选一项时显示比例最高的一项。经验按配置的等级或点数显示。遭遇目标保留配置的数量，其余只存完成标志的目标显示 `0/1` 或 `1/1`。 [QuestObjective.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestObjective.java)

| 验证 | 断言 |
|---|---|
| 单人栅格与事件桥 | 「破坏方块」行在 y=137，`3/10` 从 x=355 绘制到 x=358，x=359 保留正文底色。写入后直接调用下一次绘制，`0/10 → 3/10 → 10/10`。完成勾的 7 个像素由 `FF1A1A1A` 变为 `FF779AC5`。事件桥实际写入的 3/5 也可从单人详情数据源读取。 |
| 远程回包 | 只收到定义时，存储索引 7 和 42 均显示右对齐的 `—`。只同步索引 7 后，该行显示 `0/10` 再变为 `3/10`，索引 42 继续显示 `—`。目标定义被替换后重新等待进度。进度回包前后复用同一份搜索定义缓存。 |
| 长内容和本地化 | 26 条目标可滚动到最后一条，长标签换行并避开数量列。底部目标从 `0/1` 刷到 `1/1` 时保留 y=165。中英文分别验证可选标注、未知符号和消耗型目标的完成文案。 |

单人事件桥、远程帧、双语栅格和逻辑用例分别记录在测试中。 [QuestEventBridgeTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/QuestEventBridgeTest.java) [QuestObjectiveProgressRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestObjectiveProgressRasterTest.java) [QuestObjectiveProgressTest.java](../src/test/java/com/github/postyizhan/betterquesting/client/gui/QuestObjectiveProgressTest.java)

变异对照组为 **10 / 0 / 0 / 0**。每轮使用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestObjectiveProgress*Test'`，核对源码与 JUnit XML 后恢复。三次恢复均通过 `cmp`，最终源码的 SHA-256 与反转前相同。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 未知值显示 `0` | **10 / 2 / 0 / 0** | 远程未同步用例与远程刷新用例分别在 `(358,137)` 和 `(358,147)` 找不到 `—`。 |
| 移除绘制时的进度刷新 | **10 / 6 / 0 / 0** | 单人和远程停在旧值，远程未同步行无法切到零，两种语言的提交进度及滚动后最后一行的进度也未更新。 |
| 移除完成勾绘制 | **10 / 1 / 0 / 0** | 单人完成用例在完成勾位置读到正文底色 `FF1A1A1A`，预期主题强调色 `FF779AC5`。 |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`。466 份 JUnit XML 合计 **4794 / 0 / 0 / 0**，包括 6 个新增栅格用例和 4 个新增逻辑用例。

图形客户端实机验收和指定异源审核待补。Claude 的两次 OK 探针均返回 `403 Insufficient account balance`。Antigravity Gemini 的 Carbon 与 Hydrogen 探针均返回 `403 PERMISSION_DENIED`。探针只发送了 OK 请求。

### 12.184 阶段 7 队伍面板成员完成进度

`party_sync` 的 `config.completedQuests` 统计至少有一名本队成员留有完成记录的任务，每项任务只计一次。成员条目序列化 UUID 和角色。单人队伍可使用该总数作为个人数，已同步的零也能确定每位成员均为零。多人队伍收到非零总数时，各人的完成数未知，显示「—」。`party_share_rewards` 表示奖励共享，标题的共享进度标记待快照提供队伍级进度共享状态。 [PartySyncSnapshot.java](../src/main/java/com/github/postyizhan/betterquesting/network/party/PartySyncSnapshot.java#L58) [PartyInstance.java](../src/main/java/com/github/postyizhan/betterquesting/questing/party/PartyInstance.java#L148)

接受快照时更新客户端队伍视图和每名成员最近一次确认的数值。下一次绘制检测到快照视图变化后读取新值。离线行显示「离线」和「上次 N」，缺少历史时显示「—」。成员或队伍移出快照视图时清理相应历史，断线时清空缓存。在线均值要求所有在线成员的当前值已知，零名在线成员时显示「—」。已知的零参与均值。用十进制定点计算保留一位小数，恰逢半位向上进位（`HALF_UP`，如 `0.25 → 0.3`）。 [PartySyncClientWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/PartySyncClientWiring.java#L196) [MitePartyScreen.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/MitePartyScreen.java#L148) [PartyPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/PartyPanel.java)

| 验证 | 断言 |
|---|---|
| 中英文栅格 | 380×240 下完成列标题在 `(166,77)`，在线的「12 完成」在 `(166,95)`，模拟离线的「上次 7」在 `(166,113)`，页脚在 `(16,181)`。检查文字、首尾字形像素和相邻底色。两种语言直接读取各自资源文件。窄面板在第二行放置角色、在线状态和操作按钮，保留完成数的最后一行像素。 |
| 快照与在线状态 | 从生产投影捕获的单人快照使下一次绘制从「—」更新为「12 完成」，多人非零快照保持个人值未知。先前已确认的零在成员离线、快照变为不确定后显示「上次 0」。成员移出后重新加入及断线重连均丢弃旧记录。 |
| 均值逻辑 | 四名在线成员合计 1 时，平均值为 `0.3`。离线历史不参与。空队伍、全员离线或有在线成员完成数未知时没有均值。两个 `Integer.MAX_VALUE` 的平均值为 `2147483647.0`。 |

定向对照使用 `./gradlew --offline test --rerun-tasks --console=plain`，过滤 `*PartyPanelRasterTest`、`*PartyPanelProgressTest` 和 `*PartySyncClientWiringTest`，对照组 **26 / 0 / 0 / 0**。每项单独反转，核对源码与 JUnit XML 后恢复。三次恢复均通过 `cmp` 和 SHA-256 校验。

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| 未知值显示 `0 completed` | **26 / 4 / 0 / 0** | 四个栅格用例在 `(166,95)` 或 `(166,113)` 期望「—」，实际出现 `0 completed`。 |
| 移除零在线人数保护 | **26 / 2 / 0 / 0** | 空队伍和全员离线用例均抛出 `ArithmeticException: / by zero`。 |
| 将 `HALF_UP` 改为 `HALF_EVEN` | **26 / 1 / 0 / 0** | 半位用例期望 `0.3`，实际为 `0.2`。 |

恢复后执行离线全量重跑，468 份 JUnit XML 合计 **4814 / 0 / 0 / 0**，新增 7 个栅格用例和 5 个逻辑用例。 [PartyPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/PartyPanelRasterTest.java) [PartyPanelProgressTest.java](../src/test/java/com/github/postyizhan/betterquesting/client/gui/PartyPanelProgressTest.java)

图形客户端实机验收和异源审核待补。Claude 两次 OK 探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`。

### 12.185 队伍同步返回每名成员的个人完成数

`betterquesting:party_sync` 的成员快照在 `data[].config` 增加可选的 NBT compound `memberCompletedQuests`。键为成员 UUID 的标准字符串，值为非负的 NBT int，无完成记录的成员明确回 `0`。现有 `completedQuests` 为队伍去重总数，`properties.betterquesting.party_share_rewards` 继续表示奖励共享。旧客户端沿用相同的信封并忽略新键。邀请预览只包含名称和到期时间，进度库不可用时省略两种完成摘要。若扩展后的回包超过既有上限，编码在同一限制下去掉个人摘要重试，复用已计算的队伍总数。基础快照仍超界时沿用 `TOO_LARGE`。 [PartySyncSnapshot.java](../src/main/java/com/github/postyizhan/betterquesting/network/party/PartySyncSnapshot.java#L58) [PartySyncTransportPackets.java](../src/main/java/com/github/postyizhan/betterquesting/network/party/PartySyncTransportPackets.java#L61)

一次快照遍历任务库一次，对每个任务和队伍成员组合调用一次 `getCompletionInfo(uuid)`。每个存在的 UUID 记录计入对应个人数。每个至少有一条成员记录的任务给队伍总数加一。共享进度已写入该 UUID 的完成记录计入该成员。全局任务也要求该成员具有实际记录。在线行显示当前个人数，离线行显示最近确认值。多人旧回包只有正数总计时，未知的个人数保留「—」，页脚显示队伍总数。单人队伍可用总数作为个人值，零总数可确认各成员均为零。 [PartySyncClientWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/PartySyncClientWiring.java#L197) [PartyPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/PartyPanel.java#L155)

定向对照的五个测试类汇总 **43 / 0 / 0 / 0**。栅格测试覆盖新旧回包、有无共享完成记录和奖励共享开关的四种组合，以及离线历史和中英文标签。10 人 × 2,000 项任务的快照断言 1 次任务库遍历、2,000 次任务访问、20,000 次完成记录查找。预热 16 次后取 11 次的中位数，定向测试为 **1.008 ms**，全量测试为 **0.916 ms**，断言中位数在 100 ms 以内。计时范围为快照构造。 [PartySyncSnapshotTest.java](../src/test/java/com/github/postyizhan/betterquesting/network/party/PartySyncSnapshotTest.java#L147) [PartyPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/PartyPanelRasterTest.java#L123)

每项变异用 `./gradlew --offline test --rerun-tasks --console=plain` 定向运行两个用例。核对 JUnit XML 与变异源码后恢复，两次均通过 `cmp` 和 SHA-256 校验。

| 临时变异 | XML 四元组 | 唯一失败及通过的对照 |
|---|---|---|
| 保留队伍总数，省略 `memberCompletedQuests` | **2 / 1 / 0 / 0** | `wireReplyCarriesPerUuidCountsAndTheLegacyFields` 期望 compound 类型 10，收到缺失值 0。旧格式的「—」栅格用例通过。 |
| 每名成员各扫一次任务库，保持原统计结果 | **2 / 1 / 0 / 0** | `tenMemberSnapshotScansQuestDatabaseOnce` 期望 1 次扫描，实际 10 次。线协议数值用例通过。 |

恢复后执行 `./gradlew --offline clean test --rerun-tasks --console=plain`，468 份 JUnit XML 合计 **4823 / 0 / 0 / 0**，新增 9 个用例。

GLM 5.4 只读补审未发现阻断项。指定异源审核待补。Claude 两次 OK 探针返回 `403 Insufficient account balance`，Antigravity Gemini 返回 `403 PERMISSION_DENIED`，已配置的两个 Gemini 网关型号返回 `404 model_not_found`。真实图形客户端和混合版本联机待实测。独立的队伍级进度共享开关待接入，当前 UI 测试使用服务端共享进度写入的记录。

### 12.186 Mac 专服任务书自动化取证

在载体上把当前工作树同步到 Mac 的专用目录。

```sh
bash "$HOME/.hermes/scripts/bq-mac.sh" sync "$PWD"
```

本次载体的默认 SSH 配置报 `Bad owner or permissions`。同步时在该命令的 `PATH` 中临时放入调用 `/usr/bin/ssh -F /dev/null "$@"` 的转发脚本，认证和连接参数仍由 Mac 封装传入。

在 Mac 的终端或 SSH 会话运行以下命令。脚本用临时 LaunchAgent 在已登录的 Aqua 会话中运行，专服用 arm64 JDK 17，客户端用 x86_64 JDK 17 和 Rosetta。每次运行创建独立目录和回环专服，等待固定任务库加载后启动两个客户端。 [run.sh](../src/guiEvidence/run.sh)

```sh
cd "$HOME/code/bqcodex"
bash src/guiEvidence/run.sh
```

专服从存档加载三个有依赖关系的任务。两个客户端分别以 `BqEvidence1` 和 `BqEvidence2` 登录，等任务和章节快照发布，再调用 ManyLib 的 B 键分发。测试模组在绘制后用游戏的 `ScreenShotHelper` 保存 PNG，并记录界面类名、画布命令数、任务线名称和节点数。脚本核对日志与帧元数据中的节点数。第二个客户端截完正常帧后，在接下来的两帧分别跳过节点绘制和标题文字绘制。 [QuestDatabase.json](../src/guiEvidence/QuestDatabase.json) [GuiEvidence.java](../src/guiEvidence/java/com/github/postyizhan/betterquesting/evidence/GuiEvidence.java)

归档 PNG 位于 `run/screenshots/quest-book-<批次>-<用例>.png`。`run/gui-evidence/<批次>/` 下保留专服日志、两个客户端日志、帧元数据和像素结果。验证器用 JDK ImageIO 读取 PNG，在标题左侧检查深灰背景和白色文字像素，在任务图区域检查深色背景和默认主题节点色。两张正常帧必须通过两项断言，两张变异帧必须分别只失败预期的一项。 [Verify.java](../src/guiEvidence/Verify.java)

批次 `20261207T021517Z-59073` 在 MacBook 的 Aqua 会话用时 **143 秒**并返回 0。本批次的回环端口和 LaunchAgent 已释放。MITE R196 专服启动日志为 `Done (5.910s)`，随后记录 `Loaded BetterQuesting QuestDatabase.json`。两次独立登录都获得 `Field Guide` 的 **3 个节点、5 条任务图画布命令**。

```text
[bq-evidence] world=remote questSync=published chapterSync=published pressB=true screen=com.github.postyizhan.betterquesting.platform.fml.client.MiteCanvasScreen
[bq-evidence] frame case=first screen=com.github.postyizhan.betterquesting.platform.fml.client.MiteCanvasScreen commands=5 nodes=3 line="Field Guide"
[bq-evidence] frame case=second screen=com.github.postyizhan.betterquesting.platform.fml.client.MiteCanvasScreen commands=5 nodes=3 line="Field Guide"
[bq-evidence] repeat=PASS firstNodes=3 secondNodes=3
```

四张 PNG 均为 **854×480**，已回传并核对 SHA-256。像素坐标按 `x,y,width,height` 记录，标题区域为 `74,74,200,32`，任务图区域为 `74,206,348,200`。

| `run/screenshots/quest-book-20261207T021517Z-59073-` 文件后缀 | 标题文字像素 | 节点色像素 | 验证器退出码 |
|---|---:|---:|---:|
| `first.png` | 202，通过 | 3456，通过 | 0 |
| `second.png` | 202，通过 | 3456，通过 | 0 |
| `no-nodes.png`，跳过任务图绘制 | 202，通过 | 0，失败 | 12 |
| `no-title.png`，跳过标题文字绘制 | 0，失败 | 3456，通过 | 11 |

正常帧标题背景为 6198/6400 像素，任务图背景为 66016/69600 像素。隐藏标题后，标题背景占满 6400 像素。隐藏任务图后，任务图背景占满 69600 像素。两张变异帧的日志依旧记录 3 个节点和 5 条画布命令。

默认构建的 JAR 中未发现取证类或资源。载体执行 `./gradlew --offline test --rerun-tasks --console=plain`，468 份 JUnit XML 合计 **4823 / 0 / 0 / 0**。原生鼠标与物理键盘事件未验证。指定异源审核待补，Claude 返回 `403 Insufficient account balance`，Gemini CLI 返回 `403 PERMISSION_DENIED`，备用 Gemini 网关型号未找到。

### 12.187 队伍同步移除旧回包

`party_sync` 成员快照固定写入 `data[].config.memberCompletedQuests`。键为成员 UUID，值为非负 NBT int，零进度明确写 `0`。解码发现缺字段、类型错误、遗漏成员或负值时拒绝整包，记录一次 WARN，客户端保留最近接受的快照。请求需要成员快照且进度库不可用时，回复 `UNAVAILABLE`。 [PartySyncSnapshot.java](../src/main/java/com/github/postyizhan/betterquesting/network/party/PartySyncSnapshot.java#L38) [PartySyncPayloadCodec.java](../src/main/java/com/github/postyizhan/betterquesting/network/party/PartySyncPayloadCodec.java#L139)

| `bea01b9` 中的位置 | 原有分支及移除原因 |
|---|---|
| `PartySyncSnapshot.java:62`、`PartySyncPayloadCodec.java:128` | 发送端可省略个人计数字段，接收端把 `config` 透传给客户端。单一协议实现可直接要求完整的成员计数。 |
| `PartySyncTransportPackets.java:65`、`:74` | 超限后去掉成员计数重试旧格式。超限现在记录一次 WARN 并回复空的 `TOO_LARGE` 结果。 |
| `PartySyncClientWiring.java:214`、`:226` | 缺个人数时由单人或零总数推断，其余显示「—」，另用缓存为不完整快照补离线历史。完整快照直接提供最新确认的个人数。 |

队伍面板页脚仍以 `completedQuests` 显示按任务去重的队伍总数。离线行用最近接受的个人数显示「上次 N」。邀请预览只公开队伍名和到期时间。请求省略 `partyIDs` 表示全量，显式空数组表示空选择。 [PartyPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/PartyPanel.java#L157) [PartySyncSnapshot.java](../src/main/java/com/github/postyizhan/betterquesting/network/party/PartySyncSnapshot.java#L43) [PartySyncRequestCodec.java](../src/main/java/com/github/postyizhan/betterquesting/network/party/PartySyncRequestCodec.java#L84)

存档损坏后经校验恢复 `.bak`，配置损坏记录 WARN 并使用默认值。`PartyInstance` 的旧 `name` 读取分支仍服务于存档加载。上游 `QuestProgress.json` 继续经导入器验证和迁移。 [JsonDocumentStore.java](../src/main/java/com/github/postyizhan/betterquesting/core/storage/json/JsonDocumentStore.java#L136) [QuestThemePreferences.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/QuestThemePreferences.java#L73) [PartyManagerPersistence.java](../src/main/java/com/github/postyizhan/betterquesting/storage/PartyManagerPersistence.java#L42) [PartyInstance.java](../src/main/java/com/github/postyizhan/betterquesting/questing/party/PartyInstance.java#L162) [LegacyQuestProgressImporter.java](../src/main/java/com/github/postyizhan/betterquesting/storage/LegacyQuestProgressImporter.java#L54)

协议搜索另定位到 `quest_sync` 缺少 `viewerCompleted` 时从已接收进度计算完成状态，登录章节图标受能力协商与传输预算控制，`quest_edit` 的旧式仅改名分支仍有界面调用。 [QuestSyncClientSession.java](../src/main/java/com/github/postyizhan/betterquesting/network/questsync/QuestSyncClientSession.java#L205) [LoginSyncServerWiring.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/LoginSyncServerWiring.java#L391) [LoginChapterSnapshotCodec.java](../src/main/java/com/github/postyizhan/betterquesting/network/sync/LoginChapterSnapshotCodec.java#L90) [QuestLineManagement.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestLineManagement.java#L230)

删除两条只针对旧格式的栅格用例。将超限重试用例改成断言 `TOO_LARGE` 与一条 WARN。新增一条缺字段编码拒绝用例，将畸形回包栅格用例扩为五种输入，验证拒绝后保留上次有效快照。单人完成数刷新、离线和重连用例改用完整快照。 [PartySyncTest.java](../src/test/java/com/github/postyizhan/betterquesting/network/party/PartySyncTest.java#L507) [PartySyncServerWiringTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/PartySyncServerWiringTest.java#L153) [PartyPanelRasterTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/client/PartyPanelRasterTest.java#L166)

`./gradlew --offline test --tests '*PartySync*' --tests '*PartyPanel*'` 的对照组为 **102 / 0 / 0 / 0**。两次反转都核对 JUnit XML 与源码，恢复后用 `cmp` 验证。

| 临时反转 | XML 四元组 | 失败用例 |
|---|---|---|
| 移除编解码的个人计数校验 | **102 / 6 / 0 / 0** | 编码缺字段拒绝用例与五个畸形回包栅格用例。 |
| 恢复超限时删除计数再编码 | **102 / 1 / 0 / 0** | 超限用例未收到预期的 `TOO_LARGE` 回包。 |

恢复后执行 `./gradlew --offline clean` 和 `./gradlew --offline test`，468 份 JUnit XML 合计 **4826 / 0 / 0 / 0**，净增 3 个用例。

Claude 的两次 OK 探针均返回 `403 Insufficient account balance`，Gemini 的 Neon 和 Carbon 探针返回 `403 PERMISSION_DENIED`。指定的异源审核待补。

### 12.188 Mac 真机点节点与领奖

通过 `bq-mac.sh` 同步到 Mac 的独立工作目录。使用 §12.186 的临时 SSH 配置转发，远端命令显式交给 Bash 执行。在 Mac 运行 `bash src/guiEvidence/run.sh --click`，由临时 LaunchAgent 在 Aqua 会话启动回环专服和一个客户端。取证存档预置 `BqEvidenceClick` 对任务 `00000000-0000-0000-0000-000000000065` 的完成记录与 1 点经验奖励。客户端等任务与章节同步后用 ManyLib 分发 B 键，再由正常游戏循环取出注入的鼠标按下、释放记录。 [run.sh](../src/guiEvidence/run.sh) [QuestProgress.json](../src/guiEvidence/QuestProgress.json) [platform-probes.md](platform-probes.md#mac-gui-鼠标事件注入)

批次 `20261207T025247Z-61251` 在 MacBook 用时 **109 秒**。专服为 MITE R196，记录 `Done (6.018s)`，加载 1 名显式 UUID 玩家的进度。客户端使用 x86_64 JDK 17 和 LWJGL `2.9.1`。正常点击节点 `(43,115)` 后，详情标题显示 `Find the trail`，服务端状态查询返回可领。正常点击 `(223,196)` 后，客户端发出 1 次领取请求并收到 1 次 `CLAIMED` 回包，专服记录同一任务唯一一次 `processed claim ... status=CLAIMED`。批次退出码为 0，回环端口与 LaunchAgent 已释放。 [真机日志](evidence/gui-click-2026-12-07/runtime.txt)

下面是 **854×480**、GUI 缩放 2 的帧。详情标题采样区为 `446,206,294,20`，领取按钮为 `446,378,212,28`，均按 `x,y,width,height` 记录。变异时保留输入队列中的坐标，在 `MiteCanvasScreen` 按下、释放入口把 X 减去 1 个 GUI 像素。验证器在 Mac 与载体得到相同结果。

| 帧 | 详情标题白色像素 | 已领取按钮色像素 | 实际请求 / 回包 | 验证器退出码 |
|---|---:|---:|---:|---:|
| [点节点前](evidence/gui-click-2026-12-07/click-before.png) | 0 | 0 | 0 / 0 | 0 |
| [节点 X 从 43 变为 42](evidence/gui-click-2026-12-07/node-offset.png) | 0，详情断言失败 | 0 | 0 / 0 | 14 |
| [打开详情](evidence/gui-click-2026-12-07/detail.png) | 219 | 0 | 0 / 0 | 0 |
| [领取 X 从 223 变为 222](evidence/gui-click-2026-12-07/claim-offset.png) | 219 | 0，领取断言失败 | 0 / 0 | 15 |
| [领取完成](evidence/gui-click-2026-12-07/claimed.png) | 219 | 5642 | 1 / 1 | 0 |

五张截图都通过 `Field Guide` 标题和节点色断言。Mac 原始归档回传后核对 SHA-256，截图、帧元数据和提取日志另有逐文件校验值。 [SHA256SUMS](evidence/gui-click-2026-12-07/SHA256SUMS) [Verify.java](../src/guiEvidence/Verify.java)

默认入口 `bash src/guiEvidence/run.sh` 也在 Mac 复跑通过。批次 `20261207T025545Z-61973` 用时 146 秒，两张正常帧与两张原有变异帧的退出码依次为 `0 / 0 / 12 / 11`。

载体全量离线重跑的最终四元组为 **4826 / 0 / 0 / 0**（468 份 XML）。默认 JAR 的条目检查排除了取证类和 fixture。macOS 原生采集和物理鼠标事件未验证。Claude 两次烟测返回 `403 Insufficient account balance`，Gemini 的 Antigravity 通路返回 `403 PERMISSION_DENIED`，异源审核待补。

### 12.191 任务目标和奖励保存

`quest_edit` 替换表里的 `index` 是从零起的连续新索引，`sourceIndex` 指向检视快照对应的旧存储索引，可引用稀疏旧表。新增条目写 `-1`，收到缺少 `sourceIndex` 的条目也按新增处理。目标和奖励各限 256 条。服务端检查列表、复合条目、已知类型、索引完整性以及旧索引与类型的对应关系。导入的 opaque placeholder 可以原样保留或删除。 [QuestEditEntry.java](../src/main/java/com/github/postyizhan/betterquesting/questing/edit/QuestEditEntry.java) [QuestEditValidation.java](../src/main/java/com/github/postyizhan/betterquesting/questing/edit/QuestEditValidation.java)

检视和保存回执包含同版本的目标、奖励定义。客户端用检视回执建立条目草稿，用保存回执刷新详情，再通过现有 `quest_sync` 更新进度。丢弃草稿和撤销重做仍作用于本地草稿。 [QuestEditReply.java](../src/main/java/com/github/postyizhan/betterquesting/network/quest/QuestEditReply.java) [QuestDetailPanel.java](../src/main/java/com/github/postyizhan/betterquesting/client/gui/QuestDetailPanel.java)

事务在临时表内保留原条目对象，只对新增条目调用工厂。整批通过校验后对原对象应用修改过的定义。读定义中途或写盘失败时恢复已修改的字段与原有任务库。重排或删除目标的进度拥有者进入正常存盘队列。端到端测试插入一条同类型目标后，旧目标的计数 `3` 从索引 `0` 移到 `1`，新增目标计数为 `0`。删除后旧目标回到索引 `0`，被删目标的计数未转移到它。两个阶段均经正常存盘和新库重载验证。`sourceIndex` 只随编辑请求传输，存档结构沿用原格式。 [QuestEditTransaction.java](../src/main/java/com/github/postyizhan/betterquesting/questing/edit/QuestEditTransaction.java) [QuestEditServerWiringTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/QuestEditServerWiringTest.java) [QuestEditTransactionTest.java](../src/test/java/com/github/postyizhan/betterquesting/questing/edit/QuestEditTransactionTest.java)

服务端有 19 个拒绝参数用例，分别覆盖表和条目形状、类型 ID、目的索引、旧索引、占位条目和表长。每个用例均核对 `INVALID_FIELD`、原对象、进度、版本和原存档字节。另用真实保存请求核对目标及奖励表均可接受 256 条。 [QuestEditServerWiringTest.java](../src/test/java/com/github/postyizhan/betterquesting/platform/fml/QuestEditServerWiringTest.java#L669)

三次反转均通过离线定向测试核对 XML，恢复后用 `cmp` 比对源码原件。

| 临时反转 | XML 四元组 | 失败断言 |
|---|---|---|
| 拒绝新增、移位和字段变更 | 2 / 2 / 0 / 0 | 插入和字段修改都收到 `FAILED`。 |
| 对移位的保留条目调用工厂 | 2 / 1 / 0 / 0 | 插入后的原目标计数变为 `0`，期望 `3`。 |
| 失败时跳过原对象的定义恢复 | 3 / 2 / 0 / 0 | 读定义失败和写盘失败后，原对象的目标数量仍为 `8`，期望 `5`。 |

任务定义与各玩家进度文件各自落盘并轮转备份。强制退出或从备份恢复时，可能读到与新任务表不同步的旧索引。提交站按区块中的任务索引查找目标，条目搬移后，旧绑定可能需要重新设置。跨文件恢复和已保存的提交站绑定迁移分别需要独立的存储变更。 [QuestDatabasePersistence.java](../src/main/java/com/github/postyizhan/betterquesting/storage/QuestDatabasePersistence.java) [QuestProgressLifecycle.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/QuestProgressLifecycle.java) [TileSubmitStation.java](../src/main/java/com/github/postyizhan/betterquesting/platform/fml/TileSubmitStation.java)

异源审核待补。两次 Claude 探针均返回 `403 Insufficient account balance`，Antigravity Gemini 报告账户服务已停用。两条通路仅收到 OK 探针。

## 13. 阶段 10 可选兼容模块

### 13.1 任务书物品与命令方块探针

任务书的同步注册名为 `betterquesting:quest_book`。启动时，RIC 的合成注册事件从 FML 分配数值 ID，在 RIC 同步表登记物品，再加上一书一纸的无序配方。物品位于杂项创造标签，使用上游 16×16 贴图和本片加入的中英文名称。默认启用，用 `-Dbq.compat.questBook=false` 可关闭物品与配方。平台签名、调用顺序及命令方块的探针见 [platform-probes.md](platform-probes.md#阶段-10-第一片任务书物品配方与命令方块)。

右键回调与 B 键共用 `QuestListScreenOpener.openQuestList()`，由客户端入口安装。没有回调或可打开的界面时，客户端右键返回 `false`。专服接受物品使用并保留手中栈。CB4BQ 到此为止只有平台字节码和上游源码证据。

Linux aarch64、Java 17 上的隔离专服使用 MITE、FishModLoader 3.4.2、RustedIronCore 1.5.0 和 ManyLib 2.3.1。探针用真实的 `RegistryHelper.getItem` 和 `CraftingManager.findMatchingRecipe` 核对注册与合成，确认交换配方槽位可匹配，缺纸拒绝，并调用真实物品右键钩子验证服务端接受。开关关闭后仍加载任务库，按名查不到物品，合成表也没有该产物。两次专服均执行 `stop`。

```text
[quest-book-probe] betterquesting:quest_book raw=4256 shapeless=1 swap=ok server-use=ok
[quest-book-probe] disabled: ID absent, no recipe
```

定向对照组为 **5 / 0 / 0 / 0**。三次变异均用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestBookCompatTest'`，分别核对源码差异、JUnit XML 和恢复后的 `cmp` 结果。

| 临时变异 | XML 四元组 | 唯一失败 |
|---|---|---|
| 跳过同步注册表写入 | 5 / 1 / 0 / 0 | `registeredBookResolvesByIdAndItsIconIsPackaged` 按名查询得到 `null`。 |
| 客户端重复调用打开回调 | 5 / 1 / 0 / 0 | `clientRightClickInvokesTheOpenerOnce` 实收 2 次，期望 1 次。 |
| 把纸换成木棍 | 5 / 1 / 0 / 0 | `shapelessRecipeUsesOneBookAndOnePaperAndProducesOneQuestBook` 在索引 1 实得木棍，期望纸。 |

恢复后运行 `./gradlew --offline clean test --rerun-tasks --console=plain`，447 份 JUnit XML 汇总 **4430 / 0 / 0 / 0**。干净副本的 446 份 XML 为 **4425 / 0 / 0 / 0**。

图形客户端实机点击和贴图渲染待验，定向测试覆盖了图标路径、PNG 解码和无 GUI 时的回调行为。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity 的 Gemini 返回 `403 PERMISSION_DENIED`，已配置网关的两个 Gemini 模型返回 `404 model_not_found`。烟测仅发送了 OK 请求，指定异源审核待补。

### 13.2 命令方块的任务进度

`/bq_cb` 由 RIC 的命令注册事件安装。默认启用，可用 `-Dbq.compat.commandBlock=false` 关闭入口。原生 `enable-command-block=true` 控制红石执行。发令时校验来源为当前世界原位的命令方块，或在线且经服务端确认的 OP。日志记录方块所在维度、坐标、操作和结果。目标参数使用在线用户名和完整的任务 UUID。 [platform-probes.md](platform-probes.md#阶段-10-第二片命令分发与来源校验)

| 语法 | 行为 |
|---|---|
| `/bq_cb progress add <玩家> <任务 UUID> <值>` | 将值加到该玩家的任务级计数。传入值和累加结果均须位于 0–100。 |
| `/bq_cb progress set <玩家> <任务 UUID> <值>` | 将未完成任务的计数设为 0–100，设为 0 即清除部分进度。重复设置相同值返回 `UNCHANGED`。 |
| `/bq_cb complete <玩家> <任务 UUID>` | 写入正式完成记录。计数达到 100 时也走此路径，后续任务按既有前置条件解锁。该玩家已有完成记录时返回 `UNCHANGED`。 |

`APPLIED` 表示玩家文件已提交，`UNCHANGED` 表示无须写入。迁移清单在玩家文件替换后刷新失败时返回 `SAVE_PENDING`，由世界保存重试。其他错误为 `NO_PERMISSION`、`WRONG_USAGE`、`INVALID_QUEST_ID`、`INVALID_VALUE`、`PLAYER_OFFLINE`、`QUEST_NOT_FOUND`、`UNAVAILABLE` 和 `SAVE_FAILED`。原生命令分发器直接拒绝的请求收到 `commands.generic.permission`。

命令在拥有世界的服务端线程上通过 `QuestProgressLifecycle` 提交，玩家文件替换之前的异常恢复该玩家的内存进度。每次有效变更提交一次，提交后由事件桥发送 `quest_sync`，全局完成走既有全局广播。部分进度保存在归属于该玩家的 `commandProgress` 整数项中，使用 `miteTaskProgressFormat:8` 版本 `2`。读取校验路径 UUID、值域和任务存在性。旧完成档和版本 `1` 的本地任务进度档继续可读。同步快照携带观看者的进度，0 用于清除客户端此前合并的部分进度。

变异对照组为 **11 / 0 / 0 / 0**。三轮均用 `./gradlew --offline test --rerun-tasks --console=plain --tests '*CommandBlockProgressCommandTest'`，核对 JUnit XML 和变异源码后逐字节恢复。

| 临时变异 | 四元组 | 唯一失败 |
|---|---|---|
| 任意原生命令方块 TileEntity 均可作来源 | 11 / 1 / 0 / 0 | `senderNameAndNativePermissionLevelCannotImpersonateAPlacedCommandBlock`，游离 TileEntity 被接受。 |
| `set` 按 `add` 累加 | 11 / 1 / 0 / 0 | `repeatedSetWritesOnceAndZeroClearsTheViewerSnapshot`，第二次返回 `APPLIED`，期望 `UNCHANGED`。 |
| 玩家文件写入失败时保留变更后的内存 | 11 / 1 / 0 / 0 | `failedCompletionRestoresPartialProgressAndExistingOptionalTaskState`，可选任务仍为已完成。 |

Darwin arm64 专服通过 `~/.hermes/scripts/bq-mac.sh server` 启动。SSH 包装选择独立目录和日志，启动使用离线缓存。临时夹具通过原生服务端登录流程注册取证玩家，放置实际命令方块并添加、移除、再次添加相邻红石块。生产命令经原生计划 tick 执行，夹具在世界自动保存前重读规范玩家文件并验证解锁和比较器信号。原生分发也拒绝了普通玩家和具有世界引用的游离 TileEntity。取证专服验证后停止。

```text
[14:28:52] [Server thread/INFO] (STDOUT) Done (6.111s)! For help, type "help" or "?"
[14:28:56] [Server thread/INFO] (betterquesting) bq_cb source=command_block dimension=0 x=6 y=80 z=4 Request[action=ADD, player=BqCbProbe, quest=c1e00000-0000-0000-0000-000000000001, value=50] APPLIED Progress saved progress=100
[14:28:56] [Server thread/INFO] (STDOUT) [bq-cb-runtime] PASS native redstone 0 -> 50 -> 100, persisted=true nextUnlocked=true
```

图形客户端观察任务同步待验。目标 MITE 版本的原生 OP 查询始终返回 false，当前专服可用入口为原生命令方块。指定异源审核待补。Claude 两次烟测返回 `403 Insufficient account balance`，Antigravity 的 Gemini 返回 `403 PERMISSION_DENIED`，已配置网关的 Gemini Carbon 和 Hydrogen Sonar 均返回 `404 model_not_found`。烟测输入为 OK 探针。

### 13.3 任务书配方变体配置

从 jar 根部提取 `betterquesting-recipes.example.json`，保存为 `config/betterquesting-recipes.json`，重启客户端或专服以应用磁盘改动。示例中的 `_comments` 是合法 JSON 字段，加载时忽略。 [betterquesting-recipes.example.json](../src/main/resources/betterquesting-recipes.example.json)

| 配置文件或模式 | 注册结果 | WARN |
|---|---|---|
| 文件缺失或 `questBookRecipe` 为 `enabled` | 一书一纸，无序合成一本任务书 | 无 |
| `questBookRecipe` 为 `disabled` | 跳过任务书配方，任务书照常登记 | 无 |
| `questBookRecipe` 为 `custom`，材料有效 | 按 `ingredients` 和 `ordered` 注册一本任务书的配方 | 无 |
| 文件读取失败、JSON 损坏、模式缺失或非法、自定义字段非法或材料 ID 无法解析 | 整份回退到默认无序配方 | 每次失败的读取记录一条 |

`ordered` 可省略，默认为 `false`。`ingredients` 是非空的 `{ "id": "minecraft:paper", "count": 2 }` 条目数组。ID 使用 RIC 名称或既有 MITE 兼容查找，支持字符串形式的数值 ID。`count` 必须是正整数，每份占一个格子，总数须在 1–9。`ordered: true` 按材料和数量从左到右逐行填入，每行最多三格，末行右侧留空。MITE 的原生有序匹配也接受横向镜像。`enabled` 和 `disabled` 只使用模式值。 [QuestBookRecipeConfig.java](../src/main/java/com/github/postyizhan/betterquesting/compat/questbook/QuestBookRecipeConfig.java)

同一次启动注册事件内，重复应用相同配置复用待注册项，配置变化时替换或清除本模块的待注册项。已落入合成表的任务书配方按产物 ID 去重。Loom 重映射中间 jar 的 `javap -p -c -s` 核对了 `CraftingManager.addRecipe` 的 `String[]` 图案入口、`getRecipeList()` 的列表来源及 `ShapedRecipes.matches` 的镜像分支。RIC 的 `CraftingManagerMixin.postRecipes` 在发布事件后消费待注册项。MITE 的 `RecipeHelper.addRecipe` 同时写入产物的 `Item.recipes`，配置文件由启动注册事件读取。 [QuestBookCompat.java](../src/main/java/com/github/postyizhan/betterquesting/compat/questbook/QuestBookCompat.java)

在 Linux aarch64、Java 17 上用 FML 3.4.2、RIC 1.5.0 和 ManyLib 2.3.1 启动六个隔离专服。探针查阅 `CraftingManager.getRecipeList()` 和任务书的 `Item.recipes` 后，用 `findMatchingRecipe` 合成产物。默认一书一纸可交换位置，禁用场景仍能按 ID 取到任务书且两个配方索引均为空。自定义无序需要两张纸，有序需要三张纸并拒绝错误布局，原生镜像也能合成。截断 JSON 与无法解析的材料 ID 均有 WARN，两个进程均合成了默认任务书。六次探针结束后正常停服。

变异前定向测试为 **26 / 0 / 0 / 0**。每次运行 `./gradlew --offline test --rerun-tasks --console=plain --tests '*QuestBookCompatTest'`，核对失败 XML 和变异源码，再使用 `cmp` 验证源码已恢复。 [QuestBookCompatTest.java](../src/test/java/com/github/postyizhan/betterquesting/compat/questbook/QuestBookCompatTest.java)

| 临时变异 | XML 四元组 | 失败断言 |
|---|---|---|
| `disabled` 仍注册默认配方 | 26 / 2 / 0 / 0 | 禁用启动后仍排入任务书配方，重读禁用配置也保留了旧待注册项。 |
| 配置校验失败后禁用配方 | 26 / 15 / 0 / 0 | 7 个损坏配置、6 个非法数量、1 个超出合成格上限、1 个未知 ID 用例的默认配方计数均为 0，期望 1。 |
| 按有序标志复用待注册项，跳过材料比较 | 26 / 1 / 0 / 0 | 无序配方的数量由 2 改为 3 后，`customChangeReplacesTheQueuedRecipeAndReapplyingDoesNotDuplicateIt` 仍收到 2 个材料格。 |

恢复后运行 `./gradlew --offline clean test --rerun-tasks --console=plain jar`。461 份 JUnit XML 汇总 **4753 / 0 / 0 / 0**，其中任务书用例 **26 / 0 / 0 / 0**。从 `BetterQuesting-MITE-1.0.0.jar` 根部读出的 `betterquesting-recipes.example.json` 与源码资源逐字节一致。

图形客户端实机冒烟和指定异源审核待补。Claude 两次 OK 探针返回 `403 Insufficient account balance`，Antigravity Gemini 的 OK 探针返回 `403 PERMISSION_DENIED`。探针仅发送 OK 请求。
