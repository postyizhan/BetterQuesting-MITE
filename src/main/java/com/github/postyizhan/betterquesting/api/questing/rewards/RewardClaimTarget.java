package com.github.postyizhan.betterquesting.api.questing.rewards;

import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * The minimal set of player-side capabilities a reward needs at claim time.
 *
 * <p>This is a platform-agnostic abstraction: a reward only ever talks to this interface, and the
 * platform layer implements it with a real player (inventory, XP, name). It replaces the
 * {@code EntityPlayer} parameter of upstream {@code IReward.canClaim} / {@code claimReward}
 * (IReward.java:26-28) so that the reward classes stay free of world, inventory and entity types.
 *
 * <p>The mutation methods have default implementations that mean "cannot do this": {@code false} for the
 * grant methods, {@code null} for the id query, {@code 0} for the clock and {@code ""} for the
 * name. A {@code RewardClaimTarget} that does not override a
 * capability therefore cannot fake a successful payout; the reward's {@link IReward#claim}
 * returns {@code false} in that case instead of pretending the reward was given.
 *
 * <p>Targets used by the durable server claim service return {@code false} only before an effect.
 * An exception leaves the effect's outcome uncertain, so the server preserves its issuance marker.
 */
public interface RewardClaimTarget {

    /** UUID of the claiming player, or {@code null} when the target has no known identity. */
    default UUID playerId() { return null; }

    /** Command sender name of the claiming player, or {@code ""} when unknown. */
    default String playerName() { return ""; }

    /**
     * Gives {@code amount} of the item {@code itemId} with damage {@code meta} and {@code tags}.
     *
     * @return {@code true} only when the whole amount was handed out; {@code false} when nothing
     *         or only part of it was given
     */
    default boolean giveItem(String itemId, int meta, int amount, NBTTagCompound tags) { return false; }

    /**
     * Grants {@code xp} raw experience points (not levels).
     *
     * @return {@code true} only when the experience was granted; {@code false} otherwise
     */
    default boolean grantXp(long xp) { return false; }

    /** Grants the point value of this many levels using the target's curve when available. */
    default boolean grantXpLevels(int levels, long portableXp) { return grantXp(portableXp); }

    /** Checks server command policy before any of the remaining rewards are issued. */
    default boolean canRunCommand(String command, UUID questId) { return true; }

    /**
     * Runs {@code command} as a server command on behalf of the claiming player.
     *
     * @param command the command line to execute
     * @param asPlayer {@code true} when the command runs with the claiming player as the
     *                 sender, {@code false} when it runs from the console / an anonymous
     *                 command block-like sender
     * @return {@code true} only when the command was dispatched; {@code false} otherwise
     */
    default boolean runCommand(String command, boolean asPlayer) { return false; }

    /**
     * Updates the claiming player's score on the scoreboard objective {@code scoreName}.
     *
     * @param scoreName name of the objective to create (criteria of the reward's choice) or
     *                  update
     * @param value the points to add to the current score ({@code relative}) or to assign to
     *              it ({@code !relative})
     * @param relative whether {@code value} is added to the current score ({@code true}) or
     *                 replaces it ({@code false})
     * @return {@code true} only when the score was changed; {@code false} otherwise
     */
    default boolean setScore(String scoreName, int value, boolean relative) { return false; }

    /**
     * Marks the quest {@code questId} as complete for the claiming player.
     *
     * @param questId the quest to complete
     * @param timestamp the completion time in milliseconds since the epoch; see
     *                  {@link #nowMillis}
     * @return {@code true} only when the quest was marked complete; {@code false} otherwise
     */
    default boolean completeQuest(UUID questId, long timestamp) { return false; }

    /**
     * Returns the current system time in milliseconds since the epoch.
     *
     * <p>Platform implementations should return the real system time, which is what a reward
     * passes as the completion timestamp of a quest. The default {@code 0} means "unknown".
     */
    default long nowMillis() { return 0L; }
}
