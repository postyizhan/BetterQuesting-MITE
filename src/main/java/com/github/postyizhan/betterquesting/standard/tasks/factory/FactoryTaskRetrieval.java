package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskRetrieval implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskRetrieval INSTANCE = new FactoryTaskRetrieval();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:retrieval");

    private FactoryTaskRetrieval() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskRetrieval createNew() {
        return new TaskRetrieval();
    }

    @Override
    public TaskRetrieval loadFromData(NBTTagCompound nbt) {
        TaskRetrieval task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
