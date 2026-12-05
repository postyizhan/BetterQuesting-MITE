package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import net.minecraft.BlockBreakInfo;
import net.minecraft.BlockConstants;
import net.minecraft.BlockContainer;
import net.minecraft.CreativeTabs;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumFace;
import net.minecraft.Material;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;

final class LootChestBlock extends BlockContainer {
    LootChestBlock(int id) {
        super(id, Material.wood, new BlockConstants());
        setHardness(2.5F);
        setCreativeTab(CreativeTabs.tabDecorations);
    }

    @Override
    public TileEntity createNewTileEntity(World world) {
        TileLootChest chest = new TileLootChest();
        if (!world.isRemote) chest.initializeId();
        return chest;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
        EnumFace face, float hitX, float hitY, float hitZ) {
        if (world.isRemote) return true;
        if (!(player instanceof ServerPlayer serverPlayer)
            || !(world.getBlockTileEntity(x, y, z) instanceof TileLootChest chest)
            || !chest.canOpen(player)) {
            return false;
        }
        LootChestService.Display display = LootChestService.EMPTY;
        LootChestService service = CommonBootstrap.lootChests(serverPlayer.mcServer);
        var identities = ServerIdentityContext.current(serverPlayer.mcServer).orElse(null);
        var identity = identities == null ? null
            : new MitePlayerIdentityAdapter(identities).resolve(serverPlayer).identity().orElse(null);
        if (chest.id() != null && service != null && identity != null) {
            display = service.open(chest.id(), identity.id(), world.rand,
                serverPlayer.inventory::addItemStackToInventoryOrDropIt);
        } else {
            BetterQuestingMod.LOGGER.warn(
                "Loot Chest at {}, {}, {} opened empty because its ID, world storage or player identity is unavailable",
                x, y, z);
        }
        serverPlayer.displayGUIChest(x, y, z, new LootChestInventory(chest, display));
        return true;
    }

    /** Breaking a placed chest consumes that instance. A chest item could create a fresh roll. */
    @Override
    public int dropBlockAsEntityItem(BlockBreakInfo info) {
        return 0;
    }
}
