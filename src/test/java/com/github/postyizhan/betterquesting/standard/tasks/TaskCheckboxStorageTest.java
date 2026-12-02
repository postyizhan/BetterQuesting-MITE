package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.questing.tasks.TaskStorage;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;

class TaskCheckboxStorageTest {
    private static final String CHECKBOX_ID = "bq_standard:checkbox";
    private static final int TASK_INDEX = 3;
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID PLAYER_C = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Test
    void configRoundTripsThroughStorageEnvelopes() {
        StandardTaskFactories.register();
        TaskStorage source = new TaskStorage();
        source.add(TASK_INDEX, new TaskCheckbox());

        NBTTagList config = source.writeToNBT(new NBTTagList(), null);

        assertEquals(1, config.tagCount());
        NBTTagCompound envelope = (NBTTagCompound) config.tagAt(0);
        assertEquals(CHECKBOX_ID, envelope.getString("taskID"));
        assertEquals(TASK_INDEX, envelope.getInteger("index"));

        TaskStorage loaded = new TaskStorage();
        loaded.readFromNBT(config, false);

        assertEquals(1, loaded.size());
        assertInstanceOf(TaskCheckbox.class, loaded.getValue(TASK_INDEX));
        assertFalse(loaded.getValue(TASK_INDEX).isComplete(PLAYER_A));
    }

    @Test
    void progressRoundTripsThroughStorageEnvelopes() {
        StandardTaskFactories.register();
        TaskStorage source = new TaskStorage();
        TaskCheckbox task = new TaskCheckbox();
        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_B);
        source.add(TASK_INDEX, task);

        NBTTagList config = source.writeToNBT(new NBTTagList(), null);
        NBTTagList progress = source.writeProgressToNBT(new NBTTagList(), null);
        assertEquals(1, progress.tagCount());
        NBTTagCompound envelope = (NBTTagCompound) progress.tagAt(0);
        assertEquals(CHECKBOX_ID, envelope.getString("taskID"));
        assertEquals(TASK_INDEX, envelope.getInteger("index"));

        TaskStorage loaded = reload(config, progress, false);

        assertInstanceOf(TaskCheckbox.class, loaded.getValue(TASK_INDEX));
        assertTrue(loaded.getValue(TASK_INDEX).isComplete(PLAYER_A));
        assertTrue(loaded.getValue(TASK_INDEX).isComplete(PLAYER_B));
        assertFalse(loaded.getValue(TASK_INDEX).isComplete(PLAYER_C));
    }

    @Test
    void progressSubsetOnlyCarriesListedPlayers() {
        StandardTaskFactories.register();
        TaskStorage source = new TaskStorage();
        TaskCheckbox task = new TaskCheckbox();
        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_B);
        source.add(TASK_INDEX, task);

        NBTTagList config = source.writeToNBT(new NBTTagList(), null);
        NBTTagList progress = source.writeProgressToNBT(new NBTTagList(), List.of(PLAYER_A));

        TaskStorage loaded = reload(config, progress, false);

        assertTrue(loaded.getValue(TASK_INDEX).isComplete(PLAYER_A));
        assertFalse(loaded.getValue(TASK_INDEX).isComplete(PLAYER_B));
    }

    @Test
    void progressMergeKeepsPlayersAbsentFromIncomingList() {
        StandardTaskFactories.register();
        TaskStorage loaded = storageWithCompletedPlayers(PLAYER_B);
        NBTTagList onlyA = progressListOf(PLAYER_A);

        loaded.readProgressFromNBT(onlyA, true);

        assertTrue(loaded.getValue(TASK_INDEX).isComplete(PLAYER_A));
        assertTrue(loaded.getValue(TASK_INDEX).isComplete(PLAYER_B));
    }

    @Test
    void progressReplaceDropsPlayersAbsentFromIncomingList() {
        StandardTaskFactories.register();
        TaskStorage loaded = storageWithCompletedPlayers(PLAYER_B);
        NBTTagList onlyA = progressListOf(PLAYER_A);

        loaded.readProgressFromNBT(onlyA, false);

        assertTrue(loaded.getValue(TASK_INDEX).isComplete(PLAYER_A));
        assertFalse(loaded.getValue(TASK_INDEX).isComplete(PLAYER_B));
    }

    @Test
    void progressWithUnknownIndexIsIgnored() {
        StandardTaskFactories.register();
        TaskStorage loaded = storageWithCompletedPlayers(PLAYER_B);
        NBTTagCompound stray = new NBTTagCompound();
        stray.setString("taskID", CHECKBOX_ID);
        stray.setInteger("index", 9);
        stray.setTag("completeUsers", uuidList(PLAYER_A));
        NBTTagList progress = new NBTTagList();
        progress.appendTag(stray);

        assertDoesNotThrow(() -> loaded.readProgressFromNBT(progress, false));

        assertEquals(1, loaded.size());
        assertTrue(loaded.getValue(TASK_INDEX).isComplete(PLAYER_B));
        assertFalse(loaded.getValue(TASK_INDEX).isComplete(PLAYER_A));
        assertFalse(loaded.getValue(TASK_INDEX).isComplete(PLAYER_C));
    }

    private static TaskStorage reload(NBTTagList config, NBTTagList progress, boolean merge) {
        TaskStorage loaded = new TaskStorage();
        loaded.readFromNBT(config, false);
        loaded.readProgressFromNBT(progress, merge);
        return loaded;
    }

    private static TaskStorage storageWithCompletedPlayers(UUID... players) {
        TaskCheckbox task = new TaskCheckbox();
        for (UUID player : players) {
            task.setComplete(player);
        }
        TaskStorage storage = new TaskStorage();
        storage.add(TASK_INDEX, task);
        return storage;
    }

    private static NBTTagList progressListOf(UUID... players) {
        TaskCheckbox task = new TaskCheckbox();
        for (UUID player : players) {
            task.setComplete(player);
        }
        TaskStorage source = new TaskStorage();
        source.add(TASK_INDEX, task);
        return source.writeProgressToNBT(new NBTTagList(), null);
    }

    private static NBTTagList uuidList(UUID... players) {
        TaskCheckbox task = new TaskCheckbox();
        for (UUID player : players) {
            task.setComplete(player);
        }
        return task.writeProgressToNBT(new NBTTagCompound(), null).getTagList("completeUsers");
    }
}
