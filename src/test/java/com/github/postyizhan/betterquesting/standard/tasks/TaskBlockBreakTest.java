package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskBlockBreak;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskBlockBreakTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";

    @Nested
    class BlockTypeSpecTest {

        @Test
        void newSpecHasUpstreamDefaults() {
            BlockTypeSpec spec = new BlockTypeSpec();

            assertEquals("", spec.blockId);
            assertEquals(-1, spec.meta);
            assertEquals(1, spec.amount);
            assertEquals("", spec.oreDict);
            assertNotNull(spec.tags);
            assertTrue(spec.tags.getTags().isEmpty());
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            BlockTypeSpec source = new BlockTypeSpec();
            source.blockId = STONE;
            source.meta = 3;
            source.amount = 7;
            source.oreDict = "logWood";
            source.tags.setInteger("a", 1);
            source.tags.setString("CustomName", "Bob");

            BlockTypeSpec loaded = new BlockTypeSpec();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(STONE, loaded.blockId);
            assertEquals(3, loaded.meta);
            assertEquals(7, loaded.amount);
            assertEquals("logWood", loaded.oreDict);
            assertEquals(1, loaded.tags.getInteger("a"));
            assertEquals("Bob", loaded.tags.getString("CustomName"));
        }

        /**
         * Mirrors upstream {@code NbtBlockType.readFromNBT}, which reads with {@code getString} /
         * {@code getInteger} / {@code getCompoundTag}. Their absent-key defaults are an empty
         * string, {@code 0} and an empty compound, so an empty compound reads back as
         * {@code meta == 0} (an exact meta requirement), <em>not</em> the {@code -1} field default,
         * and {@code amount == 0}, not {@code 1}. This locks "field defaults differ from what an
         * empty compound yields"; the editor relies on it when loading freshly created tasks.
         */
        @Test
        void readingEmptyCompoundYieldsReaderDefaultsInsteadOfFieldDefaults() {
            BlockTypeSpec spec = new BlockTypeSpec();
            spec.blockId = STONE;
            spec.meta = -1;
            spec.amount = 1;
            spec.oreDict = "logWood";
            spec.tags.setInteger("a", 1);

            spec.readFromNBT(new NBTTagCompound());

            assertEquals("", spec.blockId);
            assertEquals(0, spec.meta);
            assertEquals(0, spec.amount);
            assertEquals("", spec.oreDict);
            assertNotNull(spec.tags);
            assertTrue(spec.tags.getTags().isEmpty());
        }

        @Test
        void writeToNbtAlwaysWritesEveryKey() {
            BlockTypeSpec spec = new BlockTypeSpec();
            NBTTagCompound target = new NBTTagCompound();

            NBTTagCompound written = spec.writeToNBT(target);

            assertSame(target, written);
            assertEquals(8, NbtCompat.getTagId(written, "blockID"));
            assertEquals(3, NbtCompat.getTagId(written, "meta"));
            assertEquals(10, NbtCompat.getTagId(written, "nbt"));
            assertEquals(3, NbtCompat.getTagId(written, "amount"));
            assertEquals(8, NbtCompat.getTagId(written, "oreDict"));
            assertEquals(-1, written.getInteger("meta"));
            assertEquals(1, written.getInteger("amount"));
            assertTrue(written.getCompoundTag("nbt").getTags().isEmpty());
        }

        @Test
        void nullFieldsStillWriteWellFormedValues() {
            BlockTypeSpec spec = new BlockTypeSpec();
            spec.blockId = null;
            spec.oreDict = null;
            spec.tags = null;

            NBTTagCompound written = spec.writeToNBT(new NBTTagCompound());

            assertEquals("", written.getString("blockID"));
            assertEquals("", written.getString("oreDict"));
            assertEquals(10, NbtCompat.getTagId(written, "nbt"));
            assertTrue(written.getCompoundTag("nbt").getTags().isEmpty());
        }

        /**
         * MITE's {@code getInteger} throws {@code ReportedException: Reading NBT data} on byte /
         * short tags, so the reader must go through the numeric-id-agnostic path.
         */
        @Test
        void numericFieldsAcceptByteAndShortTags() {
            NBTTagCompound byteTag = new NBTTagCompound();
            byteTag.setByte("meta", (byte) 3);
            byteTag.setShort("amount", (short) 7);
            BlockTypeSpec fromByte = new BlockTypeSpec();

            assertDoesNotThrow(() -> fromByte.readFromNBT(byteTag));

            assertEquals(3, fromByte.meta);
            assertEquals(7, fromByte.amount);
        }

        @Test
        void nonNumericAndNonStringFieldsReadAsReaderDefaults() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("meta", "junk");
            nbt.setString("amount", "junk");
            nbt.setInteger("blockID", 5);
            nbt.setInteger("oreDict", 5);
            BlockTypeSpec spec = new BlockTypeSpec();
            spec.blockId = STONE;

            assertDoesNotThrow(() -> spec.readFromNBT(nbt));

            assertEquals(0, spec.meta);
            assertEquals(0, spec.amount);
            assertEquals("", spec.blockId);
            assertEquals("", spec.oreDict);
        }

        @Test
        void nonCompoundNbtReadsAsEmptyCompound() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("nbt", "junk");
            BlockTypeSpec spec = new BlockTypeSpec();
            spec.tags.setInteger("a", 1);

            assertDoesNotThrow(() -> spec.readFromNBT(nbt));

            assertNotNull(spec.tags);
            assertTrue(spec.tags.getTags().isEmpty());
        }

        @Test
        void matchesSameIdAndMeta() {
            BlockTypeSpec spec = specOf(STONE, 3, 1, "");

            assertTrue(spec.matches(STONE, 3, false, null));
        }

        @Test
        void rejectsSameIdWithDifferentMeta() {
            BlockTypeSpec spec = specOf(STONE, 3, 1, "");

            assertFalse(spec.matches(STONE, 2, false, null));
        }

        @Test
        void rejectsDifferentIdWithSameMeta() {
            BlockTypeSpec spec = specOf(STONE, 3, 1, "");

            assertFalse(spec.matches(LOG, 3, false, null));
        }

        @Test
        void negativeMetaIsWildcard() {
            BlockTypeSpec spec = specOf(STONE, -1, 1, "");

            assertTrue(spec.matches(STONE, 0, false, null));
            assertTrue(spec.matches(STONE, 3, false, null));
            assertTrue(spec.matches(STONE, 15, false, null));
            assertFalse(spec.matches(LOG, 3, false, null));
        }

        @Test
        void oreDictionaryWildcardValueIsWildcard() {
            BlockTypeSpec spec = specOf(STONE, BlockTypeSpec.WILDCARD_META, 1, "");

            assertEquals(32767, BlockTypeSpec.WILDCARD_META);
            assertTrue(spec.matches(STONE, 0, false, null));
            assertTrue(spec.matches(STONE, 3, false, null));
            assertTrue(spec.matches(STONE, 32767, false, null));
            assertFalse(spec.matches(LOG, 3, false, null));
        }

        @Test
        void metaZeroIsExactNotWildcard() {
            BlockTypeSpec spec = specOf(STONE, 0, 1, "");

            assertTrue(spec.matches(STONE, 0, false, null));
            assertFalse(spec.matches(STONE, 1, false, null));
        }

        @Test
        void oreDictMatchRequiresDeclaredOreDict() {
            BlockTypeSpec declared = specOf("", -1, 1, "logWood");

            assertTrue(declared.matches(LOG, 3, true, null));
            assertTrue(declared.matches(STONE, 9, true, null));
            assertFalse(declared.matches(LOG, 3, false, null));
        }

        @Test
        void undeclaredOreDictIgnoresCallerOreDictMatch() {
            BlockTypeSpec undeclared = specOf("", -1, 1, "");

            assertFalse(undeclared.matches(STONE, 0, true, null));
            assertFalse(undeclared.matches(LOG, 3, true, null));
        }

        @Test
        void oreDictPathIgnoresMeta() {
            BlockTypeSpec spec = specOf(STONE, 3, 1, "pickaxe");

            assertTrue(spec.matches(LOG, 9, true, null));
        }

        @Test
        void idPathStillNeedsMetaWhenOreDictDeclared() {
            BlockTypeSpec spec = specOf(STONE, 3, 1, "pickaxe");

            assertTrue(spec.matches(STONE, 3, false, null));
            assertFalse(spec.matches(STONE, 9, false, null));
        }

        @Test
        void nbtMismatchRejectsIdPath() {
            BlockTypeSpec spec = specOf(STONE, -1, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertFalse(spec.matches(STONE, 0, false, candidate));
        }

        @Test
        void nbtMatchAcceptsIdPathAndIgnoresExtraCandidateKeys() {
            BlockTypeSpec spec = specOf(STONE, -1, 1, "");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);
            candidate.setString("extra", "ignored");

            assertTrue(spec.matches(STONE, 0, false, candidate));
        }

        @Test
        void nbtMismatchRejectsOreDictPath() {
            BlockTypeSpec spec = specOf("", -1, 1, "logWood");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertFalse(spec.matches(LOG, 0, true, candidate));
        }

        @Test
        void nbtMatchAcceptsOreDictPath() {
            BlockTypeSpec spec = specOf("", -1, 1, "logWood");
            spec.tags.setInteger("a", 1);
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);

            assertTrue(spec.matches(LOG, 0, true, candidate));
        }

        @Test
        void requiredTagsWithoutCandidateTagsIsRejected() {
            BlockTypeSpec spec = specOf(STONE, -1, 1, "");
            spec.tags.setInteger("a", 1);

            assertFalse(spec.matches(STONE, 0, false, null));
            assertFalse(spec.matches(STONE, 0, true, null));
        }

        @Test
        void emptySpecMatchesNothing() {
            BlockTypeSpec spec = specOf("", -1, 0, "");

            assertFalse(spec.matches(STONE, 0, false, null));
            assertFalse(spec.matches(STONE, 0, true, null));
        }

        @Test
        void nullCandidateIdAndTagsDoNotThrow() {
            BlockTypeSpec idSpec = specOf(STONE, -1, 1, "");
            BlockTypeSpec oreSpec = specOf("", -1, 1, "logWood");

            assertFalse(idSpec.matches(null, 0, false, null));
            assertFalse(idSpec.matches(null, 0, false, new NBTTagCompound()));
            assertFalse(idSpec.matches(null, 5, true, null));
            assertTrue(oreSpec.matches(null, 0, true, null));
            assertTrue(oreSpec.matches(STONE, 7, true, null));
        }
    }

    @Nested
    class TaskConfigTest {

        @Test
        void newTaskHasOneEmptySpec() {
            TaskBlockBreak task = new TaskBlockBreak();

            assertEquals(1, task.blockTypes.size());
            assertEquals("", task.blockTypes.get(0).blockId);
            assertEquals(-1, task.blockTypes.get(0).meta);
            assertEquals(1, task.blockTypes.get(0).amount);
            assertEquals("", task.blockTypes.get(0).oreDict);
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void taskReportsFactoryIdAndName() {
            TaskBlockBreak task = new TaskBlockBreak();

            assertEquals(ResourceKey.parse("bq_standard:block_break"), task.getFactoryID());
            assertEquals("bq_standard.task.block_break", task.getUnlocalisedName());
        }

        @Test
        void readsBlocksList() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("blocks", blocksList(specNbt(STONE, 3, 5, ""), specNbt(LOG, -1, 2, "logWood")));
            TaskBlockBreak task = new TaskBlockBreak();

            task.readFromNBT(nbt);

            assertEquals(2, task.blockTypes.size());
            assertEquals(STONE, task.blockTypes.get(0).blockId);
            assertEquals(3, task.blockTypes.get(0).meta);
            assertEquals(5, task.blockTypes.get(0).amount);
            assertEquals("", task.blockTypes.get(0).oreDict);
            assertEquals(LOG, task.blockTypes.get(1).blockId);
            assertEquals(-1, task.blockTypes.get(1).meta);
            assertEquals(2, task.blockTypes.get(1).amount);
            assertEquals("logWood", task.blockTypes.get(1).oreDict);
        }

        @Test
        void readingClearsExistingSpecsFirst() {
            TaskBlockBreak task = new TaskBlockBreak();
            task.blockTypes.add(new BlockTypeSpec());

            task.readFromNBT(new NBTTagCompound());

            assertEquals(0, task.blockTypes.size());
        }

        @Test
        void nonCompoundBlocksElementsAreSkipped() {
            NBTTagList list = new NBTTagList();
            list.appendTag(new NBTTagString("", "junk"));
            list.appendTag(specNbt(STONE, 0, 1, ""));
            list.appendTag(new NBTTagInt("", 5));
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("blocks", list);
            TaskBlockBreak task = new TaskBlockBreak();

            task.readFromNBT(nbt);

            assertEquals(1, task.blockTypes.size());
            assertEquals(STONE, task.blockTypes.get(0).blockId);
        }

        @Test
        void nonListBlocksKeyReadsAsNoSpecs() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("blocks", "junk");
            TaskBlockBreak task = new TaskBlockBreak();

            assertDoesNotThrow(() -> task.readFromNBT(nbt));

            assertEquals(0, task.blockTypes.size());
        }

        @Test
        void legacyKeysAppendOneSpec() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("blockID", STONE);
            nbt.setInteger("blockMeta", 3);
            nbt.setInteger("amount", 5);
            NBTTagCompound blockNbt = new NBTTagCompound();
            blockNbt.setInteger("a", 1);
            nbt.setTag("blockNBT", blockNbt);
            TaskBlockBreak task = new TaskBlockBreak();

            task.readFromNBT(nbt);

            assertEquals(1, task.blockTypes.size());
            assertEquals(STONE, task.blockTypes.get(0).blockId);
            assertEquals(3, task.blockTypes.get(0).meta);
            assertEquals(5, task.blockTypes.get(0).amount);
            assertEquals("", task.blockTypes.get(0).oreDict);
            assertEquals(1, task.blockTypes.get(0).tags.getInteger("a"));
        }

        @Test
        void legacyBlockIdIsAppendedEvenWhenEmpty() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("blockID", "");
            TaskBlockBreak task = new TaskBlockBreak();

            task.readFromNBT(nbt);

            assertEquals(1, task.blockTypes.size());
            assertEquals("", task.blockTypes.get(0).blockId);
            assertEquals(0, task.blockTypes.get(0).meta);
            assertEquals(0, task.blockTypes.get(0).amount);
        }

        @Test
        void nonStringBlockIdIsIgnored() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("blockID", 5);
            TaskBlockBreak task = new TaskBlockBreak();

            task.readFromNBT(nbt);

            assertEquals(0, task.blockTypes.size());
        }

        @Test
        void legacyBlockNbtNotCompoundLeavesEmptyCompound() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("blockID", STONE);
            nbt.setString("blockNBT", "junk");
            TaskBlockBreak task = new TaskBlockBreak();

            task.readFromNBT(nbt);

            assertEquals(1, task.blockTypes.size());
            assertNotNull(task.blockTypes.get(0).tags);
            assertTrue(task.blockTypes.get(0).tags.getTags().isEmpty());
        }

        @Test
        void legacyNumericKeysAcceptByteAndShortTags() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("blockID", STONE);
            nbt.setByte("blockMeta", (byte) 3);
            nbt.setShort("amount", (short) 5);
            TaskBlockBreak task = new TaskBlockBreak();

            assertDoesNotThrow(() -> task.readFromNBT(nbt));

            assertEquals(3, task.blockTypes.get(0).meta);
            assertEquals(5, task.blockTypes.get(0).amount);
        }

        @Test
        void legacyKeysMissingNumericFieldsReadAsZero() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("blockID", STONE);
            TaskBlockBreak task = new TaskBlockBreak();

            task.readFromNBT(nbt);

            assertEquals(0, task.blockTypes.get(0).meta);
            assertEquals(0, task.blockTypes.get(0).amount);
        }

        @Test
        void bothBlocksListAndLegacyKeysAppendToThree() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("blocks", blocksList(specNbt(STONE, 3, 5, ""), specNbt(LOG, -1, 2, "logWood")));
            nbt.setString("blockID", "minecraft:cobblestone");
            nbt.setInteger("blockMeta", 0);
            nbt.setInteger("amount", 9);
            TaskBlockBreak task = new TaskBlockBreak();

            task.readFromNBT(nbt);

            assertEquals(3, task.blockTypes.size());
            assertEquals(STONE, task.blockTypes.get(0).blockId);
            assertEquals(LOG, task.blockTypes.get(1).blockId);
            assertEquals("minecraft:cobblestone", task.blockTypes.get(2).blockId);
            assertEquals(0, task.blockTypes.get(2).meta);
            assertEquals(9, task.blockTypes.get(2).amount);
        }

        @Test
        void writeToNbtWritesBlocksListWithSameCount() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 3, 5, ""));
            task.blockTypes.add(specOf(LOG, -1, 2, "logWood"));
            NBTTagCompound target = new NBTTagCompound();

            NBTTagCompound written = task.writeToNBT(target);

            assertSame(target, written);
            assertEquals(9, NbtCompat.getTagId(written, "blocks"));
            NBTTagList list = NbtCompat.getListOrEmpty(written, "blocks");
            assertEquals(2, list.tagCount());
            assertEquals(STONE, NbtCompat.getCompoundAt(list, 0).getString("blockID"));
            assertEquals(3, NbtCompat.getCompoundAt(list, 0).getInteger("meta"));
            assertEquals(LOG, NbtCompat.getCompoundAt(list, 1).getString("blockID"));
            assertEquals("logWood", NbtCompat.getCompoundAt(list, 1).getString("oreDict"));
        }

        @Test
        void emptyTaskWritesEmptyBlocksList() {
            TaskBlockBreak task = emptySpecTask();

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertTrue(written.hasKey("blocks"));
            assertEquals(9, NbtCompat.getTagId(written, "blocks"));
            assertEquals(0, NbtCompat.getListOrEmpty(written, "blocks").tagCount());
        }

        @Test
        void legacyKeysAreNotWrittenBack() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("blockID", STONE);
            nbt.setInteger("blockMeta", 3);
            nbt.setInteger("amount", 5);
            TaskBlockBreak task = new TaskBlockBreak();
            task.readFromNBT(nbt);

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertFalse(written.hasKey("blockID"));
            assertFalse(written.hasKey("blockMeta"));
            assertFalse(written.hasKey("blockNBT"));
            assertFalse(written.hasKey("amount"));
            assertEquals(1, NbtCompat.getListOrEmpty(written, "blocks").tagCount());
        }

        @Test
        void configRoundTripsThroughNbt() {
            TaskBlockBreak source = emptySpecTask();
            source.blockTypes.add(specOf(STONE, 3, 5, ""));
            BlockTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setString("CustomName", "Bob");
            source.blockTypes.add(tagged);

            TaskBlockBreak loaded = new TaskBlockBreak();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(2, loaded.blockTypes.size());
            assertEquals(STONE, loaded.blockTypes.get(0).blockId);
            assertEquals(3, loaded.blockTypes.get(0).meta);
            assertEquals(5, loaded.blockTypes.get(0).amount);
            assertEquals(LOG, loaded.blockTypes.get(1).blockId);
            assertEquals(-1, loaded.blockTypes.get(1).meta);
            assertEquals(2, loaded.blockTypes.get(1).amount);
            assertEquals("logWood", loaded.blockTypes.get(1).oreDict);
            assertEquals("Bob", loaded.blockTypes.get(1).tags.getString("CustomName"));
        }
    }

    @Nested
    class ProgressArrayTest {

        @Test
        void progressArrayLengthMatchesSpecCountAndStartsZeroed() {
            TaskBlockBreak task = twoSpecTask();

            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_B));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(null));
            assertEquals(2, task.getUsersProgress(PLAYER_A).length);
        }

        @Test
        void noSpecsYieldsEmptyProgressArray() {
            TaskBlockBreak task = emptySpecTask();

            assertEquals(0, task.getUsersProgress(PLAYER_A).length);
            assertEquals(0, task.getUsersProgress(null).length);
        }

        @Test
        void returnedArrayIsACopyNotTheStoredOne() {
            TaskBlockBreak task = twoSpecTask();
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
            TaskBlockBreak task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4, 5})), false);

            int[] progress = task.getUsersProgress(PLAYER_A);
            assertEquals(2, progress.length);
            assertArrayEquals(new int[] {3, 4}, progress);
        }

        @Test
        void shortRecordIsPaddedWithZeroOnRead() {
            TaskBlockBreak task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3})), false);

            int[] progress = task.getUsersProgress(PLAYER_A);
            assertEquals(2, progress.length);
            assertArrayEquals(new int[] {3, 0}, progress);
        }

        @Test
        void progressIsKeptPerUser() {
            TaskBlockBreak task = twoSpecTask();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2})), false);

            assertArrayEquals(new int[] {3, 4}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, task.getUsersProgress(PLAYER_B));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(UUID.fromString("00000000-0000-0000-0000-00000000000c")));
        }

        @Test
        void progressRoundTripsThroughNbt() {
            TaskBlockBreak source = twoSpecTask();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4}), entry(PLAYER_B, new int[] {0, 2})), false);

            TaskBlockBreak loaded = twoSpecTask();
            loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertArrayEquals(new int[] {3, 4}, loaded.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 2}, loaded.getUsersProgress(PLAYER_B));
        }

        @Test
        void specCountChangeMakesOldRecordReadAsZeroes() {
            TaskBlockBreak task = twoSpecTask();
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, new int[] {3, 4})), false);
            assertArrayEquals(new int[] {3, 4}, task.getUsersProgress(PLAYER_A));

            task.readFromNBT(blocksNbt(specNbt(STONE, 0, 1, ""), specNbt(LOG, 0, 1, ""), specNbt(STONE, 1, 1, "")));

            assertArrayEquals(new int[] {0, 0, 0}, task.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class ProgressNbtTest {

        @Test
        void writeThenReadRestoresValues() {
            TaskBlockBreak task = twoSpecTask();
            NBTTagCompound nbt = new NBTTagCompound();
            task.writeUserProgressToNBT(nbt, new int[] {3, 4});

            assertEquals(11, NbtCompat.getTagId(nbt, "data"));
            assertArrayEquals(new int[] {3, 4}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void writeCopiesTheArrayInsteadOfAliasingIt() {
            TaskBlockBreak task = twoSpecTask();
            int[] progress = {3, 4};
            NBTTagCompound nbt = new NBTTagCompound();
            task.writeUserProgressToNBT(nbt, progress);
            progress[0] = 99;

            assertArrayEquals(new int[] {3, 4}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void nullProgressWritesEmptyIntArrayWithoutThrowing() {
            TaskBlockBreak task = twoSpecTask();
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
            TaskBlockBreak task = twoSpecTask();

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
            TaskBlockBreak task = twoSpecTask();

            assertArrayEquals(new int[] {3, 4}, task.readUserProgressFromNBT(overlong));
            assertArrayEquals(new int[] {3, 0}, task.readUserProgressFromNBT(shortList));
        }

        @Test
        void legacyListAcceptsEveryNumericTagType() {
            NBTTagList list = new NBTTagList();
            list.appendTag(new NBTTagByte("", (byte) 1));
            list.appendTag(new NBTTagShort("", (short) 2));
            list.appendTag(new NBTTagInt("", 3));
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("data", list);
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 1, ""));
            task.blockTypes.add(specOf(LOG, 0, 1, ""));
            task.blockTypes.add(specOf(STONE, 1, 1, ""));

            int[] progress = task.readUserProgressFromNBT(nbt);

            assertArrayEquals(new int[] {1, 2, 3}, progress);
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
            TaskBlockBreak task = twoSpecTask();

            int[] progress = task.readUserProgressFromNBT(nbt);

            assertArrayEquals(new int[] {3, 0}, progress);
        }

        @Test
        void missingDataKeyReadsAsZeroes() {
            TaskBlockBreak task = twoSpecTask();

            assertArrayEquals(new int[] {0, 0}, task.readUserProgressFromNBT(new NBTTagCompound()));
        }

        @Test
        void wrongTypeDataKeyReadsAsZeroesWithoutThrowing() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("data", "junk");
            TaskBlockBreak task = twoSpecTask();

            int[] progress = assertDoesNotThrow(() -> task.readUserProgressFromNBT(nbt));

            assertArrayEquals(new int[] {0, 0}, progress);
        }

        @Test
        void emptyIntArrayReadsAsZeroes() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setIntArray("data", new int[0]);
            TaskBlockBreak task = twoSpecTask();

            assertArrayEquals(new int[] {0, 0}, task.readUserProgressFromNBT(nbt));
        }

        @Test
        void legacyProgressSurvivesFullWriteReadCycle() {
            TaskBlockBreak legacy = twoSpecTask();
            legacy.readProgressFromNBT(progressNbt(legacyEntry(PLAYER_A, 3, 4)), false);

            assertArrayEquals(new int[] {3, 4}, legacy.getUsersProgress(PLAYER_A));

            TaskBlockBreak loaded = twoSpecTask();
            loaded.readProgressFromNBT(legacy.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertArrayEquals(new int[] {3, 4}, loaded.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class MatchesSpecTest {

        @Test
        void delegatesToTheSpecAtThatIndex() {
            TaskBlockBreak task = twoSpecTask();

            assertTrue(task.matchesSpec(0, STONE, 0, false, null));
            assertFalse(task.matchesSpec(0, LOG, 0, false, null));
            assertTrue(task.matchesSpec(1, LOG, 5, false, null));
            assertFalse(task.matchesSpec(1, STONE, 5, false, null));
        }

        @Test
        void negativeAndOverflowingIndexMatchNothing() {
            TaskBlockBreak task = twoSpecTask();

            assertFalse(task.matchesSpec(-1, STONE, 0, false, null));
            assertFalse(task.matchesSpec(2, STONE, 0, false, null));
            assertFalse(task.matchesSpec(Integer.MAX_VALUE, STONE, 0, false, null));
        }
    }

    @Nested
    class AdvanceTest {

        @Test
        void advancesOnlyTheMatchingSpec() {
            TaskBlockBreak task = twoSpecTask();
            int[] progress = {0, 0};

            assertTrue(task.advance(progress, STONE, 0, false, null));

            assertArrayEquals(new int[] {1, 0}, progress);
        }

        @Test
        void advancesSecondSpecWhenItMatches() {
            TaskBlockBreak task = twoSpecTask();
            int[] progress = {0, 0};

            assertTrue(task.advance(progress, LOG, 3, false, null));

            assertArrayEquals(new int[] {0, 1}, progress);
        }

        @Test
        void noMatchReturnsFalseAndLeavesArrayUnchanged() {
            TaskBlockBreak task = twoSpecTask();
            int[] progress = {2, 1};

            assertFalse(task.advance(progress, "minecraft:dirt", 0, false, null));
            assertFalse(task.advance(progress, STONE, 0, true, null));
            assertFalse(task.advance(progress, null, 0, false, null));

            assertArrayEquals(new int[] {2, 1}, progress);
        }

        @Test
        void nbtMismatchDoesNotAdvance() {
            TaskBlockBreak task = twoSpecTask();
            task.blockTypes.get(0).tags.setInteger("a", 1);
            int[] progress = {0, 0};
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 2);

            assertFalse(task.advance(progress, STONE, 0, false, candidate));

            assertArrayEquals(new int[] {0, 0}, progress);
        }

        @Test
        void nbtMatchAdvances() {
            TaskBlockBreak task = twoSpecTask();
            task.blockTypes.get(0).tags.setInteger("a", 1);
            int[] progress = {0, 0};
            NBTTagCompound candidate = new NBTTagCompound();
            candidate.setInteger("a", 1);

            assertTrue(task.advance(progress, STONE, 0, false, candidate));

            assertArrayEquals(new int[] {1, 0}, progress);
        }

        @Test
        void fullSpecReturnsFalseAndDoesNotAdvance() {
            TaskBlockBreak task = twoSpecTask();
            task.blockTypes.get(0).amount = 2;
            int[] progress = {2, 0};

            assertFalse(task.advance(progress, STONE, 0, false, null));

            assertArrayEquals(new int[] {2, 0}, progress);
        }

        @Test
        void aboveAmountReturnsFalseAndDoesNotAdvance() {
            TaskBlockBreak task = twoSpecTask();
            int[] progress = {7, 0};

            assertFalse(task.advance(progress, STONE, 0, false, null));

            assertArrayEquals(new int[] {7, 0}, progress);
        }

        @Test
        void nullProgressReturnsFalse() {
            TaskBlockBreak task = twoSpecTask();

            assertFalse(task.advance(null, STONE, 0, false, null));
        }

        @Test
        void lengthMismatchReturnsFalseAndLeavesArrayUnchanged() {
            TaskBlockBreak task = twoSpecTask();
            int[] tooLong = {0, 0, 0};
            int[] tooShort = {0};

            assertFalse(task.advance(tooLong, STONE, 0, false, null));
            assertFalse(task.advance(tooShort, STONE, 0, false, null));

            assertArrayEquals(new int[] {0, 0, 0}, tooLong);
            assertArrayEquals(new int[] {0}, tooShort);
        }

        @Test
        void emptySpecListReturnsFalse() {
            TaskBlockBreak task = emptySpecTask();
            int[] progress = {};

            assertFalse(task.advance(progress, STONE, 0, false, null));

            assertEquals(0, progress.length);
        }

        @Test
        void zeroAmountSpecNeverAdvances() {
            TaskBlockBreak task = twoSpecTask();
            task.blockTypes.get(0).amount = 0;
            int[] progress = {0, 0};

            assertFalse(task.advance(progress, STONE, 0, false, null));

            assertArrayEquals(new int[] {0, 0}, progress);
        }

        @Test
        void twoMatchingSpecsAdvanceOnlyTheFirst() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, -1, 3, ""));
            task.blockTypes.add(specOf(STONE, 0, 3, ""));
            int[] progress = {0, 0};

            assertTrue(task.advance(progress, STONE, 0, false, null));

            assertArrayEquals(new int[] {1, 0}, progress);
        }

        @Test
        void fullFirstMatchDoesNotFallThroughToLaterSpec() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, -1, 1, ""));
            task.blockTypes.add(specOf(STONE, 0, 3, ""));
            int[] progress = {1, 0};

            assertFalse(task.advance(progress, STONE, 0, false, null));

            assertArrayEquals(new int[] {1, 0}, progress);
        }

        @Test
        void oreDictMatchAdvancesDeclaredSpecOnly() {
            TaskBlockBreak task = twoSpecTask();
            int[] progress = {0, 0};

            assertTrue(task.advance(progress, "minecraft:log2", 0, true, null));

            assertArrayEquals(new int[] {0, 1}, progress);
        }

        @Test
        void repeatedAdvancesStopAtAmount() {
            TaskBlockBreak task = twoSpecTask();
            task.blockTypes.get(0).amount = 2;
            int[] progress = {0, 0};

            assertTrue(task.advance(progress, STONE, 0, false, null));
            assertTrue(task.advance(progress, STONE, 1, false, null));
            assertFalse(task.advance(progress, STONE, 2, false, null));

            assertArrayEquals(new int[] {2, 0}, progress);
        }
    }

    @Nested
    class IsSatisfiedTest {

        @Test
        void allSpecsAtAmountIsSatisfied() {
            TaskBlockBreak task = twoSpecTask();

            assertTrue(task.isSatisfied(new int[] {1, 1}));
            assertTrue(task.isSatisfied(new int[] {5, 9}));
        }

        @Test
        void anySpecShortByOneIsNotSatisfied() {
            TaskBlockBreak task = twoSpecTask();

            assertFalse(task.isSatisfied(new int[] {0, 1}));
            assertFalse(task.isSatisfied(new int[] {1, 0}));
            assertFalse(task.isSatisfied(new int[] {0, 0}));
        }

        @Test
        void boundaryIsInclusive() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 3, ""));

            assertFalse(task.isSatisfied(new int[] {2}));
            assertTrue(task.isSatisfied(new int[] {3}));
            assertTrue(task.isSatisfied(new int[] {4}));
        }

        @Test
        void zeroAmountSpecIsSatisfiedByZero() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 0, ""));

            assertTrue(task.isSatisfied(new int[] {0}));
        }

        @Test
        void emptySpecListIsSatisfied() {
            TaskBlockBreak task = emptySpecTask();

            assertTrue(task.isSatisfied(new int[0]));
            assertTrue(task.isSatisfied(null));
            assertTrue(task.isSatisfied(new int[] {1, 2, 3}));
        }

        @Test
        void nullProgressWithSpecsIsNotSatisfied() {
            assertFalse(twoSpecTask().isSatisfied(null));
        }

        @Test
        void lengthMismatchIsNotSatisfied() {
            TaskBlockBreak task = twoSpecTask();

            assertFalse(task.isSatisfied(new int[] {1}));
            assertFalse(task.isSatisfied(new int[] {1, 1, 1}));
        }

        @Test
        void satisfiedAgreesWithAdvanceSequence() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 2, ""));
            task.blockTypes.add(specOf(LOG, 0, 1, ""));
            int[] progress = new int[2];

            assertFalse(task.isSatisfied(progress));
            task.advance(progress, STONE, 0, false, null);
            assertFalse(task.isSatisfied(progress));
            task.advance(progress, STONE, 0, false, null);
            assertFalse(task.isSatisfied(progress));
            task.advance(progress, LOG, 0, false, null);

            assertArrayEquals(new int[] {2, 1}, progress);
            assertTrue(task.isSatisfied(progress));
        }
    }

    @Nested
    class ApplyTest {

        @Test
        void matchingBreakAdvancesOnceAndStaysIncomplete() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 3, ""));

            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));

            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void breakingUpToAmountCompletesTheTask() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 3, ""));

            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));
            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));
            assertFalse(task.isComplete(PLAYER_A));
            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));

            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void completedPlayerIsNotAdvancedAgain() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 3, ""));
            for (int i = 0; i < 3; i++) {
                assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));
            }

            assertFalse(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));

            assertArrayEquals(new int[] {3}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void unmatchedBlockReturnsFalseAndKeepsProgress() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 3, ""));
            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));

            assertFalse(task.applyBlockBreak(PLAYER_A, LOG, 0, false, null));
            assertFalse(task.applyBlockBreak(PLAYER_A, STONE, 1, false, null));

            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void mismatchingTileNbtReturnsFalseAndKeepsProgress() {
            TaskBlockBreak task = emptySpecTask();
            BlockTypeSpec spec = specOf(STONE, 0, 3, "");
            spec.tags.setInteger("a", 1);
            task.blockTypes.add(spec);
            NBTTagCompound wrong = new NBTTagCompound();
            wrong.setInteger("a", 2);

            assertFalse(task.applyBlockBreak(PLAYER_A, STONE, 0, false, wrong));

            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void nullPlayerReturnsFalse() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 3, ""));

            assertFalse(task.applyBlockBreak(null, STONE, 0, false, null));

            assertFalse(task.isComplete(null));
        }

        @Test
        void playersAreIsolatedFromEachOther() {
            TaskBlockBreak task = emptySpecTask();
            task.blockTypes.add(specOf(STONE, 0, 2, ""));
            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));
            assertFalse(task.isComplete(PLAYER_A));
            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));

            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));

            assertFalse(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));

            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));

            assertTrue(task.applyBlockBreak(PLAYER_B, STONE, 0, false, null));

            assertArrayEquals(new int[] {1}, task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));
            assertTrue(task.isComplete(PLAYER_A));

            assertTrue(task.applyBlockBreak(PLAYER_B, STONE, 0, false, null));

            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {2}, task.getUsersProgress(PLAYER_B));
            assertTrue(task.isComplete(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_B));
        }

        @Test
        void completingOneSpecLeavesTheTaskOpenUntilAllAreDone() {
            TaskBlockBreak task = twoSpecTask();
            task.blockTypes.get(0).amount = 2;

            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));
            assertTrue(task.applyBlockBreak(PLAYER_A, STONE, 0, false, null));
            assertFalse(task.isComplete(PLAYER_A));
            assertTrue(task.applyBlockBreak(PLAYER_A, LOG, 3, true, null));

            assertArrayEquals(new int[] {2, 1}, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void progressSurvivesWriteReadCycle() {
            TaskBlockBreak source = emptySpecTask();
            source.blockTypes.add(specOf(STONE, 0, 3, ""));
            source.applyBlockBreak(PLAYER_A, STONE, 0, false, null);
            source.applyBlockBreak(PLAYER_A, STONE, 0, false, null);

            TaskBlockBreak loaded = emptySpecTask();
            loaded.blockTypes.add(specOf(STONE, 0, 3, ""));
            loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertArrayEquals(new int[] {2}, loaded.getUsersProgress(PLAYER_A));
            assertFalse(loaded.isComplete(PLAYER_A));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesBlockBreakRegistryName() {
            assertEquals("bq_standard:block_break", FactoryTaskBlockBreak.INSTANCE.getRegistryName().toString());
        }

        @Test
        void factoryCreatesBlockBreakTasks() {
            TaskBlockBreak task = FactoryTaskBlockBreak.INSTANCE.createNew();

            assertTrue(task instanceof TaskBlockBreak);
            assertEquals(1, task.blockTypes.size());
            assertNotSame(FactoryTaskBlockBreak.INSTANCE.createNew(), FactoryTaskBlockBreak.INSTANCE.createNew());
        }

        @Test
        void factoryLoadsTaskFromEmptyData() {
            TaskBlockBreak task = FactoryTaskBlockBreak.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(task instanceof TaskBlockBreak);
            assertEquals(0, task.blockTypes.size());
        }

        @Test
        void factoryRebuildsTwoSpecConfig() {
            NBTTagCompound nbt = blocksNbt(specNbt(STONE, 3, 5, ""), specNbt(LOG, -1, 2, "logWood"));

            TaskBlockBreak task = FactoryTaskBlockBreak.INSTANCE.loadFromData(nbt);

            assertEquals(2, task.blockTypes.size());
            assertEquals(STONE, task.blockTypes.get(0).blockId);
            assertEquals(3, task.blockTypes.get(0).meta);
            assertEquals(5, task.blockTypes.get(0).amount);
            assertEquals(LOG, task.blockTypes.get(1).blockId);
            assertEquals(-1, task.blockTypes.get(1).meta);
            assertEquals(2, task.blockTypes.get(1).amount);
            assertEquals("logWood", task.blockTypes.get(1).oreDict);
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void registrationIsIdempotent() {
            StandardTaskFactories.register();

            StandardTaskFactories.register();
            StandardTaskFactories.register();

            assertEquals(1, countRegistrations("bq_standard:block_break"));
            assertEquals(1, countRegistrations("bq_standard:checkbox"));
            assertEquals(1, countRegistrations("bq_standard:hunt"));
        }

        @Test
        void registryHoldsBlockBreakFactory() {
            StandardTaskFactories.register();

            assertSame(FactoryTaskBlockBreak.INSTANCE, TaskRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:block_break")));
            assertTrue(TaskRegistry.INSTANCE.getAll().contains(FactoryTaskBlockBreak.INSTANCE));
        }

        @Test
        void registryCreatesBlockBreakTaskById() {
            StandardTaskFactories.register();

            Object task = TaskRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:block_break"));

            assertTrue(task instanceof TaskBlockBreak);
            assertEquals(FactoryTaskBlockBreak.INSTANCE.getRegistryName(), ((TaskBlockBreak) task).getFactoryID());
        }
    }

    private static BlockTypeSpec specOf(String blockId, int meta, int amount, String oreDict) {
        BlockTypeSpec spec = new BlockTypeSpec();
        spec.blockId = blockId;
        spec.meta = meta;
        spec.amount = amount;
        spec.oreDict = oreDict;
        return spec;
    }

    private static NBTTagCompound specNbt(String blockId, int meta, int amount, String oreDict) {
        return specOf(blockId, meta, amount, oreDict).writeToNBT(new NBTTagCompound());
    }

    private static NBTTagList blocksList(NBTTagCompound... specs) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound spec : specs) {
            list.appendTag(spec);
        }
        return list;
    }

    private static NBTTagCompound blocksNbt(NBTTagCompound... specs) {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("blocks", blocksList(specs));
        return nbt;
    }

    private static NBTTagList intList(int... values) {
        NBTTagList list = new NBTTagList();
        for (int value : values) {
            list.appendTag(new NBTTagInt("", value));
        }
        return list;
    }

    private static TaskBlockBreak emptySpecTask() {
        TaskBlockBreak task = new TaskBlockBreak();
        task.readFromNBT(new NBTTagCompound());
        assertEquals(0, task.blockTypes.size());
        return task;
    }

    private static TaskBlockBreak twoSpecTask() {
        TaskBlockBreak task = emptySpecTask();
        task.blockTypes.add(specOf(STONE, -1, 1, ""));
        task.blockTypes.add(specOf(LOG, -1, 1, "logWood"));
        return task;
    }

    private static NBTTagCompound entry(UUID uuid, int[] progress) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        TaskBlockBreak task = new TaskBlockBreak();
        task.blockTypes.clear();
        task.blockTypes.add(new BlockTypeSpec());
        task.blockTypes.add(new BlockTypeSpec());
        task.writeUserProgressToNBT(entry, progress);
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

    private static long countRegistrations(String registryName) {
        ResourceKey id = ResourceKey.parse(registryName);
        return TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> id.equals(factory.getRegistryName()))
            .count();
    }
}
