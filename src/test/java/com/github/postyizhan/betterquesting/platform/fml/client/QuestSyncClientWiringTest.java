package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.questsync.QuestDatabaseQuestSyncSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncClientSession;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncResponder;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.StandardRewardFactories;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.StandardTaskFactories;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import org.junit.jupiter.api.Test;

/**
 * 客户端任务同步接线的单元测试：全部走包级构造器注入，不加载 Minecraft。
 *
 * <p>分片一律由服务端 {@link QuestSyncResponder} 对一条独立的 {@link QuestDatabase} 真实生成，
 * 再经 {@code QuestSyncTransportPackets.extractFragment} 取出，而不是手工拼 NBT。</p>
 */
class QuestSyncClientWiringTest {
    private static final UUID VIEWER = new UUID(11L, 1_100L);
    private static final Object RECIPIENT = new Object();

    /** 1. 非单人登录：恰好发 1 个 C2S 包，能解回 config/progress=true、请求全库。 */
    @Test
    void dedicatedLoginSendsExactlyOneRequestForEverything() {
        List<Packet> sent = new ArrayList<>();
        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            new QuestDatabase(), () -> false, System::nanoTime, sent::add);

        wiring.login();

        assertEquals(1, sent.size());
        QuestSyncRequest request = QuestSyncTransportPackets.extractRequest(sent.get(0)).orElse(null);
        assertNotNull(request, "发出的包应当能解回一条 C2S 请求");
        assertTrue(request.getConfig());
        assertTrue(request.getProgress());
        assertTrue(request.requestsEverything());
        assertTrue(request.requestIds().isEmpty());
    }

    /** 2. 单人登录：不发包、会话不建立，随后送来的合法分片不改变数据库。 */
    @Test
    void integratedServerLoginSendsNothingAndBuildsNoSession() {
        QuestDatabase clientDb = new QuestDatabase();
        UUID local = UUID.randomUUID();
        clientDb.createNew(local).setProperty(NativeProps.NAME, "Local");
        List<Packet> sent = new ArrayList<>();
        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            clientDb, () -> true, System::nanoTime, sent::add);

        wiring.login();
        // merge=false 的全库回包若被应用会先清库；库里原任务还在，说明它根本没被处理
        wiring.receive(null, serverFragment("Server only"));

        assertTrue(sent.isEmpty());
        assertEquals(1, clientDb.size());
        assertEquals("Local", clientDb.get(local).getProperty(NativeProps.NAME));
    }

    /** 3. 服务端 responder 生成的分片送进 receive 后，客户端独立任务库出现任务（单包）。 */
    @Test
    void receiveAppliesResponderFragmentIntoClientDatabase() {
        QuestDatabase clientDb = new QuestDatabase();
        UUID serverQuest = UUID.randomUUID();
        QuestingFragment fragment = serverFragment(serverQuest, "From server");

        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            clientDb, () -> false, System::nanoTime, packet -> { });
        wiring.login();
        wiring.receive(null, fragment);

        assertEquals(1, clientDb.size());
        assertEquals("From server", clientDb.get(serverQuest).getProperty(NativeProps.NAME));
    }

    /** 4. onTerminal 之后再送分片：不抛异常、数据库不变；会话确实被关闭；重复调用无害。 */
    @Test
    void receiveAfterTerminalIsIgnored() {
        QuestDatabase clientDb = new QuestDatabase();
        UUID local = UUID.randomUUID();
        clientDb.createNew(local).setProperty(NativeProps.NAME, "Local");
        QuestingFragment fragment = serverFragment("Server only");
        List<QuestSyncClientSession> created = new ArrayList<>();

        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            clientDb, () -> false, System::nanoTime, packet -> { },
            (database, integratedServer, nanoClock, onAssembled) -> {
                QuestSyncClientSession session =
                    new QuestSyncClientSession(database, integratedServer, nanoClock);
                created.add(session);
                return session;
            });
        wiring.login();
        QuestSyncClientSession live = created.get(0);
        // 对照：关闭前多片回包的第一片是合法的，只 PENDING、不动任务库
        QuestingFragment first = largeTransfer().get(0);
        assertEquals(QuestSyncClientSession.Outcome.PENDING, live.accept(first),
            "关闭前该分片应当被接受，否则后面的 REJECTED 不能归因于关闭");
        wiring.closeSession();
        wiring.closeSession();

        // 已关闭的会话把一切分片收敛成 REJECTED（QuestSyncClientSession.accept 的既有语义）
        assertEquals(QuestSyncClientSession.Outcome.REJECTED, live.accept(first),
            "onTerminal 必须关闭当前会话");
        // 经接线送进来的是一份 merge=false 的全库回包：若会话没关，它会先清库
        assertDoesNotThrow(() -> wiring.receive(null, fragment));
        assertEquals(1, clientDb.size());
        assertEquals("Local", clientDb.get(local).getProperty(NativeProps.NAME));
    }

    /**
     * 5. 重复登录：旧会话被关闭、新会话重建。两次登录各发 1 个包。
     *
     * <p>判据一（会话身份）：用 {@code SessionFactory} 记下每次创建的会话，第二次登录后
     * 断言拿到的是两个不同对象。判据二（旧会话已关闭）：旧会话里先喂一片，确认它是
     * {@code PENDING}；重新登录后对同一片再 {@code accept}——会话若还活着应当是
     * {@code DUPLICATE}（等价于 {@code PENDING}），已关闭则被收敛成 {@code REJECTED}。
     * 判据三（新会话可用）：新会话收齐一条完整回包照常应用。</p>
     */
    @Test
    void repeatedLoginClosesTheOldSessionAndRebuilds() {
        QuestDatabase clientDb = new QuestDatabase();
        List<Packet> sent = new ArrayList<>();
        long[] clock = {1_000L};
        List<QuestSyncClientSession> created = new ArrayList<>();
        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            clientDb, () -> false, () -> clock[0], sent::add,
            (database, integratedServer, nanoClock, onAssembled) -> {
                QuestSyncClientSession session =
                    new QuestSyncClientSession(database, integratedServer, nanoClock);
                created.add(session);
                return session;
            });
        List<QuestingFragment> transfer = largeTransfer();

        wiring.login();
        clock[0] = clock[0] + 1L;
        wiring.receive(null, transfer.get(0));
        assertEquals(1, created.size());
        QuestSyncClientSession oldSession = created.get(0);
        // 旧会话还活着：同一片再来是重复，不是拒绝
        assertEquals(QuestSyncClientSession.Outcome.PENDING, oldSession.accept(transfer.get(0)));

        wiring.login();

        assertEquals(2, sent.size());
        assertEquals(2, created.size());
        assertNotNull(QuestSyncTransportPackets.extractRequest(sent.get(1)).orElse(null));
        assertNotSame(created.get(0), created.get(1), "重新登录必须创建新会话");
        assertEquals(QuestSyncClientSession.Outcome.REJECTED, oldSession.accept(transfer.get(0)),
            "旧会话必须已关闭");

        // 对照：新会话自己收齐一条完整回包照常应用，说明它确实可用
        UUID fresh = UUID.randomUUID();
        wiring.receive(null, serverFragment(fresh, "Fresh"));
        assertEquals("Fresh", clientDb.get(fresh).getProperty(NativeProps.NAME));
    }

    /**
     * 6. tick 节流：会话建立后，前 19 次 tick 都不触发空闲超时，第 20 次才触发。
     *
     * <p>{@code accept} 与 {@code expireIdle} 每次都会读一次时钟，所以判据是「时钟被读了
     * 几次」：登录本身不读时钟，每喂一片读一次，每次真正执行的 {@code expireIdle} 读一次。
     * 时钟保持不动，避开超时语义，只观测节流。</p>
     */
    @Test
    void tickExpiresIdleTransfersOnlyEveryTwentyTicks() {
        QuestDatabase clientDb = new QuestDatabase();
        long[] clock = {1_000L};
        int[] clockReads = {0};
        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            clientDb, () -> false, () -> {
                clockReads[0]++;
                return clock[0];
            }, packet -> { });
        wiring.login();
        assertEquals(0, clockReads[0], "登录不读时钟");
        assertTrue(clientDb.isEmpty());

        // 没有会话时 tick 不读时钟
        QuestSyncClientWiring sessionless = new QuestSyncClientWiring(
            new QuestDatabase(), () -> false, () -> {
                clockReads[0] = -1_000;
                return clock[0];
            }, packet -> { });
        sessionless.tick(clock[0]);
        assertEquals(0, clockReads[0], "没有会话时 tick 不应读时钟");

        for (int index = 0; index < 19; index++) {
            wiring.tick(clock[0]);
        }
        assertEquals(0, clockReads[0], "前 19 次 tick 不应调 expireIdle");

        wiring.tick(clock[0]);
        assertEquals(1, clockReads[0], "第 20 次 tick 应调一次 expireIdle");

        // 对照：再 tick 19 次仍只读过 1 次，确认计数器确实被重置而不是持续累加
        for (int index = 0; index < 19; index++) {
            wiring.tick(clock[0]);
        }
        assertEquals(1, clockReads[0]);
        wiring.tick(clock[0]);
        assertEquals(2, clockReads[0]);
    }

    /** 7. sender 抛异常：不逃出 login，也不留下无人请求的会话。 */
    @Test
    void senderFailureDoesNotEscapeLoginAndLeavesNoSession() {
        QuestDatabase clientDb = new QuestDatabase();
        UUID local = UUID.randomUUID();
        clientDb.createNew(local).setProperty(NativeProps.NAME, "Local");
        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            clientDb, () -> false, System::nanoTime, packet -> {
                throw new IllegalStateException("send failed");
            });

        assertDoesNotThrow(wiring::login);

        // 若会话仍存在，这份 merge=false 的回包会先清库
        wiring.receive(null, serverFragment("Server only"));
        assertEquals(1, clientDb.size());
        assertEquals("Local", clientDb.get(local).getProperty(NativeProps.NAME));
    }

    /** 8. receive 在应用阶段抛异常：被吞掉，不逃进包处理。 */
    @Test
    void applyFailureIsContained() {
        QuestDatabase hostile = new QuestDatabase() {
            @Override
            public synchronized void clear() {
                throw new IllegalStateException("database refused to clear");
            }
        };
        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            hostile, () -> false, System::nanoTime, packet -> { });
        wiring.login();

        assertDoesNotThrow(() -> wiring.receive(null, serverFragment("From server")));
    }

    /**
     * 9. 调试日志的四个观测点按顺序各记一行。fixture 是单任务回包，只有一片，
     * 所以 received 行恰好一条；若换成多片回包，received 行数按分片数计。
     */
    @Test
    void debugLogRecordsTheFourObservationPointsInOrder() {
        QuestDatabase clientDb = new QuestDatabase();
        List<Packet> sent = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            clientDb, () -> false, System::nanoTime, sent::add, QuestSyncClientSession::new, logs::add);

        wiring.login();
        wiring.receive(null, serverFragment("From server"));

        assertEquals(4, logs.size());
        assertTrue(logs.get(0).contains("sent login request"), logs.get(0));
        assertTrue(logs.get(1).contains("received fragment"), logs.get(1));
        assertTrue(logs.get(2).contains("assembled payload"), logs.get(2));
        assertTrue(logs.get(2).contains("entries"), logs.get(2));
        assertTrue(logs.get(3).contains("applied"), logs.get(3));
        assertTrue(logs.get(3).contains("holds 1"), logs.get(3));
    }

    @Test
    void appliedCompletionIsScopedToTheCurrentConnection() {
        QuestDatabase clientDb = new QuestDatabase();
        QuestSyncClientWiring wiring = new QuestSyncClientWiring(
            clientDb, () -> false, System::nanoTime, ignored -> { });
        Object first = new Object();
        Object second = new Object();
        UUID id = new UUID(0, 1);
        QuestDatabase serverDb = new QuestDatabase();
        serverDb.createNew(id).setComplete(VIEWER, 1L);

        wiring.loginConnection(first);
        assertTrue(wiring.completedQuestIds(first, VIEWER).isEmpty());
        QuestingFragment fragment = fragmentsOf(serverDb, true).get(0);
        wiring.receive(first, fragment);
        assertEquals(Set.of(id), wiring.completedQuestIds(first, VIEWER));
        assertTrue(wiring.completedQuestIds(second, VIEWER).isEmpty());

        wiring.loginConnection(second);
        wiring.receive(first, fragment);
        assertTrue(wiring.completedQuestIds(first, VIEWER).isEmpty());
        assertTrue(wiring.completedQuestIds(second, VIEWER).isEmpty());
        assertTrue(clientDb.isEmpty());
    }

    @Test
    void detailsReadTheAppliedDefinitionForTheCurrentConnection() {
        StandardTaskFactories.register();
        StandardRewardFactories.register();
        var wiring = new QuestSyncClientWiring(new QuestDatabase(), () -> false, System::nanoTime, ignored -> {});
        Object handler = new Object();
        UUID id = new UUID(0, 55);
        QuestDatabase server = new QuestDatabase();
        var quest = server.createNew(id);
        quest.setProperty(NativeProps.NAME, "Remote title");
        quest.setProperty(NativeProps.DESC, "Remote description");
        quest.getTasks().add(0, new TaskCheckbox());
        var item = new ItemTypeSpec();
        item.itemId = "minecraft:diamond";
        item.amount = 3;
        var reward = new RewardItem();
        reward.items.add(item);
        quest.getRewards().add(0, reward);
        wiring.loginConnection(handler);
        assertTrue(wiring.questDetail(handler, id).isEmpty());

        for (QuestingFragment fragment : fragmentsOf(server, true)) {
            wiring.receive(handler, fragment);
        }
        var detail = wiring.questDetail(handler, id).orElseThrow();
        assertEquals("Remote title", detail.title());
        assertEquals("Remote description", detail.description());
        assertEquals(List.of("bq_standard.task.checkbox"), detail.objectives());
        var stack = detail.rewards().get(0).items().get(0);
        assertEquals("minecraft:diamond", stack.item().itemId);
        assertEquals(3, stack.count());

        wiring.loginConnection(new Object());
        assertTrue(wiring.questDetail(handler, id).isEmpty());
    }

    @Test
    void searchReadsAppliedDefinitionsAfterFullSyncAndReusesThemForProgressOnlyUpdates() {
        var wiring = new QuestSyncClientWiring(new QuestDatabase(), () -> false, System::nanoTime, ignored -> {});
        Object handler = new Object();
        UUID id = new UUID(0, 1);
        QuestDatabase server = new QuestDatabase();
        var quest = server.createNew(id);
        quest.setProperty(NativeProps.NAME, "Iron");
        var edit = new QuestSyncRequest(true, false, List.of(id));
        wiring.loginConnection(handler);

        fragmentsOf(server, edit).forEach(fragment -> wiring.receive(handler, fragment));
        assertTrue(wiring.searchDefinitions(handler).isEmpty(), "An early delta is still a partial catalog");
        fragmentsOf(server, true).forEach(fragment -> wiring.receive(handler, fragment));
        var definitions = wiring.searchDefinitions(handler).orElseThrow();
        assertEquals("Iron", definitions.get(id).title());

        quest.setComplete(VIEWER, 3L);
        fragmentsOf(server, new QuestSyncRequest(false, true, List.of(id)))
            .forEach(fragment -> wiring.receive(handler, fragment));
        assertEquals(Set.of(id), wiring.completedQuestIds(handler, VIEWER));
        assertSame(definitions, wiring.searchDefinitions(handler).orElseThrow());

        quest.setProperty(NativeProps.NAME, "Steel");
        quest.setProperty(NativeProps.DESC, "Updated description");
        fragmentsOf(server, edit).forEach(fragment -> wiring.receive(handler, fragment));
        var updated = wiring.searchDefinitions(handler).orElseThrow();
        assertEquals("Steel", updated.get(id).title());
        assertEquals("Updated description", updated.get(id).description());
        assertEquals("Iron", definitions.get(id).title());

        Object next = new Object();
        wiring.loginConnection(next);
        assertTrue(wiring.searchDefinitions(handler).isEmpty());
        assertTrue(wiring.searchDefinitions(next).isEmpty());
    }

    /** 单任务回包只有一片，直接取出。 */
    private static QuestingFragment serverFragment(String name) {
        return serverFragment(UUID.randomUUID(), name);
    }

    private static QuestingFragment serverFragment(UUID questId, String name) {
        QuestDatabase serverDb = new QuestDatabase();
        serverDb.createNew(questId).setProperty(NativeProps.NAME, name);
        List<QuestingFragment> fragments = fragmentsOf(serverDb, true);
        assertEquals(1, fragments.size(), "单个任务的回包应当只有一片");
        return fragments.get(0);
    }

    /** 40 个 2KiB 描述的任务：回包被切成多片。 */
    private static List<QuestingFragment> largeTransfer() {
        QuestDatabase serverDb = new QuestDatabase();
        for (int index = 0; index < 40; index++) {
            serverDb.createNew(UUID.randomUUID()).setProperty(NativeProps.DESC, "d".repeat(2048));
        }
        List<QuestingFragment> fragments = fragmentsOf(serverDb, true);
        assertTrue(fragments.size() > 1);
        return fragments;
    }

    private static List<QuestingFragment> fragmentsOf(QuestDatabase serverDb, boolean withProgress) {
        return fragmentsOf(serverDb, new QuestSyncRequest(true, withProgress, List.of()));
    }

    private static List<QuestingFragment> fragmentsOf(QuestDatabase serverDb, QuestSyncRequest request) {
        List<Packet> packets = new ArrayList<>();
        QuestSyncResponder responder = new QuestSyncResponder(
            new QuestDatabaseQuestSyncSource(serverDb, recipient -> VIEWER),
            (recipient, packet) -> packets.add(packet));
        assertTrue(responder.receive(RECIPIENT, request) > 0);
        List<QuestingFragment> fragments = new ArrayList<>();
        for (Packet packet : packets) {
            fragments.add(QuestSyncTransportPackets.extractFragment(packet).orElseThrow());
        }
        return fragments;
    }
}
