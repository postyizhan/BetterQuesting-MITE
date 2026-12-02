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
 * <p>Every method has a default implementation that means "cannot do this": {@code false} for the
 * grant methods, {@code null} for the id query and {@code ""} for the name. A
 * {@code RewardClaimTarget} that does not override a capability therefore cannot fake a
 * successful payout; the reward's {@link IReward#claim} returns {@code false} in that case
 * instead of pretending the reward was given.
 *
 * <p>Only the methods a reward actually needs should be overridden; the rest keep their
 * "cannot do" defaults.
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
}
