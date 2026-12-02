package com.github.postyizhan.betterquesting.standard.rewards;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardQuestCompletion;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RewardChoiceTest {
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID CAROL = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Nested
    class ConfigTest {

        @Test
        void newRewardHasUpstreamFieldDefaults() {
            RewardChoice reward = new RewardChoice();

            assertTrue(reward.choices.isEmpty());
            assertFalse(reward.ignoreDisabled);
            assertEquals(0, reward.selectionCount());
        }

        @Test
        void rewardReportsFactoryIdAndName() {
            RewardChoice reward = new RewardChoice();

            assertEquals(ResourceKey.parse("bq_standard:choice"), reward.getFactoryID());
            assertEquals("bq_standard.reward.choice", reward.getUnlocalisedName());
        }

        @Test
        void twoChoicesRoundTripThroughNbt() {
            RewardChoice source = new RewardChoice();
            source.choices.add(specOf(STONE, 0, 5, ""));
            ItemTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setInteger("a", 1);
            source.choices.add(tagged);

            RewardChoice loaded = new RewardChoice();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(2, loaded.choices.size());
            assertEquals(STONE, loaded.choices.get(0).itemId);
            assertEquals(0, loaded.choices.get(0).meta);
            assertEquals(5, loaded.choices.get(0).amount);
            assertEquals("", loaded.choices.get(0).oreDict);
            assertEquals(LOG, loaded.choices.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, loaded.choices.get(1).meta);
            assertEquals(2, loaded.choices.get(1).amount);
            assertEquals("logWood", loaded.choices.get(1).oreDict);
            assertEquals(1, loaded.choices.get(1).tags.getInteger("a"));
            assertEquals(1, loaded.choices.get(1).tags.getTags().size());
        }

        @Test
        void ignoreDisabledTrueRoundTripsThroughNbt() {
            RewardChoice source = new RewardChoice();
            source.ignoreDisabled = true;

            RewardChoice loaded = new RewardChoice();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded.ignoreDisabled);
        }

        @Test
        void ignoreDisabledFalseRoundTripsThroughNbt() {
            RewardChoice source = new RewardChoice();
            source.ignoreDisabled = false;

            RewardChoice loaded = new RewardChoice();
            loaded.ignoreDisabled = true;
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertFalse(loaded.ignoreDisabled);
        }

        @Test
        void readingEmptyCompoundYieldsEmptyListAndIgnoreDisabledFalse() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.ignoreDisabled = true;

            reward.readFromNBT(new NBTTagCompound());

            assertTrue(reward.choices.isEmpty());
            assertFalse(reward.ignoreDisabled);
        }

        /**
         * MITE's {@code getBoolean} throws on any tag that is not a byte (id 1), so a wrongly
         * typed {@code ignoreDisabled} must read as {@code false} instead of crashing on load.
         */
        @Test
        void wronglyTypedIgnoreDisabledReadsAsFalse() {
            NBTTagCompound intTag = new NBTTagCompound();
            intTag.setInteger("ignoreDisabled", 1);
            NBTTagCompound stringTag = new NBTTagCompound();
            stringTag.setString("ignoreDisabled", "true");
            RewardChoice fromInt = new RewardChoice();
            RewardChoice fromString = new RewardChoice();
            fromInt.ignoreDisabled = true;
            fromString.ignoreDisabled = true;

            fromInt.readFromNBT(intTag);
            fromString.readFromNBT(stringTag);

            assertFalse(fromInt.ignoreDisabled);
            assertFalse(fromString.ignoreDisabled);
        }

        @Test
        void nonCompoundElementsAreSkippedAndTheRestRead() {
            NBTTagList list = new NBTTagList();
            list.appendTag(new NBTTagString("", "junk"));
            list.appendTag(specOf(STONE, 0, 1, "").writeToNBT(new NBTTagCompound()));
            list.appendTag(specOf(LOG, 2, 3, "logWood").writeToNBT(new NBTTagCompound()));
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("choices", list);
            RewardChoice reward = new RewardChoice();

            reward.readFromNBT(nbt);

            assertEquals(2, reward.choices.size());
            assertEquals(STONE, reward.choices.get(0).itemId);
            assertEquals(1, reward.choices.get(0).amount);
            assertEquals(LOG, reward.choices.get(1).itemId);
            assertEquals(2, reward.choices.get(1).meta);
            assertEquals(3, reward.choices.get(1).amount);
            assertEquals("logWood", reward.choices.get(1).oreDict);
        }

        @Test
        void nonListChoicesKeyReadsAsEmptyList() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("choices", "junk");
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));

            reward.readFromNBT(nbt);

            assertTrue(reward.choices.isEmpty());
        }

        @Test
        void rewardsKeyIsNotReadAsTheChoiceList() {
            NBTTagList list = new NBTTagList();
            list.appendTag(specOf(STONE, 0, 1, "").writeToNBT(new NBTTagCompound()));
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("rewards", list);
            RewardChoice reward = new RewardChoice();

            reward.readFromNBT(nbt);

            assertTrue(reward.choices.isEmpty());
        }

        @Test
        void writeToNbtAlwaysWritesChoicesListAndIgnoreDisabled() {
            NBTTagCompound written = new RewardChoice().writeToNBT(new NBTTagCompound());

            assertEquals(9, NbtCompat.getTagId(written, "choices"));
            assertEquals(0, NbtCompat.getListOrEmpty(written, "choices").tagCount());
            assertEquals(1, NbtCompat.getTagId(written, "ignoreDisabled"));
            assertFalse(written.getBoolean("ignoreDisabled"));
            assertFalse(written.hasKey("rewards"));
            assertEquals(2, written.getTags().size());
        }

        @Test
        void writeToNbtWritesOneCompoundPerChoiceWithMatchingContent() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 3, 5, ""));
            ItemTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setInteger("a", 1);
            reward.choices.add(tagged);
            reward.ignoreDisabled = true;

            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());

            NBTTagList list = NbtCompat.getListOrEmpty(written, "choices");
            assertEquals(2, list.tagCount());
            assertEquals(10, list.tagAt(0).getId());
            assertEquals(10, list.tagAt(1).getId());
            NBTTagCompound first = NbtCompat.getCompoundAt(list, 0);
            NBTTagCompound second = NbtCompat.getCompoundAt(list, 1);
            assertNotNull(first);
            assertNotNull(second);
            assertEquals(STONE, first.getString("id"));
            assertEquals(5, first.getInteger("Count"));
            assertEquals(3, first.getInteger("Damage"));
            assertEquals("", first.getString("OreDict"));
            assertEquals(LOG, second.getString("id"));
            assertEquals(2, second.getInteger("Count"));
            assertEquals("logWood", second.getString("OreDict"));
            assertEquals(1, second.getCompoundTag("tag").getInteger("a"));
            assertTrue(written.getBoolean("ignoreDisabled"));
        }

        @Test
        void writeToNbtDoesNotAliasChoiceTagsIntoTheList() {
            RewardChoice reward = new RewardChoice();
            ItemTypeSpec spec = specOf(STONE, 0, 1, "");
            spec.tags.setInteger("a", 1);
            reward.choices.add(spec);

            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());
            spec.tags.setInteger("a", 2);
            NBTTagCompound stored = NbtCompat.getCompoundAt(NbtCompat.getListOrEmpty(written, "choices"), 0);

            assertEquals(1, stored.getCompoundTag("tag").getInteger("a"));
        }

        @Test
        void writeToNbtKeepsCallerCompoundKeysOutsideItsOwn() {
            NBTTagCompound target = new NBTTagCompound();
            target.setInteger("index", 7);

            NBTTagCompound written = new RewardChoice().writeToNBT(target);

            assertSame(target, written);
            assertEquals(7, written.getInteger("index"));
            assertTrue(written.hasKey("choices"));
            assertTrue(written.hasKey("ignoreDisabled"));
        }

        /**
         * Upstream {@code RewardChoice.writeToNBT} (RewardChoice.java:164-173) never stores the
         * {@code selected} map, so a selection is not persisted.
         */
        @Test
        void selectionIsNotPersisted() {
            RewardChoice source = new RewardChoice();
            source.choices.add(specOf(STONE, 0, 1, ""));
            source.setSelection(ALICE, 0);
            assertEquals(1, source.selectionCount());

            NBTTagCompound written = source.writeToNBT(new NBTTagCompound());
            assertFalse(written.hasKey("selected"));

            RewardChoice loaded = new RewardChoice();
            loaded.readFromNBT(written);

            assertEquals(0, loaded.selectionCount());
            assertEquals(-1, loaded.getSelection(ALICE));
        }
    }

    @Nested
    class SelectionTest {

        @Test
        void unrecordedUuidReadsAsMinusOne() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));

            assertEquals(-1, reward.getSelection(ALICE));
        }

        @Test
        void nullUuidReadsAsMinusOne() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));

            assertEquals(-1, reward.getSelection(null));
        }

        @Test
        void nullUuidReadsAsMinusOneWhenOthersAreRecorded() {
            RewardChoice reward = new RewardChoice();
            reward.setSelection(ALICE, 1);

            assertEquals(1, reward.getSelection(ALICE));
            assertEquals(-1, reward.getSelection(null));
        }

        @Test
        void setSelectionIsReadBack() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));

            reward.setSelection(ALICE, 1);

            assertEquals(1, reward.getSelection(ALICE));
            assertEquals(1, reward.selectionCount());
        }

        @Test
        void setSelectionOverwritesEarlierRecord() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));

            reward.setSelection(ALICE, 1);
            reward.setSelection(ALICE, 0);

            assertEquals(0, reward.getSelection(ALICE));
            assertEquals(1, reward.selectionCount());
        }

        @Test
        void setSelectionKeepsPlayersApart() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));

            reward.setSelection(ALICE, 1);
            reward.setSelection(BOB, 0);

            assertEquals(1, reward.getSelection(ALICE));
            assertEquals(0, reward.getSelection(BOB));
            assertEquals(-1, reward.getSelection(CAROL));
            assertEquals(2, reward.selectionCount());
        }

        @Test
        void setSelectionWithNullUuidHasNoSideEffect() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));
            reward.setSelection(ALICE, 1);
            assertEquals(1, reward.selectionCount());

            reward.setSelection(null, 3);

            assertEquals(1, reward.selectionCount());
            assertEquals(1, reward.getSelection(ALICE));
            assertEquals(-1, reward.getSelection(null));
            assertFalse(reward.isSelectionClaimable(null));
        }

        @Test
        void setSelectionWithNullUuidOnFreshRewardRecordsNothing() {
            RewardChoice reward = new RewardChoice();
            assertEquals(0, reward.selectionCount());

            reward.setSelection(null, 3);

            assertEquals(0, reward.selectionCount());
        }

        @Test
        void selectionSurvivesUnrelatedReadOfOtherCompound() {
            RewardChoice reward = new RewardChoice();
            reward.setSelection(ALICE, 1);
            NBTTagCompound empty = new RewardChoice().writeToNBT(new NBTTagCompound());

            reward.readFromNBT(empty);

            assertEquals(1, reward.getSelection(ALICE));
            assertEquals(1, reward.selectionCount());
        }
    }

    @Nested
    class ClaimableTest {

        /**
         * Upstream {@code RewardChoice.canClaim} (RewardChoice.java:101-106) first checks
         * {@code selected.containsKey}; only then does {@code choices.isEmpty() || ...} apply, so with
         * no choices a recorded selection is claimable at any index, even out of range.
         */
        @Test
        void emptyChoicesNeedARecordedSelectionToBeClaimable() {
            RewardChoice reward = new RewardChoice();

            assertFalse(reward.isSelectionClaimable(ALICE));
            assertFalse(reward.isSelectionClaimable(BOB));
            assertFalse(reward.isSelectionClaimable(CAROL));

            reward.setSelection(ALICE, 3);

            assertTrue(reward.choices.isEmpty());
            assertTrue(reward.isSelectionClaimable(ALICE));
            assertFalse(reward.isSelectionClaimable(BOB));
        }

        @Test
        void emptyChoicesAreClaimableForRecordedUuid() {
            RewardChoice reward = new RewardChoice();
            reward.setSelection(ALICE, 0);

            assertTrue(reward.isSelectionClaimable(ALICE));
        }

        @Test
        void emptyChoicesAreNotClaimableForNullUuid() {
            RewardChoice reward = new RewardChoice();

            assertFalse(reward.isSelectionClaimable(null));
        }

        @Test
        void unrecordedUuidIsNotClaimableWithChoices() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));

            assertFalse(reward.isSelectionClaimable(ALICE));
        }

        @Test
        void nullUuidIsNotClaimableWithChoices() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));
            reward.setSelection(ALICE, 0);

            assertFalse(reward.isSelectionClaimable(null));
        }

        @Test
        void inRangeSelectionIsClaimable() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));

            reward.setSelection(ALICE, 0);
            reward.setSelection(BOB, 1);

            assertTrue(reward.isSelectionClaimable(ALICE));
            assertTrue(reward.isSelectionClaimable(BOB));
        }

        @Test
        void tooLargeSelectionIsNotClaimable() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));
            reward.setSelection(ALICE, 2);

            assertFalse(reward.isSelectionClaimable(ALICE));
        }

        @Test
        void negativeSelectionIsNotClaimable() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));
            reward.setSelection(ALICE, -1);

            assertFalse(reward.isSelectionClaimable(ALICE));
        }

        @Test
        void claimabilityFollowsChoiceListSize() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));
            reward.setSelection(ALICE, 1);
            assertTrue(reward.isSelectionClaimable(ALICE));

            reward.choices.remove(1);

            assertFalse(reward.isSelectionClaimable(ALICE));
            assertFalse(reward.choices.isEmpty());
        }

        @Test
        void clearingChoicesMakesRecordedUuidClaimableAgain() {
            RewardChoice reward = new RewardChoice();
            reward.choices.add(specOf(STONE, 0, 1, ""));
            reward.choices.add(specOf(LOG, 0, 1, ""));
            reward.setSelection(ALICE, 7);
            assertFalse(reward.isSelectionClaimable(ALICE));

            reward.readFromNBT(new NBTTagCompound());

            assertTrue(reward.choices.isEmpty());
            assertTrue(reward.isSelectionClaimable(ALICE));
            assertFalse(reward.isSelectionClaimable(BOB));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesUpstreamChoiceRegistryName() {
            assertEquals("bq_standard:choice", FactoryRewardChoice.INSTANCE.getRegistryName().toString());
            assertEquals("bq_standard", FactoryRewardChoice.INSTANCE.getRegistryName().getDomain());
            assertEquals("choice", FactoryRewardChoice.INSTANCE.getRegistryName().getPath());
        }

        @Test
        void factoryCreatesChoiceRewards() {
            RewardChoice first = FactoryRewardChoice.INSTANCE.createNew();
            RewardChoice second = FactoryRewardChoice.INSTANCE.createNew();

            assertTrue(first instanceof RewardChoice);
            assertTrue(first.choices.isEmpty());
            assertFalse(first.ignoreDisabled);
            assertEquals(0, first.selectionCount());
            assertNotSame(first, second);
        }

        @Test
        void loadFromDataFromEmptyCompoundYieldsEmptyReward() {
            RewardChoice loaded = FactoryRewardChoice.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(loaded.choices.isEmpty());
            assertFalse(loaded.ignoreDisabled);
            assertEquals(0, loaded.selectionCount());
        }

        @Test
        void loadFromDataRebuildsTwoChoices() {
            RewardChoice source = new RewardChoice();
            source.choices.add(specOf(STONE, 0, 5, ""));
            ItemTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setInteger("a", 1);
            source.choices.add(tagged);
            source.ignoreDisabled = true;

            RewardChoice loaded = FactoryRewardChoice.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertEquals(2, loaded.choices.size());
            assertEquals(STONE, loaded.choices.get(0).itemId);
            assertEquals(5, loaded.choices.get(0).amount);
            assertEquals(LOG, loaded.choices.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, loaded.choices.get(1).meta);
            assertEquals(2, loaded.choices.get(1).amount);
            assertEquals("logWood", loaded.choices.get(1).oreDict);
            assertEquals(1, loaded.choices.get(1).tags.getInteger("a"));
            assertTrue(loaded.ignoreDisabled);
            assertEquals(FactoryRewardChoice.INSTANCE.getRegistryName(), loaded.getFactoryID());
        }

        @Test
        void loadFromDataReadsUpstreamShapedCompound() {
            NBTTagList list = new NBTTagList();
            list.appendTag(specOf(STONE, 0, 1, "").writeToNBT(new NBTTagCompound()));
            list.appendTag(specOf(LOG, 0, 1, "").writeToNBT(new NBTTagCompound()));
            NBTTagCompound upstream = new NBTTagCompound();
            upstream.setTag("choices", list);

            RewardChoice loaded = FactoryRewardChoice.INSTANCE.loadFromData(upstream);

            assertEquals(2, loaded.choices.size());
            assertEquals(STONE, loaded.choices.get(0).itemId);
            assertEquals(LOG, loaded.choices.get(1).itemId);
            assertFalse(loaded.ignoreDisabled);
        }

        @Test
        void registrationIsIdempotentAndAllSixIdsResolve() {
            StandardRewardFactories.register();
            assertEquals(1, countRegistrations("bq_standard:command"));
            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:item"));
            assertEquals(1, countRegistrations("bq_standard:xp"));
            assertEquals(1, countRegistrations("bq_standard:questcompletion"));
            assertEquals(1, countRegistrations("bq_standard:choice"));

            StandardRewardFactories.register();
            StandardRewardFactories.register();

            assertEquals(1, countRegistrations("bq_standard:command"));
            assertEquals(1, countRegistrations("bq_standard:scoreboard"));
            assertEquals(1, countRegistrations("bq_standard:item"));
            assertEquals(1, countRegistrations("bq_standard:xp"));
            assertEquals(1, countRegistrations("bq_standard:questcompletion"));
            assertEquals(1, countRegistrations("bq_standard:choice"));
            assertSame(FactoryRewardCommand.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:command")));
            assertSame(FactoryRewardScoreboard.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:scoreboard")));
            assertSame(FactoryRewardItem.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:item")));
            assertSame(FactoryRewardXP.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:xp")));
            assertSame(FactoryRewardQuestCompletion.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:questcompletion")));
            assertSame(FactoryRewardChoice.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:choice")));
        }

        @Test
        void choiceFactoryIdIsDistinctFromOtherFiveIds() {
            ResourceKey choice = FactoryRewardChoice.INSTANCE.getRegistryName();

            assertNotEquals(choice, FactoryRewardCommand.INSTANCE.getRegistryName());
            assertNotEquals(choice, FactoryRewardScoreboard.INSTANCE.getRegistryName());
            assertNotEquals(choice, FactoryRewardItem.INSTANCE.getRegistryName());
            assertNotEquals(choice, FactoryRewardXP.INSTANCE.getRegistryName());
            assertNotEquals(choice, FactoryRewardQuestCompletion.INSTANCE.getRegistryName());
        }

        @Test
        void registryCreatesChoiceRewardById() {
            StandardRewardFactories.register();

            Object reward = RewardRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:choice"));

            assertTrue(reward instanceof RewardChoice);
            assertTrue(((RewardChoice) reward).choices.isEmpty());
            assertEquals(FactoryRewardChoice.INSTANCE.getRegistryName(), ((RewardChoice) reward).getFactoryID());
        }

        @Test
        void registryHoldsChoiceFactoryUnderItsId() {
            StandardRewardFactories.register();

            assertSame(FactoryRewardChoice.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:choice")));
            assertSame(FactoryRewardChoice.INSTANCE, RewardRegistry.INSTANCE.getFactory(new RewardChoice().getFactoryID()));
            assertTrue(RewardRegistry.INSTANCE.getAll().contains(FactoryRewardChoice.INSTANCE));
        }

        private long countRegistrations(String registryName) {
            ResourceKey id = ResourceKey.parse(registryName);
            return RewardRegistry.INSTANCE.getAll().stream()
                .filter(factory -> id.equals(factory.getRegistryName()))
                .count();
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
}
