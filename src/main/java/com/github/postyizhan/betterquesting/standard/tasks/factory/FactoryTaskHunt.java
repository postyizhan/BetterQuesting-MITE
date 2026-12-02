package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskHunt implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskHunt INSTANCE = new FactoryTaskHunt();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:hunt");

    private FactoryTaskHunt() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskHunt createNew() {
        return new TaskHunt();
    }

    @Override
    public TaskHunt loadFromData(NBTTagCompound nbt) {
        TaskHunt task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
