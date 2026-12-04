package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.questsync.QuestDatabaseQuestSyncSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncClientSession;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncResponder;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 任务同步服务端接线的单元覆盖。发送手段与任务库可用性判断由测试注入，
 * 不经过真实 PacketReader 注册表（注册表路径由 {@code QuestSyncLinkTest} 覆盖）。
 */
class QuestSyncServerWiringTest {
    private static final UUID VIEWER = new UUID(11L, 1100L);
    private static final UUID OTHER_PLAYER = new UUID(12L, 1200L);
    private static final Object SERVER_OWNER = new Object();
    private static final Object RECIPIENT = new Object();

    private QuestDatabase serverDb;
    private QuestDatabase clientDb;
    private QuestSyncClientSession session;
    private final List<Packet> sentPackets = new ArrayList<>();

    @BeforeEach
    void setUp() {
        serverDb = new QuestDatabase();
        clientDb = new QuestDatabase();
        sentPackets.clear();
        session = new QuestSyncClientSession(clientDb, () -> false);
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    /** 1. gate 可用 + 全量请求 → 发出的包喂给客户端 session 后，客户端库出现服务端任务、只带观看者进度。 */
    @Test
    void availableGateSendsConfigAndViewerProgressToTheClient() {
        UUID questId = UUID.randomUUID();
        serverDb.createNew(questId).setProperty(NativeProps.NAME, "Alpha");
        serverDb.get(questId).setComplete(VIEWER, 1L);
        // 服务端确实存在另一个玩家的完成记录，这样「别人的进度没跟过来」才是可证伪的断言
        serverDb.get(questId).setComplete(OTHER_PLAYER, 2L);
        QuestSyncServerWiring wiring = new QuestSyncServerWiring(responder(), owner -> true);

        int sent = wiring.receive(SERVER_OWNER, RECIPIENT, new QuestSyncRequest(true, true, List.of()));

        assertTrue(sent >= 1);
        assertEquals(sent, sentPackets.size());
        deliverAllToClient();
        assertEquals(1, clientDb.size());
        assertEquals("Alpha", clientDb.get(questId).getProperty(NativeProps.NAME));
        assertTrue(clientDb.get(questId).isComplete(VIEWER));
        assertFalse(clientDb.get(questId).isComplete(OTHER_PLAYER));
    }

    /** 2. gate 不可用 → 返回 0、不发送、客户端库不变。 */
    @Test
    void unavailableGateSendsNothing() {
        UUID local = UUID.randomUUID();
        serverDb.createNew(UUID.randomUUID()).setProperty(NativeProps.NAME, "Server");
        clientDb.createNew(local).setProperty(NativeProps.NAME, "Local");
        QuestSyncServerWiring wiring = new QuestSyncServerWiring(responder(), owner -> false);

        assertEquals(0, wiring.receive(SERVER_OWNER, RECIPIENT, new QuestSyncRequest(true, true, List.of())));

        assertTrue(sentPackets.isEmpty());
        deliverAllToClient();
        assertEquals(1, clientDb.size());
        assertEquals("Local", clientDb.get(local).getProperty(NativeProps.NAME));
    }

    /** 3. serverOwner / recipient / request 任一为 null → 返回 0，且 gate 与 responder 都没被调用。 */
    @Test
    void nullArgumentsSendNothingWithoutConsultingTheGate() {
        int[] gateCalls = {0};
        QuestSyncServerWiring wiring = new QuestSyncServerWiring(responder(), owner -> {
            gateCalls[0]++;
            return true;
        });
        QuestSyncRequest request = new QuestSyncRequest(true, true, List.of());

        assertEquals(0, wiring.receive(null, RECIPIENT, request));
        assertEquals(0, wiring.receive(SERVER_OWNER, null, request));
        assertEquals(0, wiring.receive(SERVER_OWNER, RECIPIENT, null));

        assertEquals(0, gateCalls[0]);
        assertTrue(sentPackets.isEmpty());
    }

    /** 4a. source 抛异常（responder 自身只兜 RuntimeException，这里由接线层兜底）→ 返回 0 且不抛出。 */
    @Test
    void throwingSourceIsContained() {
        QuestSyncSource failing = (request, recipient) -> {
            throw new IllegalStateException("capture failed");
        };
        QuestSyncServerWiring wiring = new QuestSyncServerWiring(
            new QuestSyncResponder(failing, recordingSender()), owner -> true);

        assertEquals(0, wiring.receive(SERVER_OWNER, RECIPIENT, new QuestSyncRequest(true, true, List.of())));

        assertTrue(sentPackets.isEmpty());
    }

    /** 4b. sender 抛 Error → 返回 0 且不抛出。 */
    @Test
    void throwingSenderIsContained() {
        QuestSyncServerWiring wiring = new QuestSyncServerWiring(
            new QuestSyncResponder(
                new QuestDatabaseQuestSyncSource(serverDb, recipient -> VIEWER),
                (recipient, packet) -> {
                    throw new AssertionError("send failed");
                }),
            owner -> true);

        serverDb.createNew(UUID.randomUUID());
        assertEquals(0, wiring.receive(SERVER_OWNER, RECIPIENT, new QuestSyncRequest(true, false, List.of())));
    }

    /** 4c. gate 抛异常 → 按不可用处理：返回 0、不发送。 */
    @Test
    void throwingGateIsTreatedAsUnavailable() {
        QuestSyncServerWiring wiring = new QuestSyncServerWiring(responder(), owner -> {
            throw new IllegalStateException("gate failed");
        });
        serverDb.createNew(UUID.randomUUID());

        assertEquals(0, wiring.receive(SERVER_OWNER, RECIPIENT, new QuestSyncRequest(true, false, List.of())));

        assertTrue(sentPackets.isEmpty());
    }

    /** 5. 身份解析不出观看者却要进度 → fail-closed，一包不发；同一接线只请求配置仍然放行。 */
    @Test
    void unresolvableViewerRefusesProgressButStillSendsConfig() {
        UUID questId = UUID.randomUUID();
        serverDb.createNew(questId).setComplete(VIEWER, 1L);
        clientDb.createNew(UUID.randomUUID()).setProperty(NativeProps.NAME, "Local");
        QuestSyncServerWiring wiring = new QuestSyncServerWiring(
            new QuestSyncResponder(new QuestDatabaseQuestSyncSource(serverDb), recordingSender()),
            owner -> true);

        assertEquals(0, wiring.receive(SERVER_OWNER, RECIPIENT, new QuestSyncRequest(true, true, List.of())));
        assertTrue(sentPackets.isEmpty());

        // 全库配置同步 merge=false：客户端先清库，所以只剩服务端那一个任务，且不带进度
        assertEquals(1, wiring.receive(SERVER_OWNER, RECIPIENT, new QuestSyncRequest(true, false, List.of())));
        deliverAllToClient();
        assertEquals(1, clientDb.size());
        assertFalse(clientDb.get(questId).isComplete(VIEWER));
    }

    /** 6. 生产 gate 的纯逻辑：只有「同一 server + 已加载 + 不是 failed 会话」才放行。 */
    @Test
    void productionGateRequiresTheLoadedServerAndRejectsTheFailedSession() {
        Object server = new Object();
        Object otherServer = new Object();
        Object lifecycle = new Object();

        assertTrue(CommonBootstrap.questDatabaseActive(server, server, null, lifecycle));
        assertFalse(CommonBootstrap.questDatabaseActive(server, otherServer, null, lifecycle));
        assertFalse(CommonBootstrap.questDatabaseActive(server, null, null, lifecycle));
        assertFalse(CommonBootstrap.questDatabaseActive(server, server, null, null));
        assertFalse(CommonBootstrap.questDatabaseActive(server, server, server, lifecycle));
        assertFalse(CommonBootstrap.questDatabaseActive(null, null, null, lifecycle));
    }

    private QuestSyncResponder responder() {
        return new QuestSyncResponder(
            new QuestDatabaseQuestSyncSource(serverDb, recipient -> VIEWER), recordingSender());
    }

    private QuestSyncResponder.Sender recordingSender() {
        return (recipient, packet) -> sentPackets.add(packet);
    }

    private void deliverAllToClient() {
        for (Packet packet : sentPackets) {
            QuestingFragment fragment = QuestSyncTransportPackets.extractFragment(packet).orElseThrow();
            session.accept(fragment);
        }
    }
}
