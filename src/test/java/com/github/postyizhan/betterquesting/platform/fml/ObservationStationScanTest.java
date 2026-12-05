package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.platform.fml.ObservationStationScan.MAX_SLOTS_PER_INVENTORY;
import static com.github.postyizhan.betterquesting.platform.fml.ObservationStationScan.Status.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.IInventory;
import net.minecraft.InventoryBasic;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ObservationStationScanTest {
    private static final Position DOWN = new Position(0, 63, 0);
    private static final Position UP = new Position(0, 65, 0);
    private static final Position NORTH = new Position(0, 64, -1);
    private static final Position SOUTH = new Position(0, 64, 1);
    private static final Position WEST = new Position(-1, 64, 0);
    private static final Position EAST = new Position(1, 64, 0);

    @BeforeAll
    static void loadVanillaRegistry() throws ClassNotFoundException {
        Class.forName("net.minecraft.Block");
    }

    @Test
    void waitsForPumpCadenceAndChecksOwnerAndEditModeBeforeReadingWorld() {
        var scan = new ObservationStationScan(0, 64, 0);
        var budget = new ObservationStationScan.TickBudget();
        var blocks = new Neighborhood();
        assertNull(scan.advance(14, 19, true, false, budget, blocks));
        assertEquals(FORBIDDEN, scan.advance(15, 20, false, false, budget, blocks).status());
        assertEquals(EDIT_MODE, scan.advance(15, 20, true, true, budget, blocks).status());
        assertEquals(0, blocks.targetReads);
        assertEquals(NO_CONTAINERS, scan.advance(15, 20, true, false, budget, blocks).status());
    }

    @Test
    void sharedTickBudgetDefersSecondStationWithoutReadingItsTarget() {
        var budget = new ObservationStationScan.TickBudget();
        var first = new ObservationStationScan(0, 64, 0);
        var second = new ObservationStationScan(0, 64, 0);
        var firstBlocks = new Neighborhood();
        var secondBlocks = new Neighborhood();
        assertNotNull(first.advance(98, 200, true, false, budget, firstBlocks));
        assertEquals(6, firstBlocks.inventoryReads.size());
        assertNull(second.advance(98, 200, true, false, budget, secondBlocks));
        assertEquals(0, secondBlocks.targetReads);
        assertTrue(secondBlocks.inventoryReads.isEmpty());
        assertNotNull(second.advance(99, 201, true, false, budget, secondBlocks));
        assertEquals(6, secondBlocks.inventoryReads.size());
    }

    @Test
    void missingStationDoesNotLookUpAdjacentBlocks() {
        var blocks = new Neighborhood();
        blocks.targetExists = false;
        blocks.inventories.put(WEST, containing(new ItemStack(Item.diamond, 3)));

        var result = scan(blocks);

        assertEquals(TARGET_MISSING, result.status());
        assertTrue(result.stacks().isEmpty());
        assertTrue(blocks.boundsChecks.isEmpty());
        assertTrue(blocks.inventoryReads.isEmpty());
    }

    @Test
    void scansOnlySixFacesAndKeepsPositiveStacksWithoutChangingSlots() {
        var blocks = new Neighborhood();
        var emptyStack = new ItemStack(Item.stick, 1);
        emptyStack.stackSize = 0;
        blocks.inventories.put(DOWN, containing(new ItemStack(Item.diamond, 2), emptyStack));
        blocks.inventories.put(EAST, containing(new ItemStack(Item.diamond, 5)));
        blocks.inventories.put(new Position(1, 65, 0), containing(new ItemStack(Item.stick, 7)));

        var result = scan(blocks);

        assertEquals(List.of(DOWN, UP, NORTH, SOUTH, WEST, EAST), blocks.inventoryReads);
        assertEquals(CONTENTS, result.status());
        assertTrue(result.canDispatchItems());
        assertEquals(List.of(2, 5), result.stacks().stream().map(stack -> stack.stackSize).toList());
        assertEquals(2, blocks.inventories.get(DOWN).getStackInSlot(0).stackSize);
        assertEquals(5, blocks.inventories.get(EAST).getStackInSlot(0).stackSize);
    }

    @Test
    void emptyInventoryAndNoAdjacentInventoryHaveExplicitResults() {
        var blocks = new Neighborhood();
        assertEquals(NO_CONTAINERS, scan(blocks).status());
        blocks.inventories.put(SOUTH, containing((ItemStack) null));
        var result = scan(blocks);
        assertEquals(EMPTY, result.status());
        assertTrue(result.stacks().isEmpty());
        assertFalse(result.canDispatchItems());
    }

    @Test
    void skipsOutsideWorldAndUnloadedFacesBeforeInventoryLookup() {
        var blocks = new Neighborhood();
        var belowWorld = new Position(0, -1, 0);
        var unloaded = new Position(1, 0, 0);
        blocks.unloaded = Set.of(unloaded);
        blocks.inventories.put(belowWorld, containing(new ItemStack(Item.stick, 1)));
        blocks.inventories.put(unloaded, containing(new ItemStack(Item.stick, 2)));
        var scan = new ObservationStationScan(0, 0, 0);

        var result = scan.advance(5, 20, true, false, new ObservationStationScan.TickBudget(), blocks);

        assertEquals(INCOMPLETE, result.status());
        assertEquals(1, result.outOfBounds());
        assertEquals(1, result.unloaded());
        assertEquals(4, blocks.inventoryReads.size());
        assertFalse(blocks.loadedChecks.contains(belowWorld));
        assertFalse(blocks.inventoryReads.contains(unloaded));
        assertTrue(result.stacks().isEmpty());
        assertFalse(result.canDispatchItems());
    }

    @Test
    void includesLastAllowedSlotAndSkipsOversizedInventoryWithoutReadingAnyOfItsSlots() {
        var blocks = new Neighborhood();
        var allowed = new CountingInventory(MAX_SLOTS_PER_INVENTORY);
        allowed.setInventorySlotContents(MAX_SLOTS_PER_INVENTORY - 1, new ItemStack(Item.diamond, 4));
        var oversized = new CountingInventory(MAX_SLOTS_PER_INVENTORY + 1);
        blocks.inventories.put(EAST, allowed);
        blocks.inventories.put(NORTH, oversized);

        var result = scan(blocks);

        assertEquals(MAX_SLOTS_PER_INVENTORY, allowed.slotReads);
        assertEquals(0, oversized.slotReads);
        assertEquals(1, result.slotLimit());
        assertEquals(4, result.stacks().get(0).stackSize);
        assertFalse(result.canDispatchItems());
    }

    private static ObservationStationScan.Result scan(Neighborhood blocks) {
        return new ObservationStationScan(0, 64, 0).advance(5, 20, true, false,
            new ObservationStationScan.TickBudget(), blocks);
    }

    private static InventoryBasic containing(ItemStack... stacks) {
        var inventory = new InventoryBasic("Observation test", true, stacks.length);
        for (int slot = 0; slot < stacks.length; slot++) inventory.setInventorySlotContents(slot, stacks[slot]);
        return inventory;
    }

    private record Position(int x, int y, int z) {}

    private static final class Neighborhood implements ObservationStationScan.Neighborhood {
        boolean targetExists = true;
        int targetReads;
        Set<Position> unloaded = Set.of();
        final Map<Position, IInventory> inventories = new HashMap<>();
        final List<Position> boundsChecks = new ArrayList<>();
        final List<Position> loadedChecks = new ArrayList<>();
        final List<Position> inventoryReads = new ArrayList<>();

        @Override
        public boolean targetExists(int x, int y, int z) {
            targetReads++;
            return targetExists;
        }

        @Override
        public boolean inBounds(int x, int y, int z) {
            boundsChecks.add(new Position(x, y, z));
            return y >= 0 && y < 256;
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            var position = new Position(x, y, z);
            loadedChecks.add(position);
            return !unloaded.contains(position);
        }

        @Override
        public IInventory accessibleInventoryAt(int x, int y, int z) {
            var position = new Position(x, y, z);
            inventoryReads.add(position);
            return inventories.get(position);
        }
    }

    private static final class CountingInventory extends InventoryBasic {
        int slotReads;

        CountingInventory(int size) {
            super("Observation test", true, size);
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            slotReads++;
            return super.getStackInSlot(slot);
        }
    }
}
