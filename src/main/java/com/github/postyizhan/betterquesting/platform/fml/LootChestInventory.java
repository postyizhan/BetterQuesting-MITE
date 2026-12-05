package com.github.postyizhan.betterquesting.platform.fml;

import net.minecraft.EntityPlayer;
import net.minecraft.ISidedInventory;
import net.minecraft.InventoryBasic;
import net.minecraft.ItemStack;
import net.minecraft.Slot;

/** Read-only slot metadata for a vanilla chest window. */
public final class LootChestInventory extends InventoryBasic implements ISidedInventory {
    private static final int[] NO_AUTOMATION_SLOTS = {};
    private final TileLootChest chest;

    LootChestInventory(TileLootChest chest, LootChestService.Display display) {
        super(display.title(), true, Math.max(1, (display.stacks().size() + 8) / 9) * 9);
        this.chest = chest;
        for (int index = 0; index < display.stacks().size(); index++) {
            super.setInventorySlotContents(index, display.stacks().get(index).copy());
        }
    }

    /** Client counterpart. Slot packets populate this view through the normal container code. */
    public LootChestInventory(String title, boolean literalTitle, int size) {
        super(title, literalTitle, size);
        this.chest = null;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return chest == null || chest.canOpen(player);
    }

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return false;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return NO_AUTOMATION_SLOTS;
    }

    @Override
    public boolean canInsertItem(int index, ItemStack stack, int side) {
        return false;
    }

    @Override
    public boolean canExtractItem(int index, ItemStack stack, int side) {
        return false;
    }

    @Override
    public ItemStack decrStackSize(int index, int amount) {
        return null;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (chest == null) super.setInventorySlotContents(index, stack);
    }

    public Slot displaySlot(int index, Slot original) {
        return new Slot(this, index, original.xDisplayPosition, original.yDisplayPosition) {
            @Override
            public boolean canTakeStack(EntityPlayer player) {
                return false;
            }

            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }
        };
    }
}
