package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskOptionalRetrieval;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

/**
 * Optional retrieval task, the port of upstream {@code bq_standard.tasks.TaskOptionalRetrieval}
 * (TaskOptionalRetrieval.java:10-26).
 *
 * A player can explicitly skip the item submission for the current quest run. Keep that choice
 * separate from the item counters and the completion flag, which the quest can set on its own.
 */
public class TaskOptionalRetrieval extends TaskRetrieval {
    public static final String SKIPPED_USERS = "skippedUsers";
    private final Set<UUID> skippedUsers = new TreeSet<>();

    public boolean isSkipped(UUID player) {
        return player != null && skippedUsers.contains(player);
    }

    public boolean skip(UUID player) {
        return canReceiveItems(player) && skippedUsers.add(player);
    }

    @Override
    protected boolean canReceiveItems(UUID player) {
        return super.canReceiveItems(player) && !isSkipped(player);
    }

    @Override
    public void resetUser(UUID player) {
        super.resetUser(player);
        if (player == null) skippedUsers.clear();
        else skippedUsers.remove(player);
    }

    @Override
    public void getUsersWithProgressData(Set<UUID> target) {
        super.getUsersWithProgressData(target);
        target.addAll(skippedUsers);
    }

    @Override
    public NBTTagCompound writeProgressToNBT(NBTTagCompound nbt, List<UUID> users) {
        super.writeProgressToNBT(nbt, users);
        NBTTagList skipped = new NBTTagList();
        for (UUID player : skippedUsers) {
            if (users == null || users.contains(player)) skipped.appendTag(new NBTTagString("", player.toString()));
        }
        if (skipped.tagCount() > 0) nbt.setTag(SKIPPED_USERS, skipped);
        else nbt.removeTag(SKIPPED_USERS);
        return nbt;
    }

    @Override
    public void readProgressFromNBT(NBTTagCompound nbt, boolean merge) {
        super.readProgressFromNBT(nbt, merge);
        if (!merge) skippedUsers.clear();
        for (var tag : NbtCompat.elements(NbtCompat.getListOrEmpty(nbt, SKIPPED_USERS))) {
            if (!(tag instanceof NBTTagString name) || name.data == null) continue;
            try {
                UUID player = UUID.fromString(name.data);
                if (player.toString().equals(name.data)) skippedUsers.add(player);
            } catch (IllegalArgumentException malformedUuid) {
                // A malformed entry does not prevent other players' choices from loading.
            }
        }
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.optional_retrieval";
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskOptionalRetrieval.INSTANCE.getRegistryName();
    }

    /**
     * Always {@code true}, independent of {@code uuid}: upstream (TaskOptionalRetrieval.java:22-25)
     * marks an optional task as ignored. Upstream counts ignored tasks as complete in {@code done}
     * ({@code QuestInstance.java:127-131}) and also marks them complete when the quest completes
     * ({@code QuestInstance.java:359-367}), so such optional tasks never block the quest
     * completion check.
     */
    @Override
    public boolean ignored(UUID uuid) {
        return true;
    }
}
