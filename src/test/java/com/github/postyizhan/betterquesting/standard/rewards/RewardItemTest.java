package com.github.postyizhan.betterquesting.standard.rewards;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RewardItemTest {
    private static final String STONE = "minecraft:stone";
    private static final String LOG = "minecraft:log";

    @Nested
    class ConfigTest {

        @Test
        void newRewardHasUpstreamFieldDefaults() {
            RewardItem reward = new RewardItem();

            assertTrue(reward.items.isEmpty());
            assertFalse(reward.ignoreDisabled);
        }

        @Test
        void rewardReportsFactoryIdAndName() {
            RewardItem reward = new RewardItem();

            assertEquals(ResourceKey.parse("bq_standard:item"), reward.getFactoryID());
            assertEquals("bq_standard.reward.item", reward.getUnlocalisedName());
        }

        @Test
        void twoItemsRoundTripThroughNbt() {
            RewardItem source = new RewardItem();
            source.items.add(specOf(STONE, 0, 5, ""));
            ItemTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setInteger("a", 1);
            source.items.add(tagged);

            RewardItem loaded = new RewardItem();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertEquals(2, loaded.items.size());
            assertEquals(STONE, loaded.items.get(0).itemId);
            assertEquals(0, loaded.items.get(0).meta);
            assertEquals(5, loaded.items.get(0).amount);
            assertEquals("", loaded.items.get(0).oreDict);
            assertEquals(LOG, loaded.items.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, loaded.items.get(1).meta);
            assertEquals(2, loaded.items.get(1).amount);
            assertEquals("logWood", loaded.items.get(1).oreDict);
            assertEquals(1, loaded.items.get(1).tags.getInteger("a"));
            assertEquals(1, loaded.items.get(1).tags.getTags().size());
        }

        @Test
        void readingEmptyCompoundYieldsEmptyListAndIgnoreDisabledFalse() {
            RewardItem reward = new RewardItem();
            reward.items.add(specOf(STONE, 0, 1, ""));
            reward.ignoreDisabled = true;

            reward.readFromNBT(new NBTTagCompound());

            assertTrue(reward.items.isEmpty());
            assertFalse(reward.ignoreDisabled);
        }

        @Test
        void ignoreDisabledTrueRoundTripsThroughNbt() {
            RewardItem source = new RewardItem();
            source.ignoreDisabled = true;

            RewardItem loaded = new RewardItem();
            loaded.readFromNBT(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded.ignoreDisabled);
        }

        @Test
        void ignoreDisabledIsReadFromItsOwnKeyNotFromItems() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setBoolean("ignoreDisabled", true);
            RewardItem reward = new RewardItem();

            reward.readFromNBT(nbt);

            assertTrue(reward.ignoreDisabled);
            assertTrue(reward.items.isEmpty());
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
            RewardItem fromInt = new RewardItem();
            RewardItem fromString = new RewardItem();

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
            list.appendTag(new NBTTagInt("", 5));
            list.appendTag(specOf(LOG, 2, 3, "logWood").writeToNBT(new NBTTagCompound()));
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("rewards", list);
            RewardItem reward = new RewardItem();

            reward.readFromNBT(nbt);

            assertEquals(2, reward.items.size());
            assertEquals(STONE, reward.items.get(0).itemId);
            assertEquals(1, reward.items.get(0).amount);
            assertEquals(LOG, reward.items.get(1).itemId);
            assertEquals(2, reward.items.get(1).meta);
            assertEquals(3, reward.items.get(1).amount);
            assertEquals("logWood", reward.items.get(1).oreDict);
        }

        @Test
        void nonListRewardsKeyReadsAsEmptyList() {
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setString("rewards", "junk");
            RewardItem reward = new RewardItem();
            reward.items.add(specOf(STONE, 0, 1, ""));

            reward.readFromNBT(nbt);

            assertTrue(reward.items.isEmpty());
        }

        @Test
        void itemsKeyIsNotReadAsTheRewardList() {
            NBTTagList list = new NBTTagList();
            list.appendTag(specOf(STONE, 0, 1, "").writeToNBT(new NBTTagCompound()));
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setTag("items", list);
            RewardItem reward = new RewardItem();

            reward.readFromNBT(nbt);

            assertTrue(reward.items.isEmpty());
        }

        @Test
        void writeToNbtAlwaysWritesRewardsListAndIgnoreDisabled() {
            NBTTagCompound written = new RewardItem().writeToNBT(new NBTTagCompound());

            assertEquals(9, NbtCompat.getTagId(written, "rewards"));
            assertEquals(0, NbtCompat.getListOrEmpty(written, "rewards").tagCount());
            assertEquals(1, NbtCompat.getTagId(written, "ignoreDisabled"));
            assertFalse(written.getBoolean("ignoreDisabled"));
            assertFalse(written.hasKey("items"));
        }

        @Test
        void writeToNbtWritesOneCompoundPerItemWithMatchingContent() {
            RewardItem reward = new RewardItem();
            reward.items.add(specOf(STONE, 3, 5, ""));
            ItemTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setInteger("a", 1);
            reward.items.add(tagged);
            reward.ignoreDisabled = true;

            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());

            NBTTagList list = NbtCompat.getListOrEmpty(written, "rewards");
            assertEquals(9, written.getTag("rewards").getId());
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
            // 写原始值、读时归一化：ItemTypeSpec.writeToNBT 写出原始 meta（-1，与上游
            // NbtBlockType.writeToNBT 一致），归一化只发生在 readFromNBT。
            assertEquals(-1, second.getInteger("Damage"));
            assertEquals("logWood", second.getString("OreDict"));
            assertEquals(1, second.getCompoundTag("tag").getInteger("a"));
            assertTrue(written.getBoolean("ignoreDisabled"));

            ItemTypeSpec reread = new ItemTypeSpec();
            reread.readFromNBT(second);
            assertEquals(ItemTypeSpec.WILDCARD_META, reread.meta);
        }

        @Test
        void writeToNbtDoesNotAliasItemTagsIntoTheList() {
            RewardItem reward = new RewardItem();
            ItemTypeSpec spec = specOf(STONE, 0, 1, "");
            spec.tags.setInteger("a", 1);
            reward.items.add(spec);

            NBTTagCompound written = reward.writeToNBT(new NBTTagCompound());
            spec.tags.setInteger("a", 2);
            NBTTagCompound stored = NbtCompat.getCompoundAt(NbtCompat.getListOrEmpty(written, "rewards"), 0);

            assertEquals(1, stored.getCompoundTag("tag").getInteger("a"));
        }

        @Test
        void writeToNbtKeepsCallerCompoundKeysOutsideItsOwn() {
            NBTTagCompound target = new NBTTagCompound();
            target.setInteger("index", 7);

            NBTTagCompound written = new RewardItem().writeToNBT(target);

            assertSame(target, written);
            assertEquals(7, written.getInteger("index"));
            assertTrue(written.hasKey("rewards"));
            assertTrue(written.hasKey("ignoreDisabled"));
        }
    }

    @Nested
    class FactoryTest {

        @Test
        void factoryExposesUpstreamItemRegistryName() {
            assertEquals("bq_standard:item", FactoryRewardItem.INSTANCE.getRegistryName().toString());
            assertEquals("bq_standard", FactoryRewardItem.INSTANCE.getRegistryName().getDomain());
            assertEquals("item", FactoryRewardItem.INSTANCE.getRegistryName().getPath());
        }

        @Test
        void factoryCreatesItemRewards() {
            RewardItem first = FactoryRewardItem.INSTANCE.createNew();
            RewardItem second = FactoryRewardItem.INSTANCE.createNew();

            assertTrue(first instanceof RewardItem);
            assertTrue(first.items.isEmpty());
            assertFalse(first.ignoreDisabled);
            assertNotSame(first, second);
        }

        @Test
        void loadFromDataRebuildsTwoItems() {
            RewardItem source = new RewardItem();
            source.items.add(specOf(STONE, 0, 5, ""));
            ItemTypeSpec tagged = specOf(LOG, -1, 2, "logWood");
            tagged.tags.setInteger("a", 1);
            source.items.add(tagged);
            source.ignoreDisabled = true;

            RewardItem loaded = FactoryRewardItem.INSTANCE.loadFromData(source.writeToNBT(new NBTTagCompound()));

            assertTrue(loaded instanceof RewardItem);
            assertEquals(2, loaded.items.size());
            assertEquals(STONE, loaded.items.get(0).itemId);
            assertEquals(5, loaded.items.get(0).amount);
            assertEquals(LOG, loaded.items.get(1).itemId);
            assertEquals(ItemTypeSpec.WILDCARD_META, loaded.items.get(1).meta);
            assertEquals(2, loaded.items.get(1).amount);
            assertEquals("logWood", loaded.items.get(1).oreDict);
            assertEquals(1, loaded.items.get(1).tags.getInteger("a"));
            assertTrue(loaded.ignoreDisabled);
            assertEquals(FactoryRewardItem.INSTANCE.getRegistryName(), loaded.getFactoryID());
        }

        @Test
        void loadFromDataFromEmptyCompoundYieldsEmptyReward() {
            RewardItem loaded = FactoryRewardItem.INSTANCE.loadFromData(new NBTTagCompound());

            assertTrue(loaded.items.isEmpty());
            assertFalse(loaded.ignoreDisabled);
        }

        @Test
        void registrationIsIdempotent() {
            StandardRewardFactories.register();
            assertEquals(1, countRegistrations("bq_standard:item"));

            StandardRewardFactories.register();
            StandardRewardFactories.register();

            assertEquals(1, countRegistrations("bq_standard:item"));
        }

        @Test
        void registryHoldsItemFactoryUnderItsId() {
            StandardRewardFactories.register();

            assertSame(FactoryRewardItem.INSTANCE, RewardRegistry.INSTANCE.getFactory(ResourceKey.parse("bq_standard:item")));
            assertSame(FactoryRewardItem.INSTANCE, RewardRegistry.INSTANCE.getFactory(new RewardItem().getFactoryID()));
            assertTrue(RewardRegistry.INSTANCE.getAll().contains(FactoryRewardItem.INSTANCE));
        }

        @Test
        void registryCreatesItemRewardById() {
            StandardRewardFactories.register();

            Object reward = RewardRegistry.INSTANCE.createNew(ResourceKey.parse("bq_standard:item"));

            assertTrue(reward instanceof RewardItem);
            assertTrue(((RewardItem) reward).items.isEmpty());
            assertEquals(FactoryRewardItem.INSTANCE.getRegistryName(), ((RewardItem) reward).getFactoryID());
        }

        @Test
        void itemFactoryIdIsDistinctFromXpFactoryId() {
            assertNotEquals(FactoryRewardItem.INSTANCE.getRegistryName(), FactoryRewardXP.INSTANCE.getRegistryName());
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
