package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskProgressableBase;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Write-subset and merge semantics of {@link TaskProgressableBase#writeProgressToNBT} /
 * {@link TaskProgressableBase#readProgressFromNBT}, exercised through four concrete task types.
 *
 * <p>{@code setUserProgress} is {@code protected} and these tests are not subclasses, so progress
 * is seeded through the persistence path with hand-built compounds. Written values are read back
 * with {@code getIntArray} / {@code getLong} directly rather than through the task, so the value
 * assertions do not depend on the code under test.
 */
class ProgressMergeTest {

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID MARIE = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";

    /**
     * Shared contract. {@code getUsersProgress} yields the zero value for a player without a
     * record, so "cleared" and "stored zero" are told apart through the uuid set that a full
     * write emits, never through {@code getUsersProgress} alone.
     */
    abstract static class ProgressContract<T> {

        abstract TaskProgressableBase<T> newTask();

        abstract T aliceValue();

        abstract T marieValue();

        abstract T aliceNewValue();

        abstract void putValue(NBTTagCompound entry, T value);

        abstract T readValue(NBTTagCompound entry);

        abstract void assertValue(T expected, T actual);

        NBTTagCompound entry(UUID uuid, T value) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("uuid", uuid.toString());
            putValue(entry, value);
            return entry;
        }

        NBTTagCompound progressNbt(NBTTagCompound... entries) {
            NBTTagList list = new NBTTagList();
            for (NBTTagCompound entry : entries) {
                list.appendTag(entry);
            }
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("userProgress", list);
            return nbt;
        }

        NBTTagCompound emptyProgressNbt() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("userProgress", new NBTTagList());
            return nbt;
        }

        static List<UUID> writtenUuids(NBTTagCompound nbt) {
            NBTTagList list = NbtCompat.getListOrEmpty(nbt, "userProgress");
            List<UUID> uuids = new ArrayList<>();
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = NbtCompat.getCompoundAt(list, i);
                assertNotNull(entry, "userProgress element " + i + " is not a compound");
                assertEquals(8, NbtCompat.getTagId(entry, "uuid"));
                uuids.add(UUID.fromString(entry.getString("uuid")));
            }
            return uuids;
        }

        T writtenValue(NBTTagCompound nbt, UUID uuid) {
            NBTTagList list = NbtCompat.getListOrEmpty(nbt, "userProgress");
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = NbtCompat.getCompoundAt(list, i);
                assertNotNull(entry);
                if (uuid.toString().equals(entry.getString("uuid"))) {
                    return readValue(entry);
                }
            }
            return null;
        }

        TaskProgressableBase<T> taskWithAliceAndMarie() {
            TaskProgressableBase<T> task = newTask();
            task.readProgressFromNBT(progressNbt(entry(ALICE, aliceValue()), entry(MARIE, marieValue())), false);
            assertValue(aliceValue(), task.getUsersProgress(ALICE));
            assertValue(marieValue(), task.getUsersProgress(MARIE));
            return task;
        }

        @Test
        void writeSubsetEmitsOnlyListedPlayerAndNullEmitsEveryone() {
            TaskProgressableBase<T> task = taskWithAliceAndMarie();

            NBTTagCompound onlyAlice = task.writeProgressToNBT(new NBTTagCompound(), List.of(ALICE));
            assertEquals(1, writtenUuids(onlyAlice).size());
            assertEquals(Set.of(ALICE), Set.copyOf(writtenUuids(onlyAlice)));
            assertValue(aliceValue(), writtenValue(onlyAlice, ALICE));

            NBTTagCompound everyone = task.writeProgressToNBT(new NBTTagCompound(), null);
            assertEquals(2, writtenUuids(everyone).size());
            assertEquals(Set.of(ALICE, MARIE), Set.copyOf(writtenUuids(everyone)));
            assertValue(aliceValue(), writtenValue(everyone, ALICE));
            assertValue(marieValue(), writtenValue(everyone, MARIE));
        }

        @Test
        void mergeLayersOtherPlayerOntoExistingProgress() {
            TaskProgressableBase<T> task = newTask();
            task.readProgressFromNBT(progressNbt(entry(ALICE, aliceValue())), false);
            assertValue(aliceValue(), task.getUsersProgress(ALICE));

            task.readProgressFromNBT(progressNbt(entry(MARIE, marieValue())), true);

            assertValue(aliceValue(), task.getUsersProgress(ALICE));
            assertValue(marieValue(), task.getUsersProgress(MARIE));
            NBTTagCompound written = task.writeProgressToNBT(new NBTTagCompound(), null);
            assertEquals(2, writtenUuids(written).size());
            assertEquals(Set.of(ALICE, MARIE), Set.copyOf(writtenUuids(written)));
            assertValue(aliceValue(), writtenValue(written, ALICE));
            assertValue(marieValue(), writtenValue(written, MARIE));
        }

        @Test
        void nonMergeReplacesExistingProgress() {
            TaskProgressableBase<T> task = newTask();
            task.readProgressFromNBT(progressNbt(entry(ALICE, aliceValue())), false);
            assertValue(aliceValue(), task.getUsersProgress(ALICE));

            task.readProgressFromNBT(progressNbt(entry(MARIE, marieValue())), false);

            assertValue(marieValue(), task.getUsersProgress(MARIE));
            NBTTagCompound written = task.writeProgressToNBT(new NBTTagCompound(), null);
            assertEquals(1, writtenUuids(written).size());
            assertEquals(Set.of(MARIE), Set.copyOf(writtenUuids(written)));
            assertNull(writtenValue(written, ALICE));
        }

        @Test
        void mergingSamePlayerAgainReplacesInsteadOfAccumulating() {
            TaskProgressableBase<T> task = taskWithAliceAndMarie();

            task.readProgressFromNBT(progressNbt(entry(ALICE, aliceNewValue())), true);

            assertValue(aliceNewValue(), task.getUsersProgress(ALICE));
            assertValue(marieValue(), task.getUsersProgress(MARIE));
            NBTTagCompound written = task.writeProgressToNBT(new NBTTagCompound(), null);
            assertEquals(2, writtenUuids(written).size());
            assertEquals(Set.of(ALICE, MARIE), Set.copyOf(writtenUuids(written)));
            assertValue(aliceNewValue(), writtenValue(written, ALICE));
            assertValue(marieValue(), writtenValue(written, MARIE));
        }

        @Test
        void emptyProgressListKeepsStateOnMergeAndClearsOnReplace() {
            TaskProgressableBase<T> merged = taskWithAliceAndMarie();

            merged.readProgressFromNBT(emptyProgressNbt(), true);

            assertValue(aliceValue(), merged.getUsersProgress(ALICE));
            assertValue(marieValue(), merged.getUsersProgress(MARIE));
            NBTTagCompound mergedWritten = merged.writeProgressToNBT(new NBTTagCompound(), null);
            assertEquals(2, writtenUuids(mergedWritten).size());
            assertEquals(Set.of(ALICE, MARIE), Set.copyOf(writtenUuids(mergedWritten)));

            TaskProgressableBase<T> replaced = taskWithAliceAndMarie();

            replaced.readProgressFromNBT(emptyProgressNbt(), false);

            assertEquals(List.of(), writtenUuids(replaced.writeProgressToNBT(new NBTTagCompound(), null)));
        }
    }

    abstract static class IntArrayContract extends ProgressContract<int[]> {

        @Override
        int[] aliceValue() {
            return new int[] {2, 1};
        }

        @Override
        int[] marieValue() {
            return new int[] {0, 3};
        }

        @Override
        int[] aliceNewValue() {
            return new int[] {7, 5};
        }

        @Override
        void putValue(NBTTagCompound entry, int[] value) {
            entry.setIntArray("data", value);
        }

        @Override
        int[] readValue(NBTTagCompound entry) {
            assertEquals(11, NbtCompat.getTagId(entry, "data"));
            return entry.getIntArray("data");
        }

        @Override
        void assertValue(int[] expected, int[] actual) {
            assertArrayEquals(expected, actual);
        }

        static ItemTypeSpec itemSpec(String itemId) {
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.itemId = itemId;
            return spec;
        }
    }

    @Nested
    class BlockBreak extends IntArrayContract {

        @Override
        TaskBlockBreak newTask() {
            TaskBlockBreak task = new TaskBlockBreak();
            task.blockTypes.clear();
            BlockTypeSpec stone = new BlockTypeSpec();
            stone.blockId = STONE;
            task.blockTypes.add(stone);
            BlockTypeSpec log = new BlockTypeSpec();
            log.blockId = LOG;
            task.blockTypes.add(log);
            assertEquals(List.of(STONE, LOG), List.of(task.blockTypes.get(0).blockId, task.blockTypes.get(1).blockId));
            return task;
        }
    }

    @Nested
    class Retrieval extends IntArrayContract {

        @Override
        TaskRetrieval newTask() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(itemSpec(STONE));
            task.requiredItems.add(itemSpec(LOG));
            assertEquals(2, task.requiredItems.size());
            return task;
        }
    }

    @Nested
    class Crafting extends IntArrayContract {

        @Override
        TaskCrafting newTask() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(itemSpec(STONE));
            task.requiredItems.add(itemSpec(LOG));
            assertEquals(2, task.requiredItems.size());
            return task;
        }
    }

    @Nested
    class XP extends ProgressContract<Long> {

        @Override
        TaskXP newTask() {
            return new TaskXP();
        }

        @Override
        Long aliceValue() {
            return 123L;
        }

        @Override
        Long marieValue() {
            return 456L;
        }

        @Override
        Long aliceNewValue() {
            return 789L;
        }

        @Override
        void putValue(NBTTagCompound entry, Long value) {
            entry.setLong("value", value);
        }

        @Override
        Long readValue(NBTTagCompound entry) {
            assertEquals(4, NbtCompat.getTagId(entry, "value"));
            return entry.getLong("value");
        }

        @Override
        void assertValue(Long expected, Long actual) {
            assertEquals(expected, actual);
        }
    }
}
