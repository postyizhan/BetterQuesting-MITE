package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskLocation implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskLocation INSTANCE = new FactoryTaskLocation();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:location");

    private FactoryTaskLocation() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskLocation createNew() {
        return new TaskLocation();
    }

    @Override
    public TaskLocation loadFromData(NBTTagCompound nbt) {
        TaskLocation task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
