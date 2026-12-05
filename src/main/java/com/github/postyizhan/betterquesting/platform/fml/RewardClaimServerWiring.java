package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.network.claim.ClaimAttemptLimiter;
import com.github.postyizhan.betterquesting.network.claim.QuestDatabaseClaimLookup;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimService;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.Optional;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import net.minecraft.EntityPlayer;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/** Runs the RIC claim callback on the server tick thread for the sender's live connection. */
final class RewardClaimServerWiring {
    private static ClaimAttemptLimiter attempts = newLimiter();

    private RewardClaimServerWiring() {}

    static void registerReader() {
        RewardClaimTransportPackets.registerServer(RewardClaimServerWiring::receive);
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server claim channel {}",
            RewardClaimTransportPackets.CHANNEL);
    }

    static void resetAttempts() {
        attempts = newLimiter();
    }

    private static ClaimAttemptLimiter newLimiter() {
        return new ClaimAttemptLimiter(4096, 20, 8);
    }

    private static void receive(EntityPlayer sender, byte[] frame) {
        if (!(sender instanceof ServerPlayer player)) return;
        MinecraftServer server = player.mcServer;
        NetServerHandler handler = player.playerNetServerHandler;
        if (server == null || handler == null || handler.playerEntity != player
            || handler.isConnectionClosed()
            || LoginSyncServerWiring.currentConnectionToken(server, handler).isEmpty()) {
            return;
        }
        var identities = ServerIdentityContext.current(server).orElse(null);
        if (identities == null) return;
        var identity = new MitePlayerIdentityAdapter(identities).resolve(player).identity().orElse(null);
        if (identity == null) return;

        QuestProgressLifecycle progress = CommonBootstrap.questProgressForClaim(server);
        QuestDatabase database = progress == null ? null : QuestDatabase.INSTANCE;
        // Ghosts and dead players get a refusal for an otherwise valid frame.
        RewardClaimTarget target = player.isGhost() || !player.isEntityAlive()
            ? new RewardClaimTarget() {}
            : new MiteRewardClaimTarget(player, identity.id(), database);
        handle(frame, identity.id(), target, database, progress, attempts,
            Integer.toUnsignedLong(server.getTickCounter()))
            .ifPresent(result -> Network.sendToClient(player, RewardClaimTransportPackets.result(result)));
    }

    static Optional<byte[]> handle(byte[] frame, UUID senderId, RewardClaimTarget target,
                                    QuestDatabase database, QuestProgressLifecycle progress,
                                    ClaimAttemptLimiter limiter, long tick) {
        var lookup = new QuestDatabaseClaimLookup(progress == null ? null : database);
        var service = new RewardClaimService(limiter, lookup, target, () -> tick,
            progress == null ? null : progress.claimPersistence());
        Optional<byte[]> response = service.handle(senderId, frame);
        response.flatMap(RewardClaimCodec::decodeResult).ifPresent(result -> {
            if (result.status() == RewardClaimStatus.CLAIMED || result.status() == RewardClaimStatus.PARTIAL_FAILURE) {
                BetterQuestingMod.LOGGER.info("BetterQuesting processed claim player={} quest={} status={}",
                    senderId, result.questId(), result.status());
            }
        });
        return response;
    }
}
