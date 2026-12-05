package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.network.claim.ClaimAttemptLimiter;
import com.github.postyizhan.betterquesting.network.claim.QuestDatabaseClaimLookup;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimService;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.io.IOException;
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
    private static ClaimAttemptLimiter checks = newCheckLimiter();

    private RewardClaimServerWiring() {}

    static void registerReader() {
        RewardClaimTransportPackets.registerServer(RewardClaimServerWiring::receive);
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server claim channel {}",
            RewardClaimTransportPackets.CHANNEL);
    }

    static void resetAttempts() {
        attempts = newLimiter();
        checks = newCheckLimiter();
    }

    private static ClaimAttemptLimiter newLimiter() {
        return new ClaimAttemptLimiter(4096, 20, 8);
    }

    private static ClaimAttemptLimiter newCheckLimiter() {
        return new ClaimAttemptLimiter(4096, 5, 8);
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

        QuestProgressLifecycle progress = CommonBootstrap.writableQuestProgress(server);
        QuestDatabase database = progress == null ? null : QuestDatabase.INSTANCE;
        long tick = Integer.toUnsignedLong(server.getTickCounter());
        var statusRequest = RewardClaimCodec.decodeCheck(frame).orElse(null);
        if (statusRequest != null) {
            var state = check(database, progress, checks, identity.id(), statusRequest.questId(), tick);
            var result = new RewardClaimCheck.Result(statusRequest, state);
            Network.sendToClient(player, RewardClaimTransportPackets.checkResult(result));
            return;
        }
        // Ghosts and dead players get a refusal for an otherwise valid frame.
        RewardClaimTarget target = player.isGhost() || !player.isEntityAlive()
            ? new RewardClaimTarget() {}
            : new MiteRewardClaimTarget(player, identity.id(), database);
        handle(frame, identity.id(), target, database, progress, attempts, tick)
            .ifPresent(result -> Network.sendToClient(player, RewardClaimTransportPackets.result(result)));
    }

    static RewardClaimCheck.State check(QuestDatabase database, QuestProgressLifecycle progress,
                                        ClaimAttemptLimiter limiter, UUID player, UUID questId, long tick) {
        if (database == null || progress == null || !limiter.allow(player, questId, tick)) {
            return RewardClaimCheck.State.UNAVAILABLE;
        }
        var quest = new QuestDatabaseClaimLookup(database).find(questId);
        if (quest == null || quest.getRewards().size() == 0) {
            return RewardClaimCheck.State.UNAVAILABLE;
        }
        try {
            if (quest.hasClaimed(player) || progress.claimPersistence().exists(player, questId)) {
                return RewardClaimCheck.State.CLAIMED;
            }
        } catch (IOException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not read claim status player={} quest={}",
                player, questId, failure);
            return RewardClaimCheck.State.UNAVAILABLE;
        }
        return quest.isComplete(player) ? RewardClaimCheck.State.UNCLAIMED : RewardClaimCheck.State.INCOMPLETE;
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
