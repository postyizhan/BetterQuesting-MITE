package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_COUNT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_INPUT;
import static com.github.postyizhan.betterquesting.questing.station.SubmitStationState.SLOT_OUTPUT;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.station.SubmitStationState;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TileSubmitStationTest {
    private static final UUID OWNER = UUID.fromString("e47f2b33-f383-4466-b067-fba63da2fe16");
    private static final UUID QUEST = UUID.fromString("2ac3423c-19df-4875-890c-5953cbe9ef5f");
    private static final int TASK = 3;

    @BeforeAll
    static void loadVanillaRegistry() throws ClassNotFoundException {
        // Vanilla starts with Block, which initializes Item and the block-item table together.
        Class.forName("net.minecraft.Block");
    }

    @Test
    void reloadRestoresBothLiveStacksAndStationBinding() {
        TileSubmitStation station = load(binding());
        ItemStack input = new ItemStack(Item.diamond, 8);
        NBTTagCompound tags = new NBTTagCompound();
        tags.setString("station_test", "input");
        input.setTagCompound(tags);
        station.setInventorySlotContents(SLOT_INPUT, input);
        station.setInventorySlotContents(SLOT_OUTPUT, new ItemStack(Item.stick, 4));
        assertEquals(2, station.decrStackSize(SLOT_INPUT, 2).stackSize);
        // Vanilla can mutate a live slot stack without replacing the stack object.
        station.getStackInSlot(SLOT_OUTPUT).stackSize = 3;

        NBTTagCompound saved = save(station);
        tags.setString("station_test", "changed after save");
        TileSubmitStation loaded = load(saved);
        assertEquals(SLOT_COUNT, loaded.getSizeInventory());
        assertSame(Item.diamond, loaded.getStackInSlot(SLOT_INPUT).getItem());
        assertEquals(6, loaded.getStackInSlot(SLOT_INPUT).stackSize);
        assertEquals("input", loaded.getStackInSlot(SLOT_INPUT).getTagCompound().getString("station_test"));
        assertSame(Item.stick, loaded.getStackInSlot(SLOT_OUTPUT).getItem());
        assertEquals(3, loaded.getStackInSlot(SLOT_OUTPUT).stackSize);
        SubmitStationState restored = readState(save(loaded));
        assertEquals(OWNER, restored.owner());
        assertEquals(QUEST, restored.questId());
        assertEquals(TASK, restored.taskId());
    }

    @Test
    void aFullyRemovedStackDoesNotReappearOnReload() {
        TileSubmitStation original = load(binding());
        original.setInventorySlotContents(SLOT_OUTPUT, new ItemStack(Item.stick, 3));
        TileSubmitStation station = load(save(original));
        assertEquals(3, station.decrStackSize(SLOT_OUTPUT, 3).stackSize);
        assertNull(load(save(station)).getStackInSlot(SLOT_OUTPUT));
    }

    @Test
    void unrecognizedSavedStackRemainsInTheSave() {
        NBTTagCompound nbt = binding();
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("id", "legacy:unknown_item");
        unknown.setByte("Count", (byte) 4);
        nbt.setTag("output", unknown);
        TileSubmitStation station = load(nbt);
        assertNull(station.getStackInSlot(SLOT_OUTPUT));
        assertEquals(unknown, save(station).getCompoundTag("output"));
    }

    @Test
    void pumpSubmitsOnlyOnScheduledNonEditTicksAndMarksTheOriginalOwnerDirty() {
        Fixture fixture = new Fixture(4);
        fixture.station.setInventorySlotContents(SLOT_INPUT, new ItemStack(Item.diamond, 2));
        fixture.tick(9, false);
        fixture.tick(10, true);
        assertEquals(2, fixture.station.getStackInSlot(SLOT_INPUT).stackSize);
        assertArrayEquals(new int[] {0}, fixture.task.getUsersProgress(OWNER));
        assertTrue(fixture.dirty.isEmpty());

        fixture.tick(20, false);
        assertNull(fixture.station.getStackInSlot(SLOT_INPUT));
        assertTrue(fixture.station.isSetup());
        assertArrayEquals(new int[] {2}, fixture.task.getUsersProgress(OWNER));
        assertEquals(List.of(OWNER), fixture.dirty);
    }

    @Test
    void completedSubmissionLeavesTheExactRemainderAndClearsBindingOnReload() {
        Fixture fixture = new Fixture(3);
        ItemTypeSpec second = new ItemTypeSpec();
        second.itemId = "mite:" + Item.diamond.itemID;
        second.amount = 2;
        fixture.task.requiredItems.add(second);
        fixture.station.setInventorySlotContents(SLOT_INPUT, new ItemStack(Item.diamond, 7));

        fixture.tick(10, false);
        assertTrue(fixture.task.isComplete(OWNER));
        assertArrayEquals(new int[] {3, 2}, fixture.task.getUsersProgress(OWNER));
        assertEquals(List.of(OWNER), fixture.dirty);
        TileSubmitStation loaded = load(save(fixture.station));
        assertFalse(loaded.isSetup());
        assertEquals(2, loaded.getStackInSlot(SLOT_INPUT).stackSize);
    }

    @Test
    void rejectedStackWaitsForAnEmptyOutputThenMovesWithoutChangingProgress() {
        Fixture fixture = new Fixture(4);
        ItemStack rejected = new ItemStack(Item.stick, 3);
        fixture.station.setInventorySlotContents(SLOT_INPUT, rejected);
        fixture.station.setInventorySlotContents(SLOT_OUTPUT, new ItemStack(Item.diamond, 1));

        fixture.tick(10, false);
        assertSame(rejected, fixture.station.getStackInSlot(SLOT_INPUT));
        assertSame(Item.diamond, fixture.station.getStackInSlot(SLOT_OUTPUT).getItem());

        fixture.station.decrStackSize(SLOT_OUTPUT, 1);
        fixture.tick(20, false);
        assertNull(fixture.station.getStackInSlot(SLOT_INPUT));
        assertSame(rejected, fixture.station.getStackInSlot(SLOT_OUTPUT));
        assertEquals(3, fixture.station.getStackInSlot(SLOT_OUTPUT).stackSize);
        assertArrayEquals(new int[] {0}, fixture.task.getUsersProgress(OWNER));
        assertTrue(fixture.dirty.isEmpty());
        assertTrue(fixture.station.isSetup());
    }

    @Test
    void sidedInventoryExposesBothSlotsAndOnlyAllowsExtractionFromOutput() {
        TileSubmitStation station = new TileSubmitStation();
        ItemStack stack = new ItemStack(Item.stick);
        for (int side = 0; side < 6; side++) {
            assertArrayEquals(new int[] {SLOT_INPUT, SLOT_OUTPUT}, station.getAccessibleSlotsFromSide(side));
            assertFalse(station.canInsertItem(SLOT_INPUT, stack, side));
            assertFalse(station.canInsertItem(SLOT_OUTPUT, stack, side));
            assertFalse(station.canExtractItem(SLOT_INPUT, stack, side));
            assertTrue(station.canExtractItem(SLOT_OUTPUT, stack, side));
        }
    }

    private static NBTTagCompound binding() {
        SubmitStationState state = new SubmitStationState();
        state.setup(OWNER, QUEST, TASK);
        return state.writeToNBT(new NBTTagCompound());
    }

    private static TileSubmitStation load(NBTTagCompound nbt) {
        TileSubmitStation station = new TileSubmitStation();
        station.readFromNBT(nbt);
        return station;
    }

    private static NBTTagCompound save(TileSubmitStation station) {
        // Fish installs the TileEntity type mapping at runtime. Exercise the same payload writer here.
        NBTTagCompound nbt = new NBTTagCompound();
        station.writeContents(nbt);
        return nbt;
    }

    private static SubmitStationState readState(NBTTagCompound nbt) {
        SubmitStationState state = new SubmitStationState();
        state.readFromNBT(nbt);
        return state;
    }

    private static final class Fixture {
        final TileSubmitStation station = load(binding());
        final QuestDatabase quests = new QuestDatabase();
        final TaskRetrieval task = new TaskRetrieval();
        final List<UUID> dirty = new ArrayList<>();
        final QuestEventBridge bridge = new QuestEventBridge(quests, null, dirty::add, ignored -> {}, () -> 42);

        Fixture(int requiredAmount) {
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.itemId = Integer.toString(Item.diamond.itemID);
            spec.amount = requiredAmount;
            task.consume = true;
            task.requiredItems.add(spec);
            quests.createNew(QUEST).getTasks().add(TASK, task);
        }

        void tick(long time, boolean editMode) {
            station.tick(time, (int) time, editMode, bridge);
        }
    }
}
