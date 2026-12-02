package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskHunt;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskHuntTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @Test
    void newTaskHasUpstreamDefaults() {
        TaskHunt task = new TaskHunt();

        assertEquals("Zombie", task.idName);
        assertEquals("", task.damageType);
        assertEquals(1, task.required);
        assertTrue(task.ignoreNBT);
        assertTrue(task.subtypes);
        assertNotNull(task.targetTags);
        assertTrue(task.targetTags.getTags().isEmpty());
    }

    @Test
    void allFieldsRoundTripThroughNbt() {
        TaskHunt source = new TaskHunt();
        source.idName = "minecraft:skeleton";
        source.damageType = "arrow";
        source.required = 5;
        source.ignoreNBT = false;
        source.subtypes = false;
        source.targetTags.setString("CustomName", "Bob");

        TaskHunt loaded = new TaskHunt();
        loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

        assertEquals("minecraft:skeleton", loaded.idName);
        assertEquals("arrow", loaded.damageType);
        assertEquals(5, loaded.required);
        assertFalse(loaded.ignoreNBT);
        assertFalse(loaded.subtypes);
        assertEquals("Bob", loaded.targetTags.getString("CustomName"));
        assertFalse(loaded.targetTags.getTags().isEmpty());
    }

    /**
     * Mirrors upstream {@code TaskHunt.readFromNBT}, which reads {@code target} / {@code damageType}
     * with {@code getString} and the rest unconditionally. An empty compound therefore blanks the
     * strings and zeroes the numeric / boolean fields instead of keeping the field defaults. This
     * is the upstream contract, not a bug.
     */
    @Test
    void readingEmptyCompoundYieldsUpstreamDefaultsInsteadOfFieldDefaults() {
        TaskHunt task = new TaskHunt();

        task.readFromNBT(new NBTTagCompound());

        assertEquals("", task.idName);
        assertEquals("", task.damageType);
        assertEquals(0, task.required);
        assertFalse(task.ignoreNBT);
        assertFalse(task.subtypes);
        assertNotNull(task.targetTags);
        assertTrue(task.targetTags.getTags().isEmpty());
    }

    /**
     * Mirrors upstream {@code TaskHunt.readFromNBT}, which reads {@code target} with an unguarded
     * {@code getString}. A non-string value therefore reads as the empty string (upstream's
     * {@code getString} default) rather than being coerced or falling back to {@code "Zombie"}.
     */
    @Test
    void nonStringTargetKeyReadsAsEmptyString() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("target", 5);
        TaskHunt task = new TaskHunt();

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertEquals("", task.idName);
    }

    @Test
    void nonStringDamageTypeReadsAsEmpty() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("damageType", 5);
        TaskHunt task = new TaskHunt();
        task.damageType = "arrow";

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertEquals("", task.damageType);
    }

    /**
     * MITE's {@code getInteger} throws {@code ReportedException: Reading NBT data} on byte / short
     * tags, so the reader must go through the numeric-id-agnostic path and read them as values.
     */
    @Test
    void numericRequiredAcceptsByteAndShortTags() {
        NBTTagCompound byteTag = new NBTTagCompound();
        byteTag.setByte("required", (byte) 5);
        NBTTagCompound shortTag = new NBTTagCompound();
        shortTag.setShort("required", (short) 7);
        TaskHunt fromByte = new TaskHunt();
        TaskHunt fromShort = new TaskHunt();

        assertDoesNotThrow(() -> fromByte.readFromNBT(byteTag));
        assertDoesNotThrow(() -> fromShort.readFromNBT(shortTag));

        assertEquals(5, fromByte.required);
        assertEquals(7, fromShort.required);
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
        TaskHunt task = new TaskHunt();

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertFalse(task.subtypes);
        assertFalse(task.ignoreNBT);
    }

    /**
     * MITE's {@code getCompoundTag} is unreliable when the key does not hold a compound tag, so
     * the reader guards on the tag id and falls back to an empty compound.
     */
    @Test
    void nonCompoundTargetNbtReadsAsEmptyCompound() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("targetNBT", "junk");
        TaskHunt task = new TaskHunt();
        task.targetTags.setString("CustomName", "Bob");

        assertDoesNotThrow(() -> task.readFromNBT(nbt));

        assertNotNull(task.targetTags);
        assertTrue(task.targetTags.getTags().isEmpty());
    }

    @Test
    void nullIdNameAndTargetTagsStillWriteWellFormedValues() {
        TaskHunt task = new TaskHunt();
        task.idName = null;
        task.damageType = null;
        task.targetTags = null;

        NBTTagCompound written = assertDoesNotThrow(() -> task.writeToNBT(new NBTTagCompound()));

        assertEquals(TaskHunt.DEFAULT_ID_NAME, written.getString("target"));
        assertEquals("", written.getString("damageType"));
        assertEquals(10, NbtCompat.getTagId(written, "targetNBT"));
        assertTrue(written.getCompoundTag("targetNBT").getTags().isEmpty());
    }

    @Test
    void writeToNBTAlwaysWritesEveryKey() {
        TaskHunt task = new TaskHunt();

        NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

        assertEquals(8, NbtCompat.getTagId(written, "target"));
        assertEquals(8, NbtCompat.getTagId(written, "damageType"));
        assertEquals(3, NbtCompat.getTagId(written, "required"));
        assertEquals(1, NbtCompat.getTagId(written, "subtypes"));
        assertEquals(1, NbtCompat.getTagId(written, "ignoreNBT"));
        assertEquals(10, NbtCompat.getTagId(written, "targetNBT"));
    }

    @Test
    void newTaskReportsZeroProgressForEveryone() {
        TaskHunt task = new TaskHunt();

        assertEquals(0, task.getUsersProgress(PLAYER_A));
        assertEquals(0, task.getUsersProgress(PLAYER_B));
        assertEquals(0, task.getUsersProgress(null));
        assertEquals(0, progressList(task, null).tagCount());
    }

    /**
     * {@code setUserProgress} is {@code protected} and this test is not a subclass, so progress is
     * seeded through the persistence path instead: write a progress compound, read it back, then
     * query {@code getUsersProgress}.
     */
    @Test
    void progressIsReadBackPerUserFromNbt() {
        TaskHunt task = new TaskHunt();

        task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

        assertEquals(2, task.getUsersProgress(PLAYER_A));
        assertEquals(5, task.getUsersProgress(PLAYER_B));
        assertEquals(0, task.getUsersProgress(UUID.fromString("00000000-0000-0000-0000-00000000000c")));
    }

    @Test
    void progressRoundTripsThroughNbt() {
        TaskHunt source = new TaskHunt();
        source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

        TaskHunt loaded = new TaskHunt();
        loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

        assertEquals(2, loaded.getUsersProgress(PLAYER_A));
        assertEquals(5, loaded.getUsersProgress(PLAYER_B));
    }

    @Test
    void writeProgressWithSubsetWritesOnlyThatSubset() {
        TaskHunt source = new TaskHunt();
        source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

        NBTTagCompound written = source.writeProgressToNBT(new NBTTagCompound(), List.of(PLAYER_B));

        assertEquals(List.of(PLAYER_B), writtenProgressUuids(written));
        TaskHunt loaded = new TaskHunt();
        loaded.readProgressFromNBT(written, false);
        assertEquals(5, loaded.getUsersProgress(PLAYER_B));
        assertEquals(0, loaded.getUsersProgress(PLAYER_A));
    }

    @Test
    void progressValueAcceptsByteAndShortTags() {
        NBTTagCompound byteEntry = new NBTTagCompound();
        byteEntry.setString("uuid", PLAYER_A.toString());
        byteEntry.setByte("value", (byte) 3);
        TaskHunt task = new TaskHunt();

        assertDoesNotThrow(() -> task.readProgressFromNBT(progressNbt(byteEntry), false));

        assertEquals(3, task.getUsersProgress(PLAYER_A));
    }

    @Test
    void progressValueWithNonNumericTagReadsAsZero() {
        NBTTagCompound junkEntry = new NBTTagCompound();
        junkEntry.setString("uuid", PLAYER_A.toString());
        junkEntry.setString("value", "junk");
        TaskHunt task = new TaskHunt();

        assertDoesNotThrow(() -> task.readProgressFromNBT(progressNbt(junkEntry), false));

        assertEquals(0, task.getUsersProgress(PLAYER_A));
    }

    @Test
    void emptyDamageTypeAcceptsAnySourceIncludingNull() {
        TaskHunt task = new TaskHunt();
        assertEquals("", task.damageType);

        assertTrue(task.acceptsDamageType(null));
        assertTrue(task.acceptsDamageType("arrow"));
        assertTrue(task.acceptsDamageType("fall"));
    }

    @Test
    void damageTypeIsComparedCaseInsensitively() {
        TaskHunt task = new TaskHunt();
        task.damageType = "arrow";

        assertTrue(task.acceptsDamageType("ARROW"));
        assertTrue(task.acceptsDamageType("arrow"));
        assertFalse(task.acceptsDamageType("fall"));
        assertFalse(task.acceptsDamageType(null));
    }

    @Test
    void subtypesModeOnlyChecksAssignability() {
        TaskHunt task = new TaskHunt();
        task.subtypes = true;

        assertTrue(task.matchesEntityType("anything", true));
        assertFalse(task.matchesEntityType("Zombie", false));
    }

    @Test
    void subtypesModeIgnoresIdString() {
        TaskHunt task = new TaskHunt();
        task.subtypes = true;

        assertTrue(task.matchesEntityType("minecraft:zombie_husk", true));
        assertFalse(task.matchesEntityType("minecraft:zombie_husk", false));
    }

    @Test
    void exactModeAcceptsMatchingId() {
        TaskHunt task = new TaskHunt();
        task.subtypes = false;

        assertTrue(task.matchesEntityType("Zombie", true));
    }

    @Test
    void exactModeRejectsDifferentId() {
        TaskHunt task = new TaskHunt();
        task.subtypes = false;

        assertFalse(task.matchesEntityType("minecraft:skeleton", true));
    }

    @Test
    void exactModeRejectsDifferentCase() {
        TaskHunt task = new TaskHunt();
        task.subtypes = false;

        assertFalse(task.matchesEntityType("zombie", true));
    }

    @Test
    void exactModeIgnoresAssignability() {
        TaskHunt task = new TaskHunt();
        task.subtypes = false;

        assertTrue(task.matchesEntityType("Zombie", false));
    }

    @Test
    void nullSubjectIdIsRejectedInBothModes() {
        TaskHunt subtypes = new TaskHunt();
        TaskHunt exact = new TaskHunt();
        exact.subtypes = false;

        assertFalse(subtypes.matchesEntityType(null, true));
        assertFalse(exact.matchesEntityType(null, true));
    }

    @Test
    void advancedCountIncrementsUpToRequired() {
        TaskHunt task = new TaskHunt();
        task.required = 5;

        assertEquals(1, task.advancedCount(0));
        assertEquals(5, task.advancedCount(4));
    }

    @Test
    void advancedCountNeverExceedsRequired() {
        TaskHunt task = new TaskHunt();
        task.required = 5;

        assertEquals(5, task.advancedCount(5));
        assertEquals(5, task.advancedCount(9));
    }

    @Test
    void advancedCountTreatsNegativeCountAsZero() {
        TaskHunt task = new TaskHunt();
        task.required = 5;

        assertEquals(1, task.advancedCount(-3));
    }

    @Test
    void reachesRequiredIsInclusive() {
        TaskHunt task = new TaskHunt();
        task.required = 5;

        assertFalse(task.reachesRequired(4));
        assertTrue(task.reachesRequired(5));
        assertTrue(task.reachesRequired(6));
    }

    /**
     * Upstream advances with {@code Math.min(required, count + 1)} and then tests
     * {@code np >= required}, so a non-positive {@code required} is satisfied by the very first
     * qualifying kill. Pinned here so the event bridge cannot silently change that contract.
     */
    @Test
    void nonPositiveRequiredIsReachedByTheFirstKill() {
        TaskHunt task = new TaskHunt();
        task.required = 0;

        assertEquals(0, task.advancedCount(0));
        assertTrue(task.reachesRequired(0));
        assertTrue(task.reachesRequired(task.advancedCount(0)));

        task.required = -2;
        assertEquals(-2, task.advancedCount(0));
        assertTrue(task.reachesRequired(-2));
    }

    /**
     * {@code Integer.MAX_VALUE + 1} wraps negative, and the former {@code Math.min(required, ...)}
     * would then return that negative value. A count already at the cap must saturate instead.
     */
    @Test
    void advancedCountSaturatesAtIntegerMaxValue() {
        TaskHunt smallRequired = new TaskHunt();
        smallRequired.required = 5;

        assertEquals(5, smallRequired.advancedCount(Integer.MAX_VALUE));

        TaskHunt maxRequired = new TaskHunt();
        maxRequired.required = Integer.MAX_VALUE;

        assertEquals(Integer.MAX_VALUE, maxRequired.advancedCount(Integer.MAX_VALUE));
        assertTrue(maxRequired.advancedCount(Integer.MAX_VALUE) >= 0);
    }

    /**
     * Upstream's {@code Math.min(required, Math.max(0, count) + 1)} yields {@code required} for a
     * {@code required <= 0} task even when the stored count is below the target, so a non-positive
     * {@code required} must never advance to {@code 1}.
     */
    @Test
    void advancedCountWithNonPositiveRequiredReturnsRequiredForBelowTargetCount() {
        TaskHunt zeroRequired = new TaskHunt();
        zeroRequired.required = 0;

        assertEquals(0, zeroRequired.advancedCount(-1));
        assertEquals(0, zeroRequired.advancedCount(-100));
        assertEquals(0, zeroRequired.advancedCount(5));

        TaskHunt negativeRequired = new TaskHunt();
        negativeRequired.required = -3;

        assertEquals(-3, negativeRequired.advancedCount(-10));
    }

    /**
     * {@code writeUserProgressToNBT} takes a boxed {@code Integer}; a {@code null} reaching it must
     * be written as {@code 0} rather than failing on unboxing. {@code setUserProgress} drops
     * {@code null} values, so a {@code null} can only reach the write path through a subclass that
     * stores what its reader returns verbatim; that subclass is simulated here.
     */
    @Test
    void writeUserProgressWithNullProgressWritesZero() {
        TaskHunt nullValued = new TaskHunt() {
            @Override
            public Integer readUserProgressFromNBT(NBTTagCompound nbt) {
                return null;
            }

            @Override
            protected void setUserProgress(UUID uuid, Integer progress) {
                userProgress.put(uuid, progress);
            }
        };
        nullValued.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2)), false);

        NBTTagCompound written = assertDoesNotThrow(
            () -> nullValued.writeProgressToNBT(new NBTTagCompound(), null));

        assertEquals(List.of(PLAYER_A), writtenProgressUuids(written));
        NBTTagList list = NbtCompat.getListOrEmpty(written, "userProgress");
        assertEquals(0, NbtCompat.getCompoundAt(list, 0).getInteger("value"));
    }

    @Test
    void registrationIsIdempotent() {
        StandardTaskFactories.register();

        assertDoesNotThrow(() -> StandardTaskFactories.register());

        assertEquals(1, countRegistrations("bq_standard:hunt"));
        assertEquals(1, countRegistrations("bq_standard:meeting"));
        assertEquals(1, countRegistrations("bq_standard:location"));
        assertEquals(1, countRegistrations("bq_standard:checkbox"));
    }

    @Test
    void factoryExposesHuntRegistryName() {
        assertEquals("bq_standard:hunt", FactoryTaskHunt.INSTANCE.getRegistryName().toString());
    }

    @Test
    void factoryCreatesHuntTasks() {
        assertTrue(FactoryTaskHunt.INSTANCE.createNew() instanceof TaskHunt);
    }

    @Test
    void factoryLoadsHuntTasksFromEmptyData() {
        TaskHunt task = assertDoesNotThrow(() -> FactoryTaskHunt.INSTANCE.loadFromData(new NBTTagCompound()));

        assertTrue(task instanceof TaskHunt);
    }

    @Test
    void taskReportsFactoryIdAndName() {
        TaskHunt task = new TaskHunt();

        assertEquals(ResourceKey.parse("bq_standard:hunt"), task.getFactoryID());
        assertEquals("bq_standard.task.hunt", task.getUnlocalisedName());
    }

    @Nested
    class ApplyTest {

        private TaskHunt huntTask(int required) {
            TaskHunt task = new TaskHunt();
            task.idName = "Zombie";
            task.subtypes = false;
            task.required = required;
            return task;
        }

        @Test
        void firstKillCountsOnceAndStaysIncomplete() {
            TaskHunt task = huntTask(3);

            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, null));

            assertEquals(1, (int) task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void thirdKillCompletesAndFourthIsRejected() {
            TaskHunt task = huntTask(3);

            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, null));
            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, null));
            assertFalse(task.isComplete(PLAYER_A));
            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, null));
            assertTrue(task.isComplete(PLAYER_A));
            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, null, null));

            assertEquals(3, (int) task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void mismatchingDamageTypeIsRejected() {
            TaskHunt task = huntTask(3);
            task.damageType = "arrow";

            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, "fall", null));
            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, null, null));

            assertEquals(0, (int) task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void matchingDamageTypeIsAcceptedCaseInsensitively() {
            TaskHunt task = huntTask(3);
            task.damageType = "arrow";

            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, "ARROW", null));

            assertEquals(1, (int) task.getUsersProgress(PLAYER_A));
        }

        @Test
        void mismatchingEntityTypeIsRejected() {
            TaskHunt task = huntTask(3);

            assertFalse(task.applyKill(PLAYER_A, "Skeleton", false, null, null));
            assertFalse(task.applyKill(PLAYER_A, null, false, null, null));

            assertEquals(0, (int) task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void subtypeModeUsesAssignabilityInsteadOfId() {
            TaskHunt task = huntTask(3);
            task.subtypes = true;

            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, null, null));
            assertTrue(task.applyKill(PLAYER_A, "minecraft:husk", true, null, null));

            assertEquals(1, (int) task.getUsersProgress(PLAYER_A));
        }

        @Test
        void nbtMismatchIsRejectedWhenNbtIsNotIgnored() {
            TaskHunt task = huntTask(3);
            task.ignoreNBT = false;
            task.targetTags.setInteger("a", 1);
            NBTTagCompound wrong = new NBTTagCompound();
            wrong.setInteger("a", 2);

            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, null, wrong));
            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, null, null));

            assertEquals(0, (int) task.getUsersProgress(PLAYER_A));
        }

        @Test
        void nbtMatchWithExtraKeysIsAcceptedWhenNbtIsNotIgnored() {
            TaskHunt task = huntTask(3);
            task.ignoreNBT = false;
            task.targetTags.setInteger("a", 1);
            NBTTagCompound sample = new NBTTagCompound();
            sample.setInteger("a", 1);
            sample.setString("extra", "ignored");

            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, sample));

            assertEquals(1, (int) task.getUsersProgress(PLAYER_A));
        }

        @Test
        void ignoredNbtSkipsTheComparison() {
            TaskHunt task = huntTask(3);
            task.ignoreNBT = true;
            task.targetTags.setInteger("a", 1);
            NBTTagCompound wrong = new NBTTagCompound();
            wrong.setInteger("a", 2);

            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, wrong));

            assertEquals(1, (int) task.getUsersProgress(PLAYER_A));
        }

        @Test
        void nullPlayerAndCompletedPlayerAreRejected() {
            TaskHunt task = huntTask(1);

            assertFalse(task.applyKill(null, "Zombie", false, null, null));
            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, null));
            assertTrue(task.isComplete(PLAYER_A));
            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, null, null));

            assertEquals(1, (int) task.getUsersProgress(PLAYER_A));
        }

        @Test
        void playersAreIsolatedFromEachOther() {
            TaskHunt task = huntTask(2);
            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, null));
            assertFalse(task.isComplete(PLAYER_A));
            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, null));

            assertEquals(2, (int) task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));

            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, null, null));

            assertEquals(2, (int) task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));

            assertTrue(task.applyKill(PLAYER_B, "Zombie", false, null, null));

            assertEquals(1, (int) task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));
            assertEquals(2, (int) task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));

            assertTrue(task.applyKill(PLAYER_B, "Zombie", false, null, null));

            assertEquals(2, (int) task.getUsersProgress(PLAYER_A));
            assertEquals(2, (int) task.getUsersProgress(PLAYER_B));
            assertTrue(task.isComplete(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_B));
        }

        @Test
        void nonPositiveRequiredIsCompletedByTheFirstKill() {
            TaskHunt task = huntTask(0);

            assertTrue(task.applyKill(PLAYER_A, "Zombie", false, null, null));
            assertTrue(task.isComplete(PLAYER_A));
            assertFalse(task.applyKill(PLAYER_A, "Zombie", false, null, null));

            assertEquals(0, (int) task.getUsersProgress(PLAYER_A));
        }
    }

    private static NBTTagCompound entry(UUID uuid, int value) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        entry.setInteger("value", value);
        return entry;
    }

    private static NBTTagCompound progressNbt(NBTTagCompound... entries) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound entry : entries) {
            list.appendTag(entry);
        }
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("userProgress", list);
        return nbt;
    }

    private static NBTTagList progressList(TaskHunt task, List<UUID> users) {
        return NbtCompat.getListOrEmpty(task.writeProgressToNBT(new NBTTagCompound(), users), "userProgress");
    }

    private static List<UUID> writtenProgressUuids(NBTTagCompound nbt) {
        NBTTagList list = NbtCompat.getListOrEmpty(nbt, "userProgress");
        List<UUID> uuids = new ArrayList<>();
        for (int index = 0; index < list.tagCount(); index++) {
            NBTTagCompound entry = NbtCompat.getCompoundAt(list, index);
            assertNotNull(entry, "userProgress element " + index + " is not a compound");
            uuids.add(UUID.fromString(entry.getString("uuid")));
        }
        return uuids;
    }

    private static long countRegistrations(String registryName) {
        ResourceKey id = ResourceKey.parse(registryName);
        return TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> id.equals(factory.getRegistryName()))
            .count();
    }
}
