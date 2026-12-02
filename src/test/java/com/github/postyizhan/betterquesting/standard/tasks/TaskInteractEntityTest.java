package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskInteractEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TaskInteractEntityTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID PLAYER_C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final String VILLAGER = "Villager";
    private static final String ZOMBIE = "Zombie";
    private static final String STICK = "minecraft:stick";
    private static final String PAPER = "minecraft:paper";

    @Nested
    class ConfigTest {

        @Test
        void newTaskHasUpstreamDefaults() {
            TaskInteractEntity task = new TaskInteractEntity();

            assertNull(task.targetItem);
            assertFalse(task.ignoreItemNBT);
            assertTrue(task.partialItemMatch);
            assertEquals("Villager", task.entityID);
            assertNotNull(task.entityTags);
            assertTrue(task.entityTags.getTags().isEmpty());
            assertTrue(task.entitySubtypes);
            assertTrue(task.ignoreEntityNBT);
            assertTrue(task.onInteract);
            assertFalse(task.onHit);
            assertEquals(1, task.required);
        }

        @Test
        void allFieldsRoundTripThroughNbt() {
            TaskInteractEntity source = new TaskInteractEntity();
            source.targetItem = itemSpec(STICK, 3, 2, "");
            source.targetItem.tags.setString("CustomName", "Bob");
            source.ignoreItemNBT = true;
            source.partialItemMatch = false;
            source.entityID = ZOMBIE;
            source.entityTags.setInteger("a", 1);
            source.entitySubtypes = false;
            source.ignoreEntityNBT = false;
            source.onInteract = false;
            source.onHit = true;
            source.required = 7;

            TaskInteractEntity loaded = new TaskInteractEntity();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertNotNull(loaded.targetItem);
            assertEquals(STICK, loaded.targetItem.itemId);
            assertEquals(3, loaded.targetItem.meta);
            assertEquals(2, loaded.targetItem.amount);
            assertEquals("Bob", loaded.targetItem.tags.getString("CustomName"));
            assertTrue(loaded.ignoreItemNBT);
            assertFalse(loaded.partialItemMatch);
            assertEquals(ZOMBIE, loaded.entityID);
            assertEquals(1, loaded.entityTags.getInteger("a"));
            assertFalse(loaded.entitySubtypes);
            assertFalse(loaded.ignoreEntityNBT);
            assertFalse(loaded.onInteract);
            assertTrue(loaded.onHit);
            assertEquals(7, loaded.required);
        }

        @Test
        void writeToNbtAlwaysWritesEveryKey() {
            TaskInteractEntity task = new TaskInteractEntity();

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertEquals(10, NbtCompat.getTagId(written, "item"));
            assertTrue(written.getCompoundTag("item").getTags().isEmpty());
            assertEquals(1, NbtCompat.getTagId(written, "ignoreItemNBT"));
            assertEquals(1, NbtCompat.getTagId(written, "partialItemMatch"));
            assertEquals(8, NbtCompat.getTagId(written, "targetID"));
            assertEquals(10, NbtCompat.getTagId(written, "targetNBT"));
            assertEquals(1, NbtCompat.getTagId(written, "ignoreTargetNBT"));
            assertEquals(1, NbtCompat.getTagId(written, "targetSubtypes"));
            assertEquals(3, NbtCompat.getTagId(written, "requiredUses"));
            assertEquals(1, NbtCompat.getTagId(written, "onInteract"));
            assertEquals(1, NbtCompat.getTagId(written, "onHit"));
            assertFalse(written.hasKey("ignoreEntityNBT"));
            assertFalse(written.hasKey("entityID"));
            assertEquals("Villager", written.getString("targetID"));
            assertEquals(1, written.getInteger("requiredUses"));
            assertTrue(written.getBoolean("ignoreTargetNBT"));
            assertTrue(written.getBoolean("targetSubtypes"));
            assertTrue(written.getBoolean("onInteract"));
            assertFalse(written.getBoolean("onHit"));
        }

        @Test
        void writeToNbtWritesItemCompoundWithUpstreamStackKeys() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.targetItem = itemSpec(STICK, ItemTypeSpec.WILDCARD_META, 4, "stickWood");

            NBTTagCompound item = task.writeToNBT(new NBTTagCompound()).getCompoundTag("item");

            assertEquals(STICK, item.getString("id"));
            assertEquals(4, item.getInteger("Count"));
            assertEquals(32767, item.getInteger("Damage"));
            assertEquals("stickWood", item.getString("OreDict"));
            assertEquals(10, NbtCompat.getTagId(item, "tag"));
        }

        /**
         * Mirrors upstream {@code TaskInteractEntity.readFromNBT}, which reads the string with
         * {@code getString}, the booleans with {@code getBoolean} and {@code requiredUses} with
         * {@code getInteger}. Their absent-key defaults are {@code ""}, {@code false} and {@code 0},
         * so an empty compound reads back with {@code entityID == ""}, {@code required == 0} and
         * every boolean {@code false}, the opposite of the field defaults for
         * {@code partialItemMatch}, {@code entitySubtypes}, {@code ignoreEntityNBT} and
         * {@code onInteract}. This is the upstream contract, not a bug.
         */
        @Test
        void readingEmptyCompoundYieldsUpstreamDefaultsInsteadOfFieldDefaults() {
            TaskInteractEntity task = new TaskInteractEntity();

            task.readFromNBT(new NBTTagCompound());

            assertNull(task.targetItem);
            assertEquals("", task.entityID);
            assertEquals(0, task.required);
            assertNotNull(task.entityTags);
            assertTrue(task.entityTags.getTags().isEmpty());
            assertFalse(task.ignoreItemNBT);
            assertFalse(task.partialItemMatch);
            assertFalse(task.entitySubtypes);
            assertFalse(task.ignoreEntityNBT);
            assertFalse(task.onInteract);
            assertFalse(task.onHit);
        }

        @Test
        void emptyItemCompoundReadsAsNullTargetItem() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("item", new NBTTagCompound());
            TaskInteractEntity task = new TaskInteractEntity();

            task.readFromNBT(nbt);

            assertNull(task.targetItem);
        }

        @Test
        void itemCompoundWithoutIdReadsAsNullTargetItem() {
            NBTTagCompound item = new NBTTagCompound();
            item.setInteger("Count", 3);
            TaskInteractEntity task = new TaskInteractEntity();

            task.readFromNBT(nested("item", item));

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
            TaskInteractEntity fromEmpty = new TaskInteractEntity();
            TaskInteractEntity fromWhitespace = new TaskInteractEntity();

            fromEmpty.readFromNBT(nested("item", emptyId));
            fromWhitespace.readFromNBT(nested("item", whitespaceId));

            assertNull(fromEmpty.targetItem);
            assertNull(fromWhitespace.targetItem);
        }

        @Test
        void nonCompoundItemKeyReadsAsNullTargetItem() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("item", "junk");
            TaskInteractEntity task = new TaskInteractEntity();
            task.targetItem = itemSpec(STICK, 0, 1, "");

            task.readFromNBT(nbt);

            assertNull(task.targetItem);
        }

        @Test
        void rereadingWithoutItemKeyClearsOldTargetItem() {
            TaskInteractEntity task = new TaskInteractEntity();
            NBTTagCompound withItem = new NBTTagCompound();
            withItem.setTag("item", itemSpec(STICK, 0, 1, "").writeToNBT(new NBTTagCompound()));
            task.readFromNBT(withItem);
            assertNotNull(task.targetItem);

            task.readFromNBT(new NBTTagCompound());

            assertNull(task.targetItem);
        }

        @Test
        void rereadingWithEmptyItemCompoundClearsOldTargetItem() {
            TaskInteractEntity task = new TaskInteractEntity();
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
            TaskInteractEntity task = new TaskInteractEntity();
            NBTTagCompound first = new NBTTagCompound();
            first.setTag("item", itemSpec(STICK, 0, 1, "").writeToNBT(new NBTTagCompound()));
            first.setBoolean("ignoreItemNBT", true);
            first.setBoolean("partialItemMatch", false);
            first.setString("targetID", ZOMBIE);
            first.setTag("targetNBT", tagged("a", 1));
            first.setBoolean("ignoreTargetNBT", false);
            first.setBoolean("targetSubtypes", false);
            first.setBoolean("onInteract", false);
            first.setBoolean("onHit", true);
            first.setInteger("requiredUses", 9);
            task.readFromNBT(first);
            assertNotNull(task.targetItem);
            assertEquals(ZOMBIE, task.entityID);
            assertEquals(1, task.entityTags.getInteger("a"));
            assertEquals(9, task.required);
            assertTrue(task.onHit);

            NBTTagCompound second = new NBTTagCompound();
            second.setInteger("requiredUses", 2);
            task.readFromNBT(second);

            assertNull(task.targetItem);
            assertEquals("", task.entityID);
            assertTrue(task.entityTags.getTags().isEmpty());
            assertEquals(2, task.required);
            assertFalse(task.ignoreItemNBT);
            assertFalse(task.partialItemMatch);
            assertFalse(task.entitySubtypes);
            assertFalse(task.ignoreEntityNBT);
            assertFalse(task.onInteract);
            assertFalse(task.onHit);
        }

        @Test
        void targetNbtRoundTripsAsCompound() {
            TaskInteractEntity source = new TaskInteractEntity();
            source.entityTags.setInteger("a", 1);
            source.entityTags.setString("CustomName", "Bob");

            NBTTagCompound targetNbt = source.writeToNBT(new NBTTagCompound()).getCompoundTag("targetNBT");

            assertEquals(1, targetNbt.getInteger("a"));
            assertEquals("Bob", targetNbt.getString("CustomName"));
        }

        /**
         * MITE's {@code getCompoundTag} is unreliable when the key holds a different tag type, so
         * a non-compound {@code targetNBT} reads as an empty compound rather than junk.
         */
        @Test
        void stringTargetNbtReadsAsEmptyCompound() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("targetNBT", "junk");
            TaskInteractEntity task = new TaskInteractEntity();
            task.entityTags.setInteger("a", 1);

            task.readFromNBT(nbt);

            assertNotNull(task.entityTags);
            assertTrue(task.entityTags.getTags().isEmpty());
        }

        @Test
        void missingTargetNbtReadsAsEmptyCompound() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.entityTags.setInteger("a", 2);

            task.readFromNBT(new NBTTagCompound());

            assertNotNull(task.entityTags);
            assertTrue(task.entityTags.getTags().isEmpty());
        }

        @Test
        void nonStringTargetIdReadsAsEmptyString() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("targetID", 120);
            TaskInteractEntity task = new TaskInteractEntity();

            task.readFromNBT(nbt);

            assertEquals("", task.entityID);
        }

        @Test
        void numericRequiredUsesAcceptsByteAndShortTags() {
            NBTTagCompound byteTag = new NBTTagCompound();
            byteTag.setByte("requiredUses", (byte) 5);
            NBTTagCompound shortTag = new NBTTagCompound();
            shortTag.setShort("requiredUses", (short) 7);
            TaskInteractEntity fromByte = new TaskInteractEntity();
            TaskInteractEntity fromShort = new TaskInteractEntity();

            fromByte.readFromNBT(byteTag);
            fromShort.readFromNBT(shortTag);

            assertEquals(5, fromByte.required);
            assertEquals(7, fromShort.required);
        }

        @Test
        void nonNumericRequiredUsesReadsAsZero() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("requiredUses", "junk");
            TaskInteractEntity task = new TaskInteractEntity();

            task.readFromNBT(nbt);

            assertEquals(0, task.required);
        }

        /**
         * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly
         * typed boolean key must fall back to {@code false} instead of crashing on load.
         */
        @Test
        void nonByteBooleanTagsFallBackToFalse() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("ignoreItemNBT", 1);
            nbt.setInteger("partialItemMatch", 1);
            nbt.setInteger("ignoreTargetNBT", 1);
            nbt.setInteger("targetSubtypes", 1);
            nbt.setInteger("onInteract", 1);
            nbt.setInteger("onHit", 1);
            TaskInteractEntity task = new TaskInteractEntity();

            task.readFromNBT(nbt);

            assertFalse(task.ignoreItemNBT);
            assertFalse(task.partialItemMatch);
            assertFalse(task.ignoreEntityNBT);
            assertFalse(task.entitySubtypes);
            assertFalse(task.onInteract);
            assertFalse(task.onHit);
        }

        @Test
        void booleanKeysAreReadUnderUpstreamNames() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setBoolean("ignoreItemNBT", false);
            nbt.setBoolean("partialItemMatch", true);
            nbt.setBoolean("ignoreTargetNBT", false);
            nbt.setBoolean("targetSubtypes", true);
            nbt.setBoolean("onInteract", false);
            nbt.setBoolean("onHit", true);
            TaskInteractEntity task = new TaskInteractEntity();

            task.readFromNBT(nbt);

            assertFalse(task.ignoreItemNBT);
            assertTrue(task.partialItemMatch);
            assertFalse(task.ignoreEntityNBT);
            assertTrue(task.entitySubtypes);
            assertFalse(task.onInteract);
            assertTrue(task.onHit);
        }

        @Test
        void writeToNbtWithNullFieldsWritesEmptyValues() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.entityID = null;
            task.entityTags = null;

            NBTTagCompound written = task.writeToNBT(new NBTTagCompound());

            assertEquals("", written.getString("targetID"));
            assertEquals(10, NbtCompat.getTagId(written, "targetNBT"));
            assertTrue(written.getCompoundTag("targetNBT").getTags().isEmpty());
        }

        @Test
        void taskReportsFactoryIdAndName() {
            TaskInteractEntity task = new TaskInteractEntity();

            assertEquals(ResourceKey.parse("bq_standard:interact_entity"), task.getFactoryID());
            assertEquals("bq_standard.task.interact_entity", task.getUnlocalisedName());
        }
    }

    @Nested
    class ShouldCountTest {

        @Test
        void interactOnlyCountsInteractionsAndIgnoresHits() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.onInteract = true;
            task.onHit = false;

            assertTrue(task.shouldCount(false));
            assertFalse(task.shouldCount(true));
        }

        @Test
        void hitOnlyCountsHitsAndIgnoresInteractions() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.onInteract = false;
            task.onHit = true;

            assertFalse(task.shouldCount(false));
            assertTrue(task.shouldCount(true));
        }

        @Test
        void neitherCountsAnything() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.onInteract = false;
            task.onHit = false;

            assertFalse(task.shouldCount(false));
            assertFalse(task.shouldCount(true));
        }

        @Test
        void bothCountEverything() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.onInteract = true;
            task.onHit = true;

            assertTrue(task.shouldCount(false));
            assertTrue(task.shouldCount(true));
        }

        @Test
        void fieldDefaultsCountInteractionsOnly() {
            TaskInteractEntity task = new TaskInteractEntity();

            assertTrue(task.shouldCount(false));
            assertFalse(task.shouldCount(true));
        }

        @Test
        void emptyCompoundReadBackCountsNothing() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.readFromNBT(new NBTTagCompound());

            assertFalse(task.shouldCount(false));
            assertFalse(task.shouldCount(true));
        }
    }

    @Nested
    class MatchesEntityTest {

        @Test
        void nullSubjectEntityIdIsRejected() {
            TaskInteractEntity task = new TaskInteractEntity();
            assertTrue(task.entitySubtypes);
            assertTrue(task.ignoreEntityNBT);

            assertFalse(task.matchesEntity(null, true, null));
        }

        @Test
        void nullSubjectEntityIdIsRejectedWhenIdGateWouldPass() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.entitySubtypes = false;
            task.entityID = null;

            assertFalse(task.matchesEntity(null, false, null));
        }

        @Test
        void subtypesOnFollowsAssignability() {
            TaskInteractEntity task = new TaskInteractEntity();
            assertTrue(task.entitySubtypes);
            assertEquals(VILLAGER, task.entityID);

            assertTrue(task.matchesEntity(ZOMBIE, true, null));
            assertFalse(task.matchesEntity(ZOMBIE, false, null));
        }

        @Test
        void subtypesOnRejectsSameIdWhenNotAssignable() {
            TaskInteractEntity task = new TaskInteractEntity();
            assertTrue(task.entitySubtypes);
            assertEquals(VILLAGER, task.entityID);

            assertFalse(task.matchesEntity(VILLAGER, false, null));
        }

        @Test
        void subtypesOffFollowsIdOnly() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.entitySubtypes = false;

            assertTrue(task.matchesEntity(VILLAGER, false, null));
            assertFalse(task.matchesEntity(ZOMBIE, true, null));
        }

        @Test
        void subtypesOffIsCaseSensitive() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.entitySubtypes = false;

            assertFalse(task.matchesEntity("villager", true, null));
            assertFalse(task.matchesEntity("villager", false, null));
        }

        @Test
        void ignoreEntityNbtSkipsTagComparison() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.ignoreEntityNBT = true;
            task.entityTags.setInteger("a", 1);

            assertTrue(task.matchesEntity(VILLAGER, true, tagged("a", 2)));
            assertTrue(task.matchesEntity(VILLAGER, true, null));
        }

        @Test
        void nbtMismatchIsRejectedWhenNbtIsChecked() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.ignoreEntityNBT = false;
            task.entityTags.setInteger("a", 1);

            assertFalse(task.matchesEntity(VILLAGER, true, tagged("a", 2)));
        }

        @Test
        void extraSubjectKeysAreIgnoredWhenNbtIsChecked() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.ignoreEntityNBT = false;
            task.entityTags.setInteger("a", 1);

            NBTTagCompound superset = new NBTTagCompound();
            superset.setInteger("a", 1);
            superset.setInteger("b", 2);
            assertTrue(task.matchesEntity(VILLAGER, true, superset));
        }

        @Test
        void missingSubjectTagsIsRejectedWhenRequiredTagsAreNonEmpty() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.ignoreEntityNBT = false;
            task.entityTags.setInteger("a", 1);

            assertFalse(task.matchesEntity(VILLAGER, true, null));
        }

        @Test
        void emptyRequiredTagsAgainstEmptySubjectTagsIsAccepted() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.ignoreEntityNBT = false;
            assertTrue(task.entityTags.getTags().isEmpty());

            assertTrue(task.matchesEntity(VILLAGER, true, null));
            assertTrue(task.matchesEntity(VILLAGER, true, new NBTTagCompound()));
        }

        @Test
        void nbtGateIsSkippedWhenTypeGateFails() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.ignoreEntityNBT = false;
            task.entityTags.setInteger("a", 1);

            assertFalse(task.matchesEntity(VILLAGER, false, tagged("a", 1)));
        }

        @Test
        void entityGateRebuiltFromNbtBehavesTheSame() {
            TaskInteractEntity source = new TaskInteractEntity();
            source.entityID = ZOMBIE;
            source.entitySubtypes = false;
            source.ignoreEntityNBT = false;
            source.entityTags.setInteger("a", 1);
            TaskInteractEntity loaded = new TaskInteractEntity();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(ZOMBIE, loaded.entityID);
            assertFalse(loaded.entitySubtypes);
            assertFalse(loaded.ignoreEntityNBT);
            assertTrue(loaded.matchesEntity(ZOMBIE, false, tagged("a", 1)));
            assertFalse(loaded.matchesEntity(VILLAGER, true, tagged("a", 1)));
            assertFalse(loaded.matchesEntity(ZOMBIE, false, tagged("a", 2)));
        }
    }

    @Nested
    class MatchesItemTest {

        @Test
        void nullTargetItemAcceptsEverything() {
            TaskInteractEntity task = new TaskInteractEntity();
            assertNull(task.targetItem);

            assertTrue(task.matchesItem(STICK, 0, false, false, null));
            assertTrue(task.matchesItem(PAPER, 9, true, false, tagged("a", 1)));
            assertTrue(task.matchesItem(null, 0, false, false, null));
        }

        @Test
        void nullTargetItemIgnoresIgnoreItemNbtSetting() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.ignoreItemNBT = false;
            task.partialItemMatch = false;

            assertTrue(task.matchesItem(STICK, 0, false, false, tagged("a", 1)));
        }

        @Test
        void differentItemIdIsRejected() {
            TaskInteractEntity task = itemTask(STICK, 0, "");

            assertFalse(task.matchesItem(PAPER, 0, false, false, null));
        }

        @Test
        void nullItemIdIsRejectedWhenRestricted() {
            TaskInteractEntity task = itemTask(STICK, 0, "");

            assertFalse(task.matchesItem(null, 0, false, false, null));
        }

        @Test
        void sameIdAndMetaMatches() {
            TaskInteractEntity task = itemTask(STICK, 3, "");

            assertTrue(task.matchesItem(STICK, 3, false, false, null));
        }

        @Test
        void sameIdWithDifferentMetaIsRejectedWhenNotDamageable() {
            TaskInteractEntity task = itemTask(STICK, 3, "");

            assertFalse(task.matchesItem(STICK, 2, false, false, null));
        }

        @Test
        void sameIdWithDifferentMetaMatchesWhenDamageable() {
            TaskInteractEntity task = itemTask(STICK, 3, "");

            assertTrue(task.matchesItem(STICK, 2, true, false, null));
        }

        @Test
        void ignoreItemNbtSkipsTagComparison() {
            TaskInteractEntity task = itemTask(STICK, 0, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreItemNBT = true;

            assertTrue(task.matchesItem(STICK, 0, false, false, tagged("a", 2)));
            assertTrue(task.matchesItem(STICK, 0, false, false, null));
        }

        @Test
        void differentNbtIsRejectedWhenNbtIsChecked() {
            TaskInteractEntity task = itemTask(STICK, 0, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreItemNBT = false;

            assertFalse(task.matchesItem(STICK, 0, false, false, tagged("a", 2)));
        }

        @Test
        void matchingNbtIsAcceptedWhenNbtIsChecked() {
            TaskInteractEntity task = itemTask(STICK, 0, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreItemNBT = false;

            assertTrue(task.matchesItem(STICK, 0, false, false, tagged("a", 1)));
        }

        /**
         * The required compound is a subset test: {@code compareCompounds} only walks the
         * required keys, so extra keys on the sample never depend on {@code partialItemMatch}.
         * That flag is forwarded to the NBT comparison but only governs list/array lengths.
         */
        @Test
        void partialItemMatchIsForwardedToItemSpec() {
            TaskInteractEntity task = itemTask(STICK, 3, "");
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreItemNBT = false;

            NBTTagCompound superset = new NBTTagCompound();
            superset.setInteger("a", 1);
            superset.setInteger("b", 2);
            NBTTagCompound missingRequired = new NBTTagCompound();
            missingRequired.setInteger("b", 2);

            task.partialItemMatch = true;
            assertTrue(task.matchesItem(STICK, 3, false, false, superset));
            assertFalse(task.matchesItem(STICK, 3, false, false, missingRequired));

            task.partialItemMatch = false;
            assertTrue(task.matchesItem(STICK, 3, false, false, superset));
            assertFalse(task.matchesItem(STICK, 3, false, false, missingRequired));
        }

        /**
         * Proves the ore dictionary branch is taken: on the id branch this candidate would fail
         * on both id and meta, yet an ore match is accepted and a non-member with the exact id
         * is rejected.
         */
        @Test
        void oreDictTargetIgnoresIdAndMeta() {
            TaskInteractEntity task = itemTask(STICK, 3, "stickWood");
            task.ignoreItemNBT = true;

            assertTrue(task.matchesItem(PAPER, 9, false, true, null));
            assertFalse(task.matchesItem(STICK, 3, false, false, null));
        }

        @Test
        void oreDictTargetAcceptsMember() {
            TaskInteractEntity task = itemTask(STICK, 0, "stickWood");
            task.ignoreItemNBT = true;

            assertTrue(task.matchesItem(STICK, 0, false, true, null));
        }

        @Test
        void undeclaredOreDictIgnoresCallerOreDictMatch() {
            TaskInteractEntity task = itemTask(STICK, 3, "");

            assertFalse(task.matchesItem(PAPER, 9, false, true, null));
        }

        @Test
        void oreDictTargetBranchChecksNbtWhenIgnoreItemNbtIsOff() {
            TaskInteractEntity task = itemTask(STICK, 0, "stickWood");
            task.ignoreItemNBT = false;

            assertTrue(task.matchesItem(STICK, 0, false, true, null));
            assertFalse(task.matchesItem(STICK, 0, false, true, tagged("a", 1)));
        }

        @Test
        void itemGateRebuiltFromNbtBehavesTheSame() {
            TaskInteractEntity source = itemTask(STICK, 3, "");
            source.ignoreItemNBT = false;
            TaskInteractEntity loaded = new TaskInteractEntity();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertNotNull(loaded.targetItem);
            assertEquals(STICK, loaded.targetItem.itemId);
            assertFalse(loaded.ignoreItemNBT);
            assertTrue(loaded.matchesItem(STICK, 3, false, false, null));
            assertFalse(loaded.matchesItem(PAPER, 3, false, false, null));
        }
    }

    @Nested
    class CountTest {

        @Test
        void advancedCountIncrementsUpToRequired() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.required = 5;

            assertEquals(1, task.advancedCount(0));
            assertEquals(4, task.advancedCount(3));
            assertEquals(5, task.advancedCount(4));
        }

        @Test
        void advancedCountStopsAtRequired() {
            TaskInteractEntity task = new TaskInteractEntity();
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
            TaskInteractEntity task = new TaskInteractEntity();
            task.required = 5;

            assertEquals(5, task.advancedCount(5));
            assertEquals(5, task.advancedCount(9));
        }

        @Test
        void advancedCountTreatsNegativeCountAsZero() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.required = 5;

            assertEquals(1, task.advancedCount(-3));
        }

        @Test
        void advancedCountWithNonPositiveRequiredReturnsRequired() {
            TaskInteractEntity zero = new TaskInteractEntity();
            zero.required = 0;
            TaskInteractEntity negative = new TaskInteractEntity();
            negative.required = -3;

            assertEquals(0, zero.advancedCount(0));
            assertEquals(0, zero.advancedCount(-1));
            assertEquals(0, zero.advancedCount(4));
            assertEquals(-3, negative.advancedCount(0));
            assertEquals(-3, negative.advancedCount(-10));
        }

        @Test
        void nonPositiveRequiredIsReachedByTheFirstCount() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.required = 0;

            assertTrue(task.reachesRequired(task.advancedCount(0)));

            task.required = -2;

            assertTrue(task.reachesRequired(task.advancedCount(0)));
        }

        @Test
        void advancedCountSaturatesAtIntegerMaxValue() {
            TaskInteractEntity smallRequired = new TaskInteractEntity();
            smallRequired.required = 5;
            TaskInteractEntity maxRequired = new TaskInteractEntity();
            maxRequired.required = Integer.MAX_VALUE;

            assertEquals(5, smallRequired.advancedCount(Integer.MAX_VALUE));
            assertEquals(Integer.MAX_VALUE, maxRequired.advancedCount(Integer.MAX_VALUE));
            assertEquals(Integer.MAX_VALUE, maxRequired.advancedCount(Integer.MAX_VALUE - 1));
        }

        @Test
        void reachesRequiredIsInclusive() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.required = 3;

            assertFalse(task.reachesRequired(2));
            assertTrue(task.reachesRequired(3));
            assertTrue(task.reachesRequired(4));
        }

        /**
         * Upstream judges completion with {@code count >= required} (TaskInteractEntity.java:130),
         * so {@code required = 0} is satisfied by a count of {@code 0}. A negative count does not
         * satisfy it, because {@code -1 >= 0} is false.
         */
        @Test
        void reachesRequiredWithNonPositiveRequiredAcceptsZero() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.required = 0;

            assertTrue(task.reachesRequired(0));
            assertFalse(task.reachesRequired(-1));
        }

        @Test
        void readBackRequiredDrivesCounting() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("requiredUses", 2);
            TaskInteractEntity task = new TaskInteractEntity();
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
            TaskInteractEntity task = new TaskInteractEntity();

            assertEquals(0, task.getUsersProgress(null));
            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertEquals(0, task.getUsersProgress(PLAYER_B));
            assertEquals(0, progressList(task, null).tagCount());
        }

        @Test
        void progressIsReadBackPerUserFromNbt() {
            TaskInteractEntity task = new TaskInteractEntity();

            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertEquals(5, task.getUsersProgress(PLAYER_B));
            assertEquals(0, task.getUsersProgress(PLAYER_C));
        }

        @Test
        void progressRoundTripsThroughNbt() {
            TaskInteractEntity source = new TaskInteractEntity();
            source.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

            TaskInteractEntity loaded = new TaskInteractEntity();
            loaded.readProgressFromNBT(source.writeProgressToNBT(new NBTTagCompound(), null), false);

            assertEquals(2, loaded.getUsersProgress(PLAYER_A));
            assertEquals(5, loaded.getUsersProgress(PLAYER_B));
            assertEquals(0, loaded.getUsersProgress(PLAYER_C));
        }

        @Test
        void valueRoundTripsThroughWriteAndRead() {
            TaskInteractEntity task = new TaskInteractEntity();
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
            TaskInteractEntity task = new TaskInteractEntity();

            task.readProgressFromNBT(progressNbt(byteEntry), false);

            assertEquals(3, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void progressValueWithNonNumericTagReadsAsZero() {
            NBTTagCompound junkEntry = new NBTTagCompound();
            junkEntry.setString("uuid", PLAYER_A.toString());
            junkEntry.setString("value", "junk");
            TaskInteractEntity task = new TaskInteractEntity();

            task.readProgressFromNBT(progressNbt(junkEntry), false);

            assertEquals(0, task.getUsersProgress(PLAYER_A));
        }

        @Test
        void readUserProgressWithMissingValueReadsAsZero() {
            TaskInteractEntity task = new TaskInteractEntity();

            assertEquals(0, (int) task.readUserProgressFromNBT(new NBTTagCompound()));
        }

        @Test
        void writeUserProgressWithNullProgressWritesZeroAndReadsBack() {
            TaskInteractEntity task = new TaskInteractEntity();
            NBTTagCompound nbt = new NBTTagCompound();

            task.writeUserProgressToNBT(nbt, null);

            assertEquals(3, NbtCompat.getTagId(nbt, "value"));
            assertEquals(0, nbt.getInteger("value"));
            assertEquals(0, (int) task.readUserProgressFromNBT(nbt));
        }

        @Test
        void resetUserClearsOnlyThatUser() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.readProgressFromNBT(progressNbt(entry(PLAYER_A, 2), entry(PLAYER_B, 5)), false);

            task.resetUser(PLAYER_A);

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertEquals(5, task.getUsersProgress(PLAYER_B));
        }
    }

    @Nested
    class ApplyTest {

        private TaskInteractEntity twoUseTask() {
            TaskInteractEntity task = new TaskInteractEntity();
            task.entityID = ZOMBIE;
            task.entitySubtypes = false;
            task.targetItem = itemSpec(STICK, 0, 1, "");
            task.required = 2;
            return task;
        }

        private boolean interact(TaskInteractEntity task, UUID player) {
            return task.applyInteract(player, STICK, 0, false, false, null, ZOMBIE, false, null, false);
        }

        @Test
        void secondMatchingInteractionCompletesTheTask() {
            TaskInteractEntity task = twoUseTask();

            assertTrue(interact(task, PLAYER_A));
            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));

            assertTrue(interact(task, PLAYER_A));
            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void completedPlayerIsNotAdvancedAgain() {
            TaskInteractEntity task = twoUseTask();
            interact(task, PLAYER_A);
            interact(task, PLAYER_A);

            assertFalse(interact(task, PLAYER_A));

            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }

        @Test
        void interactOnlyTaskIgnoresHits() {
            TaskInteractEntity task = twoUseTask();
            assertTrue(interact(task, PLAYER_A));

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, ZOMBIE, false, null, true));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void hitOnlyTaskIgnoresInteractions() {
            TaskInteractEntity task = twoUseTask();
            task.onInteract = false;
            task.onHit = true;

            assertFalse(interact(task, PLAYER_A));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void unregisteredSubjectReturnsFalseAndKeepsProgress() {
            TaskInteractEntity task = twoUseTask();
            assertTrue(interact(task, PLAYER_A));

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, null, true, null, false));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void subtypesOnRejectsNonAssignableSubject() {
            TaskInteractEntity task = twoUseTask();
            task.entitySubtypes = true;

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, ZOMBIE, false, null, false));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void subtypesOffRejectsDifferentIdEvenWhenAssignable() {
            TaskInteractEntity task = twoUseTask();
            assertTrue(interact(task, PLAYER_A));

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, VILLAGER, true, null, false));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void mismatchingEntityNbtReturnsFalseAndKeepsProgress() {
            TaskInteractEntity task = twoUseTask();
            task.ignoreEntityNBT = false;
            task.entityTags.setInteger("a", 1);

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, null, ZOMBIE, false, tagged("a", 2), false));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void differentHeldItemReturnsFalseAndKeepsProgress() {
            TaskInteractEntity task = twoUseTask();
            assertTrue(interact(task, PLAYER_A));

            assertFalse(task.applyInteract(PLAYER_A, PAPER, 0, false, false, null, ZOMBIE, false, null, false));
            assertFalse(task.applyInteract(PLAYER_A, null, 0, false, false, null, ZOMBIE, false, null, false));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void mismatchingItemNbtReturnsFalseAndKeepsProgress() {
            TaskInteractEntity task = twoUseTask();
            task.targetItem.tags.setInteger("a", 1);
            task.ignoreItemNBT = false;

            assertFalse(task.applyInteract(PLAYER_A, STICK, 0, false, false, tagged("a", 2), ZOMBIE, false, null, false));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void oreDictHeldItemIsAcceptedViaOreFlag() {
            TaskInteractEntity task = twoUseTask();
            task.targetItem = itemSpec(STICK, 3, 1, "stickWood");
            task.ignoreItemNBT = true;

            assertTrue(task.applyInteract(PLAYER_A, PAPER, 9, false, true, null, ZOMBIE, false, null, false));
            assertFalse(task.applyInteract(PLAYER_A, STICK, 3, false, false, null, ZOMBIE, false, null, false));

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_A));
        }

        @Test
        void nullPlayerReturnsFalse() {
            TaskInteractEntity task = twoUseTask();

            assertFalse(interact(task, null));

            assertFalse(task.isComplete(null));
            assertEquals(0, progressList(task, null).tagCount());
        }

        @Test
        void playersAreIsolatedFromEachOther() {
            TaskInteractEntity task = twoUseTask();
            interact(task, PLAYER_A);
            interact(task, PLAYER_A);
            assertTrue(task.isComplete(PLAYER_A));

            assertTrue(interact(task, PLAYER_B));

            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
            assertEquals(1, task.getUsersProgress(PLAYER_B));
            assertFalse(task.isComplete(PLAYER_B));
        }

        @Test
        void nonPositiveRequiredCompletesOnFirstInteraction() {
            TaskInteractEntity task = twoUseTask();
            task.required = 0;

            assertTrue(interact(task, PLAYER_A));

            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertTrue(task.isComplete(PLAYER_A));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesInteractEntityRegistryName() {
            assertEquals("bq_standard:interact_entity", FactoryTaskInteractEntity.INSTANCE.getRegistryName().toString());
        }

        @Test
        void factoryCreatesFreshInteractEntityTasks() {
            TaskInteractEntity first = FactoryTaskInteractEntity.INSTANCE.createNew();
            TaskInteractEntity second = FactoryTaskInteractEntity.INSTANCE.createNew();

            assertTrue(first instanceof TaskInteractEntity);
            assertNotSame(first, second);
            assertNull(first.targetItem);
            assertEquals("Villager", first.entityID);
            assertEquals(1, first.required);
            assertTrue(first.onInteract);
        }

        @Test
        void factoryLoadsTaskFromEmptyData() {
            TaskInteractEntity task = FactoryTaskInteractEntity.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(task instanceof TaskInteractEntity);
            assertNull(task.targetItem);
            assertEquals("", task.entityID);
            assertEquals(0, task.required);
        }

        @Test
        void factoryRebuildsConfigFromData() {
            TaskInteractEntity source = new TaskInteractEntity();
            source.targetItem = itemSpec(STICK, 3, 2, "");
            source.targetItem.tags.setString("CustomName", "Bob");
            source.ignoreItemNBT = true;
            source.partialItemMatch = false;
            source.entityID = ZOMBIE;
            source.entityTags.setInteger("a", 1);
            source.entitySubtypes = false;
            source.ignoreEntityNBT = false;
            source.onInteract = false;
            source.onHit = true;
            source.required = 7;

            TaskInteractEntity task = FactoryTaskInteractEntity.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(task instanceof TaskInteractEntity);
            assertNotNull(task.targetItem);
            assertEquals(STICK, task.targetItem.itemId);
            assertEquals(3, task.targetItem.meta);
            assertEquals(2, task.targetItem.amount);
            assertEquals("Bob", task.targetItem.tags.getString("CustomName"));
            assertTrue(task.ignoreItemNBT);
            assertFalse(task.partialItemMatch);
            assertEquals(ZOMBIE, task.entityID);
            assertEquals(1, task.entityTags.getInteger("a"));
            assertFalse(task.entitySubtypes);
            assertFalse(task.ignoreEntityNBT);
            assertFalse(task.onInteract);
            assertTrue(task.onHit);
            assertEquals(7, task.required);
            assertEquals(0, task.getUsersProgress(PLAYER_A));
            assertEquals(ResourceKey.parse("bq_standard:interact_entity"), task.getFactoryID());
        }

        @Test
        void factoryLoadedConfigDrivesGatesAndCounting() {
            TaskInteractEntity source = new TaskInteractEntity();
            source.entityID = ZOMBIE;
            source.entitySubtypes = false;
            source.targetItem = itemSpec(STICK, 0, 1, "");
            source.required = 2;
            TaskInteractEntity task = FactoryTaskInteractEntity.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(task.shouldCount(false));
            assertTrue(task.matchesEntity(ZOMBIE, false, null));
            assertFalse(task.matchesEntity(VILLAGER, true, null));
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

            assertEquals(1, countRegistrations("bq_standard:interact_entity"));
            assertEquals(1, countRegistrations("bq_standard:checkbox"));
            assertEquals(1, countRegistrations("bq_standard:hunt"));
        }

        @Test
        void registryHoldsInteractEntityFactory() {
            StandardTaskFactories.register();

            assertSame(
                FactoryTaskInteractEntity.INSTANCE,
                TaskRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:interact_entity")));
            assertTrue(TaskRegistry.INSTANCE.getAll().contains(FactoryTaskInteractEntity.INSTANCE));
        }

        @Test
        void registryCreatesInteractEntityTaskById() {
            StandardTaskFactories.register();

            Object task = TaskRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:interact_entity"));

            assertTrue(task instanceof TaskInteractEntity);
            assertEquals(FactoryTaskInteractEntity.INSTANCE.getRegistryName(), ((TaskInteractEntity) task).getFactoryID());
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

    private static TaskInteractEntity itemTask(String itemId, int meta, String oreDict) {
        TaskInteractEntity task = new TaskInteractEntity();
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

    private static NBTTagList progressList(TaskInteractEntity task, List<UUID> users) {
        return NbtCompat.getListOrEmpty(task.writeProgressToNBT(new NBTTagCompound(), users), "userProgress");
    }

    private static long countRegistrations(String registryName) {
        ResourceKey id = ResourceKey.parse(registryName);
        return TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> id.equals(factory.getRegistryName()))
            .count();
    }
}
