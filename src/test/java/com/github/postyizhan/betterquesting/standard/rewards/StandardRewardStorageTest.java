package com.github.postyizhan.betterquesting.standard.rewards;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.placeholders.rewards.RewardPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.questing.rewards.RewardStorage;
import com.github.postyizhan.betterquesting.standard.loot.LootEntry;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class StandardRewardStorageTest {
    private static final int REWARD_INDEX = 3;
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-000000000021");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-000000000022");
    private static final UUID QUEST_ID = UUID.fromString("00000001-0000-0001-0000-000000000005");

    @Test
    void lootGroupConfigurationRoundTripsAndTheSeedReproducesWeightedEntries() {
        StandardRewardFactories.register();
        var config = storageOf(new RewardLootGroup(4, 6)).writeToNBT(new NBTTagList(), null);
        assertEnvelope(config, "bq_standard:loot_group");
        var loaded = new RewardStorage();
        loaded.readFromNBT(config, false);
        var reward = assertInstanceOf(RewardLootGroup.class, loaded.getValue(REWARD_INDEX));
        assertEquals(4, reward.groupId());

        var group = new LootGroup();
        var light = new LootEntry();
        for (String id : List.of("minecraft:stick", "minecraft:apple")) {
            var item = new ItemTypeSpec();
            item.itemId = id;
            light.items.add(item);
        }
        var heavy = new LootEntry();
        heavy.weight = 3;
        var diamond = new ItemTypeSpec();
        diamond.itemId = "minecraft:diamond";
        heavy.items.add(diamond);
        group.add(1, heavy);
        group.add(0, light);

        var expected = List.of("minecraft:diamond", "minecraft:diamond", "minecraft:stick", "minecraft:apple",
            "minecraft:diamond", "minecraft:diamond", "minecraft:diamond");
        assertEquals(expected, reward.roll(group, new Random(0)).stream().map(item -> item.itemId).toList());
        assertEquals(expected, reward.roll(group, new Random(0)).stream().map(item -> item.itemId).toList());
    }

    @Nested
    class Item {
        @Test
        void itemsAndIgnoreDisabledRoundTripThroughStorageEnvelopes() {
            StandardRewardFactories.register();
            RewardItem source = new RewardItem();
            source.items.clear();
            ItemTypeSpec taggedSpec = new ItemTypeSpec();
            taggedSpec.itemId = "minecraft:diamond_sword";
            taggedSpec.meta = 5;
            taggedSpec.amount = 1;
            taggedSpec.tags.setInteger("a", 1);
            ItemTypeSpec oreSpec = new ItemTypeSpec();
            oreSpec.itemId = "minecraft:iron_ore";
            oreSpec.meta = 0;
            oreSpec.amount = 7;
            oreSpec.oreDict = "oreIron";
            source.items.add(taggedSpec);
            source.items.add(oreSpec);
            source.ignoreDisabled = false;

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:item");

            RewardStorage loaded = new RewardStorage();
            loaded.readFromNBT(config, false);

            assertEquals(1, loaded.size());
            RewardItem reward = assertInstanceOf(RewardItem.class, loaded.getValue(REWARD_INDEX));
            assertEquals("bq_standard:item", reward.getFactoryID().toString());
            assertFalse(reward.ignoreDisabled);
            assertEquals(2, reward.items.size());

            ItemTypeSpec loadedTagged = reward.items.get(0);
            assertEquals("minecraft:diamond_sword", loadedTagged.itemId);
            assertEquals(5, loadedTagged.meta);
            assertEquals(1, loadedTagged.amount);
            assertEquals("", loadedTagged.oreDict);
            assertEquals(1, loadedTagged.tags.getInteger("a"));
            assertEquals(List.of("a"), NbtCompat.sortedKeys(loadedTagged.tags));

            ItemTypeSpec loadedOre = reward.items.get(1);
            assertEquals("minecraft:iron_ore", loadedOre.itemId);
            assertEquals(0, loadedOre.meta);
            assertEquals(7, loadedOre.amount);
            assertEquals("oreIron", loadedOre.oreDict);
            assertTrue(loadedOre.tags.hasNoTags());
        }
    }

    @Nested
    class XP {
        @Test
        void amountLevelsAndIgnoreDisabledRoundTripThroughStorageEnvelopes() {
            StandardRewardFactories.register();
            RewardXP source = new RewardXP();
            source.amount = 42;
            source.levels = false;
            source.ignoreDisabled = true;

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:xp");

            RewardStorage loaded = new RewardStorage();
            loaded.readFromNBT(config, false);

            assertEquals(1, loaded.size());
            RewardXP reward = assertInstanceOf(RewardXP.class, loaded.getValue(REWARD_INDEX));
            assertEquals("bq_standard:xp", reward.getFactoryID().toString());
            assertEquals(42, reward.amount);
            assertFalse(reward.levels);
            assertTrue(reward.ignoreDisabled);
        }
    }

    @Nested
    class Command {
        @Test
        void commandFlagsAndIgnoreDisabledRoundTripThroughStorageEnvelopes() {
            StandardRewardFactories.register();
            RewardCommand source = new RewardCommand();
            source.command = "say hi";
            source.hideCmd = true;
            source.viaPlayer = true;
            source.ignoreDisabled = false;

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:command");

            RewardStorage loaded = new RewardStorage();
            loaded.readFromNBT(config, false);

            assertEquals(1, loaded.size());
            RewardCommand reward = assertInstanceOf(RewardCommand.class, loaded.getValue(REWARD_INDEX));
            assertEquals("bq_standard:command", reward.getFactoryID().toString());
            assertEquals("say hi", reward.command);
            assertTrue(reward.hideCmd);
            assertTrue(reward.viaPlayer);
            assertFalse(reward.ignoreDisabled);
        }
    }

    @Nested
    class Scoreboard {
        @Test
        void fieldsRoundTripAndTypeIsHardcodedToDummy() {
            StandardRewardFactories.register();
            RewardScoreboard source = new RewardScoreboard();
            source.score = "kills";
            source.type = "kills";
            source.value = 9;
            source.relative = false;
            source.ignoreDisabled = true;

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:scoreboard");
            // 上游 RewardScoreboard.writeToNBT 写死 json.setString("type", "dummy")，字段值不写回。
            assertEquals("dummy", ((NBTTagCompound) config.tagAt(0)).getString("type"));

            RewardStorage loaded = new RewardStorage();
            loaded.readFromNBT(config, false);

            assertEquals(1, loaded.size());
            RewardScoreboard reward = assertInstanceOf(RewardScoreboard.class, loaded.getValue(REWARD_INDEX));
            assertEquals("bq_standard:scoreboard", reward.getFactoryID().toString());
            assertEquals("kills", reward.score);
            assertEquals("dummy", reward.type);
            assertEquals(9, reward.value);
            assertFalse(reward.relative);
            assertTrue(reward.ignoreDisabled);
        }
    }

    @Nested
    class QuestCompletion {
        @Test
        void questIdSilentAndIgnoreDisabledRoundTripThroughStorageEnvelopes() {
            StandardRewardFactories.register();
            RewardQuestCompletion source = new RewardQuestCompletion();
            source.questNum = QUEST_ID;
            source.isSilent = true;
            source.ignoreDisabled = false;

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:questcompletion");
            NBTTagCompound envelope = (NBTTagCompound) config.tagAt(0);
            assertEquals(8, NbtCompat.getTagId(envelope, "questID"));
            assertEquals(UuidConverter.encodeUuid(QUEST_ID), envelope.getString("questID"));

            RewardStorage loaded = new RewardStorage();
            loaded.readFromNBT(config, false);

            assertEquals(1, loaded.size());
            RewardQuestCompletion reward = assertInstanceOf(RewardQuestCompletion.class, loaded.getValue(REWARD_INDEX));
            assertEquals("bq_standard:questcompletion", reward.getFactoryID().toString());
            assertEquals(QUEST_ID, reward.questNum);
            assertTrue(reward.isSilent);
            assertFalse(reward.ignoreDisabled);
        }
    }

    @Nested
    class Choice {
        @Test
        void choicesRoundTripAndSelectionIsNotPersisted() {
            StandardRewardFactories.register();
            RewardChoice source = new RewardChoice();
            source.choices.clear();
            source.choices.add(itemSpec("minecraft:apple", 0, 3, ""));
            source.choices.add(itemSpec("minecraft:golden_apple", 0, 1, ""));
            source.ignoreDisabled = true;
            source.setSelection(PLAYER_A, 1);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:choice");
            // 信封里只有 rewardID / index / ignoreDisabled / choices 四个键，选中态不落盘。
            assertEquals(
                List.of("choices", "ignoreDisabled", "index", "rewardID"),
                NbtCompat.sortedKeys((NBTTagCompound) config.tagAt(0)));

            RewardStorage loaded = new RewardStorage();
            loaded.readFromNBT(config, false);

            assertEquals(1, loaded.size());
            RewardChoice reward = assertInstanceOf(RewardChoice.class, loaded.getValue(REWARD_INDEX));
            assertEquals("bq_standard:choice", reward.getFactoryID().toString());
            assertTrue(reward.ignoreDisabled);
            assertEquals(2, reward.choices.size());
            assertItemSpec(reward.choices.get(0), "minecraft:apple", 0, 3, "");
            assertItemSpec(reward.choices.get(1), "minecraft:golden_apple", 0, 1, "");
            assertEquals(-1, reward.getSelection(PLAYER_A));
            assertEquals(-1, reward.getSelection(PLAYER_B));
            assertEquals(0, reward.selectionCount());
            assertFalse(reward.isSelectionClaimable(PLAYER_A));
        }
    }

    @Nested
    class UnknownType {
        @Test
        void unknownFactoryIdFallsBackToPlaceholderWithoutThrowing() {
            StandardRewardFactories.register();
            NBTTagCompound envelope = new NBTTagCompound();
            envelope.setString("rewardID", "missing:standard_reward");
            envelope.setInteger("index", REWARD_INDEX);
            envelope.setString("opaque", "reward-data");
            NBTTagList config = new NBTTagList();
            config.appendTag(envelope);

            RewardStorage loaded = new RewardStorage();
            assertDoesNotThrow(() -> loaded.readFromNBT(config, false));

            assertEquals(1, loaded.size());
            IReward value = loaded.getValue(REWARD_INDEX);
            // RewardRegistry.createNew 对未知 ID 返回 null，RewardStorage 以 RewardPlaceholder 承接。
            RewardPlaceholder placeholder = assertInstanceOf(RewardPlaceholder.class, value);
            assertEquals("reward-data", placeholder.getRewardConfigData().getString("opaque"));
            assertEquals("missing:standard_reward", placeholder.getRewardConfigData().getString("rewardID"));

            NBTTagCompound saved = (NBTTagCompound) loaded.writeToNBT(new NBTTagList(), null).tagAt(0);
            assertEquals("betterquesting:placeholder", saved.getString("rewardID"));
            assertEquals(REWARD_INDEX, saved.getInteger("index"));
            assertEquals("reward-data", saved.getCompoundTag("orig_data").getString("opaque"));
            assertEquals("missing:standard_reward", saved.getCompoundTag("orig_data").getString("rewardID"));
        }
    }

    @Nested
    class Registry {
        @Test
        void allSixIdsResolveAndDoubleRegistrationDoesNotThrow() {
            StandardRewardFactories.register();
            List<String> ids = List.of(
                "bq_standard:item",
                "bq_standard:xp",
                "bq_standard:command",
                "bq_standard:scoreboard",
                "bq_standard:questcompletion",
                "bq_standard:choice");
            for (String id : ids) {
                assertNotNull(RewardRegistry.INSTANCE.getFactory(ResourceKey.parse(id)), id);
            }

            assertDoesNotThrow(() -> {
                StandardRewardFactories.register();
                StandardRewardFactories.register();
            });
            for (String id : ids) {
                assertNotNull(RewardRegistry.INSTANCE.getFactory(ResourceKey.parse(id)), id);
            }
        }
    }

    private static RewardStorage storageOf(IReward reward) {
        RewardStorage storage = new RewardStorage();
        storage.add(REWARD_INDEX, reward);
        return storage;
    }

    private static void assertEnvelope(NBTTagList list, String expectedRewardId) {
        assertEquals(1, list.tagCount());
        NBTTagCompound envelope = (NBTTagCompound) list.tagAt(0);
        assertEquals(expectedRewardId, envelope.getString("rewardID"));
        assertEquals(REWARD_INDEX, envelope.getInteger("index"));
    }

    private static ItemTypeSpec itemSpec(String itemId, int meta, int amount, String oreDict) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = itemId;
        spec.meta = meta;
        spec.amount = amount;
        spec.oreDict = oreDict;
        return spec;
    }

    private static void assertItemSpec(ItemTypeSpec spec, String itemId, int meta, int amount, String oreDict) {
        assertEquals(itemId, spec.itemId);
        assertEquals(meta, spec.meta);
        assertEquals(amount, spec.amount);
        assertEquals(oreDict, spec.oreDict);
    }
}
