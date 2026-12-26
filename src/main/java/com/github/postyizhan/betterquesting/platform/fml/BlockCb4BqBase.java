package com.github.postyizhan.betterquesting.platform.fml;

import java.util.Objects;
import java.util.Random;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.BlockConstants;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumFace;
import net.minecraft.IconRegister;
import net.minecraft.Material;
import net.minecraft.ServerPlayer;
import net.minecraft.World;

/**
 * Shared base for the 4 CB4BQ redstone blocks.
 *
 * <p>Extends {@link Block} directly (not {@code BlockCommandBlock}) with explicit rising-edge
 * redstone metadata tracking and server-authoritative permission checks delegated to
 * {@link Cb4BqActions}.</p>
 */
abstract class BlockCb4BqBase extends Block {
    static final int POWERED_BIT = 1;
    private final Cb4BqActions.Action action;

    BlockCb4BqBase(int id, Cb4BqActions.Action action) {
        super(id, Material.iron, new BlockConstants());
        this.action = Objects.requireNonNull(action, "action");
        setBlockUnbreakable();
        setResistance(6000000.0F);
        setCreativeTab(CreativeTabQuesting.tab());
    }

    Cb4BqActions.Action action() {
        return action;
    }

    static int nextRedstoneMetadata(int currentMeta, boolean powered) {
        return powered ? (currentMeta | POWERED_BIT) : (currentMeta & ~POWERED_BIT);
    }

    static boolean isRisingEdge(int currentMeta, boolean powered) {
        return (currentMeta & POWERED_BIT) == 0 && powered;
    }

    @Override
    public int dropBlockAsEntityItem(BlockBreakInfo info) {
        return 0;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!world.isRemote) {
            int currentMeta = world.getBlockMetadata(x, y, z);
            boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
            int nextMeta = nextRedstoneMetadata(currentMeta, powered);
            if (nextMeta != currentMeta) {
                world.setBlockMetadataWithNotify(x, y, z, nextMeta, 4);
            }
        }
    }

    @Override
    public void registerIcons(IconRegister icons) {
        blockIcon = icons.registerIcon("command_block");
    }

    @Override
    public int tickRate(World world) {
        return 1;
    }

    @Override
    public boolean onNeighborBlockChange(World world, int x, int y, int z, int neighborId) {
        if (world.isRemote) {
            return false;
        }
        int currentMeta = world.getBlockMetadata(x, y, z);
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
        boolean rising = isRisingEdge(currentMeta, powered);
        int nextMeta = nextRedstoneMetadata(currentMeta, powered);
        if (nextMeta != currentMeta) {
            world.setBlockMetadataWithNotify(x, y, z, nextMeta, 4);
        }
        if (rising) {
            world.scheduleBlockUpdate(x, y, z, this.blockID, this.tickRate(world));
            return true;
        }
        return nextMeta != currentMeta;
    }

    @Override
    public boolean updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote) {
            return false;
        }
        if ((world.getBlockMetadata(x, y, z) & POWERED_BIT) != 0) {
            Cb4BqActions.onRedstoneTrigger(this.action, world, x, y, z);
            return true;
        }
        return false;
    }

    @Override
    public boolean onBlockActivated(
        World world,
        int x,
        int y,
        int z,
        EntityPlayer player,
        EnumFace side,
        float hitX,
        float hitY,
        float hitZ
    ) {
        if (!world.isRemote && player instanceof ServerPlayer serverPlayer) {
            Cb4BqActions.onPlayerActivate(this.action, world, x, y, z, serverPlayer);
        }
        return true;
    }
}
