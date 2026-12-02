package com.github.postyizhan.betterquesting.standard.rewards.factory;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import net.minecraft.NBTTagCompound;

/**
 * Upstream registers this factory as {@code new ResourceLocation(BQ_Standard.MODID, "item")}
 * (FactoryRewardItem.java:17).
 */
public final class FactoryRewardItem implements IFactoryData<IReward, NBTTagCompound> {
    public static final FactoryRewardItem INSTANCE = new FactoryRewardItem();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:item");

    private FactoryRewardItem() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public RewardItem createNew() {
        return new RewardItem();
    }

    @Override
    public RewardItem loadFromData(NBTTagCompound nbt) {
        RewardItem reward = createNew();
        reward.readFromNBT(nbt);
        return reward;
    }
}
