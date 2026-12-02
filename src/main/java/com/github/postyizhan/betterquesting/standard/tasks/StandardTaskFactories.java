package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskInteractEntity;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskInteractItem;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskXP;
import net.minecraft.NBTTagCompound;

/**
 * Registers the standard task factories.
 *
 * <p>Idempotent by design: {@code TaskRegistry.register} throws on a duplicate key, so each factory
 * is only registered when its ID is still absent. This makes repeated calls (for example a test
 * calling {@link #register} after bootstrap already did) safe instead of fatal.
 *
 * <p>Common-side only: nothing here may reference client classes, as this runs during
 * {@code CommonBootstrap} on both physical sides.
 */
public final class StandardTaskFactories {
    private StandardTaskFactories() {
    }

    public static synchronized void register() {
        registerIfAbsent(FactoryTaskCheckbox.INSTANCE);
        registerIfAbsent(FactoryTaskLocation.INSTANCE);
        registerIfAbsent(FactoryTaskMeeting.INSTANCE);
        registerIfAbsent(FactoryTaskHunt.INSTANCE);
        registerIfAbsent(FactoryTaskBlockBreak.INSTANCE);
        registerIfAbsent(FactoryTaskInteractItem.INSTANCE);
        registerIfAbsent(FactoryTaskInteractEntity.INSTANCE);
        registerIfAbsent(FactoryTaskRetrieval.INSTANCE);
        registerIfAbsent(FactoryTaskOptionalRetrieval.INSTANCE);
        registerIfAbsent(FactoryTaskScoreboard.INSTANCE);
        registerIfAbsent(FactoryTaskXP.INSTANCE);
        registerIfAbsent(FactoryTaskCrafting.INSTANCE);
    }

    private static void registerIfAbsent(IFactoryData<ITask, NBTTagCompound> factory) {
        if (TaskRegistry.INSTANCE.getFactory(factory.getRegistryName()) == null) {
            TaskRegistry.INSTANCE.register(factory);
        }
    }
}
