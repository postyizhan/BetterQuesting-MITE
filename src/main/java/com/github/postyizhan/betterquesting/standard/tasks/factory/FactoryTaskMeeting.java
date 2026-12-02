package com.github.postyizhan.betterquesting.standard.tasks.factory;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import net.minecraft.NBTTagCompound;

public final class FactoryTaskMeeting implements IFactoryData<ITask, NBTTagCompound> {
    public static final FactoryTaskMeeting INSTANCE = new FactoryTaskMeeting();
    private static final ResourceKey ID = ResourceKey.parse("bq_standard:meeting");

    private FactoryTaskMeeting() {
    }

    @Override
    public ResourceKey getRegistryName() {
        return ID;
    }

    @Override
    public TaskMeeting createNew() {
        return new TaskMeeting();
    }

    @Override
    public TaskMeeting loadFromData(NBTTagCompound nbt) {
        TaskMeeting task = createNew();
        task.readFromNBT(nbt);
        return task;
    }
}
