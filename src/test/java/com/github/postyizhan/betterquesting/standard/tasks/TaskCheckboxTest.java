package com.github.postyizhan.betterquesting.standard.tasks;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskCheckbox;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Test;

class TaskCheckboxTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID PLAYER_C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    @Test
    void newTaskHasNoCompletedPlayers() {
        TaskCheckbox task = new TaskCheckbox();

        assertFalse(task.isComplete(PLAYER_A));
        assertFalse(task.isComplete(PLAYER_B));
        assertEquals(0, writtenUserCount(task, null));
    }

    @Test
    void setCompleteMarksPlayerAndIsIdempotent() {
        TaskCheckbox task = new TaskCheckbox();

        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_A);

        assertTrue(task.isComplete(PLAYER_A));
        assertEquals(1, writtenUserCount(task, null));
    }

    @Test
    void setCompleteWithNullUuidIsIgnored() {
        TaskCheckbox task = new TaskCheckbox();

        assertDoesNotThrow(() -> task.setComplete(null));

        assertEquals(0, writtenUserCount(task, null));
        task.setComplete(PLAYER_A);
        assertTrue(task.isComplete(PLAYER_A));
    }

    @Test
    void isCompleteWithNullUuidIsFalseEvenWhenSetIsNotEmpty() {
        TaskCheckbox task = new TaskCheckbox();
        task.setComplete(PLAYER_A);

        assertDoesNotThrow(() -> assertFalse(task.isComplete(null)));
    }

    @Test
    void resetUserRemovesOnlyThatPlayer() {
        TaskCheckbox task = new TaskCheckbox();
        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_B);

        task.resetUser(PLAYER_A);

        assertFalse(task.isComplete(PLAYER_A));
        assertTrue(task.isComplete(PLAYER_B));
    }

    @Test
    void resetUserWithNullClearsEveryone() {
        TaskCheckbox task = new TaskCheckbox();
        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_B);

        task.resetUser(null);

        assertFalse(task.isComplete(PLAYER_A));
        assertFalse(task.isComplete(PLAYER_B));
        assertEquals(0, writtenUserCount(task, null));
    }

    @Test
    void resetUserForUnknownPlayerIsHarmless() {
        TaskCheckbox task = new TaskCheckbox();
        task.setComplete(PLAYER_A);

        assertDoesNotThrow(() -> task.resetUser(PLAYER_C));

        assertTrue(task.isComplete(PLAYER_A));
    }

    @Test
    void writeProgressWithNullUsersWritesAllPlayers() {
        TaskCheckbox task = new TaskCheckbox();
        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_B);

        NBTTagList list = progressList(task, null);

        assertEquals(2, list.tagCount());
        assertTrue(task.isComplete(PLAYER_A));
        assertTrue(task.isComplete(PLAYER_B));
    }

    @Test
    void writeProgressWithSubsetWritesOnlySubset() {
        TaskCheckbox task = new TaskCheckbox();
        task.setComplete(PLAYER_A);
        task.setComplete(PLAYER_B);

        NBTTagList list = progressList(task, List.of(PLAYER_B));

        assertEquals(1, list.tagCount());
        assertEquals(PLAYER_B.toString(), ((NBTTagString) list.tagAt(0)).data);
    }

    @Test
    void writeProgressAlwaysWritesTheListTagEvenWhenEmpty() {
        TaskCheckbox task = new TaskCheckbox();
        NBTTagCompound nbt = new NBTTagCompound();

        task.writeProgressToNBT(nbt, null);

        assertTrue(nbt.hasKey("completeUsers"));
        assertEquals(0, NbtCompat.getListOrEmpty(nbt, "completeUsers").tagCount());
    }

    @Test
    void readProgressWithoutMergeRebuildsFromScratch() {
        TaskCheckbox source = new TaskCheckbox();
        source.setComplete(PLAYER_A);
        NBTTagCompound nbt = new NBTTagCompound();
        source.writeProgressToNBT(nbt, null);

        TaskCheckbox target = new TaskCheckbox();
        target.setComplete(PLAYER_B);
        target.readProgressFromNBT(nbt, false);

        assertTrue(target.isComplete(PLAYER_A));
        assertFalse(target.isComplete(PLAYER_B));
    }

    @Test
    void readProgressWithMergeKeepsExistingPlayers() {
        TaskCheckbox source = new TaskCheckbox();
        source.setComplete(PLAYER_A);
        NBTTagCompound nbt = new NBTTagCompound();
        source.writeProgressToNBT(nbt, null);

        TaskCheckbox target = new TaskCheckbox();
        target.setComplete(PLAYER_B);
        target.readProgressFromNBT(nbt, true);

        assertTrue(target.isComplete(PLAYER_A));
        assertTrue(target.isComplete(PLAYER_B));
    }

    @Test
    void progressRoundTripsThroughNbt() {
        TaskCheckbox source = new TaskCheckbox();
        source.setComplete(PLAYER_A);
        source.setComplete(PLAYER_B);
        NBTTagCompound nbt = new NBTTagCompound();
        source.writeProgressToNBT(nbt, null);

        TaskCheckbox loaded = new TaskCheckbox();
        loaded.readProgressFromNBT(nbt, false);

        assertTrue(loaded.isComplete(PLAYER_A));
        assertTrue(loaded.isComplete(PLAYER_B));
        assertFalse(loaded.isComplete(PLAYER_C));
    }

    @Test
    void malformedEntriesAreSkippedWithoutAbortingValidOnes() {
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagString("", PLAYER_A.toString()));
        list.appendTag(new NBTTagInt("", 5));
        list.appendTag(new NBTTagCompound());
        list.appendTag(new NBTTagString("", "not-a-uuid"));
        list.appendTag(new NBTTagString("", PLAYER_B.toString()));
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("completeUsers", list);
        TaskCheckbox task = new TaskCheckbox();

        assertDoesNotThrow(() -> task.readProgressFromNBT(nbt, false));

        assertTrue(task.isComplete(PLAYER_A));
        assertTrue(task.isComplete(PLAYER_B));
        assertFalse(task.isComplete(PLAYER_C));
    }

    @Test
    void nullDataStringEntriesAreSkipped() {
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagString("abc"));
        list.appendTag(new NBTTagString("", PLAYER_A.toString()));
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("completeUsers", list);
        TaskCheckbox task = new TaskCheckbox();

        assertDoesNotThrow(() -> task.readProgressFromNBT(nbt, false));

        assertTrue(task.isComplete(PLAYER_A));
        assertEquals(1, writtenUserCount(task, null));
    }

    @Test
    void wrongTypeProgressListIsTreatedAsEmpty() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("completeUsers", "garbage");
        TaskCheckbox task = new TaskCheckbox();

        assertDoesNotThrow(() -> task.readProgressFromNBT(nbt, false));

        assertFalse(task.isComplete(PLAYER_A));
    }

    @Test
    void missingProgressListIsTreatedAsEmpty() {
        TaskCheckbox task = new TaskCheckbox();

        assertDoesNotThrow(() -> task.readProgressFromNBT(new NBTTagCompound(), false));

        assertEquals(0, writtenUserCount(task, null));
    }

    /**
     * Regression sentinel: MITE's single-argument {@code NBTTagString(String)} only sets the tag
     * <em>name</em> and leaves {@code data} null, so writing a value requires the two-argument
     * constructor. The previous attempt at this slice failed solely because it used the single
     * argument form and read back {@code data == null}.
     */
    @Test
    void miteStringTagRequiresTwoArgumentConstructorToCarryAValue() {
        assertEquals("abc", new NBTTagString("", "abc").data);
        assertNull(new NBTTagString("abc").data);
    }

    @Test
    void factoryExposesCheckboxRegistryName() {
        assertEquals("bq_standard:checkbox", FactoryTaskCheckbox.INSTANCE.getRegistryName().toString());
    }

    @Test
    void factoryCreatesCheckboxTasks() {
        assertTrue(FactoryTaskCheckbox.INSTANCE.createNew() instanceof TaskCheckbox);
    }

    @Test
    void factoryLoadsCheckboxTasksFromEmptyData() {
        TaskCheckbox task = assertDoesNotThrow(
            () -> FactoryTaskCheckbox.INSTANCE.loadFromData(new NBTTagCompound()));

        assertTrue(task instanceof TaskCheckbox);
        assertFalse(task.isComplete(PLAYER_A));
    }

    @Test
    void taskReportsFactoryIdAndName() {
        TaskCheckbox task = new TaskCheckbox();

        assertEquals(ResourceKey.parse("bq_standard:checkbox"), task.getFactoryID());
        assertEquals("bq_standard.task.checkbox", task.getUnlocalisedName());
    }

    @Test
    void registrationIsIdempotent() {
        StandardTaskFactories.register();
        ResourceKey id = FactoryTaskCheckbox.INSTANCE.getRegistryName();
        assertNotNull(TaskRegistry.INSTANCE.getFactory(id));

        assertDoesNotThrow(() -> {
            StandardTaskFactories.register();
            StandardTaskFactories.register();
        });

        assertEquals(1, TaskRegistry.INSTANCE.getAll().stream()
            .filter(factory -> id.equals(factory.getRegistryName()))
            .count());
    }

    @Test
    void configWriteReturnsSameCompoundAndReadToleratesAnyKeys() {
        TaskCheckbox task = new TaskCheckbox();
        NBTTagCompound nbt = new NBTTagCompound();

        assertSame(nbt, task.writeToNBT(nbt));
        NBTTagCompound arbitrary = new NBTTagCompound();
        arbitrary.setString("anything", "value");
        arbitrary.setInteger("number", 7);
        assertDoesNotThrow(() -> task.readFromNBT(arbitrary));
    }

    private static NBTTagList progressList(TaskCheckbox task, List<UUID> users) {
        return NbtCompat.getListOrEmpty(task.writeProgressToNBT(new NBTTagCompound(), users),
            "completeUsers");
    }

    private static int writtenUserCount(TaskCheckbox task, List<UUID> users) {
        return progressList(task, users).tagCount();
    }
}
