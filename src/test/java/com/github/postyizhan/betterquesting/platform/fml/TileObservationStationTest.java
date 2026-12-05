package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TileObservationStationTest {
    private static final UUID OWNER = new UUID(0, 1);
    private static final UUID OTHER_PLAYER = new UUID(0, 2);
    private static final UUID QUEST = new UUID(1, 0);

    @BeforeAll
    static void loadVanillaRegistry() throws ClassNotFoundException {
        Class.forName("net.minecraft.Block");
    }

    @Test
    void repeatedScansOfSamePartialStackDoNotCreditItTwice() {
        var task = task(spec(Item.diamond, 3));
        var quests = questsWithTask(task);
        List<UUID> dirty = new ArrayList<>();
        var diamonds = new ItemStack(Item.diamond, 2);

        TileObservationStation.applyToTasks(OWNER, List.of(diamonds), quests, dirty::add);
        TileObservationStation.applyToTasks(OWNER, List.of(diamonds), quests, dirty::add);

        assertArrayEquals(new int[] {2}, task.getUsersProgress(OWNER));
        assertFalse(task.isComplete(OWNER));
        assertEquals(List.of(OWNER), dirty);
        assertEquals(2, diamonds.stackSize);

        TileObservationStation.applyToTasks(OWNER, List.of(diamonds, new ItemStack(Item.diamond)), quests, dirty::add);

        assertTrue(task.isComplete(OWNER));
        assertArrayEquals(new int[] {0}, task.getUsersProgress(OTHER_PLAYER));
        assertEquals(List.of(OWNER, OWNER), dirty);
        assertEquals(2, diamonds.stackSize);
    }

    @Test
    void aFreshScanRecomputesPartialCountsAndKeepsSatisfiedRequirements() {
        var task = task(spec(Item.diamond, 2), spec(Item.stick, 5));
        var quests = questsWithTask(task);
        List<UUID> dirty = new ArrayList<>();
        TileObservationStation.applyToTasks(OWNER, List.of(new ItemStack(Item.diamond, 2),
            new ItemStack(Item.stick, 3)), quests, dirty::add);
        TileObservationStation.applyToTasks(OWNER, List.of(new ItemStack(Item.stick, 1)), quests, dirty::add);

        assertArrayEquals(new int[] {2, 1}, task.getUsersProgress(OWNER));
        assertEquals(List.of(OWNER, OWNER), dirty);
    }

    @Test
    void groupDetectRecomputesAllRequirementsFromOneScan() {
        var task = task(spec(Item.diamond, 2), spec(Item.stick, 5));
        task.groupDetect = true;
        var quests = questsWithTask(task);
        List<UUID> dirty = new ArrayList<>();
        TileObservationStation.applyToTasks(OWNER, List.of(new ItemStack(Item.diamond, 2)), quests, dirty::add);
        TileObservationStation.applyToTasks(OWNER, List.of(new ItemStack(Item.stick, 5)), quests, dirty::add);

        assertArrayEquals(new int[] {0, 5}, task.getUsersProgress(OWNER));
        assertFalse(task.isComplete(OWNER));
    }

    @Test
    void onlyEligibleNonConsumingTasksSeeTheObservation() {
        var locked = task(spec(Item.diamond, 1));
        var consuming = task(spec(Item.diamond, 1));
        consuming.consume = true;
        var quests = questsWithTask(locked);
        var lockedQuest = quests.get(QUEST);
        lockedQuest.setRequirements(List.of(new UUID(1, 1)));
        quests.createNew(new UUID(1, 2)).getTasks().add(0, consuming);
        var stack = new ItemStack(Item.diamond);
        List<UUID> dirty = new ArrayList<>();

        TileObservationStation.applyToTasks(OWNER, List.of(stack), quests, dirty::add);
        assertTrue(dirty.isEmpty());
        assertFalse(locked.isComplete(OWNER));
        assertFalse(consuming.isComplete(OWNER));

        lockedQuest.setProperty(NativeProps.LOCKED_PROGRESS, true);
        TileObservationStation.applyToTasks(OWNER, List.of(stack), quests, dirty::add);
        assertTrue(locked.isComplete(OWNER));
        assertFalse(consuming.isComplete(OWNER));
        assertEquals(List.of(OWNER), dirty);
        assertEquals(1, stack.stackSize);
    }

    @Test
    void reloadRestoresOwnerAndIgnoresInvalidOwnerTags() {
        var tile = new TileObservationStation();
        var valid = new NBTTagCompound();
        valid.setString("owner", OWNER.toString());
        tile.readFromNBT(valid);
        var saved = new NBTTagCompound();
        tile.writeOwner(saved);
        assertEquals(OWNER.toString(), saved.getString("owner"));

        var invalid = new NBTTagCompound();
        invalid.setInteger("owner", 12);
        tile.readFromNBT(invalid);
        var cleared = new NBTTagCompound();
        tile.writeOwner(cleared);
        assertFalse(cleared.hasKey("owner"));
    }

    private static QuestDatabase questsWithTask(TaskRetrieval task) {
        var quests = new QuestDatabase();
        quests.createNew(QUEST).getTasks().add(0, task);
        return quests;
    }

    private static TaskRetrieval task(ItemTypeSpec... specs) {
        var task = new TaskRetrieval();
        task.requiredItems.addAll(List.of(specs));
        return task;
    }

    private static ItemTypeSpec spec(Item item, int count) {
        var spec = new ItemTypeSpec();
        spec.itemId = "mite:" + item.itemID;
        spec.amount = count;
        return spec;
    }
}
