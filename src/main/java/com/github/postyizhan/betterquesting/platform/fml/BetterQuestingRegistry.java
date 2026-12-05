package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import huix.glacier.api.entrypoint.IGameRegistry;
import huix.glacier.api.registry.MinecraftRegistry;
import net.xiaoyu233.fml.reload.utils.IdUtil;

public final class BetterQuestingRegistry implements IGameRegistry {
    public static final MinecraftRegistry REGISTRY = new MinecraftRegistry(BetterQuestingConstants.MOD_ID).initAutoItemRegister();

    @Override
    public void onGameRegistry() {
        var station = new BlockSubmitStation(IdUtil.getNextBlockID());
        REGISTRY.registerBlock(station, "submit_station_side", BetterQuestingConstants.MOD_ID + "." + TileSubmitStation.ID);
    }
}
