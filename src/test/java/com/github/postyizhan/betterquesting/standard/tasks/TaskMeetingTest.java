package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskMeeting;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskMeetingTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @Test
    void newTaskHasUpstreamDefaults() {
        TaskMeeting task = new TaskMeeting();

        assertEquals(TaskMeeting.DEFAULT_TARGET_ID, task.idName);
        assertEquals("Villager", TaskMeeting.DEFAULT_TARGET_ID);
        assertEquals(4, task.range);
        assertEquals(1, task.amount);
        assertTrue(task.ignoreNBT);
        assertTrue(task.subtypes);
        assertNotNull(task.targetTags);
        assertTrue(task.targetTags.getTags().isEmpty());
    }

    @Test
    void allFieldsRoundTripThroughNbt() {
        TaskMeeting source = new TaskMeeting();
        source.idName = "minecraft:zombie";
        source.range = 12;
        source.amount = 3;
        source.ignoreNBT = false;
        source.subtypes = false;
        source.targetTags.setString("CustomName", "Bob");

        TaskMeeting loaded = new TaskMeeting();
        loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

        assertEquals("minecraft:zombie", loaded.idName);
        assertEquals(12, loaded.range);
        assertEquals(3, loaded.amount);
        assertFalse(loaded.ignoreNBT);
        assertFalse(loaded.subtypes);
        assertEquals("Bob", loaded.targetTags.getString("CustomName"));
        assertFalse(loaded.targetTags.getTags().isEmpty());
    }

    @Test
    void missingTargetKeyKeepsDefaultTarget() {
        TaskMeeting task = new TaskMeeting();
        task.idName = "minecraft:creeper";

        task.readFromNBT(new NBTTagCompound());

        assertEquals("Villager", task.idName);
    }

    /**
     * Mirrors upstream {@code TaskMeeting.readFromNBT}, which only reads {@code target} when
     * {@code hasKey("target", 8)} holds. A non-string value must therefore fall back to the
     * default rather than be coerced.
     */
    @Test
    void nonStringTargetKeyKeepsDefaultTarget() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("target", 5);
        TaskMeeting task = new TaskMeeting();

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertEquals("Villager", task.idName);
    }

    /**
     * Mirrors upstream {@code TaskMeeting.readFromNBT}, which reads {@code range} / {@code amount}
     * / {@code subtypes} / {@code ignoreNBT} unconditionally. An absent key reads as {@code 0} and
     * {@code false}, so an empty compound overwrites the field defaults. This is the upstream
     * contract, not a bug.
     */
    @Test
    void readingEmptyCompoundYieldsUpstreamDefaultsInsteadOfFieldDefaults() {
        TaskMeeting task = new TaskMeeting();

        task.readFromNBT(new NBTTagCompound());

        assertEquals(0, task.range);
        assertEquals(0, task.amount);
        assertFalse(task.ignoreNBT);
        assertFalse(task.subtypes);
    }

    /**
     * MITE's {@code getInteger} throws {@code ReportedException: Reading NBT data} on byte / short
     * tags, so the reader must go through the numeric-id-agnostic path and read them as values.
     */
    @Test
    void numericRangeAndAmountAcceptByteAndShortTags() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setByte("range", (byte) 5);
        nbt.setShort("amount", (short) 2);
        TaskMeeting task = new TaskMeeting();

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertEquals(5, task.range);
        assertEquals(2, task.amount);
    }

    /**
     * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly typed
     * boolean key must fall back to {@code false} instead of crashing on load.
     */
    @Test
    void nonByteBooleanTagsFallBackToFalse() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("subtypes", 1);
        nbt.setInteger("ignoreNBT", 1);
        TaskMeeting task = new TaskMeeting();

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertFalse(task.subtypes);
        assertFalse(task.ignoreNBT);
    }

    /**
     * A {@code null} {@code targetTags} must still serialise to a well-formed compound tag
     * (id 10) rather than {@code null}.
     */
    @Test
    void nullTargetTagsStillWritesAnEmptyCompound() {
        TaskMeeting task = new TaskMeeting();
        task.targetTags = null;

        NBTTagCompound written = assertDoesNotThrow(() -> task.writeToNBT(new NBTTagCompound()));

        assertEquals(10, NbtCompat.getTagId(written, "targetNBT"));
        assertTrue(written.getCompoundTag("targetNBT").getTags().isEmpty());
    }

    /**
     * The public {@code idName} field may be set to {@code null} by external code, so writing must
     * fall back to the default target instead of throwing.
     */
    @Test
    void nullIdNameFallsBackToDefaultTarget() {
        TaskMeeting task = new TaskMeeting();
        task.idName = null;

        NBTTagCompound written = assertDoesNotThrow(() -> task.writeToNBT(new NBTTagCompound()));

        assertEquals(TaskMeeting.DEFAULT_TARGET_ID, written.getString("target"));
    }

    /**
     * Upstream increments its counter before comparing ({@code if (++n >= amount)}), so even after
     * an empty read leaves {@code amount == 0}, the task still needs at least one matched entity.
     */
    @Test
    void nonPositiveAmountStillNeedsOneMatch() {
        TaskMeeting task = new TaskMeeting();
        task.readFromNBT(new NBTTagCompound());

        assertFalse(task.reachedBy(0));
        assertTrue(task.reachedBy(1));
    }

    /**
     * MITE's {@code getCompoundTag} is unreliable when the key does not hold a compound tag, so
     * the reader guards on the tag id and falls back to an empty compound.
     */
    @Test
    void nonCompoundTargetNbtReadsAsEmptyCompound() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("targetNBT", "junk");
        TaskMeeting task = new TaskMeeting();
        task.targetTags.setString("CustomName", "Bob");

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertNotNull(task.targetTags);
        assertTrue(task.targetTags.getTags().isEmpty());
    }

    @Test
    void subtypesModeOnlyChecksAssignability() {
        TaskMeeting task = new TaskMeeting();
        task.subtypes = true;

        assertTrue(task.matchesEntityType("anything", true));
        assertFalse(task.matchesEntityType("Villager", false));
    }

    @Test
    void subtypesModeIgnoresIdString() {
        TaskMeeting task = new TaskMeeting();
        task.subtypes = true;

        assertTrue(task.matchesEntityType("minecraft:zombie", true));
        assertFalse(task.matchesEntityType("minecraft:zombie", false));
    }

    @Test
    void exactModeAcceptsMatchingId() {
        TaskMeeting task = new TaskMeeting();
        task.subtypes = false;

        assertTrue(task.matchesEntityType("Villager", true));
    }

    @Test
    void exactModeRejectsDifferentId() {
        TaskMeeting task = new TaskMeeting();
        task.subtypes = false;

        assertFalse(task.matchesEntityType("minecraft:zombie", true));
    }

    @Test
    void exactModeRejectsDifferentCase() {
        TaskMeeting task = new TaskMeeting();
        task.subtypes = false;

        assertFalse(task.matchesEntityType("villager", true));
    }

    @Test
    void exactModeIgnoresAssignability() {
        TaskMeeting task = new TaskMeeting();
        task.subtypes = false;

        assertTrue(task.matchesEntityType("Villager", false));
    }

    @Test
    void nullCandidateIdIsRejectedInBothModes() {
        TaskMeeting subtypes = new TaskMeeting();
        TaskMeeting exact = new TaskMeeting();
        exact.subtypes = false;

        assertFalse(subtypes.matchesEntityType(null, true));
        assertFalse(exact.matchesEntityType(null, true));
    }

    @Test
    void reachedByIsInclusiveOnAmount() {
        TaskMeeting task = new TaskMeeting();
        task.amount = 3;

        assertFalse(task.reachedBy(2));
        assertTrue(task.reachedBy(3));
        assertTrue(task.reachedBy(4));
    }

    @Test
    void registrationIsIdempotent() {
        StandardTaskFactories.register();

        assertDoesNotThrow(() -> StandardTaskFactories.register());

        assertEquals(1, countRegistrations("bq_standard:meeting"));
        assertEquals(1, countRegistrations("bq_standard:location"));
        assertEquals(1, countRegistrations("bq_standard:checkbox"));
    }

    @Test
    void factoryExposesMeetingRegistryName() {
        assertEquals("bq_standard:meeting", FactoryTaskMeeting.INSTANCE.getRegistryName().toString());
    }

    @Test
    void factoryCreatesMeetingTasks() {
        assertTrue(FactoryTaskMeeting.INSTANCE.createNew() instanceof TaskMeeting);
    }

    @Test
    void factoryLoadsMeetingTasksFromEmptyData() {
        TaskMeeting task = assertDoesNotThrow(
            () -> FactoryTaskMeeting.INSTANCE.loadFromData(new NBTTagCompound()));

        assertTrue(task instanceof TaskMeeting);
    }

    @Test
    void taskReportsFactoryIdAndName() {
        TaskMeeting task = new TaskMeeting();

        assertEquals(ResourceKey.parse("bq_standard:meeting"), task.getFactoryID());
        assertEquals("bq_standard.task.meeting", task.getUnlocalisedName());
    }

    @Nested
    class Apply {

        private TaskMeeting meetingTask(int amount) {
            TaskMeeting task = new TaskMeeting();
            task.idName = "Villager";
            task.subtypes = false;
            task.amount = amount;
            return task;
        }

        @Test
        void matchingTypeWithEnoughMatchesCompletesOnce() {
            TaskMeeting task = meetingTask(3);

            assertTrue(task.applyMeeting(PLAYER_A, "Villager", false, 3));

            assertTrue(task.isComplete(PLAYER_A));
            assertFalse(task.applyMeeting(PLAYER_A, "Villager", false, 3));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void matchingTypeBelowAmountIsRejectedWithoutProgress() {
            TaskMeeting task = meetingTask(3);

            assertFalse(task.applyMeeting(PLAYER_A, "Villager", false, 2));
            assertFalse(task.applyMeeting(PLAYER_A, "Villager", false, 2));

            assertFalse(task.isComplete(PLAYER_A));

            assertTrue(task.applyMeeting(PLAYER_A, "Villager", false, 3));

            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void nullCandidateIdIsRejectedDespiteEnoughMatches() {
            TaskMeeting task = meetingTask(1);

            assertFalse(task.applyMeeting(PLAYER_A, null, true, 5));

            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void unassignableEntityIsRejectedInSubtypesMode() {
            TaskMeeting task = meetingTask(1);
            task.subtypes = true;

            assertFalse(task.applyMeeting(PLAYER_A, "Zombie", false, 5));

            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void assignableEntityCompletesInSubtypesModeIgnoringId() {
            TaskMeeting task = meetingTask(2);
            task.subtypes = true;

            assertTrue(task.applyMeeting(PLAYER_A, "Zombie", true, 2));

            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void zeroAmountCompletesOnOneMatch() {
            TaskMeeting task = meetingTask(0);

            assertFalse(task.applyMeeting(PLAYER_A, "Villager", false, 0));
            assertTrue(task.applyMeeting(PLAYER_A, "Villager", false, 1));

            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void nullPlayerIsRejected() {
            TaskMeeting task = meetingTask(1);

            assertFalse(task.applyMeeting(null, "Villager", false, 1));

            assertFalse(task.isComplete(null));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void completedPlayerIsRejectedButOtherPlayerStillCompletes() {
            TaskMeeting task = meetingTask(1);
            task.setComplete(PLAYER_A);

            assertFalse(task.applyMeeting(PLAYER_A, "Villager", false, 1));
            assertTrue(task.applyMeeting(PLAYER_B, "Villager", false, 1));

            assertTrue(task.isComplete(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_B));
        }
    }

    private static long countRegistrations(String id) {
        ResourceKey key = ResourceKey.parse(id);
        return TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> key.equals(factory.getRegistryName()))
            .count();
    }
}
