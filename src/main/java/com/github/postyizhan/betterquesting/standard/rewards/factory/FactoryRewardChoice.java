package com.github.postyizhan.betterquesting.standard.rewards.factory;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import net.minecraft.NBTTagCompound;

/**
 * Upstream registers this factory as {@code new ResourceLocation(BQ_Standard.MODID, "choice")}
 * (FactoryRewardChoice.java:17).
 */
public final class FactoryRewardChoice implements IFactoryData<IReward, NBTTagCompound> {
    public static final FactoryRewardChoice INSTANCE = new FactoryRewardChoice();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:choice");

    private FactoryRewardChoice() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public RewardChoice createNew() {
        return new RewardChoice();
    }

    @Override
    public RewardChoice loadFromData(NBTTagCompound nbt) {
        RewardChoice reward = createNew();
        reward.readFromNBT(nbt);
        return reward;
    }
}
