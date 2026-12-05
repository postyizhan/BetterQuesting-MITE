package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import net.minecraft.BlockConstants;
import net.minecraft.BlockContainer;
import net.minecraft.CreativeTabs;
import net.minecraft.Entity;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumFace;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Material;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;

final class BlockObservationStation extends BlockContainer {
    private static final String TEXTURE = BetterQuestingConstants.RESOURCE_DOMAIN + ":" + TileObservationStation.ID;
    private Icon topIcon;

    BlockObservationStation(int id) {
        super(id, Material.wood, new BlockConstants());
        setHardness(1.0F);
        setCreativeTab(CreativeTabs.tabRedstone);
    }

    @Override
    public TileEntity createNewTileEntity(World world) {
        return new TileObservationStation();
    }

    @Override
    public boolean onBlockPlacedMITE(World world, int x, int y, int z, int metadata, Entity placer, boolean checkOnly) {
        boolean placed = super.onBlockPlacedMITE(world, x, y, z, metadata, placer, checkOnly);
        if (placed && !checkOnly && !world.isRemote && placer instanceof ServerPlayer player) {
            TileObservationStation station = findStation(world, x, y, z);
            if (station != null) station.recordPlacement(player);
        }
        return placed;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
                                    EnumFace side, float hitX, float hitY, float hitZ) {
        if (!world.isRemote && player instanceof ServerPlayer viewer) {
            TileObservationStation station = findStation(world, x, y, z);
            if (station == null) ObservationStationDisplay.sendStatus(viewer, ObservationStationScan.Status.TARGET_MISSING);
            else station.requestScan(viewer);
        }
        return true;
    }

    static TileObservationStation findStation(World world, int x, int y, int z) {
        if (!world.isWithinBlockBounds(x, y, z) || !world.blockExists(x, y, z)
            || !(world.getBlock(x, y, z) instanceof BlockObservationStation)) return null;
        TileEntity tile = world.getBlockTileEntity(x, y, z);
        return tile instanceof TileObservationStation station && !station.isInvalid() ? station : null;
    }

    @Override
    public void registerIcons(IconRegister icons) {
        blockIcon = icons.registerIcon(TEXTURE + "_side");
        topIcon = icons.registerIcon(TEXTURE + "_top");
    }

    @Override
    public Icon getIcon(int side, int metadata) {
        return side == 0 || side == 1 ? topIcon : blockIcon;
    }
}
