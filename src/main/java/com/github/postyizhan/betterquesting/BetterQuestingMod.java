package com.github.postyizhan.betterquesting;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.platform.fml.CommonBootstrap;
import com.github.postyizhan.betterquesting.platform.fml.TileSubmitStation;
import com.google.common.eventbus.Subscribe;
import net.fabricmc.api.ModInitializer;
import net.xiaoyu233.fml.ModResourceManager;
import net.xiaoyu233.fml.reload.event.MITEEvents;
import net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class BetterQuestingMod implements ModInitializer {
    public static final Logger LOGGER = LogManager.getLogger(BetterQuestingConstants.MOD_ID);

    @Override
    public void onInitialize() {
        MITEEvents.MITE_EVENT_BUS.register(this);
        ModResourceManager.addResourcePackDomain(BetterQuestingConstants.RESOURCE_DOMAIN);
        ModResourceManager.addResourcePackDomain("bq_standard");
        ModResourceManager.addResourcePackDomain("questbook");
        ModResourceManager.addResourcePackDomain("cb4bq");
        CommonBootstrap.initialize();
        LOGGER.info("BetterQuesting platform probe bootstrap initialized");
    }

    @Subscribe
    public void registerTileEntities(TileEntityRegisterEvent event) {
        event.register(TileSubmitStation.class, TileSubmitStation.ID);
    }
}
