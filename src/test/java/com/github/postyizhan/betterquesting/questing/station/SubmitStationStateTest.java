package com.github.postyizhan.betterquesting.questing.station;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid;

import net.minecraft.NBTTagCompound;

class SubmitStationStateTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID QUEST = UUID.randomUUID();
    private static final int TASK = 3;

    private static NBTTagCompound compoundWith(String key, String value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(key, value);
        return tag;
    }

    private static SubmitStationState boundState() {
        SubmitStationState state = new SubmitStationState();
        assertTrue(state.setup(OWNER, QUEST, TASK));
        return state;
    }

    @Nested
    class Storage {

        @Test
        void freshStateIsUnboundAndEmpty() {
            SubmitStationState state = new SubmitStationState();
            assertFalse(state.isSetup());
            assertNull(state.owner());
            assertNull(state.questId());
            assertEquals(-1, state.taskId());
            assertNull(state.inputTag());
            assertNull(state.outputTag());
        }

        @Test
        void setupStoresAllValues() {
            SubmitStationState state = new SubmitStationState();
            assertTrue(state.setup(OWNER, QUEST, TASK));
            assertTrue(state.isSetup());
            assertEquals(OWNER, state.owner());
            assertEquals(QUEST, state.questId());
            assertEquals(TASK, state.taskId());
        }

        @Test
        void setupWithNullOwnerFailsAndResets() {
            SubmitStationState state = boundState();
            assertFalse(state.setup(null, QUEST, TASK));
            assertFalse(state.isSetup());
            assertNull(state.owner());
            assertNull(state.questId());
            assertEquals(-1, state.taskId());
        }

        @Test
        void setupWithNullQuestFailsAndResets() {
            SubmitStationState state = boundState();
            assertFalse(state.setup(OWNER, null, TASK));
            assertFalse(state.isSetup());
            assertNull(state.owner());
            assertNull(state.questId());
            assertEquals(-1, state.taskId());
        }

        @Test
        void setupWithNegativeTaskFailsAndResets() {
            SubmitStationState state = boundState();
            assertFalse(state.setup(OWNER, QUEST, -1));
            assertFalse(state.isSetup());
            assertNull(state.owner());
            assertNull(state.questId());
            assertEquals(-1, state.taskId());
        }

        @Test
        void resetClearsMetadataButKeepsSlots() {
            SubmitStationState state = boundState();
            state.setInput(compoundWith("id", "minecraft:apple"));
            state.reset();
            assertFalse(state.isSetup());
            assertNull(state.owner());
            assertNull(state.questId());
            assertEquals(-1, state.taskId());
            // Upstream quirk: reset() does not touch the item slots.
            assertNotNull(state.inputTag());
            assertEquals("minecraft:apple", state.inputTag().getString("id"));
        }
    }

    @Nested
    class Access {

        @Test
        void isValidSlotBoundaries() {
            assertFalse(SubmitStationState.isValidSlot(-1));
            assertTrue(SubmitStationState.isValidSlot(0));
            assertTrue(SubmitStationState.isValidSlot(1));
            assertFalse(SubmitStationState.isValidSlot(2));
        }

        @Test
        void inventoryStackLimitZeroWhenNotSetupEvenWithTasks() {
            SubmitStationState state = new SubmitStationState();
            assertEquals(0, state.inventoryStackLimit(true, true));
            assertEquals(0, state.inventoryStackLimit(false, true));
            assertEquals(0, state.inventoryStackLimit(true, false));
            assertEquals(0, state.inventoryStackLimit(false, false));
        }

        @Test
        void inventoryStackLimitWhenSetup() {
            SubmitStationState state = boundState();
            assertEquals(1, state.inventoryStackLimit(true, true));
            assertEquals(64, state.inventoryStackLimit(false, true));
            assertEquals(1, state.inventoryStackLimit(true, false));
            assertEquals(0, state.inventoryStackLimit(false, false));
        }

        @Test
        void isItemValidForSlotRejectsNonInputSlot() {
            SubmitStationState state = new SubmitStationState();
            assertFalse(state.isItemValidForSlot(SubmitStationState.SLOT_OUTPUT, true, false, false, true));
            assertFalse(state.isItemValidForSlot(-1, true, false, false, true));
            assertFalse(state.isItemValidForSlot(5, true, false, false, true));
        }

        @Test
        void isItemValidForSlotEachGateCanVeto() {
            SubmitStationState state = new SubmitStationState();
            assertFalse(state.isItemValidForSlot(0, false, false, false, true));  // no item task
            assertFalse(state.isItemValidForSlot(0, true, true, false, true));    // input occupied
            assertFalse(state.isItemValidForSlot(0, true, false, true, true));    // task complete
            assertFalse(state.isItemValidForSlot(0, true, false, false, false)); // task rejects
        }

        @Test
        void isItemValidForSlotAcceptsWhenAllGatesPass() {
            SubmitStationState state = new SubmitStationState();
            assertTrue(state.isItemValidForSlot(0, true, false, false, true));
        }

        @Test
        void canInsertItemMatchesIsItemValidForSlot() {
            SubmitStationState state = new SubmitStationState();
            assertEquals(state.isItemValidForSlot(0, true, false, false, true),
                state.canInsertItem(0, true, false, false, true));
            assertEquals(state.isItemValidForSlot(1, true, false, false, true),
                state.canInsertItem(1, true, false, false, true));
            assertEquals(state.isItemValidForSlot(0, true, true, false, true),
                state.canInsertItem(0, true, true, false, true));
        }

        @Test
        void canExtractItemOnlyFromOutputSlot() {
            SubmitStationState state = new SubmitStationState();
            assertFalse(state.canExtractItem(0));
            assertTrue(state.canExtractItem(1));
            assertFalse(state.canExtractItem(-1));
            assertFalse(state.canExtractItem(2));
        }

        @Test
        void unboundStationUsableByAnyoneWithinRange() {
            SubmitStationState state = new SubmitStationState();
            assertTrue(state.isUseableByPlayer(UUID.randomUUID(), 0.0));
            assertTrue(state.isUseableByPlayer(UUID.randomUUID(), 255.999));
        }

        @Test
        void boundStationOnlyUsableByOwner() {
            SubmitStationState state = boundState();
            assertTrue(state.isUseableByPlayer(OWNER, 10.0));
            assertFalse(state.isUseableByPlayer(UUID.randomUUID(), 10.0));
        }

        @Test
        void distanceExactlyAtLimitIsNotUsable() {
            SubmitStationState state = new SubmitStationState();
            assertFalse(state.isUseableByPlayer(UUID.randomUUID(), 256.0));
            assertFalse(state.isUseableByPlayer(UUID.randomUUID(), 300.0));
        }

        @Test
        void boundStationWithNullPlayerIsNotUsable() {
            SubmitStationState state = boundState();
            assertFalse(state.isUseableByPlayer(null, 0.0));
        }

        @Test
        void accessibleSlotsAreFreshArrays() {
            SubmitStationState state = new SubmitStationState();
            int[] slots = state.accessibleSlotsFromSide();
            assertArrayEquals(new int[] { 0, 1 }, slots);
            slots[0] = 99;
            slots[1] = 99;
            assertArrayEquals(new int[] { 0, 1 }, state.accessibleSlotsFromSide());
        }
    }

    @Nested
    class Nbt {

        @Test
        void writeReadRoundTripPreservesEverything() {
            SubmitStationState state = boundState();
            state.setInput(compoundWith("id", "mod:input_item"));
            state.setOutput(compoundWith("id", "mod:output_item"));

            NBTTagCompound tags = state.writeToNBT(new NBTTagCompound());

            SubmitStationState loaded = new SubmitStationState();
            loaded.readFromNBT(tags);

            assertTrue(loaded.isSetup());
            assertEquals(OWNER, loaded.owner());
            assertEquals(QUEST, loaded.questId());
            assertEquals(TASK, loaded.taskId());
            assertEquals("mod:input_item", loaded.inputTag().getString("id"));
            assertEquals("mod:output_item", loaded.outputTag().getString("id"));
        }

        @Test
        void emptySlotsWrittenAsEmptyCompoundsAndReadBackAsNull() {
            SubmitStationState state = boundState();
            NBTTagCompound tags = state.writeToNBT(new NBTTagCompound());

            assertEquals(10, NbtCompat.getTagId(tags, "input"));
            assertEquals(10, NbtCompat.getTagId(tags, "output"));
            assertTrue(NbtCompat.sortedKeys(tags.getCompoundTag("input")).isEmpty());
            assertTrue(NbtCompat.sortedKeys(tags.getCompoundTag("output")).isEmpty());

            SubmitStationState loaded = new SubmitStationState();
            loaded.readFromNBT(tags);
            assertNull(loaded.inputTag());
            assertNull(loaded.outputTag());
        }

        @Test
        void writeToNBTReturnsSameInstance() {
            SubmitStationState state = new SubmitStationState();
            NBTTagCompound tags = new NBTTagCompound();
            assertSame(tags, state.writeToNBT(tags));
        }

        @Test
        void writeDoesNotMutateStateAndReadDoesNotMutateInput() {
            SubmitStationState state = boundState();
            state.setInput(compoundWith("id", "mod:apple"));

            NBTTagCompound written = state.writeToNBT(new NBTTagCompound());

            // writeToNBT must not change internal state.
            assertEquals(OWNER, state.owner());
            assertEquals(QUEST, state.questId());
            assertEquals(TASK, state.taskId());
            assertEquals("mod:apple", state.inputTag().getString("id"));

            // readFromNBT must not change the passed-in tags.
            Object snapshot = written.copy();
            List<String> keysBefore = NbtCompat.sortedKeys(written);
            String ownerBefore = written.getString("owner");
            int taskBefore = written.getInteger("task");

            SubmitStationState loaded = new SubmitStationState();
            loaded.readFromNBT(written);

            assertEquals(keysBefore, NbtCompat.sortedKeys(written));
            assertEquals(ownerBefore, written.getString("owner"));
            assertEquals(taskBefore, written.getInteger("task"));
            NBTTagCompound copied = (NBTTagCompound) snapshot;
            assertEquals(NbtCompat.sortedKeys(copied), NbtCompat.sortedKeys(written));
            assertEquals(copied.getString("owner"), written.getString("owner"));
            assertEquals(copied.getInteger("task"), written.getInteger("task"));
            assertEquals("mod:apple", copied.getCompoundTag("input").getString("id"));
            assertEquals("mod:apple", written.getCompoundTag("input").getString("id"));
        }

        @Test
        void nullOwnerWritesEmptyString() {
            SubmitStationState state = new SubmitStationState();
            NBTTagCompound tags = state.writeToNBT(new NBTTagCompound());
            assertEquals("", tags.getString("owner"));
        }

        @Test
        void emptyOwnerStringOnReadClearsMetadataButKeepsSlots() {
            SubmitStationState state = boundState();
            state.setInput(compoundWith("id", "mod:kept_item"));
            NBTTagCompound tags = state.writeToNBT(new NBTTagCompound());
            tags.setString("owner", "");

            // Start from a bound object so the assertions prove the metadata was cleared,
            // not merely that it was never written.
            SubmitStationState loaded = boundState();
            loaded.readFromNBT(tags);

            // Upstream quirk: items are loaded before the owner parse fails,
            // so the already-read input slot survives the reset.
            assertFalse(loaded.isSetup());
            assertNull(loaded.owner());
            assertNull(loaded.questId());
            assertEquals(-1, loaded.taskId());
            assertNotNull(loaded.inputTag());
            assertEquals("mod:kept_item", loaded.inputTag().getString("id"));
        }

        @Test
        void malformedOwnerStringClearsMetadataButKeepsSlots() {
            SubmitStationState state = boundState();
            state.setInput(compoundWith("id", "mod:kept_item"));
            NBTTagCompound tags = state.writeToNBT(new NBTTagCompound());
            tags.setString("owner", "not-a-uuid");

            SubmitStationState loaded = boundState();
            loaded.readFromNBT(tags);

            assertFalse(loaded.isSetup());
            assertNull(loaded.owner());
            assertNull(loaded.questId());
            assertEquals(-1, loaded.taskId());
            assertEquals("mod:kept_item", loaded.inputTag().getString("id"));
        }

        @Test
        void nonStringOwnerTagIsTreatedAsEmpty() {
            SubmitStationState state = boundState();
            NBTTagCompound tags = state.writeToNBT(new NBTTagCompound());
            tags.setInteger("owner", 7);

            SubmitStationState loaded = boundState();
            loaded.readFromNBT(tags);

            assertFalse(loaded.isSetup());
            assertNull(loaded.owner());
            assertNull(loaded.questId());
            assertEquals(-1, loaded.taskId());
        }

        @Test
        void legacyQuestIdIntegerIsConverted() {
            NBTTagCompound tags = new NBTTagCompound();
            tags.setString("owner", OWNER.toString());
            tags.setInteger("questID", 42);
            tags.setInteger("task", 1);
            // Sanity: no modern QUEST id key present.
            assertFalse(NbtUuid.UuidValueType.QUEST.tryReadId(tags).isPresent());

            SubmitStationState state = new SubmitStationState();
            state.readFromNBT(tags);

            assertTrue(state.isSetup());
            assertEquals(new UUID(0L, 42L), state.questId());
        }

        @Test
        void negativeLegacyQuestIdIsFailSafe() {
            NBTTagCompound tags = new NBTTagCompound();
            tags.setString("owner", OWNER.toString());
            tags.setInteger("questID", -7);
            tags.setInteger("task", 1);

            SubmitStationState state = new SubmitStationState();
            state.readFromNBT(tags);

            assertFalse(state.isSetup());
            assertNull(state.questId());
            // The fail-safe leaves the quest unbound, so the final !isSetup() pass
            // clears the rest of the metadata as well.
            assertNull(state.owner());
            assertEquals(-1, state.taskId());
        }

        @Test
        void missingTaskKeyClearsMetadata() {
            NBTTagCompound tags = new NBTTagCompound();
            tags.setString("owner", OWNER.toString());
            NbtUuid.UuidValueType.QUEST.tryWriteId(QUEST, tags);
            // No "task" key at all.

            SubmitStationState state = new SubmitStationState();
            state.readFromNBT(tags);

            assertEquals(-1, state.taskId());
            assertFalse(state.isSetup());
            assertNull(state.owner());
            assertNull(state.questId());
        }

        @Test
        void setInputNullAndEmptyBothClear() {
            SubmitStationState state = boundState();
            state.setInput(compoundWith("id", "mod:x"));
            assertNotNull(state.inputTag());
            state.setInput(new NBTTagCompound());
            assertNull(state.inputTag());
            state.setInput(compoundWith("id", "mod:x"));
            state.setInput(null);
            assertNull(state.inputTag());
        }

        @Test
        void setInputStoresDefensiveCopy() {
            SubmitStationState state = new SubmitStationState();
            NBTTagCompound src = compoundWith("id", "mod:original");
            state.setInput(src);
            src.setString("id", "mod:mutated");
            assertEquals("mod:original", state.inputTag().getString("id"));
        }

        @Test
        void inputTagReturnsDefensiveCopy() {
            SubmitStationState state = new SubmitStationState();
            state.setInput(compoundWith("id", "mod:original"));
            NBTTagCompound first = state.inputTag();
            first.setString("id", "mod:mutated");
            assertEquals("mod:original", state.inputTag().getString("id"));
        }

        @Test
        void outputSlotMirrorsInputSlotSemantics() {
            SubmitStationState state = new SubmitStationState();
            assertNull(state.outputTag());

            state.setOutput(compoundWith("id", "mod:original"));
            NBTTagCompound src = compoundWith("id", "mod:original");
            state.setOutput(src);
            src.setString("id", "mod:mutated");
            assertEquals("mod:original", state.outputTag().getString("id"));

            NBTTagCompound handedOut = state.outputTag();
            handedOut.setString("id", "mod:mutated");
            assertEquals("mod:original", state.outputTag().getString("id"));

            state.setOutput(new NBTTagCompound());
            assertNull(state.outputTag());
            state.setOutput(null);
            assertNull(state.outputTag());
        }

        @Test
        void writeToNBTWithNullThrowsNpe() {
            SubmitStationState state = new SubmitStationState();
            assertThrows(NullPointerException.class, () -> state.writeToNBT(null));
        }

        @Test
        void readFromNBTWithNullClearsEverything() {
            SubmitStationState state = boundState();
            state.setInput(compoundWith("id", "mod:x"));
            state.setOutput(compoundWith("id", "mod:y"));
            state.readFromNBT(null);
            assertFalse(state.isSetup());
            assertNull(state.inputTag());
            assertNull(state.outputTag());
        }
    }
}
