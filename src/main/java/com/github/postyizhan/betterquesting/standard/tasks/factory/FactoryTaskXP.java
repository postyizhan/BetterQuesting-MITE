package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskXP implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskXP INSTANCE = new FactoryTaskXP();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:xp");

    private FactoryTaskXP() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskXP createNew() {
        return new TaskXP();
    }

    @Override
    public TaskXP loadFromData(NBTTagCompound nbt) {
        TaskXP task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
