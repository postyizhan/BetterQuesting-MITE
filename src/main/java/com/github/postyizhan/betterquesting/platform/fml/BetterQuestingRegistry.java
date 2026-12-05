package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.google.common.eventbus.Subscribe;
import huix.glacier.api.entrypoint.IGameRegistry;
import huix.glacier.api.registry.MinecraftRegistry;
import net.xiaoyu233.fml.reload.event.MITEEvents;
import net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent;
import net.xiaoyu233.fml.reload.utils.IdUtil;

public final class BetterQuestingRegistry implements IGameRegistry {
    public static final MinecraftRegistry REGISTRY = new MinecraftRegistry(BetterQuestingConstants.MOD_ID).initAutoItemRegister();

    static void registerTileEntities() {
        MITEEvents.MITE_EVENT_BUS.register(new BetterQuestingRegistry());
    }

    @Subscribe
    public void onTileEntityRegistry(TileEntityRegisterEvent event) {
        event.register(TileLootChest.class, "betterquesting:loot_chest");
        event.register(TileSubmitStation.class, "betterquesting:submit_station");
        event.register(TileObservationStation.class, BetterQuestingConstants.MOD_ID + ":" + TileObservationStation.ID);
    }

    @Override
    public void onGameRegistry() {
        REGISTRY.registerBlock(new LootChestBlock(IdUtil.getNextBlockID()),
            "minecraft:planks_oak", "loot_chest");
        var station = new BlockSubmitStation(IdUtil.getNextBlockID());
        REGISTRY.registerBlock(station, "submit_station_side", BetterQuestingConstants.MOD_ID + "." + TileSubmitStation.ID);
        REGISTRY.registerBlock(new BlockObservationStation(IdUtil.getNextBlockID()),
            "observation_station_side", BetterQuestingConstants.MOD_ID + "." + TileObservationStation.ID);
    }
}
