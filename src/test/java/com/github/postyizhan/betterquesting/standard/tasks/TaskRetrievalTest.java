package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskRetrieval;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskRetrievalTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";

    @Nested
    class ConfigTest {

        @Test
        void newTaskHasUpstreamFieldDefaults() {
            TaskRetrieval task = new TaskRetrieval();

            assertTrue(task.requiredItems.isEmpty());
            assertTrue(task.partialMatch);
            assertTrue(task.ignoreNBT);
            assertFalse(task.consume);
            assertFalse(task.groupDetect);
            assertFalse(task.autoConsume);
            assertFalse(task.requireOnlyOneItem);
        }

        /**
         * The field declarations say {@code partialMatch = true} / {@code ignoreNBT = true}, but
         * {@code readFromNBT} uses {@code getBoolean}, whose absent-key default is {@code false}.
         * So a freshly constructed task and a task read from an empty compound do NOT agree on
         * those two flags; upstream behaves identically (TaskRetrieval.java:46-47 vs 73-74).
         */
        @Test
        void readingEmptyCompoundYieldsEmptyListAndAllFlagsFalse() {
            TaskRetrieval task = new TaskRetrieval();

            task.readFromNBT(new NBTTagCompound());

            assertEquals(0, task.requiredItems.size());
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
            assertFalse(task.consume);
            assertFalse(task.groupDetect);
            assertFalse(task.autoConsume);
            assertFalse(task.requireOnlyOneItem);
        }

        @Test
        void taskReportsFactoryIdAndName() {
            TaskRetrieval task = new TaskRetrieval();

            assertEquals(ResourceKey.parse("bq_standard:retrieval"), task.getFactoryID());
            assertEquals("bq_standard.task.retrieval", task.getUnlocalisedName());
        }

        @Test
        void configRoundTripsThroughNbt() {
            TaskRetrieval source = new TaskRetrieval();
            source.requiredItems.add(specOf(STONE, 0, 5, ""));
            ItemTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setInteger("a", 1);
            source.requiredItems.add(tagged);
            source.partialMatch = false;
            source.ignoreNBT = false;
            source.consume = true;
            source.groupDetect = true;
            source.autoConsume = true;
            source.requireOnlyOneItem = true;

            TaskRetrieval loaded = new TaskRetrieval();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(2, loaded.requiredItems.size());
            assertEquals(STONE, loaded.requiredItems.get(0).itemId);
            assertEquals(0, loaded.requiredItems.get(0).meta);
            assertEquals(5, loaded.requiredItems.get(0).amount);
            assertEquals("", loaded.requiredItems.get(0).oreDict);
            assertEquals(LOG, loaded.requiredItems.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, loaded.requiredItems.get(1).meta);
            assertEquals(2, loaded.requiredItems.get(1).amount);
            assertEquals("logWood", loaded.requiredItems.get(1).oreDict);
            assertEquals(1, loaded.requiredItems.get(1).tags.getInteger("a"));
            assertFalse(loaded.partialMatch);
            assertFalse(loaded.ignoreNBT);
            assertTrue(loaded.consume);
            assertTrue(loaded.groupDetect);
            assertTrue(loaded.autoConsume);
            assertTrue(loaded.requireOnlyOneItem);
        }

        @Test
        void readingClearsExistingSpecsFirst() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 1, ""));

            task.readFromNBT(new NBTTagCompound());

            assertEquals(0, task.requiredItems.size());
        }

        @Test
        void nonCompoundElementsAreSkippedAndTheRestRead() {
            NBTTagList list = new NBTTagList();
            list.appendTag(new NBTTagString("", "junk"));
            list.appendTag(specOf(STONE, 0, 1, "").writeToNBT(new NBTTagCompound()));
            list.appendTag(new NBTTagInt("", 5));
            list.appendTag(specOf(LOG, 2, 3, "logWood").writeToNBT(new NBTTagCompound()));
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("requiredItems", list);
            TaskRetrieval task = new TaskRetrieval();

            task.readFromNBT(nbt);

            assertEquals(2, task.requiredItems.size());
            assertEquals(STONE, task.requiredItems.get(0).itemId);
            assertEquals(LOG, task.requiredItems.get(1).itemId);
            assertEquals(2, task.requiredItems.get(1).meta);
            assertEquals(3, task.requiredItems.get(1).amount);
        }

        @Test
        void nonListRequiredItemsKeyReadsAsEmptyList() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("requiredItems", "junk");
            TaskRetrieval task = new TaskRetrieval();

            task.readFromNBT(nbt);

            assertEquals(0, task.requiredItems.size());
        }

        @Test
        void writeToNbtAlwaysWritesListAndAllSixFlags() {
            TaskRetrieval task = new TaskRetrieval();
            task.consume = true;

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertEquals(9, NbtCompat.getTagId(written, "requiredItems"));
            assertEquals(0, NbtCompat.getListOrEmpty(written, "requiredItems").tagCount());
            assertEquals(1, NbtCompat.getTagId(written, "partialMatch"));
            assertTrue(written.getBoolean("partialMatch"));
            assertEquals(1, NbtCompat.getTagId(written, "ignoreNBT"));
            assertTrue(written.getBoolean("ignoreNBT"));
            assertEquals(1, NbtCompat.getTagId(written, "consume"));
            assertTrue(written.getBoolean("consume"));
            assertEquals(1, NbtCompat.getTagId(written, "groupDetect"));
            assertFalse(written.getBoolean("groupDetect"));
            assertEquals(1, NbtCompat.getTagId(written, "autoConsume"));
            assertFalse(written.getBoolean("autoConsume"));
            assertEquals(1, NbtCompat.getTagId(written, "requireOnlyOneItem"));
            assertFalse(written.getBoolean("requireOnlyOneItem"));
        }

        @Test
        void writeToNbtWritesOneCompoundPerSpec() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 3, 5, ""));
            task.requiredItems.add(specOf(LOG, -1, 2, "logWood"));

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            NBTTagList list = NbtCompat.getListOrEmpty(written, "requiredItems");
            assertEquals(2, list.tagCount());
            assertEquals(10, list.tagAt(0).getId());
            assertEquals(10, list.tagAt(1).getId());
            assertEquals(STONE, NbtCompat.getCompoundAt(list, 0).getString("id"));
            assertEquals(5, NbtCompat.getCompoundAt(list, 0).getInteger("Count"));
            assertEquals(3, NbtCompat.getCompoundAt(list, 0).getInteger("Damage"));
            assertEquals(LOG, NbtCompat.getCompoundAt(list, 1).getString("id"));
            assertEquals(2, NbtCompat.getCompoundAt(list, 1).getInteger("Count"));
            assertEquals("logWood", NbtCompat.getCompoundAt(list, 1).getString("OreDict"));
        }
    }

    @Nested
    class ProgressArrayTest {

        @Test
        void progressArrayLengthMatchesSpecCountAndStartsZeroed() {
            TaskRetrieval task = twoSpecTask();

            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_B));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(null));
            assertEquals(2, task.getUsersProgress(PLAYER_A).length);
        }

        @Test
        void noSpecsYieldsEmptyProgressArray() {
            TaskRetrieval task = new TaskRetrieval();

            assertEquals(0, task.getUsersProgress(PLAYER_A).length);
            assertEquals(0, task.getUsersProgress(null).length);
        }

        @Test
        void returnedArrayIsACopyNotTheStoredOne() {
            TaskRetrieval task = twoSpecTask();
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {1, 2})), false);

            int[] first = task.getUsersProgress(PLAYER_A);
            int[] second = task.getUsersProgress(PLAYER_A);

            assertArrayEquals(new int[] {1, 2}, first);
            assertNotSame(first, second);
            first[0] = 99;
            assertEquals(1, task.getUsersProgress(PLAYER_A)[0]);
        }

        @Test
        void overlongRecordIsTruncatedOnRead() {
            TaskRetrieval task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4, 5})), false);

            int[] progress = task.getUsersProgress(PLAYER_A);
            assertEquals(2, progress.length);
            assertArrayEquals(new int[] {3, 4}, progress);
        }

        @Test
        void shortRecordIsPaddedWithZeroOnRead() {
            TaskRetrieval task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3})), false);

            int[] progress = task.getUsersProgress(PLAYER_A);
            assertEquals(2, progress.length);
            assertArrayEquals(new int[] {3, 0}, progress);
        }

        @Test
        void progressIsKeptPerUser() {
            TaskRetrieval task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2})), false);

            assertArrayEquals(new int[] {3, 4}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, task.getUsersProgress(PLAYER_B));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(UUID.fromString("00000000-0000-0000-0000-00000000000c")));
        }

        @Test
        void progressRoundTripsThroughNbt() {
            TaskRetrieval source = twoSpecTask();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2})), false);

            TaskRetrieval loaded = twoSpecTask();
            loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertArrayEquals(new int[] {3, 4}, loaded.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, loaded.getUsersProgress(PLAYER_B));
        }

        @Test
        void specCountChangeMakesOldRecordReadAsZeroes() {
            TaskRetrieval task = twoSpecTask();
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4})), false);
            assertArrayEquals(new int[] {3, 4}, task.getUsersProgress(PLAYER_A));

            task.requiredItems.add(specOf(STONE, 1, 1, ""));

            assertArrayEquals(new int[] {0, 0, 0}, task.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class ProgressNbtTest {

        @Test
        void writeThenReadRestoresValues() {
            TaskRetrieval task = twoSpecTask();
            NBTTagCompound nbt = new NBTTagCompound();
            task.writeUserProgressToNBT(nbt, new int[] {3, 4});

            assertEquals(11, NbtCompat.getTagId(nbt, "data"));
            assertArrayEquals(new int[] {3, 4}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void writeCopiesTheArrayInsteadOfAliasingIt() {
            TaskRetrieval task = twoSpecTask();
            int[] progress = {3, 4};
            NBTTagCompound nbt = new NBTTagCompound();
            task.writeUserProgressToNBT(nbt, progress);
            progress[0] = 99;

            assertArrayEquals(new int[] {3, 4}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void nullProgressWritesEmptyIntArrayWithoutThrowing() {
            TaskRetrieval task = twoSpecTask();
            NBTTagCompound nbt = new NBTTagCompound();

            task.writeUserProgressToNBT(nbt, null);

            assertEquals(11, NbtCompat.getTagId(nbt, "data"));
            assertEquals(0, nbt.getIntArray("data").length);
            assertArrayEquals(new int[] {0, 0}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void legacyIntListIsRead() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("data", intList(3, 4));
            TaskRetrieval task = twoSpecTask();

            int[] progress = task.readUserProgressFromNBT(nbt);

            assertEquals(9, NbtCompat.getTagId(nbt, "data"));
            assertArrayEquals(new int[] {3, 4}, progress);
        }

        @Test
        void legacyListIsTruncatedAndPaddedToSpecCount() {
            NBTTagCompound overlong = new NBTTagCompound();
            overlong.setTag("data", intList(3, 4, 5));
            NBTTagCompound shortList = new NBTTagCompound();
            shortList.setTag("data", intList(3));
            TaskRetrieval task = twoSpecTask();

            assertArrayEquals(new int[] {3, 4}, task.readUserProgressFromNBT(overlong));
            assertArrayEquals(new int[] {3, 0}, task.readUserProgressFromNBT(shortList));
        }

        @Test
        void legacyListNonNumericElementsReadAsZero() {
            NBTTagList list = new NBTTagList();
            list.appendTag(new NBTTagInt("", 3));
            list.appendTag(new NBTTagString("", "junk"));
            NBTTagCompound inner = new NBTTagCompound();
            inner.setInteger("value", 9);
            list.appendTag(inner);
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("data", list);
            TaskRetrieval task = twoSpecTask();

            assertArrayEquals(new int[] {3, 0}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void missingDataKeyReadsAsZeroes() {
            assertArrayEquals(new int[] {0, 0}, twoSpecTask().readUserProgressFromNBT(new NBTTagCompound()));
        }

        @Test
        void stringDataKeyReadsAsZeroesWithoutThrowing() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("data", "junk");
            TaskRetrieval task = twoSpecTask();

            int[] progress = task.readUserProgressFromNBT(nbt);

            assertArrayEquals(new int[] {0, 0}, progress);
        }

        @Test
        void emptyIntArrayReadsAsZeroes() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setIntArray("data", new int[0]);

            assertArrayEquals(new int[] {0, 0}, twoSpecTask().readUserProgressFromNBT(nbt));
        }

        @Test
        void legacyProgressSurvivesFullWriteReadCycle() {
            TaskRetrieval legacy = twoSpecTask();
            legacy.readProgressFromNBT(progressNbt(legacyEntry(PLAYER_A, 3, 4)), false);
            assertArrayEquals(new int[] {3, 4}, legacy.getUsersProgress(PLAYER_A));

            TaskRetrieval loaded = twoSpecTask();
            loaded.readProgressFromNBT(legacy.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertArrayEquals(new int[] {3, 4}, loaded.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class IsSatisfiedTest {

        @Test
        void allSpecsAtAmountIsSatisfied() {
            TaskRetrieval task = threeSpecAmountTask(2, 3, 1);

            assertTrue(task.isSatisfied(new int[] {2, 3, 1}));
            assertTrue(task.isSatisfied(new int[] {5, 9, 1}));
        }

        @Test
        void anySpecShortIsNotSatisfiedWhenRequireOnlyOneItemIsFalse() {
            TaskRetrieval task = threeSpecAmountTask(2, 3, 1);

            assertFalse(task.isSatisfied(new int[] {2, 2, 1}));
            assertFalse(task.isSatisfied(new int[] {1, 3, 1}));
            assertFalse(task.isSatisfied(new int[] {2, 3, 0}));
            assertFalse(task.isSatisfied(new int[] {0, 0, 0}));
        }

        @Test
        void boundaryIsInclusive() {
            TaskRetrieval task = singleSpecAmountTask(3);

            assertFalse(task.isSatisfied(new int[] {2}));
            assertTrue(task.isSatisfied(new int[] {3}));
            assertTrue(task.isSatisfied(new int[] {4}));
        }

        @Test
        void anySpecAtAmountSatisfiesWhenRequireOnlyOneItemIsTrue() {
            TaskRetrieval task = threeSpecAmountTask(2, 3, 1);
            task.requireOnlyOneItem = true;

            assertTrue(task.isSatisfied(new int[] {2, 0, 0}));
            assertTrue(task.isSatisfied(new int[] {0, 3, 0}));
            assertTrue(task.isSatisfied(new int[] {0, 0, 1}));
            assertTrue(task.isSatisfied(new int[] {2, 3, 1}));
        }

        @Test
        void noSpecAtAmountIsNotSatisfiedWhenRequireOnlyOneItemIsTrue() {
            TaskRetrieval task = threeSpecAmountTask(2, 3, 1);
            task.requireOnlyOneItem = true;

            assertFalse(task.isSatisfied(new int[] {1, 2, 0}));
        }

        @Test
        void emptySpecListSatisfiedOnlyWhenRequireOnlyOneItemIsFalse() {
            TaskRetrieval task = new TaskRetrieval();

            assertTrue(task.isSatisfied(new int[0]));

            task.requireOnlyOneItem = true;
            assertFalse(task.isSatisfied(new int[0]));
        }

        @Test
        void nullProgressIsNeverSatisfied() {
            assertFalse(threeSpecAmountTask(2, 3, 1).isSatisfied(null));

            TaskRetrieval anyOf = threeSpecAmountTask(2, 3, 1);
            anyOf.requireOnlyOneItem = true;
            assertFalse(anyOf.isSatisfied(null));
        }

        @Test
        void lengthMismatchIsNeverSatisfied() {
            TaskRetrieval task = threeSpecAmountTask(2, 3, 1);
            int[] allFull = {2, 3};

            assertFalse(task.isSatisfied(allFull));
            assertFalse(task.isSatisfied(new int[] {2, 3, 1, 4}));

            task.requireOnlyOneItem = true;
            assertFalse(task.isSatisfied(allFull));
            assertFalse(task.isSatisfied(new int[] {2, 3, 1, 4}));
        }

        @Test
        void zeroAmountSpecIsSatisfiedByZero() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 0, ""));

            assertTrue(task.isSatisfied(new int[] {0}));
        }

        @Test
        void satisfiedAgreesWithFirstUnfilledSequence() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 2, ""));
            task.requiredItems.add(specOf(LOG, 0, 1, ""));
            int[] progress = new int[2];

            assertFalse(task.isSatisfied(progress));
            int index = task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, progress);
            assertEquals(0, index);
            progress[index]++;
            assertFalse(task.isSatisfied(progress));
            index = task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, progress);
            assertEquals(0, index);
            progress[index]++;
            assertFalse(task.isSatisfied(progress));
            index = task.firstUnfilledMatchingIndex(LOG, 0, false, false, null, progress);
            assertEquals(1, index);
            progress[index]++;

            assertArrayEquals(new int[] {2, 1}, progress);
            assertTrue(task.isSatisfied(progress));
        }
    }

    @Nested
    class MatchesRequiredTest {

        @Test
        void sameIdAndMetaMatches() {
            TaskRetrieval task = twoSpecTask();

            assertTrue(task.matchesRequired(0, STONE, 0, false, false, null));
            assertFalse(task.matchesRequired(0, LOG, 0, false, false, null));
            assertTrue(task.matchesRequired(1, LOG, 5, false, true, null));
        }

        @Test
        void differentMetaIsRejectedWhenNotDamageable() {
            TaskRetrieval task = exactMetaTask();

            assertTrue(task.matchesRequired(0, STONE, 3, false, false, null));
            assertFalse(task.matchesRequired(0, STONE, 2, false, false, null));
        }

        @Test
        void damageableTargetIgnoresMeta() {
            TaskRetrieval task = exactMetaTask();

            assertTrue(task.matchesRequired(0, STONE, 9, true, false, null));
        }

        @Test
        void outOfRangeIndexMatchesNothing() {
            TaskRetrieval task = twoSpecTask();

            assertFalse(task.matchesRequired(-1, STONE, 0, false, false, null));
            assertFalse(task.matchesRequired(2, STONE, 0, false, false, null));
            assertFalse(task.matchesRequired(Integer.MAX_VALUE, STONE, 0, false, false, null));
        }

        @Test
        void declaredOreDictMatchesThroughOreBranchOrIdAndMetaBranch() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 3, 1, "logWood"));

            assertTrue(task.matchesRequired(0, LOG, 9, false, true, null));
            assertTrue(task.matchesRequired(0, STONE, 3, false, true, null));
            assertFalse(task.matchesRequired(0, LOG, 9, false, false, null));
            assertTrue(task.matchesRequired(0, STONE, 3, false, false, null));
        }

        @Test
        void oreDictSpecWithDifferentIdDoesNotMatchWhenOreDictDoesNotMatch() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 3, 1, "logWood"));

            assertFalse(task.matchesRequired(0, LOG, 9, false, false, null));
        }

        @Test
        void oreDictSpecWithDifferentIdMatchesWhenOreDictMatches() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 3, 1, "logWood"));

            assertTrue(task.matchesRequired(0, LOG, 9, false, true, null));
        }

        @Test
        void undeclaredOreDictIgnoresCallerOreDictMatch() {
            TaskRetrieval task = twoSpecTask();

            assertFalse(task.matchesRequired(0, LOG, 0, false, true, null));
            assertTrue(task.matchesRequired(0, STONE, 0, false, true, null));
        }

        @Test
        void nbtIsIgnoredWhileIgnoreNbtIsTrue() {
            TaskRetrieval task = new TaskRetrieval();
            ItemTypeSpec spec = specOf(STONE, 0, 1, "");
            spec.tags.setInteger("a", 1);
            task.requiredItems.add(spec);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertTrue(task.ignoreNBT);
            assertTrue(task.matchesRequired(0, STONE, 0, false, false, candidate));
        }

        @Test
        void nbtMismatchRejectsIdBranchWhenIgnoreNbtIsFalse() {
            TaskRetrieval task = new TaskRetrieval();
            ItemTypeSpec spec = specOf(STONE, 0, 1, "");
            spec.tags.setInteger("a", 1);
            task.requiredItems.add(spec);
            task.ignoreNBT = false;
            NBTTagCompound mismatch = new NBTTagCompound();
            mismatch.setInteger("a", 2);
            NBTTagCompound match = new NBTTagCompound();
            match.setInteger("a", 1);

            assertFalse(task.matchesRequired(0, STONE, 0, false, false, mismatch));
            assertTrue(task.matchesRequired(0, STONE, 0, false, false, match));
        }

        @Test
        void nbtMismatchRejectsOreBranchWhenIgnoreNbtIsFalse() {
            TaskRetrieval task = new TaskRetrieval();
            ItemTypeSpec spec = specOf("", 0, 1, "logWood");
            spec.tags.setInteger("a", 1);
            task.requiredItems.add(spec);
            task.ignoreNBT = false;
            NBTTagCompound mismatch = new NBTTagCompound();
            mismatch.setInteger("a", 2);

            assertFalse(task.matchesRequired(0, LOG, 0, false, true, mismatch));
        }
    }

    @Nested
    class FirstUnfilledMatchingIndexTest {

        @Test
        void returnsFirstMatchingUnfilledSpec() {
            TaskRetrieval task = twoSpecTask();

            assertEquals(0, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0, 0}));
            assertEquals(1, task.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {0, 0}));
        }

        @Test
        void fullSpecIsSkippedInFavourOfLaterMatchingSpec() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 1, ""));
            task.requiredItems.add(specOf(STONE, 0, 2, ""));
            task.requiredItems.add(specOf(LOG, 0, 1, ""));

            assertEquals(1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {1, 1, 0}));
            assertEquals(1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {1, 0, 0}));
            assertEquals(2, task.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {1, 0, 0}));
        }

        @Test
        void allMatchingSpecsFullReturnsMinusOne() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 1, ""));
            task.requiredItems.add(specOf(STONE, 0, 2, ""));

            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {1, 2}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {5, 5}));
        }

        @Test
        void nonMatchingItemReturnsMinusOne() {
            TaskRetrieval task = twoSpecTask();

            assertEquals(-1, task.firstUnfilledMatchingIndex("minecraft:dirt", 0, false, false, null, new int[] {0, 0}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {1, 0}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(null, 0, false, false, null, new int[] {0, 0}));
        }

        @Test
        void declaredOreDictSpecMatchesThroughOreBranchOrIdAndMetaBranch() {
            TaskRetrieval task = twoSpecTask();

            assertEquals(1, task.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {0, 0}));
            assertEquals(1, task.firstUnfilledMatchingIndex(LOG, 0, false, false, null, new int[] {0, 0}));
        }

        @Test
        void nullProgressReturnsMinusOne() {
            assertEquals(-1, twoSpecTask().firstUnfilledMatchingIndex(STONE, 0, false, false, null, null));
        }

        @Test
        void lengthMismatchReturnsMinusOne() {
            TaskRetrieval task = twoSpecTask();

            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0, 0, 0}));
        }

        @Test
        void emptySpecListReturnsMinusOne() {
            assertEquals(-1, new TaskRetrieval().firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[0]));
        }

        @Test
        void zeroAmountSpecIsNeverUnfilled() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 0, ""));

            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0}));
        }
    }

    @Nested
    class ApplyItemTest {

        @Test
        void singleSpecTakesWhatIsAvailableThenOnlyWhatIsMissing() {
            TaskRetrieval task = singleSpecAmountTask(3);

            assertEquals(2, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 2));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertEquals(1, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 5));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));

            assertEquals(0, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 5));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void oneStackFeedsBothSpecsMatchingTheSameItem() {
            TaskRetrieval task = sameItemTwoSpecTask(2, 3);

            assertEquals(5, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void leftoverAfterAnEarlierSpecGoesToTheNextOpenSpec() {
            TaskRetrieval task = sameItemTwoSpecTask(2, 3);

            assertEquals(3, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 3));
            assertArrayEquals(new int[] {2, 1}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertEquals(2, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void onlyMatchingSpecIsFed() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 2, ""));
            task.requiredItems.add(specOf(LOG, 0, 3, ""));

            assertEquals(2, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertEquals(0, task.applyItem(PLAYER_A, "minecraft:dirt", 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void zeroOrNegativeAvailableCountsNothing() {
            TaskRetrieval task = singleSpecAmountTask(3);

            assertEquals(0, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 0));
            assertEquals(0, task.applyItem(PLAYER_A, STONE, 0, false, false, null, -5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
            assertEquals(0, userProgressEntryCount(task));
        }

        @Test
        void nullPlayerCountsNothing() {
            TaskRetrieval task = singleSpecAmountTask(3);

            assertEquals(0, task.applyItem(null, STONE, 0, false, false, null, 5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertEquals(0, userProgressEntryCount(task));
        }

        @Test
        void completedPlayerCountsNothing() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 2, ""));
            task.requiredItems.add(specOf(LOG, 0, 3, ""));
            task.requireOnlyOneItem = true;
            assertEquals(2, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertTrue(task.isComplete(PLAYER_A));

            assertEquals(0, task.applyItem(PLAYER_A, LOG, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 0}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void requireOnlyOneItemCompletesOnceOneSpecIsFull() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 2, ""));
            task.requiredItems.add(specOf(LOG, 0, 3, ""));
            task.requireOnlyOneItem = true;

            assertTrue(task.isSatisfied(new int[] {2, 0}));

            assertEquals(2, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 0}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void requireOnlyOneItemStillFeedsSpecsInListOrder() {
            TaskRetrieval task = sameItemTwoSpecTask(2, 3);
            task.requireOnlyOneItem = true;

            assertEquals(5, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void progressIsKeptPerPlayer() {
            TaskRetrieval task = singleSpecAmountTask(3);

            assertEquals(3, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));

            assertEquals(2, task.applyItem(PLAYER_B, STONE, 0, false, false, null, 2));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void oreDictBranchCountsWhenCallerReportsMatch() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf("", 0, 2, "logWood"));

            assertEquals(0, task.applyItem(PLAYER_A, LOG, 0, false, false, null, 10));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));

            assertEquals(2, task.applyItem(PLAYER_A, LOG, 0, false, true, null, 10));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void metaIsIgnoredOnlyForDamageableTarget() {
            TaskRetrieval task = exactMetaTask();

            assertEquals(0, task.applyItem(PLAYER_A, STONE, 9, false, false, null, 10));
            assertEquals(1, task.applyItem(PLAYER_A, STONE, 9, true, false, null, 10));
            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void nbtMismatchCountsNothingWhenNbtIsChecked() {
            TaskRetrieval task = new TaskRetrieval();
            ItemTypeSpec spec = specOf(STONE, 0, 1, "");
            spec.tags.setInteger("a", 1);
            task.requiredItems.add(spec);
            task.ignoreNBT = false;
            NBTTagCompound mismatch = new NBTTagCompound();
            mismatch.setInteger("a", 2);

            assertEquals(0, task.applyItem(PLAYER_A, STONE, 0, false, false, mismatch, 10));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertEquals(0, userProgressEntryCount(task));

            assertEquals(1, task.applyItem(PLAYER_A, STONE, 0, false, false, spec.tags, 10));
            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void consumeFlagDoesNotChangeCounting() {
            TaskRetrieval task = sameItemTwoSpecTask(2, 3);
            task.consume = true;

            assertEquals(3, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 3));
            assertArrayEquals(new int[] {2, 1}, task.getUsersProgress(PLAYER_A));
            assertEquals(2, task.applyItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesRetrievalRegistryName() {
            assertEquals("bq_standard:retrieval", FactoryTaskRetrieval.INSTANCE.getRegistryName().toString());
        }

        @Test
        void factoryCreatesRetrievalTasks() {
            TaskRetrieval task = FactoryTaskRetrieval.INSTANCE.createNew();

            assertTrue(task instanceof TaskRetrieval);
            assertTrue(task.requiredItems.isEmpty());
            assertTrue(task.partialMatch);
            assertTrue(task.ignoreNBT);
            assertNotSame(FactoryTaskRetrieval.INSTANCE.createNew(), FactoryTaskRetrieval.INSTANCE.createNew());
        }

        @Test
        void factoryLoadsTaskFromEmptyData() {
            TaskRetrieval task = FactoryTaskRetrieval.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(task instanceof TaskRetrieval);
            assertEquals(0, task.requiredItems.size());
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
        }

        @Test
        void factoryRebuildsTwoSpecConfig() {
            NBTTagCompound nbt = new TaskRetrieval().writeToNBT(new NBTTagCompound());
            NBTTagList list = new NBTTagList();
            list.appendTag(specOf(STONE, 3, 5, "").writeToNBT(new NBTTagCompound()));
            list.appendTag(specOf(LOG, -1, 2, "logWood").writeToNBT(new NBTTagCompound()));
            nbt.setTag("requiredItems", list);
            nbt.setBoolean("consume", true);

            TaskRetrieval task = FactoryTaskRetrieval.INSTANCE.loadFromData(nbt);

            assertEquals(2, task.requiredItems.size());
            assertEquals(STONE, task.requiredItems.get(0).itemId);
            assertEquals(3, task.requiredItems.get(0).meta);
            assertEquals(5, task.requiredItems.get(0).amount);
            assertEquals(LOG, task.requiredItems.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, task.requiredItems.get(1).meta);
            assertEquals(2, task.requiredItems.get(1).amount);
            assertEquals("logWood", task.requiredItems.get(1).oreDict);
            assertTrue(task.consume);
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void registrationIsIdempotent() {
            StandardTaskFactories.register();
            StandardTaskFactories.register();
            StandardTaskFactories.register();

            assertEquals(1, countRegistrations("bq_standard:retrieval"));
            assertEquals(1, countRegistrations("bq_standard:block_break"));
            assertEquals(1, countRegistrations("bq_standard:interact_item"));
        }

        @Test
        void registryHoldsRetrievalFactory() {
            StandardTaskFactories.register();

            assertSame(FactoryTaskRetrieval.INSTANCE, TaskRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:retrieval")));
            assertTrue(TaskRegistry.INSTANCE.getAll().contains(FactoryTaskRetrieval.INSTANCE));
        }

        @Test
        void registryCreatesRetrievalTaskById() {
            StandardTaskFactories.register();

            Object task = TaskRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:retrieval"));

            assertTrue(task instanceof TaskRetrieval);
            assertEquals(FactoryTaskRetrieval.INSTANCE.getRegistryName(), ((TaskRetrieval) task).getFactoryID());
        }
    }

    private static ItemTypeSpec specOf(String itemId, int meta, int amount, String oreDict) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        spec.meta = meta;
        spec.amount = amount;
        spec.oreDict = oreDict;
        return spec;
    }

    private static TaskRetrieval twoSpecTask() {
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(specOf(STONE, 0, 1, ""));
        task.requiredItems.add(specOf(LOG, 0, 1, "logWood"));
        return task;
    }

    private static TaskRetrieval exactMetaTask() {
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(specOf(STONE, 3, 1, ""));
        return task;
    }

    private static TaskRetrieval singleSpecAmountTask(int amount) {
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(specOf(STONE, 0, amount, ""));
        return task;
    }

    private static TaskRetrieval sameItemTwoSpecTask(int first, int second) {
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(specOf(STONE, 0, first, ""));
        task.requiredItems.add(specOf(STONE, 0, second, ""));
        return task;
    }

    private static TaskRetrieval threeSpecAmountTask(int first, int second, int third) {
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(specOf(STONE, 0, first, ""));
        task.requiredItems.add(specOf(LOG, 0, second, ""));
        task.requiredItems.add(specOf("minecraft:iron_ingot", 0, third, ""));
        return task;
    }

    private static NBTTagList intList(int... values) {
        NBTTagList list = new NBTTagList();
        for (int value : values) {
            list.appendTag(new NBTTagInt("", value));
        }
        return list;
    }

    private static NBTTagCompound entry(UUID uuid, int[] progress) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        entry.setIntArray("data", progress);
        return entry;
    }

    private static NBTTagCompound legacyEntry(UUID uuid, int... values) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        entry.setTag("data", intList(values));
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

    private static int userProgressEntryCount(TaskRetrieval task) {
        return NbtCompat.getListOrEmpty(task.writeProgressToNBT(new NBTTagCompound(), null), "userProgress").tagCount();
    }

    private static long countRegistrations(String registryName) {
        ResourceKey id = ResourceKey.parse(registryName);
        return TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> id.equals(factory.getRegistryName()))
            .count();
    }

    @Nested
    class SubmitTest {

        @Test
        void consumeDisabledNeverTakesAnything() {
            TaskRetrieval task = singleSpecAmountTask(3);
            task.consume = false;

            assertEquals(0, task.submitItem(PLAYER_A, STONE, 0, false, false, null, 5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void consumeEnabledDelegatesToTheDetector() {
            TaskRetrieval task = singleSpecAmountTask(3);
            task.consume = true;

            assertEquals(2, task.submitItem(PLAYER_A, STONE, 0, false, false, null, 2));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));

            assertEquals(1, task.submitItem(PLAYER_A, STONE, 0, false, false, null, 5));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void completeTaskConsumesNothingMore() {
            TaskRetrieval task = singleSpecAmountTask(1);
            task.consume = true;
            task.applyItem(PLAYER_A, STONE, 0, false, false, null, 1);
            assertTrue(task.isComplete(PLAYER_A), "precondition: the task is already complete");

            assertEquals(0, task.submitItem(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void nullPlayerAndEmptyStackConsumeNothing() {
            TaskRetrieval task = singleSpecAmountTask(3);
            task.consume = true;

            assertEquals(0, task.submitItem(null, STONE, 0, false, false, null, 5));
            assertEquals(0, task.submitItem(PLAYER_A, STONE, 0, false, false, null, 0));
            assertEquals(0, task.submitItem(PLAYER_A, STONE, 0, false, false, null, -1));
            assertEquals(0, task.submitItem(PLAYER_A, null, 0, false, false, null, 5));
            assertEquals(0, task.submitItem(PLAYER_A, "minecraft:dirt", 0, false, false, null, 5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class RetrieveItemsTest {

        @Test
        void consumeDisabledCountsMatchingItemsAndReturnsTheCountedAmount() {
            TaskRetrieval task = singleSpecAmountTask(5);
            task.consume = false;

            assertEquals(3, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 3));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertEquals(2, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 4));
            assertArrayEquals(new int[] {5}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void countsItemsAndStopsCountingOnceComplete() {
            TaskRetrieval task = singleSpecAmountTask(3);
            task.consume = false;

            assertEquals(3, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 3));
            assertTrue(task.isComplete(PLAYER_A));

            assertEquals(0, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 3));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void consumeEnabledNeverCountsAnything() {
            TaskRetrieval task = singleSpecAmountTask(3);
            task.consume = true;

            assertEquals(0, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void consumeEnabledDoesNotCountEvenForAnUnrelatedItemOrAnotherPlayer() {
            TaskRetrieval task = singleSpecAmountTask(3);
            task.consume = true;

            assertEquals(0, task.retrieveItems(PLAYER_B, STONE, 0, false, false, null, 5));
            assertEquals(0, task.retrieveItems(PLAYER_A, "minecraft:dirt", 0, false, false, null, 5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_B));
            assertEquals(0, userProgressEntryCount(task));
        }

        @Test
        void consumeGateIsTheMirrorImageOfSubmitItem() {
            TaskRetrieval task = singleSpecAmountTask(4);
            task.consume = false;
            assertEquals(0, task.submitItem(PLAYER_A, STONE, 0, false, false, null, 2));
            assertEquals(2, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 2));

            task.consume = true;
            assertEquals(2, task.submitItem(PLAYER_A, STONE, 0, false, false, null, 2));
            assertEquals(0, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 2));

            assertArrayEquals(new int[] {4}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void completeTaskCountsNothingMore() {
            TaskRetrieval task = singleSpecAmountTask(1);
            task.consume = false;
            assertEquals(1, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 1));
            assertTrue(task.isComplete(PLAYER_A), "precondition: the task is already complete");

            assertEquals(0, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void completionOfOnePlayerDoesNotStopAnother() {
            TaskRetrieval task = singleSpecAmountTask(1);
            task.consume = false;
            task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 1);
            assertTrue(task.isComplete(PLAYER_A));

            assertEquals(1, task.retrieveItems(PLAYER_B, STONE, 0, false, false, null, 1));
            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_B));
            assertTrue(task.isComplete(PLAYER_B));
        }

        @Test
        void availableCapsWhatIsCounted() {
            TaskRetrieval task = singleSpecAmountTask(10);
            task.consume = false;

            assertEquals(4, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 4));
            assertArrayEquals(new int[] {4}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void oneStackFeedsBothSpecsMatchingTheSameItem() {
            TaskRetrieval task = sameItemTwoSpecTask(2, 3);
            task.consume = false;

            assertEquals(5, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void leftoverAfterAnEarlierSpecGoesToTheNextOpenSpec() {
            TaskRetrieval task = sameItemTwoSpecTask(2, 3);
            task.consume = false;

            assertEquals(3, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 3));
            assertArrayEquals(new int[] {2, 1}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertEquals(2, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void onlyMatchingSpecIsFed() {
            TaskRetrieval task = new TaskRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 2, ""));
            task.requiredItems.add(specOf(LOG, 0, 3, ""));
            task.consume = false;

            assertEquals(2, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertEquals(3, task.retrieveItems(PLAYER_A, LOG, 0, false, false, null, 4));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void agreesWithApplyItemForTheSameInputs() {
            TaskRetrieval task = singleSpecAmountTask(6);
            task.consume = false;

            assertEquals(task.applyItem(PLAYER_A, STONE, 0, false, false, null, 2),
                task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 2));
            assertArrayEquals(new int[] {4}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void nullPlayerAndEmptyStackCountNothing() {
            TaskRetrieval task = singleSpecAmountTask(3);
            task.consume = false;

            assertEquals(0, task.retrieveItems(null, STONE, 0, false, false, null, 5));
            assertEquals(0, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, 0));
            assertEquals(0, task.retrieveItems(PLAYER_A, STONE, 0, false, false, null, -1));
            assertEquals(0, task.retrieveItems(PLAYER_A, null, 0, false, false, null, 5));
            assertEquals(0, task.retrieveItems(PLAYER_A, "minecraft:dirt", 0, false, false, null, 5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertEquals(0, userProgressEntryCount(task));
        }
    }
}
