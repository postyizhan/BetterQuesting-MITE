package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply;
import com.github.postyizhan.betterquesting.network.party.PartySyncSnapshot;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.api.storage.ILifeDatabase;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import java.util.UUID;
import java.util.function.LongSupplier;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import net.minecraft.ServerPlayer;

/** Handles the read-only party request on the server tick thread. */
final class PartySyncServerWiring {
    private static final PartySyncServerWiring PRODUCTION = new PartySyncServerWiring(System::nanoTime);

    private final LongSupplier nanoClock;
    private RejectionThrottle requests = newThrottle();

    PartySyncServerWiring(LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
    }

    static void registerReader() {
        PartySyncTransportPackets.registerServer(PRODUCTION::receive);
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server party-sync channel {}",
            PartySyncTransportPackets.CHANNEL);
    }

    static void resetRequests() {
        PRODUCTION.requests = newThrottle();
    }

    private static RejectionThrottle newThrottle() {
        return new RejectionThrottle(10_000_000_000L, 2, 20, 256);
    }

    private void receive(EntityPlayer sender, Request request) {
        if (!(sender instanceof ServerPlayer player)) return;
        var server = player.mcServer;
        var handler = player.playerNetServerHandler;
        if (server == null || handler == null || handler.playerEntity != player || handler.isConnectionClosed()
            || LoginSyncServerWiring.currentConnectionToken(server, handler).isEmpty() || !allows(handler)) {
            return;
        }

        var identities = ServerIdentityContext.current(server).orElse(null);
        var identity = identities == null ? null : new MitePlayerIdentityAdapter(identities)
            .resolve(player).identity().orElse(null);
        PartyManager parties = CommonBootstrap.partyManagerActiveForSync(server) ? PartyManager.INSTANCE : null;
        QuestDatabase quests = CommonBootstrap.questProgressActiveForPartySync(server) ? QuestDatabase.INSTANCE : null;
        ILifeDatabase lives = CommonBootstrap.lifeDatabaseActiveForSync(server) ? LifeDatabase.INSTANCE : null;
        Network.sendToClient(player, respond(request, identity == null ? null : identity.id(), parties, quests, lives));
    }

    boolean allows(Object connection) {
        String key = Integer.toHexString(System.identityHashCode(connection));
        return requests.onRejection(key, nanoClock.getAsLong()).shouldReport();
    }

    static Packet respond(Request request, UUID viewer, PartyManager parties, QuestDatabase quests) {
        return respond(request, viewer, parties, quests, null);
    }

    static Packet respond(Request request, UUID viewer, PartyManager parties, QuestDatabase quests, ILifeDatabase lives) {
        PartySyncReply reply = PartySyncSnapshot.capture(parties, quests, lives, viewer, request.selection());
        try {
            return PartySyncTransportPackets.reply(request.id(), reply);
        } catch (IllegalArgumentException snapshotExceedsWireBounds) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting rejected party-sync snapshot for request {} ({})",
                request.id(), snapshotExceedsWireBounds.getMessage());
            return PartySyncTransportPackets.reply(request.id(),
                PartySyncReply.empty(PartySyncReply.Status.TOO_LARGE, request.selection()));
        }
    }
}
