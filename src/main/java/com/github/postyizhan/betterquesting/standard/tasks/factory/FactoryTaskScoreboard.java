package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskScoreboard implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskScoreboard INSTANCE = new FactoryTaskScoreboard();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:scoreboard");

    private FactoryTaskScoreboard() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskScoreboard createNew() {
        return new TaskScoreboard();
    }

    @Override
    public TaskScoreboard loadFromData(NBTTagCompound nbt) {
        TaskScoreboard task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
