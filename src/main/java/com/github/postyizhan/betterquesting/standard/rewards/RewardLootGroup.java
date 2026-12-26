package com.github.postyizhan.betterquesting.standard.rewards;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardLootGroup;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;
import net.minecraft.NBTTagCompound;

/** A reference to a world loot group, issued through the durable claim executor. */
public final class RewardLootGroup implements IReward {
    public static final int MAX_ROLLS = 256;
    public static final int MAX_STACKS = 4096;

    private int groupId = -1;
    private int rolls = 1;

    public RewardLootGroup() {}

    public RewardLootGroup(int groupId, int rolls) {
        this.groupId = groupId;
        this.rolls = rolls;
    }

    public int groupId() {
        return groupId;
    }

    public int rolls() {
        return rolls;
    }

    @Override
    public boolean canClaim(UUID playerId) {
        return groupId >= 0 && rolls > 0 && rolls <= MAX_ROLLS;
    }

    /** Rolls with replacement. Every stack in each selected entry is part of the payout. */
    public List<ItemTypeSpec> roll(LootGroup group, RandomGenerator random) {
        if (!canClaim(null) || group == null || group.size() == 0) {
            throw new IllegalArgumentException("Invalid loot group reward");
        }
        List<ItemTypeSpec> items = new ArrayList<>();
        for (int i = 0; i < rolls; i++) {
            var entry = group.getRandomReward(random.nextFloat());
            if (entry.size() > MAX_STACKS - items.size()) {
                throw new IllegalArgumentException("Loot group reward exceeds the stack limit");
            }
            items.addAll(entry);
        }
        return items;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setInteger("groupID", groupId);
        nbt.setInteger("rolls", rolls);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        groupId = NbtCompat.isNumeric(nbt, "groupID") ? NbtNumbers.readAsInt(nbt.getTag("groupID")) : -1;
        rolls = NbtCompat.isNumeric(nbt, "rolls") ? NbtNumbers.readAsInt(nbt.getTag("rolls")) : 1;
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryRewardLootGroup.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.reward.loot_group";
    }
}
