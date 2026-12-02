package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskCrafting implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskCrafting INSTANCE = new FactoryTaskCrafting();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:crafting");

    private FactoryTaskCrafting() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskCrafting createNew() {
        return new TaskCrafting();
    }

    @Override
    public TaskCrafting loadFromData(NBTTagCompound nbt) {
        TaskCrafting task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
