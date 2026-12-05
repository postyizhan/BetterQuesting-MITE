package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.name.NameCacheNameSyncSource;
import com.github.postyizhan.betterquesting.network.name.NameSyncRequest;
import com.github.postyizhan.betterquesting.network.name.NameSyncResponder;
import com.github.postyizhan.betterquesting.network.name.NameSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.storage.NameCache;
import java.util.Objects;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.ServerPlayer;

/**
 * Server side wiring of the name cache sync (upstream {@code NetNameSync}): hands the C2S request
 * coming from the RIC reader to {@link NameSyncResponder}, and keeps the send means in this class.
 *
 * <p><b>Read-only.</b>This is the server half of upstream {@code NetNameSync.sendNames}: the reply
 * only carries name cache entries, nothing is written.</p>
 *
 * <p><b>No permission check.</b>Names are public, so every player gets the same answer, matching
 * upstream {@code NetNameSync.onServer}. The request content (filter lists) still comes from the
 * client and is untrusted, but it only decides "how much" is answered.</p>
 *
 * <p><b>gate 的语义是「本会话的名称库确实加载成功」。</b>{@code NameCache.json} 加载失败或
 * 存储不可用时缓存会被清空；若此时仍回包，全量回包（{@code merge = false}）会让客户端先
 * 清空本地名称缓存，再得到一份空快照。所以 gate 不可用时一律不回包，与 quest_sync 的
 * database gate 对齐。</p>
 *
 * <p><b>Every failure is contained.</b>RIC invokes {@code Packet.apply} straight from vanilla
 * packet handling, so any {@link RuntimeException} / {@link Error} is logged here and {@code receive}
 * returns 0 instead of letting the failure unwind into the vanilla packet pipeline. The production
 * instance is created lazily by the {@link Production} holder class, on the first handled request,
 * so a failure while constructing it is raised inside {@link #receiveFromRic} and is contained and
 * logged the same way instead of poisoning this class's initialization.</p>
 *
 * <p><b>No thread switching.</b>{@link NameCacheNameSyncSource} reads the name cache, and MITE
 * drains the read queue during tick, so packet handling is already on the server main thread.</p>
 */
public final class NameSyncServerWiring {
    @FunctionalInterface
    interface NameCacheGate {
        boolean available(Object serverOwner);
    }

    private static final class Production {
        static final NameSyncServerWiring INSTANCE = new NameSyncServerWiring(
            new NameSyncResponder(
                new NameCacheNameSyncSource(NameCache.INSTANCE),
                (recipient, packet) -> Network.sendToClient((ServerPlayer) recipient, packet)),
            CommonBootstrap::nameCacheActiveForSync);
    }

    /** 请求限频窗口与配额：登录只发一条请求，正常玩家远低于此；重复请求不得拖慢整服。 */
    private static final long RATE_WINDOW_NANOS = 10_000_000_000L;
    private static final int MAX_REQUESTS_PER_CONNECTION = 2;
    private static final int MAX_REQUESTS_GLOBAL = 20;
    private static final int MAX_TRACKED_CONNECTIONS = 256;

    private final NameSyncResponder responder;
    private final NameCacheGate gate;
    private final LongSupplier nanoClock;
    private final RejectionThrottle requestThrottle;

    NameSyncServerWiring(NameSyncResponder responder, NameCacheGate gate) {
        this(responder, gate, System::nanoTime);
    }

    NameSyncServerWiring(NameSyncResponder responder, NameCacheGate gate, LongSupplier nanoClock) {
        this.responder = Objects.requireNonNull(responder, "responder");
        this.gate = Objects.requireNonNull(gate, "gate");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.requestThrottle = new RejectionThrottle(
            RATE_WINDOW_NANOS, MAX_REQUESTS_PER_CONNECTION, MAX_REQUESTS_GLOBAL,
            MAX_TRACKED_CONNECTIONS);
    }

    /** Points the server reader of the C2S name-sync channel to this wiring. Never throws. */
    public static void registerReader() {
        try {
            NameSyncTransportPackets.registerServer(NameSyncServerWiring::receiveFromRic);
        } catch (RuntimeException | Error failure) {
            logFailure("register the server name-sync reader", failure);
        }
    }

    private static void receiveFromRic(EntityPlayer player, NameSyncRequest request) {
        if (player instanceof ServerPlayer serverPlayer) {
            try {
                Production.INSTANCE.receive(serverPlayer.mcServer, serverPlayer, request);
            } catch (RuntimeException | Error failure) {
                logFailure("start the production name-sync responder", failure);
            }
        }
    }

    /**
     * Handles one request. Returns 0 without throwing when either argument is null, when the name
     * cache of this session did not load, or when handling raises a
     * {@link RuntimeException} / {@link Error}.
     */
    int receive(Object serverOwner, Object recipient, NameSyncRequest request) {
        if (serverOwner == null || recipient == null || request == null) {
            return 0;
        }
        boolean available;
        try {
            available = gate.available(serverOwner);
        } catch (RuntimeException | Error failure) {
            logFailure("check the name cache for a name-sync request", failure);
            return 0;
        }
        if (!available) {
            return 0;
        }
        if (!requestThrottle.onRejection(
                connectionKey(recipient), nanoClock.getAsLong()).shouldReport()) {
            // 超频请求直接丢弃：不发包也不构造回包
            return 0;
        }
        try {
            return responder.receive(recipient, request);
        } catch (RuntimeException | Error failure) {
            logFailure("answer a name-sync request", failure);
            return 0;
        }
    }

    /** 按连接分桶；用身份哈希而不是玩家名，避免把名称带进日志或受客户端文本影响。 */
    private static String connectionKey(Object recipient) {
        return "name-sync:" + Integer.toHexString(System.identityHashCode(recipient));
    }

    private static void logFailure(String operation, Throwable failure) {
        try {
            BetterQuestingMod.LOGGER.error("BetterQuesting could not {}", operation, failure);
        } catch (RuntimeException | Error ignored) {
        }
    }
}
