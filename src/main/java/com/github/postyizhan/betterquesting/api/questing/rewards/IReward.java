package com.github.postyizhan.betterquesting.api.questing.rewards;

import com.github.postyizhan.betterquesting.api.storage.INBTSaveLoad;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * getRewardGui and getRewardEditor are deferred with the client GUI layer to stage 5.
 */
public interface IReward extends INBTSaveLoad<NBTTagCompound> {
    String getUnlocalisedName();

    ResourceKey getFactoryID();

    /**
     * Platform-agnostic version of upstream {@code canClaim(EntityPlayer, Map.Entry)}
     * (IReward.java:26): whether the player may claim this reward at all.
     *
     * <p>The default is {@code true} because most upstream rewards also answer {@code true}
     * unconditionally (RewardItem.java:45-47, RewardXP.java:38-40). The global
     * {@code BQ_Settings.noRewards} gate of upstream {@code AbstractReward.claimReward}
     * (AbstractReward.java:17-20) is not applied here; that belongs to the caller.
     */
    default boolean canClaim(UUID playerId) { return true; }

    /**
     * Platform-agnostic version of upstream {@code claimReward(EntityPlayer, Map.Entry)}
     * (IReward.java:28): hands the reward to the player behind {@code target}.
     *
     * <p>The default is {@code false}: a reward that has not implemented its payout must not
     * pretend it was granted. {@code playerId} identifies the claiming player and {@code target}
     * supplies the player-side capabilities; both may be assumed non-null only after the
     * implementation has checked them.
     *
     * @return whether the reward was handed out in full
     */
    default boolean claim(UUID playerId, RewardClaimTarget target) { return false; }
}
