package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.network.claim.ClaimAttemptLimiter;
import com.github.postyizhan.betterquesting.network.claim.QuestDatabaseClaimLookup;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCheck;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimDispatcher;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimService;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import net.minecraft.EntityPlayer;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/** Runs the RIC claim callback on the server tick thread for the sender's live connection. */
final class RewardClaimServerWiring {
    private static final String ADMIN_PROXY_PROPERTY = "bq.reward.allowAdminProxy";
    private static ClaimAttemptLimiter attempts = newLimiter();
    private static ClaimAttemptLimiter proxyAttempts = newLimiter();
    private static ClaimAttemptLimiter checks = newCheckLimiter();

    private RewardClaimServerWiring() {}

    static void registerReader() {
        RewardClaimTransportPackets.registerServer(RewardClaimServerWiring::receive);
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server claim channel {}",
            RewardClaimTransportPackets.CHANNEL);
    }

    static ClaimAttemptLimiter sharedAttempts() {
        return attempts;
    }

    static void resetAttempts() {
        attempts = newLimiter();
        proxyAttempts = newLimiter();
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
        var identity = liveIdentity(player);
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
        handle(frame, identity.id(), target, database, progress, attempts, tick, CommonBootstrap.questLootGroups(server))
            .ifPresent(result -> {
                Network.sendToClient(player, RewardClaimTransportPackets.result(result));
                RewardClaimCodec.decodeResult(result).ifPresent(res -> {
                    if (res.status() == RewardClaimStatus.CLAIMED || res.status() == RewardClaimStatus.ALREADY_CLAIMED) {
                        QuestSyncServerWiring.sendProgress(player, syncTargetsForClaim(database, res.questId()));
                    }
                });
            });
    }

    static Set<UUID> syncTargetsForClaim(QuestDatabase quests, UUID claimedQuestId) {
        Set<UUID> targets = new LinkedHashSet<>();
        if (claimedQuestId == null) {
            return targets;
        }
        targets.add(claimedQuestId);
        if (quests == null) {
            return targets;
        }
        var quest = quests.get(claimedQuestId);
        if (quest == null) {
            return targets;
        }
        for (var entry : quest.getRewards().getEntries()) {
            if (entry.getValue() instanceof RewardQuestCompletion rqc && rqc.questNum != null) {
                targets.add(rqc.questNum);
            }
        }
        return targets;
    }

    private static PlayerIdentity liveIdentity(ServerPlayer player) {
        if (player == null) return null;
        MinecraftServer server = player.mcServer;
        NetServerHandler handler = player.playerNetServerHandler;
        if (server == null || handler == null || handler.playerEntity != player
            || handler.isConnectionClosed()
            || LoginSyncServerWiring.currentConnectionToken(server, handler).isEmpty()) {
            return null;
        }
        var identities = ServerIdentityContext.current(server).orElse(null);
        return identities == null ? null : new MitePlayerIdentityAdapter(identities).resolve(player).identity().orElse(null);
    }

    static RewardClaimStatus claimFor(ServerPlayer requester, String beneficiaryName, UUID questId) {
        if (!Boolean.getBoolean(ADMIN_PROXY_PROPERTY)) return RewardClaimStatus.REJECTED;
        var requesterIdentity = liveIdentity(requester);
        if (requesterIdentity == null) return RewardClaimStatus.REJECTED;
        MinecraftServer server = requester.mcServer;
        if (!QuestEditServerWiring.isEditor(requester, CommonBootstrap.writableQuestDatabase(server),
            requesterIdentity.id())) {
            return RewardClaimStatus.REJECTED;
        }
        var beneficiary = server.getConfigurationManager().getPlayerForUsername(beneficiaryName);
        var identity = liveIdentity(beneficiary);
        var progress = CommonBootstrap.writableQuestProgress(server);
        if (identity == null || progress == null || beneficiary.isGhost() || !beneficiary.isEntityAlive()) {
            return RewardClaimStatus.REJECTED;
        }
        var target = new MiteRewardClaimTarget(beneficiary, identity.id(), QuestDatabase.INSTANCE);
        var service = new RewardClaimService(proxyAttempts, new QuestDatabaseClaimLookup(QuestDatabase.INSTANCE),
            target, () -> Integer.toUnsignedLong(server.getTickCounter()), progress.claimPersistence(),
            CommonBootstrap.questLootGroups(server));
        var status = service.claimOnBehalfOf(requesterIdentity.id(), true, true, questId);
        BetterQuestingMod.LOGGER.info("BetterQuesting processed proxy claim requester={} player={} quest={} status={}",
            requesterIdentity.id(), identity.id(), questId, status);
        return status;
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
            return RewardClaimDispatcher.check(progress.claimPersistence(), quest, player, questId);
        } catch (IOException failure) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting could not read claim status player={} quest={}",
                player, questId, failure);
            return RewardClaimCheck.State.UNAVAILABLE;
        }
    }

    static Optional<byte[]> handle(byte[] frame, UUID senderId, RewardClaimTarget target,
                                    QuestDatabase database, QuestProgressLifecycle progress,
                                    ClaimAttemptLimiter limiter, long tick) {
        return handle(frame, senderId, target, database, progress, limiter, tick, null);
    }

    static Optional<byte[]> handle(byte[] frame, UUID senderId, RewardClaimTarget target,
                                    QuestDatabase database, QuestProgressLifecycle progress,
                                    ClaimAttemptLimiter limiter, long tick, LootRegistry loot) {
        var lookup = new QuestDatabaseClaimLookup(progress == null ? null : database);
        var service = new RewardClaimService(limiter, lookup, target, () -> tick,
            progress == null ? null : progress.claimPersistence(), loot);
        Optional<byte[]> response = service.handle(senderId, frame);
        response.flatMap(RewardClaimCodec::decodeResult).ifPresent(result -> {
            if (result.status() == RewardClaimStatus.CLAIMED || result.status() == RewardClaimStatus.PARTIAL_FAILURE
                || result.status() == RewardClaimStatus.INTERRUPTED) {
                BetterQuestingMod.LOGGER.info("BetterQuesting processed claim player={} quest={} status={}",
                    senderId, result.questId(), result.status());
            }
        });
        return response;
    }
}
