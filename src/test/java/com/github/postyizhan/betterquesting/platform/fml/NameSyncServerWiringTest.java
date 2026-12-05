package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.network.name.NameCacheNameSyncSource;
import com.github.postyizhan.betterquesting.network.name.NameSyncEntry;
import com.github.postyizhan.betterquesting.network.name.NameSyncPayload;
import com.github.postyizhan.betterquesting.network.name.NameSyncRequest;
import com.github.postyizhan.betterquesting.network.name.NameSyncResponder;
import com.github.postyizhan.betterquesting.network.name.NameSyncSource;
import com.github.postyizhan.betterquesting.network.name.NameSyncTransportPackets;
import com.github.postyizhan.betterquesting.storage.NameCache;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Unit coverage of the name sync server wiring. The payload source, the send means and the name
 * cache gate are injected, so nothing here touches the production static instance or the RIC Network.
 */
class NameSyncServerWiringTest {
    private static final Object OWNER = new Object();
    private static final Object RECIPIENT = new Object();

    @Test
    void normalRequestSendsEveryProducedPacketThroughTheSender() {
        List<Packet> sentPackets = new ArrayList<>();
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(twoEntrySource(), recordingSender(sentPackets)), availableGate());
        NameSyncRequest request = NameSyncRequest.everything();

        int sent = wiring.receive(OWNER, RECIPIENT, request);

        assertTrue(sent > 0);
        assertEquals(sent, sentPackets.size());
        for (Packet packet : sentPackets) {
            assertTrue(NameSyncTransportPackets.extractFragment(packet).isPresent());
        }
    }

    @Test
    void nullOwnerRecipientOrRequestSendsNothing() {
        List<Packet> sentPackets = new ArrayList<>();
        int[] sourceCalls = {0};
        NameSyncSource counting = (request, recipient) -> {
            sourceCalls[0]++;
            return twoEntryPayload();
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(counting, recordingSender(sentPackets)), availableGate());
        NameSyncRequest request = NameSyncRequest.everything();

        assertEquals(0, wiring.receive(null, RECIPIENT, request));
        assertEquals(0, wiring.receive(OWNER, null, request));
        assertEquals(0, wiring.receive(OWNER, RECIPIENT, null));

        assertEquals(0, sourceCalls[0]);
        assertTrue(sentPackets.isEmpty());
    }

    @Test
    void unavailableNameCacheGateStopsTheReplyBeforeTheSourceIsRead() {
        List<Packet> sentPackets = new ArrayList<>();
        int[] sourceCalls = {0};
        NameSyncSource counting = (request, recipient) -> {
            sourceCalls[0]++;
            return twoEntryPayload();
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(counting, recordingSender(sentPackets)), gate(false));

        assertEquals(0, wiring.receive(OWNER, RECIPIENT, NameSyncRequest.everything()));

        assertEquals(0, sourceCalls[0], "加载失败时不得构造回包");
        assertTrue(sentPackets.isEmpty(), "加载失败时不得回 merge=false 空快照");
    }

    @Test
    void throwingNameCacheGateIsContained() {
        List<Packet> sentPackets = new ArrayList<>();
        int[] sourceCalls = {0};
        NameSyncSource counting = (request, recipient) -> {
            sourceCalls[0]++;
            return twoEntryPayload();
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(counting, recordingSender(sentPackets)), serverOwner -> {
                throw new IllegalStateException("gate failed");
            });

        assertEquals(0, wiring.receive(OWNER, RECIPIENT, NameSyncRequest.everything()));

        assertEquals(0, sourceCalls[0]);
        assertTrue(sentPackets.isEmpty());
    }

    @Test
    void nameCacheGateRequiresTheLoadedServerAndALifecycle() {
        Object server = new Object();
        Object otherServer = new Object();
        Object lifecycle = new Object();

        assertTrue(CommonBootstrap.nameCacheActive(server, server, lifecycle));
        assertFalse(CommonBootstrap.nameCacheActive(server, otherServer, lifecycle));
        assertFalse(CommonBootstrap.nameCacheActive(server, null, lifecycle));
        assertFalse(CommonBootstrap.nameCacheActive(server, server, null));
        assertFalse(CommonBootstrap.nameCacheActive(null, server, lifecycle));
    }

    @Test
    void throwingSourceIsContained() {
        List<Packet> sentPackets = new ArrayList<>();
        NameSyncSource failing = (request, recipient) -> {
            throw new IllegalStateException("capture failed");
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(failing, recordingSender(sentPackets)), availableGate());

        assertEquals(0, wiring.receive(OWNER, RECIPIENT, NameSyncRequest.everything()));

        assertTrue(sentPackets.isEmpty());
    }

    @Test
    void senderFailingOnTheFirstPacketIsContained() {
        List<Packet> sentPackets = new ArrayList<>();
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(twoEntrySource(), (recipient, packet) -> {
                throw new AssertionError("send failed");
            }), availableGate());
        NameSyncServerWiring reference = new NameSyncServerWiring(
            new NameSyncResponder(twoEntrySource(), recordingSender(sentPackets)), availableGate());
        NameSyncRequest request = NameSyncRequest.everything();
        int produced = reference.receive(OWNER, RECIPIENT, request);

        assertTrue(produced > 0);
        int sent = wiring.receive(OWNER, RECIPIENT, request);

        assertTrue(sent >= 0 && sent < produced, "sent=" + sent + " produced=" + produced);
    }

    /** 连接级限频：同一连接 10s 内超过 2 条请求被丢弃，窗口滚动后恢复。 */
    @Test
    void perConnectionRateLimitDropsRepeatedRequests() {
        long[] clock = {1_000L};
        List<Packet> sentPackets = new ArrayList<>();
        int[] sourceCalls = {0};
        NameSyncSource counting = (request, recipient) -> {
            sourceCalls[0]++;
            return twoEntryPayload();
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(counting, recordingSender(sentPackets)),
            availableGate(), () -> clock[0]);

        assertTrue(wiring.receive(OWNER, RECIPIENT, NameSyncRequest.everything()) > 0);
        assertTrue(wiring.receive(OWNER, RECIPIENT, NameSyncRequest.everything()) > 0);
        assertEquals(0, wiring.receive(OWNER, RECIPIENT, NameSyncRequest.everything()),
            "同一窗口第 3 条请求必须被丢弃");
        assertEquals(2, sourceCalls[0], "被限频的请求不得读取名称缓存");

        clock[0] += 10_000_000_000L;
        assertTrue(wiring.receive(OWNER, RECIPIENT, NameSyncRequest.everything()) > 0,
            "窗口滚动后应恢复");
        assertEquals(3, sourceCalls[0]);
    }

    /** 全服限频：连接轮换也不能突破全服窗口预算。 */
    @Test
    void globalRateLimitDropsRequestsBeyondTheServerBudget() {
        long[] clock = {1_000L};
        List<Packet> sentPackets = new ArrayList<>();
        int[] sourceCalls = {0};
        NameSyncSource counting = (request, recipient) -> {
            sourceCalls[0]++;
            return twoEntryPayload();
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(counting, recordingSender(sentPackets)),
            availableGate(), () -> clock[0]);

        for (int index = 0; index < 20; index++) {
            assertTrue(wiring.receive(OWNER, new Object(), NameSyncRequest.everything()) > 0);
        }
        assertEquals(0, wiring.receive(OWNER, new Object(), NameSyncRequest.everything()),
            "第 21 个连接必须被全服预算挡住");
        assertEquals(20, sourceCalls[0]);
    }

    /** 用真实文件驱动生产加载入口：缺失文件仍应答空全量快照，损坏文件隔离后停答。 */
    @Test
    void realLoadOutcomesDriveTheProductionGate(@TempDir Path tempDir) throws IOException {
        Object server = new Object();
        NameCache missingCache = new NameCache();
        NameCacheLifecycle missing = new NameCacheLifecycle(
            new DirectoryWorldStorage(tempDir.resolve("absent")), missingCache, "test");
        try {
            assertEquals(JsonDocumentStore.Outcome.ABSENT,
                CommonBootstrap.loadNameCacheFrom(server, missing));
            assertTrue(CommonBootstrap.nameCacheActiveForSync(server));
            NameSyncPayload empty = new NameCacheNameSyncSource(missingCache)
                .capture(NameSyncRequest.everything(), RECIPIENT);
            assertFalse(empty.merge(), "新世界空库仍是 merge=false 的全量快照");
            assertTrue(empty.entries().isEmpty());
        } finally {
            CommonBootstrap.clearNameCacheBinding();
        }

        Path corruptDirectory = tempDir.resolve("corrupt");
        Files.createDirectories(corruptDirectory);
        Files.writeString(corruptDirectory.resolve("NameCache.json"), "{\"unexpected\":true}");
        NameCache corruptCache = new NameCache();
        NameCacheLifecycle corrupt = new NameCacheLifecycle(
            new DirectoryWorldStorage(corruptDirectory), corruptCache, "test");
        List<Packet> sentPackets = new ArrayList<>();
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(
                new NameCacheNameSyncSource(corruptCache), recordingSender(sentPackets)),
            CommonBootstrap::nameCacheActiveForSync);
        try {
            assertEquals(JsonDocumentStore.Outcome.QUARANTINED,
                CommonBootstrap.loadNameCacheFrom(server, corrupt));
            assertFalse(CommonBootstrap.nameCacheActiveForSync(server), "隔离后 gate 必须关闭");
            assertEquals(0, wiring.receive(server, RECIPIENT, NameSyncRequest.everything()));
            assertTrue(sentPackets.isEmpty(), "隔离时不得回空快照清客户端缓存");
        } finally {
            CommonBootstrap.clearNameCacheBinding();
        }
    }

    /** 用真实加载结果驱动生产 gate：隔离时停答，ABSENT（新世界空库）仍可发全量回包。 */
    @Test
    void quarantinedLoadKeepsTheProductionGateClosed(@TempDir Path tempDir) {
        Object server = new Object();
        NameCacheLifecycle lifecycle = new NameCacheLifecycle(
            new DirectoryWorldStorage(tempDir), new NameCache(), "test");
        List<Packet> sentPackets = new ArrayList<>();
        int[] sourceCalls = {0};
        NameSyncSource counting = (request, recipient) -> {
            sourceCalls[0]++;
            return twoEntryPayload();
        };
        NameSyncServerWiring wiring = new NameSyncServerWiring(
            new NameSyncResponder(counting, recordingSender(sentPackets)),
            CommonBootstrap::nameCacheActiveForSync);

        try {
            assertFalse(CommonBootstrap.bindNameCache(
                server, lifecycle, JsonDocumentStore.Outcome.QUARANTINED));
            assertFalse(CommonBootstrap.nameCacheActiveForSync(server));
            assertEquals(0, wiring.receive(server, RECIPIENT, NameSyncRequest.everything()));
            assertEquals(0, sourceCalls[0], "隔离时不得构造回包");
            assertTrue(sentPackets.isEmpty(), "隔离时不得回 merge=false 空快照");

            assertTrue(CommonBootstrap.bindNameCache(
                server, lifecycle, JsonDocumentStore.Outcome.ABSENT));
            assertTrue(CommonBootstrap.nameCacheActiveForSync(server));
            assertTrue(wiring.receive(server, RECIPIENT, NameSyncRequest.everything()) > 0,
                "新世界空库仍应正常应答");
            assertEquals(1, sourceCalls[0]);
        } finally {
            CommonBootstrap.clearNameCacheBinding();
        }
    }

    private static NameSyncServerWiring.NameCacheGate availableGate() {
        return gate(true);
    }

    private static NameSyncServerWiring.NameCacheGate gate(boolean available) {
        return serverOwner -> available;
    }

    private static NameSyncSource twoEntrySource() {
        return (request, recipient) -> twoEntryPayload();
    }

    private static NameSyncPayload twoEntryPayload() {
        List<NameSyncEntry> entries = new ArrayList<>();
        entries.add(entry(new UUID(11L, 1100L), "Alpha"));
        entries.add(entry(new UUID(12L, 1200L), "Beta"));
        return NameSyncPayload.of(entries, false);
    }

    private static NameSyncEntry entry(UUID id, String name) {
        NBTTagCompound compound = new NBTTagCompound();
        compound.setString("uuid", id.toString());
        compound.setString("name", name);
        compound.setBoolean("isOP", false);
        return new NameSyncEntry(compound);
    }

    private static NameSyncResponder.Sender recordingSender(List<Packet> sentPackets) {
        return (recipient, packet) -> sentPackets.add(packet);
    }
}
