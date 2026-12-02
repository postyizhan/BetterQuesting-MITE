package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link QuestInstance#taskLogicDone(UUID)}, {@link QuestInstance#taskLogicTotal(UUID)} and
 * {@link QuestInstance#isTaskLogicSatisfied(UUID)} to the counting loop of upstream
 * {@code betterquesting.questing.QuestInstance.update(EntityPlayer)} (QuestInstance.java:171-199):
 * ignored tasks are removed from both the done count and the total, unlike {@code canSubmit}, which counts
 * them as complete.
 */
class QuestInstanceTaskLogicTest {
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());
    private static final UUID BOB = UUID.nameUUIDFromBytes("bob".getBytes());

    @Test
    void emptyQuestIsSatisfied() {
        QuestInstance quest = new QuestInstance();

        assertEquals(0, quest.taskLogicDone(ALICE));
        assertEquals(0, quest.taskLogicTotal(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));

        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.NAND);
        assertTrue(quest.isTaskLogicSatisfied(ALICE));
    }

    @Test
    void allTasksCompleteSatisfiesAnd() {
        QuestInstance quest = new QuestInstance();
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        assertEquals(EnumLogic.AND, quest.getProperty(NativeProps.LOGIC_TASK));

        first.setComplete(ALICE);
        second.setComplete(ALICE);

        assertEquals(2, quest.taskLogicDone(ALICE));
        assertEquals(2, quest.taskLogicTotal(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));
    }

    @Test
    void partiallyCompleteFollowsConfiguredLogic() {
        QuestInstance quest = new QuestInstance();
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        first.setComplete(ALICE);

        assertEquals(1, quest.taskLogicDone(ALICE));
        assertEquals(2, quest.taskLogicTotal(ALICE));

        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.AND);
        assertFalse(quest.isTaskLogicSatisfied(ALICE));

        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.OR);
        assertTrue(quest.isTaskLogicSatisfied(ALICE));
    }

    @Test
    void ignoredAndCompleteTaskIsRemovedFromBothCounts() {
        QuestInstance quest = repeatableQuest(0);
        StubTask plain = new StubTask();
        StubTask ignored = new StubTask();
        ignored.ignoredFor.add(ALICE);
        quest.getTasks().add(0, plain);
        quest.getTasks().add(1, ignored);
        ignored.setComplete(ALICE);
        quest.setComplete(ALICE, 10L);

        assertEquals(EnumLogic.AND, quest.getProperty(NativeProps.LOGIC_TASK));
        assertTrue(ignored.isComplete(ALICE));
        assertTrue(ignored.ignored(ALICE));

        // upstream update: done = 1 - 1 = 0, numTasks = 2 - 1 = 1 -> AND not satisfied
        assertEquals(0, quest.taskLogicDone(ALICE));
        assertEquals(1, quest.taskLogicTotal(ALICE));
        assertFalse(quest.isTaskLogicSatisfied(ALICE));

        // canSubmit counts isComplete || ignored over tasks.size(): done = 1 of 2 -> AND false -> negated
        assertTrue(quest.canSubmit(ALICE));
    }

    @Test
    void ignoredAndIncompleteTaskIsRemovedFromTotalOnly() {
        QuestInstance quest = repeatableQuest(0);
        StubTask plain = new StubTask();
        StubTask ignored = new StubTask();
        ignored.ignoredFor.add(ALICE);
        quest.getTasks().add(0, plain);
        quest.getTasks().add(1, ignored);
        quest.setComplete(ALICE, 10L);
        // setComplete marks ignored tasks complete (QuestInstance.setComplete); reset it back to incomplete
        ignored.resetUser(ALICE);
        assertFalse(ignored.isComplete(ALICE));
        assertTrue(ignored.ignored(ALICE));

        // upstream update: done = 0, numTasks = 2 - 1 = 1 -> AND not satisfied
        assertEquals(0, quest.taskLogicDone(ALICE));
        assertEquals(1, quest.taskLogicTotal(ALICE));
        assertFalse(quest.isTaskLogicSatisfied(ALICE));

        // canSubmit counts isComplete || ignored over tasks.size(): done = 1 of 2 -> AND false -> negated
        assertTrue(quest.canSubmit(ALICE));

        plain.setComplete(ALICE);
        // plain complete, ignored incomplete: done = 1 of 1 -> AND satisfied
        assertEquals(1, quest.taskLogicDone(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));
        // canSubmit: done = 2 of 2 -> AND satisfied -> negated
        assertFalse(quest.canSubmit(ALICE));
    }

    @Test
    void ignoredTaskDoesNotHideTheRemainingCompletedTask() {
        QuestInstance quest = new QuestInstance();
        StubTask done = new StubTask();
        StubTask ignored = new StubTask();
        ignored.ignoredFor.add(ALICE);
        quest.getTasks().add(0, done);
        quest.getTasks().add(1, ignored);
        done.setComplete(ALICE);

        assertFalse(ignored.isComplete(ALICE));
        assertTrue(ignored.ignored(ALICE));

        assertEquals(1, quest.taskLogicDone(ALICE));
        assertEquals(1, quest.taskLogicTotal(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));
    }

    @Test
    void norIsSatisfiedWhenNothingIsDone() {
        QuestInstance quest = new QuestInstance();
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.NOR);

        assertEquals(0, quest.taskLogicDone(ALICE));
        assertEquals(2, quest.taskLogicTotal(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));

        first.setComplete(ALICE);
        assertEquals(1, quest.taskLogicDone(ALICE));
        assertFalse(quest.isTaskLogicSatisfied(ALICE));
    }

    @Test
    void xorIsSatisfiedForExactlyOneDoneTask() {
        QuestInstance quest = new QuestInstance();
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.XOR);

        first.setComplete(ALICE);
        assertEquals(1, quest.taskLogicDone(ALICE));
        assertEquals(2, quest.taskLogicTotal(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));

        second.setComplete(ALICE);
        assertEquals(2, quest.taskLogicDone(ALICE));
        assertFalse(quest.isTaskLogicSatisfied(ALICE));
    }

    @Test
    void xorWithIgnoredTaskStillSeesTheReducedCounts() {
        QuestInstance quest = new QuestInstance();
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        second.ignoredFor.add(ALICE);
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.XOR);
        first.setComplete(ALICE);
        second.setComplete(ALICE);

        // Both complete, but the ignored one is removed: done = 1, total = 1 -> XOR satisfied
        assertEquals(1, quest.taskLogicDone(ALICE));
        assertEquals(1, quest.taskLogicTotal(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));
    }

    @Test
    void nullUuidIsForwardedToTheTasks() {
        QuestInstance quest = new QuestInstance();
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        second.ignoredFor.add(ALICE);
        second.complete.add(ALICE);
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);

        // StubTask.ignored(null) and StubTask.isComplete(null) both return false: nothing is ignored for null,
        // so total = task count and done = 0 -> AND over 0 of 2 is not satisfied.
        assertFalse(first.ignored(null));
        assertFalse(first.isComplete(null));

        assertEquals(0, quest.taskLogicDone(null));
        assertEquals(2, quest.taskLogicTotal(null));
        assertFalse(quest.isTaskLogicSatisfied(null));

        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.NOR);
        assertTrue(quest.isTaskLogicSatisfied(null));
    }

    @Test
    void countsAreEvaluatedPerPlayer() {
        QuestInstance quest = new QuestInstance();
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        first.setComplete(ALICE);

        // ALICE: done = 1 of 2 -> AND not satisfied
        assertEquals(1, quest.taskLogicDone(ALICE));
        assertEquals(2, quest.taskLogicTotal(ALICE));
        assertFalse(quest.isTaskLogicSatisfied(ALICE));

        assertEquals(0, quest.taskLogicDone(BOB));
        assertEquals(2, quest.taskLogicTotal(BOB));
        assertFalse(quest.isTaskLogicSatisfied(BOB));
    }

    @Test
    void ignoredStateIsEvaluatedPerPlayer() {
        QuestInstance quest = new QuestInstance();
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        second.ignoredFor.add(ALICE);
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        first.setComplete(ALICE);
        second.setComplete(BOB);

        // ALICE: second ignored and incomplete -> done = 1, total = 1 -> satisfied
        assertEquals(1, quest.taskLogicDone(ALICE));
        assertEquals(1, quest.taskLogicTotal(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));

        // BOB: second complete, not ignored -> done = 1, total = 2 -> AND not satisfied
        assertEquals(1, quest.taskLogicDone(BOB));
        assertEquals(2, quest.taskLogicTotal(BOB));
        assertFalse(quest.isTaskLogicSatisfied(BOB));
    }

    @Test
    void questWhoseTasksAreAllIgnoredIsSatisfied() {
        QuestInstance quest = new QuestInstance();
        StubTask only = new StubTask();
        only.ignoredFor.add(ALICE);
        quest.getTasks().add(0, only);

        assertEquals(0, quest.taskLogicDone(ALICE));
        assertEquals(0, quest.taskLogicTotal(ALICE));
        assertTrue(quest.isTaskLogicSatisfied(ALICE));

        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.NAND);
        assertTrue(quest.isTaskLogicSatisfied(ALICE));
    }

    private static QuestInstance repeatableQuest(int repeatTime) {
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.REPEAT_TIME, repeatTime);
        return quest;
    }

    private static class StubTask implements ITask {
        final Set<UUID> complete = new HashSet<>();
        final Set<UUID> ignoredFor = new HashSet<>();

        public String getUnlocalisedName() { return "test.task_logic.task"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "task_logic"); }
        public boolean isComplete(UUID uuid) { return uuid != null && complete.contains(uuid); }
        public void setComplete(UUID uuid) { if (uuid != null) complete.add(uuid); }
        public void resetUser(UUID uuid) { if (uuid != null) complete.remove(uuid); }
        public boolean ignored(UUID uuid) { return uuid != null && ignoredFor.contains(uuid); }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
        public NBTTagCompound writeProgressToNBT(NBTTagCompound nbt, List<UUID> users) { return nbt; }
        public void readProgressFromNBT(NBTTagCompound nbt, boolean merge) { }
    }
}
