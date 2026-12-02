package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskCheckbox implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskCheckbox INSTANCE = new FactoryTaskCheckbox();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:checkbox");

    private FactoryTaskCheckbox() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskCheckbox createNew() {
        return new TaskCheckbox();
    }

    @Override
    public TaskCheckbox loadFromData(NBTTagCompound nbt) {
        TaskCheckbox task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
