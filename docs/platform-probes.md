# 阶段 0 平台能力探针

本文只记录当前工作树已由真实 JAR、发布源码或字节码确认的事实。构建成功不等同于客户端或专用服务器 smoke test 成功。

## 证据基线

- 映射后游戏 JAR：`.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-676ab05589/...jar`。
- RustedIronCore 1.5.0 发布源码 JAR：Gradle cache 中的 `RustedIronCore-1.5.0-sources.jar`。
- ManyLib 2.3.1 发布 JAR/源码 JAR：Gradle cache 中的 `ManyLib-2.3.1.jar` 与 `ManyLib-2.3.1-sources.jar`。
- ManyLib Maven 坐标 `com.github.MinecraftIsTooEasy:ManyLib:2.3.1` 可由当前 `ModdedMITE` 仓库解析；发布元数据中的真实 mod id 是 `many-lib`。

## 依赖运行时可用性

### Gson 只能使用 2.2.2 API 面

MC 1.6.4 的运行时 classpath 只有 Gson **2.2.2**。mapped 游戏 JAR 中 `com.google.gson.JsonObject.members` 的字段类型是 `com.google.gson.internal.StringMap`，到 **2.2.4** 时该类已完全消失，`JsonObject.members` 改用 `LinkedTreeMap`（已由 javap 在本机 gson-2.2.2.jar 与 gson-2.2.4.jar 上核对；2.2.3 未在本机留存，故切换的确切版本只能界定在 2.2.2 之后、2.2.4 之前）。launcher libraries 也明确声明 `com.google.code.gson:gson:2.2.2`，两条证据相互吻合。因此 `build.gradle` 显式固定 2.2.2，让编译期 API 与运行期一致，不得升级。

Gson 2.2.2 不提供以下 API（已逐条用 javap 在游戏 jar 内嵌的 Gson 上核实）：

- `JsonObject.keySet()`、`JsonObject.size()`、`JsonObject.deepCopy()`；
- `JsonArray.isEmpty()`、`JsonArray.remove(int)`、`JsonArray.set(int, JsonElement)`、`JsonArray.contains(JsonElement)`、`JsonArray.deepCopy()`；
- `JsonArray.add(String/Number/Boolean)` 等便捷重载（只有 `add(JsonElement)` 和 `addAll(JsonArray)`）；
- `JsonParser.parseString(String)` 和 `JsonParser.parseReader(Reader)` 静态方法（只有实例方法 `parse(String)` / `parse(Reader)` / `parse(JsonReader)`）；
- `Gson.newJsonWriter(Writer)` 是 **private**，不可从外部调用；
- `GsonBuilder.setLenient()`、`setStrictness()`、`setObjectToNumberStrategy()`、`setFormattingStyle()`；
- `ToNumberPolicy`、`FormattingStyle` 类；
- `JsonElement.deepCopy()`（`isJsonNull()`、`getAsJsonNull()` 存在）。

阶段 3 序列化批次读写上游 `QuestDatabase.json` 等文件时，只能使用 Gson 2.2.2 的 API 面；**上游 1.7.10 代码中凡用到以上缺失 API 的调用，均不能照搬**。当前可用的基础接口：

- `JsonObject`：`entrySet()/has/get/add/remove/addProperty`
- `JsonArray`：`size()/get(int)/add(JsonElement)/addAll(JsonArray)/iterator()`
- `Gson`：`toJson/fromJson`（包含 `fromJson(JsonReader, Type)` 但无 `fromJson(JsonReader, Class)`）
- `JsonParser`（实例方法）：`parse(String)/parse(Reader)/parse(JsonReader)`
- `GsonBuilder`：`serializeNulls/setPrettyPrinting/disableHtmlEscaping/create`
- `JsonWriter`：`setIndent/setLenient/beginObject/endObject/beginArray/endArray/name/value(String/boolean/long/double/Number)/nullValue/flush/close`

### Gson 2.2.2 无法窄化非整型字面量

`LazilyParsedNumber.intValue()` 与 `longValue()` 回退到 **`BigInteger`** 而非 `BigDecimal`（已在实际 2.2.2 jar 上 javap 确认）。因此从 JSON 解析出的 `"count:3": 1.5` 或 `"count:4": 1E3` 会**抛异常**而不是截断，移植端 codec 只能把该成员降级为空字符串 tag，**原值丢失**。

上游 `NBTConverter.instanceNumber` 在同样输入下同样失败，因此移植端没有"修正"这一点——修了会让移植端写出的文件与上游产生分歧。

推论：`1E3` 不含小数点，上游 `fallbackTagID` 会把它判成 long 然后丢值。**手工编辑这些 JSON 文件时不能使用指数记法。**

这条与 `docs/handoff.md` §5.3 的浮点/整型窄化分支是两件不同的事：后者说的是内存中 NBT tag 之间的转换方向（浮点 tag 取 floor、整型 tag 截断），此处说的是 JSON 文本解析阶段的失败。

### 领域层集合不得依赖 fastutil 或 Trove

fastutil 与 Trove 均不在游戏、launcher libraries、FishModLoader、RustedIronCore 或 ManyLib 的运行时 classpath 中。本项目只有 `jar`、没有 `remapJar` 任务，因此 Loom 的 `include` 配置不能在当前构建中完成 jar-in-jar 打包；`com.github.MinecraftIsTooEasy:FastUtil:8.5.12` 坐标也只有空壳 POM，没有可供运行时加载的 JAR。

因此领域层只能使用 JDK 集合。新增任何依赖前，必须先核实对应类在实际运行时 classpath 上真实存在，不能把编译期成功视为运行时可用。

## 追加写与审计日志语义

本批次在 Windows/Java 17 上验证了 NIO 追加写边界：`FileChannel.open(path, APPEND, READ)` 会抛出 `IllegalArgumentException`，两种选项不能组合，因此末字节检查必须先使用独立 READ channel，再打开 APPEND channel。APPEND channel 本身支持 `position()` 与 `truncate(long)`；实测 4 字节文件可成功截断到 2 字节且内容正确，这使追加失败后按打开时长度回滚成为可行策略。

当已有非空文件的末字节不是 LF 时，移植端会在下一条记录前先追加 LF。该守卫只保证**分帧隔离**：崩溃残片不会与下一条记录融合；它不能判断已经独占一行的残片（测试中的 `incomplete`）是否为垃圾。`readLines` 只返回以 LF 结尾的原始行，记录识别必须由具备自校验能力的审计格式及其解析器负责。

Java 没有跨平台父目录 fsync，Windows 尤其无法通过标准 API 完成该操作。因此 `appendLine` 新建文件后虽已同步文件内容与元数据，目录项在断电后的持久性仍取决于底层文件系统；原子替换的 `Files.move` 也有同类限制，断电后可能回到旧文件内容而非产生已同步文件内部的数据损坏。

上游 `JsonHelper.ReadFromFile` 对文件名使用 `contains(".DS_Store")` 与 `contains("malformed_")`，而且过滤发生在读取阶段，不是前缀匹配。移植端没有对应的读取跳过层，因此有意把这两项 contains 过滤合并到 `list` 枚举边界，避免迁移世界中的 malformed 文件被当作正常进度输入。

## Custom payload 长度边界与包处理线程

以下事实由主代理用 `javap -p -c` 在当前 mapped JAR 上核实，直接影响阶段 4 的分片协议设计。

### `Packet250CustomPayload` 收发侧比较符不对称

- 构造器 `(String,byte[])`：`sipush 32767` 后接 **`if_icmple`**，即允许 `length <= 32767`，恰好 32767 字节可以发出去。
- `readPacketData(DataInput)`：先 `readShort()` 存入 `length`，随后两道跳转才分配数组——`ifle`（`length <= 0` 跳过）与 `sipush 32767` + **`if_icmpge`**（`length >= 32767` 跳过），只有都不成立才执行 `newarray byte` + `readFully`。

因此恰好 32767 字节的载荷能通过构造器发送，但对端会跳过 `readFully` 并把 `data` 留在 `null`，**静默丢失整个包体且不报错**。移植端可用载荷上限是 **32766**，不是 32767。

`length` 由 `readShort()` 读取（有符号），且上述失败分支不消费声明的字节数。接收侧 handler 必须先判 `data == null` 并显式拒绝，否则恶意客户端只要声明 `length` 为 0、负数或 ≥32767 即可触发 NPE。

分片单片上限应按 32766 减去外层 NBT 容器开销核算，不得照搬上游 `PacketAssembly` 的 `bufSize = 20480`（该值本身在上限内，但上游把分片再包进一层外层 NBT，需重新核算）。

### 服务端包处理本就在主线程

完整调用链：`MinecraftServer` tick 内 `getNetworkThread()` → `NetworkListenThread.networkTick()` → 遍历 `connections` 调各 `NetServerHandler.networkTick()` → `INetworkManager.processReadPackets()` → `handleCustomPayload(Packet250CustomPayload)` → RIC required mixin 在该方法 RETURN 处 → `Packet.apply(EntityPlayer)`。

上游 1.7.10 走 netty pipeline，handler 在网络线程执行，故 `PacketQuesting` 必须用 `proxy.scheduleServerTask(...)`（服务端）与 `Minecraft.func_152343_a(...)`（客户端）跳回主线程。MITE 1.6.4 是 tick 排空读包队列的旧模型，`processReadPackets` 在服务端主线程被调用，业务 handler 因此天然在主线程。另经核实 MITE `MinecraftServer` 既无 `callable`/`FutureTask`/queue/schedule 成员，也不实现 `IThreadListener`（1.7.x 才有），照搬上游写法无处落地。

**结论：阶段 4 服务端不要为「跳回主线程」新建 tick 队列，那是不存在的问题。** 其中「RIC mixin 是否在 `apply` 外层自带线程切换」这一点**已由 RIC 源码确认为「不切换」**（见下方「RustedIronCore 源码级事实」）。仍需独立确认的只剩一点：客户端侧 `NetClientHandler` 的排空点是否同样在客户端主线程。

### RustedIronCore 源码级事实

RIC 1.5.0 在 Gradle 缓存里**带 sources jar**，比 javap 更直接。不要手打路径（hash 段随构建变化）：

```sh
find ~/.gradle/caches/modules-2 -iname '*rustedironcore*' -name '*sources*.jar'
unzip -p <jar> "moddedmite/rustedironcore/network/PacketReader.java"
```

以下四条由本项目在该 sources jar 上核实：

- **`PacketReader` 只是两个 `HashMap<String, PacketSupplier>`**（`clientReaders` / `serverReaders`），key 为 `ResourceLocation.toString()`（即 `domain:path`）。因此 **channel 数量无上限**，但**同 key 会静默覆盖**——重复注册同一 channel 不会报错，后注册者胜。
- **`NetServerHandlerMixin` 与 `NetClientHandlerMixin` 都在 `handleCustomPayload` 的 `@At("RETURN")` 处同步调用 `packet.apply(...)`，两侧都没有任何线程切换。** 服务端因此确定在主线程（与上面的调用链一致）；客户端的剩余未知只在 MITE `NetClientHandler` 排空点本身，RIC 已被排除。
- **RIC 在调用 reader 前把 `payload.data == null` 替换成 `new byte[0]`。** 所以上面「静默丢整个包体」的场景在 RIC 路径上表现为**空载荷**而非 NPE：reader 拿到空 `DataInputStream`，codec 因长度不足拒绝。接收侧仍必须对空/短输入显式拒绝，这条不因 RIC 而免除。
- **`Packet250CustomPayLoadMixin` 用 `@ModifyArg` 把 `readPacketData` 里 `readString` 的长度参数改成 32767**，即 vanilla 的 channel 名 20 字符上限**在 RIC 环境下至少在接收侧已被放宽**。发送侧证据见下条。
- **客户端包排空点线程已由 mapped JAR `javap` 核实**：`Minecraft.runGameLoop()` 在每个 tick 调用 `runTick()`；`Minecraft.runTick()` 的 pending-connection 分支直接调用 `myNetworkManager.processReadPackets()`；`NetClientHandler.processReadPackets()` 只调用 `netManager.processReadPackets()`，没有额外线程切换或异步队列。结合 RIC 两侧 mixin 在 `handleCustomPayload` 返回点同步调用 `packet.apply(...)`，客户端 reader/apply 路径与游戏 tick 排空点处于同一客户端线程。该结论是 mapped-JAR 字节码证据，不是运行时 smoke。
- **RIC 的发送路径已由 sources jar 核实**：`RustedIronCore.java:42,47` 把 `packet.toVanilla()` 交给 MITE 的发送队列；`network/Packet.java:17-23` 用 `getChannel().toString()` 构造 `Packet250CustomPayload`。mapped JAR 的 `Packet250CustomPayload.writePacketData` 调 `Packet.writeString`，而 `Packet.writeString` 只拒绝 `String.length() > 32767`，随后用 `DataOutput.writeChars` 写出；因此发送侧的已证长度上限是 **32767 个 UTF-16 code units**（恰好 32767 可写，32768 在写包时抛 `IOException`）。`getChannel() == null` 则在 `toString()` 前抛 `NullPointerException`。
- **发送侧没有已证的字符语法**：上述 `writeString` 不检查字符，`Packet250CustomPayload(String,byte[])` 构造器只检查 payload 长度，RIC `PacketReader` 也只是以 `ResourceLocation.toString()` 作为 `HashMap` key；mapped `ResourceLocation` 构造器同样不校验 domain/path 字符。故目前没有证据支持把某种字符集、空路径或 `domain:path` 形状称为“invalid channel name”。本项目现有 channel 继续保持 20 字符内以兼容未应用 RIC 接收侧 mixin 的对端，但**不能据此推出新的发送侧 invalid-name 规则**。

**RIC 不 catch `Packet.apply` 抛出的异常**，异常会 unwind 进 vanilla 包处理。所有 `apply` 实现必须自己 catch `RuntimeException | Error`。注意不要因此变成静默丢弃——`network/operation/MutationTransportPackets` 在 catch 内记 warn（receiver 只可能被已过 codec 的帧触达，故客户端无法用它刷日志）；`network/sync/LoginSyncTransportPackets` 目前仍是完全静默，值得后续统一。

### 上游分片缺失的安全边界

`PacketAssembly.java:35` 为 `bufSize = 20480`；分片容器只有 `size`/`index`/`end`/`data` 四个字段（`:55-57`），**没有 transfer ID**。服务端按玩家 UUID 单槽，客户端只有一个全局 `serverBuf`。登录同步连发 8 类包，任何交错或丢片即静默串包。移植端必须新增 transfer ID、`size` 上限、片数上限、解压后大小上限（防 zip bomb）、`index` 边界校验、超时与断线清理、每玩家并发 transfer 上限。

## Access Widener 状态

`src/main/resources/betterquesting.accesswidener` 已落地：

```text
accessible method net/minecraft/SaveHandler getWorldDirectory ()Ljava/io/File;
```

该 owner、成员名与 descriptor 已从当前 mapped JAR 核对。`ISaveHandler` 不声明 `getWorldDirectory()`，因此平台适配先防御性检查并转换为 `SaveHandler`。运行时由 `fml.mod.json` 的 `"accessWidener": "betterquesting.accesswidener"` 键接线；后续新增开放项仍必须逐项从当前 mapped JAR 核对，不得从其他 Minecraft 版本猜测。

## 世界目录解析

以下事实链已由当前 mapped JAR 与对应实现核对：

- `MinecraftServer.worldServers` 是 public 数组，overworld 可从索引 0 获取；`World.getSaveHandler()` 是 public。
- `SaveFormatOld.getSaveLoader(...)` 返回 `SaveHandler`，`AnvilSaveConverter.getSaveLoader(...)` 返回 `AnvilSaveHandler`，而后者继承 `SaveHandler`。因此 `instanceof SaveHandler` 在专服和集成服的正常世界存档路径都成立，禁用分支仅用于防御未知实现。
- `SaveHandlerMP` 不继承 `SaveHandler`，不能视为可提供本地世界目录的实现。
- 不得使用 `MinecraftServer.getFile()` 拼接世界存档路径；BQ 必须从 overworld 的 save handler 取得真实世界目录。

`MiteWorldStorage` 是世界生命周期绑定对象：集成服务器每次进入世界都会创建新的 server/save handler，实例必须在 world load 后创建并在 unload 时废弃，不能静态跨世界缓存。

## ChatAllowedCharacters 陷阱

MITE 的 `ChatAllowedCharacters.allowedCharacters` 是 `String`，内容来自客户端资源 `/font.txt`；对应的字符数组字段是 `allowedCharactersArray`，其内容是 15 个禁用字符：`/`、换行、回车、制表、NUL、换页、反引号、`?`、`*`、反斜杠、`<`、`>`、`|`、`"`、`:`。

上游 `makeFileNameSafe` 遍历的是 1.7.10 中 `char[]` 类型的 `allowedCharacters`。后续移植文件名安全化时不得引用 MITE 的同名 `String` 字段，否则既会把客户端 `/font.txt` 资源依赖引入服务端，又会使用完全错误的过滤集。上述禁用集也不包含 Windows 保留设备名 `CON`、`NUL`、`AUX`、`PRN`、`COM1` 等，路径边界必须另行拒绝这些名称。

## 专服生命周期

**已实现（静态/构建验证）：**

- RIC 的 `InitializationHandler.onServerStarted(MinecraftServer)` 由 `DedicatedServerMixin.startServer` 的 RETURN 注入触发，可提供专服启动完成通知。
- RIC 1.5.0 没有 server-stop listener。mapped JAR 中 `net.minecraft.server.MinecraftServer.stopServer()V` 是 public，且 `run()V`、`initiateShutdown()V`、`saveAllWorlds(ZZ)V` 均存在。
- `MinecraftServerLifecycleMixin` 在 `stopServer()V` HEAD 建立当前所需的最窄停止 seam；`CommonBootstrap` 同时登记 RIC server-start listener。停止回调当前只输出探针日志，尚未承载存档逻辑。

**运行验证：** `runServer` 已实际加载 BetterQuesting 与 ManyLib 的 required mixin，生成世界并到达 `Done`，随后观察到 `Dedicated/integrated server start probe observed`。进程由 45 秒外部时限终止，未走正常 stop 命令，因此停止日志仍未被运行验证。后续如需保证“所有清理完成之后”的回调，应另行验证 `stopServer` 的异常路径与调用次数，不能把当前 HEAD seam 当作完成后通知。

## 双向 custom payload

**已实现（API/构建验证）：**

- mapped JAR 的 `NetServerHandler.handleCustomPayload(Packet250CustomPayload)V` 与 `NetClientHandler.handleCustomPayload(Packet250CustomPayload)V` 两个方向都存在；载荷类构造器为 `Packet250CustomPayload(String,[B)V`。
- RIC `PacketReader.registerServerPacketReader(ResourceLocation, PacketSupplier)` 与 `registerClientPacketReader(...)` 分别登记 C2S/S2C reader。其两个 required mixin 在 vanilla handler RETURN 读取 `payload.channel`，构造 `PacketByteBuf` 后调用 `Packet.apply(EntityPlayer)`。
- RIC `Network.sendToClient(ServerPlayer, Packet)` 和 `Network.sendToServer(Packet)` 提供对应发送路径。
- `Packet250CustomPayload.readPacketData` 在 vanilla 字节码中通过 `Packet.readString(input, 20)` 读取 channel；RIC 的 `Packet250CustomPayLoadMixin` 将该参数改为 32767，因此未应用该 mixin 的对端仍只有 20 字符接收上限。`ProbePackets` 使用 19 字符的 `betterquesting:pc2s` 与 `betterquesting:ps2c`；C2S 收到 nonce 后由服务端回送同 nonce，代码不会信任客户端玩家标识。
- 探针载荷现使用有版本和严格上限的 `QuestingPacket` envelope；无效版本、ID、长度或非四字节 nonce 会在 RIC supplier 内变成 inert packet，只执行其 no-op `apply`，不能进入有效探针的 apply/echo 路径。

**未完成与限制：** 当前没有生产行为触发探针包，也未完成真实连接回环。`ProbePackets` 只验证 transport 注册和双向发送形状，未演示或保证服务端主线程调度。RIC reader 未在分派前提供长度、线程切换或异常隔离；这些事实意味着它只是 transport seam，不是阶段 4 的安全业务协议。真实业务 handler 禁止照搬该探针：必须先建立主线程调度、载荷长度/字段校验、权限校验和异常隔离。

## Container GUI 与提交站

```sh
mite_jar=$(find ~/.gradle/caches/fml-loom/minecraftMaven \
  -path '*/minecraft-merged-empty-intermediate/*' -name '*.jar' \
  -printf '%T@ %p\n' | sort -nr | head -1 | cut -d' ' -f2-)
javap -p -c -s -classpath "$mite_jar" net.minecraft.BlockContainer net.minecraft.TileEntity \
  net.minecraft.World net.minecraft.ISidedInventory net.minecraft.TileEntityHopper \
  net.minecraft.ServerPlayer net.minecraft.Container net.minecraft.GuiContainer net.minecraft.NetServerHandler \
  net.minecraft.Packet81RightClick net.minecraft.EntityPlayer
fml_jar=$(find ~/.gradle/caches/modules-2/files-2.1 -name 'FishModLoader-3.4.2.jar' -print -quit)
javap -p -c -v -classpath "$fml_jar" net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent \
  net.xiaoyu233.fml.reload.transform.registry.TileEntityRegistryMixin
```

| 路径 | 实际签名及调用 |
|---|---|
| 放置、注册和重载 | `BlockContainer.createNewTileEntity(World)`。Fish 的 `TileEntityRegistryMixin` 在 `TileEntity.<clinit>` 返回时发布 `TileEntityRegisterEvent`，其 `register(Class, String)` 调用 `TileEntity.addMapping(Class, String)`。`TileEntity.writeToNBT(NBTTagCompound)` 写类型名，`createAndLoadEntity(NBTTagCompound)` 用该类型名创建并读 NBT。 |
| TileEntity tick | `World.updateEntities()V` 对已加载、有 world、未失效且当前坐标仍加载的 TileEntity 调用 `updateEntity()V`。`TileEntity.onInventoryChanged()V` 调用 `World.markTileEntityChunkModified(IIILnet/minecraft/TileEntity;)V`。 |
| 漏斗 | `TileEntityHopper.getInventoryAtLocation(World, D, D, D)` 识别 `IInventory`。插取路径调用 `ISidedInventory.getAccessibleSlotsFromSide(I)[I`、`canInsertItem(ILnet/minecraft/ItemStack;I)Z`、`canExtractItem(ILnet/minecraft/ItemStack;I)Z`。 |
| 方块右键 | `NetServerHandler.handleRightClick(Packet81RightClick)` 调用 `EntityPlayer.onPlayerRightClickChecked`，命中方块时传到 `Block.onBlockActivated(World, int, int, int, EntityPlayer, EnumFace, float, float, float)`。 |
| 窗口 | `ServerPlayer.displayGUIChest(IIILnet/minecraft/IInventory;)V` 使用 private `incrementWindowID()V` 和 `currentWindowId I`，分配 1 到 100 的窗口 ID，然后经 `Container.addCraftingToCrafters(ICrafting)` 发送库存。`GuiContainer.initGui()V` 安装同一容器为客户端 `openContainer`。原版 `Packet100OpenWindow` 按内置窗口类型分发。 |
| 槽位与光标同步 | `ServerPlayer.onUpdate()V` 调用 `Container.detectAndSendChanges()V` 和 `canInteractWith(EntityPlayer)`。`NetServerHandler.handleWindowClick(Packet102WindowClick)` 在接受预测结果时设置 `playerInventoryBeingManipulated`，此时原版增量槽位和光标发送会被抑制。`sendContainerToPlayer(Container)` 会发送 `Packet104WindowItems` 及 `Packet103SetSlot(-1, -1, ...)`。 |

提交站用 Access Widener 开放窗口 ID 计数器和递增方法，使用 `betterquesting:oss` 的两字节 S2C 帧启动客户端容器，之后沿用原版窗口、槽位和光标协议。真实运行场景见 handoff §12.138。

### 2026-12-05 Loot Chest 原生容器

以当前构建的 Loom named intermediate jar 和依赖缓存中的 FishModLoader 3.4.2、RustedIronCore 1.5.0 取证。

```sh
mite_jar="$(find ~/.gradle/caches/fml-loom/minecraftMaven -path '*/minecraft-merged-empty-intermediate/*' -name '*.jar' | sort | tail -1)"
fml_jar="$(find ~/.gradle/caches/modules-2/files-2.1 -name 'FishModLoader-3.4.2.jar' | head -1)"
ric_jar="$(find ~/.gradle/caches/modules-2/files-2.1 -name 'RustedIronCore-1.5.0.jar' | head -1)"
javap -p -c -classpath "$mite_jar" net.minecraft.Block net.minecraft.BlockContainer net.minecraft.ITileEntityProvider \
    net.minecraft.TileEntity net.minecraft.Chunk net.minecraft.World
javap -p -c -classpath "$mite_jar" net.minecraft.ISidedInventory net.minecraft.ServerPlayer \
    net.minecraft.Packet100OpenWindow net.minecraft.ContainerChest net.minecraft.Container net.minecraft.Slot
javap -p -c -v -classpath "$fml_jar" net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent \
    net.xiaoyu233.fml.reload.transform.registry.TileEntityRegistryMixin net.xiaoyu233.fml.reload.utils.IdUtil
javap -p -c -classpath "$ric_jar" huix.glacier.api.entrypoint.IGameRegistry huix.glacier.api.registry.MinecraftRegistry
```

| 所需能力 | 字节码证据 |
|---|---|
| 方块与放置物品 | `IGameRegistry.onGameRegistry()`、`IdUtil.getNextBlockID()`、`MinecraftRegistry.registerBlock(Block,String,String)`。RIC 的实现同时创建 `ItemBlock`。右键入口为 `Block.onBlockActivated(World,int,int,int,EntityPlayer,EnumFace,float,float,float)`。 |
| TileEntity 注册与保存 | `BlockContainer` 实现 `ITileEntityProvider.createNewTileEntity(World)`。FML 在 `TileEntity.<clinit>` 末尾发送 `TileEntityRegisterEvent`，其公开 `register(Class,String)` 接到原版 NBT 映射。原版 `readFromNBT` / `writeToNBT` 保存注册名和坐标。区块在缺少实例时用方块工厂创建 TileEntity。 |
| TileEntity tick | `World.updateEntities()` 在有效且所在区块已加载时调用 `TileEntity.updateEntity()`。Loot Chest 由右键驱动，可使用 TileEntity 的默认 tick。 |
| 原生箱子窗口 | `ServerPlayer.displayGUIChest(int,int,int,IInventory)` 按顺序发出类型 0 的 `Packet100OpenWindow`、创建 `ContainerChest`、设置相同的 window ID 并注册同步监听。类型 0 的客户端分支用标题和槽数创建 `InventoryBasic`，再调用 `displayGUIChest`。窗口标题的线格式上限为 32 个 Java char。 |
| 展示槽隔离 | `ContainerChest.transferStackInSlot` 调用 `Container.mergeItemStack`，其中对已有堆叠的合并早于 `Slot.isItemValid` 检查。Loot Chest 只为自己的展示库存替换槽位的存取判定，并禁用该窗口的 shift-click 转移。方块实体沿用返回 null 的 `getDescriptionPacket()`。 |

三类所需入口都存在。Loot Chest 使用原生箱子的窗口和槽位同步，定制逻辑限于展示槽的读写权限。

### 观察站方块、相邻库存与展示帧

```sh
mite_jar=$(find ~/.gradle/caches/fml-loom/minecraftMaven \
  -path '*/minecraft-merged-empty-intermediate/*' -name '*.jar' \
  -printf '%T@ %p\n' | sort -nr | head -1 | cut -d' ' -f2-)
javap -p -c -s -classpath "$mite_jar" net.minecraft.Block net.minecraft.BlockContainer \
  net.minecraft.ITileEntityProvider net.minecraft.TileEntity net.minecraft.World net.minecraft.WorldServer \
  net.minecraft.Chunk net.minecraft.ChunkProviderServer net.minecraft.server.MinecraftServer \
  net.minecraft.IInventory net.minecraft.TileEntityChest net.minecraft.ServerPlayer \
  net.minecraft.Packet3Chat net.minecraft.NetServerHandler net.minecraft.NetClientHandler
fml_jar=$(find ~/.gradle/caches/modules-2/files-2.1 -name 'FishModLoader-3.4.2.jar' -print -quit)
ric_jar=$(find ~/.gradle/caches/modules-2/files-2.1 -name 'RustedIronCore-1.5.0.jar' -print -quit)
javap -p -c -v -classpath "$fml_jar" net.xiaoyu233.fml.reload.utils.IdUtil \
  net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent \
  net.xiaoyu233.fml.reload.transform.registry.TileEntityRegistryMixin
javap -p -c -s -classpath "$ric_jar" huix.glacier.api.entrypoint.IGameRegistry \
  huix.glacier.api.registry.MinecraftRegistry
```

| 路径 | 从重映射 jar 及依赖 jar 核实的调用 |
|---|---|
| 方块与 TileEntity | `IdUtil.getNextBlockID()I`、RIC `MinecraftRegistry.registerBlock(Block,String,String)V` 同时注册方块物品。`BlockContainer(int,Material,BlockConstants)` 实现 `ITileEntityProvider.createNewTileEntity(World)TileEntity`。FML 的 `TileEntityRegistryMixin` 在 `TileEntity.<clinit>` 发布注册事件。`TileEntityRegisterEvent.register(Class,String)` 转至 NBT 类型映射。 |
| 放置、右键与拆除 | `Block.onBlockPlacedMITE(World,int,int,int,int,Entity,boolean)Z` 区分预检与实际放置。`NetServerHandler.handleRightClick` 经 `EntityPlayer.onPlayerRightClickChecked` 到 `Block.onBlockActivated(World,int,int,int,EntityPlayer,EnumFace,float,float,float)Z`。`BlockContainer.breakBlock` 调用 `World.removeBlockTileEntity`，其直接或经 `Chunk.removeChunkBlockTileEntity` 调用 `TileEntity.invalidate()V`。 |
| tick 和扫描预算 | `World.updateEntities()V` 对有 world、当前坐标已加载且有效的 TileEntity 调用 `updateEntity()V`。`World.getTotalWorldTime()J` 用于 Pump 周期，`WorldServer.getMinecraftServer()` 提供服务器对象，`MinecraftServer.getTickCounter()I` 在同一个服务端 tick 跨维度共用。 |
| 世界边界与未加载区块 | `World.isWithinBlockBounds(III)Z` 检查 `0 <= y < 256` 和该世界的 `min_block_xz`、`max_block_xz`。`World.blockExists(III)Z` 通过 `ChunkProviderServer.chunkExists` 查询已加载区块表。`World.getBlockTileEntity(III)` 可能走 `getChunkFromChunkCoords`，所以扫描先查边界和加载状态，再查方块 ID 与 TileEntity。 |
| 相邻库存 | `IInventory.isUseableByPlayer(EntityPlayer)Z`、`getSizeInventory()I` 和 `getStackInSlot(I)ItemStack` 可直接调用。原版 `TileEntityChest.isUseableByPlayer` 检查自身仍是该坐标的 TileEntity，且玩家在可用距离内。扫描读取直接相邻 TileEntity 的槽位。 |
| 展示 | `ServerPlayer.sendChatToPlayer(ChatMessageComponent)V` 构造并发送 `Packet3Chat`。该包载入时上限为 32767 个 UTF-16 字符。`NetClientHandler.handleChat(Packet3Chat)V` 将 JSON 解成 `ChatMessageComponent`，调用 `GuiNewChat.printChatMessage`。 |

方块注册、TileEntity tick 和相邻库存的入口均已确认。隔离专服的实际调用与重载结果见 handoff §12.144。

## ResourceLocation 不可用作逻辑 ID（blocker，已由字节码确认）

MITE 的 `net.minecraft.ResourceLocation` 不是纯值对象：它的构造器会把实例登记进一个静态待校验队列，随后由集成服务器 tick 周期性校验该资源文件是否真实存在，缺失时在客户端 HUD 上持续渲染红字错误。上游 BetterQuesting 把 `ResourceLocation` 当作纯逻辑标识（属性 key、factory ID、注册表 key），直接照搬会让每一个逻辑 ID 都变成一条虚假的资源缺失报错。

证据链（全部来自当前 mapped JAR 的 `javap -c`）：

1. `ResourceLocation(String,String)` 与 `ResourceLocation(String)` 分别以 `iconst_1` 委派到带 `boolean` 的构造器，即默认 `verify=true`。只有 3 参 `ResourceLocation(String,String,boolean)` 与 2 参 `ResourceLocation(String,boolean)` 能显式传 `false` 跳过。
2. `verify=true` 时构造器调用 private `setVerificationPending()V`；该方法对不以 `.mcmeta` 结尾的 path 执行 `resources_to_verify.add(this)`。
3. `MinecraftServer` 在 tick 中执行 `isDedicatedServer()` 取反且 `tickCounter % 20 == 0` 时调用 `ResourceLocation.verifyResourceLocations()V`。即该校验只在集成服务器（单人）跑，专服不跑，且每秒一次。
4. `verifyResourceLocations()` 遍历队列逐个 `verifyExistence()`，随后 `clear()`。`verifyExistence()` 在 `exists()` 为假时调用 `Minecraft.setErrorMessage("Resource not found: " + getResourcePath())`。
5. `exists()` 依次查 `Minecraft.theMinecraft.mcDefaultResourcePack.resourceExists(...)` 与 `Minecraft.MITE_resource_pack.resourceExists(...)`；两者皆无则为假。注意 `theMinecraft == null` 时它也会 `setErrorMessage("...checking too early")` 并返回假。
6. `Minecraft.setErrorMessage(String)` 写入静态 `error_message`（仅保留首个非空值，重复值不重复打印 stderr）。`GuiIngame` 读取 `getErrorMessage()`，非空时在屏幕左上以颜色 `0xFF1193` 系红字绘制该消息以及 `Press [c] to clear error message.`。

**结论与工程决定：** 领域层的逻辑标识必须使用自有值类型 `com.github.postyizhan.betterquesting.api.util.ResourceKey`，不得使用 `ResourceLocation`。`ResourceKey` 保持 `domain:path` 字符串形式与 MITE 的 domain 解析规则（按首个 `:` 切分，`indexOf > 1` 时取前缀为 domain，domain 小写化，缺省 `minecraft`），因此存档与 factory ID 的文本表示与上游一致。只有客户端在真正加载纹理、声音等实际资源文件时才转换为 `ResourceLocation`，并在该处显式决定是否参与校验。

## 玩家名与本地身份大小写契约

以下证据均来自当前 mapped JAR 的 `javap -p -c`：

1. `NetLoginHandler.handleClientProtocol(Packet2ClientProtocol)` 将包内 `getUsername()` 原样保存为 `clientUsername`，随后只调用 `StringUtils.stripControlCodes(String)`，用 `String.equals(Object)` 比较清理前后文本；没有 lowercase，也没有长度或 `[A-Za-z0-9_]` 字符集校验。因此平台登录层只明确拒绝控制码。
2. `ServerConfigurationManager.createPlayerForUser(String)` 遍历在线玩家，以 `ServerPlayer.getCommandSenderName()` 对传入名调用 `String.equalsIgnoreCase(String)`，并踢出所有大小写变体的既有连接。`getPlayerForUsername(String)` 同样用 `equalsIgnoreCase` 查找在线玩家。服务器在线身份因此按大小写不敏感处理。
3. `SaveHandler.writePlayerData(EntityPlayer)` 直接用 `EntityPlayer.getCommandSenderName() + ".dat.tmp"` 和 `+ ".dat"` 构造文件名；`getPlayerData(String)` 直接用传入字符串加 `.dat`。代码本身不规范化大小写。
4. 本移植的目标运行环境是 Windows；其常用世界存档文件系统无法可靠地让仅大小写不同的两个玩家文件名代表两份独立存档。

**工程决定：** BQ 使用 `Locale.ROOT` 将保守 ASCII 玩家名折叠为小写，再派生本地逻辑 UUID。这与服务端在线玩家的大小写不敏感语义及目标 Windows 存档行为一致，是有意、稳定的身份契约。不得声称该规则能够在大小写敏感文件系统上自动发现或合并两份仅大小写不同的历史玩家存档；这类来源仍需迁移报告与管理员显式决定。

BQ 主动把可派生身份的输入收窄为 `[A-Za-z0-9_]{1,16}`。其中 1 字符下界是当前声明的保守边界；没有证据支持猜测为 3 字符。平台运行时若出现规则外但非 null 的名称，身份服务返回可报告的 `UNSUPPORTED_USERNAME` unresolved 结果，不能将其当作 `PlayerIdentity`；管理员 map/merge/replace 操作仍拒绝此类名称。`EntityPlayer.hasUsername()` 的字节码包含 `username == null` 防御，说明平台对象确实允许该边界；adapter 因而在调用严格的身份服务前隔离 null，并以 `<null>` 生成 unresolved 报告。

## ManyLib 2.3.1 专服风险

- 发布元数据为 `environment: "*"`，main entrypoint `fi.dy.masa.malilib.ManyLib` 会加载 `ManyLibConfig`。
- `manylib.mixins.json` 是 `required: true`，列出的 7 个目标全部为客户端 GUI/Minecraft 类：`GuiIngameMenu`、`GuiIngame`、`GuiMainMenu`、`GuiScreen`、`GuiTextField`、`Minecraft`、`SlotCreativeInventory`。
- 这些静态证据构成显著风险，但本次 `runServer` 已实际选择并准备 ManyLib 的 7 个 required mixin，随后专服成功到达 `Done`；因此当前 FML merged-jar 开发运行方式下已证明能够加载到明确阶段。尚未验证生产发布组合、正常停止以及无开发 merged client classes 的严格服务端分发环境，发布门槛仍未完全关闭。工程按产品要求固定接入独立 2.3.1 并声明 `many-lib >=2.3.1`；没有复制源码，也没有无 ManyLib 降级路径。

## 物品提示框的尾部回调

取证版本为 1.6.4-MITE、FishModLoader 3.4.2 和 RustedIronCore 1.5.0。

```sh
mite_jar=$(find ~/.gradle/caches/fml-loom/minecraftMaven \
  -path '*/minecraft-merged-empty-intermediate/*' -name '*.jar' \
  -printf '%T@ %p\n' | sort -nr | head -1 | cut -d' ' -f2-)
ric_jar=$(find ~/.gradle/caches/modules-2/files-2.1 -name 'RustedIronCore-1.5.0.jar' -print -quit)
javap -p -c -s -classpath "$mite_jar" net.minecraft.GuiContainer net.minecraft.ItemStack \
  net.minecraft.IntegratedServer net.minecraft.I18n net.minecraft.Locale
javap -p -c -s -v -classpath "$ric_jar" moddedmite.rustedironcore.mixin.item.ItemStackMixin \
  moddedmite.rustedironcore.api.event.handler.TooltipHandler \
  moddedmite.rustedironcore.api.event.listener.ITooltipListener
unzip -p "$ric_jar" RustedIronCore.mixins.json | rg 'item\.ItemStackMixin'
```

| 探针 | 结果 |
|---|---|
| 背包悬停 | `GuiContainer.drawScreen` 在字节码偏移 `648` 调用 `drawItemStackTooltip(ItemStack,int,int,Slot)V`。该方法在偏移 `13` 调用 `ItemStack.getTooltip(EntityPlayer,boolean,Slot)List`，随后对同一列表着色，并在偏移 `963` 交给 `func_102021_a(List,int,int)V` 绘制。 |
| 列表可追加 | `ItemStack.getTooltip` 在偏移 `0` 创建 `ArrayList` 并存入局部变量 `4`，在偏移 `1934` 读取该变量并返回。RIC 的 `ItemStackMixin` 在 `getTooltip` 的 `RETURN` 取得该返回值。`TooltipHandler.onTooltipTail` 将原列表交给注册的 `ITooltipListener.onTooltipTail`。客户端入口使用 `Handlers.Tooltip.register` 接入。 |
| 物品与本地化 | `ItemStack.itemID` 是公开整数。`getItemSubtype()I` 直接读取子类型字段。`I18n.getString` 和 `getStringParams` 从内存 `Locale` 查键并格式化。 |
| 单人更新 | `IntegratedServer.tick()V` 在未暂停时调用父类 `MinecraftServer.tick()V`，然后返回。客户端配置中的尾部注入在内置服线程上读取共享任务库和进度，并发布用于渲染的快照。`GuiContainer.doesGuiPauseGame()Z` 返回 false。 |

上述取证确认回调适合给背包提示追加行。图形客户端悬停显示仍需实机验收。

## 2026-09-01 阶段五绘制 API 探针（只读字节码取证）

本节只回答一个问题：将来在 1.6.4-MITE 上实现 `client/gui/CanvasDrawTarget` 的四个操作（`beginClip`/`endClip`/`fillRectangle`/`drawText`）时，真实可用的 API 面是什么。**本批没有写任何绘制代码，没有跑 `runClient`，没有观察过一帧画面。** 每条断言后面都附了产生它的 `javap` 命令，可直接重跑；靠推理得出的和仍需运行时确认的都单独标注。

### 探针基线与 jar 定位

按硬规则第 3 条不手打路径（hash 段随构建变化）：

```sh
JAR=$(find ~/.gradle/caches/fml-loom/minecraftMaven -name '*.jar' | grep intermediate | grep -v intermediary | head -1)
```

本次解析到：

```text
~/.gradle/caches/fml-loom/minecraftMaven/net/minecraft/minecraft-merged-empty-intermediate/
  1.6.4-MITE-loom.mappings.1_6_4_MITE.layered+hash.1350036330-v2/
  minecraft-merged-empty-intermediate-1.6.4-MITE-loom.mappings.1_6_4_MITE.layered+hash.1350036330-v2.jar
```

sha256 `996d7006ff132b099c33032e54bc499ac1a62c483cf9f9d92256dfde26621cf5`，1868 个 class，mtime 2026-08-26 14:55。

两点定位陷阱，下次别再踩：

- **`grep -v intermediary` 是必须的。** 同级目录下 `minecraft-merged-empty-intermediate-intermediary-...jar` 名字里也含 `intermediate`，但它是 intermediary（混淆名）产物：`unzip -l` 里 `net/minecraft/Gui.class`、`FontRenderer.class` 等**零命中**，javap 无从下手。
- **本文 §「证据基线」记的 `minecraft-merged-676ab05589` 路径已失效**（`docs/handoff.md:461` 已就此提醒过）。现在主仓库工作树里是 `minecraft-merged-0687817424`，且有两个 hash 变体（`1350036330-v2` 2026-08-26、`153736656-v2` 2026-08-15）。三个已命名映射 jar 的 sha256 互不相同。本批取 fml-loom 的 intermediate 产物（硬规则第 3 条指定的那个），它与主仓库的 `1350036330-v2` 同属最新一次构建。

### 方法学：零命中结论必须带正对照

判断「某 API 全 jar 未被使用」时，本批按类文件常量池的 UTF-8 方法名搜索，并在**同一条命令里**跑已知会命中的对照项，否则零命中无法区分「真的没有」和「手法失效」——这正是硬规则第 3 条警告过的坑：

```sh
D=$(mktemp -d /tmp/mcprobe.XXXXXX); unzip -q "$JAR" -d "$D"
grep -rl 'glBlendFunc' "$D/net/minecraft" | head -5    # 正对照
grep -rl 'glEnable'    "$D/net/minecraft" | wc -l      # 正对照
grep -rl 'glScissor'   "$D" | wc -l                    # 待证项
```

结果：`glBlendFunc` 命中 `RenderCreeper`、`GuiMainMenu`、`EntityRenderer`、`RenderLightningBolt`、`EffectRenderer` 等；`glEnable` 命中 **71** 个类；`glScissor` 命中 **0**。正对照成立，故零命中是事实而非工具失效。

### 1. 矩形填充：`Gui.drawRect` 是 public static，且参数是两个角点

```sh
javap -p -s -classpath "$JAR" net.minecraft.Gui
javap -p -c -classpath "$JAR" net.minecraft.Gui        # 颜色分解与 GL 状态
javap -p -classpath "$JAR" net.minecraft.GuiScreen     # 继承链
```

| 项 | 事实 |
|---|---|
| owner | `net/minecraft/Gui` |
| 名称 | `drawRect` |
| descriptor | `(IIIII)V` |
| access | `public static` |
| 继承链 | `GuiScreen extends Gui`，`GuiScreen` 自身不覆写 `drawRect` |

因为是 `static`，platform 层的实现**不必**继承 `GuiScreen` 就能调用；`GuiScreenCanvasAdapter` 作为 `GuiScreen` 子类则本来就继承得到。同类中另外两个可选项：`drawGradientRect(IIIIII)V` 是 `protected`（需实例，故必须在 `Gui` 子类里），`drawHorizontalLine(IIII)V` / `drawVerticalLine(IIII)V` 也是 `protected`。

**参数语义与 `CanvasDrawTarget` 不一致，必须换算。** `drawRect` 收的是 `(x1, y1, x2, y2, argb)` 两个角点，不是 `(x, y, width, height, argb)`。字节码开头即两段条件交换（`iload_0; iload_2; if_icmpge 13` 与 `iload_1; iload_3; if_icmpge 26`），因此**传入顺序不影响覆盖区域**——它内部先归一化。所以 `fillRectangle(x,y,w,h,argb)` 映射为 `drawRect(x, y, x+w, y+h, argb)`。

**颜色恰好是打包 ARGB，主题常量可直接搬。** 字节码分解为 `alpha=(c>>>24)&255`（`bipush 24; ishr; sipush 255; iand`）、`red=(c>>16)&255`、`green=(c>>8)&255`、`blue=c&255`，各自 `/255.0f`，随后 `glColor4f(red, green, blue, alpha)`（局部变量读取顺序 7→8→9→6）。与 `CanvasDrawTarget` 的 javadoc 所述打包方式一致。

**alpha 真的生效。** 方法内 `glEnable(3042 /*GL_BLEND*/)`、`glDisable(3553 /*GL_TEXTURE_2D*/)`、`glBlendFunc(770 /*GL_SRC_ALPHA*/, 771 /*GL_ONE_MINUS_SRC_ALPHA*/)`。故全透明色画不出可见像素，符合接口「alpha 透传、如何混合由实现决定」的措辞。

**两条会咬人的副作用：**

- **GL 状态出入不对称。** 结尾无条件 `glEnable(3553)` + `glDisable(3042)`，**不保存也不恢复**进入时的状态。连续多次填充没问题，但它会把调用方已开的 blend 关掉。这会不会影响紧随其后的文本/物品绘制，**字节码只能证明状态被改写，改写后的视觉后果未观察**。
- **`drawRect` 忽略 `Gui.zLevel`，恒在 z=0 绘制。** 四个 `addVertex` 的第三参都是 `dconst_0`。对照 `drawTexturedModalRect` 在同一个类里三处 `getfield zLevel`（`Gui` 内共 16 处 `Field zLevel` 引用）。所以将来若要用 zLevel 做层叠，`drawRect` 帮不上，得改走 Tessellator（见第 5 项）。

**推理（非字节码直证）**：顶点为 `(x1,y2) (x2,y2) (x2,y1) (x1,y1)`，在 GUI 正交投影下对应像素区间 `[x1,x2) × [y1,y2)`，与 `CanvasDrawTarget#fillRectangle` 承诺的半开区间吻合。**「恰好半开、缩放下无半像素缝」属像素级性质，字节码不能证明，须运行时目视确认。**

### 2. 文本：三个 `drawString` 重载，alpha 语义与填充**不一致**

```sh
javap -p -s -classpath "$JAR" net.minecraft.FontRenderer
javap -p -c -classpath "$JAR" net.minecraft.FontRenderer    # renderString 的颜色处理
```

owner 一律 `net/minecraft/FontRenderer`，全部 `public`，**返回 `int` 而非 `void`**：

| 名称 | descriptor | 说明 |
|---|---|---|
| `drawString` | `(Ljava/lang/String;III)I` | `(text, x, y, argb)`，无阴影 |
| `drawString` | `(Ljava/lang/String;IIIZ)I` | 第 5 参是 `dropShadow` |
| `drawStringWithShadow` | `(Ljava/lang/String;III)I` | 等价于上一个传 `true` |
| `getStringWidth` | `(Ljava/lang/String;)I` | 量字形宽度 |
| `FONT_HEIGHT` | 字段 `I`，`public` **实例**字段（非 static） | 行高 |

三者都委派到 `private int renderString(Ljava/lang/String;IIIZ)I`。**返回值是渲染后的笔位 x（`getfield posX; f2i; ireturn`），不是字符串宽度**；要宽度用 `getStringWidth`。上游也忽略该返回值。

**BLOCKER 级语义差异——低 alpha 被强制为不透明。** `renderString` 开头：

```text
iload 4; ldc_w -67108864 (0xFC000000); iand; ifne 23
iload 4; ldc_w -16777216 (0xFF000000); ior; istore 4
```

即 `if ((argb & 0xFC000000) == 0) argb |= 0xFF000000;`。0xFC000000 只覆盖 alpha 的**高 6 位**，所以 **alpha ∈ [0,3] 全部被改写成 255**。后果是同一个 `argb`：`fillRectangle` 画出不可见矩形，`drawText` 画出**完全不透明**的字。

`CanvasDrawTarget` 的措辞（「alpha 透传、如何混合由实现决定」）容得下这个差异，但实现者必须知道两条路径不对称。若将来要求一致，实现需**显式丢弃 alpha < 4 的文本命令**——那是后续设计决定，本批不做。

**通道字段名 green/blue 互换，但最终送进 GL 的顺序是对的——不要「修正」它。** 字节码：`(c>>16)&255 → putfield red`、`(c>>8)&255 → putfield **blue**`、`c&255 → putfield **green**`、`(c>>>24)&255 → putfield alpha`；随后 `glColor4f` 依次读 `red, blue, green, alpha`。两处错位相消，实际送入 GL 的是 `(位16-23, 位8-15, 位0-7, 位24-31)` = 正确的 ARGB。这是 vanilla/MCP 沿用已久的命名错位，属硬规则第 14 条「不要顺手改回去」的同类情形。

**阴影色**：`dropShadow` 为真时 `argb = (argb & 0x00FCFCFC) >> 2 | (argb & 0xFF000000)`（`ldc_w 16579836` = 0xFCFCFC），即 RGB 降到约 1/4 亮度、alpha 保留；`drawString(...,Z)` 先在 `(x+1, y+1)` 渲染阴影再在 `(x, y)` 渲染正文，返回两次笔位的 `Math.max`。

两条超出 `CanvasDrawTarget` 当前需求但已核实、值得记的：`unicodeFlag` 是 `private boolean`，配 `public void setUnicodeFlag(Z)V` / `public boolean getUnicodeFlag()Z`；`bidiFlag` 为真时 `drawString` 先走 `private bidiReorder(Ljava/lang/String;)Ljava/lang/String;` 重排。

### 3. 取得 `FontRenderer`：两条路径，都不需要 access widener

```sh
javap -p -s -classpath "$JAR" net.minecraft.GuiScreen
javap -p -s -classpath "$JAR" net.minecraft.Minecraft
javap -p -c -classpath "$JAR" net.minecraft.GuiScreen     # setWorldAndResolution
```

| owner | 成员 | descriptor | access |
|---|---|---|---|
| `net/minecraft/GuiScreen` | `fontRenderer` | `Lnet/minecraft/FontRenderer;` | `protected` |
| `net/minecraft/GuiScreen` | `mc` | `Lnet/minecraft/Minecraft;` | `protected` |
| `net/minecraft/GuiScreen` | `width` / `height` | `I` | `public` |
| `net/minecraft/Minecraft` | `fontRenderer` | `Lnet/minecraft/FontRenderer;` | `public`（实例字段） |
| `net/minecraft/Minecraft` | `getMinecraft()` | `()Lnet/minecraft/Minecraft;` | `public static` |
| `net/minecraft/Minecraft` | `theMinecraft` | `Lnet/minecraft/Minecraft;` | `public static` |
| `net/minecraft/Minecraft` | `displayWidth` / `displayHeight` | `I` | `public` |
| `net/minecraft/Minecraft` | `gameSettings` | `Lnet/minecraft/GameSettings;` | `public` |

选哪条取决于实现类落在哪：`GuiScreen` 子类内部直接用 `protected fontRenderer`；独立的 platform 类则走全 public 的 `Minecraft.getMinecraft().fontRenderer`。**两条都无需新增 access widener 项**（对照本文 §Access Widener 状态：目前只开了 `SaveHandler.getWorldDirectory`）。

`GuiScreen.fontRenderer` 的来源已核实：`setWorldAndResolution(Lnet/minecraft/Minecraft;II)V` 内 `fontRenderer = mc.fontRenderer`，同时 `width = arg1`、`height = arg2`。

**坐标空间因此闭合到 `CanvasDrawTarget` 的契约上。** `Minecraft.displayGuiScreen` 的字节码链：`new ScaledResolution(gameSettings, displayWidth, displayHeight)` → `getScaledWidth()` / `getScaledHeight()` → `GuiScreen.setWorldAndResolution(this, scaledW, scaledH)`。所以 `GuiScreen.width/height` **就是 scaled GUI 空间**的尺寸，与 `CanvasDrawTarget` 声明的「platform 的 scaled GUI 空间、y 向下、原点屏幕左上」一致。

### 4. 裁剪：BLOCKER —— MITE 全 jar 无任何 scissor 设施，必须自建

**证据（含正对照，见上文「方法学」）：`glScissor` 在整个 mapped jar 中 0 命中。** 唯一名字相关的两个类与 2D 无关：

```sh
javap -p -s -classpath "$JAR" net.minecraft.ClippingHelper net.minecraft.ClippingHelperImpl
```

`ClippingHelper` 的字段是 `frustum[][]`、`projectionMatrix[]`、`modelviewMatrix[]`、`clippingMatrix[]` 及 `frustum_0_0`…—— 是**视锥剔除**（frustum culling），不是 GUI 裁剪。

**结论：没有可复用的平台 helper。`beginClip`/`endClip` 必须自己实现 GL scissor 并自带嵌套栈**——这与 `CanvasDrawTarget#endClip` javadoc 要求的「恢复外层 scope 而不是直接关掉裁剪」正好对应。以下逐项确认自建所需的每块料都在。

**GL 侧**（LWJGL，非游戏 jar）：

```sh
GL2=$(find ~/.gradle/caches/modules-2/files-2.1/org.lwjgl.lwjgl/lwjgl -name 'lwjgl-2*.jar' | grep -v sources | grep -v natives | head -1)
javap -p -s -classpath "$GL2" org.lwjgl.opengl.GL11 | grep -A2 -E 'glScissor|glGetFloat|glEnable\(|glDisable\('
javap -constants -classpath "$GL2" org.lwjgl.opengl.GL11 | grep -E 'GL_SCISSOR_TEST|GL_SCISSOR_BOX|GL_MODELVIEW_MATRIX'
```

`glScissor(IIII)V`、`glEnable(I)V`、`glDisable(I)V`、`glGetFloat(ILjava/nio/FloatBuffer;)V` 全为 `public static`；常量 `GL_SCISSOR_TEST=3089`、`GL_SCISSOR_BOX=3088`、`GL_MODELVIEW_MATRIX=2982`。2.9.1-nightly 与 2.9.4-nightly 两份缓存 jar 上结果一致。

**缩放侧**：`net/minecraft/ScaledResolution`，全 `public`：

```sh
javap -p -s -classpath "$JAR" net.minecraft.ScaledResolution
javap -p -c -classpath "$JAR" net.minecraft.ScaledResolution     # scaleFactor 算法
```

| 成员 | descriptor |
|---|---|
| 构造器 | `(Lnet/minecraft/GameSettings;II)V` |
| `getScaledWidth` / `getScaledHeight` | `()I` |
| `getScaledWidth_double` / `getScaledHeight_double` | `()D` |
| `getScaleFactor` | `()I` |

**构造器首参是 `GameSettings`，不是 `Minecraft`**（1.7.10 是 `Minecraft`）——这是上游代码不能逐字复用的第一处，见第 6 项。

`scaleFactor` 算法（字节码逐句）：置 1 → 读 `GameSettings.guiScale`（`public int`），为 0（auto）则当作 1000 → `while (scaleFactor < guiScale && scaledWidth/(scaleFactor+1) >= 320 && scaledHeight/(scaleFactor+1) >= 240) scaleFactor++` → `scaledWidthD = scaledWidth/scaleFactor`，再 `MathHelper.ceiling_double_int` 回写 `scaledWidth`/`scaledHeight`。

**MITE 没有 unicode 修正分支**：构造器在两次 ceiling 后即 `return`（1.7.10 有 `if (mc.isUnicode() && scaleFactor % 2 != 0 && scaleFactor != 1) scaleFactor--`）。且 `javap -p net.minecraft.Minecraft | grep -ic isUnicode` = **0**，`Minecraft` 根本没有 `isUnicode()`。移植 scissor 算术时**不要**照搬那一步。

**运行时链接的是 LWJGL 2，这点有决定性字节码证据：**

```sh
javap -p -c -classpath "$JAR" net.minecraft.ClippingHelperImpl | grep -E 'GL11\.'
```

游戏自己调用 `org/lwjgl/opengl/GL11.glGetFloat:(ILjava/nio/FloatBuffer;)V`。**该签名在 LWJGL 3.4.1 中不存在**（3.x 只有 `glGetFloatv(ILjava/nio/FloatBuffer;)V` 与 `glGetFloat(I)F`），故运行时必须提供 LWJGL 2。与版本清单相互吻合：

```sh
python3 -c "import json;d=json.load(open('$HOME/.gradle/caches/fml-loom/1.6.4-MITE/minecraft-info.json'));[print(l['name']) for l in d['libraries'] if 'lwjgl' in l['name'].lower()]"
```

只声明 `org.lwjgl.lwjgl:lwjgl:2.9.0`、`lwjgl_util:2.9.0`、`lwjgl-platform:2.9.0` 及同名 `2.9.1-nightly-20130708-debug3`，**无任何 3.x**。缓存里的 `lwjgl3ify 3.0.10` 与 `org.lwjgl:*:3.4.1` 来自本机其他工程：本项目 `build.gradle` 未声明，`RustedIronCore` 与 `ManyLib` 的 pom 依赖也只有 FishModLoader / PinIn-Lib / fabric-loader，均不引入它。

**可绕开 `lwjgl_util` 的 `Matrix4f`。** 上游用 `org.lwjgl.util.vector.Matrix4f` 承接 MODELVIEW 矩阵；它在 lwjgl_util 2.9.1/2.9.4 里都有（`org/lwjgl/util/vector/Matrix4f.class`），但**在 LWJGL 3.4.1 里不存在**，且**游戏 jar 自身零引用** `org/lwjgl/util/vector`（同批 grep，与正对照同法），所以「它在 mod 编译 classpath 上」这点未被字节码证明。不必赌：

```sh
L2U=$(find ~/.gradle/caches/modules-2/files-2.1/org.lwjgl.lwjgl/lwjgl_util -name 'lwjgl_util-2*.jar' | grep -v sources | head -1)
javap -p -c -classpath "$L2U" org.lwjgl.util.vector.Matrix4f    # load(FloatBuffer) 的索引顺序
```

`load(Ljava/nio/FloatBuffer;)Lorg/lwjgl/util/vector/Matrix;`（注意返回 `Matrix` 而非 `Matrix4f`）用相对 `get()` 顺序读入，索引映射逐条确认为 `0→m00, 1→m01, 2→m02, 3→m03, 4→m10, 5→m11, …, 12→m30, 13→m31, 14→m32, 15→m33`。故上游用到的四个量等价于 `buf.get(0)=m00`、`buf.get(5)=m11`、`buf.get(12)=m30`、`buf.get(13)=m31`，**直接读 FloatBuffer 即可，无需 `Matrix4f`**。

缓冲区分配也有游戏内现成路径，可替代 `org.lwjgl.BufferUtils`：`net/minecraft/GLAllocation.createDirectFloatBuffer` 为 `public static (I)Ljava/nio/FloatBuffer;`（`ClippingHelperImpl` 正是用它）。

### 5. Tessellator：可用，但 `fillRectangle` 目前不需要它

```sh
javap -p -s -classpath "$JAR" net.minecraft.Tessellator
javap -p -s -classpath "$JAR" net.minecraft.OpenGlHelper
```

owner `net/minecraft/Tessellator`，本批用到的成员全 `public`：

| 成员 | descriptor | 备注 |
|---|---|---|
| `instance` | `Lnet/minecraft/Tessellator;` | `public static` 单例 |
| `startDrawingQuads` | `()V` | `public final` |
| `addVertex` | `(DDD)V` | |
| `addVertexWithUV` | `(DDDDD)V` | `public final` |
| `draw` | `()I` | |
| `setColorRGBA_F` | `(FFFF)V` | 可代 `glColor4f` |
| `setColorRGBA` | `(IIII)V` | |
| `setColorOpaque_F` | `(FFF)V` / `setColorOpaque(III)V` / `setColorOpaque_I(I)V` | |

1.6.4 是立即模式，**没有** 1.9+ 的 `VertexBuffer`/`BufferBuilder`；`Tessellator` 就是唯一的顶点缓冲类型。而 `Gui.drawRect` 本身已是它的薄封装（第 1 项字节码里可见 `Tessellator.instance` → `startDrawingQuads` → 4×`addVertex(DDD)` → `draw`），所以 `fillRectangle` **无须**直接碰 Tessellator。只有两种情形才需要绕开 `drawRect`：需要非零 z 深度（`drawRect` 恒 z=0），或需要逐顶点颜色（渐变）。两者都不在 `CanvasDrawTarget` 当前的四个操作里。

**顺带记一处 API 缺口**：MITE 的 `net/minecraft/OpenGlHelper` 只有 `defaultTexUnit`、`lightmapTexUnit`、`initializeTextures()V`、`setActiveTexture(I)V`、`setClientActiveTexture(I)V`、`setLightmapTextureCoords(IFF)V`、`restorePreviousLightmapTextureCoords()V`，**没有 `glBlendFunc`**。上游 `RenderUtils.drawColoredRect`（`RenderUtils.java:438`）与 `drawGradientRect`（`:1370`）都调 `OpenGlHelper.glBlendFunc(int,int,int,int)`，将来若要移植这两个方法，得换成 `GL11.glBlendFunc(II)V`。

### 6. 上游 `RenderUtils` 的 scissor 算术能否逐字复用：不能，但核心几何可以

上游实现在 `BetterQuesting-master/src/main/java/betterquesting/api/utils/RenderUtils.java`：`startScissor` 在 `:455-498`，`endScissor` 在 `:503-512`，共用 `private static final Stack<IGuiRect> scissorStack`（`:47`）。

**四处必须改写**（都由上文字节码事实直接推出）：

| 上游行 | 上游写法 | MITE 事实 |
|---|---|---|
| `:462` | `new ScaledResolution(mc, mc.displayWidth, mc.displayHeight)` | 构造器是 `(GameSettings,II)V`，须传 `mc.gameSettings` |
| `:12-28` | `net.minecraft.client.gui.ScaledResolution` 等 1.7.10 包路径 | MITE 是扁平 `net.minecraft.*` |
| `:469-473` | `BufferUtils.createFloatBuffer(16)` + `Matrix4f.load(fb)` | `Matrix4f` 未证在编译 classpath 上；改用 `GLAllocation.createDirectFloatBuffer(16)` 并按索引 0/5/12/13 直读 |
| `:476-480` | BQ 自有 `GuiRectangle`/`IGuiRect` | 本移植没有这两个类型 |

**`:470` 的 `GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, fb)` 在 LWJGL 2 上成立**（游戏自己就这么调，见第 4 项），但**若哪天运行时换成 LWJGL 3 就会断**，因为 3.x 只有 `glGetFloatv`。记下来以免误判为「上游写错了」。

**核心几何算术本身是版本无关的，可以照搬**（`:477-480`）：

```text
sx = (int)(rect.x * f * m00 + m30 * f)
sy = (scaledHeight - (int)((rect.y + rect.h) * m11 + m31)) * f
sw = (int)(rect.w * f * m00)
sh = (int)(rect.h * f * m11)
```

其中 `f = ScaledResolution.getScaleFactor()`。三个要点与 MITE 事实一致：`glScissor` 不受 `glScale`/`glTranslate` 影响故须自行换算；y 轴要用 `getScaledHeight()` 翻转（GL 原点在左下，`CanvasDrawTarget` 原点在左上）；尺寸要乘 `scaleFactor` 回到设备像素。嵌套时与父框求交并把宽高 `Math.max(0, ...)` 夹到非负（`:484-489`）也应保留——负值会触发 GL 错误。

**两处不要照搬的判断：**

- **scissor 框不能用 `CanvasRect` 承载。** 它按设备像素计算（乘了 `scaleFactor`），高分屏下可以轻易超过 `CanvasRect.MAX_COORDINATE = 16384`（见 `docs/handoff.md` §12.3）。这与 §12.4 那次「投影裁剪越界几何」是同一类坑的另一侧。
- **`:456` 的 255 层嵌套上限是上游的设计选择，不是硬件限制。** `CanvasRenderAdapter` 当前每次绘制最多开一个 scope（§12.3），所需深度远低于此。

顺带（不影响本移植，但避免将来照抄）：`RenderUtils.drawHighlightBox`（`:392-397`）的两个交换条件写反了（`if (left < right) swap` 之后 `left > right`）。在 vanilla 路径上无害，因为 `Gui.drawRect` 内建归一化，但它不是可参考的实现。

### 本批结论汇总：四个操作各自的落点

| `CanvasDrawTarget` 操作 | 平台落点 | 状态 |
|---|---|---|
| `fillRectangle(x,y,w,h,argb)` | `Gui.drawRect(x, y, x+w, y+h, argb)`，`(IIIII)V` `public static` | 可用；须角点换算；ARGB 直通；忽略 zLevel；改写 blend 状态 |
| `drawText(x,y,text,argb)` | `FontRenderer.drawString(text, x, y, argb)`，`(Ljava/lang/String;III)I` `public` | 可用；**alpha < 4 被强制不透明**，与填充不对称 |
| `beginClip` / `endClip` | 无平台设施 | **BLOCKER**：须自建 `GL11.glScissor` + 嵌套栈 + `ScaledResolution` 换算 |

### 仍然只能靠运行时确认的

**不要把下面任何一条写成已完成**（与 `docs/handoff.md` §12.6 的缺口清单叠加）：

- **像素级性质全部未观察**：scissor 是否真的挡住字形、缩放下有无半像素缝、`drawRect` 的半开区间是否精确落在像素边界。
- **`Gui.drawRect` 结尾 `glDisable(GL_BLEND)` 的可见后果**：字节码只证明状态被改写，对后续文本/物品绘制的实际影响未观察。接线 `CanvasDrawTarget` 前应先看一眼。
- **构建实际解析到 2.9.1 还是 2.9.4**：本批只证明两者 API 面一致且都满足需求，未确定 resolved 版本；`lwjgl_util` 是否在 mod 编译 classpath 上同样未证（已给出不依赖它的写法）。
- **ManyLib 2.3.1 的 required mixin 覆盖 `GuiScreen` 与 `Minecraft`**（见本文 §ManyLib 2.3.1 专服风险）。它们是否改动绘制或分辨率路径，本批未检查。
- **本批是纯只读探针**：没有改 `src/`，没跑测试（基线不变，仍为 `docs/handoff.md` §12.5 记录的 `tests=1360, failures=0, errors=0, skipped=0`），也未过硬规则第 6 条的异源审核。

## 阶段 10 第一片任务书物品、配方与命令方块

取证版本为 1.6.4-MITE、FishModLoader 3.4.2、RustedIronCore 1.5.0。下表的命令在设置以下变量后运行。

```sh
mite_jar="$(find ~/.gradle/caches/fml-loom/minecraftMaven \
  -path '*/minecraft-merged-empty-intermediate/*' -name '*.jar' \
  -printf '%T@ %p\n' | sort -nr | head -1 | cut -d' ' -f2-)"
fml_jar="$(find ~/.gradle/caches/modules-2/files-2.1 -name 'FishModLoader-3.4.2.jar' -print -quit)"
ric_jar="$(find ~/.gradle/caches/modules-2/files-2.1 -name 'RustedIronCore-1.5.0.jar' -print -quit)"
```

| 探针 | 结论 | 实际用法或替代路径 | 证据命令 |
|---|---|---|---|
| `MinecraftRegistry` 显式物品注册 | 存在。三个参数的 `registerItem(String, String, Item)` 设置贴图、非本地化名称及 FML 命名空间。两个参数的重载用同一个字符串作贴图和名称。`initAutoItemRegister()` 只置位 `autoItemRegister`。 | Fish 也提供 `ItemRegistryEvent.register`。物品构造器写入 `Item.itemsList[256 + id]`，FML 的 `IdUtil.getNextItemID()` 给出构造参数。 | `javap -p -c -v -classpath "$ric_jar" huix.glacier.api.registry.MinecraftRegistry`；`javap -p -c -classpath "$fml_jar" net.xiaoyu233.fml.reload.event.ItemRegistryEvent net.xiaoyu233.fml.reload.utils.IdUtil`；`javap -p -c -classpath "$mite_jar" net.minecraft.Item` |
| 命名空间 ID 查找 | 存在。上述 `MinecraftRegistry.registerItem` 的字节码没有写同步注册表，`GlacierItems` 的初始扫描以 `Item.getUnlocalizedName()` 作 key。 | 配方事件中用 `RegistryRemapper.getRegistryRemapper(RegistryIds.ITEMS)` 取得同步表，按实际 `itemID` 和 `Identifier("betterquesting:quest_book")` 登记。同一键可由 `RegistryHelper.getItem` 与项目的 `MiteItemLookup.findTaskItem` 解析。 | `javap -p -c -classpath "$ric_jar" huix.glacier.registry.GlacierItems huix.glacier.registry.util.SimpleRegistry huix.glacier.api.registry.sync.RegistryHelperImpl huix.glacier.api.registry.sync.remappers.RegistryRemapper` |
| 合成注册 | 存在。MITE 的 `CraftingManager.addShapelessRecipe(ItemStack, boolean, Object...)` 为包可见，接收 `ItemStack`、`Item` 或 `Block` 输入。 | RIC 的 `Handlers.Crafting` 发布 `CraftingRecipeRegisterEvent`，其 `registerShapelessRecipe(ItemStack, boolean, Object...)` 在 `CraftingManager` 构造及排序时写入。Fish 的 `RecipeRegistryEvent` 也有同名 API，在 `RecipesMITE.addCraftingRecipes` 注入处消费。数据驱动加载与进世界后热重载未验证。 | `javap -p -c -s -classpath "$mite_jar" net.minecraft.CraftingManager net.minecraft.ShapelessRecipes`；`javap -p -c -v -classpath "$ric_jar" moddedmite.rustedironcore.api.event.events.CraftingRecipeRegisterEvent moddedmite.rustedironcore.mixin.util.CraftingManagerMixin`；`javap -p -c -v -classpath "$fml_jar" net.xiaoyu233.fml.reload.event.RecipeRegistryEvent net.xiaoyu233.fml.reload.transform.registry.ItemBlockRecipeRegistryMixin` |
| 物品右键 | 存在。实际签名为 `Item.onItemRightClick(EntityPlayer, float, boolean)Z`，由 `EntityPlayer.onPlayerRightClickChecked` 的分支调用，返回 `true` 选择该动作。 | 客户端通过 `Entity.onClient()` 判侧，调用与 B 键共用的打开入口。服务端接受该动作且无需 GUI。 | `javap -p -c -s -classpath "$mite_jar" net.minecraft.Item net.minecraft.Entity net.minecraft.EntityPlayer net.minecraft.Minecraft net.minecraft.NetServerHandler` |
| `getShareTag` | 存在，签名为 `Item.getShareTag()Z`。它控制 `Packet.writeItemStack` 的 NBT 写入。 | GUI 使用物品右键钩子。 | `javap -p -c -s -classpath "$mite_jar" net.minecraft.Item net.minecraft.Packet` |
| 命令方块 | 存在。`BlockCommandBlock(int)` 可用，`onBlockActivated(World,int,int,int,EntityPlayer,EnumFace,float,float,float)Z` 可覆写。 | `TileEntityCommandBlock.executeCommandOnPowered(World)I` 检查服务端和 `MinecraftServer.isCommandBlockEnabled()` 后调命令管理器。CB4BQ 的任务管理动作还需单独移植权限与参数处理，这一片只做探针。 | `javap -p -c -s -classpath "$mite_jar" net.minecraft.BlockCommandBlock net.minecraft.TileEntityCommandBlock net.minecraft.server.MinecraftServer` |

RIC 把 `IGameRegistry.onGameRegistry()` 接在 `StatList.initStats` 返回处，把 Item 同步表接在 `Item.<clinit>` 返回处。用 `javap -p -c -v -classpath "$ric_jar" huix.glacier.mixin.stat.StatListMixin moddedmite.rustedironcore.mixin.item.ItemMixin` 可核对。隔离专服的 `-Xlog:class+init` 中，`GlacierItems` 先于 `CraftingManager` 初始化。本片在 RIC 合成事件内登记物品并加入配方。

上游 `drethic.questbook` 的任务书使用独立贴图，右键在客户端打开任务界面。 [ItemQuestBook.java:20](../BetterQuesting-master/src/main/java/drethic/questbook/item/ItemQuestBook.java#L20) · [ItemQuestBook.java:35](../BetterQuesting-master/src/main/java/drethic/questbook/item/ItemQuestBook.java#L35)

## 阶段 7 硬核生命的死亡、重生和道具

Minecraft 签名取自 Loom 中间 jar。FishModLoader 3.4.2 及 RustedIronCore 1.5.0 的玩家事件覆盖登录，RIC 还覆盖登出。两者均未提供替代以下死亡与重生入口的玩家事件。用 `jar tf` 查看事件列表，再用 `javap -p -c -s` 核对对应类。

| 行为 | 字节码证据与接线 |
|---|---|
| 死亡 | `EntityLivingBase.attackEntityFrom(Damage)` 在判定致死后调用 `ServerPlayer.onDeath(DamageSource)V`。服务端玩家覆写该方法。方法体从广播死亡消息开始，随后处理 drop、统计与重生倒计时，内置服末尾保存。Mixin 在 HEAD 提交扣命，RETURN 应用踢出策略。 |
| 重生包 | `NetServerHandler.handleClientCommand(Packet205ClientCommand)V` 在 `forceRespawn == 1` 时先处理中转末地，再检查 `WorldInfo.isHardcoreModeEnabled()Z`。BQ 开启时，普通死亡在该调用点转入原生 `respawnPlayer`，由 BQ 策略接管零命判定。 |
| 重生实体 | `ServerConfigurationManager.respawnPlayer(ServerPlayer,int,boolean)ServerPlayer` 先移除旧实体，再创建新玩家并调用 `clonePlayer`。它保留 MITE 的营养状态，验证床位或选择初始出生点，校正碰撞位置，发出 `Packet9Respawn` 和位置，最后调用 `ServerPlayer.afterRespawn()V`。BQ 在 HEAD 校验生命，RETURN 对完成的重生发消息或进入旁观。 |
| 登录 | `NetLoginHandler` 调用 `allowUserToConnect(SocketAddress,String)String`，原判定通过后再核对生命。 `initializeConnectionToPlayer(INetworkManager,ServerPlayer)V` 中的 `Packet1Login` 第四个构造实参是原生硬核位。 `NetClientHandler.handleLogin` 将它传给 `WorldSettings`，`GuiGameOver.initGui` 据此选择重生按钮或离开／删档。BQ 启用时仅把这个登录实参设为 false。 |
| 旁观 | `EnumGameType` 提供 `NOT_SET`、`SURVIVAL`、`CREATIVE` 和 `ADVENTURE`。复用 `EntityPlayer.isGhost()Z` 对无敌、碰撞及 `EntityItem.onCollideWithPlayer` 拾取的判断。额外拦截 XP 拾取、脚步与方块碰撞回调。 `TcpConnection.readPacket/processReadPackets` 和 `MemoryConnection.processOrCachePacket/processReadPackets` 两条连接的即时及排队分发均检查旁观状态。 |
| 额外生命 | `EntityPlayer.onPlayerRightClickChecked` 走 `Item.onItemRightClick(EntityPlayer,float,boolean)Z`，使用服务端当前手持栈。 `ItemStack.writeToNBT(NBTTagCompound)NBTTagCompound` 将物品 tag 带入玩家、容器和掉落物存档，写入前为完整心形补序号。 |
| 管理命令 | RIC 的 `CommandRegisterEvent.register(ICommand)V` 注册 `bq_admin`。目标 jar 的 `ServerConfigurationManager.isPlayerOpped(String)Z` 实现是常量 false，`addOp(String)V` 是空方法，`DedicatedPlayerList.addOp` 调用该父类实现。玩家沿用任务编辑和代领奖入口的管理员判定，可在专服 `QuestEditors.txt` 授权。控制台与 RCON 走命令发送者权限。 |

上游的死亡扣命、复活消息和完整心形判定见各方法的行号。 [EventHandler.java:428](../BetterQuesting-master/src/main/java/betterquesting/handlers/EventHandler.java#L428) · [EventHandler.java:471](../BetterQuesting-master/src/main/java/betterquesting/handlers/EventHandler.java#L471) · [ItemExtraLife.java:52](../BetterQuesting-master/src/main/java/betterquesting/items/ItemExtraLife.java#L52)

上游的无序配方使用书和 `stickWood`。本片按需求使用书和纸。 [CraftQuestBook.java:13](../BetterQuesting-master/src/main/java/drethic/questbook/crafting/CraftQuestBook.java#L13)

CB4BQ 定义了四个命令方块，例如 `BlockDLB` 在服务端右键时调用默认库加载动作。 [CB4BQ.java:21](../BetterQuesting-master/src/main/java/lokko12/CB4BQ/CB4BQ.java#L21) · [BlockDLB.java:21](../BetterQuesting-master/src/main/java/lokko12/CB4BQ/BlockDLB.java#L21)

## 阶段 10 第二片命令分发与来源校验

| 路径 | Loom 中间 jar 的字节码证据 |
|---|---|
| 红石触发 | `BlockCommandBlock.onNeighborBlockChange` 检查上升沿并调用 `World.scheduleBlockUpdate`。 `updateTick` 取对应 TileEntity，调用 `executeCommandOnPowered(World)I` 并将整数结果写入比较器信号。 |
| 发送者 | `TileEntityCommandBlock.executeCommandOnPowered` 将 TileEntity 自身作为 `ICommandSender` 调用 `ICommandManager.executeCommand`。 `getEntityWorld` 返回 TileEntity 的世界。 `sendChatToPlayer` 是空方法，因此语法错误通过服务端日志给出。 |
| 旧分发器 | `CommandHandler.executeCommand(ICommandSender,String,boolean)I` 的第三参数可跳过命令权限回调。因此 `canCommandSenderUseCommand` 与 `processCommand` 共用来源校验。 |
| OP | `ServerPlayer.canCommandSenderUseCommand` 在开发模式直接返回 true。使用 `ServerConfigurationManager.isPlayerOpped` 判定 OP，R196 中该方法返回常量 false。 |

用 `javap -p -c -s -classpath "$mite_jar" net.minecraft.BlockCommandBlock net.minecraft.TileEntityCommandBlock net.minecraft.CommandHandler net.minecraft.ServerPlayer net.minecraft.ServerConfigurationManager` 核对。命令方块的两次原生红石触发和及时落盘已在 Mac 专服复现。 [handoff.md](handoff.md#132-命令方块的任务进度)

## Mac GUI 鼠标事件注入

用 `javap` 检查命名的 Loom intermediate jar、载体的 LWJGL 2.9.0 和 ManyLib 2.3.1。此次 MITE jar 为 `2090413589-v2`，SHA-256 为 `5d5e155127dbfbf6b11d75252f1169ba3ef509e09b075cda02f78d18c32560f4`。Mac 客户端报告 LWJGL `2.9.1`，其缓存中的 `lwjgl-2.9.1-nightly-20130708-debug3.jar` 也经 `javap` 核对，具有同样的缓冲区和 22 字节记录布局。Mac jar 的 SHA-256 为 `bcbde6d5b13a71516be42ffa0405cbf43f5e32a9136ea2ab21b8455443ff3074`。

```sh
cache="$HOME/.gradle/caches"
mite_jar=$(find "$cache/fml-loom/minecraftMaven" -name '*.jar' -path '*/minecraft-merged-empty-intermediate/*' \
  -printf '%T@ %p\n' | sort -nr | head -1 | cut -d' ' -f2-)
lwjgl_jar=$(find "$cache/modules-2/files-2.1/org.lwjgl.lwjgl/lwjgl/2.9.0" -name 'lwjgl-2.9.0.jar' -print -quit)
manylib_jar=$(find "$cache/modules-2/files-2.1/com.github.MinecraftIsTooEasy/ManyLib/2.3.1" -name 'ManyLib-2.3.1.jar' -print -quit)
javap -p -c -s -classpath "$mite_jar" net.minecraft.Minecraft net.minecraft.GuiScreen
javap -p -c -s -constants -classpath "$lwjgl_jar" org.lwjgl.input.Mouse org.lwjgl.opengl.MacOSXDisplay
javap -p -c -s -classpath "$manylib_jar" fi.dy.masa.malilib.event.InputEventHandler fi.dy.masa.malilib.mixin.GuiScreenMixin
```

在 Mac 缓存中用同一条 `javap` 命令检查 `lwjgl-2.9.1-nightly-20130708-debug3.jar`，并对 `org.lwjgl.Sys` 确认 `getVersion()Ljava/lang/String;` 返回 `2.9.1`。

| 入口 | 字节码所示行为 |
|---|---|
| MITE GUI 循环 | `Minecraft.runTick()V` 调 `sendInputToGui()V`，然后 `GuiScreen.handleInput()V` 在界面打开时由 `Mouse.next()Z` 驱动 `handleMouseInput()V`。 |
| MITE 按钮分发 | `handleMouseInput()V` 无事件参数。它从 `Mouse.getEventX/Y()I` 取显示坐标，按 GUI 与显示宽高之比缩放并翻转 Y 轴，再用 `getEventButton()I`、`getEventButtonState()Z` 调用 protected `mouseClicked(III)V` 和 `mouseMovedOrUp(III)V`。 |
| ManyLib | `InputEventHandler.onMouseClick(IIII)Z` 进入 `KeybindMulti.onKeyInputPre` 与热键判定。`GuiScreenMixin` 只有键盘转发。这个入口无法把鼠标按下或释放交给 BQ 面板。 |
| LWJGL | `Mouse.setCursorPosition(II)V` 只设置坐标。`Mouse.read()V` 将 OS 后端读取的事件追加到私有 `readBuffer:Ljava/nio/ByteBuffer;`。`Mouse.next()Z` 从该缓冲区解析 `EVENT_SIZE = 22` 的记录，布局为按钮 byte、按下状态 byte、X/Y/滚轮 int、时间 long。未抓取鼠标时，X/Y 是绝对显示坐标。 |

可在客户端线程向 `readBuffer` 追加成对记录，由原有 `Mouse.next()` 和界面分发循环消费。该入口依赖 LWJGL 2 的私有布局，取证代码只在显式任务中加载。注入点位于 macOS 原生事件采集之后。Mac 真机的点击与领取结果见交接记录。 [QuestClickEvidence.java](../src/guiEvidence/java/com/github/postyizhan/betterquesting/evidence/QuestClickEvidence.java) [handoff.md](handoff.md#12188-mac-真机点节点与领奖)
