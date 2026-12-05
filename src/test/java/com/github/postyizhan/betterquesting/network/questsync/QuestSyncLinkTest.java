package com.github.postyizhan.betterquesting.network.questsync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragmentCodec;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.Packet250CustomPayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 任务同步的端到端只读链路：请求 → 服务端 responder 回包 → 客户端 session 应用。
 *
 * <p>链路走 RIC 的真实注册表（{@code PacketReader.serverReaders} / {@code clientReaders}），
 * 而不是手工调 codec：每个 Packet 都真的经 {@code toVanilla().data} 取字节、
 * supplier {@code readPacket} 读、{@code apply} 派发，接线层需要的形状在这里就已经成立。</p>
 *
 * <p>取包内字节用 {@code packet.toVanilla().data}，与 {@code QuestSyncTransportPacketsTest}
 * 同口径（RIC 的 {@code PacketByteBuf.out} 不在本仓库源码里，无法核实其签名，故不使用）。
 * 两个 reader key 在每个测试前后都清掉，避免跨类污染。</p>
 */
class QuestSyncLinkTest {
    private static final String C2S_KEY = "betterquesting:qreq";
    private static final String S2C_KEY = "betterquesting:qsync";
    private static final UUID VIEWER = new UUID(7L, 700L);
    private static final UUID OTHER_PLAYER = new UUID(8L, 800L);
    private static final Object RECIPIENT = new Object();

    /** 40 × 2KiB 的 DESC 加上任务自身属性，足以超过单片上限。 */
    private static final int LARGE_QUEST_COUNT = 40;
    private static final String LARGE_DESC = "d".repeat(2048);

    private QuestDatabase serverDb;
    private QuestDatabase clientDb;
    private QuestSyncResponder responder;
    private QuestSyncClientSession session;
    private final List<Packet> sentPackets = new ArrayList<>();
    private QuestSyncClientSession.Outcome lastOutcome;

    @BeforeEach
    void setUp() {
        serverDb = new QuestDatabase();
        clientDb = new QuestDatabase();
        sentPackets.clear();
        session = new QuestSyncClientSession(clientDb, () -> false);
        // server receiver 收到的 player 就是 apply(null) 传入的 null；recipient 在本测试里不重要
        QuestSyncTransportPackets.registerServer((player, request) -> responder.receive(player, request));
        QuestSyncTransportPackets.registerClient((player, fragment) -> lastOutcome = session.accept(fragment));
        responder = new QuestSyncResponder(
            new QuestDatabaseQuestSyncSource(serverDb, QuestSyncLinkTest::viewerOf),
            (recipient, packet) -> sentPackets.add(packet));
    }

    @AfterEach
    void tearDown() {
        PacketReader.serverReaders.remove(C2S_KEY);
        PacketReader.clientReaders.remove(S2C_KEY);
        session.close();
    }

    // ───────── 端到端 ─────────

    /** 1. 单包：配置 + 进度经真实注册表往返，客户端出现两个任务、NAME 一致、viewer 已完成。 */
    @Test
    void singlePacketEndToEnd() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        serverDb.createNew(first).setProperty(NativeProps.NAME, "Alpha");
        serverDb.createNew(second).setProperty(NativeProps.NAME, "Beta");
        serverDb.get(first).setComplete(VIEWER, 1L);
        // 服务端确实存在另一个玩家的完成记录，这样「别人的进度没跟过来」才是可证伪的断言
        serverDb.get(first).setComplete(OTHER_PLAYER, 2L);

        int sent = send(new QuestSyncRequest(true, true, List.of()));

        assertEquals(1, sent);
        deliverAllToClient();
        assertEquals(2, clientDb.size());
        assertEquals("Alpha", clientDb.get(first).getProperty(NativeProps.NAME));
        assertEquals("Beta", clientDb.get(second).getProperty(NativeProps.NAME));
        assertTrue(clientDb.get(first).isComplete(VIEWER));
        assertFalse(clientDb.get(second).isComplete(VIEWER));
        // 只发观看者自己的进度：别人的完成状态不会跟着过来
        assertFalse(clientDb.get(first).isComplete(OTHER_PLAYER));
        assertEquals(Set.of(first), session.completedQuestIds(VIEWER));
    }

    @Test
    void globalCompletionShowsWithoutSendingTheOtherPlayersRecord() {
        UUID globalId = new UUID(0, 3);
        var global = serverDb.createNew(globalId);
        global.setProperty(NativeProps.GLOBAL, true);
        global.setComplete(OTHER_PLAYER, 1L);

        assertEquals(1, send(new QuestSyncRequest(true, true, List.of())));
        deliverAllToClient();
        assertEquals(Set.of(globalId), session.completedQuestIds(VIEWER));
        assertNull(clientDb.get(globalId).getCompletionInfo(OTHER_PLAYER));
        assertNull(clientDb.get(globalId).getCompletionInfo(VIEWER));

        global.resetUser(OTHER_PLAYER, true);
        sentPackets.clear();
        assertEquals(1, send(new QuestSyncRequest(false, true, List.of(globalId))));
        deliverAllToClient();
        assertTrue(session.completedQuestIds(VIEWER).isEmpty());
    }

    @Test
    void completionFallsBackToViewerProgressWithAnOlderServer() {
        UUID id = new UUID(0, 4);
        var quest = serverDb.createNew(id);
        quest.setComplete(VIEWER, 1L);
        responder = new QuestSyncResponder((request, recipient) -> QuestSyncPayload.of(
            List.of(new QuestSyncEntry(id, quest.writeToNBT(new NBTTagCompound()),
                quest.writeProgressToNBT(new NBTTagCompound(), List.of(VIEWER)))), true, false, false),
            (recipient, packet) -> sentPackets.add(packet));

        assertEquals(1, send(new QuestSyncRequest(true, true, List.of())));
        deliverAllToClient();
        assertEquals(Set.of(id), session.completedQuestIds(VIEWER));
    }

    /** 2. 多分片：40 个任务 × 2KiB DESC，总 NBT 超过单片上限；只有最后一片 APPLIED。 */
    @Test
    void multiFragmentEndToEnd() {
        List<UUID> ids = new ArrayList<>();
        for (int index = 0; index < LARGE_QUEST_COUNT; index++) {
            UUID id = UUID.randomUUID();
            ids.add(id);
            serverDb.createNew(id).setProperty(NativeProps.DESC, LARGE_DESC + "-" + index);
        }

        int sent = send(new QuestSyncRequest(true, false, List.of()));

        assertTrue(sent > 1, "40 × 2KiB DESC 应当被切成多片，实际 " + sent + " 片");
        int applied = 0;
        for (int index = 0; index < sent; index++) {
            QuestSyncClientSession.Outcome outcome = deliverToClient(sentPackets.get(index));
            if (index == sent - 1) {
                assertEquals(QuestSyncClientSession.Outcome.APPLIED, outcome);
                applied++;
            } else {
                assertEquals(QuestSyncClientSession.Outcome.PENDING, outcome);
            }
        }
        assertEquals(1, applied);
        assertEquals(LARGE_QUEST_COUNT, clientDb.size());
        for (int index = 0; index < ids.size(); index++) {
            assertEquals(LARGE_DESC + "-" + index, clientDb.get(ids.get(index)).getProperty(NativeProps.DESC));
        }
    }

    /** 3. merge=false：全库、仅配置 → 客户端先清库，服务端没有的任务消失。 */
    @Test
    void nonMergeFullSyncClearsStaleClientQuests() {
        UUID kept = UUID.randomUUID();
        UUID stale = UUID.randomUUID();
        serverDb.createNew(kept).setProperty(NativeProps.NAME, "Kept");
        clientDb.createNew(stale).setProperty(NativeProps.NAME, "Stale");

        int sent = send(new QuestSyncRequest(true, false, List.of(), false));

        assertEquals(1, sent);
        deliverAllToClient();
        assertEquals(1, clientDb.size());
        assertEquals("Kept", clientDb.get(kept).getProperty(NativeProps.NAME));
        assertFalse(clientDb.containsKey(stale), "merge=false 必须清掉服务端没有的任务");
    }

    /** 4. merge=true：限定到一个 ID → 只更新该任务，客户端其余任务保留。 */
    @Test
    void mergeSubsetSyncKeepsOtherClientQuests() {
        UUID target = UUID.randomUUID();
        UUID untouched = UUID.randomUUID();
        serverDb.createNew(target).setProperty(NativeProps.NAME, "Renamed on server");
        clientDb.createNew(target).setProperty(NativeProps.NAME, "Old name");
        clientDb.createNew(untouched).setProperty(NativeProps.NAME, "Local only");

        int sent = send(new QuestSyncRequest(true, false, List.of(target), true));

        assertEquals(1, sent);
        deliverAllToClient();
        assertEquals(2, clientDb.size());
        assertEquals("Renamed on server", clientDb.get(target).getProperty(NativeProps.NAME));
        assertEquals("Local only", clientDb.get(untouched).getProperty(NativeProps.NAME));
    }

    /** 5. 早退：两项都不请求 → responder 返回 0，客户端库完全不变。 */
    @Test
    void requestForNothingSendsNothingAndLeavesClientUntouched() {
        UUID local = UUID.randomUUID();
        serverDb.createNew(UUID.randomUUID()).setProperty(NativeProps.NAME, "Server");
        clientDb.createNew(local).setProperty(NativeProps.NAME, "Local");

        int sent = send(new QuestSyncRequest(false, false, List.of()));

        assertEquals(0, sent);
        assertTrue(sentPackets.isEmpty());
        deliverAllToClient();
        assertEquals(1, clientDb.size());
        assertEquals("Local", clientDb.get(local).getProperty(NativeProps.NAME));
    }

    /** 5b. 早退：显式空 ID 集同样一包不发（上游 {@code questIDs.isEmpty()} 分支）。 */
    @Test
    void explicitEmptyIdSetSendsNothing() {
        serverDb.createNew(UUID.randomUUID()).setProperty(NativeProps.NAME, "Server");

        assertEquals(0, send(new QuestSyncRequest(true, true, List.of(), true)));
        assertTrue(sentPackets.isEmpty());
    }

    /** 6. 身份缺失 fail-closed：viewer 解析不出来却要进度 → 一包不发；只请求配置仍放行。 */
    @Test
    void progressRequestWithoutResolvableViewerIsRefused() {
        UUID id = UUID.randomUUID();
        serverDb.createNew(id).setComplete(OTHER_PLAYER, 5L);
        clientDb.createNew(UUID.randomUUID()).setProperty(NativeProps.NAME, "Local");
        responder = new QuestSyncResponder(
            new QuestDatabaseQuestSyncSource(serverDb),
            (recipient, packet) -> sentPackets.add(packet));

        assertEquals(0, send(new QuestSyncRequest(false, true, List.of())));
        assertEquals(0, send(new QuestSyncRequest(true, true, List.of())));
        assertTrue(sentPackets.isEmpty());
        deliverAllToClient();
        assertEquals(1, clientDb.size());
        assertFalse(clientDb.containsKey(id));

        // 对照：同一身份下仅请求配置仍然放行，因为配置本来就发给所有人。
        // 这是全库配置同步（merge=false），客户端先清库，所以只剩服务端那一个任务。
        assertEquals(1, send(new QuestSyncRequest(true, false, List.of())));
        deliverAllToClient();
        assertEquals(1, clientDb.size());
        assertFalse(clientDb.get(id).isComplete(OTHER_PLAYER));
    }

    /**
     * 7a. 坏分片：把正文第一位翻掉。判据是「codec 放行、NBT 解码失败」：
     * 帧头（29 字节）原封不动，所以长度与元数据校验都通过，client reader 读出的是合法分片；
     * 但正文根类型字节被改坏，重组后 {@code BoundedNbtWireCodec.decode} 返回 empty → REJECTED。
     * 客户端库不变。
     */
    @Test
    void corruptedFragmentBodyIsRejectedOnDecode() {
        UUID serverQuest = UUID.randomUUID();
        serverDb.createNew(serverQuest).setProperty(NativeProps.NAME, "Server");
        UUID local = UUID.randomUUID();
        clientDb.createNew(local).setProperty(NativeProps.NAME, "Local");

        assertEquals(1, send(new QuestSyncRequest(true, false, List.of())));
        byte[] frame = packetBytes(sentPackets.get(0));
        frame[QuestingFragmentCodec.HEADER_BYTES] ^= (byte) 0x01;

        Packet inbound = clientSupplier().readPacket(bufferOf(frame));

        assertFalse(QuestSyncTransportPackets.isRejected(inbound), "帧头完好，codec 层应放行");
        inbound.apply(null);
        assertEquals(QuestSyncClientSession.Outcome.REJECTED, lastOutcome);
        assertEquals(1, clientDb.size());
        assertNull(clientDb.get(serverQuest));
    }

    /**
     * 7b. 坏分片：合法帧，但元数据与已激活的传输冲突。判据是「过了 codec、被 assembler 拒」：
     * 先喂多片回包的第一片激活传输，再喂一个 transferId 相同、fragmentCount 却不同（-1）的
     * 手工帧。codec 只校验单帧自身的一致性，所以放行；assembler 比对活跃状态后判
     * METADATA_MISMATCH 并作废整个传输。此后把真正的剩余分片喂完也不会应用。
     */
    @Test
    void conflictingFragmentMetadataIsRejectedByTheAssembler() {
        fillLarge(serverDb);
        UUID local = UUID.randomUUID();
        clientDb.createNew(local).setProperty(NativeProps.NAME, "Local");
        int sent = send(new QuestSyncRequest(true, false, List.of()));
        assertTrue(sent > 1);

        assertEquals(QuestSyncClientSession.Outcome.PENDING, deliverToClient(sentPackets.get(0)));

        QuestingFragment first = QuestSyncTransportPackets.extractFragment(sentPackets.get(0)).orElseThrow();
        // 伪造一个「自洽的单片传输」：transferId 相同，但 count=1、totalLength=正文长度。
        // QuestingFragmentCodec 会放行（元数据自身合法），真正拦截它的是 assembler 的
        // METADATA_MISMATCH（已开始的传输声明了 N 片，后到的帧却声称只有 1 片）。
        QuestingFragment forged = new QuestingFragment(
            first.transferId(), first.bytes().length, 0, 1, first.bytes());
        Packet inbound = clientSupplier().readPacket(
            bufferOf(QuestSyncTransportPackets.FRAGMENT_CODEC.encode(forged)));

        assertFalse(QuestSyncTransportPackets.isRejected(inbound), "单帧自身一致，codec 层应放行");
        inbound.apply(null);
        assertEquals(QuestSyncClientSession.Outcome.REJECTED, lastOutcome);

        // 传输已被作废且 transferId 进了 retired 名单：真正的分片再来也不会重新激活
        for (int index = 1; index < sent; index++) {
            assertEquals(QuestSyncClientSession.Outcome.REJECTED, deliverToClient(sentPackets.get(index)));
        }
        assertEquals(1, clientDb.size());
        assertEquals("Local", clientDb.get(local).getProperty(NativeProps.NAME));
    }

    /**
     * 7c. 坏分片：交换两片的正文。每片帧头都合法、总字节数也对得上，所以 assembler 会
     * 判「完成」并交出字节；但拼出来的 NBT 是乱的，解码失败 → REJECTED，而不是 APPLIED。
     */
    @Test
    void swappedFragmentBodiesCompleteButFailToDecode() {
        fillLarge(serverDb);
        int sent = send(new QuestSyncRequest(true, false, List.of()));
        assertTrue(sent > 1);

        int nonPending = 0;
        for (int index = 0; index < sent; index++) {
            QuestingFragment fragment =
                QuestSyncTransportPackets.extractFragment(sentPackets.get(index)).orElseThrow();
            int partner = (index == 0) ? 1 : (index == 1 ? 0 : index);
            QuestingFragment source =
                QuestSyncTransportPackets.extractFragment(sentPackets.get(partner)).orElseThrow();
            byte[] frame = QuestSyncTransportPackets.FRAGMENT_CODEC.encode(new QuestingFragment(
                fragment.transferId(), fragment.totalLength(),
                fragment.fragmentIndex(), fragment.fragmentCount(), source.bytes()));
            QuestSyncClientSession.Outcome outcome = deliverFrame(frame);
            if (outcome != QuestSyncClientSession.Outcome.PENDING) {
                nonPending++;
                assertEquals(QuestSyncClientSession.Outcome.REJECTED, outcome);
            }
        }

        assertEquals(1, nonPending, "只有凑齐那一片会给出终局结果");
        assertTrue(clientDb.isEmpty());
    }

    /** 8. 分片超限：9 × 1MiB byte array 超过整条回包上限 → s2c 返回空 list，什么都不发。 */
    @Test
    void overTransferPayloadSendsNothing() {
        // 每个 1_048_576 字节的数组都恰好压在 maxByteArrayLength 上（不超数组上限），
        // 拒绝发生在字节总量：累计 serializedBytes 超过 PAYLOAD_LIMITS.maxSerializedBytes
        // （= MAX_TRANSFER_BYTES = 8MiB），由 NbtBounds 在编码前拦下
        int chunk = QuestSyncTransportPackets.PAYLOAD_LIMITS.maxByteArrayLength();
        List<QuestSyncEntry> entries = new ArrayList<>();
        for (int index = 0; index < 9; index++) {
            NBTTagCompound config = new NBTTagCompound();
            config.setByteArray("blob", new byte[chunk]);
            entries.add(new QuestSyncEntry(new UUID(index, index), config, null));
        }

        assertTrue(QuestSyncTransportPackets.s2c(QuestSyncPayload.fromWire(entries, true, false)).isEmpty());
        // 对照：同一形状但总量在上限之内（1 个数组）就能发出去
        assertTrue(QuestSyncTransportPackets.s2c(QuestSyncPayload.fromWire(
            List.of(entries.get(0)), true, false)).size() > 0);
    }

    // ───────── applier 单元 ─────────

    /** 9a. merge=false + 空 entries → 清库。 */
    @Test
    void applierClearsOnNonMergeWithEmptyEntries() {
        clientDb.createNew(UUID.randomUUID());
        clientDb.createNew(UUID.randomUUID());

        int applied = QuestSyncApplier.apply(
            QuestSyncPayload.fromWire(List.of(), false, false), clientDb, false);

        assertEquals(0, applied);
        assertTrue(clientDb.isEmpty());
    }

    /** 9b. merge=true + 空 entries → 不动。 */
    @Test
    void applierLeavesDatabaseAloneOnMergeWithEmptyEntries() {
        UUID id = UUID.randomUUID();
        clientDb.createNew(id);

        int applied = QuestSyncApplier.apply(
            QuestSyncPayload.fromWire(List.of(), true, false), clientDb, false);

        assertEquals(0, applied);
        assertEquals(1, clientDb.size());
        assertNotNull(clientDb.get(id));
    }

    /** 9c. 只带进度的元素在客户端任务不存在时被跳过，不创建「只有进度」的任务。 */
    @Test
    void applierSkipsProgressForUnknownQuest() {
        UUID missing = UUID.randomUUID();

        int applied = QuestSyncApplier.apply(QuestSyncPayload.fromWire(
            List.of(new QuestSyncEntry(missing, null, emptyProgress())), true, false), clientDb, false);

        assertEquals(0, applied);
        assertTrue(clientDb.isEmpty());
    }

    /** 9d. null 参数 → NPE。 */
    @Test
    void applierRejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> QuestSyncApplier.apply(null, clientDb, false));
        assertThrows(NullPointerException.class,
            () -> QuestSyncApplier.apply(QuestSyncPayload.fromWire(List.of(), true, false), null, false));
    }

    /**
     * 10. resetCompletion=true → mergesProgress=false → 空进度清掉完成状态。
     *
     * <p>判据来自 {@code QuestInstance.readProgressFromNBT}（QuestInstance.java:677-695）：
     * {@code !merge} 时先 {@code completeUsers.clear()} 再读列表，所以一份空的进度在 reset 下
     * 会把已有完成记录抹掉。返回值 1：元素带进度且任务已存在，算作「已更新」。</p>
     */
    @Test
    void resetCompletionOverwritesProgressInsteadOfMerging() {
        UUID id = UUID.randomUUID();
        clientDb.createNew(id).setComplete(VIEWER, 10L);
        assertTrue(clientDb.get(id).isComplete(VIEWER));

        int applied = QuestSyncApplier.apply(QuestSyncPayload.fromWire(
            List.of(new QuestSyncEntry(id, null, emptyProgress())), true, true), clientDb, false);

        assertEquals(1, applied);
        assertFalse(clientDb.get(id).isComplete(VIEWER));
    }

    /** 10b. 对照：resetCompletion=false + merge=true → 同样的空进度不抹掉完成状态。 */
    @Test
    void mergeWithoutResetKeepsExistingCompletion() {
        UUID id = UUID.randomUUID();
        clientDb.createNew(id).setComplete(VIEWER, 10L);

        QuestSyncApplier.apply(QuestSyncPayload.fromWire(
            List.of(new QuestSyncEntry(id, null, emptyProgress())), true, false), clientDb, false);

        assertTrue(clientDb.get(id).isComplete(VIEWER));
    }

    /**
     * 10c. merge=false、非内置服务器、未 reset → mergesProgress 为 false，空进度覆盖。
     *
     * <p>元素必须同时带 config：上游的 {@code merge=false} 只出现在 config 同步里
     * （{@code merge = !config || idsProvided}），否则客户端先清库、进度元素找不到任务
     * 会被跳过，测不到进度覆盖语义。</p>
     */
    @Test
    void nonMergePayloadOverwritesProgressOnDedicatedClient() {
        UUID id = UUID.randomUUID();
        clientDb.createNew(id).setComplete(VIEWER, 10L);

        int applied = QuestSyncApplier.apply(QuestSyncPayload.fromWire(
            List.of(new QuestSyncEntry(id, new NBTTagCompound(), emptyProgress())),
            false, false), clientDb, false);

        assertEquals(1, applied);
        assertFalse(clientDb.get(id).isComplete(VIEWER));
    }

    /**
     * 10d. merge=false 会先清库并重建任务，因此内置服务器下也留不住本地进度。
     *
     * <p>上游把 {@code isIntegratedServerRunning()} 放进 {@code mergesProgress} 的第三项，
     * 但那只在该任务没有被清除时才有意义；{@code merge=false} 一定先 {@code clear()}，
     * 重建后的新任务没有旧完成记录。本用例如实锁定这个可观察结果，防止把
     * 「integratedServer=true 能保住进度」写成不存在的承诺。</p>
     */
    @Test
    void integratedServerCannotRestoreProgressErasedByFullReplacement() {
        UUID id = UUID.randomUUID();
        clientDb.createNew(id).setComplete(VIEWER, 10L);

        int applied = QuestSyncApplier.apply(QuestSyncPayload.fromWire(
            List.of(new QuestSyncEntry(id, new NBTTagCompound(), emptyProgress())),
            false, false), clientDb, true);

        assertEquals(1, applied);
        assertFalse(clientDb.get(id).isComplete(VIEWER));
    }

    /** responder：request 为 null 或 sender 抛异常 → 不把异常带给调用方；sender 抛异常时返回已发送数。 */
    @Test
    void responderToleratesNullRequestAndStopsWhenSenderThrows() {
        assertEquals(0, responder.receive(RECIPIENT, null));

        fillLarge(serverDb);
        int[] attempts = {0};
        QuestSyncResponder failing = new QuestSyncResponder(
            new QuestDatabaseQuestSyncSource(serverDb, QuestSyncLinkTest::viewerOf),
            (recipient, packet) -> {
                if (attempts[0]++ == 0) {
                    throw new IllegalStateException("send failed on the first packet");
                }
            });

        assertEquals(0, failing.receive(RECIPIENT, new QuestSyncRequest(true, false, List.of())));
        assertEquals(1, attempts[0]);
    }

    /** responder：sender 第二包抛异常 → 已发出的第一包计入返回值。 */
    @Test
    void responderReturnsCountOfPacketsSentBeforeFailure() {
        fillLarge(serverDb);
        QuestSyncResponder failing = new QuestSyncResponder(
            new QuestDatabaseQuestSyncSource(serverDb, QuestSyncLinkTest::viewerOf),
            (recipient, packet) -> {
                if (sentPackets.size() >= 1) {
                    throw new IllegalStateException("send failed on the second packet");
                }
                sentPackets.add(packet);
            });

        int sent = failing.receive(RECIPIENT, new QuestSyncRequest(true, false, List.of()));

        assertEquals(1, sent);
        assertEquals(1, sentPackets.size());
    }

    /** session：null 分片 → REJECTED；close 之后的 accept 同样被守住并返回 REJECTED。 */
    @Test
    void sessionRejectsNullFragmentAndAfterClose() {
        assertEquals(QuestSyncClientSession.Outcome.REJECTED, session.accept(null));

        session.close();
        assertEquals(QuestSyncClientSession.Outcome.REJECTED, session.accept(largeFragment()));
    }

    /** session：空闲超时由注入的时钟驱动，不需要 Thread.sleep；超时的传输被清掉且 ID 进 retired 名单。 */
    @Test
    void sessionExpiresIdleTransfersViaTheInjectedClock() {
        long[] clock = {1_000L};
        QuestSyncClientSession clocked = new QuestSyncClientSession(clientDb, () -> false, () -> clock[0]);
        fillLarge(serverDb);
        int sent = send(new QuestSyncRequest(true, false, List.of()));
        assertTrue(sent > 1);

        QuestingFragment first = QuestSyncTransportPackets.extractFragment(sentPackets.get(0)).orElseThrow();
        QuestingFragment second = QuestSyncTransportPackets.extractFragment(sentPackets.get(1)).orElseThrow();
        assertEquals(QuestSyncClientSession.Outcome.PENDING, clocked.accept(first));

        assertEquals(0, clocked.expireIdle());
        clock[0] += QuestSyncTransportPackets.FRAGMENT_IDLE_TIMEOUT_NANOS;
        assertEquals(1, clocked.expireIdle());
        assertEquals(0, clocked.expireIdle());

        // 传输已超时作废：真正的第二片再来也不会重新激活
        assertEquals(QuestSyncClientSession.Outcome.REJECTED, clocked.accept(second));
        assertTrue(clientDb.isEmpty());
    }

    /**
     * session：时钟倒退时 assembler 抛 IllegalArgumentException，被 accept 收敛成 REJECTED。
     *
     * <p>判据：{@code BoundedFragmentAssembler.accept} 在做任何分片判断之前先调
     * {@code maintainAt(nowNanos)}，时间回退即抛；所以哪怕这次是全新的 transferId 也会被拒。</p>
     */
    @Test
    void sessionSwallowsNonMonotonicClock() {
        long[] clock = {1_000L};
        QuestSyncClientSession clocked = new QuestSyncClientSession(clientDb, () -> false, () -> clock[0]);
        QuestingFragment fragment = smallFragment();

        assertEquals(QuestSyncClientSession.Outcome.APPLIED, clocked.accept(fragment));
        clock[0] = 0L;
        assertEquals(QuestSyncClientSession.Outcome.REJECTED, clocked.accept(largeFragment()));
    }

    // ───────── 辅助 ─────────

    private static UUID viewerOf(Object recipient) {
        return VIEWER;
    }

    private static void fillLarge(QuestDatabase database) {
        for (int index = 0; index < LARGE_QUEST_COUNT; index++) {
            database.createNew(UUID.randomUUID()).setProperty(NativeProps.DESC, LARGE_DESC);
        }
    }

    private static NBTTagCompound emptyProgress() {
        NBTTagCompound progress = new NBTTagCompound();
        progress.setTag("completed", new NBTTagList());
        progress.setTag("tasks", new NBTTagList());
        return progress;
    }

    private static QuestingFragment smallFragment() {
        return QuestSyncTransportPackets.extractFragment(QuestSyncTransportPackets.s2c(
            QuestSyncPayload.fromWire(List.of(), true, false)).get(0)).orElseThrow();
    }

    private static QuestingFragment largeFragment() {
        QuestDatabase database = new QuestDatabase();
        fillLarge(database);
        return QuestSyncTransportPackets.extractFragment(QuestSyncTransportPackets.s2c(
            new QuestDatabaseQuestSyncSource(database, QuestSyncLinkTest::viewerOf)
                .capture(new QuestSyncRequest(true, false, List.of()), null)).get(0)).orElseThrow();
    }

    /** 经真实 C2S reader 发一条请求；返回 responder 实际发出的包数（即 sentPackets 的新增量）。 */
    private int send(QuestSyncRequest request) {
        int before = sentPackets.size();
        Packet requestPacket = QuestSyncTransportPackets.c2s(request);
        assertFalse(QuestSyncTransportPackets.isRejected(requestPacket), "请求编码失败");
        serverSupplier().readPacket(bufferOf(packetBytes(requestPacket))).apply(null);
        return sentPackets.size() - before;
    }

    private QuestSyncClientSession.Outcome deliverToClient(Packet packet) {
        return deliverFrame(packetBytes(packet));
    }

    private QuestSyncClientSession.Outcome deliverFrame(byte[] frame) {
        Packet inbound = clientSupplier().readPacket(bufferOf(frame));
        assertNotNull(inbound);
        lastOutcome = null;
        inbound.apply(null);
        assertNotNull(lastOutcome, "帧被 client reader 拒绝，没有到达 session");
        return lastOutcome;
    }

    private void deliverAllToClient() {
        for (Packet packet : sentPackets) {
            deliverToClient(packet);
        }
    }

    private static byte[] packetBytes(Packet packet) {
        Packet250CustomPayload vanilla = packet.toVanilla();
        return vanilla.data;
    }

    private static PacketByteBuf bufferOf(byte[] encoded) {
        return PacketByteBuf.in(new DataInputStream(
            new ByteArrayInputStream(Arrays.copyOf(encoded, encoded.length))));
    }

    private static PacketSupplier serverSupplier() {
        PacketSupplier supplier = PacketReader.serverReaders.get(C2S_KEY);
        assertNotNull(supplier, "server reader is not registered");
        return supplier;
    }

    private static PacketSupplier clientSupplier() {
        PacketSupplier supplier = PacketReader.clientReaders.get(S2C_KEY);
        assertNotNull(supplier, "client reader is not registered");
        return supplier;
    }
}
