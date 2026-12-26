package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.google.common.eventbus.Subscribe;
import huix.glacier.api.entrypoint.IGameRegistry;
import huix.glacier.api.registry.MinecraftRegistry;
import moddedmite.rustedironcore.api.event.Handlers;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.xiaoyu233.fml.reload.event.MITEEvents;
import net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent;
import net.xiaoyu233.fml.reload.utils.IdUtil;

public final class BetterQuestingRegistry implements IGameRegistry {
    public static final MinecraftRegistry REGISTRY = new MinecraftRegistry(BetterQuestingConstants.MOD_ID).initAutoItemRegister();
    private static BlockSubmitStation submitStationBlock;
    private static BlockObservationStation observationStationBlock;

    static void registerTileEntities() {
        MITEEvents.MITE_EVENT_BUS.register(new BetterQuestingRegistry());
        Handlers.Crafting.register(event -> {
            if (submitStationBlock != null) {
                // Upstream BetterQuesting.java:113-117
                event.registerShapelessRecipe(new ItemStack(submitStationBlock), true,
                    Item.book, Block.glass, Block.chest);
            }
            if (submitStationBlock != null && observationStationBlock != null) {
                // Upstream BetterQuesting.java:123-126
                event.registerShapelessRecipe(new ItemStack(observationStationBlock), true,
                    submitStationBlock, Item.comparator);
            }
        });
    }

    public static BlockSubmitStation submitStationBlock() {
        return submitStationBlock;
    }

    public static BlockObservationStation observationStationBlock() {
        return observationStationBlock;
    }

    @Subscribe
    public void onTileEntityRegistry(TileEntityRegisterEvent event) {
        event.register(TileSubmitStation.class, "betterquesting:submit_station");
        event.register(TileObservationStation.class, BetterQuestingConstants.MOD_ID + ":" + TileObservationStation.ID);
    }

    @Override
    public void onGameRegistry() {
        submitStationBlock = new BlockSubmitStation(IdUtil.getNextBlockID());
        REGISTRY.registerBlock(submitStationBlock, "submit_station_side",
            BetterQuestingConstants.MOD_ID + "." + TileSubmitStation.ID);
        observationStationBlock = new BlockObservationStation(IdUtil.getNextBlockID());
        REGISTRY.registerBlock(observationStationBlock, "observation_station_side",
            BetterQuestingConstants.MOD_ID + "." + TileObservationStation.ID);
    }
}
