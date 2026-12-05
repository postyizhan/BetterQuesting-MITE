package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import net.minecraft.Block;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.Slot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LootChestInventoryTest {
    @BeforeAll
    static void initializeGameItems() {
        assertNotNull(Block.stone);
    }

    @Test
    void displaySlotRejectsPickupAndPlacement() {
        LootChestInventory inventory = new LootChestInventory("Loot", true, 9);
        ItemStack preview = new ItemStack(260, 2, 0);
        inventory.setInventorySlotContents(0, preview);
        Slot slot = inventory.displaySlot(0, new Slot(inventory, 0, 8, 18));

        assertEquals(preview, slot.getStack());
        assertFalse(slot.canTakeStack(null));
        assertFalse(slot.isItemValid(preview));
        assertNull(inventory.decrStackSize(0, 1));
        assertEquals(2, slot.getStack().stackSize);
    }

    @Test
    void serverViewRejectsWritesAndAutomation() {
        LootChestInventory inventory = new LootChestInventory(new TileLootChest(),
            new LootChestService.Display("Loot", List.of(new ItemStack(260, 2, 0))));
        inventory.setInventorySlotContents(0, null);
        assertEquals(2, inventory.getStackInSlot(0).stackSize);
        assertNull(inventory.getStackInSlotOnClosing(0));
        for (int side = 0; side < 6; side++) {
            assertArrayEquals(new int[0], inventory.getAccessibleSlotsFromSide(side));
            assertFalse(inventory.canInsertItem(0, inventory.getStackInSlot(0), side));
            assertFalse(inventory.canExtractItem(0, inventory.getStackInSlot(0), side));
        }
    }

    @Test
    void tileLoadsItsSavedIdButDoesNotMintOneForCorruptNbt() {
        TileLootChest tile = new TileLootChest();
        NBTTagCompound nbt = new NBTTagCompound();
        UUID id = UUID.randomUUID();
        nbt.setString("lootChestId", id.toString());
        tile.readFromNBT(nbt);
        assertEquals(id, tile.id());
        assertNull(tile.getDescriptionPacket());

        nbt.setString("lootChestId", "not-a-uuid");
        tile.readFromNBT(nbt);
        assertNull(tile.id());
    }
}
