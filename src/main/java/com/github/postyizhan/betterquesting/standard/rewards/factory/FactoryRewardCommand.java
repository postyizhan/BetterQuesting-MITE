package com.github.postyizhan.betterquesting.standard.rewards.factory;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;
import net.minecraft.NBTTagCompound;

/**
 * Upstream registers this factory as {@code new ResourceLocation(BQ_Standard.MODID, "command")}
 * (FactoryRewardCommand.java:17).
 */
public final class FactoryRewardCommand implements IFactoryData<IReward, NBTTagCompound> {
    public static final FactoryRewardCommand INSTANCE = new FactoryRewardCommand();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:command");

    private FactoryRewardCommand() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public RewardCommand createNew() {
        return new RewardCommand();
    }

    @Override
    public RewardCommand loadFromData(NBTTagCompound nbt) {
        RewardCommand reward = createNew();
        reward.readFromNBT(nbt);
        return reward;
    }
}
