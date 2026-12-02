package com.github.postyizhan.betterquesting.standard.rewards.factory;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import net.minecraft.NBTTagCompound;

/**
 * Upstream registers this factory as {@code new ResourceLocation(BQ_Standard.MODID, "scoreboard")}
 * (FactoryRewardScoreboard.java:17).
 */
public final class FactoryRewardScoreboard implements IFactoryData<IReward, NBTTagCompound> {
    public static final FactoryRewardScoreboard INSTANCE = new FactoryRewardScoreboard();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:scoreboard");

    private FactoryRewardScoreboard() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public RewardScoreboard createNew() {
        return new RewardScoreboard();
    }

    @Override
    public RewardScoreboard loadFromData(NBTTagCompound nbt) {
        RewardScoreboard reward = createNew();
        reward.readFromNBT(nbt);
        return reward;
    }
}
