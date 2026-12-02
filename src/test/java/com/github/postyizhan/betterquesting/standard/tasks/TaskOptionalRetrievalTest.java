package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskRetrieval;
import java.util.Collections;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskOptionalRetrievalTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID PLAYER_C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";
    private static final ResourceKey OPTIONAL_ID = ResourceKey.parse("bq_standard:optional_retrieval");
    private static final ResourceKey RETRIEVAL_ID = ResourceKey.parse("bq_standard:retrieval");

    @Nested
    class IgnoredTest {

        @Test
        void optionalTaskIsIgnoredForEveryUuid() {
            TaskOptionalRetrieval task = new TaskOptionalRetrieval();

            assertTrue(task.ignored(PLAYER_A));
            assertTrue(task.ignored(PLAYER_B));
            assertTrue(task.ignored(PLAYER_C));
        }

        @Test
        void optionalTaskStaysIgnoredAfterConfigAndProgressLoad() {
            TaskOptionalRetrieval task = new TaskOptionalRetrieval();
            task.readFromNBT(twoSpecRequireOnlyOneNbt());
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {1, 0})), false);

            assertTrue(task.ignored(PLAYER_A));
            assertTrue(task.ignored(PLAYER_B));
        }

        @Test
        void baseRetrievalIsNotIgnored() {
            TaskRetrieval task = new TaskRetrieval();

            assertFalse(task.ignored(PLAYER_A));
            assertFalse(task.ignored(PLAYER_B));
            assertFalse(task.ignored(PLAYER_C));
        }

        @Test
        void baseRetrievalStaysNotIgnoredAfterConfigAndProgressLoad() {
            TaskRetrieval task = new TaskRetrieval();
            task.readFromNBT(twoSpecRequireOnlyOneNbt());
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {1, 0})), false);

            assertFalse(task.ignored(PLAYER_A));
            assertFalse(task.ignored(PLAYER_B));
        }

        @Test
        void ignoredIsTheOnlyDifferenceOnAnOtherwiseIdenticalConfig() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);

            assertNotEquals(base.ignored(PLAYER_A), optional.ignored(PLAYER_A));
            assertEquals(base.isSatisfied(new int[] {1, 0}), optional.isSatisfied(new int[] {1, 0}));
        }
    }

    @Nested
    class IdentityTest {

        @Test
        void optionalTaskReportsOwnUnlocalisedName() {
            assertEquals("bq_standard.task.optional_retrieval", new TaskOptionalRetrieval().getUnlocalisedName());
        }

        @Test
        void optionalTaskReportsOwnFactoryId() {
            assertEquals(OPTIONAL_ID, new TaskOptionalRetrieval().getFactoryID());
            assertEquals(FactoryTaskOptionalRetrieval.INSTANCE.getRegistryName(), new TaskOptionalRetrieval().getFactoryID());
        }

        @Test
        void baseRetrievalKeepsItsOwnIdentity() {
            TaskRetrieval task = new TaskRetrieval();

            assertEquals("bq_standard.task.retrieval", task.getUnlocalisedName());
            assertEquals(RETRIEVAL_ID, task.getFactoryID());
            assertNotEquals(OPTIONAL_ID, task.getFactoryID());
            assertNotEquals("bq_standard.task.optional_retrieval", task.getUnlocalisedName());
        }

        @Test
        void optionalIdentityDiffersFromBase() {
            assertNotEquals(new TaskRetrieval().getUnlocalisedName(), new TaskOptionalRetrieval().getUnlocalisedName());
            assertNotEquals(new TaskRetrieval().getFactoryID(), new TaskOptionalRetrieval().getFactoryID());
        }

        @Test
        void optionalTaskIsARetrieval() {
            TaskRetrieval task = new TaskOptionalRetrieval();

            assertTrue(task instanceof TaskOptionalRetrieval);
            assertEquals(TaskOptionalRetrieval.class, task.getClass());
        }

        @Test
        void newTaskHasUpstreamFieldDefaults() {
            TaskOptionalRetrieval task = new TaskOptionalRetrieval();

            assertTrue(task.requiredItems.isEmpty());
            assertTrue(task.partialMatch);
            assertTrue(task.ignoreNBT);
            assertFalse(task.consume);
            assertFalse(task.groupDetect);
            assertFalse(task.autoConsume);
            assertFalse(task.requireOnlyOneItem);
        }
    }

    @Nested
    class InheritedConfigTest {

        @Test
        void sameNbtReadsSameFlagsIntoBothClasses() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();

            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);

            assertEquals(2, base.requiredItems.size());
            assertEquals(2, optional.requiredItems.size());
            assertEquals(base.requiredItems.size(), optional.requiredItems.size());
            assertEquals(base.partialMatch, optional.partialMatch);
            assertEquals(base.ignoreNBT, optional.ignoreNBT);
            assertEquals(base.consume, optional.consume);
            assertEquals(base.groupDetect, optional.groupDetect);
            assertEquals(base.autoConsume, optional.autoConsume);
            assertEquals(base.requireOnlyOneItem, optional.requireOnlyOneItem);
            assertTrue(optional.requireOnlyOneItem);
            assertFalse(optional.partialMatch);
            assertFalse(optional.ignoreNBT);
            assertFalse(optional.consume);
            assertFalse(optional.groupDetect);
            assertFalse(optional.autoConsume);
        }

        @Test
        void sameNbtReadsSameSpecsIntoBothClasses() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);

            for (int i = 0; i < 2; i++) {
                assertEquals(base.requiredItems.get(i).itemId, optional.requiredItems.get(i).itemId);
                assertEquals(base.requiredItems.get(i).meta, optional.requiredItems.get(i).meta);
                assertEquals(base.requiredItems.get(i).amount, optional.requiredItems.get(i).amount);
                assertEquals(base.requiredItems.get(i).oreDict, optional.requiredItems.get(i).oreDict);
            }
            assertEquals(STONE, optional.requiredItems.get(0).itemId);
            assertEquals(0, optional.requiredItems.get(0).meta);
            assertEquals(1, optional.requiredItems.get(0).amount);
            assertEquals("", optional.requiredItems.get(0).oreDict);
            assertEquals(LOG, optional.requiredItems.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, optional.requiredItems.get(1).meta);
            assertEquals(2, optional.requiredItems.get(1).amount);
            assertEquals("logWood", optional.requiredItems.get(1).oreDict);
        }

        @Test
        void optionalAndBaseAgreeOnEveryFlagCombination() {
            boolean[] flags = {false, true};
            for (boolean partialMatch : flags) {
                for (boolean ignoreNBT : flags) {
                    for (boolean consume : flags) {
                        for (boolean groupDetect : flags) {
                            for (boolean autoConsume : flags) {
                                for (boolean requireOnlyOneItem : flags) {
                                    TaskRetrieval source = new TaskRetrieval();
                                    source.requiredItems.add(specOf(STONE, 0, 1, ""));
                                    source.requiredItems.add(specOf(LOG, -1, 2, "logWood"));
                                    source.partialMatch = partialMatch;
                                    source.ignoreNBT = ignoreNBT;
                                    source.consume = consume;
                                    source.groupDetect = groupDetect;
                                    source.autoConsume = autoConsume;
                                    source.requireOnlyOneItem = requireOnlyOneItem;
                                    NBTTagCompound nbt = source.writeToNBT(new NBTTagCompound());

                                    TaskRetrieval base = new TaskRetrieval();
                                    TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
                                    base.readFromNBT(nbt);
                                    optional.readFromNBT(nbt);

                                    assertEquals(2, optional.requiredItems.size());
                                    assertEquals(partialMatch, optional.partialMatch);
                                    assertEquals(ignoreNBT, optional.ignoreNBT);
                                    assertEquals(consume, optional.consume);
                                    assertEquals(groupDetect, optional.groupDetect);
                                    assertEquals(autoConsume, optional.autoConsume);
                                    assertEquals(requireOnlyOneItem, optional.requireOnlyOneItem);
                                    assertEquals(base.partialMatch, optional.partialMatch);
                                    assertEquals(base.ignoreNBT, optional.ignoreNBT);
                                    assertEquals(base.consume, optional.consume);
                                    assertEquals(base.groupDetect, optional.groupDetect);
                                    assertEquals(base.autoConsume, optional.autoConsume);
                                    assertEquals(base.requireOnlyOneItem, optional.requireOnlyOneItem);
                                }
                            }
                        }
                    }
                }
            }
        }

        @Test
        void optionalWritesSameConfigAsBase() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);

            NBTTagCompound baseWritten = base.writeToNBT(new NBTTagCompound());
            NBTTagCompound optionalWritten = optional.writeToNBT(new NBTTagCompound());

            assertEquals(9, NbtCompat.getTagId(optionalWritten, "requiredItems"));
            assertEquals(NbtCompat.getListOrEmpty(baseWritten, "requiredItems").tagCount(), NbtCompat.getListOrEmpty(optionalWritten, "requiredItems").tagCount());
            assertEquals(2, NbtCompat.getListOrEmpty(optionalWritten, "requiredItems").tagCount());
            assertEquals(baseWritten.getBoolean("partialMatch"), optionalWritten.getBoolean("partialMatch"));
            assertEquals(baseWritten.getBoolean("ignoreNBT"), optionalWritten.getBoolean("ignoreNBT"));
            assertEquals(baseWritten.getBoolean("consume"), optionalWritten.getBoolean("consume"));
            assertEquals(baseWritten.getBoolean("groupDetect"), optionalWritten.getBoolean("groupDetect"));
            assertEquals(baseWritten.getBoolean("autoConsume"), optionalWritten.getBoolean("autoConsume"));
            assertEquals(baseWritten.getBoolean("requireOnlyOneItem"), optionalWritten.getBoolean("requireOnlyOneItem"));
            assertTrue(optionalWritten.getBoolean("requireOnlyOneItem"));
            assertEquals(STONE, NbtCompat.getCompoundAt(NbtCompat.getListOrEmpty(optionalWritten, "requiredItems"), 0).getString("id"));
            assertEquals(1, NbtCompat.getCompoundAt(NbtCompat.getListOrEmpty(optionalWritten, "requiredItems"), 0).getInteger("Count"));
        }

        @Test
        void readingEmptyCompoundYieldsSameStateAsBase() {
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();

            base.readFromNBT(new NBTTagCompound());
            optional.readFromNBT(new NBTTagCompound());

            assertEquals(0, base.requiredItems.size());
            assertEquals(0, optional.requiredItems.size());
            assertFalse(optional.partialMatch);
            assertFalse(optional.ignoreNBT);
            assertFalse(optional.consume);
            assertFalse(optional.groupDetect);
            assertFalse(optional.autoConsume);
            assertFalse(optional.requireOnlyOneItem);
        }

        @Test
        void readingClearsExistingSpecsFirst() {
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            optional.requiredItems.add(specOf("minecraft:dirt", 0, 1, ""));

            optional.readFromNBT(twoSpecRequireOnlyOneNbt());

            assertEquals(2, optional.requiredItems.size());
            assertEquals(STONE, optional.requiredItems.get(0).itemId);
            assertEquals(LOG, optional.requiredItems.get(1).itemId);
        }
    }

    @Nested
    class InheritedSatisfiedTest {

        @Test
        void requireOnlyOneItemIsSatisfiedByFirstSpecOnBoth() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);
            int[] progress = {1, 0};

            assertTrue(base.isSatisfied(progress));
            assertTrue(optional.isSatisfied(progress));
            assertEquals(base.isSatisfied(progress), optional.isSatisfied(progress));
        }

        @Test
        void requireOnlyOneItemIsSatisfiedBySecondSpecOnBoth() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);

            assertTrue(base.isSatisfied(new int[] {0, 2}));
            assertTrue(optional.isSatisfied(new int[] {0, 2}));
        }

        @Test
        void shortProgressSatisfiesNeither() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);

            assertFalse(base.isSatisfied(new int[] {0, 0}));
            assertFalse(optional.isSatisfied(new int[] {0, 0}));
            assertFalse(base.isSatisfied(new int[] {0, 1}));
            assertFalse(optional.isSatisfied(new int[] {0, 1}));
        }

        @Test
        void nullOrMismatchedProgressSatisfiesNeither() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);

            assertFalse(base.isSatisfied(null));
            assertFalse(optional.isSatisfied(null));
            assertFalse(base.isSatisfied(new int[] {1}));
            assertFalse(optional.isSatisfied(new int[] {1}));
            assertFalse(base.isSatisfied(new int[] {1, 0, 0}));
            assertFalse(optional.isSatisfied(new int[] {1, 0, 0}));
        }

        @Test
        void requireOnlyOneItemFalseNeedsEverySpecOnBoth() {
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.requiredItems.add(specOf(STONE, 0, 2, ""));
            optional.requiredItems.add(specOf(STONE, 0, 2, ""));
            base.requiredItems.add(specOf(LOG, 0, 3, ""));
            optional.requiredItems.add(specOf(LOG, 0, 3, ""));

            assertFalse(base.isSatisfied(new int[] {2, 0}));
            assertFalse(optional.isSatisfied(new int[] {2, 0}));
            assertTrue(base.isSatisfied(new int[] {2, 3}));
            assertTrue(optional.isSatisfied(new int[] {2, 3}));
            assertTrue(base.isSatisfied(new int[] {9, 9}));
            assertTrue(optional.isSatisfied(new int[] {9, 9}));
        }

        @Test
        void optionalTaskMatchesItemsLikeBase() {
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.requiredItems.add(specOf(STONE, 0, 1, ""));
            optional.requiredItems.add(specOf(STONE, 0, 1, ""));
            base.requiredItems.add(specOf(LOG, 0, 1, "logWood"));
            optional.requiredItems.add(specOf(LOG, 0, 1, "logWood"));

            assertEquals(0, optional.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0, 0}));
            assertEquals(1, optional.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {0, 0}));
            assertEquals(-1, optional.firstUnfilledMatchingIndex("minecraft:dirt", 0, false, false, null, new int[] {0, 0}));
            assertEquals(-1, optional.firstUnfilledMatchingIndex(STONE, 0, false, false, null, null));
            assertEquals(
                base.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0, 0}),
                optional.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0, 0}));
            assertTrue(optional.matchesRequired(0, STONE, 0, false, false, null));
            assertFalse(optional.matchesRequired(0, LOG, 0, false, false, null));
            assertEquals(base.matchesRequired(1, LOG, 0, false, true, null), optional.matchesRequired(1, LOG, 0, false, true, null));
        }
    }

    @Nested
    class InheritedProgressTest {

        @Test
        void progressLengthFollowsRequiredItems() {
            TaskOptionalRetrieval task = new TaskOptionalRetrieval();

            assertEquals(0, task.getUsersProgress(PLAYER_A).length);
            task.requiredItems.add(specOf(STONE, 0, 1, ""));
            assertEquals(1, task.getUsersProgress(PLAYER_A).length);
            task.requiredItems.add(specOf(LOG, 0, 1, "logWood"));
            assertEquals(2, task.getUsersProgress(PLAYER_A).length);
            task.requiredItems.remove(0);
            assertEquals(1, task.getUsersProgress(PLAYER_A).length);
            task.requiredItems.clear();
            assertEquals(0, task.getUsersProgress(PLAYER_A).length);
        }

        @Test
        void progressLengthMatchesBaseForSameConfig() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);

            assertEquals(base.getUsersProgress(PLAYER_A).length, optional.getUsersProgress(PLAYER_A).length);
            assertEquals(2, optional.getUsersProgress(PLAYER_A).length);
            assertArrayEquals(base.getUsersProgress(PLAYER_A), optional.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, optional.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, optional.getUsersProgress(PLAYER_B));
            assertArrayEquals(new int[] {0, 0}, optional.getUsersProgress(null));
        }

        @Test
        void specCountChangeMakesOldRecordReadAsZeroes() {
            TaskOptionalRetrieval task = new TaskOptionalRetrieval();
            task.requiredItems.add(specOf(STONE, 0, 1, ""));
            task.requiredItems.add(specOf(LOG, 0, 1, "logWood"));
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4})), false);
            assertArrayEquals(new int[] {3, 4}, task.getUsersProgress(PLAYER_A));

            task.requiredItems.add(specOf(STONE, 1, 1, ""));

            assertEquals(3, task.getUsersProgress(PLAYER_A).length);
            assertArrayEquals(new int[] {0, 0, 0}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void userProgressNbtRoundTripMatchesBase() {
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.requiredItems.add(specOf(STONE, 0, 1, ""));
            optional.requiredItems.add(specOf(STONE, 0, 1, ""));
            base.requiredItems.add(specOf(LOG, 0, 1, "logWood"));
            optional.requiredItems.add(specOf(LOG, 0, 1, "logWood"));

            NBTTagCompound baseNbt = new NBTTagCompound();
            NBTTagCompound optionalNbt = new NBTTagCompound();
            base.writeUserProgressToNBT(baseNbt, new int[] {3, 4});
            optional.writeUserProgressToNBT(optionalNbt, new int[] {3, 4});

            assertEquals(11, NbtCompat.getTagId(optionalNbt, "data"));
            assertArrayEquals(new int[] {3, 4}, optional.readUserProgressFromNBT(optionalNbt));
            assertArrayEquals(base.readUserProgressFromNBT(baseNbt), optional.readUserProgressFromNBT(optionalNbt));
            assertArrayEquals(base.readUserProgressFromNBT(optionalNbt), optional.readUserProgressFromNBT(baseNbt));
            assertArrayEquals(base.readUserProgressFromNBT(baseNbt), optional.readUserProgressFromNBT(baseNbt));
        }

        @Test
        void nullProgressWritesEmptyIntArrayLikeBase() {
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.requiredItems.add(specOf(STONE, 0, 1, ""));
            optional.requiredItems.add(specOf(STONE, 0, 1, ""));
            NBTTagCompound baseNbt = new NBTTagCompound();
            NBTTagCompound optionalNbt = new NBTTagCompound();

            base.writeUserProgressToNBT(baseNbt, null);
            optional.writeUserProgressToNBT(optionalNbt, null);

            assertEquals(11, NbtCompat.getTagId(optionalNbt, "data"));
            assertEquals(0, optionalNbt.getIntArray("data").length);
            assertArrayEquals(new int[] {0}, optional.readUserProgressFromNBT(optionalNbt));
            assertArrayEquals(base.readUserProgressFromNBT(baseNbt), optional.readUserProgressFromNBT(optionalNbt));
        }

        @Test
        void fullProgressRoundTripMatchesBase() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);
            NBTTagCompound progress = progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2}));
            base.readProgressFromNBT(progress, false);
            optional.readProgressFromNBT(progress, false);

            NBTTagCompound baseWritten = base.writeProgressToNBT(new NBTTagCompound(), null);
            NBTTagCompound optionalWritten = optional.writeProgressToNBT(new NBTTagCompound(), null);
            TaskRetrieval baseLoaded = new TaskRetrieval();
            TaskOptionalRetrieval optionalLoaded = new TaskOptionalRetrieval();
            baseLoaded.readFromNBT(nbt);
            optionalLoaded.readFromNBT(nbt);
            baseLoaded.readProgressFromNBT(baseWritten, false);
            optionalLoaded.readProgressFromNBT(optionalWritten, false);

            assertArrayEquals(new int[] {3, 4}, optionalLoaded.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, optionalLoaded.getUsersProgress(PLAYER_B));
            assertArrayEquals(baseLoaded.getUsersProgress(PLAYER_A), optionalLoaded.getUsersProgress(PLAYER_A));
            assertArrayEquals(baseLoaded.getUsersProgress(PLAYER_B), optionalLoaded.getUsersProgress(PLAYER_B));
            assertArrayEquals(new int[] {0, 0}, optionalLoaded.getUsersProgress(PLAYER_C));
            assertEquals(
                NbtCompat.getListOrEmpty(baseWritten, "userProgress").tagCount(),
                NbtCompat.getListOrEmpty(optionalWritten, "userProgress").tagCount());
            assertEquals(2, NbtCompat.getListOrEmpty(optionalWritten, "userProgress").tagCount());
        }

        @Test
        void progressIsKeptSeparateBetweenBaseAndOptional() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskRetrieval base = new TaskRetrieval();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            base.readFromNBT(nbt);
            optional.readFromNBT(nbt);
            optional.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4})), false);

            assertArrayEquals(new int[] {3, 4}, optional.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, base.getUsersProgress(PLAYER_A));
        }

        @Test
        void mergeReadKeepsOtherPlayersOnOptional() {
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            optional.readFromNBT(twoSpecRequireOnlyOneNbt());
            optional.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4})), false);

            optional.readProgressFromNBT(progressNbt(entry(PLAYER_B, new int[] {0, 2})), true);

            assertArrayEquals(new int[] {3, 4}, optional.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, optional.getUsersProgress(PLAYER_B));
        }

        @Test
        void filteredWriteOnlyIncludesRequestedUsers() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            optional.readFromNBT(nbt);
            optional.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2})), false);

            NBTTagCompound written = optional.writeProgressToNBT(new NBTTagCompound(), Collections.singletonList(PLAYER_A));
            TaskOptionalRetrieval loaded = new TaskOptionalRetrieval();
            loaded.readFromNBT(nbt);
            loaded.readProgressFromNBT(written, false);

            assertEquals(1, NbtCompat.getListOrEmpty(written, "userProgress").tagCount());
            assertArrayEquals(new int[] {3, 4}, loaded.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, loaded.getUsersProgress(PLAYER_B));
        }

        @Test
        void resetUserClearsOnlyThatPlayerOnOptional() {
            TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
            optional.readFromNBT(twoSpecRequireOnlyOneNbt());
            optional.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2})), false);

            optional.resetUser(PLAYER_A);

            assertArrayEquals(new int[] {0, 0}, optional.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, optional.getUsersProgress(PLAYER_B));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesOptionalRetrievalRegistryName() {
            assertEquals("bq_standard:optional_retrieval", FactoryTaskOptionalRetrieval.INSTANCE.getRegistryName().toString());
            assertEquals(OPTIONAL_ID, FactoryTaskOptionalRetrieval.INSTANCE.getRegistryName());
        }

        @Test
        void factoryNameDiffersFromRetrievalFactory() {
            assertNotEquals(FactoryTaskRetrieval.INSTANCE.getRegistryName(), FactoryTaskOptionalRetrieval.INSTANCE.getRegistryName());
            assertNotSame(FactoryTaskRetrieval.INSTANCE, FactoryTaskOptionalRetrieval.INSTANCE);
        }

        @Test
        void createNewReturnsOptionalRetrieval() {
            TaskOptionalRetrieval task = FactoryTaskOptionalRetrieval.INSTANCE.createNew();

            assertEquals(TaskOptionalRetrieval.class, task.getClass());
            assertTrue(task.requiredItems.isEmpty());
            assertTrue(task.partialMatch);
            assertTrue(task.ignoreNBT);
            assertTrue(task.ignored(PLAYER_A));
            assertEquals(OPTIONAL_ID, task.getFactoryID());
            assertEquals("bq_standard.task.optional_retrieval", task.getUnlocalisedName());
        }

        @Test
        void createNewReturnsFreshInstanceEachTime() {
            TaskOptionalRetrieval first = FactoryTaskOptionalRetrieval.INSTANCE.createNew();
            TaskOptionalRetrieval second = FactoryTaskOptionalRetrieval.INSTANCE.createNew();

            assertNotSame(first, second);
            assertNotSame(first.requiredItems, second.requiredItems);
            first.requiredItems.add(specOf(STONE, 0, 1, ""));
            assertEquals(1, first.requiredItems.size());
            assertEquals(0, second.requiredItems.size());
        }

        @Test
        void createNewIsNotTheBaseClassInstance() {
            Object task = FactoryTaskOptionalRetrieval.INSTANCE.createNew();

            assertNotEquals(TaskRetrieval.class, task.getClass());
            assertEquals(TaskRetrieval.class, FactoryTaskRetrieval.INSTANCE.createNew().getClass());
        }

        @Test
        void loadFromDataRebuildsTwoSpecConfig() {
            TaskOptionalRetrieval task = FactoryTaskOptionalRetrieval.INSTANCE.loadFromData(twoSpecRequireOnlyOneNbt());

            assertEquals(TaskOptionalRetrieval.class, task.getClass());
            assertEquals(2, task.requiredItems.size());
            assertEquals(STONE, task.requiredItems.get(0).itemId);
            assertEquals(0, task.requiredItems.get(0).meta);
            assertEquals(1, task.requiredItems.get(0).amount);
            assertEquals("", task.requiredItems.get(0).oreDict);
            assertEquals(LOG, task.requiredItems.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, task.requiredItems.get(1).meta);
            assertEquals(2, task.requiredItems.get(1).amount);
            assertEquals("logWood", task.requiredItems.get(1).oreDict);
            assertTrue(task.requireOnlyOneItem);
            assertFalse(task.consume);
            assertTrue(task.ignored(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isSatisfied(new int[] {1, 0}));
        }

        @Test
        void loadFromDataAgreesWithRetrievalFactoryOnSameData() {
            NBTTagCompound nbt = twoSpecRequireOnlyOneNbt();

            TaskRetrieval base = FactoryTaskRetrieval.INSTANCE.loadFromData(nbt);
            TaskOptionalRetrieval optional = FactoryTaskOptionalRetrieval.INSTANCE.loadFromData(nbt);

            assertEquals(TaskRetrieval.class, base.getClass());
            assertEquals(TaskOptionalRetrieval.class, optional.getClass());
            assertEquals(base.requiredItems.size(), optional.requiredItems.size());
            assertEquals(base.partialMatch, optional.partialMatch);
            assertEquals(base.ignoreNBT, optional.ignoreNBT);
            assertEquals(base.consume, optional.consume);
            assertEquals(base.groupDetect, optional.groupDetect);
            assertEquals(base.autoConsume, optional.autoConsume);
            assertEquals(base.requireOnlyOneItem, optional.requireOnlyOneItem);
            assertTrue(optional.ignored(PLAYER_A));
            assertFalse(base.ignored(PLAYER_A));
        }

        @Test
        void loadFromDataSurvivesWriteReadCycle() {
            TaskOptionalRetrieval source = FactoryTaskOptionalRetrieval.INSTANCE.loadFromData(twoSpecRequireOnlyOneNbt());
            source.partialMatch = false;
            source.ignoreNBT = false;
            source.consume = true;
            source.groupDetect = true;
            source.autoConsume = true;
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {2, 1})), false);

            TaskOptionalRetrieval loaded = FactoryTaskOptionalRetrieval.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));
            loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertEquals(TaskOptionalRetrieval.class, loaded.getClass());
            assertEquals(2, loaded.requiredItems.size());
            assertEquals(1, loaded.requiredItems.get(0).amount);
            assertEquals(2, loaded.requiredItems.get(1).amount);
            assertEquals(ItemTypeSpec.WILDCARD_META, loaded.requiredItems.get(1).meta);
            assertEquals("logWood", loaded.requiredItems.get(1).oreDict);
            assertFalse(loaded.partialMatch);
            assertFalse(loaded.ignoreNBT);
            assertTrue(loaded.consume);
            assertTrue(loaded.groupDetect);
            assertTrue(loaded.autoConsume);
            assertTrue(loaded.requireOnlyOneItem);
            assertArrayEquals(new int[] {2, 1}, loaded.getUsersProgress(PLAYER_A));
        }

        @Test
        void loadFromDataWithEmptyCompoundYieldsEmptyTask() {
            TaskOptionalRetrieval task = FactoryTaskOptionalRetrieval.INSTANCE.loadFromData(new NBTTagCompound());

            assertEquals(TaskOptionalRetrieval.class, task.getClass());
            assertEquals(0, task.requiredItems.size());
            assertFalse(task.requireOnlyOneItem);
            assertTrue(task.ignored(PLAYER_A));
            assertArrayEquals(new int[0], task.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class RegistryTest {

        @Test
        void registrationIsIdempotent() {
            StandardTaskFactories.register();
            StandardTaskFactories.register();

            assertEquals(1, countRegistrations("bq_standard:optional_retrieval"));
            assertEquals(1, countRegistrations("bq_standard:retrieval"));
        }

        @Test
        void registryHoldsOptionalRetrievalFactory() {
            StandardTaskFactories.register();

            assertSame(FactoryTaskOptionalRetrieval.INSTANCE, TaskRegistry.INSTANCE.getFactory(OPTIONAL_ID));
            assertTrue(TaskRegistry.INSTANCE.getAll().contains(FactoryTaskOptionalRetrieval.INSTANCE));
        }

        @Test
        void registryStillHoldsRetrievalFactory() {
            StandardTaskFactories.register();

            assertSame(FactoryTaskRetrieval.INSTANCE, TaskRegistry.INSTANCE.getFactory(RETRIEVAL_ID));
            assertTrue(TaskRegistry.INSTANCE.getAll().contains(FactoryTaskRetrieval.INSTANCE));
        }

        @Test
        void bothIdsResolveToDistinctFactories() {
            StandardTaskFactories.register();

            assertNotSame(TaskRegistry.INSTANCE.getFactory(OPTIONAL_ID), TaskRegistry.INSTANCE.getFactory(RETRIEVAL_ID));
            assertEquals(FactoryTaskOptionalRetrieval.INSTANCE, TaskRegistry.INSTANCE.getFactory(OPTIONAL_ID));
            assertNull(TaskRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:optional_retrieval_missing")));
        }

        @Test
        void registryCreatesOptionalRetrievalTaskById() {
            StandardTaskFactories.register();

            Object task = TaskRegistry.INSTANCE.createNew(OPTIONAL_ID);

            assertNotNull(task);
            assertEquals(TaskOptionalRetrieval.class, task.getClass());
            assertEquals(OPTIONAL_ID, ((TaskOptionalRetrieval) task).getFactoryID());
            assertTrue(((TaskOptionalRetrieval) task).ignored(PLAYER_A));
        }

        @Test
        void registryStillCreatesBaseRetrievalTaskById() {
            StandardTaskFactories.register();

            Object task = TaskRegistry.INSTANCE.createNew(RETRIEVAL_ID);

            assertNotNull(task);
            assertEquals(TaskRetrieval.class, task.getClass());
            assertEquals(RETRIEVAL_ID, ((TaskRetrieval) task).getFactoryID());
            assertFalse(((TaskRetrieval) task).ignored(PLAYER_A));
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

    /** Two specs (stone x1, log x2) with {@code requireOnlyOneItem = true}, so {@code {1,0}} and {@code {0,2}} both satisfy. */
    private static NBTTagCompound twoSpecRequireOnlyOneNbt() {
        NBTTagList list = new NBTTagList();
        list.appendTag(specOf(STONE, 0, 1, "").writeToNBT(new NBTTagCompound()));
        list.appendTag(specOf(LOG, -1, 2, "logWood").writeToNBT(new NBTTagCompound()));
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("requiredItems", list);
        nbt.setBoolean("requireOnlyOneItem", true);
        return nbt;
    }

    private static NBTTagCompound entry(UUID uuid, int[] progress) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        entry.setIntArray("data", progress);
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

    private static long countRegistrations(String registryName) {
        ResourceKey id = ResourceKey.parse(registryName);
        return TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> id.equals(factory.getRegistryName()))
            .count();
    }
}
