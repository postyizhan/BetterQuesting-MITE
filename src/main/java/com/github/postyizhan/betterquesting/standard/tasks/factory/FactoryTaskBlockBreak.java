package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskBlockBreak implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskBlockBreak INSTANCE = new FactoryTaskBlockBreak();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:block_break");

    private FactoryTaskBlockBreak() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskBlockBreak createNew() {
        return new TaskBlockBreak();
    }

    @Override
    public TaskBlockBreak loadFromData(NBTTagCompound nbt) {
        TaskBlockBreak task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
