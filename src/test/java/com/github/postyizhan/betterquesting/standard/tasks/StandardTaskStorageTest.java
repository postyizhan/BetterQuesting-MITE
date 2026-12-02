package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.placeholders.tasks.TaskPlaceholder;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.questing.tasks.TaskStorage;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class StandardTaskStorageTest {
    private static final int TASK_INDEX = 5;
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-000000000011");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-000000000012");

    @Nested
    class BlockBreak {
        @Test
        void configAndProgressRoundTripThroughStorageEnvelopes() {
            StandardTaskFactories.register();
            TaskBlockBreak source = new TaskBlockBreak();
            source.blockTypes.clear();
            BlockTypeSpec logSpec = new BlockTypeSpec();
            logSpec.blockId = "minecraft:log";
            logSpec.meta = 2;
            logSpec.amount = 2;
            logSpec.tags.setInteger("a", 5);
            BlockTypeSpec oreSpec = new BlockTypeSpec();
            oreSpec.blockId = "minecraft:iron_ore";
            oreSpec.meta = 0;
            oreSpec.amount = 3;
            oreSpec.oreDict = "oreIron";
            source.blockTypes.add(logSpec);
            source.blockTypes.add(oreSpec);
            source.readProgressFromNBT(intArrayProgress(intArrayEntry(PLAYER_A, 1, 0)), false);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            NBTTagList progress = storageOf(source).writeProgressToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:block_break");
            assertEnvelope(progress, "bq_standard:block_break");

            TaskStorage loaded = new TaskStorage();
            loaded.readFromNBT(config, false);
            loaded.readProgressFromNBT(progress, false);

            assertEquals(1, loaded.size());
            TaskBlockBreak task = assertInstanceOf(TaskBlockBreak.class, loaded.getValue(TASK_INDEX));
            assertEquals(2, task.blockTypes.size());

            BlockTypeSpec loadedLog = task.blockTypes.get(0);
            assertEquals("minecraft:log", loadedLog.blockId);
            assertEquals(2, loadedLog.meta);
            assertEquals(2, loadedLog.amount);
            assertEquals("", loadedLog.oreDict);
            assertEquals(5, loadedLog.tags.getInteger("a"));
            assertEquals(List.of("a"), NbtCompat.sortedKeys(loadedLog.tags));

            BlockTypeSpec loadedOre = task.blockTypes.get(1);
            assertEquals("minecraft:iron_ore", loadedOre.blockId);
            assertEquals(0, loadedOre.meta);
            assertEquals(3, loadedOre.amount);
            assertEquals("oreIron", loadedOre.oreDict);
            assertTrue(loadedOre.tags.hasNoTags());

            assertArrayEquals(new int[] {1, 0}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_B));
            assertFalse(source.isSatisfied(source.getUsersProgress(PLAYER_A)));
            assertEquals(
                source.isSatisfied(source.getUsersProgress(PLAYER_A)),
                task.isSatisfied(task.getUsersProgress(PLAYER_A)));
            assertTrue(source.isSatisfied(new int[] {2, 3}));
            assertEquals(source.isSatisfied(new int[] {2, 3}), task.isSatisfied(new int[] {2, 3}));
        }
    }

    @Nested
    class Retrieval {
        @Test
        void flagsItemsAndProgressRoundTripThroughStorageEnvelopes() {
            StandardTaskFactories.register();
            TaskRetrieval source = new TaskRetrieval();
            source.requiredItems.clear();
            source.requiredItems.add(itemSpec("minecraft:wheat", 0, 3, ""));
            source.requiredItems.add(itemSpec("minecraft:iron_ingot", 0, 4, "ingotIron"));
            source.partialMatch = false;
            source.ignoreNBT = false;
            source.consume = true;
            source.groupDetect = true;
            source.autoConsume = true;
            source.requireOnlyOneItem = true;
            source.readProgressFromNBT(intArrayProgress(intArrayEntry(PLAYER_A, 3, 0)), false);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            NBTTagList progress = storageOf(source).writeProgressToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:retrieval");
            assertEnvelope(progress, "bq_standard:retrieval");

            TaskStorage loaded = new TaskStorage();
            loaded.readFromNBT(config, false);
            loaded.readProgressFromNBT(progress, false);

            assertEquals(1, loaded.size());
            TaskRetrieval task = assertInstanceOf(TaskRetrieval.class, loaded.getValue(TASK_INDEX));
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);
            assertTrue(task.consume);
            assertTrue(task.groupDetect);
            assertTrue(task.autoConsume);
            assertTrue(task.requireOnlyOneItem);

            assertEquals(2, task.requiredItems.size());
            assertItemSpec(task.requiredItems.get(0), "minecraft:wheat", 0, 3, "");
            assertItemSpec(task.requiredItems.get(1), "minecraft:iron_ingot", 0, 4, "ingotIron");

            assertArrayEquals(new int[] {3, 0}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_B));
            assertTrue(source.isSatisfied(source.getUsersProgress(PLAYER_A)));
            assertEquals(
                source.isSatisfied(source.getUsersProgress(PLAYER_A)),
                task.isSatisfied(task.getUsersProgress(PLAYER_A)));
            assertFalse(task.isSatisfied(new int[] {2, 0}));
            assertTrue(task.isSatisfied(new int[] {0, 4}));
        }
    }

    @Nested
    class Crafting {
        @Test
        void flagsItemsAndProgressRoundTripThroughStorageEnvelopes() {
            StandardTaskFactories.register();
            TaskCrafting source = new TaskCrafting();
            source.requiredItems.clear();
            source.requiredItems.add(itemSpec("minecraft:stick", 0, 16, ""));
            source.requiredItems.add(itemSpec("minecraft:iron_pickaxe", 0, 1, ""));
            source.allowSmelt = false;
            source.allowAnvil = true;
            source.allowCraftedFromStatistics = true;
            source.partialMatch = false;
            source.ignoreNBT = false;
            source.readProgressFromNBT(intArrayProgress(intArrayEntry(PLAYER_A, 16, 0)), false);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            NBTTagList progress = storageOf(source).writeProgressToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:crafting");
            assertEnvelope(progress, "bq_standard:crafting");

            TaskStorage loaded = new TaskStorage();
            loaded.readFromNBT(config, false);
            loaded.readProgressFromNBT(progress, false);

            assertEquals(1, loaded.size());
            TaskCrafting task = assertInstanceOf(TaskCrafting.class, loaded.getValue(TASK_INDEX));
            assertFalse(task.allowSmelt);
            assertTrue(task.allowCraft);
            assertTrue(task.allowAnvil);
            assertTrue(task.allowCraftedFromStatistics);
            assertFalse(task.partialMatch);
            assertFalse(task.ignoreNBT);

            assertEquals(2, task.requiredItems.size());
            assertItemSpec(task.requiredItems.get(0), "minecraft:stick", 0, 16, "");
            assertItemSpec(task.requiredItems.get(1), "minecraft:iron_pickaxe", 0, 1, "");

            assertArrayEquals(new int[] {16, 0}, task.getUsersProgress(PLAYER_A));
            assertArrayEquals(new int[] {0, 0}, task.getUsersProgress(PLAYER_B));
            assertFalse(source.isSatisfied(source.getUsersProgress(PLAYER_A)));
            assertEquals(
                source.isSatisfied(source.getUsersProgress(PLAYER_A)),
                task.isSatisfied(task.getUsersProgress(PLAYER_A)));
            assertTrue(task.isSatisfied(new int[] {16, 1}));
        }
    }

    @Nested
    class InteractItem {
        @Test
        void fieldsAndProgressRoundTripThroughStorageEnvelopes() {
            StandardTaskFactories.register();
            TaskInteractItem source = new TaskInteractItem();
            source.targetItem = itemSpec("minecraft:stick", 0, 1, "");
            source.targetItem.tags.setString("display", "wand");
            source.targetBlock.blockId = "minecraft:chest";
            source.targetBlock.meta = 4;
            source.ignoreNBT = false;
            source.partialMatch = true;
            source.onInteract = false;
            source.onHit = true;
            source.required = 3;
            source.readProgressFromNBT(intProgress(intEntry(PLAYER_A, 2)), false);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            NBTTagList progress = storageOf(source).writeProgressToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:interact_item");
            assertEnvelope(progress, "bq_standard:interact_item");

            TaskStorage loaded = new TaskStorage();
            loaded.readFromNBT(config, false);
            loaded.readProgressFromNBT(progress, false);

            assertEquals(1, loaded.size());
            TaskInteractItem task = assertInstanceOf(TaskInteractItem.class, loaded.getValue(TASK_INDEX));
            assertNotNull(task.targetItem);
            assertItemSpec(task.targetItem, "minecraft:stick", 0, 1, "");
            assertEquals("wand", task.targetItem.tags.getString("display"));
            assertEquals("minecraft:chest", task.targetBlock.blockId);
            assertEquals(4, task.targetBlock.meta);
            assertEquals(1, task.targetBlock.amount);
            assertEquals("", task.targetBlock.oreDict);
            assertTrue(task.targetBlock.tags.hasNoTags());
            assertFalse(task.ignoreNBT);
            assertTrue(task.partialMatch);
            assertFalse(task.onInteract);
            assertTrue(task.onHit);
            assertEquals(3, task.required);

            assertEquals(2, task.getUsersProgress(PLAYER_A));
            assertEquals(0, task.getUsersProgress(PLAYER_B));
            assertEquals(source.shouldCount(true), task.shouldCount(true));
            assertEquals(source.shouldCount(false), task.shouldCount(false));
            assertTrue(task.shouldCount(true));
            assertFalse(task.shouldCount(false));
        }
    }

    @Nested
    class InteractEntity {
        @Test
        void fieldsAndProgressRoundTripThroughStorageEnvelopes() {
            StandardTaskFactories.register();
            TaskInteractEntity source = new TaskInteractEntity();
            source.targetItem = itemSpec("minecraft:bone", 0, 1, "");
            source.entityID = "Wolf";
            source.entityTags.setInteger("a", 1);
            source.entitySubtypes = false;
            source.ignoreEntityNBT = false;
            source.ignoreItemNBT = true;
            source.partialItemMatch = false;
            source.onInteract = false;
            source.onHit = true;
            source.required = 2;
            source.readProgressFromNBT(intProgress(intEntry(PLAYER_A, 1)), false);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            NBTTagList progress = storageOf(source).writeProgressToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:interact_entity");
            assertEnvelope(progress, "bq_standard:interact_entity");

            TaskStorage loaded = new TaskStorage();
            loaded.readFromNBT(config, false);
            loaded.readProgressFromNBT(progress, false);

            assertEquals(1, loaded.size());
            TaskInteractEntity task = assertInstanceOf(TaskInteractEntity.class, loaded.getValue(TASK_INDEX));
            assertNotNull(task.targetItem);
            assertItemSpec(task.targetItem, "minecraft:bone", 0, 1, "");
            assertTrue(task.ignoreItemNBT);
            assertFalse(task.partialItemMatch);
            assertEquals("Wolf", task.entityID);
            assertEquals(1, task.entityTags.getInteger("a"));
            assertEquals(List.of("a"), NbtCompat.sortedKeys(task.entityTags));
            assertFalse(task.entitySubtypes);
            assertFalse(task.ignoreEntityNBT);
            assertFalse(task.onInteract);
            assertTrue(task.onHit);
            assertEquals(2, task.required);

            assertEquals(1, task.getUsersProgress(PLAYER_A));
            assertEquals(0, task.getUsersProgress(PLAYER_B));
            assertEquals(source.shouldCount(false), task.shouldCount(false));
            assertFalse(task.shouldCount(false));
            assertTrue(task.shouldCount(true));
        }
    }

    @Nested
    class Scoreboard {
        @Test
        void fieldsRoundTripThroughStorageEnvelopes() {
            StandardTaskFactories.register();
            TaskScoreboard source = new TaskScoreboard();
            source.scoreName = "my score";
            source.scoreDisp = "My Score";
            source.type = "dummy";
            source.target = 7;
            source.conversion = 2.5F;
            source.suffix = "pt";
            source.operation = ScoreOperation.NOT;
            source.setComplete(PLAYER_A);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            NBTTagList progress = storageOf(source).writeProgressToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:scoreboard");
            assertEnvelope(progress, "bq_standard:scoreboard");
            // writeToNBT 原样写出；空格→下划线的归一化只发生在 readFromNBT（上游 TaskScoreboard 第 48 行）。
            assertEquals("my score", ((NBTTagCompound) config.tagAt(0)).getString("scoreName"));

            TaskStorage loaded = new TaskStorage();
            loaded.readFromNBT(config, false);
            loaded.readProgressFromNBT(progress, false);

            assertEquals(1, loaded.size());
            TaskScoreboard task = assertInstanceOf(TaskScoreboard.class, loaded.getValue(TASK_INDEX));
            assertEquals("my_score", task.scoreName); // 读侧归一化的结果
            assertEquals("My Score", task.scoreDisp);
            assertEquals("dummy", task.type);
            assertEquals(7, task.target);
            assertEquals(2.5F, task.conversion);
            assertEquals("pt", task.suffix);
            assertEquals(ScoreOperation.NOT, task.operation);
            assertFalse(task.isSatisfied(7));
            assertTrue(task.isSatisfied(6));
            assertEquals(source.isSatisfied(7), task.isSatisfied(7));
            assertEquals(source.isSatisfied(6), task.isSatisfied(6));
            assertTrue(task.isComplete(PLAYER_A));
            assertFalse(task.isComplete(PLAYER_B));
        }
    }

    @Nested
    class XP {
        @Test
        void fieldsAndLongProgressRoundTripThroughStorageEnvelopes() {
            StandardTaskFactories.register();
            TaskXP source = new TaskXP();
            source.amount = 123;
            source.levels = false;
            source.consume = false;
            source.readProgressFromNBT(longProgress(longEntry(PLAYER_A, 9876543210L)), false);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            NBTTagList progress = storageOf(source).writeProgressToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:xp");
            assertEnvelope(progress, "bq_standard:xp");

            TaskStorage loaded = new TaskStorage();
            loaded.readFromNBT(config, false);
            loaded.readProgressFromNBT(progress, false);

            assertEquals(1, loaded.size());
            TaskXP task = assertInstanceOf(TaskXP.class, loaded.getValue(TASK_INDEX));
            assertEquals(123, task.amount);
            assertFalse(task.levels);
            assertFalse(task.consume);

            Long restored = task.getUsersProgress(PLAYER_A);
            assertEquals(Long.class, restored.getClass());
            assertEquals(9876543210L, restored.longValue());
            assertEquals(0L, task.getUsersProgress(PLAYER_B).longValue());
            assertEquals(source.getUsersProgress(PLAYER_A), task.getUsersProgress(PLAYER_A));
            assertEquals(source.isSatisfied(source.getUsersProgress(PLAYER_A), 123L),
                task.isSatisfied(task.getUsersProgress(PLAYER_A), 123L));
            assertTrue(task.isSatisfied(task.getUsersProgress(PLAYER_A), 123L));
        }
    }

    @Nested
    class OptionalRetrieval {
        @Test
        void factoryIdentitySurvivesStorageRoundTrip() {
            StandardTaskFactories.register();
            TaskOptionalRetrieval source = new TaskOptionalRetrieval();
            source.requiredItems.clear();
            source.requiredItems.add(itemSpec("minecraft:apple", 0, 2, ""));
            source.requireOnlyOneItem = true;
            source.readProgressFromNBT(intArrayProgress(intArrayEntry(PLAYER_A, 0)), false);

            NBTTagList config = storageOf(source).writeToNBT(new NBTTagList(), null);
            NBTTagList progress = storageOf(source).writeProgressToNBT(new NBTTagList(), null);
            assertEnvelope(config, "bq_standard:optional_retrieval");
            assertEnvelope(progress, "bq_standard:optional_retrieval");

            TaskStorage loaded = new TaskStorage();
            loaded.readFromNBT(config, false);
            loaded.readProgressFromNBT(progress, false);

            assertEquals(1, loaded.size());
            ITask value = loaded.getValue(TASK_INDEX);
            TaskOptionalRetrieval task = assertInstanceOf(TaskOptionalRetrieval.class, value);
            assertNotEquals(TaskRetrieval.class, value.getClass());
            assertEquals("bq_standard:optional_retrieval", value.getFactoryID().toString());
            assertTrue(task.ignored(PLAYER_A));
            assertTrue(task.ignored(PLAYER_B));
            assertTrue(task.ignored(UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff")));
            assertFalse(new TaskRetrieval().ignored(PLAYER_A));
            assertTrue(task.requireOnlyOneItem);
            assertEquals(1, task.requiredItems.size());
            assertItemSpec(task.requiredItems.get(0), "minecraft:apple", 0, 2, "");
            assertArrayEquals(new int[] {0}, task.getUsersProgress(PLAYER_A));
        }
    }

    @Nested
    class UnknownType {
        @Test
        void unknownFactoryIdFallsBackToPlaceholderWithoutThrowing() {
            StandardTaskFactories.register();
            NBTTagCompound envelope = new NBTTagCompound();
            envelope.setString("taskID", "missing:standard_task");
            envelope.setInteger("index", TASK_INDEX);
            envelope.setString("opaque", "task-data");
            NBTTagList config = new NBTTagList();
            config.appendTag(envelope);

            TaskStorage loaded = new TaskStorage();
            assertDoesNotThrow(() -> loaded.readFromNBT(config, false));

            assertEquals(1, loaded.size());
            TaskPlaceholder placeholder = assertInstanceOf(TaskPlaceholder.class, loaded.getValue(TASK_INDEX));
            assertEquals("task-data", placeholder.getTaskConfigData().getString("opaque"));
            assertEquals("missing:standard_task", placeholder.getTaskConfigData().getString("taskID"));

            NBTTagCompound savedTask = (NBTTagCompound) loaded.writeToNBT(new NBTTagList(), null).tagAt(0);
            assertEquals("betterquesting:placeholder", savedTask.getString("taskID"));
            assertEquals(TASK_INDEX, savedTask.getInteger("index"));
            assertEquals("task-data", savedTask.getCompoundTag("orig_data").getString("opaque"));
            assertEquals("missing:standard_task", savedTask.getCompoundTag("orig_data").getString("taskID"));
        }
    }

    private static TaskStorage storageOf(ITask task) {
        TaskStorage storage = new TaskStorage();
        storage.add(TASK_INDEX, task);
        return storage;
    }

    private static void assertEnvelope(NBTTagList list, String expectedTaskId) {
        assertEquals(1, list.tagCount());
        NBTTagCompound envelope = (NBTTagCompound) list.tagAt(0);
        assertEquals(expectedTaskId, envelope.getString("taskID"));
        assertEquals(TASK_INDEX, envelope.getInteger("index"));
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

    private static NBTTagCompound intArrayEntry(UUID uuid, int... progress) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        entry.setIntArray("data", progress);
        return entry;
    }

    private static NBTTagCompound intEntry(UUID uuid, int value) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        entry.setInteger("value", value);
        return entry;
    }

    private static NBTTagCompound longEntry(UUID uuid, long value) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("uuid", uuid.toString());
        entry.setLong("value", value);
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

    private static NBTTagCompound intArrayProgress(NBTTagCompound... entries) {
        return progressNbt(entries);
    }

    private static NBTTagCompound intProgress(NBTTagCompound... entries) {
        return progressNbt(entries);
    }

    private static NBTTagCompound longProgress(NBTTagCompound... entries) {
        return progressNbt(entries);
    }
}
