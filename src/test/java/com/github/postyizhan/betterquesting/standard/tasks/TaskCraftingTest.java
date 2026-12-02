package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskCrafting;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskCraftingTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000001a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000001b");
    private static final UUID PLAYER_C = UUID.fromString("00000000-0000-0000-0000-00000000001c");
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";
    private static final String PAPER = "minecraft:paper";

    @Nested
    class ConfigTest {

        @Test
        void newTaskHasUpstreamFieldDefaults() {
            TaskCrafting task = new TaskCrafting();

            assertTrue(task.requiredItems.isEmpty());
            assertTrue(task.partialMatch);
            assertTrue(task.ignoreNBT);
            assertFalse(task.allowAnvil);
            assertTrue(task.allowSmelt);
            assertTrue(task.allowCraft);
            assertFalse(task.allowCraftedFromStatistics);
        }

        @Test
        void taskReportsFactoryIdAndName() {
            TaskCrafting task = new TaskCrafting();

            assertEquals(ResourceKey.parse("bq_standard:crafting"), task.getFactoryID());
            assertEquals("bq_standard.task.crafting", task.getUnlocalisedName());
        }

        @Test
        void readingEmptyCompoundResetsTwoFlagsAndKeepsFourAllowDefaults() {
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(new NBTTagCompound());

            assertEquals(0, task.requiredItems.size());
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
            assertTrue(task.allowCraft);
            assertFalse(task.allowCraftedFromStatistics);
            assertTrue(task.allowSmelt);
            assertFalse(task.allowAnvil);
        }

        @Test
        void absentAllowKeysKeepCurrentValuesNotDefaults() {
            TaskCrafting task = new TaskCrafting();
            task.allowCraft = false;
            task.allowCraftedFromStatistics = true;
            task.allowSmelt = false;
            task.allowAnvil = true;

            task.readFromNBT(new NBTTagCompound());

            assertFalse(task.allowCraft);
            assertTrue(task.allowCraftedFromStatistics);
            assertFalse(task.allowSmelt);
            assertTrue(task.allowAnvil);
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
        }

        @Test
        void onlyAllowCraftKeyPresentLeavesOtherThreeUnchanged() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setBoolean("allowCraft", false);
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertFalse(task.allowCraft);
            assertTrue(task.allowSmelt);
            assertFalse(task.allowAnvil);
            assertFalse(task.allowCraftedFromStatistics);
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
        }

        @Test
        void onlyAllowSmeltKeyPresentLeavesOtherThreeUnchanged() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setBoolean("allowSmelt", false);
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertFalse(task.allowSmelt);
            assertTrue(task.allowCraft);
            assertFalse(task.allowAnvil);
            assertFalse(task.allowCraftedFromStatistics);
        }

        @Test
        void onlyAllowAnvilKeyPresentLeavesOtherThreeUnchanged() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setBoolean("allowAnvil", true);
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertTrue(task.allowAnvil);
            assertTrue(task.allowCraft);
            assertTrue(task.allowSmelt);
            assertFalse(task.allowCraftedFromStatistics);
        }

        @Test
        void onlyAllowCraftedFromStatisticsKeyPresentLeavesOtherThreeUnchanged() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setBoolean("allowCraftedFromStatistics", true);
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertTrue(task.allowCraftedFromStatistics);
            assertTrue(task.allowCraft);
            assertTrue(task.allowSmelt);
            assertFalse(task.allowAnvil);
        }

        @Test
        void presentAllowCraftKeyWithIntTagReadsAsFalse() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("allowCraft", 1);
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertEquals(3, NbtCompat.getTagId(nbt, "allowCraft"));
            assertFalse(task.allowCraft);
            assertTrue(task.allowSmelt);
            assertFalse(task.allowAnvil);
            assertFalse(task.allowCraftedFromStatistics);
        }

        @Test
        void presentAllowKeyWithIntTagReadsAsFalseForEveryFlag() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("allowCraft", 1);
            nbt.setInteger("allowCraftedFromStatistics", 1);
            nbt.setInteger("allowSmelt", 1);
            nbt.setInteger("allowAnvil", 1);
            TaskCrafting task = new TaskCrafting();
            task.allowAnvil = true;
            task.allowCraftedFromStatistics = true;

            task.readFromNBT(nbt);

            assertFalse(task.allowCraft);
            assertFalse(task.allowCraftedFromStatistics);
            assertFalse(task.allowSmelt);
            assertFalse(task.allowAnvil);
        }

        @Test
        void stringTypedPresentAllowKeyReadsAsFalse() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("allowSmelt", "true");
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertEquals(8, NbtCompat.getTagId(nbt, "allowSmelt"));
            assertFalse(task.allowSmelt);
        }

        @Test
        void nonByteTypedUnconditionalKeysReadAsFalse() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("partialMatch", 1);
            nbt.setInteger("ignoreNBT", 1);
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
        }

        @Test
        void configRoundTripsThroughNbt() {
            TaskCrafting source = new TaskCrafting();
            source.requiredItems.add(specOf(STONE, 0, 5, ""));
            ItemTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setInteger("a", 1);
            source.requiredItems.add(tagged);
            source.partialMatch = false;
            source.ignoreNBT = false;
            source.allowAnvil = true;
            source.allowSmelt = false;
            source.allowCraft = false;
            source.allowCraftedFromStatistics = true;

            TaskCrafting loaded = new TaskCrafting();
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
            assertTrue(loaded.allowAnvil);
            assertFalse(loaded.allowSmelt);
            assertFalse(loaded.allowCraft);
            assertTrue(loaded.allowCraftedFromStatistics);
        }

        @Test
        void defaultConfigRoundTripsThroughNbt() {
            TaskCrafting source = new TaskCrafting();

            TaskCrafting loaded = new TaskCrafting();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded.partialMatch);
            assertTrue(loaded.ignoreNBT);
            assertTrue(loaded.allowCraft);
            assertFalse(loaded.allowCraftedFromStatistics);
            assertTrue(loaded.allowSmelt);
            assertFalse(loaded.allowAnvil);
        }

        @Test
        void writtenConfigOverridesPresetTargetValues() {
            NBTTagCompound written = new TaskCrafting().writeToNBT(new NBTTagCompound());
            written.setBoolean("allowCraft", false);
            written.setBoolean("allowCraftedFromStatistics", true);
            written.setBoolean("allowAnvil", true);
            written.setBoolean("partialMatch", false);
            TaskCrafting target = new TaskCrafting();
            target.allowSmelt = false;
            target.ignoreNBT = false;

            target.readFromNBT(written);

            assertFalse(target.partialMatch);
            assertTrue(target.ignoreNBT);
            assertFalse(target.allowCraft);
            assertTrue(target.allowCraftedFromStatistics);
            assertTrue(target.allowSmelt);
            assertTrue(target.allowAnvil);
        }

        @Test
        void readingClearsExistingSpecsFirst() {
            TaskCrafting task = new TaskCrafting();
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
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertEquals(2, task.requiredItems.size());
            assertEquals(STONE, task.requiredItems.get(0).itemId);
            assertEquals(LOG, task.requiredItems.get(1).itemId);
            assertEquals(2, task.requiredItems.get(1).meta);
            assertEquals(3, task.requiredItems.get(1).amount);
            assertEquals("logWood", task.requiredItems.get(1).oreDict);
        }

        @Test
        void nonListRequiredItemsKeyReadsAsEmptyList() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("requiredItems", "junk");
            TaskCrafting task = new TaskCrafting();

            task.readFromNBT(nbt);

            assertEquals(0, task.requiredItems.size());
        }

        @Test
        void writeToNbtAlwaysWritesListAndAllSixFlags() {
            TaskCrafting task = new TaskCrafting();
            task.allowAnvil = true;

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertEquals(7, NbtCompat.sortedKeys(written).size());
            assertEquals(9, NbtCompat.getTagId(written, "requiredItems"));
            assertEquals(0, NbtCompat.getListOrEmpty(written, "requiredItems").tagCount());
            assertEquals(1, NbtCompat.getTagId(written, "partialMatch"));
            assertTrue(written.getBoolean("partialMatch"));
            assertEquals(1, NbtCompat.getTagId(written, "ignoreNBT"));
            assertTrue(written.getBoolean("ignoreNBT"));
            assertEquals(1, NbtCompat.getTagId(written, "allowCraft"));
            assertTrue(written.getBoolean("allowCraft"));
            assertEquals(1, NbtCompat.getTagId(written, "allowCraftedFromStatistics"));
            assertFalse(written.getBoolean("allowCraftedFromStatistics"));
            assertEquals(1, NbtCompat.getTagId(written, "allowSmelt"));
            assertTrue(written.getBoolean("allowSmelt"));
            assertEquals(1, NbtCompat.getTagId(written, "allowAnvil"));
            assertTrue(written.getBoolean("allowAnvil"));
        }

        @Test
        void writeToNbtWritesEveryFlagEvenWhenFalse() {
            TaskCrafting task = new TaskCrafting();
            task.partialMatch = false;
            task.ignoreNBT = false;
            task.allowCraft = false;
            task.allowSmelt = false;

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertTrue(written.hasKey("partialMatch"));
            assertFalse(written.getBoolean("partialMatch"));
            assertTrue(written.hasKey("ignoreNBT"));
            assertFalse(written.getBoolean("ignoreNBT"));
            assertTrue(written.hasKey("allowCraft"));
            assertFalse(written.getBoolean("allowCraft"));
            assertTrue(written.hasKey("allowCraftedFromStatistics"));
            assertFalse(written.getBoolean("allowCraftedFromStatistics"));
            assertTrue(written.hasKey("allowSmelt"));
            assertFalse(written.getBoolean("allowSmelt"));
            assertTrue(written.hasKey("allowAnvil"));
            assertFalse(written.getBoolean("allowAnvil"));
        }

        @Test
        void writeToNbtWritesOneCompoundPerSpec() {
            TaskCrafting task = new TaskCrafting();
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
            TaskCrafting task = twoSpecTask();

            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_B));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(null));
            assertEquals(2, task.getUsersProgress(PLAYER_A).length);
        }

        @Test
        void noSpecsYieldsEmptyProgressArray() {
            TaskCrafting task = new TaskCrafting();

            assertEquals(0, task.getUsersProgress(PLAYER_A).length);
            assertEquals(0, task.getUsersProgress(null).length);
        }

        @Test
        void returnedArrayIsACopyNotTheStoredOne() {
            TaskCrafting task = twoSpecTask();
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
            TaskCrafting task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4, 5})), false);

            int[] progress = task.getUsersProgress(PLAYER_A);
            assertEquals(2, progress.length);
            assertArrayEquals(new int[] {3, 4}, progress);
        }

        @Test
        void shortRecordIsPaddedWithZeroOnRead() {
            TaskCrafting task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3})), false);

            int[] progress = task.getUsersProgress(PLAYER_A);
            assertEquals(2, progress.length);
            assertArrayEquals(new int[] {3, 0}, progress);
        }

        @Test
        void progressIsKeptPerUser() {
            TaskCrafting task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2})), false);

            assertArrayEquals(new int[] {3, 4}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, task.getUsersProgress(PLAYER_B));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_C));
        }

        @Test
        void progressRoundTripsThroughNbt() {
            TaskCrafting source = twoSpecTask();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2})), false);

            TaskCrafting loaded = twoSpecTask();
            loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertArrayEquals(new int[] {3, 4}, loaded.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, loaded.getUsersProgress(PLAYER_B));
        }

        @Test
        void specCountChangeMakesOldRecordReadAsZeroes() {
            TaskCrafting task = twoSpecTask();
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4})), false);
            assertArrayEquals(new int[] {3, 4}, task.getUsersProgress(PLAYER_A));

            task.requiredItems.add(specOf(PAPER, 1, 1, ""));

            assertArrayEquals(new int[] {0, 0, 0}, task.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class ProgressNbtTest {

        @Test
        void writeThenReadRestoresValues() {
            TaskCrafting task = twoSpecTask();
            NBTTagCompound nbt = new NBTTagCompound();
            task.writeUserProgressToNBT(nbt, new int[] {3, 4});

            assertEquals(11, NbtCompat.getTagId(nbt, "data"));
            assertArrayEquals(new int[] {3, 4}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void writeCopiesTheArrayInsteadOfAliasingIt() {
            TaskCrafting task = twoSpecTask();
            int[] progress = {3, 4};
            NBTTagCompound nbt = new NBTTagCompound();
            task.writeUserProgressToNBT(nbt, progress);
            progress[0] = 99;

            assertArrayEquals(new int[] {3, 4}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void nullProgressWritesEmptyIntArray() {
            TaskCrafting task = twoSpecTask();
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
            TaskCrafting task = twoSpecTask();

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
            TaskCrafting task = twoSpecTask();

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
            TaskCrafting task = twoSpecTask();

            assertArrayEquals(new int[] {3, 0}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void missingDataKeyReadsAsZeroes() {
            assertArrayEquals(new int[] {0, 0}, twoSpecTask().readUserProgressFromNBT(new NBTTagCompound()));
        }

        @Test
        void stringDataKeyReadsAsZeroes() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("data", "junk");
            TaskCrafting task = twoSpecTask();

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
            TaskCrafting legacy = twoSpecTask();
            legacy.readProgressFromNBT(progressNbt(legacyEntry(PLAYER_A, 3, 4)), false);
            assertArrayEquals(new int[] {3, 4}, legacy.getUsersProgress(PLAYER_A));

            TaskCrafting loaded = twoSpecTask();
            loaded.readProgressFromNBT(legacy.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertArrayEquals(new int[] {3, 4}, loaded.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class IsSatisfiedTest {

        @Test
        void allSpecsAtAmountIsSatisfied() {
            TaskCrafting task = threeSpecAmountTask(2, 3, 1);

            assertTrue(task.isSatisfied(new int[] {2, 3, 1}));
            assertTrue(task.isSatisfied(new int[] {5, 9, 1}));
        }

        @Test
        void anySpecShortIsNotSatisfied() {
            TaskCrafting task = threeSpecAmountTask(2, 3, 1);

            assertFalse(task.isSatisfied(new int[] {2, 2, 1}));
            assertFalse(task.isSatisfied(new int[] {1, 3, 1}));
            assertFalse(task.isSatisfied(new int[] {2, 3, 0}));
            assertFalse(task.isSatisfied(new int[] {0, 0, 0}));
        }

        @Test
        void missingOneAmongManyIsNotSatisfied() {
            TaskCrafting task = threeSpecAmountTask(2, 3, 1);

            assertFalse(task.isSatisfied(new int[] {99, 99, 0}));
            assertFalse(task.isSatisfied(new int[] {0, 99, 99}));
        }

        @Test
        void boundaryIsInclusive() {
            TaskCrafting task = singleSpecAmountTask(3);

            assertFalse(task.isSatisfied(new int[] {2}));
            assertTrue(task.isSatisfied(new int[] {3}));
            assertTrue(task.isSatisfied(new int[] {4}));
        }

        @Test
        void emptySpecListIsSatisfied() {
            TaskCrafting task = new TaskCrafting();

            assertTrue(task.isSatisfied(new int[0]));
        }

        @Test
        void nullProgressIsNeverSatisfied() {
            assertFalse(threeSpecAmountTask(2, 3, 1).isSatisfied(null));
            assertFalse(new TaskCrafting().isSatisfied(null));
        }

        @Test
        void lengthMismatchIsNeverSatisfied() {
            TaskCrafting task = threeSpecAmountTask(2, 3, 1);

            assertFalse(task.isSatisfied(new int[] {2, 3}));
            assertFalse(task.isSatisfied(new int[] {2, 3, 1, 4}));
            assertFalse(task.isSatisfied(new int[0]));
        }

        @Test
        void emptySpecListRejectsNonEmptyProgress() {
            assertFalse(new TaskCrafting().isSatisfied(new int[] {1}));
        }

        @Test
        void zeroAmountSpecIsSatisfiedByZero() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 0, 0, ""));

            assertTrue(task.isSatisfied(new int[] {0}));
        }

        @Test
        void satisfiedDoesNotDependOnAllowFlags() {
            TaskCrafting task = threeSpecAmountTask(2, 3, 1);
            task.allowCraft = false;
            task.allowSmelt = false;
            task.allowAnvil = true;
            task.allowCraftedFromStatistics = true;

            assertTrue(task.isSatisfied(new int[] {2, 3, 1}));
            assertFalse(task.isSatisfied(new int[] {2, 2, 1}));
        }

        @Test
        void satisfiedAgreesWithFirstUnfilledSequence() {
            TaskCrafting task = new TaskCrafting();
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
            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, progress));
            assertEquals(-1, task.firstUnfilledMatchingIndex(LOG, 0, false, false, null, progress));
        }
    }

    @Nested
    class MatchesRequiredTest {

        @Test
        void sameIdAndMetaMatches() {
            TaskCrafting task = twoSpecTask();

            assertTrue(task.matchesRequired(0, STONE, 0, false, false, null));
            assertFalse(task.matchesRequired(0, LOG, 0, false, false, null));
            assertTrue(task.matchesRequired(1, LOG, 5, false, true, null));
        }

        @Test
        void differentMetaIsRejectedWhenNotDamageable() {
            TaskCrafting task = exactMetaTask();

            assertTrue(task.matchesRequired(0, STONE, 3, false, false, null));
            assertFalse(task.matchesRequired(0, STONE, 2, false, false, null));
        }

        @Test
        void damageableTargetIgnoresMeta() {
            TaskCrafting task = exactMetaTask();

            assertTrue(task.matchesRequired(0, STONE, 9, true, false, null));
        }

        @Test
        void nullItemIdNeverMatchesIdBranch() {
            TaskCrafting task = twoSpecTask();

            assertFalse(task.matchesRequired(0, null, 0, false, false, null));
            assertFalse(task.matchesRequired(0, null, 0, false, true, null));
        }

        @Test
        void outOfRangeIndexMatchesNothing() {
            TaskCrafting task = twoSpecTask();

            assertFalse(task.matchesRequired(-1, STONE, 0, false, false, null));
            assertFalse(task.matchesRequired(2, STONE, 0, false, false, null));
            assertFalse(task.matchesRequired(Integer.MAX_VALUE, STONE, 0, false, false, null));
            assertFalse(task.matchesRequired(-1, STONE, 0, false, true, null));
            assertFalse(task.matchesRequired(2, STONE, 0, false, true, null));
        }

        /**
         * Upstream {@code onItemInternal} (TaskCrafting.java:223-229) joins the two checks with
         * {@code ||}, so a spec with an ore entry is accepted through either branch.
         */
        @Test
        void declaredOreDictMatchesThroughOreBranchOrIdAndMetaBranch() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 3, 1, "logWood"));

            assertTrue(task.matchesRequired(0, LOG, 9, false, true, null));
            assertTrue(task.matchesRequired(0, STONE, 3, false, true, null));
            assertFalse(task.matchesRequired(0, LOG, 9, false, false, null));
            assertTrue(task.matchesRequired(0, STONE, 3, false, false, null));
        }

        @Test
        void oreDictSpecWithDifferentIdDoesNotMatchWhenOreDictDoesNotMatch() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 3, 1, "logWood"));

            assertFalse(task.matchesRequired(0, LOG, 9, false, false, null));
        }

        @Test
        void oreDictSpecWithDifferentIdMatchesWhenOreDictMatches() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 3, 1, "logWood"));

            assertTrue(task.matchesRequired(0, LOG, 9, false, true, null));
        }

        @Test
        void oreOnlySpecMatchesSolelyThroughOreBranch() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf("", 0, 1, "logWood"));

            assertTrue(task.matchesRequired(0, LOG, 9, false, true, null));
            assertFalse(task.matchesRequired(0, LOG, 9, false, false, null));
        }

        @Test
        void undeclaredOreDictIgnoresCallerOreDictMatch() {
            TaskCrafting task = twoSpecTask();

            assertFalse(task.matchesRequired(0, LOG, 0, false, true, null));
            assertTrue(task.matchesRequired(0, STONE, 0, false, true, null));
        }

        @Test
        void wildcardMetaAcceptsAnyCandidateMeta() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, ItemTypeSpec.WILDCARD_META, 1, ""));

            assertTrue(task.matchesRequired(0, STONE, 0, false, false, null));
            assertTrue(task.matchesRequired(0, STONE, 7, false, false, null));
            assertFalse(task.matchesRequired(0, LOG, 7, false, false, null));
        }

        @Test
        void nbtIsIgnoredWhileIgnoreNbtIsTrue() {
            TaskCrafting task = new TaskCrafting();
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
            TaskCrafting task = new TaskCrafting();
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
        void nbtMismatchRejectsBothBranchesWhenIgnoreNbtIsFalse() {
            TaskCrafting task = new TaskCrafting();
            ItemTypeSpec spec = specOf(STONE, 0, 1, "logWood");
            spec.tags.setInteger("a", 1);
            task.requiredItems.add(spec);
            task.ignoreNBT = false;
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertFalse(task.matchesRequired(0, STONE, 0, false, false, candidate));
            assertFalse(task.matchesRequired(0, STONE, 0, false, true, candidate));
        }

        @Test
        void nbtMismatchRejectsOreBranchWhenIgnoreNbtIsFalse() {
            TaskCrafting task = new TaskCrafting();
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
            TaskCrafting task = twoSpecTask();

            assertEquals(0, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0, 0}));
            assertEquals(1, task.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {0, 0}));
        }

        @Test
        void fullSpecIsSkippedInFavourOfLaterMatchingSpec() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 0, 1, ""));
            task.requiredItems.add(specOf(STONE, 0, 2, ""));
            task.requiredItems.add(specOf(LOG, 0, 1, ""));

            assertEquals(1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {1, 1, 0}));
            assertEquals(1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {1, 0, 0}));
            assertEquals(2, task.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {1, 0, 0}));
        }

        @Test
        void allMatchingSpecsFullReturnsMinusOne() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 0, 1, ""));
            task.requiredItems.add(specOf(STONE, 0, 2, ""));

            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {1, 2}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {5, 5}));
        }

        @Test
        void nonMatchingItemReturnsMinusOne() {
            TaskCrafting task = twoSpecTask();

            assertEquals(-1, task.firstUnfilledMatchingIndex("minecraft:dirt", 0, false, false, null, new int[] {0, 0}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {1, 0}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(null, 0, false, false, null, new int[] {0, 0}));
        }

        @Test
        void declaredOreDictSpecMatchesThroughOreBranchOrIdAndMetaBranch() {
            TaskCrafting task = twoSpecTask();

            assertEquals(1, task.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {0, 0}));
            assertEquals(1, task.firstUnfilledMatchingIndex(LOG, 0, false, false, null, new int[] {0, 0}));
        }

        @Test
        void oreBranchAndIdBranchBothOpenReturnSameFirstIndex() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 3, 1, "logWood"));

            assertEquals(0, task.firstUnfilledMatchingIndex(LOG, 9, false, true, null, new int[] {0}));
            assertEquals(0, task.firstUnfilledMatchingIndex(STONE, 3, false, false, null, new int[] {0}));
        }

        @Test
        void fullOreOnlySpecIsSkippedAndReturnsMinusOne() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf("", 0, 1, "logWood"));

            assertEquals(0, task.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {0}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(LOG, 0, false, true, null, new int[] {1}));
        }

        @Test
        void wildcardMetaSpecFillsAndStopsAtAmount() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, ItemTypeSpec.WILDCARD_META, 1, ""));

            assertEquals(0, task.firstUnfilledMatchingIndex(STONE, 42, false, false, null, new int[] {0}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 42, false, false, null, new int[] {1}));
        }

        @Test
        void nullProgressReturnsMinusOne() {
            assertEquals(-1, twoSpecTask().firstUnfilledMatchingIndex(STONE, 0, false, false, null, null));
        }

        @Test
        void lengthMismatchReturnsMinusOne() {
            TaskCrafting task = twoSpecTask();

            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0}));
            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0, 0, 0}));
        }

        @Test
        void emptySpecListReturnsMinusOne() {
            assertEquals(-1, new TaskCrafting().firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[0]));
        }

        @Test
        void zeroAmountSpecIsNeverUnfilled() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 0, 0, ""));

            assertEquals(-1, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0}));
        }

        @Test
        void allowFlagsDoNotAffectMatching() {
            TaskCrafting task = twoSpecTask();
            task.allowCraft = false;
            task.allowSmelt = false;
            task.allowAnvil = true;
            task.allowCraftedFromStatistics = true;

            assertEquals(0, task.firstUnfilledMatchingIndex(STONE, 0, false, false, null, new int[] {0, 0}));
            assertTrue(task.matchesRequired(0, STONE, 0, false, false, null));
        }
    }

    @Nested
    class ApplyCraftedTest {

        @Test
        void singleSpecCapsAtAmountAndCompletes() {
            TaskCrafting task = singleSpecAmountTask(3);

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 2));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 5));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void everyMatchingSpecGetsTheFullAmount() {
            TaskCrafting task = sameItemTwoSpecTask(2, 3);

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void matchingSpecsShareNothing() {
            TaskCrafting task = sameItemTwoSpecTask(2, 3);

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 2));
            assertArrayEquals(new int[] {2, 2}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void nonMatchingSpecStaysUntouched() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf(STONE, 0, 2, ""));
            task.requiredItems.add(specOf(LOG, 0, 3, ""));

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertFalse(task.applyCrafted(PLAYER_A, PAPER, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void alreadyFullSpecIsNotExceededAndAloneYieldsFalse() {
            TaskCrafting task = singleSpecAmountTask(2);

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 2));
            assertTrue(task.isComplete(PLAYER_A));

            assertFalse(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void zeroOrNegativeProducedChangesNothing() {
            TaskCrafting task = singleSpecAmountTask(3);

            assertFalse(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 0));
            assertFalse(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, -5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
            assertEquals(0, userProgressEntryCount(task));
        }

        @Test
        void nullPlayerChangesNothing() {
            TaskCrafting task = singleSpecAmountTask(3);

            assertFalse(task.applyCrafted(null, STONE, 0, false, false, null, 5));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertEquals(0, userProgressEntryCount(task));
        }

        @Test
        void completedPlayerChangesNothing() {
            TaskCrafting task = singleSpecAmountTask(2);

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 10));
            assertTrue(task.isComplete(PLAYER_A));

            assertFalse(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void progressIsKeptPerPlayer() {
            TaskCrafting task = singleSpecAmountTask(3);

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));

            assertTrue(task.applyCrafted(PLAYER_B, STONE, 0, false, false, null, 2));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));
            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void oreDictBranchCountsWhenCallerReportsMatch() {
            TaskCrafting task = new TaskCrafting();
            task.requiredItems.add(specOf("", 0, 2, "logWood"));

            assertFalse(task.applyCrafted(PLAYER_A, LOG, 0, false, false, null, 10));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertEquals(0, userProgressEntryCount(task));

            assertTrue(task.applyCrafted(PLAYER_A, LOG, 0, false, true, null, 10));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void metaIsIgnoredOnlyForDamageableTarget() {
            TaskCrafting task = exactMetaTask();

            assertFalse(task.applyCrafted(PLAYER_A, STONE, 9, false, false, null, 10));
            assertTrue(task.applyCrafted(PLAYER_A, STONE, 9, true, false, null, 10));
            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void nbtMismatchCountsNothingWhenNbtIsChecked() {
            TaskCrafting task = new TaskCrafting();
            ItemTypeSpec spec = specOf(STONE, 0, 1, "");
            spec.tags.setInteger("a", 1);
            task.requiredItems.add(spec);
            task.ignoreNBT = false;
            NBTTagCompound mismatch = new NBTTagCompound();
            mismatch.setInteger("a", 2);

            assertFalse(task.applyCrafted(PLAYER_A, STONE, 0, false, false, mismatch, 10));
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
            assertEquals(0, userProgressEntryCount(task));

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, spec.tags, 10));
            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void allowFlagsDoNotGateCounting() {
            TaskCrafting task = sameItemTwoSpecTask(2, 3);
            task.allowCraft = false;
            task.allowSmelt = false;
            task.allowAnvil = false;
            task.allowCraftedFromStatistics = false;

            assertTrue(task.applyCrafted(PLAYER_A, STONE, 0, false, false, null, 10));
            assertArrayEquals(new int[] {2, 3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesCraftingRegistryName() {
            assertEquals("bq_standard:crafting", FactoryTaskCrafting.INSTANCE.getRegistryName().toString());
        }

        @Test
        void factoryCreatesCraftingTasks() {
            TaskCrafting task = FactoryTaskCrafting.INSTANCE.createNew();

            assertTrue(task instanceof TaskCrafting);
            assertTrue(task.requiredItems.isEmpty());
            assertTrue(task.partialMatch);
            assertTrue(task.ignoreNBT);
            assertTrue(task.allowCraft);
            assertTrue(task.allowSmelt);
            assertFalse(task.allowAnvil);
            assertFalse(task.allowCraftedFromStatistics);
            assertNotSame(FactoryTaskCrafting.INSTANCE.createNew(), FactoryTaskCrafting.INSTANCE.createNew());
        }

        @Test
        void factoryLoadsTaskFromEmptyDataKeepingAllowDefaults() {
            TaskCrafting task = FactoryTaskCrafting.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(task instanceof TaskCrafting);
            assertEquals(0, task.requiredItems.size());
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
            assertTrue(task.allowCraft);
            assertTrue(task.allowSmelt);
            assertFalse(task.allowAnvil);
            assertFalse(task.allowCraftedFromStatistics);
        }

        @Test
        void factoryRebuildsTwoSpecConfig() {
            TaskCrafting source = new TaskCrafting();
            source.requiredItems.add(specOf(STONE, 3, 5, ""));
            source.requiredItems.add(specOf(LOG, -1, 2, "logWood"));
            source.allowAnvil = true;
            source.allowCraftedFromStatistics = true;
            source.allowCraft = false;

            TaskCrafting task = FactoryTaskCrafting.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertEquals(2, task.requiredItems.size());
            assertEquals(STONE, task.requiredItems.get(0).itemId);
            assertEquals(3, task.requiredItems.get(0).meta);
            assertEquals(5, task.requiredItems.get(0).amount);
            assertEquals(LOG, task.requiredItems.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, task.requiredItems.get(1).meta);
            assertEquals(2, task.requiredItems.get(1).amount);
            assertEquals("logWood", task.requiredItems.get(1).oreDict);
            assertTrue(task.allowAnvil);
            assertTrue(task.allowCraftedFromStatistics);
            assertFalse(task.allowCraft);
            assertTrue(task.allowSmelt);
            assertTrue(task.partialMatch);
            assertTrue(task.ignoreNBT);
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void registrationIsIdempotent() {
            StandardTaskFactories.register();
            StandardTaskFactories.register();
            StandardTaskFactories.register();

            assertEquals(1, countRegistrations("bq_standard:crafting"));
            assertEquals(1, countRegistrations("bq_standard:retrieval"));
            assertEquals(1, countRegistrations("bq_standard:block_break"));
        }

        @Test
        void registryHoldsCraftingFactory() {
            StandardTaskFactories.register();

            assertSame(FactoryTaskCrafting.INSTANCE, TaskRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:crafting")));
            assertTrue(TaskRegistry.INSTANCE.getAll().contains(FactoryTaskCrafting.INSTANCE));
        }

        @Test
        void registryCreatesCraftingTaskById() {
            StandardTaskFactories.register();

            Object task = TaskRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:crafting"));

            assertTrue(task instanceof TaskCrafting);
            assertEquals(FactoryTaskCrafting.INSTANCE.getRegistryName(), ((TaskCrafting) task).getFactoryID());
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

    private static TaskCrafting twoSpecTask() {
        TaskCrafting task = new TaskCrafting();
        task.requiredItems.add(specOf(STONE, 0, 1, ""));
        task.requiredItems.add(specOf(LOG, 0, 1, "logWood"));
        return task;
    }

    private static TaskCrafting exactMetaTask() {
        TaskCrafting task = new TaskCrafting();
        task.requiredItems.add(specOf(STONE, 3, 1, ""));
        return task;
    }

    private static TaskCrafting singleSpecAmountTask(int amount) {
        TaskCrafting task = new TaskCrafting();
        task.requiredItems.add(specOf(STONE, 0, amount, ""));
        return task;
    }

    private static TaskCrafting sameItemTwoSpecTask(int first, int second) {
        TaskCrafting task = new TaskCrafting();
        task.requiredItems.add(specOf(STONE, 0, first, ""));
        task.requiredItems.add(specOf(STONE, 0, second, ""));
        return task;
    }

    private static TaskCrafting threeSpecAmountTask(int first, int second, int third) {
        TaskCrafting task = new TaskCrafting();
        task.requiredItems.add(specOf(STONE, 0, first, ""));
        task.requiredItems.add(specOf(LOG, 0, second, ""));
        task.requiredItems.add(specOf(PAPER, 0, third, ""));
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

    private static int userProgressEntryCount(TaskCrafting task) {
        return NbtCompat.getListOrEmpty(task.writeProgressToNBT(new NBTTagCompound(), null), "userProgress").tagCount();
    }

    private static long countRegistrations(String registryName) {
        ResourceKey id = ResourceKey.parse(registryName);
        return TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> id.equals(factory.getRegistryName()))
            .count();
    }
}
