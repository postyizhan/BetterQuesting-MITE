package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskInteractItem implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskInteractItem INSTANCE = new FactoryTaskInteractItem();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:interact_item");

    private FactoryTaskInteractItem() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskInteractItem createNew() {
        return new TaskInteractItem();
    }

    @Override
    public TaskInteractItem loadFromData(NBTTagCompound nbt) {
        TaskInteractItem task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
