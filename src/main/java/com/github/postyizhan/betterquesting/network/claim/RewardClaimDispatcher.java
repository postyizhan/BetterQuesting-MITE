package com.github.postyizhan.betterquesting.network.claim;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence;
import java.io.IOException;
import java.util.UUID;

/**
 * Maps one {@link RewardClaimRequest} to a {@link RewardClaimResult} on the server side, without
 * touching the network stack.
 *
 * <p>This is a pure decision step: it receives an already-decoded request, a server-resolved
 * player id and a quest lookup, runs the claim gates in a fixed order and returns the outcome. It
 * has no dependency on RustedIronCore or packet types, so the packet handler that feeds it stays
 * the only place those appear. Nothing here is thread-safe by itself; the caller runs on the
 * server main thread.</p>
 *
 * <p>{@code playerId} comes from the authenticated connection. The durable service refuses
 * a choice index until the protocol can associate it with a specific reward.</p>
 *
 * <p>The gates run in this order and the first one that applies decides the result:</p>
 * <table border="1">
 *   <caption>Gate order</caption>
 *   <tr><th>#</th><th>Condition</th><th>Status</th><th>{@code questId} of the result</th></tr>
 *   <tr><td>1</td><td>{@code request == null}</td>
 *       <td>{@link RewardClaimStatus#REJECTED}</td>
 *       <td>{@link #NO_QUEST_UUID} ({@code new UUID(0, 0)})</td></tr>
 *   <tr><td>2</td><td>{@code request.questId() == null}</td>
 *       <td>{@link RewardClaimStatus#REJECTED}</td>
 *       <td>{@link #NO_QUEST_UUID} ({@code new UUID(0, 0)})</td></tr>
 *   <tr><td>3</td><td>{@code playerId == null}, {@code lookup == null} or {@code target == null}</td>
 *       <td>{@link RewardClaimStatus#REJECTED}</td><td>{@code request.questId()}</td></tr>
 *   <tr><td>4</td><td>{@code lookup.find(request.questId())} returns {@code null}</td>
 *       <td>{@link RewardClaimStatus#REJECTED}</td><td>{@code request.questId()}</td></tr>
 *   <tr><td>5</td><td>{@code quest.hasClaimed(playerId)}</td>
 *       <td>{@link RewardClaimStatus#ALREADY_CLAIMED}</td><td>{@code request.questId()}</td></tr>
 *   <tr><td>6</td><td>{@code !quest.canClaimAll(playerId)}</td>
 *       <td>{@link RewardClaimStatus#NOT_CLAIMABLE}</td><td>{@code request.questId()}</td></tr>
 *   <tr><td>7</td><td>{@code quest.claimRewards(playerId, target)} returns {@code true}</td>
 *       <td>{@link RewardClaimStatus#CLAIMED}</td><td>{@code request.questId()}</td></tr>
 *   <tr><td>7</td><td>{@code quest.claimRewards(playerId, target)} returns {@code false}</td>
 *       <td>{@link RewardClaimStatus#PARTIAL_FAILURE}</td><td>{@code request.questId()}</td></tr>
 *   <tr><td>8</td><td>{@code lookup.find} throws a {@link RuntimeException}</td>
 *       <td>{@link RewardClaimStatus#REJECTED}</td><td>{@code request.questId()}</td></tr>
 * </table>
 *
 * <p>Gates 1 and 2 have no usable quest context: there is no request to take an id from, or the
 * request carries none. Both return {@link #NO_QUEST_UUID}. That value is a placeholder for
 * callers that need a non-{@code null} result object; it is not a real quest and <em>must
 * not</em> be written back to the client as if it named one.</p>
 *
 * <p>Gate 2 exists because {@link RewardClaimRequest} is a {@code record} whose compact
 * constructor rejects a {@code null} {@code questId} at the normal construction paths, but that
 * check does not hold for instances created by bypassing the constructor (reflection,
 * deserialization). The dispatcher treats the request as untrusted and re-checks rather than
 * assuming the invariant, which would otherwise surface as a {@link NullPointerException} from
 * the {@link RewardClaimResult} constructor.</p>
 *
 * <p>Gate 8 only covers {@code lookup.find}. The lookup may be backed by a storage layer that is
 * in the middle of loading or unloading, and an exception thrown there must fail closed: the
 * claim is refused and nothing is handed out, instead of the exception propagating into packet
 * handling where it could tear down the connection. Checked exceptions cannot escape a
 * {@link QuestLookup} by signature; errors ({@code Error} subclasses) are not caught, because
 * they mean the JVM is in an unusable state.</p>
 *
 * <p>The durable path also checks the claim store before deciding whether the quest is
 * claimable. It reserves each admitted claim before payout, including attempts that end in
 * {@link RewardClaimStatus#PARTIAL_FAILURE}. Reward exceptions reach the caller.</p>
 */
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
        return dispatch(request, playerId, lookup, target, true, null);
    }

    static RewardClaimResult dispatch(RewardClaimRequest request, UUID playerId, QuestLookup lookup,
                                      RewardClaimTarget target, boolean admitted, QuestClaimPersistence claims) {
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
        if (quest.hasClaimed(playerId)) {
            return new RewardClaimResult(questId, RewardClaimStatus.ALREADY_CLAIMED);
        }
        if (claims != null) {
            try {
                if (claims.exists(playerId, questId)) {
                    return new RewardClaimResult(questId, RewardClaimStatus.ALREADY_CLAIMED);
                }
            } catch (IOException failure) {
                logStorageFailure(playerId, questId, failure);
                return new RewardClaimResult(questId, RewardClaimStatus.REJECTED);
            }
        }
        if (!quest.canClaimAll(playerId)) {
            return new RewardClaimResult(questId, RewardClaimStatus.NOT_CLAIMABLE);
        }
        if (claims != null) {
            boolean unavailableReward = quest.getRewards().getEntries().stream().anyMatch(entry ->
                entry.getValue() instanceof RewardPlaceholder
                    || entry.getValue() instanceof RewardChoice choice
                    && (choice.choices.isEmpty() || !choice.isSelectionClaimable(playerId)));
            if (unavailableReward) return new RewardClaimResult(questId, RewardClaimStatus.NOT_CLAIMABLE);
            RewardClaimStatus status = switch (quest.claimRewardsOnce(playerId, target,
                () -> recordClaim(claims, playerId, questId))) {
                case CLAIMED -> RewardClaimStatus.CLAIMED;
                case REFUSED -> RewardClaimStatus.REJECTED;
                case PARTIAL_FAILURE -> RewardClaimStatus.PARTIAL_FAILURE;
            };
            return new RewardClaimResult(questId, status);
        }
        return new RewardClaimResult(questId,
                quest.claimRewards(playerId, target) ? RewardClaimStatus.CLAIMED : RewardClaimStatus.PARTIAL_FAILURE);
    }

    private static boolean recordClaim(QuestClaimPersistence claims, UUID playerId, UUID questId) {
        try {
            claims.record(playerId, questId);
            return true;
        } catch (IOException failure) {
            logStorageFailure(playerId, questId, failure);
            return false;
        }
    }

    private static void logStorageFailure(UUID playerId, UUID questId, IOException failure) {
        BetterQuestingMod.LOGGER.warn("BetterQuesting could not access claim player={} quest={}",
            playerId, questId, failure);
    }
}
