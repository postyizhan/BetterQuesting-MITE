package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncClientSession;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import fi.dy.masa.malilib.event.TickHandler;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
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

    private static final int EXPIRE_INTERVAL_TICKS = 20;

    private static final QuestSyncClientWiring PRODUCTION = new QuestSyncClientWiring(
        QuestDatabase.INSTANCE,
        () -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            return minecraft != null && minecraft.isIntegratedServerRunning();
        },
        System::nanoTime,
        Network::sendToServer);

    /** 只注册一次 tick handler；重复调用不抛异常（ManyLib 侧不保证幂等）。 */
    private static boolean tickHandlerRegistered;

    /** 创建每个连接一份的 {@link QuestSyncClientSession}；抽成可注入是为了让测试能拿到会话对象。 */
    @FunctionalInterface
    interface SessionFactory {
        QuestSyncClientSession create(
            QuestDatabase database, BooleanSupplier integratedServer, LongSupplier nanoClock);
    }

    private final QuestDatabase database;
    private final IntegratedServerFlag integratedServer;
    private final LongSupplier nanoClock;
    private final Sender sender;
    private final SessionFactory sessionFactory;
    private QuestSyncClientSession session;
    private int ticksSinceExpire;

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
        this.database = Objects.requireNonNull(database, "database");
        this.integratedServer = Objects.requireNonNull(integratedServer, "integratedServer");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.sessionFactory = Objects.requireNonNull(sessionFactory, "sessionFactory");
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
                        minecraft -> PRODUCTION.tick(System.nanoTime()));
                    tickHandlerRegistered = true;
                }
            }
        } catch (RuntimeException | Error failure) {
            logFailure("register the client quest-sync tick handler", failure);
        }
    }

    /**
     * 连接建立（含单人）时调用。{@code handler} 只用于签名对称，本接线不按连接绑定：
     * 客户端同一时刻只有一条连接，重复调用按「重连」处理，先关掉旧会话。
     */
    public static void onLogin(NetClientHandler handler) {
        try {
            PRODUCTION.login();
        } catch (RuntimeException | Error failure) {
            logFailure("start a client quest-sync session", failure);
        }
    }

    /** 断开连接时调用；幂等且 null 安全。 */
    public static void onTerminal(NetClientHandler handler) {
        try {
            PRODUCTION.closeSession();
        } catch (RuntimeException | Error failure) {
            logFailure("close a client quest-sync session", failure);
        }
    }

    private static void receiveFromRic(EntityPlayer player, QuestingFragment fragment) {
        PRODUCTION.receive(player, fragment);
    }

    void login() {
        closeSession();
        if (integratedServer.integratedServerRunning()) {
            return;
        }
        QuestSyncClientSession created = sessionFactory.create(
            database, integratedServer::integratedServerRunning, nanoClock);
        Packet packet = QuestSyncTransportPackets.c2s(new QuestSyncRequest(true, true, List.of()));
        if (QuestSyncTransportPackets.isRejected(packet)) {
            created.close();
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting could not encode the quest-sync login request; "
                    + "no quest sync will happen on this connection");
            return;
        }
        session = created;
        try {
            sender.send(packet);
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
    void receive(EntityPlayer player, QuestingFragment fragment) {
        QuestSyncClientSession current = session;
        if (current == null) {
            return;
        }
        try {
            QuestSyncClientSession.Outcome outcome = current.accept(fragment);
            if (outcome == QuestSyncClientSession.Outcome.APPLIED) {
                BetterQuestingMod.LOGGER.info(
                    "BetterQuesting quest sync applied; the client quest database now holds {} quests",
                    database.size());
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
        session = null;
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
