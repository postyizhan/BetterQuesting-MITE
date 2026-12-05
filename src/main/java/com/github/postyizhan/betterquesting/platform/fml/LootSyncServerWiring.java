package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Action;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Catalog;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.network.loot.LootSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;

/** Serves the read-only loot group list on the server tick thread. */
final class LootSyncServerWiring {
    private static final LootSyncServerWiring PRODUCTION = new LootSyncServerWiring(
        CommonBootstrap::lootCatalog,
        (player, packet) -> Network.sendToClient((ServerPlayer) player, packet),
        System::nanoTime,
        (name, suppressed) -> BetterQuestingMod.LOGGER.warn(
            "BetterQuesting loot_sync rejected a write by {} (read-only; {} suppressed)", name, suppressed));

    private final Function<Object, Catalog> catalog;
    private final BiConsumer<Object, Packet> send;
    private final LongSupplier clock;
    private final BiConsumer<String, Long> warn;
    private final RejectionThrottle reads = new RejectionThrottle(1_000_000_000L, 24, 480, 256);
    private final RejectionThrottle writeLogs = new RejectionThrottle(60_000_000_000L, 1, 20, 256);

    LootSyncServerWiring(Function<Object, Catalog> catalog, BiConsumer<Object, Packet> send,
        LongSupplier clock, BiConsumer<String, Long> warn) {
        this.catalog = catalog;
        this.send = send;
        this.clock = clock;
        this.warn = warn;
    }

    static void registerReader() {
        LootSyncTransportPackets.registerServer((sender, request) -> {
            if (sender instanceof ServerPlayer player) {
                PRODUCTION.receive(player.mcServer, player, player.getEntityName(), connectionToken(player), request);
            }
        });
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server channel {}", LootSyncTransportPackets.CHANNEL);
    }

    static Catalog capture(LootRegistry groups) {
        try {
            return LootSyncTransportPackets.capture(groups);
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not prepare the loot_sync group list", failure);
            return null;
        }
    }

    static void sendOnLogin(ServerPlayer player) {
        UUID token = connectionToken(player);
        if (token != null) PRODUCTION.sendOnLogin(player.mcServer, player, token);
    }

    private static UUID connectionToken(ServerPlayer player) {
        NetServerHandler handler = player.playerNetServerHandler;
        if (player.mcServer == null || handler == null || handler.playerEntity != player
            || handler.isConnectionClosed()) {
            return null;
        }
        return LoginSyncServerWiring.currentConnectionToken(player.mcServer, handler).orElse(null);
    }

    void sendOnLogin(Object server, Object player, UUID token) {
        sendPart(server, player, token, null);
    }

    void receive(Object server, Object player, String name, UUID token, Request request) {
        if (token == null || !token.equals(request.token())) return;
        String key = name.toLowerCase(Locale.ROOT);
        if (request.action() == Action.EDIT || request.action() == Action.IMPORT) {
            RejectionThrottle.Decision report = writeLogs.onRejection(key, clock.getAsLong());
            if (report.shouldReport()) warn.accept(name, report.suppressedSincePreviousReport());
            send.accept(player, LootSyncTransportPackets.result(token, Status.READ_ONLY));
            return;
        }
        if (reads.onRejection(key, clock.getAsLong()).shouldReport()) {
            sendPart(server, player, token, request.action() == Action.CONTINUE ? request : null);
        }
    }

    private void sendPart(Object server, Object player, UUID token, Request continuation) {
        Catalog current = catalog.apply(server);
        if (current == null) {
            send.accept(player, LootSyncTransportPackets.result(token, Status.UNAVAILABLE));
            return;
        }
        Packet part = continuation == null ? current.first(token) : current.next(continuation);
        if (part != null) send.accept(player, part);
    }
}
