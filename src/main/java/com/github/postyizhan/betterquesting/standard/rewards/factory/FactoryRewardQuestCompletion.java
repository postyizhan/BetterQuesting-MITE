package com.github.postyizhan.betterquesting.standard.rewards.factory;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.RewardQuestCompletion;
import net.minecraft.NBTTagCompound;

/**
 * Upstream registers this factory as {@code new ResourceLocation(BQ_Standard.MODID, "questcompletion")}
 * (FactoryRewardQuestCompletion.java:17).
 */
public final class FactoryRewardQuestCompletion implements IFactoryData<IReward, NBTTagCompound> {
    public static final FactoryRewardQuestCompletion INSTANCE = new FactoryRewardQuestCompletion();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:questcompletion");

    private FactoryRewardQuestCompletion() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public RewardQuestCompletion createNew() {
        return new RewardQuestCompletion();
    }

    @Override
    public RewardQuestCompletion loadFromData(NBTTagCompound nbt) {
        RewardQuestCompletion reward = createNew();
        reward.readFromNBT(nbt);
        return reward;
    }
}
