package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskOptionalRetrieval implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskOptionalRetrieval INSTANCE = new FactoryTaskOptionalRetrieval();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:optional_retrieval");

    private FactoryTaskOptionalRetrieval() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskOptionalRetrieval createNew() {
        return new TaskOptionalRetrieval();
    }

    @Override
    public TaskOptionalRetrieval loadFromData(NBTTagCompound nbt) {
        TaskOptionalRetrieval task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
