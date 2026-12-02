package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskBase;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskCheckbox;
import net.minecraft.NBTTagCompound;

public class TaskCheckbox extends TaskBase {

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        return nbt;
    }

    /**
     * No-op: a checkbox has no configuration; its only state is per-player completion, which is
     * persisted through {@link #writeProgressToNBT}.
     */
    @Override
    public void readFromNBT(NBTTagCompound nbt) {
    }

    @Override
    public ResourceKey getFactoryID() {
        return FactoryTaskCheckbox.INSTANCE.getRegistryName();
    }

    @Override
    public String getUnlocalisedName() {
        return "bq_standard.task.checkbox";
    }
}
