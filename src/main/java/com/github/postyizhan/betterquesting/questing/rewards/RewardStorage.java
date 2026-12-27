package com.github.postyizhan.betterquesting.questing.rewards;

import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.storage.IDatabaseNBT;
import com.github.postyizhan.betterquesting.api.storage.SimpleDatabase;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

public class RewardStorage extends SimpleDatabase<IReward> implements IDatabaseNBT<IReward, NBTTagList, NBTTagList> {
    @Override
    public NBTTagList writeToNBT(NBTTagList nbt, List<Integer> subset) {
        for (DBEntry<IReward> entry : getEntries()) {
            if (subset != null && !subset.contains(entry.getID())) continue;
            NBTTagCompound tag = entry.getValue().writeToNBT(new NBTTagCompound());
            tag.setString("rewardID", entry.getValue().getFactoryID().toString());
            tag.setInteger("index", entry.getID());
            nbt.appendTag(tag);
        }
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagList nbt, boolean merge) {
        if (!merge) reset();
        List<IReward> unassigned = new ArrayList<>();
        for (int i = 0; i < nbt.tagCount(); i++) {
            NBTTagCompound tag = NbtCompat.getCompoundAt(nbt, i);
            if (tag == null) continue;
            int index = NbtCompat.isNumeric(tag, "index") ? NbtNumbers.readAsInt(tag.getTag("index")) : -1;
            String rewardId = NbtCompat.getTagId(tag, "rewardID") == 8 ? tag.getString("rewardID") : "";
            IReward reward = RewardRegistry.INSTANCE.createNew(ResourceKey.parse(rewardId));
            if (reward instanceof RewardPlaceholder) {
                NBTTagCompound original = NbtCompat.getTagId(tag, "orig_data") == 10
                    ? tag.getCompoundTag("orig_data")
                    : new NBTTagCompound();
                String origRewardId = NbtCompat.getTagId(original, "rewardID") == 8 ? original.getString("rewardID") : "";
                IReward restored = RewardRegistry.INSTANCE.createNew(ResourceKey.parse(origRewardId));
                if (restored != null) {
                    tag = original;
                    reward = restored;
                }
            }
            if (reward != null) reward.readFromNBT(tag);
            else {
                RewardPlaceholder placeholder = new RewardPlaceholder();
                placeholder.setRewardConfigData(tag);
                reward = placeholder;
            }
            if (index >= 0) add(index, reward); else unassigned.add(reward);
        }
        for (IReward reward : unassigned) add(nextID(), reward);
    }

    @Override
    public NBTTagList writeProgressToNBT(NBTTagList nbt, List<UUID> users) {
        return nbt;
    }

    @Override
    public void readProgressFromNBT(NBTTagList nbt, boolean merge) {
    }
}
