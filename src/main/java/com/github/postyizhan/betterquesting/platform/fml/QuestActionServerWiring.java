package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.network.claim.ClaimAttemptLimiter;
import com.github.postyizhan.betterquesting.network.claim.QuestDatabaseClaimLookup;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimCodec;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimService;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimStatus;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimTransportPackets;
import com.github.postyizhan.betterquesting.network.questaction.QuestActionRequest;
import com.github.postyizhan.betterquesting.network.questaction.QuestActionTransportPackets;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Network;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumGameType;
import net.minecraft.NetServerHandler;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;

/**
 * Server-side handler for C2S manual quest actions ({@code betterquesting:quest_action}):
 * {@code DETECT} (inventory detect/consume + immediate poll) and {@code CLAIM_ALL} (batch durable
 * claim respecting server authority, dead/ghost checks, rate limiting, and choice-reward policy).
 */
final class QuestActionServerWiring {
    private static ClaimAttemptLimiter detectLimiter = newLimiter();
    private static ClaimAttemptLimiter claimAllLimiter = newLimiter();

    private QuestActionServerWiring() {
    }

    static void registerReader() {
        QuestActionTransportPackets.registerServer(QuestActionServerWiring::receive);
        BetterQuestingMod.LOGGER.info("BetterQuesting registered server quest_action channel {}",
            QuestActionTransportPackets.CHANNEL);
    }

    static void resetAttempts() {
        detectLimiter = newLimiter();
        claimAllLimiter = newLimiter();
    }

    private static ClaimAttemptLimiter newLimiter() {
        return new ClaimAttemptLimiter(4096, 20, 8);
    }

    private static void receive(EntityPlayer sender, QuestActionRequest request) {
        if (!(sender instanceof ServerPlayer player) || request == null) return;
        MinecraftServer server = player.mcServer;
        PlayerIdentity identity = liveIdentity(player);
        if (identity == null || player.isGhost() || !player.isEntityAlive()) return;
        long tick = Integer.toUnsignedLong(server.getTickCounter());

        switch (request.type()) {
            case DETECT -> handleDetect(player, identity.id(), request.questIds(), tick);
            case CLAIM_ALL -> handleClaimAll(player, identity.id(), request.questIds(), request.forceChoice(), tick);
        }
    }

    private static void handleDetect(ServerPlayer player, UUID playerId, List<UUID> questIds, long tick) {
        if (Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE))) return;
        EnumGameType mode = player.theItemInWorldManager == null ? null : player.theItemInWorldManager.getGameType();
        if (mode == EnumGameType.CREATIVE || player.capabilities.isCreativeMode) return;
        if (!detectLimiter.allow(playerId, new UUID(0L, 1L), tick)) return;
        MiteQuestEvents.detectQuests(player, questIds);
    }

    private static void handleClaimAll(
        ServerPlayer player,
        UUID playerId,
        List<UUID> questIds,
        boolean forceChoice,
        long tick
    ) {
        MinecraftServer server = player.mcServer;
        QuestProgressLifecycle progress = CommonBootstrap.writableQuestProgress(server);
        if (progress == null) return;
        if (!claimAllLimiter.allow(playerId, new UUID(0L, 2L), tick)) return;

        RewardClaimTarget target = new MiteRewardClaimTarget(player, playerId, QuestDatabase.INSTANCE);
        var lookup = new QuestDatabaseClaimLookup(QuestDatabase.INSTANCE);
        var service = new RewardClaimService(RewardClaimServerWiring.sharedAttempts(), lookup, target, () -> tick,
            progress.claimPersistence(), CommonBootstrap.questLootGroups(server));
        Set<UUID> synced = new HashSet<>();
        Set<UUID> uniqueIds = new java.util.LinkedHashSet<>(questIds);
        for (UUID questId : uniqueIds) {
            if (questId == null) continue;
            if (player.isGhost() || !player.isEntityAlive() || liveIdentity(player) == null) break;
            QuestInstance quest = lookup.find(questId);
            if (quest == null || !quest.canClaimBasically(playerId)) continue;
            Map<Integer, Integer> selections = buildClaimSelections(quest, playerId, forceChoice);
            if (selections == null) continue;
            RewardClaimRequest req = new RewardClaimRequest(questId, selections);
            byte[] encoded = RewardClaimCodec.encodeRequest(req);
            service.handle(playerId, encoded).ifPresent(resultFrame -> {
                Network.sendToClient(player, RewardClaimTransportPackets.result(resultFrame));
                RewardClaimCodec.decodeResult(resultFrame).ifPresent(res -> {
                    if (res.status() == RewardClaimStatus.CLAIMED || res.status() == RewardClaimStatus.ALREADY_CLAIMED) {
                        synced.add(questId);
                    }
                });
            });
        }
        if (!synced.isEmpty()) {
            QuestSyncServerWiring.sendProgress(player, synced);
        }
    }

    static Map<Integer, Integer> buildClaimSelections(QuestInstance quest, UUID playerId, boolean forceChoice) {
        Map<Integer, Integer> selections = new HashMap<>();
        for (DBEntry<IReward> entry : quest.getRewards().getEntries()) {
            if (!(entry.getValue() instanceof RewardChoice choice)) continue;
            if (choice.choices.isEmpty()) continue;
            int sel = choice.getSelection(playerId);
            if (sel >= 0 && sel < choice.choices.size()) {
                selections.put(entry.getID(), sel);
            } else if (forceChoice) {
                var first = choice.choices.get(0);
                if (first == null || first.amount <= 0) {
                    return null;
                }
                selections.put(entry.getID(), 0);
            } else {
                return null;
            }
        }
        return selections;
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
}
