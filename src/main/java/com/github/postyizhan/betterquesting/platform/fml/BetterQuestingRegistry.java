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
    private static BlockDLB dlbBlock;
    private static BlockDSB dsbBlock;
    private static BlockHSB hsbBlock;
    private static BlockREB rebBlock;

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
            // Intentional deviation from upstream lokko12/CB4BQ/CommonProxy.java:19-28:
            // All 4 CB4BQ blocks (DLB, DSB, HSB, REB) are creative/admin-only with no survival
            // crafting recipes so non-OP players cannot craft and redstone-pulse admin blocks
            // or trigger REB to reset nearby players' quest progress.
        });
    }

    public static BlockSubmitStation submitStationBlock() {
        return submitStationBlock;
    }

    public static BlockObservationStation observationStationBlock() {
        return observationStationBlock;
    }

    public static BlockDLB dlbBlock() {
        return dlbBlock;
    }

    public static BlockDSB dsbBlock() {
        return dsbBlock;
    }

    public static BlockHSB hsbBlock() {
        return hsbBlock;
    }

    public static BlockREB rebBlock() {
        return rebBlock;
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
        dlbBlock = new BlockDLB(IdUtil.getNextBlockID());
        REGISTRY.registerBlock(dlbBlock, "command_block", "CB4BQ.DLB");
        dsbBlock = new BlockDSB(IdUtil.getNextBlockID());
        REGISTRY.registerBlock(dsbBlock, "command_block", "CB4BQ.DSB");
        hsbBlock = new BlockHSB(IdUtil.getNextBlockID());
        REGISTRY.registerBlock(hsbBlock, "command_block", "CB4BQ.HSB");
        rebBlock = new BlockREB(IdUtil.getNextBlockID());
        REGISTRY.registerBlock(rebBlock, "command_block", "CB4BQ.REB");
    }
}
