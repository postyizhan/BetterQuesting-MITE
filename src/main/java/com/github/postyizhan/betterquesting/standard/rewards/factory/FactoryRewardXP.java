package com.github.postyizhan.betterquesting.standard.rewards.factory;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import net.minecraft.NBTTagCompound;

/**
 * Upstream registers this factory as {@code new ResourceLocation(BQ_Standard.MODID, "xp")}
 * (FactoryRewardXP.java:17).
 */
public final class FactoryRewardXP implements IFactoryData<IReward, NBTTagCompound> {
    public static final FactoryRewardXP INSTANCE = new FactoryRewardXP();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:xp");

    private FactoryRewardXP() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public RewardXP createNew() {
        return new RewardXP();
    }

    @Override
    public RewardXP loadFromData(NBTTagCompound nbt) {
        RewardXP reward = createNew();
        reward.readFromNBT(nbt);
        return reward;
    }
}
