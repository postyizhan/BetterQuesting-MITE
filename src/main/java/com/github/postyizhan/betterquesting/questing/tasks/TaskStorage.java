package com.github.postyizhan.betterquesting.questing.tasks;

import com.github.postyizhan.betterquesting.api.placeholders.tasks.FactoryTaskPlaceholder;
import com.github.postyizhan.betterquesting.api.placeholders.tasks.TaskPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.storage.IDatabaseNBT;
import com.github.postyizhan.betterquesting.api.storage.SimpleDatabase;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskBase;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

public class TaskStorage extends SimpleDatabase<ITask> implements IDatabaseNBT<ITask, NBTTagList, NBTTagList> {
    @Override
    public NBTTagList writeToNBT(NBTTagList nbt, List<Integer> subset) {
        for (DBEntry<ITask> entry : getEntries()) {
            if (subset != null && !subset.contains(entry.getID())) continue;
            NBTTagCompound tag = entry.getValue().writeToNBT(new NBTTagCompound());
            tag.setString("taskID", entry.getValue().getFactoryID().toString());
            tag.setInteger("index", entry.getID());
            nbt.appendTag(tag);
        }
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagList nbt, boolean merge) {
        if (!merge) reset();
        List<ITask> unassigned = new ArrayList<>();
        for (int i = 0; i < nbt.tagCount(); i++) {
            NBTTagCompound tag = NbtCompat.getCompoundAt(nbt, i);
            if (tag == null) continue;
            int index = NbtCompat.isNumeric(tag, "index") ? NbtNumbers.readAsInt(tag.getTag("index")) : -1;
            String taskId = NbtCompat.getTagId(tag, "taskID") == 8 ? tag.getString("taskID") : "";
            ITask task = TaskRegistry.INSTANCE.createNew(ResourceKey.parse(taskId));
            if (task instanceof TaskPlaceholder) {
                NBTTagCompound original = NbtCompat.getTagId(tag, "orig_data") == 10
                    ? tag.getCompoundTag("orig_data")
                    : new NBTTagCompound();
                String origTaskId = NbtCompat.getTagId(original, "taskID") == 8 ? original.getString("taskID") : "";
                ITask restored = TaskRegistry.INSTANCE.createNew(ResourceKey.parse(origTaskId));
                if (restored != null) {
                    tag = original;
                    task = restored;
                }
            }
            if (task != null) task.readFromNBT(tag);
            else {
                TaskPlaceholder placeholder = new TaskPlaceholder();
                placeholder.setTaskConfigData(tag);
                task = placeholder;
            }
            if (index >= 0) add(index, task); else unassigned.add(task);
        }
        for (ITask task : unassigned) add(nextID(), task);
    }

    @Override
    public NBTTagList writeProgressToNBT(NBTTagList nbt, List<UUID> users) {
        for (DBEntry<ITask> entry : getEntries()) {
            NBTTagCompound tag = entry.getValue().writeProgressToNBT(new NBTTagCompound(), users);
            tag.setString("taskID", entry.getValue().getFactoryID().toString());
            tag.setInteger("index", entry.getID());
            nbt.appendTag(tag);
        }
        return nbt;
    }

    @Override
    public void readProgressFromNBT(NBTTagList nbt, boolean merge) {
        for (int i = 0; i < nbt.tagCount(); i++) {
            NBTTagCompound tag = NbtCompat.getCompoundAt(nbt, i);
            if (tag == null) continue;
            int index = NbtCompat.isNumeric(tag, "index") ? NbtNumbers.readAsInt(tag.getTag("index")) : -1;
            ResourceKey id = ResourceKey.parse(NbtCompat.getTagId(tag, "taskID") == 8 ? tag.getString("taskID") : "");
            ITask task = getValue(index);
            if (task instanceof TaskPlaceholder placeholder) {
                if (!task.getFactoryID().equals(id)) placeholder.setTaskProgressData(tag);
                else task.readProgressFromNBT(tag, merge);
            } else if (task != null) {
                if (task.getFactoryID().equals(id)) task.readProgressFromNBT(tag, merge);
                else if (FactoryTaskPlaceholder.INSTANCE.getRegistryName().equals(id)) {
                    NBTTagCompound origProg = NbtCompat.getTagId(tag, "orig_prog") == 10
                        ? tag.getCompoundTag("orig_prog")
                        : new NBTTagCompound();
                    task.readProgressFromNBT(origProg, merge);
                }
            }
        }
    }

    public void getUsersWithProgressData(Set<UUID> target) {
        if (target == null) return;
        for (DBEntry<ITask> entry : getEntries()) {
            ITask task = entry.getValue();
            if (task instanceof TaskBase base) {
                base.getUsersWithProgressData(target);
            } else if (task instanceof TaskPlaceholder placeholder) {
                collectPlaceholderUsers(placeholder.getTaskProgressData(), target);
            }
        }
    }

    private static void collectPlaceholderUsers(NBTTagCompound progress, Set<UUID> target) {
        if (progress == null || progress.hasNoTags()) return;
        collectUuidStrings(NbtCompat.getListOrEmpty(progress, "completeUsers"), target);
        collectUuidStrings(NbtCompat.getListOrEmpty(progress, "skippedUsers"), target);
        NBTTagList entries = NbtCompat.getListOrEmpty(progress, "userProgress");
        for (NBTBase element : NbtCompat.elements(entries)) {
            if (element instanceof NBTTagCompound compound && NbtCompat.getTagId(compound, "uuid") == 8) {
                addUuid(compound.getString("uuid"), target);
            }
        }
    }

    private static void collectUuidStrings(NBTTagList list, Set<UUID> target) {
        for (NBTBase element : NbtCompat.elements(list)) {
            if (element instanceof NBTTagString str && str.data != null) {
                addUuid(str.data, target);
            }
        }
    }

    private static void addUuid(String raw, Set<UUID> target) {
        if (raw == null || raw.isEmpty()) return;
        try {
            target.add(UUID.fromString(raw));
        } catch (IllegalArgumentException ignored) {
            // Malformed legacy entry must not prevent collecting remaining player IDs.
        }
    }
}
