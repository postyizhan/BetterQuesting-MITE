package com.github.postyizhan.betterquesting.standard.rewards.factory;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import net.minecraft.NBTTagCompound;

public final class FactoryRewardLootGroup implements IFactoryData<IReward, NBTTagCompound> {
    public static final FactoryRewardLootGroup INSTANCE = new FactoryRewardLootGroup();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:loot_group");

    private FactoryRewardLootGroup() {}

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public RewardLootGroup createNew() {
        return new RewardLootGroup();
    }

    @Override
    public RewardLootGroup loadFromData(NBTTagCompound nbt) {
        RewardLootGroup reward = createNew();
        reward.readFromNBT(nbt);
        return reward;
    }
}
