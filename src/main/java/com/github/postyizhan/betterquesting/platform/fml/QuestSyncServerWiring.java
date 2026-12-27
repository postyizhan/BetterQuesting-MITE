package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.questsync.QuestDatabaseQuestSyncSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncResponder;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentityService;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/**
 * 任务同步（上游 {@code NetQuestSync}）的服务端接线：把 C2S 请求从 RIC reader 交给
 * {@link QuestSyncResponder}，并把发送手段、任务库可用性判断收在本类里。
 *
 * <p><b>只在服务端主线程调用。</b>{@link QuestDatabaseQuestSyncSource} 要读任务库，
 * 而 MITE 在 tick 里排空读包队列，包处理本来就在主线程；本类不做任何线程切换。</p>
 *
 * <p><b>不校验权限。</b>这是只读同步：回包里只有任务配置和观看者自己的进度，
 * 与上游 {@code NetQuestSync.onServer} 对所有玩家一视同仁的行为一致。客户端发来的
 * 请求内容（旗标、ID 列表）不可信，但它们只决定「回多少」，不决定「能看到谁的进度」——
 * 后者只由服务端解析出的观看者身份决定。</p>
 *
 * <p><b>gate 的语义是「本会话的任务库确实加载成功」。</b>{@code QuestDatabase.json}
 * 加载失败或被隔离时任务库会被清空；若此时仍回包，全库配置同步（{@code merge=false}）
 * 会让客户端先清库再得到一份空列表，把客户端本地已有的任务也抹掉。所以 gate 不可用
 * 时一律不回包。</p>
 */
public final class QuestSyncServerWiring {
    @FunctionalInterface
    interface Sender {
        void send(Object recipient, Packet packet);
    }

    @FunctionalInterface
    interface DatabaseGate {
        boolean available(Object serverOwner);
    }

    private static final QuestSyncServerWiring PRODUCTION = new QuestSyncServerWiring(
        new QuestSyncResponder(
            new QuestDatabaseQuestSyncSource(QuestDatabase.INSTANCE, QuestSyncServerWiring::resolveViewer),
            (recipient, packet) -> Network.sendToClient((ServerPlayer) recipient, packet)),
        CommonBootstrap::questDatabaseActiveForSync);

    private static RejectionThrottle requestThrottle = newThrottle();

    private static RejectionThrottle newThrottle() {
        return new RejectionThrottle(1_000_000_000L, 4, 40, 256);
    }

    static void resetLimits() {
        requestThrottle = newThrottle();
    }

    private final QuestSyncResponder responder;
    private final DatabaseGate gate;

    QuestSyncServerWiring(QuestSyncResponder responder, DatabaseGate gate) {
        this.responder = java.util.Objects.requireNonNull(responder, "responder");
        this.gate = java.util.Objects.requireNonNull(gate, "gate");
    }

    public static void registerReader() {
        try {
            QuestSyncTransportPackets.registerServer(QuestSyncServerWiring::receiveFromRic);
        } catch (RuntimeException | Error failure) {
            logFailure("register the server quest-sync reader", failure);
        }
    }

    private static void receiveFromRic(EntityPlayer player, QuestSyncRequest request) {
        if (player instanceof ServerPlayer serverPlayer) {
            receiveClientRequest(serverPlayer.mcServer, serverPlayer, request);
        }
    }

    static int receiveClientRequest(MinecraftServer server, ServerPlayer player, QuestSyncRequest request) {
        if (server == null || player == null || request == null) {
            return 0;
        }
        NetServerHandler handler = player.playerNetServerHandler;
        if (handler == null || handler.playerEntity != player || handler.isConnectionClosed()
            || LoginSyncServerWiring.currentConnectionToken(server, handler).isEmpty()) {
            return 0;
        }
        String key = player.getEntityName() == null ? "<unknown>" : player.getEntityName();
        return receiveClientRequest(PRODUCTION, server, player, request, key, true, System.nanoTime());
    }

    static int receiveClientRequest(QuestSyncServerWiring wiring, Object serverOwner, Object recipient,
                                    QuestSyncRequest request, String throttleKey, boolean hasToken, long nowNanos) {
        if (wiring == null || serverOwner == null || recipient == null || request == null || !hasToken) {
            return 0;
        }
        String key = throttleKey == null ? "<unknown>" : throttleKey;
        if (!requestThrottle.onRejection(key, nowNanos).shouldReport()) {
            return 0;
        }
        return wiring.receive(serverOwner, recipient, request);
    }

    static void sendProgress(ServerPlayer player, Set<UUID> questIds) {
        if (questIds.isEmpty() || LoginSyncServerWiring.currentConnectionToken(
            player.mcServer, player.playerNetServerHandler).isEmpty()) return;
        PRODUCTION.receive(player.mcServer, player, new QuestSyncRequest(false, true, List.copyOf(questIds)));
    }

    static void sendAll(MinecraftServer server) {
        if (server == null || server.getConfigurationManager() == null) return;
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer player
                && LoginSyncServerWiring.currentConnectionToken(
                    player.mcServer, player.playerNetServerHandler).isPresent()) {
                PRODUCTION.receive(player.mcServer, player, new QuestSyncRequest(true, true, List.of()));
            }
        }
    }

    static void sendDefinitions(MinecraftServer server, java.util.Collection<UUID> questIds) {
        if (server == null || server.getConfigurationManager() == null || questIds == null || questIds.isEmpty()) {
            return;
        }
        List<UUID> ids = List.copyOf(questIds);
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer player
                && LoginSyncServerWiring.currentConnectionToken(
                    player.mcServer, player.playerNetServerHandler).isPresent()) {
                PRODUCTION.receive(player.mcServer, player, new QuestSyncRequest(true, false, ids));
            }
        }
    }

    /**
     * 处理一条请求。任一参数为 null、gate 不可用、或处理过程中抛出
     * {@link RuntimeException} / {@link Error} 时返回 0 且不抛出——RIC 直接从
     * {@code NetServerHandler.handleCustomPayload} 调用 {@code Packet.apply}，
     * 异常逃出去会 unwound 进原版的包处理流程。
     */
    int receive(Object serverOwner, Object recipient, QuestSyncRequest request) {
        if (serverOwner == null || recipient == null || request == null) {
            return 0;
        }
        boolean available;
        try {
            available = gate.available(serverOwner);
        } catch (RuntimeException | Error failure) {
            logFailure("check the quest database for a quest-sync request", failure);
            return 0;
        }
        if (!available) {
            return 0;
        }
        try {
            return responder.receive(recipient, request);
        } catch (RuntimeException | Error failure) {
            logFailure("answer a quest-sync request", failure);
            return 0;
        }
    }

    /**
     * 从接收方解析观看者 UUID。任何一步失败都返回 null：{@link QuestDatabaseQuestSyncSource}
     * 对「要进度但观看者解析不出」的请求会拒绝回包（fail-closed），而不是退回上游的
     * 「把全服进度广播给所有人」。
     */
    static UUID resolveViewer(Object recipient) {
        if (!(recipient instanceof ServerPlayer player) || player.mcServer == null) {
            return null;
        }
        try {
            MinecraftServer server = player.mcServer;
            PlayerIdentityService identities = ServerIdentityContext.current(server).orElse(null);
            if (identities == null) {
                return null;
            }
            return new MitePlayerIdentityAdapter(identities).resolve(player)
                .identity()
                .map(identity -> identity.id())
                .orElse(null);
        } catch (RuntimeException | Error failure) {
            logFailure("resolve the viewer for a quest-sync request", failure);
            return null;
        }
    }

    private static void logFailure(String operation, Throwable failure) {
        try {
            BetterQuestingMod.LOGGER.error("BetterQuesting could not {}", operation, failure);
        } catch (RuntimeException | Error ignored) {
        }
    }
}
