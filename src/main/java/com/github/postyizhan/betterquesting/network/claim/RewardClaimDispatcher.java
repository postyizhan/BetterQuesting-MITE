package com.github.postyizhan.betterquesting.network.claim;

import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence;
import java.io.IOException;
import java.util.UUID;

/** Resolves a quest and dispatches a claim on the owning server thread. */
public final class RewardClaimDispatcher {
    /**
     * Placeholder quest id used by the {@code request == null} and {@code request.questId() == null}
     * branches, where no quest context exists. Not a real quest; do not send it to a client.
     */
    public static final UUID NO_QUEST_UUID = new UUID(0L, 0L);

    private RewardClaimDispatcher() {
    }

    /**
     * Resolves a quest by id for the claim gates.
     *
     * <p>Called on the server main thread. Returning {@code null} means the quest does not exist
     * or is not loaded and leads to {@link RewardClaimStatus#REJECTED}. Throwing a
     * {@link RuntimeException} also leads to {@link RewardClaimStatus#REJECTED}.</p>
     */
    @FunctionalInterface
    public interface QuestLookup {
        QuestInstance find(UUID questId);
    }

    /**
     * Runs the claim gates for one request.
     *
     * @param request the decoded client request; {@code null} yields a {@code REJECTED} result
     *        carrying {@link #NO_QUEST_UUID}. {@code questId} is non-null by the
     *        {@link RewardClaimRequest} compact constructor and is not re-checked here.
     * @param playerId the server-resolved identity of the claiming player
     * @param lookup resolves the requested quest id to a loaded quest
     * @param target the player-side capabilities used for the payout
     * @return the outcome, never {@code null}
     */
    public static RewardClaimResult dispatch(RewardClaimRequest request, UUID playerId,
                                              QuestLookup lookup, RewardClaimTarget target) {
        return dispatch(request, playerId, lookup, target, true, null, null);
    }

    static RewardClaimResult dispatch(RewardClaimRequest request, UUID playerId, QuestLookup lookup,
                                      RewardClaimTarget target, boolean admitted, QuestClaimPersistence claims,
                                      LootRegistry loot) {
        if (request == null) {
            return new RewardClaimResult(NO_QUEST_UUID, RewardClaimStatus.REJECTED);
        }
        UUID questId = request.questId();
        if (playerId == null || lookup == null || target == null) {
            return new RewardClaimResult(questId, RewardClaimStatus.REJECTED);
        }

        QuestInstance quest;
        try {
            quest = lookup.find(questId);
        } catch (RuntimeException exception) {
            return new RewardClaimResult(questId, RewardClaimStatus.REJECTED);
        }
        if (quest == null) {
            return new RewardClaimResult(questId, RewardClaimStatus.REJECTED);
        }
        if (!admitted) {
            var ownProgress = quest.getCompletionInfo(playerId);
            return new RewardClaimResult(questId, ownProgress != null && ownProgress.getBoolean("claimed")
                ? RewardClaimStatus.ALREADY_CLAIMED : RewardClaimStatus.REJECTED);
        }
        if (claims != null) {
            return new RewardClaimResult(questId, RewardClaimExecution.claim(request, playerId, quest, target, claims, loot));
        }
        if (quest.hasClaimed(playerId)) {
            return new RewardClaimResult(questId, RewardClaimStatus.ALREADY_CLAIMED);
        }
        if (!quest.canClaimAll(playerId)) {
            return new RewardClaimResult(questId, RewardClaimStatus.NOT_CLAIMABLE);
        }
        return new RewardClaimResult(questId,
                quest.claimRewards(playerId, target) ? RewardClaimStatus.CLAIMED : RewardClaimStatus.PARTIAL_FAILURE);
    }

    /** Pays a server-selected party beneficiary through the same durable claim path as a manual request. */
    public static RewardClaimStatus claimSharedReward(UUID questId, QuestInstance quest, RewardClaimTarget target,
                                                      QuestClaimPersistence claims, LootRegistry loot) {
        var request = new RewardClaimRequest(questId, RewardClaimRequest.NO_CHOICE);
        return RewardClaimExecution.claim(request, target.playerId(), quest, target, claims, loot);
    }

    public static RewardClaimCheck.State check(QuestClaimPersistence claims, QuestInstance quest, UUID playerId,
                                               UUID questId) throws IOException {
        return RewardClaimExecution.check(claims, quest, playerId, questId);
    }
}
