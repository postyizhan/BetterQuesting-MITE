package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.settings.SettingSyncCodec;
import com.github.postyizhan.betterquesting.network.settings.SettingSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;

/** Publishes the settings visible to the player on the server tick thread. */
final class SettingSyncServerWiring {
    private static final SettingSyncServerWiring PRODUCTION = new SettingSyncServerWiring(
        CommonBootstrap::captureQuestSettingsSnapshot,
        (player, packet) -> Network.sendToClient((ServerPlayer) player, packet),
        System::nanoTime,
        (name, suppressed) -> BetterQuestingMod.LOGGER.warn(
            "BetterQuesting setting_sync rejected a write by {} (read-only; {} suppressed)",
            name, suppressed));

    private final Function<Object, LoginSettingsSnapshot> capture;
    private final BiConsumer<Object, Packet> send;
    private final LongSupplier clock;
    private final BiConsumer<String, Long> warn;
    private final RejectionThrottle writeLogs = new RejectionThrottle(60_000_000_000L, 1, 20, 256);
    private final RejectionThrottle reads = new RejectionThrottle(1_000_000_000L, 4, 40, 256);

    SettingSyncServerWiring(Function<Object, LoginSettingsSnapshot> capture,
        BiConsumer<Object, Packet> send, LongSupplier clock, BiConsumer<String, Long> warn) {
        this.capture = capture;
        this.send = send;
        this.clock = clock;
        this.warn = warn;
    }

    static void registerReader() {
        SettingSyncTransportPackets.registerServer((sender, request) -> {
            if (sender instanceof ServerPlayer player) {
                UUID token = connectionToken(player);
                if (token != null) {
                    PRODUCTION.receive(player.mcServer, player, player.getEntityName(), token, request);
                }
            }
        });
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server channel {}",
            SettingSyncTransportPackets.CHANNEL);
    }

    static void sendOnLogin(ServerPlayer player) {
        UUID token = connectionToken(player);
        if (token != null) {
            PRODUCTION.sendSnapshot(player.mcServer, player, token);
        }
    }

    private static UUID connectionToken(ServerPlayer player) {
        NetServerHandler handler = player.playerNetServerHandler;
        if (player.mcServer == null || handler == null || handler.playerEntity != player
            || handler.isConnectionClosed()) {
            return null;
        }
        return LoginSyncServerWiring.currentConnectionToken(player.mcServer, handler).orElse(null);
    }

    void receive(Object server, Object player, String name, UUID token, SettingSyncCodec.Request request) {
        if (request == SettingSyncCodec.Request.WRITE) {
            RejectionThrottle.Decision report = writeLogs.onRejection(name, clock.getAsLong());
            if (report.shouldReport()) warn.accept(name, report.suppressedSincePreviousReport());
            send.accept(player, SettingSyncTransportPackets.readOnly());
            return;
        }
        if (reads.onRejection(name, clock.getAsLong()).shouldReport()) {
            sendSnapshot(server, player, token);
        }
    }

    private void sendSnapshot(Object server, Object player, UUID token) {
        send.accept(player, SettingSyncTransportPackets.snapshot(token, capture.apply(server)));
    }
}
