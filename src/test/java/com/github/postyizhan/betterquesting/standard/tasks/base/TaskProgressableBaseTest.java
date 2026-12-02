package com.github.postyizhan.betterquesting.standard.tasks.base;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Test;

class TaskProgressableBaseTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID PLAYER_C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    /**
     * Minimal concrete stand-in for a counting task type. Follows the platform NBT conventions:
     * strings are only read from id-8 tags and integers via {@link NbtNumbers} so a wrong-typed
     * value cannot throw on MITE.
     */
    private static class CountingTask extends TaskProgressableBase<Integer> {
        @Override
        public Integer getUsersProgress(UUID uuid) {
            Integer progress = userProgress.get(uuid);
            return progress == null ? 0 : progress;
        }

        @Override
        public Integer readUserProgressFromNBT(NBTTagCompound nbt) {
            return NbtCompat.isNumeric(nbt, "value") ? NbtNumbers.readAsInt(nbt.getTag("value")) : 0;
        }

        @Override
        public void writeUserProgressToNBT(NBTTagCompound nbt, Integer progress) {
            nbt.setInteger("value", progress);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
        }

        @Override
        public ResourceKey getFactoryID() {
            return null;
        }

        @Override
        public String getUnlocalisedName() {
            return "test.counting";
        }

        Integer progressOrZero(UUID uuid) {
            return progressOf(uuid, 0);
        }
    }

    @Test
    void newTaskReportsZeroProgressForEveryone() {
        CountingTask task = new CountingTask();

        assertEquals(0, task.getUsersProgress(PLAYER_A));
        assertEquals(0, task.getUsersProgress(PLAYER_B));
        assertEquals(0, task.getUsersProgress(PLAYER_C));
        assertEquals(0, progressList(task, null).tagCount());
    }

    @Test
    void setUserProgressIsReadableBackPerUser() {
        CountingTask task = new CountingTask();

        task.setUserProgress(PLAYER_A, 3);
        task.setUserProgress(PLAYER_B, 9);

        assertEquals(3, task.getUsersProgress(PLAYER_A));
        assertEquals(9, task.getUsersProgress(PLAYER_B));
        assertEquals(0, task.getUsersProgress(PLAYER_C));
    }

    @Test
    void usersDoNotAffectEachOther() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 3);
        task.setUserProgress(PLAYER_B, 9);

        task.setUserProgress(PLAYER_A, 4);

        assertEquals(4, task.getUsersProgress(PLAYER_A));
        assertEquals(9, task.getUsersProgress(PLAYER_B));
    }

    @Test
    void setUserProgressWithNullUuidIsIgnored() {
        CountingTask task = new CountingTask();

        assertDoesNotThrow(() -> task.setUserProgress(null, 5));

        assertEquals(0, progressList(task, null).tagCount());
        assertEquals(0, task.getUsersProgress(PLAYER_A));
    }

    @Test
    void setUserProgressWithNullProgressIsIgnored() {
        CountingTask task = new CountingTask();

        assertDoesNotThrow(() -> task.setUserProgress(PLAYER_A, null));

        assertEquals(0, progressList(task, null).tagCount());
        assertEquals(0, task.getUsersProgress(PLAYER_A));
    }

    /**
     * {@code CountingTask.getUsersProgress} passes the uuid straight to the {@link java.util.TreeMap},
     * which throws on {@code null}; {@code progressOf} must therefore short-circuit before
     * delegating. Non-null uuids must still go through {@code getUsersProgress}.
     */
    @Test
    void progressOfReturnsZeroForNullUuid() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 3);

        assertEquals(0, task.progressOrZero(null));
        assertEquals(3, task.progressOrZero(PLAYER_A));
        assertEquals(0, task.progressOrZero(PLAYER_C));
    }

    @Test
    void resetUserClearsBothCompletionAndProgressOfThatUser() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 3);
        task.setComplete(PLAYER_A);
        task.setUserProgress(PLAYER_B, 9);
        task.setComplete(PLAYER_B);

        task.resetUser(PLAYER_A);

        assertFalse(task.isComplete(PLAYER_A));
        assertEquals(0, task.getUsersProgress(PLAYER_A));
        assertTrue(task.isComplete(PLAYER_B));
        assertEquals(9, task.getUsersProgress(PLAYER_B));
    }

    @Test
    void resetUserWithNullClearsEveryUsersCompletionAndProgress() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 3);
        task.setComplete(PLAYER_A);
        task.setUserProgress(PLAYER_B, 9);
        task.setComplete(PLAYER_B);

        task.resetUser(null);

        assertFalse(task.isComplete(PLAYER_A));
        assertFalse(task.isComplete(PLAYER_B));
        assertEquals(0, task.getUsersProgress(PLAYER_A));
        assertEquals(0, task.getUsersProgress(PLAYER_B));
        NBTTagCompound nbt = task.writeProgressToNBT(new NBTTagCompound(), null);
        assertEquals(0, NbtCompat.getListOrEmpty(nbt, "completeUsers").tagCount());
        assertEquals(0, NbtCompat.getListOrEmpty(nbt, "userProgress").tagCount());
    }

    @Test
    void resetUserForUnknownPlayerIsHarmless() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 3);
        task.setComplete(PLAYER_A);

        assertDoesNotThrow(() -> task.resetUser(PLAYER_C));

        assertTrue(task.isComplete(PLAYER_A));
        assertEquals(3, task.getUsersProgress(PLAYER_A));
    }

    @Test
    void writeProgressWithNullUsersWritesEveryone() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 2);
        task.setUserProgress(PLAYER_B, 7);
        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_B);

        NBTTagCompound nbt = task.writeProgressToNBT(new NBTTagCompound(), null);

        assertEquals(2, NbtCompat.getListOrEmpty(nbt, "userProgress").tagCount());
        assertEquals(2, NbtCompat.getListOrEmpty(nbt, "completeUsers").tagCount());
    }

    @Test
    void writeProgressWithSubsetWritesOnlyThatSubset() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 2);
        task.setUserProgress(PLAYER_B, 7);
        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_B);

        NBTTagCompound nbt = task.writeProgressToNBT(new NBTTagCompound(), List.of(PLAYER_A));

        assertEquals(List.of(PLAYER_A), writtenProgressUuids(nbt));
        NBTTagList completeUsers = NbtCompat.getListOrEmpty(nbt, "completeUsers");
        assertEquals(1, completeUsers.tagCount());
        assertEquals(PLAYER_A.toString(), ((NBTTagString) completeUsers.tagAt(0)).data);
    }

    @Test
    void writeProgressAlwaysWritesTheListTagEvenWhenEmpty() {
        CountingTask task = new CountingTask();
        NBTTagCompound nbt = new NBTTagCompound();

        task.writeProgressToNBT(nbt, null);

        assertTrue(nbt.hasKey("userProgress"));
        assertEquals(9, NbtCompat.getTagId(nbt, "userProgress"));
        assertEquals(0, NbtCompat.getListOrEmpty(nbt, "userProgress").tagCount());
    }

    @Test
    void writeProgressOmitsPlayersNotInSubset() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 2);
        task.setUserProgress(PLAYER_B, 7);

        NBTTagCompound nbt = task.writeProgressToNBT(new NBTTagCompound(), List.of(PLAYER_C));

        assertEquals(0, NbtCompat.getListOrEmpty(nbt, "userProgress").tagCount());
    }

    @Test
    void progressRoundTripsThroughNbt() {
        CountingTask source = new CountingTask();
        source.setUserProgress(PLAYER_A, 2);
        source.setUserProgress(PLAYER_B, 7);
        NBTTagCompound nbt = source.writeProgressToNBT(new NBTTagCompound(), null);

        CountingTask loaded = new CountingTask();
        loaded.readProgressFromNBT(nbt, false);

        assertEquals(2, loaded.getUsersProgress(PLAYER_A));
        assertEquals(7, loaded.getUsersProgress(PLAYER_B));
        assertEquals(0, loaded.getUsersProgress(PLAYER_C));
    }

    @Test
    void readProgressWithoutMergeDropsExistingProgress() {
        CountingTask source = new CountingTask();
        source.setUserProgress(PLAYER_A, 2);
        NBTTagCompound nbt = source.writeProgressToNBT(new NBTTagCompound(), null);
        CountingTask target = new CountingTask();
        target.setUserProgress(PLAYER_B, 9);

        target.readProgressFromNBT(nbt, false);

        assertEquals(2, target.getUsersProgress(PLAYER_A));
        assertEquals(0, target.getUsersProgress(PLAYER_B));
    }

    @Test
    void readProgressWithMergeKeepsExistingAndAddsNewUsers() {
        CountingTask source = new CountingTask();
        source.setUserProgress(PLAYER_A, 2);
        NBTTagCompound nbt = source.writeProgressToNBT(new NBTTagCompound(), null);
        CountingTask target = new CountingTask();
        target.setUserProgress(PLAYER_B, 9);

        target.readProgressFromNBT(nbt, true);

        assertEquals(2, target.getUsersProgress(PLAYER_A));
        assertEquals(9, target.getUsersProgress(PLAYER_B));
    }

    @Test
    void malformedEntriesAreSkippedWithoutAbortingValidOnes() {
        NBTTagCompound badUuidValue = new NBTTagCompound();
        badUuidValue.setString("uuid", "not-a-uuid");
        badUuidValue.setInteger("value", 5);
        NBTTagCompound intUuid = new NBTTagCompound();
        intUuid.setTag("uuid", new NBTTagInt("", 7));
        intUuid.setInteger("value", 5);
        NBTTagCompound valid = new NBTTagCompound();
        valid.setString("uuid", PLAYER_A.toString());
        valid.setInteger("value", 4);
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagString("", "not-a-compound"));
        list.appendTag(badUuidValue);
        list.appendTag(intUuid);
        list.appendTag(valid);
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("userProgress", list);
        CountingTask task = new CountingTask();

        assertDoesNotThrow(() -> task.readProgressFromNBT(nbt, false));

        assertEquals(4, task.getUsersProgress(PLAYER_A));
        assertEquals(1, progressList(task, null).tagCount());
        assertEquals(List.of(PLAYER_A), writtenProgressUuids(task.writeProgressToNBT(new NBTTagCompound(), null)));
    }

    @Test
    void entryWhoseValueTheSubclassRejectsIsSkipped() {
        CountingTask strict = new CountingTask() {
            @Override
            public Integer readUserProgressFromNBT(NBTTagCompound nbt) {
                if (!nbt.hasKey("value")) {
                    throw new IllegalArgumentException("value missing");
                }
                return super.readUserProgressFromNBT(nbt);
            }
        };
        NBTTagCompound rejected = new NBTTagCompound();
        rejected.setString("uuid", PLAYER_A.toString());
        NBTTagCompound valid = new NBTTagCompound();
        valid.setString("uuid", PLAYER_B.toString());
        valid.setInteger("value", 6);
        NBTTagList list = new NBTTagList();
        list.appendTag(rejected);
        list.appendTag(valid);
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("userProgress", list);

        assertDoesNotThrow(() -> strict.readProgressFromNBT(nbt, false));

        assertEquals(0, strict.getUsersProgress(PLAYER_A));
        assertEquals(6, strict.getUsersProgress(PLAYER_B));
    }

    @Test
    void subclassReturningNullProgressIsIgnored() {
        CountingTask nullable = new CountingTask() {
            @Override
            public Integer readUserProgressFromNBT(NBTTagCompound nbt) {
                if (!nbt.hasKey("value")) {
                    return null;
                }
                return super.readUserProgressFromNBT(nbt);
            }
        };
        NBTTagCompound nullValued = new NBTTagCompound();
        nullValued.setString("uuid", PLAYER_A.toString());
        NBTTagCompound valid = new NBTTagCompound();
        valid.setString("uuid", PLAYER_B.toString());
        valid.setInteger("value", 6);
        NBTTagList list = new NBTTagList();
        list.appendTag(nullValued);
        list.appendTag(valid);
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("userProgress", list);

        assertDoesNotThrow(() -> nullable.readProgressFromNBT(nbt, false));

        assertEquals(0, nullable.getUsersProgress(PLAYER_A));
        assertEquals(6, nullable.getUsersProgress(PLAYER_B));
        assertEquals(List.of(PLAYER_B), writtenProgressUuids(nullable.writeProgressToNBT(new NBTTagCompound(), null)));
        assertEquals(1, progressList(nullable, null).tagCount());
    }

    @Test
    void missingProgressListIsTreatedAsEmpty() {
        CountingTask task = new CountingTask();

        assertDoesNotThrow(() -> task.readProgressFromNBT(new NBTTagCompound(), false));

        assertEquals(0, task.getUsersProgress(PLAYER_A));
        assertEquals(0, progressList(task, null).tagCount());
    }

    @Test
    void wrongTypeProgressListIsTreatedAsEmpty() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("userProgress", "junk");
        CountingTask task = new CountingTask();

        assertDoesNotThrow(() -> task.readProgressFromNBT(nbt, false));

        assertEquals(0, task.getUsersProgress(PLAYER_A));
        assertEquals(0, progressList(task, null).tagCount());
    }

    @Test
    void bulkProgressKeepsRequestOrderAndDefaultsUnknownUsersToZero() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_B, 9);

        Map<UUID, Integer> progress = task.bulkProgress(Arrays.asList(PLAYER_C, PLAYER_A, PLAYER_B));

        assertEquals(Arrays.asList(PLAYER_C, PLAYER_A, PLAYER_B), new ArrayList<>(progress.keySet()));
        assertEquals(0, progress.get(PLAYER_C));
        assertEquals(0, progress.get(PLAYER_A));
        assertEquals(9, progress.get(PLAYER_B));
    }

    @Test
    void bulkProgressReturnsIndependentMap() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 2);

        Map<UUID, Integer> progress = task.bulkProgress(List.of(PLAYER_A));
        progress.put(PLAYER_A, 99);

        assertEquals(2, task.getUsersProgress(PLAYER_A));
    }

    @Test
    void bulkProgressSkipsNullUuidsAndNullList() {
        CountingTask task = new CountingTask();
        task.setUserProgress(PLAYER_A, 2);

        Map<UUID, Integer> withNull = task.bulkProgress(Arrays.asList(PLAYER_A, null));

        assertEquals(List.of(PLAYER_A), new ArrayList<>(withNull.keySet()));
        assertEquals(2, withNull.get(PLAYER_A));
        assertTrue(task.bulkProgress(null).isEmpty());
    }

    @Test
    void setBulkProgressStoresEveryEntry() {
        CountingTask task = new CountingTask();
        Map<UUID, Integer> progress = new LinkedHashMap<>();
        progress.put(PLAYER_A, 2);
        progress.put(PLAYER_B, 7);

        task.setBulkProgress(progress);

        assertEquals(2, task.getUsersProgress(PLAYER_A));
        assertEquals(7, task.getUsersProgress(PLAYER_B));
        assertEquals(0, task.getUsersProgress(PLAYER_C));
    }

    @Test
    void setBulkProgressSkipsNullEntriesWithoutThrowing() {
        CountingTask task = new CountingTask();
        Map<UUID, Integer> progress = new LinkedHashMap<>();
        progress.put(null, 5);
        progress.put(PLAYER_A, null);
        progress.put(PLAYER_B, 7);

        assertDoesNotThrow(() -> task.setBulkProgress(progress));

        assertEquals(0, task.getUsersProgress(PLAYER_A));
        assertEquals(7, task.getUsersProgress(PLAYER_B));
        assertEquals(1, progressList(task, null).tagCount());
    }

    private static NBTTagList progressList(CountingTask task, List<UUID> users) {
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
}
