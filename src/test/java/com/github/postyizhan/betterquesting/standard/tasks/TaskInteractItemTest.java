package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskInteractItem;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskInteractItemTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID PLAYER_C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";
    private static final String STICK = "minecraft:stick";
    private static final String PAPER = "minecraft:paper";

    @Nested
    class ConfigTest {

        @Test
        void newTaskHasUpstreamDefaults() {
            TaskInteractItem task = new TaskInteractItem();

            assertNull(task.targetItem);
            assertNotNull(task.targetBlock);
            assertEquals("", task.targetBlock.blockId);
            assertEquals(-1, task.targetBlock.meta);
            assertTrue(task.partialMatch);
            assertTrue(task.ignoreNBT);
            assertTrue(task.onInteract);
            assertFalse(task.onHit);
            assertEquals(1, task.required);
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            TaskInteractItem source = new TaskInteractItem();
            source.targetItem = itemSpec(STICK, 3, 2, "");
            source.targetItem.tags.setString("CustomName", "Bob");
            source.targetBlock.blockId = STONE;
            source.targetBlock.meta = 5;
            source.targetBlock.oreDict = "pickaxe";
            source.targetBlock.tags.setInteger("a", 1);
            source.partialMatch = false;
            source.ignoreNBT = false;
            source.onInteract = false;
            source.onHit = true;
            source.required = 7;

            TaskInteractItem loaded = new TaskInteractItem();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertNotNull(loaded.targetItem);
            assertEquals(STICK, loaded.targetItem.itemId);
            assertEquals(3, loaded.targetItem.meta);
            assertEquals(2, loaded.targetItem.amount);
            assertEquals("Bob", loaded.targetItem.tags.getString("CustomName"));
            assertEquals(STONE, loaded.targetBlock.blockId);
            assertEquals(5, loaded.targetBlock.meta);
            assertEquals("pickaxe", loaded.targetBlock.oreDict);
            assertEquals(1, loaded.targetBlock.tags.getInteger("a"));
            assertFalse(loaded.partialMatch);
            assertFalse(loaded.ignoreNBT);
            assertFalse(loaded.onInteract);
            assertTrue(loaded.onHit);
            assertEquals(7, loaded.required);
        }

        @Test
        void writeToNbtAlwaysWritesEveryKey() {
            TaskInteractItem task = new TaskInteractItem();

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertEquals(10, NbtCompat.getTagId(written, "item"));
            assertTrue(written.getCompoundTag("item").getTags().isEmpty());
            assertEquals(10, NbtCompat.getTagId(written, "block"));
            assertEquals(1, NbtCompat.getTagId(written, "ignoreNbt"));
            assertEquals(1, NbtCompat.getTagId(written, "partialMatch"));
            assertEquals(3, NbtCompat.getTagId(written, "requiredUses"));
            assertEquals(1, NbtCompat.getTagId(written, "onInteract"));
            assertEquals(1, NbtCompat.getTagId(written, "onHit"));
            assertFalse(written.hasKey("ignoreNBT"));
            assertEquals(1, written.getInteger("requiredUses"));
            assertTrue(written.getBoolean("ignoreNbt"));
            assertTrue(written.getBoolean("onInteract"));
            assertFalse(written.getBoolean("onHit"));
        }

        @Test
        void writeToNbtWritesItemCompoundWithUpstreamStackKeys() {
            TaskInteractItem task = new TaskInteractItem();
            task.targetItem = itemSpec(STICK, BlockTypeSpec.WILDCARD_META, 4, "stickWood");

            NBTTagCompound item = task.writeToNBT(new NBTTagCompound()).getCompoundTag("item");

            assertEquals(STICK, item.getString("id"));
            assertEquals(4, item.getInteger("Count"));
            assertEquals(32767, item.getInteger("Damage"));
            assertEquals("stickWood", item.getString("OreDict"));
            assertEquals(10, NbtCompat.getTagId(item, "tag"));
        }

        @Test
        void writeToNbtWritesBlockCompoundWithUpstreamKeys() {
            TaskInteractItem task = blockTask(STONE, 5);
            task.targetBlock.amount = 3;

            NBTTagCompound block = task.writeToNBT(new NBTTagCompound()).getCompoundTag("block");

            assertEquals(STONE, block.getString("blockID"));
            assertEquals(5, block.getInteger("meta"));
            assertEquals(3, block.getInteger("amount"));
            assertEquals("", block.getString("oreDict"));
            assertEquals(10, NbtCompat.getTagId(block, "nbt"));
        }

        /**
         * Mirrors upstream {@code TaskInteractItem.readFromNBT}, which reads the booleans with
         * {@code getBoolean} and {@code requiredUses} with {@code getInteger}. Their absent-key
         * defaults are {@code false} and {@code 0}, so an empty compound reads back with
         * {@code ignoreNbt == false} and {@code onInteract == false}, the opposite of the field
         * defaults. This is the upstream contract, not a bug.
         */
        @Test
        void readingEmptyCompoundYieldsUpstreamDefaultsInsteadOfFieldDefaults() {
            TaskInteractItem task = new TaskInteractItem();

            task.readFromNBT(new NBTTagCompound());

            assertNull(task.targetItem);
            assertEquals("", task.targetBlock.blockId);
            assertEquals(0, task.required);
            assertFalse(task.ignoreNBT);
            assertFalse(task.partialMatch);
            assertFalse(task.onInteract);
            assertFalse(task.onHit);
        }

        @Test
        void emptyItemCompoundReadsAsNullTargetItem() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("item", new NBTTagCompound());
            TaskInteractItem task = new TaskInteractItem();

            task.readFromNBT(nbt);

            assertNull(task.targetItem);
        }

        /**
         * Upstream's {@code loadItemStackFromNBT} returns {@code null} when the registry has no
         * item under the stored name (BigItemStack.java:159-169), so a present but blank
         * {@code id} reads as no target item rather than a restriction nothing can satisfy.
         */
        @Test
        void blankItemIdReadsAsNullTargetItem() {
            NBTTagCompound emptyId = new NBTTagCompound();
            emptyId.setString("id", "");
            NBTTagCompound whitespaceId = new NBTTagCompound();
            whitespaceId.setString("id", "   ");
            TaskInteractItem fromEmpty = new TaskInteractItem();
            TaskInteractItem fromWhitespace = new TaskInteractItem();

            fromEmpty.readFromNBT(nested("item", emptyId));
            fromWhitespace.readFromNBT(nested("item", whitespaceId));

            assertNull(fromEmpty.targetItem);
            assertNull(fromWhitespace.targetItem);
        }

        @Test
        void rereadingWithoutItemKeyClearsOldTargetItem() {
            TaskInteractItem task = new TaskInteractItem();
            NBTTagCompound withItem = new NBTTagCompound();
            withItem.setTag("item", itemSpec(STICK, 0, 1, "").writeToNBT(new NBTTagCompound()));
            task.readFromNBT(withItem);
            assertNotNull(task.targetItem);

            task.readFromNBT(new NBTTagCompound());

            assertNull(task.targetItem);
        }

        @Test
        void rereadingWithEmptyItemCompoundClearsOldTargetItem() {
            TaskInteractItem task = new TaskInteractItem();
            NBTTagCompound withItem = new NBTTagCompound();
            withItem.setTag("item", itemSpec(STICK, 0, 1, "").writeToNBT(new NBTTagCompound()));
            task.readFromNBT(withItem);
            assertNotNull(task.targetItem);

            NBTTagCompound emptyItem = new NBTTagCompound();
            emptyItem.setTag("item", new NBTTagCompound());
            task.readFromNBT(emptyItem);

            assertNull(task.targetItem);
        }

        @Test
        void rereadingReplacesEveryOtherFieldToo() {
            TaskInteractItem task = new TaskInteractItem();
            NBTTagCompound first = new NBTTagCompound();
            first.setTag("item", itemSpec(STICK, 0, 1, "").writeToNBT(new NBTTagCompound()));
            first.setBoolean("ignoreNbt", true);
            first.setBoolean("partialMatch", false);
            first.setBoolean("onInteract", false);
            first.setBoolean("onHit", true);
            first.setInteger("requiredUses", 9);
            task.readFromNBT(first);
            assertNotNull(task.targetItem);
            assertEquals(9, task.required);
            assertTrue(task.onHit);

            NBTTagCompound second = new NBTTagCompound();
            second.setInteger("requiredUses", 2);
            task.readFromNBT(second);

            assertNull(task.targetItem);
            assertEquals(2, task.required);
            assertFalse(task.ignoreNBT);
            assertFalse(task.partialMatch);
            assertFalse(task.onInteract);
            assertFalse(task.onHit);
        }

        @Test
        void nonCompoundItemKeyReadsAsNullTargetItem() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("item", "junk");
            TaskInteractItem task = new TaskInteractItem();
            task.targetItem = itemSpec(STICK, 0, 1, "");

            task.readFromNBT(nbt);

            assertNull(task.targetItem);
        }

        /**
         * Mirrors upstream {@code TaskInteractItem.readFromNBT}, which always calls
         * {@code targetBlock.readFromNBT(nbt.getCompoundTag("block"))} (TaskInteractItem.java:50).
         * A missing {@code block} key yields an empty compound, so the block spec reads back with
         * the reader defaults instead of the field defaults.
         */
        @Test
        void missingBlockKeyReadsEmptyCompound() {
            TaskInteractItem task = new TaskInteractItem();

            task.readFromNBT(new NBTTagCompound());

            assertEquals("", task.targetBlock.blockId);
            assertEquals(0, task.targetBlock.meta);
            assertEquals(0, task.targetBlock.amount);
        }

        @Test
        void nonCompoundBlockKeyReadsEmptyCompound() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("block", "junk");
            TaskInteractItem task = new TaskInteractItem();

            task.readFromNBT(nbt);

            assertEquals("", task.targetBlock.blockId);
            assertEquals(0, task.targetBlock.meta);
            assertEquals(0, task.targetBlock.amount);
        }

        @Test
        void emptyBlockCompoundResetsBlockToReaderDefaults() {
            TaskInteractItem task = new TaskInteractItem();
            task.targetBlock.blockId = STONE;
            task.targetBlock.oreDict = "pickaxe";
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("block", new NBTTagCompound());

            task.readFromNBT(nbt);

            assertEquals("", task.targetBlock.blockId);
            assertEquals("", task.targetBlock.oreDict);
            assertEquals(0, task.targetBlock.meta);
            assertEquals(0, task.targetBlock.amount);
        }

        @Test
        void nonNumericRequiredUsesReadsAsZero() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("requiredUses", "junk");
            TaskInteractItem task = new TaskInteractItem();

            task.readFromNBT(nbt);

            assertEquals(0, task.required);
        }

        /**
         * MITE's {@code getInteger} throws {@code ReportedException: Reading NBT data} on byte /
         * short tags, so the reader must go through the numeric-id-agnostic path.
         */
        @Test
        void numericRequiredUsesAcceptsByteAndShortTags() {
            NBTTagCompound byteTag = new NBTTagCompound();
            byteTag.setByte("requiredUses", (byte) 5);
            NBTTagCompound shortTag = new NBTTagCompound();
            shortTag.setShort("requiredUses", (short) 7);
            TaskInteractItem fromByte = new TaskInteractItem();
            TaskInteractItem fromShort = new TaskInteractItem();

            fromByte.readFromNBT(byteTag);
            fromShort.readFromNBT(shortTag);

            assertEquals(5, fromByte.required);
            assertEquals(7, fromShort.required);
        }

        /**
         * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly
         * typed boolean key must fall back to {@code false} instead of crashing on load.
         */
        @Test
        void nonByteBooleanTagsFallBackToFalse() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("ignoreNbt", 1);
            nbt.setInteger("partialMatch", 1);
            nbt.setInteger("onInteract", 1);
            nbt.setInteger("onHit", 1);
            TaskInteractItem task = new TaskInteractItem();

            task.readFromNBT(nbt);

            assertFalse(task.ignoreNBT);
            assertFalse(task.partialMatch);
            assertFalse(task.onInteract);
            assertFalse(task.onHit);
        }

        @Test
        void booleanKeysAreReadUnderUpstreamNames() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setBoolean("ignoreNbt", false);
            nbt.setBoolean("partialMatch", true);
            nbt.setBoolean("onInteract", false);
            nbt.setBoolean("onHit", true);
            TaskInteractItem task = new TaskInteractItem();

            task.readFromNBT(nbt);

            assertFalse(task.ignoreNBT);
            assertTrue(task.partialMatch);
            assertFalse(task.onInteract);
            assertTrue(task.onHit);
        }

        @Test
        void taskReportsFactoryIdAndName() {
            TaskInteractItem task = new TaskInteractItem();

            assertEquals(ResourceKey.parse("bq_standard:interact_item"), task.getFactoryID());
            assertEquals("bq_standard.task.interact_item", task.getUnlocalisedName());
        }
    }

    @Nested
    class ShouldCountTest {

        @Test
        void interactOnlyCountsInteractionsAndIgnoresHits() {
            TaskInteractItem task = new TaskInteractItem();
            task.onInteract = true;
            task.onHit = false;

            assertTrue(task.shouldCount(false));
            assertFalse(task.shouldCount(true));
        }

        @Test
        void hitOnlyCountsHitsAndIgnoresInteractions() {
            TaskInteractItem task = new TaskInteractItem();
            task.onInteract = false;
            task.onHit = true;

            assertFalse(task.shouldCount(false));
            assertTrue(task.shouldCount(true));
        }

        @Test
        void neitherCountsAnything() {
            TaskInteractItem task = new TaskInteractItem();
            task.onInteract = false;
            task.onHit = false;

            assertFalse(task.shouldCount(false));
            assertFalse(task.shouldCount(true));
        }

        @Test
        void bothCountEverything() {
            TaskInteractItem task = new TaskInteractItem();
            task.onInteract = true;
            task.onHit = true;

            assertTrue(task.shouldCount(false));
            assertTrue(task.shouldCount(true));
        }

        @Test
        void fieldDefaultsCountInteractionsOnly() {
            TaskInteractItem task = new TaskInteractItem();

            assertTrue(task.shouldCount(false));
            assertFalse(task.shouldCount(true));
        }

        @Test
        void emptyCompoundReadBackCountsNothing() {
            TaskInteractItem task = new TaskInteractItem();
            task.readFromNBT(new NBTTagCompound());

            assertFalse(task.shouldCount(false));
            assertFalse(task.shouldCount(true));
        }
    }

    @Nested
    class MatchesBlockTest {

        @Test
        void unrestrictedBlockAcceptsEverythingIncludingMissingBlock() {
            TaskInteractItem task = new TaskInteractItem();
            assertEquals("", task.targetBlock.blockId);

            assertTrue(task.matchesBlock(STONE, 0, false, null));
            assertTrue(task.matchesBlock(LOG, 7, true, null));
            assertTrue(task.matchesBlock(null, 0, false, null));
            assertTrue(task.matchesBlock(STONE, 0, false, tagged("a", 1)));
        }

        @Test
        void nullBlockIdIsUnrestricted() {
            TaskInteractItem task = new TaskInteractItem();
            task.targetBlock.blockId = null;

            assertTrue(task.matchesBlock(STONE, 0, false, null));
            assertTrue(task.matchesBlock(null, 0, false, null));
        }

        @Test
        void sameIdAndMetaMatches() {
            TaskInteractItem task = blockTask(STONE, 3);

            assertTrue(task.matchesBlock(STONE, 3, false, null));
        }

        @Test
        void differentIdIsRejected() {
            TaskInteractItem task = blockTask(STONE, 3);

            assertFalse(task.matchesBlock(LOG, 3, false, null));
        }

        @Test
        void sameIdWithDifferentMetaIsRejected() {
            TaskInteractItem task = blockTask(STONE, 3);

            assertFalse(task.matchesBlock(STONE, 2, false, null));
        }

        @Test
        void restrictedBlockRejectsMissingBlock() {
            TaskInteractItem task = blockTask(STONE, 3);

            assertFalse(task.matchesBlock(null, 3, false, null));
            assertFalse(task.matchesBlock(null, 3, true, null));
        }

        @Test
        void restrictedBlockRejectsMissingBlockEvenWithWildcardMeta() {
            TaskInteractItem task = blockTask(STONE, -1);

            assertFalse(task.matchesBlock(null, 0, false, null));
        }

        @Test
        void negativeMetaIsWildcard() {
            TaskInteractItem task = blockTask(STONE, -1);

            assertTrue(task.matchesBlock(STONE, 0, false, null));
            assertTrue(task.matchesBlock(STONE, 3, false, null));
            assertFalse(task.matchesBlock(LOG, 0, false, null));
        }

        @Test
        void oreDictionaryWildcardValueIsWildcard() {
            TaskInteractItem task = blockTask(STONE, BlockTypeSpec.WILDCARD_META);

            assertTrue(task.matchesBlock(STONE, 0, false, null));
            assertTrue(task.matchesBlock(STONE, 15, false, null));
            assertFalse(task.matchesBlock(LOG, 0, false, null));
        }

        @Test
        void nbtMismatchIsRejected() {
            TaskInteractItem task = blockTask(STONE, -1);
            task.targetBlock.tags.setInteger("a", 1);

            assertFalse(task.matchesBlock(STONE, 0, false, tagged("a", 2)));
        }

        @Test
        void nbtMatchIsAccepted() {
            TaskInteractItem task = blockTask(STONE, -1);
            task.targetBlock.tags.setInteger("a", 1);

            assertTrue(task.matchesBlock(STONE, 0, false, tagged("a", 1)));
        }

        @Test
        void requiredTagsWithoutCandidateTagsIsRejected() {
            TaskInteractItem task = blockTask(STONE, -1);
            task.targetBlock.tags.setInteger("a", 1);

            assertFalse(task.matchesBlock(STONE, 0, false, null));
        }

        @Test
        void oreDictMatchBypassesIdAndMeta() {
            TaskInteractItem task = blockTask(STONE, 3);
            task.targetBlock.oreDict = "pickaxe";

            assertTrue(task.matchesBlock(LOG, 9, true, null));
            assertFalse(task.matchesBlock(LOG, 9, false, null));
        }

        @Test
        void undeclaredOreDictIgnoresCallerOreDictMatch() {
            TaskInteractItem task = blockTask(STONE, 3);

            assertFalse(task.matchesBlock(LOG, 9, true, null));
        }

        @Test
        void blockGateRebuiltFromNbtBehavesTheSame() {
            TaskInteractItem source = blockTask(STONE, 3);
            TaskInteractItem loaded = new TaskInteractItem();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(STONE, loaded.targetBlock.blockId);
            assertTrue(loaded.matchesBlock(STONE, 3, false, null));
            assertFalse(loaded.matchesBlock(STONE, 4, false, null));
            assertFalse(loaded.matchesBlock(LOG, 3, false, null));
            assertFalse(loaded.matchesBlock(null, 3, false, null));
        }
    }

    @Nested
    class MatchesItemTest {

        @Test
        void nullTargetItemAcceptsEverything() {
            TaskInteractItem task = new TaskInteractItem();
            assertNull(task.targetItem);

            assertTrue(task.matchesItem(STICK, 0, false, false, null));
            assertTrue(task.matchesItem(PAPER, 9, true, false, tagged("a", 1)));
            assertTrue(task.matchesItem(null, 0, false, false, null));
        }

        @Test
        void nullTargetItemIgnoresIgnoreNbtSetting() {
            TaskInteractItem task = new TaskInteractItem();
            task.ignoreNBT = false;
            task.partialMatch = false;

            assertTrue(task.matchesItem(STICK, 0, false, false, tagged("a", 1)));
        }

        @Test
        void differentItemIdIsRejected() {
            TaskInteractItem task = itemTask(STICK, 0, "");

            assertFalse(task.matchesItem(PAPER, 0, false, false, null));
        }

        @Test
        void nullItemIdIsRejectedWhenRestricted() {
            TaskInteractItem task = itemTask(STICK, 0, "");

            assertFalse(task.matchesItem(null, 0, false, false, null));
        }

        @Test
        void sameIdAndMetaMatches() {
            TaskInteractItem task = itemTask(STICK, 3, "");

            assertTrue(task.matchesItem(STICK, 3, false, false, null));
        }

        @Test
        void sameIdWithDifferentMetaIsRejectedWhenNotDamageable() {
            TaskInteractItem task = itemTask(STICK, 3, "");

            assertFalse(task.matchesItem(STICK, 2, false, false, null));
        }

        @Test
        void sameIdWithDifferentMetaMatchesWhenDamageable() {
            TaskInteractItem task = itemTask(STICK, 3, "");

            assertTrue(task.matchesItem(STICK, 2, true, false, null));
        }

        @Test
        void ignoreNbtSkipsTagComparison() {
            TaskInteractItem task = itemTask(STICK, 0, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreNBT = true;

            assertTrue(task.matchesItem(STICK, 0, false, false, tagged("a", 2)));
            assertTrue(task.matchesItem(STICK, 0, false, false, null));
        }

        @Test
        void matchingNbtIsAcceptedWhenNbtIsChecked() {
            TaskInteractItem task = itemTask(STICK, 0, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreNBT = false;

            assertTrue(task.matchesItem(STICK, 0, false, false, tagged("a", 1)));
        }

        @Test
        void differentNbtIsRejectedWhenNbtIsChecked() {
            TaskInteractItem task = itemTask(STICK, 0, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreNBT = false;

            assertFalse(task.matchesItem(STICK, 0, false, false, tagged("a", 2)));
        }

        @Test
        void missingCandidateTagsIsRejectedWhenNbtIsChecked() {
            TaskInteractItem task = itemTask(STICK, 0, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreNBT = false;

            assertFalse(task.matchesItem(STICK, 0, false, false, null));
        }

        @Test
        void oreDictTargetRejectsNonMember() {
            TaskInteractItem task = itemTask(STICK, 0, "stickWood");
            task.ignoreNBT = true;

            assertFalse(task.matchesItem(STICK, 0, false, false, null));
        }

        @Test
        void oreDictTargetAcceptsMember() {
            TaskInteractItem task = itemTask(STICK, 0, "stickWood");
            task.ignoreNBT = true;

            assertTrue(task.matchesItem(STICK, 0, false, true, null));
        }

        /**
         * Proves the ore dictionary branch is taken: on the id branch this candidate would fail
         * on both id and meta, yet an ore match is accepted and a non-member with the exact id
         * is rejected.
         */
        @Test
        void oreDictTargetIgnoresIdAndMeta() {
            TaskInteractItem task = itemTask(STICK, 3, "stickWood");
            task.ignoreNBT = true;

            assertTrue(task.matchesItem(PAPER, 9, false, true, null));
            assertFalse(task.matchesItem(STICK, 3, false, false, null));
        }

        @Test
        void oreDictTargetBranchChecksNbtWhenIgnoreNbtIsOff() {
            TaskInteractItem task = itemTask(STICK, 0, "stickWood");
            task.ignoreNBT = false;

            assertTrue(task.matchesItem(STICK, 0, false, true, null));
            assertFalse(task.matchesItem(STICK, 0, false, true, tagged("a", 1)));
        }

        /**
         * {@code partialMatch} is forwarded to the item spec's NBT comparison. The compound rule
         * is a required-subset check either way, so with {@code partialMatch == false} a candidate
         * carrying extra keys still passes, while a candidate that lacks the required key fails.
         */
        @Test
        void partialMatchIsForwardedToItemSpec() {
            TaskInteractItem task = itemTask(STICK, 3, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreNBT = false;
            task.partialMatch = false;

            NBTTagCompound superset = new NBTTagCompound();
            superset.setInteger("a", 1);
            superset.setInteger("b", 2);
            assertTrue(task.matchesItem(STICK, 3, false, false, superset));

            assertFalse(task.matchesItem(STICK, 3, false, false, tagged("b", 2)));
        }

        @Test
        void itemGateRebuiltFromNbtBehavesTheSame() {
            TaskInteractItem source = itemTask(STICK, 3, "");
            source.ignoreNBT = false;
            TaskInteractItem loaded = new TaskInteractItem();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertNotNull(loaded.targetItem);
            assertEquals(STICK, loaded.targetItem.itemId);
            assertFalse(loaded.ignoreNBT);
            assertTrue(loaded.matchesItem(STICK, 3, false, false, null));
            assertFalse(loaded.matchesItem(PAPER, 3, false, false, null));
        }
    }

    @Nested
    class CountTest {

        @Test
        void advancedCountIncrementsUpToRequired() {
            TaskInteractItem task = new TaskInteractItem();
            task.required = 5;

            assertEquals(1, task.advancedCount(0));
            assertEquals(4, task.advancedCount(3));
            assertEquals(5, task.advancedCount(4));
        }

        @Test
        void advancedCountStopsAtRequired() {
            TaskInteractItem task = new TaskInteractItem();
            task.required = 3;

            int count = 0;
            for (int i = 0; i < 5; i++) {
                count = task.advancedCount(count);
            }

            assertEquals(3, count);
            assertTrue(task.reachesRequired(count));
        }

        @Test
        void advancedCountNeverExceedsRequired() {
            TaskInteractItem task = new TaskInteractItem();
            task.required = 5;

            assertEquals(5, task.advancedCount(5));
            assertEquals(5, task.advancedCount(9));
        }

        @Test
        void advancedCountTreatsNegativeCountAsZero() {
            TaskInteractItem task = new TaskInteractItem();
            task.required = 5;

            assertEquals(1, task.advancedCount(-3));
        }

        @Test
        void advancedCountWithNonPositiveRequiredReturnsRequired() {
            TaskInteractItem zero = new TaskInteractItem();
            zero.required = 0;
            TaskInteractItem negative = new TaskInteractItem();
            negative.required = -3;

            assertEquals(0, zero.advancedCount(0));
            assertEquals(0, zero.advancedCount(-1));
            assertEquals(0, zero.advancedCount(4));
            assertEquals(-3, negative.advancedCount(0));
            assertEquals(-3, negative.advancedCount(-10));
        }

        @Test
        void nonPositiveRequiredIsReachedByTheFirstCount() {
            TaskInteractItem task = new TaskInteractItem();
            task.required = 0;

            assertTrue(task.reachesRequired(task.advancedCount(0)));

            task.required = -2;

            assertTrue(task.reachesRequired(task.advancedCount(0)));
        }

        @Test
        void advancedCountSaturatesAtIntegerMaxValue() {
            TaskInteractItem smallRequired = new TaskInteractItem();
            smallRequired.required = 5;
            TaskInteractItem maxRequired = new TaskInteractItem();
            maxRequired.required = Integer.MAX_VALUE;

            assertEquals(5, smallRequired.advancedCount(Integer.MAX_VALUE));
            assertEquals(Integer.MAX_VALUE, maxRequired.advancedCount(Integer.MAX_VALUE));
            assertEquals(Integer.MAX_VALUE, maxRequired.advancedCount(Integer.MAX_VALUE - 1));
        }

        @Test
        void reachesRequiredIsInclusive() {
            TaskInteractItem task = new TaskInteractItem();
            task.required = 3;

            assertFalse(task.reachesRequired(2));
            assertTrue(task.reachesRequired(3));
            assertTrue(task.reachesRequired(4));
        }

        /**
         * Upstream judges completion with {@code count >= required} (TaskInteractItem.java:118),
         * so {@code required = 0} is satisfied by a count of {@code 0}. A negative count does not
         * satisfy it, because {@code -1 >= 0} is false.
         */
        @Test
        void reachesRequiredWithNonPositiveRequiredAcceptsZero() {
            TaskInteractItem task = new TaskInteractItem();
            task.required = 0;

            assertTrue(task.reachesRequired(0));
            assertFalse(task.reachesRequired(-1));
        }

        @Test
        void readBackRequiredDrivesCounting() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("requiredUses", 2);
            TaskInteractItem task = new TaskInteractItem();
            task.readFromNBT(nbt);

            int afterFirst = task.advancedCount(0);
            int afterSecond = task.advancedCount(afterFirst);
            int afterThird = task.advancedCount(afterSecond);

            assertEquals(1, afterFirst);
            assertEquals(2, afterSecond);
            assertEquals(2, afterThird);
            assertFalse(task.reachesRequired(afterFirst));
            assertTrue(task.reachesRequired(afterSecond));
        }
    }

    @Nested
    class ProgressTest {

        @Test
        void newTaskReportsZeroProgressForEveryone() {
            TaskInteractItem task = new TaskInteractItem();

            assertEquals(0, task.getUsersProgress(null));
            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertEquals(0, task.getUsersProgress(PLAYER_B));
            assertEquals(0, progressList(task, null).tagCount());
        }

        @Test
        void progressIsReadBackPerUserFromNbt() {
            TaskInteractItem task = new TaskInteractItem();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertEquals(5, task.getUsersProgress(PLAYER_B));
            assertEquals(0, task.getUsersProgress(PLAYER_C));
        }

        @Test
        void progressRoundTripsThroughNbt() {
            TaskInteractItem source = new TaskInteractItem();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

            TaskInteractItem loaded = new TaskInteractItem();
            loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertEquals(2, loaded.getUsersProgress(PLAYER_A));
            assertEquals(5, loaded.getUsersProgress(PLAYER_B));
            assertEquals(0, loaded.getUsersProgress(PLAYER_C));
        }

        @Test
        void valueRoundTripsThroughWriteAndRead() {
            TaskInteractItem task = new TaskInteractItem();
            NBTTagCompound nbt = new NBTTagCompound();
            task.writeUserProgressToNBT(nbt, 4);

            assertEquals(3, NbtCompat.getTagId(nbt, "value"));
            assertEquals(4, nbt.getInteger("value"));
            assertEquals(4, (int) task.readUserProgressFromNBT(nbt));
        }

        @Test
        void progressValueAcceptsByteTag() {
            NBTTagCompound byteEntry = new NBTTagCompound();
            byteEntry.setString("uuid", PLAYER_A.toString());
            byteEntry.setByte("value", (byte) 3);
            TaskInteractItem task = new TaskInteractItem();

            task.readProgressFromNBT(progressNbt(byteEntry), false);

            assertEquals(3, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void progressValueAcceptsShortTag() {
            NBTTagCompound shortEntry = new NBTTagCompound();
            shortEntry.setString("uuid", PLAYER_A.toString());
            shortEntry.setShort("value", (short) 3);
            TaskInteractItem task = new TaskInteractItem();

            task.readProgressFromNBT(progressNbt(shortEntry), false);

            assertEquals(3, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void progressValueWithNonNumericTagReadsAsZero() {
            NBTTagCompound junkEntry = new NBTTagCompound();
            junkEntry.setString("uuid", PLAYER_A.toString());
            junkEntry.setString("value", "junk");
            TaskInteractItem task = new TaskInteractItem();

            task.readProgressFromNBT(progressNbt(junkEntry), false);

            assertEquals(0, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void readUserProgressWithMissingValueReadsAsZero() {
            TaskInteractItem task = new TaskInteractItem();

            assertEquals(0, (int) task.readUserProgressFromNBT(new NBTTagCompound()));
        }

        @Test
        void writeUserProgressWithNullProgressWritesZeroAndReadsBack() {
            TaskInteractItem task = new TaskInteractItem();
            NBTTagCompound nbt = new NBTTagCompound();

            task.writeUserProgressToNBT(nbt, null);

            assertEquals(3, NbtCompat.getTagId(nbt, "value"));
            assertEquals(0, nbt.getInteger("value"));
            assertEquals(0, (int) task.readUserProgressFromNBT(nbt));
        }

        @Test
        void writeProgressWithSubsetWritesOnlyThatSubset() {
            TaskInteractItem source = new TaskInteractItem();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

            NBTTagCompound written = source.writeProgressToNBT(new NBTTagCompound(), List.of(PLAYER_B));

            assertEquals(List.of(PLAYER_B), writtenProgressUuids(written));
            TaskInteractItem loaded = new TaskInteractItem();
            loaded.readProgressFromNBT(written, false);
            assertEquals(5, loaded.getUsersProgress(PLAYER_B));
            assertEquals(0, loaded.getUsersProgress(PLAYER_A));
        }

        @Test
        void resetUserClearsOnlyThatUser() {
            TaskInteractItem task = new TaskInteractItem();
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

            task.resetUser(PLAYER_A);

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertEquals(5, task.getUsersProgress(PLAYER_B));
        }
    }

    @Nested
    class ApplyTest {

        private TaskInteractItem twoUseTask() {
            TaskInteractItem task = blockTask(STONE, 0);
            task.targetItem = itemSpec(STICK, 0, 1, "");
            task.required = 2;
            return task;
        }

        private boolean hit(TaskInteractItem task, UUID player) {
            return task.applyInteract(player, STICK, 0, false, false, null, STONE, 0, false, null, false);
        }

        @Test
        void secondMatchingInteractionCompletesTheTask() {
            TaskInteractItem task = twoUseTask();

            assertTrue(hit(task, PLAYER_A));
            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertTrue(hit(task, PLAYER_A));
            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void completedPlayerIsNotAdvancedAgain() {
            TaskInteractItem task = twoUseTask();
            hit(task, PLAYER_A);
            hit(task, PLAYER_A);

            assertFalse(hit(task, PLAYER_A));

            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void interactOnlyTaskIgnoresHits() {
            TaskInteractItem task = twoUseTask();
            task.onInteract = true;
            task.onHit = false;
            assertTrue(hit(task, PLAYER_A));

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, STONE, 0, false, null, true));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void hitOnlyTaskIgnoresInteractions() {
            TaskInteractItem task = twoUseTask();
            task.onInteract = false;
            task.onHit = true;

            assertFalse(hit(task, PLAYER_A));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void taskCountingNeitherKindCountsNothing() {
            TaskInteractItem task = twoUseTask();
            task.onInteract = false;
            task.onHit = false;

            assertFalse(hit(task, PLAYER_A));
            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, STONE, 0, false, null, true));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void differentBlockReturnsFalseAndKeepsProgress() {
            TaskInteractItem task = twoUseTask();
            assertTrue(hit(task, PLAYER_A));

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, LOG, 0, false, null, false));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void missingBlockReturnsFalseAndKeepsProgress() {
            TaskInteractItem task = twoUseTask();
            assertTrue(hit(task, PLAYER_A));

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, null, 0, false, null, false));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void mismatchingTileNbtReturnsFalseAndKeepsProgress() {
            TaskInteractItem task = twoUseTask();
            task.targetBlock.tags.setInteger("a", 1);

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, STONE, 0, false, tagged("a", 2), false));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void differentHeldItemReturnsFalseAndKeepsProgress() {
            TaskInteractItem task = twoUseTask();
            assertTrue(hit(task, PLAYER_A));

            assertFalse(task.applyInteract(PLAYER_A, PAPER, 0, false, false, null, STONE, 0, false, null, false));
            assertFalse(task.applyInteract(PLAYER_A, null, 0, false, false, null, STONE, 0, false, null, false));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void mismatchingItemNbtReturnsFalseAndKeepsProgress() {
            TaskInteractItem task = twoUseTask();
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreNBT = false;

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, tagged("a", 2), STONE, 0, false, null, false));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void oreDictHeldItemIsAcceptedViaOreFlag() {
            TaskInteractItem task = twoUseTask();
            task.targetItem = itemSpec(STICK, 3, 1, "stickWood");
            task.ignoreNBT = true;

            assertTrue(task.applyInteract(PLAYER_A, PAPER, 9, false, true, null, STONE, 0, false, null, false));
            assertFalse(task.applyInteract(PLAYER_A, STICK, 3, false, false, null, STONE, 0, false, null, false));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void nullPlayerReturnsFalse() {
            TaskInteractItem task = twoUseTask();

            assertFalse(hit(task, null));

            assertFalse(task.isComplete(null));
            assertTrue(progressList(task, null).tagCount() == 0);
        }

        @Test
        void playersAreIsolatedFromEachOther() {
            TaskInteractItem task = twoUseTask();
            assertTrue(hit(task, PLAYER_A));
            assertTrue(hit(task, PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));

            assertTrue(hit(task, PLAYER_B));

            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
            assertEquals(1, task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));
        }

        @Test
        void nonPositiveRequiredCompletesOnFirstInteraction() {
            TaskInteractItem task = twoUseTask();
            task.required = 0;

            assertTrue(hit(task, PLAYER_A));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesInteractItemRegistryName() {
            assertEquals("bq_standard:interact_item", FactoryTaskInteractItem.INSTANCE.getRegistryName().toString());
        }

        @Test
        void factoryCreatesFreshInteractItemTasks() {
            TaskInteractItem first = FactoryTaskInteractItem.INSTANCE.createNew();
            TaskInteractItem second = FactoryTaskInteractItem.INSTANCE.createNew();

            assertTrue(first instanceof TaskInteractItem);
            assertNotSame(first, second);
            assertNull(first.targetItem);
            assertEquals(1, first.required);
            assertTrue(first.onInteract);
        }

        @Test
        void factoryLoadsTaskFromEmptyData() {
            TaskInteractItem task = FactoryTaskInteractItem.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(task instanceof TaskInteractItem);
            assertNull(task.targetItem);
            assertEquals(0, task.required);
        }

        @Test
        void factoryRebuildsConfigFromData() {
            TaskInteractItem source = new TaskInteractItem();
            source.targetItem = itemSpec(STICK, 3, 2, "");
            source.targetBlock.blockId = STONE;
            source.targetBlock.meta = 5;
            source.partialMatch = false;
            source.ignoreNBT = false;
            source.onInteract = false;
            source.onHit = true;
            source.required = 7;

            TaskInteractItem task = FactoryTaskInteractItem.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(task instanceof TaskInteractItem);
            assertNotNull(task.targetItem);
            assertEquals(STICK, task.targetItem.itemId);
            assertEquals(3, task.targetItem.meta);
            assertEquals(2, task.targetItem.amount);
            assertEquals(STONE, task.targetBlock.blockId);
            assertEquals(5, task.targetBlock.meta);
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
            assertFalse(task.onInteract);
            assertTrue(task.onHit);
            assertEquals(7, task.required);
            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertEquals(ResourceKey.parse("bq_standard:interact_item"), task.getFactoryID());
        }

        @Test
        void factoryLoadedConfigDrivesGatesAndCounting() {
            TaskInteractItem source = blockTask(STONE, 5);
            source.targetItem = itemSpec(STICK, 0, 1, "");
            source.required = 2;
            TaskInteractItem task = FactoryTaskInteractItem.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(task.shouldCount(false));
            assertTrue(task.matchesBlock(STONE, 5, false, null));
            assertFalse(task.matchesBlock(LOG, 5, false, null));
            assertTrue(task.matchesItem(STICK, 0, false, false, null));
            assertFalse(task.matchesItem(PAPER, 0, false, false, null));
            assertEquals(2, task.advancedCount(task.advancedCount(0)));
            assertTrue(task.reachesRequired(2));
        }

        @Test
        void registrationIsIdempotent() {
            StandardTaskFactories.register();
            StandardTaskFactories.register();

            StandardTaskFactories.register();

            assertEquals(1, countRegistrations("bq_standard:interact_item"));
            assertEquals(1, countRegistrations("bq_standard:checkbox"));
            assertEquals(1, countRegistrations("bq_standard:hunt"));
        }

        @Test
        void registryHoldsInteractItemFactory() {
            StandardTaskFactories.register();

            assertSame(
                FactoryTaskInteractItem.INSTANCE,
                TaskRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:interact_item")));
            assertTrue(TaskRegistry.INSTANCE.getAll().contains(FactoryTaskInteractItem.INSTANCE));
        }

        @Test
        void registryCreatesInteractItemTaskById() {
            StandardTaskFactories.register();

            Object task = TaskRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:interact_item"));

            assertTrue(task instanceof TaskInteractItem);
            assertEquals(FactoryTaskInteractItem.INSTANCE.getRegistryName(), ((TaskInteractItem) task).getFactoryID());
        }
    }

    private static ItemTypeSpec itemSpec(String itemId, int meta, int amount, String oreDict) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        spec.meta = meta;
        spec.amount = amount;
        spec.oreDict = oreDict;
        return spec;
    }

    private static TaskInteractItem blockTask(String blockId, int meta) {
        TaskInteractItem task = new TaskInteractItem();
        task.targetBlock.blockId = blockId;
        task.targetBlock.meta = meta;
        return task;
    }

    private static TaskInteractItem itemTask(String itemId, int meta, String oreDict) {
        TaskInteractItem task = new TaskInteractItem();
        task.targetItem = itemSpec(itemId, meta, 1, oreDict);
        return task;
    }

    private static NBTTagCompound nested(String key, NBTTagCompound value) {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag(key, value);
        return nbt;
    }

    private static NBTTagCompound tagged(String key, int value) {
        NBTTagCompound tags = new NBTTagCompound();
        tags.setInteger(key, value);
        return tags;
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

    private static NBTTagList progressList(TaskInteractItem task, List<UUID> users) {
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
