package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import net.minecraft.BlockConstants;
import net.minecraft.BlockContainer;
import net.minecraft.CreativeTabs;
import net.minecraft.Entity;
import net.minecraft.EntityItem;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumFace;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;

final class BlockSubmitStation extends BlockContainer {
    private static final String TEXTURE = BetterQuestingConstants.RESOURCE_DOMAIN + ":" + TileSubmitStation.ID;
    private Icon topIcon;

    BlockSubmitStation(int id) {
        super(id, Material.wood, new BlockConstants());
        setHardness(1.0F);
        setCreativeTab(CreativeTabs.tabRedstone);
    }

    @Override
    public TileEntity createNewTileEntity(World world) {
        return new TileSubmitStation();
    }

    @Override
    public boolean onBlockPlacedMITE(World world, int x, int y, int z, int metadata, Entity placer, boolean checkOnly) {
        boolean placed = super.onBlockPlacedMITE(world, x, y, z, metadata, placer, checkOnly);
        if (placed && !checkOnly && !world.isRemote && placer instanceof ServerPlayer player
            && world.getBlockTileEntity(x, y, z) instanceof TileSubmitStation station) {
            MutationServerWiring.currentProductionSession(player.mcServer, player.playerNetServerHandler)
                .map(session -> session.playerIdentity())
                .or(() -> ServerIdentityContext.current(player.mcServer)
                    .flatMap(identities -> new MitePlayerIdentityAdapter(identities).resolve(player).identity()))
                .ifPresent(identity -> station.recordPlacement(identity.id()));
        }
        return placed;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
                                    EnumFace side, float hitX, float hitY, float hitZ) {
        if (!world.isRemote && player instanceof ServerPlayer serverPlayer
            && world.getBlockTileEntity(x, y, z) instanceof TileSubmitStation station
            && station.isUseableByPlayer(serverPlayer)) {
            SubmitStationWindow.open(serverPlayer, station);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, int blockId, int metadata) {
        if (!world.isRemote && world.getBlockTileEntity(x, y, z) instanceof TileSubmitStation station) {
            for (int i = 0; i < station.getSizeInventory(); i++) {
                ItemStack stack = station.getStackInSlotOnClosing(i);
                if (stack != null) {
                    world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, stack));
                }
            }
        }
        super.breakBlock(world, x, y, z, blockId, metadata);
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
