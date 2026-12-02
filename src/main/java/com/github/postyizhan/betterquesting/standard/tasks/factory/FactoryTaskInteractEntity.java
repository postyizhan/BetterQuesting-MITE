package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractEntity;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskInteractEntity implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskInteractEntity INSTANCE = new FactoryTaskInteractEntity();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:interact_entity");

    private FactoryTaskInteractEntity() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskInteractEntity createNew() {
        return new TaskInteractEntity();
    }

    @Override
    public TaskInteractEntity loadFromData(NBTTagCompound nbt) {
        TaskInteractEntity task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
