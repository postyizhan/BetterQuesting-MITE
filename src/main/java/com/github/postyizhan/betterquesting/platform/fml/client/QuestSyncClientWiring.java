package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestDetail;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.Definition;
import com.github.postyizhan.betterquesting.client.gui.QuestObjective;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncClientSession;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncPayload;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemType;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import fi.dy.masa.malilib.event.TickHandler;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;

/**
 * 任务同步（上游 {@code NetQuestSync}）的客户端接线：登录时向服务端请求全库配置与进度，
 * 把 S2C 分片交给 {@link QuestSyncClientSession} 重组并应用进客户端任务库。
 *
 * <p><b>只在客户端主线程调用。</b>RIC 在 tick 排空读包队列时调用 {@code Packet.apply}，
 * 与 {@code handleLogin} / tick handler 同在主线程，本类不做任何线程切换。</p>
 *
 * <p><b>相对上游的收紧：单人模式不建会话、不发请求。</b>上游的
 * {@code NetBulkSync.sendSync}（NetBulkSync.java:61）不区分单人专用服，一律
 * {@code NetQuestSync.sendSync(player, null, true, true)}；而全库配置同步的回包是
 * {@code merge=false}，{@code QuestSyncApplier.apply} 会先 {@link QuestDatabase#clear()}。
 * 单人模式下客户端与内置服务端共用同一个 {@code QuestDatabase.INSTANCE}，把这份回包
 * 应用进去等于清掉服务端的权威进度、再按「只带观看者进度」的回包重建，其他玩家的
 * 完成记录会丢失。因此内置服务器在运行时本接线直接跳过。</p>
 *
 * <p><b>调试日志（默认关闭）。</b>系统属性 {@code -Dbq.debug.questsync=1}（或 {@code =true}）
 * 开启，见 {@link QuestSyncDebug}。共四个观测点，全部走注入的 {@link DebugLog}：
 * 发送登录请求、收到分片、分片重组并解码完成、应用成功（含任务数）。</p>
 *
 * <p><b>行为变化：</b>原有「应用成功」INFO 保持无条件输出（本次未改其行为）；
 * {@code -Dbq.debug.questsync=1} 额外增加四条 INFO（发送请求 / 收到分片 / 重组完成 / 应用成功），
 * 默认关闭时不产生任何额外输出；失败路径的 warn/error 始终可见。</p>
 */
public final class QuestSyncClientWiring {
    @FunctionalInterface
    interface Sender {
        void send(Packet packet);
    }

    @FunctionalInterface
    interface IntegratedServerFlag {
        boolean integratedServerRunning();
    }

    /** 调试日志出口；生产实现是 {@link QuestSyncDebug#info}（受系统属性开关控制），测试注入收集器。 */
    @FunctionalInterface
    interface DebugLog {
        void log(String message);
    }

    private static final int EXPIRE_INTERVAL_TICKS = 20;

    private static final QuestSyncClientWiring PRODUCTION = new QuestSyncClientWiring(
        new QuestDatabase(),
        () -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            return minecraft != null && minecraft.isIntegratedServerRunning();
        },
        System::nanoTime,
        Network::sendToServer,
        QuestSyncClientSession::new,
        QuestSyncDebug::info,
        MiteQuestTooltips::resolveItem);

    /** 只注册一次 tick handler；重复调用不抛异常（ManyLib 侧不保证幂等）。 */
    private static boolean tickHandlerRegistered;

    /**
     * 创建每个连接一份的 {@link QuestSyncClientSession}；抽成可注入是为了让测试能拿到会话对象。
     * {@code onAssembled} 是会话的观测钩子（重组并解码成功后、应用前），必须原样交给会话。
     */
    @FunctionalInterface
    interface SessionFactory {
        QuestSyncClientSession create(
            QuestDatabase database,
            BooleanSupplier integratedServer,
            LongSupplier nanoClock,
            Consumer<QuestSyncPayload> onAssembled
        );
    }

    private final QuestDatabase database;
    private final IntegratedServerFlag integratedServer;
    private final LongSupplier nanoClock;
    private final Sender sender;
    private final SessionFactory sessionFactory;
    private final DebugLog debugLog;
    private final QuestTooltipView tooltips;
    private QuestSyncClientSession session;
    private Object connection;
    private int ticksSinceExpire;
    private boolean fullDefinitionsReceived;
    private long searchDefinitionRevision;
    private Map<UUID, Definition> searchDefinitions;

    QuestSyncClientWiring(
        QuestDatabase database,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender
    ) {
        this(database, integratedServer, nanoClock, sender, QuestSyncClientSession::new);
    }

    QuestSyncClientWiring(
        QuestDatabase database,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender,
        SessionFactory sessionFactory
    ) {
        this(database, integratedServer, nanoClock, sender, sessionFactory, QuestSyncDebug::info);
    }

    QuestSyncClientWiring(
        QuestDatabase database,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender,
        SessionFactory sessionFactory,
        DebugLog debugLog
    ) {
        this(database, integratedServer, nanoClock, sender, sessionFactory, debugLog, id -> null);
    }

    QuestSyncClientWiring(
        QuestDatabase database,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender,
        SessionFactory sessionFactory,
        DebugLog debugLog,
        Function<String, ItemType> resolveTooltipItem
    ) {
        this.database = Objects.requireNonNull(database, "database");
        this.integratedServer = Objects.requireNonNull(integratedServer, "integratedServer");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.sessionFactory = Objects.requireNonNull(sessionFactory, "sessionFactory");
        this.debugLog = Objects.requireNonNull(debugLog, "debugLog");
        this.tooltips = new QuestTooltipView(database, resolveTooltipItem);
    }

    /**
     * 注册 S2C reader 与 tick handler。两件事各自兜底：任一步失败只意味着对应链路不通，
     * 不能抛到 {@code BetterQuestingClientMod.onInitializeClient} 去拖垮客户端启动。
     * 也正因为如此，tick handler 不放在静态初始化块里——静态块抛异常会变成
     * {@code ExceptionInInitializerError}，方法内的 try/catch 拦不住。
     */
    public static void registerReader() {
        try {
            QuestSyncTransportPackets.registerClient(QuestSyncClientWiring::receiveFromRic);
        } catch (RuntimeException | Error failure) {
            logFailure("register the client quest-sync reader", failure);
        }
        try {
            synchronized (QuestSyncClientWiring.class) {
                if (!tickHandlerRegistered) {
                    TickHandler.getInstance().registerClientTickHandler(
                        minecraft -> {
                            PRODUCTION.tick(System.nanoTime());
                            PRODUCTION.sampleTooltips(() -> MiteQuestTooltips.viewerId(minecraft.thePlayer));
                        });
                    tickHandlerRegistered = true;
                }
            }
        } catch (RuntimeException | Error failure) {
            logFailure("register the client quest-sync tick handler", failure);
        }
    }

    /** Opens the quest-sync session for this connection. */
    public static void onLogin(NetClientHandler handler) {
        try {
            PRODUCTION.loginConnection(handler);
        } catch (RuntimeException | Error failure) {
            logFailure("start a client quest-sync session", failure);
        }
    }

    /** 断开连接时调用；幂等且 null 安全。 */
    public static void onTerminal(NetClientHandler handler) {
        try {
            if (PRODUCTION.connection == handler) {
                PRODUCTION.closeSession();
            }
        } catch (RuntimeException | Error failure) {
            logFailure("close a client quest-sync session", failure);
        }
    }

    private static void receiveFromRic(EntityPlayer player, QuestingFragment fragment) {
        if (player instanceof EntityClientPlayerMP clientPlayer) {
            PRODUCTION.receive(clientPlayer.sendQueue, fragment);
        }
    }

    static Set<UUID> currentCompletion(NetClientHandler handler, UUID viewer) {
        return PRODUCTION.completedQuestIds(handler, viewer);
    }

    static Boolean currentQuestCompletion(NetClientHandler handler, UUID questId, UUID viewer) {
        QuestSyncClientSession current = PRODUCTION.session;
        if (handler == null || handler != PRODUCTION.connection || current == null || questId == null) {
            return null;
        }
        return current.questCompletion(questId, viewer);
    }

    /** Returns the remote client quest database when connected to a dedicated server, else the host singleton. */
    static QuestDatabase activeDatabase() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && !mc.isIntegratedServerRunning()
            && PRODUCTION.connection != null && PRODUCTION.session != null) {
            return PRODUCTION.database;
        }
        return QuestDatabase.INSTANCE;
    }

    static Optional<QuestDetail> currentDetail(NetClientHandler handler, UUID quest) {
        return PRODUCTION.questDetail(handler, quest);
    }

    static Optional<List<QuestObjective>> currentObjectives(NetClientHandler handler, UUID quest, UUID viewer) {
        return PRODUCTION.questObjectives(handler, quest, viewer);
    }

    static Optional<Map<UUID, Definition>> currentSearchDefinitions(NetClientHandler handler) {
        return PRODUCTION.searchDefinitions(handler);
    }

    /** Captures searchable text after full sync and reuses it across progress packets. */
    Optional<Map<UUID, Definition>> searchDefinitions(Object handler) {
        if (handler == null || handler != connection || session == null || !fullDefinitionsReceived) {
            return Optional.empty();
        }
        long revision = session.definitionRevision();
        if (searchDefinitions == null || searchDefinitionRevision != revision) {
            searchDefinitions = DatabaseQuestLineSource.captureDefinitions(database);
            searchDefinitionRevision = revision;
        }
        return Optional.of(searchDefinitions);
    }

    static QuestTooltipView currentTooltip(NetClientHandler handler) {
        return PRODUCTION.tooltipView(handler);
    }

    QuestTooltipView tooltipView(Object handler) {
        return handler != null && handler == connection && session != null ? tooltips : null;
    }

    void sampleTooltips(Supplier<UUID> viewer) {
        QuestSyncClientSession current = session;
        if (current == null) return;
        try {
            tooltips.sampleHover(viewer, current::questCompletion);
        } catch (RuntimeException failure) {
            logFailure("sample client item tooltip progress", failure);
        }
    }

    static void refreshDefinitions(NetClientHandler handler, List<UUID> quests) {
        if (handler != null && PRODUCTION.connection == handler && PRODUCTION.session != null && !quests.isEmpty()) {
            try {
                Packet packet = QuestSyncTransportPackets.c2s(new QuestSyncRequest(true, true, quests));
                if (!QuestSyncTransportPackets.isRejected(packet)) PRODUCTION.sender.send(packet);
            } catch (RuntimeException failure) {
                logFailure("refresh a saved quest definition", failure);
            }
        }
    }

    Optional<QuestDetail> questDetail(Object handler, UUID quest) {
        return handler != null && handler == connection && session != null
            ? Optional.ofNullable(database.get(quest)).map(QuestDetail::capture) : Optional.empty();
    }

    Optional<List<QuestObjective>> questObjectives(Object handler, UUID quest, UUID viewer) {
        QuestSyncClientSession current = session;
        if (handler == null || handler != connection || current == null) return Optional.empty();
        return Optional.ofNullable(database.get(quest))
            .map(value -> QuestObjective.capture(value, viewer, index -> current.hasTaskProgress(quest, index)));
    }

    Set<UUID> completedQuestIds(Object handler, UUID viewer) {
        return handler != null && handler == connection && session != null
            ? session.completedQuestIds(viewer) : Set.of();
    }

    void login() {
        loginConnection(null);
    }

    void loginConnection(Object handler) {
        closeSession();
        if (integratedServer.integratedServerRunning()) {
            return;
        }
        if (handler != null) {
            database.clear();
        }
        QuestSyncClientSession created = sessionFactory.create(
            database,
            integratedServer::integratedServerRunning,
            nanoClock,
            payload -> {
                fullDefinitionsReceived |= !payload.merge();
                debugLog.log("assembled payload (" + payload.entries().size() + " entries, merge="
                    + payload.merge() + ", resetCompletion=" + payload.resetCompletion() + ")");
            });
        QuestSyncRequest request = new QuestSyncRequest(true, true, List.of());
        Packet packet = QuestSyncTransportPackets.c2s(request);
        if (QuestSyncTransportPackets.isRejected(packet)) {
            created.close();
            debugLog.log("login request could not be encoded; no quest sync on this connection");
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting could not encode the quest-sync login request; "
                    + "no quest sync will happen on this connection");
            return;
        }
        connection = handler;
        session = created;
        try {
            sender.send(packet);
            debugLog.log("sent login request (config=" + request.getConfig() + ", progress="
                + request.getProgress() + ", all ids=" + request.requestIds().isEmpty() + ")");
        } catch (RuntimeException | Error failure) {
            // 请求没发出去就不会有回包：关掉会话，避免之后到达的分片落进一条无人请求的传输
            closeSession();
            logFailure("send the quest-sync login request", failure);
        }
    }

    /**
     * 处理一个到达的 S2C 分片。没有会话时直接返回。
     *
     * <p>{@link QuestSyncClientSession#accept} 在应用阶段抛出的异常在这里被吞掉并记 error：
     * 此时任务库可能已被部分修改，但 RIC 直接从原版包处理调用 {@code Packet.apply}，
     * 异常不能逃出去。</p>
     */
    void receive(Object handler, QuestingFragment fragment) {
        QuestSyncClientSession current = session;
        if (current == null || handler != connection) {
            return;
        }
        if (fragment != null) {
            debugLog.log("received fragment " + fragment.fragmentIndex() + "/" + fragment.fragmentCount()
                + " (transferId=" + fragment.transferId() + ", totalLength=" + fragment.totalLength()
                + " bytes)");
        }
        long definitionRevision = current.definitionRevision();
        try {
            QuestSyncClientSession.Outcome outcome = current.accept(fragment);
            if (outcome == QuestSyncClientSession.Outcome.APPLIED) {
                if (definitionRevision != current.definitionRevision()) {
                    try {
                        tooltips.rebuild();
                    } catch (RuntimeException | LinkageError failure) {
                        logFailure("index client item tooltips", failure);
                    }
                }
                BetterQuestingMod.LOGGER.info(
                    "BetterQuesting quest sync applied; the client quest database now holds {} quests",
                    database.size());
                debugLog.log("applied; the client quest database now holds " + database.size() + " quests");
                com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh.refreshIfNeeded();
            } else if (outcome == QuestSyncClientSession.Outcome.REJECTED) {
                BetterQuestingMod.LOGGER.warn(
                    "BetterQuesting rejected a quest-sync fragment; the quest database is unchanged");
            }
        } catch (RuntimeException | Error failure) {
            // 应用可能已清库或部分写入：关掉会话，避免后续分片落在半应用状态上继续写
            closeSession();
            logFailure("apply a quest-sync fragment", failure);
        }
    }

    /**
     * 每 {@value #EXPIRE_INTERVAL_TICKS} 个 tick 清理一次空闲超时的传输。
     * {@code nanoTime} 只用于与登录同步接线保持同一回调签名；超时判定读的是会话自己的时钟。
     */
    void tick(long nanoTime) {
        QuestSyncClientSession current = session;
        if (current == null) {
            ticksSinceExpire = 0;
            return;
        }
        if (++ticksSinceExpire < EXPIRE_INTERVAL_TICKS) {
            return;
        }
        ticksSinceExpire = 0;
        try {
            current.expireIdle();
        } catch (RuntimeException | Error failure) {
            logFailure("expire idle quest-sync fragments", failure);
        }
    }

    void closeSession() {
        QuestSyncClientSession current = session;
        connection = null;
        session = null;
        fullDefinitionsReceived = false;
        searchDefinitions = null;
        tooltips.clear();
        if (current != null) {
            current.close();
        }
    }

    private static void logFailure(String operation, Throwable failure) {
        try {
            BetterQuestingMod.LOGGER.error("BetterQuesting could not {}", operation, failure);
        } catch (RuntimeException | Error ignored) {
        }
    }
}
