package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.storage.INameCache;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.name.NameSyncClientSession;
import com.github.postyizhan.betterquesting.network.name.NameSyncRequest;
import com.github.postyizhan.betterquesting.network.name.NameSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.storage.NameCache;
import fi.dy.masa.malilib.event.TickHandler;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;

/**
 * 名称缓存同步（上游 {@code NetNameSync}）的客户端接线：登录时向服务端发一条全量
 * {@code nreq} 请求，把 {@code nname} 分片交给 {@link NameSyncClientSession} 重组，
 * 再由 {@code NameSyncApplier} 应用进客户端名称缓存。本类只做这四件事，不做别的。
 *
 * <p><b>只在客户端主线程调用。</b>RIC 在 tick 排空读包队列时调用 {@code Packet.apply}，
 * 与 {@code handleLogin} / tick handler 同在主线程，本类不做任何线程切换。</p>
 *
 * <p><b>回包写进每次连接独立的会话缓存，不碰 {@code NameCache.INSTANCE}。</b>
 * {@code NameCache.INSTANCE} 在单人/集成服务器下就是服务端的持久化缓存。若把远程回包写进去，
 * 退出单人后仍在异步停服的旧服可能把它保存进旧存档；旧服加载/保存也可能清掉远程条目。
 * 本类因此在登录时为这条连接新建一个 {@link NameCache}，会话只写它；收到完整回包后把缓存
 * 经交付出口（{@link AppliedCacheSink}）交给消费方，随后立即释放接收会话与缓存引用
 * （成功见 {@link #releaseAppliedSession()}，断开见 {@link #closeSession()}）。
 * 远程名称因此永远不会进入任何单机存档，也不会在本次请求结束后继续被接线持有。</p>
 *
 * <p><b>单人/集成服务器仍然早退：不建会话、不发请求。</b>单人下没有「远程」名称来源：
 * 客户端与内置服务端同进程，服务端 {@code NameCacheNameSyncSource} 读的就是本机存档的
 * 权威缓存，本机玩家自己的名称也由登录快照（{@code LoginNameSnapshot}）携带。发一条
 * 全量请求只会得到同一份数据的回环，没有新信息，所以登录时直接跳过。</p>
 *
 * <p><b>调试日志（默认关闭）。</b>系统属性 {@code -Dbq.debug.namesync=1}（或 {@code =true}）
 * 开启，见 {@link NameSyncDebug}。共三个观测点，全部走注入的 {@link DebugLog}：
 * 发送登录请求、收到分片、应用成功（含名称数）。成功路径默认静默；失败路径的
 * warn/error 始终可见。</p>
 */
public final class NameSyncClientWiring {
    @FunctionalInterface
    interface Sender {
        void send(Packet packet);
    }

    @FunctionalInterface
    interface IntegratedServerFlag {
        boolean integratedServerRunning();
    }

    /** 调试日志出口；生产实现是 {@link NameSyncDebug#info}（受系统属性开关控制），测试注入收集器。 */
    @FunctionalInterface
    interface DebugLog {
        void log(String message);
    }

    /** 创建每次连接一份的会话缓存；抽成可注入是为了让测试能拿到应用后的缓存对象。 */
    @FunctionalInterface
    interface SessionCacheFactory {
        INameCache create();
    }

    /** 创建每个连接一份的 {@link NameSyncClientSession}；抽成可注入是为了让测试能拿到会话对象。 */
    @FunctionalInterface
    interface SessionFactory {
        NameSyncClientSession create(INameCache cache, LongSupplier nanoClock);
    }

    /** 拒绝日志出口；生产写 WARN，测试注入收集器。参数是上次报告以来被抑制的条数。 */
    @FunctionalInterface
    interface RejectionLog {
        void log(long suppressedSincePreviousReport);
    }

    /**
     * 应用成功的交付出口：把刚同步好的会话缓存交给消费方，接线随后就不再持有它。
     *
     * 队伍界面的名称查询使用独立的只读视图，接收会话仍在交付后释放。
     */
    @FunctionalInterface
    interface AppliedCacheSink {
        void deliver(INameCache applied);
    }

    /** Sink for receiver tests that do not need to inspect the applied names. */
    static final AppliedCacheSink NO_APPLIED_CACHE_CONSUMER = applied -> { };

    private static INameCache remoteNames;

    private static final int EXPIRE_INTERVAL_TICKS = 20;
    /** 日志限频窗口：对端可以逐片刷分片，日志必须有配额。 */
    private static final long LOG_WINDOW_NANOS = 60_000_000_000L;
    private static final int MAX_REJECTION_REPORTS_PER_WINDOW = 4;
    private static final int MAX_DEBUG_LINES_PER_WINDOW = 20;
    private static final String REJECTION_LOG_KEY = "name-sync-client";
    private static final String DEBUG_LOG_KEY = "name-sync-client-debug";

    /**
     * 登录请求的会话工厂：只接受全量回包。生产与测试共用，避免测试自行注入严格工厂而
     * 掩盖生产工厂退回宽松模式。
     */
    static final SessionFactory DEFAULT_SESSION_FACTORY = NameSyncClientSession::forFullReply;

    private static final NameSyncClientWiring PRODUCTION = new NameSyncClientWiring(
        NameCache::new,
        () -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            return minecraft != null && minecraft.isIntegratedServerRunning();
        },
        System::nanoTime,
        Network::sendToServer,
        DEFAULT_SESSION_FACTORY,
        NameSyncDebug::info,
        NameSyncClientWiring::warnRejection,
        applied -> remoteNames = applied);

    static String cachedName(UUID id) {
        return remoteNames == null ? null : remoteNames.getName(id);
    }

    static boolean isOperator(UUID id) {
        return remoteNames != null && id != null && remoteNames.isOP(id);
    }

    /** 只注册一次 tick handler；重复调用不抛异常（ManyLib 侧不保证幂等）。 */
    private static boolean tickHandlerRegistered;

    /**
     * 静态入口（{@link #onLogin} / {@link #onTerminal}）当前委派的实例，生产恒为
     * {@link #PRODUCTION}。
     *
     * <p>单元测试无法应用 mixin（{@code NetClientHandlerLoginSyncMixin} 需要真实
     * {@code NetClientHandler} 与运行中的 Minecraft），也不能替换
     * {@code private static final} 的 {@link #PRODUCTION}；因此用
     * {@link #swapEntryPointForTest(NameSyncClientWiring)} 把这两个入口临时指向注入实例。
     * 测试驱动的仍是 mixin 断线注入点真正调用的方法，而不是绕过入口直接调
     * {@code closeSession()}。</p>
     */
    private static NameSyncClientWiring entryPoint = PRODUCTION;

    private final SessionCacheFactory cacheFactory;
    private final IntegratedServerFlag integratedServer;
    private final LongSupplier nanoClock;
    private final Sender sender;
    private final SessionFactory sessionFactory;
    private final DebugLog debugLog;
    private final RejectionLog rejectionLog;
    private final RejectionThrottle rejectionThrottle;
    private final RejectionThrottle debugThrottle;
    private final AppliedCacheSink appliedCacheSink;
    private NameSyncClientSession session;
    /**
     * 当前会话独占的名称缓存；没有未完成的会话时为 null。成功交付与断开都会置空，
     * 不写任何全局单例。
     */
    private INameCache sessionCache;
    private int ticksSinceExpire;

    NameSyncClientWiring(
        SessionCacheFactory cacheFactory,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender
    ) {
        this(cacheFactory, integratedServer, nanoClock, sender, DEFAULT_SESSION_FACTORY);
    }

    NameSyncClientWiring(
        SessionCacheFactory cacheFactory,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender,
        SessionFactory sessionFactory
    ) {
        this(cacheFactory, integratedServer, nanoClock, sender, sessionFactory, NameSyncDebug::info);
    }

    NameSyncClientWiring(
        SessionCacheFactory cacheFactory,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender,
        SessionFactory sessionFactory,
        DebugLog debugLog
    ) {
        this(cacheFactory, integratedServer, nanoClock, sender, sessionFactory, debugLog,
            NameSyncClientWiring::warnRejection);
    }

    NameSyncClientWiring(
        SessionCacheFactory cacheFactory,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender,
        SessionFactory sessionFactory,
        DebugLog debugLog,
        RejectionLog rejectionLog
    ) {
        this(cacheFactory, integratedServer, nanoClock, sender, sessionFactory, debugLog, rejectionLog,
            NO_APPLIED_CACHE_CONSUMER);
    }

    NameSyncClientWiring(
        SessionCacheFactory cacheFactory,
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender,
        SessionFactory sessionFactory,
        DebugLog debugLog,
        RejectionLog rejectionLog,
        AppliedCacheSink appliedCacheSink
    ) {
        this.cacheFactory = Objects.requireNonNull(cacheFactory, "cacheFactory");
        this.integratedServer = Objects.requireNonNull(integratedServer, "integratedServer");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.sessionFactory = Objects.requireNonNull(sessionFactory, "sessionFactory");
        this.debugLog = Objects.requireNonNull(debugLog, "debugLog");
        this.rejectionLog = Objects.requireNonNull(rejectionLog, "rejectionLog");
        this.appliedCacheSink = Objects.requireNonNull(appliedCacheSink, "appliedCacheSink");
        this.rejectionThrottle = new RejectionThrottle(
            LOG_WINDOW_NANOS, MAX_REJECTION_REPORTS_PER_WINDOW,
            MAX_REJECTION_REPORTS_PER_WINDOW, 1);
        this.debugThrottle = new RejectionThrottle(
            LOG_WINDOW_NANOS, MAX_DEBUG_LINES_PER_WINDOW, MAX_DEBUG_LINES_PER_WINDOW, 1);
    }

    /**
     * 注册 S2C reader 与 tick handler。两件事各自兜底：任一步失败只意味着对应链路不通，
     * 不能抛到 {@code BetterQuestingClientMod.onInitializeClient} 去拖垮客户端启动。
     * 也正因为如此，tick handler 不放在静态初始化块里——静态块抛异常会变成
     * {@code ExceptionInInitializerError}，方法内的 try/catch 拦不住。
     */
    public static void registerReader() {
        registerRicReader();
        registerTickHandler();
    }

    /**
     * 把 S2C reader 注册到 {@code betterquesting:nname}。单独成方法是为了让单测驱动
     * 与生产完全相同的注册路径（{@link NameSyncTransportPackets#registerClient}），
     * 而不是绕过注册表直接调 {@code receiveFromRic}。
     */
    static void registerRicReader() {
        try {
            NameSyncTransportPackets.registerClient(NameSyncClientWiring::receiveFromRic);
        } catch (RuntimeException | Error failure) {
            logFailure("register the client name-sync reader", failure);
        }
    }

    private static void registerTickHandler() {
        try {
            synchronized (NameSyncClientWiring.class) {
                if (!tickHandlerRegistered) {
                    TickHandler.getInstance().registerClientTickHandler(
                        minecraft -> PRODUCTION.tick(System.nanoTime()));
                    tickHandlerRegistered = true;
                }
            }
        } catch (RuntimeException | Error failure) {
            logFailure("register the client name-sync tick handler", failure);
        }
    }

    /**
     * 连接建立（含单人）时调用；重复调用按「重连」处理，先关掉旧会话。
     *
     * <p>不接收 {@code NetClientHandler}：客户端同一时刻只有一条连接，本接线不按 handler
     * 绑定。带一个永远不会被读的参数只会让「传 null 也能过测试」掩盖真实的断线回归。</p>
     */
    public static void onLogin() {
        remoteNames = null;
        try {
            entryPoint.login();
        } catch (RuntimeException | Error failure) {
            logFailure("start a client name-sync session", failure);
        }
    }

    /** 断开连接时调用；幂等，且不接收 {@code NetClientHandler}（理由见 {@link #onLogin()}）。 */
    public static void onTerminal() {
        remoteNames = null;
        try {
            entryPoint.closeSession();
        } catch (RuntimeException | Error failure) {
            logFailure("close a client name-sync session", failure);
        }
    }

    /**
     * 把 {@link #onLogin} / {@link #onTerminal} 临时指向 {@code wiring}，返回原实例；
     * 仅测试使用，复原时把返回值再传进来一次（{@code finally} 里调用）。
     */
    static NameSyncClientWiring swapEntryPointForTest(NameSyncClientWiring wiring) {
        NameSyncClientWiring previous = entryPoint;
        entryPoint = Objects.requireNonNull(wiring, "wiring");
        return previous;
    }

    /** RIC S2C reader 的入口：生产在 {@link #registerRicReader()} 里把它注册到 {@code betterquesting:nname}。 */
    private static void receiveFromRic(EntityPlayer player, QuestingFragment fragment) {
        entryPoint.receive(player, fragment);
    }

    /**
     * 用生产接线的工厂组合构造实例，只替换发送、单机开关与时钟；仅测试使用。
     *
     * <p>这样测试验证的是生产配置本身（会话缓存工厂、会话工厂、交付出口），
     * 而不是自己拼一套等价对象——否则把生产工厂改回 {@code NameCache.INSTANCE}
     * 也测不出来。</p>
     */
    static NameSyncClientWiring withProductionConfig(
        IntegratedServerFlag integratedServer,
        LongSupplier nanoClock,
        Sender sender
    ) {
        return new NameSyncClientWiring(PRODUCTION.cacheFactory, integratedServer, nanoClock, sender,
            PRODUCTION.sessionFactory, PRODUCTION.debugLog, PRODUCTION.rejectionLog,
            PRODUCTION.appliedCacheSink);
    }

    void login() {
        closeSession();
        // 单人/集成服务器早退：没有远程名称来源，服务端读的就是本机存档的权威缓存
        if (integratedServer.integratedServerRunning()) {
            return;
        }
        INameCache cache = cacheFactory.create();
        NameSyncClientSession created = sessionFactory.create(cache, nanoClock);
        NameSyncRequest request = NameSyncRequest.everything();
        Packet packet = NameSyncTransportPackets.c2s(request);
        if (NameSyncTransportPackets.isRejected(packet)) {
            created.close();
            debugLog.log("login request could not be encoded; no name sync on this connection");
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting could not encode the name-sync login request; "
                    + "no name sync will happen on this connection");
            return;
        }
        session = created;
        sessionCache = cache;
        try {
            sender.send(packet);
            debugLog.log("sent login request (everything)");
        } catch (RuntimeException | Error failure) {
            // 请求没发出去就不会有回包：关掉会话，避免之后到达的分片落进一条无人请求的传输
            closeSession();
            logFailure("send the name-sync login request", failure);
        }
    }

    /**
     * 处理一个到达的 S2C 分片。没有会话时直接返回。
     *
     * <p>{@code player} 只用于与 RIC 的回调签名一致：客户端同一时刻只有一条连接，
     * 不按发送者绑定，也不做逐玩家校验。</p>
     *
     * <p>{@link NameSyncClientSession#accept} 在应用阶段抛出的异常在这里被吞掉并记 error：
     * 此时名称缓存可能已被清空或部分写入，但 RIC 直接从原版包处理调用 {@code Packet.apply}，
     * 异常不能逃出去。</p>
     */
    void receive(EntityPlayer player, QuestingFragment fragment) {
        if (fragment != null) {
            logDebug("received fragment " + fragment.fragmentIndex() + "/" + fragment.fragmentCount()
                + " (transferId=" + fragment.transferId() + ", totalLength=" + fragment.totalLength()
                + " bytes)");
        }
        NameSyncClientSession current = session;
        if (current == null) {
            return;
        }
        try {
            NameSyncClientSession.Outcome outcome = current.accept(fragment);
            if (outcome == NameSyncClientSession.Outcome.APPLIED) {
                INameCache cache = sessionCache;
                // 先释放接收会话与缓存引用：本次请求到此结束，成功路径也不把缓存留到断开/重连
                releaseAppliedSession();
                if (cache != null) {
                    // 交付给消费方；出口失败只记一条 error，不改变已应用的结果，也不重建引用
                    try {
                        appliedCacheSink.deliver(cache);
                    } catch (RuntimeException | Error failure) {
                        logFailure("deliver the applied client name-sync cache", failure);
                    }
                }
                // 成功路径默认静默（需求：失败才 warn）；只有 -Dbq.debug.namesync=1 时才输出
                try {
                    debugLog.log("applied; the name cache holds "
                        + (cache == null ? 0 : cache.size()) + " names");
                } catch (RuntimeException | Error ignored) {
                    // 观测钩子失败不影响已应用的结果
                }
            } else if (outcome == NameSyncClientSession.Outcome.REJECTED) {
                logRejection();
                if (current.isExpired()) {
                    // 截止时到达的分片会在这里被拒：立即释放，不等下一轮 20 tick 检查
                    closeSession();
                }
            }
        } catch (RuntimeException | Error failure) {
            // 应用可能已清缓存或部分写入：关掉会话，避免后续分片落在半应用状态上继续写
            closeSession();
            logFailure("apply a name-sync fragment", failure);
        }
    }

    /**
     * 每 {@value #EXPIRE_INTERVAL_TICKS} 个 tick 检查一次请求截止时间与空闲超时。
     * 请求在截止时间内没拿到完整回包（包括一片都没收到）就释放会话。
     */
    void tick(long nanoTime) {
        NameSyncClientSession current = session;
        if (current == null) {
            ticksSinceExpire = 0;
            return;
        }
        if (++ticksSinceExpire < EXPIRE_INTERVAL_TICKS) {
            return;
        }
        ticksSinceExpire = 0;
        try {
            if (current.isExpired()) {
                // 先释放会话再记录：日志回调若抛异常，清理不会被跳过
                closeSession();
                debugLog.log("request deadline passed without a complete reply; session dropped");
                return;
            }
            current.expireIdle();
            if (current.isExpired()) {
                // 同一轮维护内跨过截止时间：expireIdle 的采样可能已到期，这里立即释放，
                // 不等下一轮 20 tick 的检查
                closeSession();
                debugLog.log("request deadline passed during maintenance; session dropped");
            }
        } catch (RuntimeException | Error failure) {
            logFailure("expire idle name-sync fragments", failure);
        }
    }

    /**
     * 调试日志与拒绝日志各自限频：对端可以逐片刷分片，日志不能成为放大面。
     * 被抑制的条数在下次放行时一并带出，不会静默丢失。
     */
    private void logDebug(String message) {
        RejectionThrottle.Decision decision;
        try {
            decision = debugThrottle.onRejection(DEBUG_LOG_KEY, nanoClock.getAsLong());
        } catch (RuntimeException | Error failure) {
            logFailure("throttle a name-sync debug line", failure);
            return;
        }
        if (!decision.shouldReport()) {
            return;
        }
        long suppressed = decision.suppressedSincePreviousReport();
        try {
            debugLog.log(suppressed > 0L
                ? message + " (" + suppressed + " similar lines suppressed)" : message);
        } catch (RuntimeException | Error failure) {
            // 出口没写成：把已消费的配额连同之前被抑制的条数一起归还，下一次报告不能丢数
            debugThrottle.restoreSuppressed(suppressed + 1L);
            logFailure("write a name-sync debug line", failure);
        }
    }

    private void logRejection() {
        RejectionThrottle.Decision decision;
        try {
            decision = rejectionThrottle.onRejection(REJECTION_LOG_KEY, nanoClock.getAsLong());
        } catch (RuntimeException | Error failure) {
            logFailure("throttle a rejected name-sync fragment", failure);
            return;
        }
        if (!decision.shouldReport()) {
            return;
        }
        long suppressed = decision.suppressedSincePreviousReport();
        try {
            rejectionLog.log(suppressed);
        } catch (RuntimeException | Error failure) {
            // 生产出口把 WARN 写入失败抛回来（不再自己吞掉），这里归还配额
            rejectionThrottle.restoreSuppressed(suppressed + 1L);
            logFailure("record a rejected name-sync fragment", failure);
        }
    }

    private static void warnRejection(long suppressedSincePreviousReport) {
        if (suppressedSincePreviousReport > 0L) {
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting rejected a name-sync fragment; the name cache is unchanged "
                    + "({} more rejections since the last report)", suppressedSincePreviousReport);
        } else {
            BetterQuestingMod.LOGGER.warn(
                "BetterQuesting rejected a name-sync fragment; the name cache is unchanged");
        }
    }

    /**
     * 应用完整回包后释放本次请求持有的全部引用：接收会话与已同步的缓存都置空。
     * 缓存本身已由 {@code receive} 交给 {@link AppliedCacheSink} 的消费方（本地强引用
     * 保证交付期间不被回收），接线不再把它留到断开或重连。
     */
    private void releaseAppliedSession() {
        NameSyncClientSession current = session;
        session = null;
        sessionCache = null;
        if (current != null) {
            try {
                current.close();
            } catch (RuntimeException | Error failure) {
                logFailure("close an applied client name-sync session", failure);
            }
        }
    }

    /**
     * 关闭当前会话；幂等、null 安全，且自身永不抛异常。
     *
     * <p>失败路径（发送失败、应用抛异常）也要调用本方法：若 {@link NameSyncClientSession#close()}
     * 在这里抛出去，异常会顺着 {@code receive} 逃进原版包处理，或顺着 {@code login} 逃进登录注入点。
     * assembler 的 close 目前只是清集合，理论上不抛；这层兜底是为了让「异常不逃出」不依赖它的实现细节。</p>
     */
    void closeSession() {
        NameSyncClientSession current = session;
        session = null;
        // 会话缓存只属于这条连接：断开即丢引用，远程条目不会进入任何持久化缓存
        sessionCache = null;
        if (current != null) {
            try {
                current.close();
            } catch (RuntimeException | Error failure) {
                logFailure("close a client name-sync session", failure);
            }
        }
    }

    /**
     * 本次请求尚未交付的会话缓存；成功交付、断开或超时后都是 null。
     * 仅测试与调试日志使用。
     */
    INameCache currentCache() {
        return sessionCache;
    }

    /** 当前接收会话；应用完成、断开或超时后为 null。仅测试使用。 */
    NameSyncClientSession currentSession() {
        return session;
    }

    private static void logFailure(String operation, Throwable failure) {
        try {
            BetterQuestingMod.LOGGER.error("BetterQuesting could not {}", operation, failure);
        } catch (RuntimeException | Error ignored) {
        }
    }
}
