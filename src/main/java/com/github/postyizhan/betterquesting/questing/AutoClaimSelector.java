package com.github.postyizhan.betterquesting.questing;

import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Pure selection / claim logic for auto-claiming quests, split off from upstream so that it needs neither a
 * player entity nor the per-player {@code QuestCache}.
 * <p>
 * Upstream collects the auto-claim candidates in
 * {@code betterquesting.api2.cache.QuestCache.updateCache(EntityPlayer)} (QuestCache.java:157-161): a quest
 * with a completion entry goes into the pending set when the player has <em>not</em> claimed it and its
 * {@code AUTO_CLAIM} property is set. The claim itself happens in
 * {@code betterquesting.handlers.EventHandler.onLivingUpdate} (EventHandler.java:292-305): every pending quest
 * whose {@code canClaim(player)} holds is claimed with {@code claimReward(player)} and marked dirty.
 * {@link #select} is the first half (pending set plus the {@code canClaim} gate), {@link #claimAll} the second.
 * <p>
 * The {@code AUTO_CLAIM} flag is supplied by the caller through {@link AutoClaimFlag}: in production it comes
 * from the quest snapshot or the persisted quest properties, so this class never reads NBT.
 * <p>
 * Not reproduced here, left to the caller exactly as upstream keeps it outside these two fragments:
 * <ul>
 *     <li>the {@code EDIT_MODE} gate (EventHandler.java:293),</li>
 *     <li>the {@code isUnlocked(uuid) || LOCKED_PROGRESS} gate of {@code updateCache} (QuestCache.java:129-132),
 *     so prerequisite quests are <em>not</em> checked by this class,</li>
 *     <li>{@code forceChoice} / {@code RewardChoice} handling and party ({@code syncQuestRewards}) expansion,
 *     see {@link QuestInstance#claimRewards(UUID, RewardClaimTarget)},</li>
 *     <li>cache refresh and quest dirty marking: the caller must mark the affected quests itself.</li>
 * </ul>
 */
public final class AutoClaimSelector {
    private static final Logger LOGGER = LogManager.getLogger("BetterQuesting/AutoClaimSelector");

    /** Answers whether the {@code AUTO_CLAIM} flag is set for the given quest. */
    @FunctionalInterface
    public interface AutoClaimFlag {
        boolean test(QuestInstance quest);
    }

    private AutoClaimSelector() {
    }

    /**
     * Selects the quests of {@code quests} that are pending an auto-claim for {@code playerId}, in input order.
     * <p>
     * A quest is kept when all of the following hold:
     * <ol>
     *     <li>{@code autoClaim.test(quest)} is {@code true},</li>
     *     <li>{@link QuestInstance#hasClaimed(UUID)} is {@code false} for {@code playerId},</li>
     *     <li>{@link QuestInstance#canClaimAll(UUID)} is {@code true} for {@code playerId}.</li>
     * </ol>
     * Nothing is claimed and no state is changed. Because {@code hasClaimed} is {@code true} for a quest
     * without rewards, such a quest is never selected, matching upstream ({@code canClaim} is {@code false}
     * there). A quest that is already claimed is never selected.
     * <p>
     * {@code quests}, {@code playerId} or {@code autoClaim} being {@code null} yields an empty list; {@code null}
     * elements of {@code quests} are skipped.
     *
     * @param quests the quests to filter, may be {@code null} or contain {@code null} elements
     * @param playerId the player to select pending auto-claims for, may be {@code null}
     * @param autoClaim the source of the {@code AUTO_CLAIM} flag, may be {@code null}
     * @return the selected quests in input order, never {@code null}, a new list on every call
     */
    public static List<QuestInstance> select(Collection<QuestInstance> quests, UUID playerId, AutoClaimFlag autoClaim) {
        List<QuestInstance> selected = new ArrayList<>();
        if (quests == null || playerId == null || autoClaim == null) return selected;

        for (QuestInstance quest : quests) {
            if (quest == null) continue;
            if (!autoClaim.test(quest)) continue;
            if (quest.hasClaimed(playerId)) continue;
            if (!quest.canClaimAll(playerId)) continue;
            selected.add(quest);
        }
        return selected;
    }

    /**
     * Claims every quest of {@code selected} for {@code playerId} and returns how many of them succeeded.
     * <p>
     * Each quest is handed to {@link QuestInstance#claimRewards(UUID, RewardClaimTarget)} once, in list order,
     * and only counted when that call returns {@code true}. A quest that is no longer claimable at this point
     * (for example because it was claimed in between) simply returns {@code false} and is not counted.
     * <p>
     * A {@link RuntimeException} thrown by one quest is logged and skipped: auto-claiming must never let one
     * broken quest block the rewards of every other quest. This is a deliberate deviation from upstream,
     * whose loop (EventHandler.java:294-304) has no exception handling, so one throwing reward aborts the
     * whole loop for that tick. Note that the skipped quest is <em>not</em> rolled back: rewards that were
     * already handed out before the exception stay handed out, see the risk note on
     * {@link QuestInstance#claimRewards(UUID, RewardClaimTarget)}. The quest stays unclaimed and is selected
     * again on the next call, so the caller must make sure a persistently failing quest does not duplicate
     * payouts.
     * <p>
     * The list is not re-validated: callers should pass the result of {@link #select} (or an equivalently
     * filtered list). {@link QuestInstance#claimRewards} performs its own claim check, so an unrelated quest
     * is refused rather than paid out.
     *
     * @param selected the quests to claim, may be {@code null}; {@code null} elements are skipped
     * @param playerId the claiming player, may be {@code null}
     * @param target the player-side capabilities used for the payout, may be {@code null}
     * @return the number of quests claimed successfully, {@code 0} when any argument is {@code null}
     */
    public static int claimAll(List<QuestInstance> selected, UUID playerId, RewardClaimTarget target) {
        if (selected == null || playerId == null || target == null) return 0;

        int claimed = 0;
        for (QuestInstance quest : selected) {
            if (quest == null) continue;
            try {
                if (quest.claimRewards(playerId, target)) claimed++;
            } catch (RuntimeException exception) {
                LOGGER.warn("Auto-claim skipped a quest whose reward payout threw an exception", exception);
            }
        }
        return claimed;
    }
}
