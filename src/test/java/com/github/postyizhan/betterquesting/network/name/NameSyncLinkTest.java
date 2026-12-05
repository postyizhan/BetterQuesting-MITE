package com.github.postyizhan.betterquesting.network.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragmentCodec;
import com.github.postyizhan.betterquesting.storage.NameCache;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
 * 名称同步的端到端纯 JVM 链路：请求 → 服务端 responder 回包 → 客户端 session 应用。
 *
 * <p>链路走 RIC 的真实注册表（{@code PacketReader.serverReaders} / {@code clientReaders}），
 * 与 {@code QuestSyncLinkTest} 同口径：每个 Packet 都真的经 {@code toVanilla().data} 取字节、
 * supplier {@code readPacket} 读、{@code apply} 派发。两端各用一个 {@code new NameCache()}
 * 实例，不碰 {@code NameCache.INSTANCE} 单例。两个 reader key 在每个测试前后都清掉。</p>
 */
class NameSyncLinkTest {
    private static final String C2S_KEY = "betterquesting:nreq";
    private static final String S2C_KEY = "betterquesting:nname";
    private static final Object RECIPIENT = new Object();

    private static final UUID ID_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID ID_B = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID ID_C = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");

    /**
     * 让回包跨过单片上限所需的条目数。每个条目线上约 133 字节，单片上限 32737 字节（约 246 个），
     * 600 个约 80 KiB → 恰好 3 片；120 个只有 16 KiB，会整个装进单片。
     */
    private static final int FRAGMENTING_ENTRIES = 600;
    private static final String FRAGMENTING_NAME = "n".repeat(60);

    private NameCache serverCache;
    private NameCache clientCache;
    private NameSyncResponder responder;
    private NameSyncClientSession session;
    private final List<Packet> sentPackets = new ArrayList<>();
    private NameSyncClientSession.Outcome lastOutcome;

    @BeforeEach
    void setUp() {
        serverCache = new NameCache();
        clientCache = new NameCache();
        sentPackets.clear();
        session = new NameSyncClientSession(clientCache);
        NameSyncTransportPackets.registerServer((player, request) -> responder.receive(player, request));
        NameSyncTransportPackets.registerClient((player, fragment) -> lastOutcome = session.accept(fragment));
        responder = new NameSyncResponder(
            new NameCacheNameSyncSource(serverCache),
            (recipient, packet) -> sentPackets.add(packet));
    }

    @AfterEach
    void tearDown() {
        PacketReader.serverReaders.remove(C2S_KEY);
        PacketReader.clientReaders.remove(S2C_KEY);
        session.close();
    }

    // ───────── 端到端 ─────────

    /** 1. 全量请求：两个名字经真实注册表往返，新缓存 size==2、getName 正确，回包 merge==false。 */
    @Test
    void fullRequestRoundTripsIntoFreshCache() {
        serverCache.updateName(ID_A, "Alpha", false);
        serverCache.updateName(ID_B, "Bravo", true);

        int sent = send(NameSyncRequest.everything());

        assertEquals(1, sent);
        NameSyncPayload payload = decodeFragments();
        assertFalse(payload.merge(), "全量请求的回包必须是 merge=false");
        assertEquals(2, payload.entries().size());
        deliverAllToClient();
        assertEquals(2, clientCache.size());
        assertEquals("Alpha", clientCache.getName(ID_A));
        assertEquals("Bravo", clientCache.getName(ID_B));
        assertTrue(clientCache.isOP(ID_B));
        assertFalse(clientCache.isOP(ID_A));
    }

    /** 2. merge=false 的全量回包会清掉客户端已有的陈旧条目。 */
    @Test
    void fullRequestReplacesStaleClientEntries() {
        serverCache.updateName(ID_A, "Alpha", false);
        clientCache.updateName(ID_C, "Stale", false);

        send(NameSyncRequest.everything());

        deliverAllToClient();
        assertEquals(1, clientCache.size());
        assertEquals("Alpha", clientCache.getName(ID_A));
        assertNull(clientCache.getUUID("Stale"), "服务端没有的条目必须被清掉（getName 对缺席 UUID 回落成 UUID 文本，不能用它判断）");
    }

    /** 3. 增量请求（byIds 一个 uuid）：merge==true，客户端已有其它条目保留，size 变成 2。 */
    @Test
    void incrementalRequestByIdsMergesAndKeepsOtherEntries() {
        serverCache.updateName(ID_A, "Alpha on server", false);
        serverCache.updateName(ID_B, "Bravo", false);
        clientCache.updateName(ID_C, "Local only", false);

        int sent = send(NameSyncRequest.byIds(List.of(ID_A)));

        assertEquals(1, sent);
        NameSyncPayload payload = decodeFragments();
        assertTrue(payload.merge(), "带筛选的请求回包必须是 merge=true");
        assertEquals(1, payload.entries().size());
        assertEquals(ID_A.toString(), payload.entries().get(0).entry().getString("uuid"));
        deliverAllToClient();
        assertEquals(2, clientCache.size());
        assertEquals("Alpha on server", clientCache.getName(ID_A));
        assertEquals("Local only", clientCache.getName(ID_C));
    }

    /** 4. byNames 命中：只带回该名字的条目。 */
    @Test
    void byNamesResolvesExistingName() {
        serverCache.updateName(ID_A, "Alpha", false);
        serverCache.updateName(ID_B, "Bravo", true);

        int sent = send(NameSyncRequest.byNames(List.of("bravo")));

        assertEquals(1, sent);
        NameSyncPayload payload = decodeFragments();
        assertTrue(payload.merge());
        assertEquals(1, payload.entries().size());
        assertEquals(ID_B.toString(), payload.entries().get(0).entry().getString("uuid"));
        deliverAllToClient();
        assertEquals(1, clientCache.size());
        assertEquals("Bravo", clientCache.getName(ID_B));
    }

    /**
     * 5. byNames 查不到：回包 entries 为空且 merge==true，客户端缓存保持原样。
     *
     * <p>这条锁的是「查无结果不退化成全量」：若 source 把空 idList 退化成 null，
     * 回包会变成 merge=false 且带全部服务端条目，下面的断言全会失败。</p>
     */
    @Test
    void byNamesMissReturnsEmptyMergePayloadAndLeavesCacheUntouched() {
        serverCache.updateName(ID_A, "Alpha", false);
        serverCache.updateName(ID_B, "Bravo", false);
        clientCache.updateName(ID_C, "Local only", false);

        int sent = send(NameSyncRequest.byNames(List.of("nobody-by-this-name")));

        assertEquals(1, sent, "合法请求一定有回包，哪怕查不到");
        NameSyncPayload payload = decodeFragments();
        assertTrue(payload.merge(), "查无结果必须是 merge=true 的空回包");
        assertTrue(payload.entries().isEmpty());
        deliverAllToClient();
        assertEquals(1, clientCache.size());
        assertEquals("Local only", clientCache.getName(ID_C));
        assertNull(clientCache.getUUID("Alpha"), "服务端条目不得混进来（getName 对缺席 UUID 回落成 UUID 文本，不能用它判断）");
    }

    /** 6. 空回包（服务器无任何名字）：merge=false 的全量回包把客户端清成 0 条，这是预期行为。 */
    @Test
    void emptyFullReplyClearsTheClientCache() {
        clientCache.updateName(ID_A, "Alpha", false);
        clientCache.updateName(ID_B, "Bravo", false);
        assertEquals(2, clientCache.size());

        int sent = send(NameSyncRequest.everything());

        assertEquals(1, sent);
        NameSyncPayload payload = decodeFragments();
        assertFalse(payload.merge());
        assertTrue(payload.entries().isEmpty());
        deliverAllToClient();
        assertEquals(0, clientCache.size());
        assertEquals(ID_A.toString(), clientCache.getName(ID_A), "查不到名字时回落到 UUID 文本");
    }

    /**
     * 7. 分片：600 个条目 × 60 字符名称让回包超过单片上限（实测约 80 KiB，单片上限 32737 字节），
     * 被切成 3 片。0/3 片时缓存未触碰，喂 1/3、2/3 片都是 PENDING，喂齐 3/3 才 APPLIED。
     *
     * <p>条目数不是随手取的：每个条目线上约 133 字节，单片约装 246 个。要区分「喂了但没喂齐」
     * 与「喂齐」两个状态至少需要 3 片，所以取 {@link #FRAGMENTING_ENTRIES}。</p>
     */
    @Test
    void multiFragmentReplyAppliesOnlyWhenAllFragmentsArrive() {
        List<UUID> ids = new ArrayList<>();
        for (int index = 0; index < FRAGMENTING_ENTRIES; index++) {
            UUID id = UUID.randomUUID();
            ids.add(id);
            serverCache.updateName(id, "player-" + index + "-" + FRAGMENTING_NAME, false);
        }

        int sent = send(NameSyncRequest.everything());

        assertEquals(3, sent, "600 × 60 字符名称应当恰好被切成 3 片，实际 " + sent + " 片");
        assertEquals(0, clientCache.size(), "只喂 0/3 片：缓存必须为空");
        assertEquals(NameSyncClientSession.Outcome.PENDING, deliverToClient(sentPackets.get(0)));
        assertEquals(0, clientCache.size(), "只喂 1/3 片：缓存仍必须为空");
        assertEquals(NameSyncClientSession.Outcome.PENDING, deliverToClient(sentPackets.get(1)));
        assertEquals(0, clientCache.size(), "只喂 2/3 片：缓存仍必须为空");
        assertEquals(NameSyncClientSession.Outcome.APPLIED, deliverToClient(sentPackets.get(2)));
        assertEquals(FRAGMENTING_ENTRIES, clientCache.size());
        for (UUID id : ids) {
            assertNotNull(clientCache.getUUID(clientCache.getName(id)));
        }
        assertEquals(1, sentPackets.stream()
            .map(NameSyncTransportPackets::extractFragment)
            .filter(java.util.Optional::isPresent)
            .map(java.util.Optional::get)
            .map(QuestingFragment::transferId)
            .distinct()
            .count(), "同一次回包的所有分片共用一个 transferId");
    }

    /**
     * 8. 伪造/损坏分片：把正文第一位翻掉。帧头（29 字节）原封不动，codec 层放行；
     * 但正文根类型字节被改坏，重组后 NBT 解码失败 → REJECTED，且缓存不变。
     */
    @Test
    void corruptedFragmentBodyIsRejectedAndLeavesCacheUntouched() {
        serverCache.updateName(ID_A, "Alpha", false);
        clientCache.updateName(ID_C, "Local only", false);

        assertEquals(1, send(NameSyncRequest.everything()));
        byte[] frame = packetBytes(sentPackets.get(0));
        frame[QuestingFragmentCodec.HEADER_BYTES] ^= (byte) 0x01;

        Packet inbound = clientSupplier().readPacket(bufferOf(frame));

        assertFalse(NameSyncTransportPackets.isRejected(inbound), "帧头完好，codec 层应放行");
        inbound.apply(null);
        assertEquals(NameSyncClientSession.Outcome.REJECTED, lastOutcome);
        assertEquals(1, clientCache.size());
        assertEquals("Local only", clientCache.getName(ID_C));
        assertEquals(ID_A.toString(), clientCache.getName(ID_A));
    }

    /**
     * 8b. 全量回包里任一元素字段非法：整包在应用前被拒绝，客户端缓存既不 clear 也不写入。
     *
     * <p>绕过服务端 source 直接构造 merge=false 回包，证明拒绝发生在
     * {@code NameCache.readFromNBT} 之前——否则全量包会先清库再跳过坏条目。两种坏
     * uuid 文本都覆盖：完全不可解析，以及 Java 17 {@code UUID.fromString} 会接受但
     * 规范化后与原文不一致的缩写形式。</p>
     */
    @Test
    void invalidEntryRejectsWholePayloadBeforeAnyApply() {
        for (String badUuid : List.of("not-a-uuid", "1-1-1-1-1")) {
            clientCache.updateName(ID_C, "Local only", false);
            NBTTagCompound badEntry = new NBTTagCompound();
            badEntry.setString(NameSyncPayloadCodec.TAG_UUID, badUuid);
            badEntry.setString(NameSyncPayloadCodec.TAG_NAME, "Corrupt");
            badEntry.setBoolean(NameSyncPayloadCodec.TAG_IS_OP, false);
            NameSyncPayload badPayload = NameSyncPayload.fromWire(
                List.of(new NameSyncEntry(badEntry)), false);

            List<Packet> packets = NameSyncTransportPackets.s2c(badPayload);
            assertFalse(packets.isEmpty(), "测试回包应当能编码");
            for (Packet packet : packets) {
                assertEquals(NameSyncClientSession.Outcome.REJECTED, deliverToClient(packet));
            }

            assertEquals(1, clientCache.size(), "整包拒绝必须发生在 clear 之前: " + badUuid);
            assertEquals("Local only", clientCache.getName(ID_C));
        }
    }

    /** 8c. 服务端 NameCache 里存有空名的条目：全量回包仍被接受并原样应用。 */
    @Test
    void emptyStoredNameRoundTripsThroughTheRealServerCache() {
        serverCache.updateName(ID_A, "", false);

        assertEquals(1, send(NameSyncRequest.everything()));
        deliverAllToClient();

        assertEquals(1, clientCache.size());
        assertEquals(ID_A, clientCache.getUUID(""));
        assertEquals("", clientCache.getName(ID_A));
    }

    /** 8d. 应用成功后第二条完整回包被拒绝：会话只认本次请求的一条回包。 */
    @Test
    void secondFullReplyAfterApplyIsRejected() {
        serverCache.updateName(ID_A, "Alpha", false);
        assertEquals(1, send(NameSyncRequest.everything()));
        deliverAllToClient();
        assertEquals(1, clientCache.size());

        serverCache.updateName(ID_B, "Bravo", false);
        int before = sentPackets.size();
        assertEquals(1, send(NameSyncRequest.everything()));
        assertTrue(session.isCompleted(), "应用成功后必须标记 completed");
        assertEquals(0, session.expireIdle(), "已完成会话没有可清理的传输");
        for (int index = before; index < sentPackets.size(); index++) {
            assertEquals(NameSyncClientSession.Outcome.REJECTED,
                deliverToClient(sentPackets.get(index)));
        }
        assertEquals(1, clientCache.size(), "第二条回包不得改写缓存");
        assertEquals("Alpha", clientCache.getName(ID_A));
        assertNull(clientCache.getUUID("Bravo"));
    }

    /** 8e. 请求截止时间：一片都没收到时过期，之后的分片一律拒绝。 */
    @Test
    void requestDeadlineRejectsLateFragment() {
        long[] clock = {1_000L};
        NameSyncClientSession expiring =
            new NameSyncClientSession(clientCache, () -> clock[0], 100L);
        serverCache.updateName(ID_A, "Alpha", false);
        assertEquals(1, send(NameSyncRequest.everything()));
        QuestingFragment fragment =
            NameSyncTransportPackets.extractFragment(sentPackets.get(0)).orElseThrow();

        clock[0] += 100L;
        assertTrue(expiring.isExpired(), "超过截止时间必须报告过期");
        assertEquals(NameSyncClientSession.Outcome.REJECTED, expiring.accept(fragment));
        assertEquals(0, clientCache.size());
        assertEquals(0, expiring.expireIdle());
    }

    /** 8f. 只收全量回包的严格会话：先到 merge=true 增量回包被拒，随后全量回包才应用。 */
    @Test
    void strictFullReplySessionIgnoresIncrementalReply() {
        NameSyncClientSession strict = NameSyncClientSession.forFullReply(
            clientCache, System::nanoTime);
        serverCache.updateName(ID_A, "Alpha", false);
        serverCache.updateName(ID_B, "Bravo", false);

        int beforeIncremental = sentPackets.size();
        assertEquals(1, send(NameSyncRequest.byIds(List.of(ID_A))));
        for (int index = beforeIncremental; index < sentPackets.size(); index++) {
            QuestingFragment fragment =
                NameSyncTransportPackets.extractFragment(sentPackets.get(index)).orElseThrow();
            assertEquals(NameSyncClientSession.Outcome.REJECTED, strict.accept(fragment));
        }
        assertEquals(0, clientCache.size(), "增量回包不是全量请求的答案");
        assertFalse(strict.isCompleted());

        int beforeFull = sentPackets.size();
        assertEquals(1, send(NameSyncRequest.everything()));
        for (int index = beforeFull; index < sentPackets.size(); index++) {
            QuestingFragment fragment =
                NameSyncTransportPackets.extractFragment(sentPackets.get(index)).orElseThrow();
            assertEquals(NameSyncClientSession.Outcome.APPLIED, strict.accept(fragment));
        }
        assertEquals(2, clientCache.size());
        assertTrue(strict.isCompleted());
    }

    /** 8g. 已收一片后恰好到达截止时间：expireIdle 自己判过期并返回 0，不按空闲超时清理。 */
    @Test
    void expireIdleAtTheDeadlineClosesInsteadOfReportingAnIdleTransfer() {
        long[] clock = {1_000L};
        // 用默认 60s 截止：若删掉 expireIdle 的截止检查，30s 空闲超时会在 60s 时清理这条传输并返回 1
        NameSyncClientSession expiring = new NameSyncClientSession(clientCache, () -> clock[0]);
        List<Packet> packets = fragmentingReply();
        QuestingFragment first =
            NameSyncTransportPackets.extractFragment(packets.get(0)).orElseThrow();
        assertEquals(NameSyncClientSession.Outcome.PENDING, expiring.accept(first));

        clock[0] += NameSyncClientSession.REQUEST_TIMEOUT_NANOS;
        assertEquals(0, expiring.expireIdle(), "到达截止时间应关闭而非报告空闲传输");
        assertTrue(expiring.isExpired());
        assertEquals(0, clientCache.size());
    }

    /** 8h. 已完成/已关闭的会话不再取时钟：状态检查必须先于时钟读取。 */
    @Test
    void finishedSessionDoesNotReadTheClockOnLateFragments() {
        long[] clock = {1_000L};
        int[] clockCalls = {0};
        NameSyncClientSession session = new NameSyncClientSession(clientCache, () -> {
            clockCalls[0]++;
            return clock[0];
        });
        List<Packet> packets = fragmentingReply();
        QuestingFragment first =
            NameSyncTransportPackets.extractFragment(packets.get(0)).orElseThrow();
        for (Packet packet : packets) {
            session.accept(NameSyncTransportPackets.extractFragment(packet).orElseThrow());
        }
        assertTrue(session.isCompleted());
        int callsAfterApply = clockCalls[0];

        clock[0] += NameSyncClientSession.REQUEST_TIMEOUT_NANOS;
        assertEquals(NameSyncClientSession.Outcome.REJECTED, session.accept(first));
        assertEquals(callsAfterApply, clockCalls[0], "已完成会话收到分片时不得读取时钟");
        assertFalse(session.isExpired(), "已完成会话不能被标成过期");

        NameSyncClientSession expired =
            new NameSyncClientSession(clientCache, () -> clock[0], 100L);
        clock[0] += 100L;
        assertEquals(NameSyncClientSession.Outcome.REJECTED, expired.accept(first));
        int callsAfterExpiry = clockCalls[0];
        assertEquals(NameSyncClientSession.Outcome.REJECTED, expired.accept(first));
        assertEquals(callsAfterExpiry, clockCalls[0], "已过期会话收到分片时不得再读取时钟");
        assertTrue(expired.isExpired());
    }

     /** 9. 多片回包的时钟倒退：已收前两片后回拨时钟，末片被 assembler 判为时间倒退而拒绝；
     *    恢复时钟后重送末片可以完成。证明会话把相对时钟交给 assembler，且倒退不会污染状态。
     */
    @Test
    void sessionRejectsNonMonotonicClock() {
        long[] clock = {1_000L};
        NameSyncClientSession clocked = new NameSyncClientSession(clientCache, () -> clock[0]);
        List<Packet> packets = fragmentingReply();
        QuestingFragment first = NameSyncTransportPackets.extractFragment(packets.get(0)).orElseThrow();
        QuestingFragment second = NameSyncTransportPackets.extractFragment(packets.get(1)).orElseThrow();
        QuestingFragment third = NameSyncTransportPackets.extractFragment(packets.get(2)).orElseThrow();

        assertEquals(NameSyncClientSession.Outcome.PENDING, clocked.accept(first));
        assertEquals(NameSyncClientSession.Outcome.PENDING, clocked.accept(second));

        clock[0] = 0L;
        assertEquals(NameSyncClientSession.Outcome.REJECTED, clocked.accept(third),
            "时钟倒退必须让 assembler 拒绝分片");

        clock[0] = 1_000L;
        assertEquals(NameSyncClientSession.Outcome.APPLIED, clocked.accept(third),
            "恢复时钟后重送末片应当完成并应用");
        assertEquals(FRAGMENTING_ENTRIES, clientCache.size());
    }

    /** 9b. 纳秒时钟跨 Long.MAX_VALUE 回绕：相对时钟仍单调，三片回包正常完成。 */
    @Test
    void relativeClockSurvivesNanoTimeWraparound() {
        long start = Long.MAX_VALUE - 50L;
        long[] clock = {start};
        NameSyncClientSession wrapping = new NameSyncClientSession(
            clientCache, () -> clock[0], 100L);
        List<Packet> packets = fragmentingReply();
        QuestingFragment first = NameSyncTransportPackets.extractFragment(packets.get(0)).orElseThrow();
        QuestingFragment second = NameSyncTransportPackets.extractFragment(packets.get(1)).orElseThrow();
        QuestingFragment third = NameSyncTransportPackets.extractFragment(packets.get(2)).orElseThrow();

        assertEquals(NameSyncClientSession.Outcome.PENDING, wrapping.accept(first));
        clock[0] = start + 60L;
        assertFalse(wrapping.isExpired());
        assertEquals(NameSyncClientSession.Outcome.PENDING, wrapping.accept(second));
        clock[0] = start + 90L;
        assertEquals(NameSyncClientSession.Outcome.APPLIED, wrapping.accept(third));
        assertEquals(FRAGMENTING_ENTRIES, clientCache.size());
        assertTrue(wrapping.isCompleted());
    }

    /** 10. null 分片 → REJECTED；close 之后的 accept 同样被守住。 */
    @Test
    void sessionRejectsNullFragmentAndAfterClose() {
        assertEquals(NameSyncClientSession.Outcome.REJECTED, session.accept(null));

        session.close();
        serverCache.updateName(ID_A, "Alpha", false);
        assertEquals(1, send(NameSyncRequest.everything()));
        assertEquals(NameSyncClientSession.Outcome.REJECTED, deliverToClient(sentPackets.get(0)));
        assertEquals(0, clientCache.size());
    }

    /** 11. expireIdle：喂半片后推进时钟超过 30s，传输被丢弃，再喂剩余片仍不会应用。 */
    @Test
    void expireIdleDropsHalfAssembledTransfer() {
        long[] clock = {1_000L};
        NameSyncClientSession clocked = new NameSyncClientSession(clientCache, () -> clock[0]);
        List<Packet> packets = fragmentingReply();

        QuestingFragment first = NameSyncTransportPackets.extractFragment(packets.get(0)).orElseThrow();
        QuestingFragment second = NameSyncTransportPackets.extractFragment(packets.get(1)).orElseThrow();
        assertEquals(NameSyncClientSession.Outcome.PENDING, clocked.accept(first));

        assertEquals(0, clocked.expireIdle());
        clock[0] += NameSyncTransportPackets.FRAGMENT_IDLE_TIMEOUT_NANOS;
        assertEquals(1, clocked.expireIdle());
        assertEquals(0, clocked.expireIdle());

        // 传输已超时作废、transferId 进了 retired 名单：真正的第二片再来也不会重新激活
        assertEquals(NameSyncClientSession.Outcome.REJECTED, clocked.accept(second));
        assertEquals(0, clientCache.size());
    }

    /** 12. responder：request 为 null、capture 抛异常、capture 返回 null → 0 且不发。 */
    @Test
    void responderSendsNothingWhenCaptureRefusesOrThrows() {
        assertEquals(0, responder.receive(RECIPIENT, null));

        NameSyncResponder throwing = new NameSyncResponder(
            (request, recipient) -> {
                throw new IllegalStateException("cache read failed");
            },
            (recipient, packet) -> sentPackets.add(packet));
        assertEquals(0, throwing.receive(RECIPIENT, NameSyncRequest.everything()));

        NameSyncResponder refusing = new NameSyncResponder(
            (request, recipient) -> null,
            (recipient, packet) -> sentPackets.add(packet));
        assertEquals(0, refusing.receive(RECIPIENT, NameSyncRequest.everything()));

        assertTrue(sentPackets.isEmpty());
    }

    /** 13. responder：Sender 第一包就抛 → 返回 0；第二包抛 → 返回已发送的 1。 */
    @Test
    void responderStopsWhenSenderThrows() {
        NameCache big = new NameCache();
        fillFragmenting(big);
        NameSyncRequest request = NameSyncRequest.everything();
        assertTrue(NameSyncTransportPackets.s2c(
            new NameCacheNameSyncSource(big).capture(request, null)).size() > 1);

        int[] attempts = {0};
        NameSyncResponder failingFirst = new NameSyncResponder(
            new NameCacheNameSyncSource(big),
            (recipient, packet) -> {
                if (attempts[0]++ == 0) {
                    throw new IllegalStateException("send failed on the first packet");
                }
            });
        assertEquals(0, failingFirst.receive(RECIPIENT, request));
        assertEquals(1, attempts[0]);

        List<Packet> delivered = new ArrayList<>();
        NameSyncResponder failingSecond = new NameSyncResponder(
            new NameCacheNameSyncSource(big),
            (recipient, packet) -> {
                if (delivered.size() >= 1) {
                    throw new IllegalStateException("send failed on the second packet");
                }
                delivered.add(packet);
            });
        assertEquals(1, failingSecond.receive(RECIPIENT, request));
        assertEquals(1, delivered.size());
    }

    /** 14. applier 单元：merge=true + 空 entries → 不动；merge=false + 空 entries → 清库；返回值等于条目数。 */
    @Test
    void applierMergeSemanticsFollowThePayloadFlag() {
        clientCache.updateName(ID_C, "Local only", false);

        assertEquals(0, NameSyncApplier.apply(NameSyncPayload.fromWire(List.of(), true), clientCache));
        assertEquals(1, clientCache.size());

        assertEquals(0, NameSyncApplier.apply(NameSyncPayload.fromWire(List.of(), false), clientCache));
        assertEquals(0, clientCache.size());

        NameSyncEntry entry = new NameSyncEntry(entry(ID_A.toString(), "Alpha", false));
        assertEquals(1, NameSyncApplier.apply(NameSyncPayload.fromWire(List.of(entry), true), clientCache));
        assertEquals(1, clientCache.size());
        assertEquals("Alpha", clientCache.getName(ID_A));
    }

    /** 15. applier 单元：null 参数 → NPE。 */
    @Test
    void applierRejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> NameSyncApplier.apply(null, clientCache));
        assertThrows(NullPointerException.class,
            () -> NameSyncApplier.apply(NameSyncPayload.fromWire(List.of(), true), null));
    }

    /** 16. source 单元：request 为 null → 返回 null；缓存为空时的全量请求 → merge=false 的空回包。 */
    @Test
    void sourceReturnsNullForNullRequestAndEmptyFullReply() {
        NameCacheNameSyncSource source = new NameCacheNameSyncSource(serverCache);

        assertNull(source.capture(null, RECIPIENT));

        NameSyncPayload payload = source.capture(NameSyncRequest.everything(), RECIPIENT);
        assertFalse(payload.merge());
        assertTrue(payload.entries().isEmpty());
    }

    /** 19. source 去重与歧义：重复 uuid/名称只查一次、只回一条；同名多 UUID 不命中。 */
    @Test
    void sourceDeduplicatesSelectionAndKeepsAmbiguitySemantics() {
        serverCache.updateName(ID_A, "Alpha", false);
        NameCacheNameSyncSource source = new NameCacheNameSyncSource(serverCache);

        NameSyncPayload byId = source.capture(
            NameSyncRequest.byIds(List.of(ID_A, ID_A, ID_A)), RECIPIENT);
        assertTrue(byId.merge());
        assertEquals(1, byId.entries().size());

        NameSyncPayload byName = source.capture(
            NameSyncRequest.byNames(List.of("Alpha", "alpha", "ALPHA")), RECIPIENT);
        assertTrue(byName.merge());
        assertEquals(1, byName.entries().size());

        serverCache.updateName(ID_B, "Alpha", false);
        NameSyncPayload ambiguous = source.capture(
            NameSyncRequest.byNames(List.of("Alpha")), RECIPIENT);
        assertTrue(ambiguous.merge(), "有筛选但查不到仍是 merge=true 的空回包");
        assertTrue(ambiguous.entries().isEmpty(), "同名多 UUID 必须按歧义跳过");
    }

    /** 20. NameCache 名称索引：更新后必须失效，否则旧名字会命中已改名的 UUID。 */
    @Test
    void nameIndexIsInvalidatedByUpdates() {
        serverCache.updateName(ID_A, "Alpha", false);
        assertEquals(ID_A, serverCache.getUUID("alpha"), "大小写不敏感命中");
        serverCache.updateName(ID_A, "Renamed", false);
        assertNull(serverCache.getUUID("Alpha"));
        assertEquals(ID_A, serverCache.getUUID("RENAMED"));
    }

    /** 21. 线上字节预算：超过预算的整条回包被拒发，低于预算的正常分片。 */
    @Test
    void replyWireBudgetRefusesOversizedReplies() {
        List<NameSyncEntry> huge = new ArrayList<>();
        for (int index = 0; index < 7_000; index++) {
            huge.add(new NameSyncEntry(entry(
                new UUID(0L, index).toString(), "n".repeat(200), false)));
        }
        assertTrue(NameSyncTransportPackets.s2c(NameSyncPayload.of(huge, false)).isEmpty(),
            "超过线上预算的回包必须整条拒绝");

        List<NameSyncEntry> small = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            small.add(new NameSyncEntry(entry(
                new UUID(0L, index).toString(), "Small", false)));
        }
        List<Packet> packets = NameSyncTransportPackets.s2c(NameSyncPayload.of(small, false));
        assertFalse(packets.isEmpty());
        int wireBytes = 0;
        for (Packet packet : packets) {
            QuestingFragment fragment =
                NameSyncTransportPackets.extractFragment(packet).orElseThrow();
            wireBytes += NameSyncTransportPackets.FRAGMENT_CODEC.encode(fragment).length;
        }
        assertTrue(wireBytes <= NameSyncTransportPackets.MAX_REPLY_WIRE_BYTES);
    }

    /** 17. transport：rejected 包与外来 Packet 对两个 extract 方法都是 empty。 */
    @Test
    void extractIgnoresRejectedAndForeignPackets() {
        serverCache.updateName(ID_A, "Alpha", false);
        Packet rejected = NameSyncTransportPackets.c2s(null);

        assertTrue(NameSyncTransportPackets.isRejected(rejected));
        assertTrue(NameSyncTransportPackets.extractRequest(rejected).isEmpty());
        assertTrue(NameSyncTransportPackets.extractFragment(rejected).isEmpty());
        assertTrue(NameSyncTransportPackets.s2c(null).isEmpty());
        assertTrue(NameSyncTransportPackets.extractRequest(null).isEmpty());
        assertTrue(NameSyncTransportPackets.extractFragment(null).isEmpty());

        Packet request = NameSyncTransportPackets.c2s(NameSyncRequest.everything());
        assertEquals(1, send(NameSyncRequest.everything()));
        Packet fragment = sentPackets.get(0);
        // 方向绑定：请求包不能按分片解，分片包不能按请求解
        assertTrue(NameSyncTransportPackets.extractFragment(request).isEmpty());
        assertTrue(NameSyncTransportPackets.extractRequest(fragment).isEmpty());
        assertTrue(NameSyncTransportPackets.extractFragment(fragment).isPresent());
        assertTrue(NameSyncTransportPackets.extractRequest(request).isPresent());
    }

    /** 18. transport：频道名长度压在 1.6.4 接收侧上限之内。 */
    @Test
    void channelNamesFitTheVanillaReceiveLimit() {
        assertEquals(19, NameSyncTransportPackets.C2S_CHANNEL.toString().length());
        assertEquals(20, NameSyncTransportPackets.S2C_CHANNEL.toString().length());
        assertEquals(C2S_KEY, NameSyncTransportPackets.C2S_CHANNEL.toString());
        assertEquals(S2C_KEY, NameSyncTransportPackets.S2C_CHANNEL.toString());
    }

    /** 19. transport：超限请求（单个名称 65 字符）→ c2s 返回 rejected 而不是抛异常。 */
    @Test
    void oversizedRequestDegradesToRejectedPacket() {
        Packet packet = NameSyncTransportPackets.c2s(NameSyncRequest.byNames(List.of("x".repeat(65))));

        assertTrue(NameSyncTransportPackets.isRejected(packet));
    }

    // ───────── 辅助 ─────────

    private static NBTTagCompound entry(String uuid, String name, boolean op) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid);
        entry.setString("name", name);
        entry.setBoolean("isOP", op);
        return entry;
    }

    /** 产生一条恰好三片的回包，返回其 Packet 列表（不经过 sentPackets）。 */
    private List<Packet> fragmentingReply() {
        fillFragmenting(serverCache);
        int sent = send(NameSyncRequest.everything());
        assertEquals(3, sent);
        return List.copyOf(sentPackets);
    }

    private static void fillFragmenting(NameCache cache) {
        for (int index = 0; index < FRAGMENTING_ENTRIES; index++) {
            cache.updateName(UUID.randomUUID(), "player-" + index + "-" + FRAGMENTING_NAME, false);
        }
    }

    /** 经真实 C2S reader 发一条请求；返回 responder 实际发出的包数（即 sentPackets 的新增量）。 */
    private int send(NameSyncRequest request) {
        int before = sentPackets.size();
        Packet requestPacket = NameSyncTransportPackets.c2s(request);
        assertFalse(NameSyncTransportPackets.isRejected(requestPacket), "请求编码失败");
        serverSupplier().readPacket(bufferOf(packetBytes(requestPacket))).apply(null);
        return sentPackets.size() - before;
    }

    /** 把 sentPackets 里的分片解回回包（只适用于单片回包）。 */
    private NameSyncPayload decodeFragments() {
        assertEquals(1, sentPackets.size());
        byte[] joined = new byte[0];
        for (Packet packet : sentPackets) {
            QuestingFragment fragment = NameSyncTransportPackets.extractFragment(packet).orElseThrow();
            joined = Arrays.copyOf(joined, joined.length + fragment.bytes().length);
            System.arraycopy(fragment.bytes(), 0, joined, joined.length - fragment.bytes().length,
                fragment.bytes().length);
        }
        return com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec.decode(
            joined, NameSyncTransportPackets.PAYLOAD_LIMITS)
            .flatMap(NameSyncPayloadCodec::decode)
            .orElseThrow();
    }

    private NameSyncClientSession.Outcome deliverToClient(Packet packet) {
        Packet inbound = clientSupplier().readPacket(bufferOf(packetBytes(packet)));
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
