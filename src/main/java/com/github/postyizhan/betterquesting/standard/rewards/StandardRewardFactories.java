package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardLootGroup;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import net.minecraft.NBTTagCompound;

/**
 * Registers the standard reward factories.
 *
 * <p>Idempotent by design: {@code RewardRegistry.register} throws on a duplicate key, so each
 * factory is only registered when its ID is still absent. This makes repeated calls (for example
 * a test calling {@link #register} after bootstrap already did) safe instead of fatal.
 *
 * <p>Common-side only: nothing here may reference client classes, as this runs during
 * {@code CommonBootstrap} on both physical sides.
 */
public final class StandardRewardFactories {
    private StandardRewardFactories() {
    }

    public static synchronized void register() {
        registerIfAbsent(FactoryRewardItem.INSTANCE);
        registerIfAbsent(FactoryRewardXP.INSTANCE);
        registerIfAbsent(FactoryRewardCommand.INSTANCE);
        registerIfAbsent(FactoryRewardScoreboard.INSTANCE);
        registerIfAbsent(FactoryRewardQuestCompletion.INSTANCE);
        registerIfAbsent(FactoryRewardChoice.INSTANCE);
        registerIfAbsent(FactoryRewardLootGroup.INSTANCE);
    }

    private static void registerIfAbsent(IFactoryData<IReward, NBTTagCompound> factory) {
        if (RewardRegistry.INSTANCE.getFactory(factory.getRegistryName()) == null) {
            RewardRegistry.INSTANCE.register(factory);
        }
    }
}
