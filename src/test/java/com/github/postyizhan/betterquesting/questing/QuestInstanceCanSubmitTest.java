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
 * Locks {@link QuestInstance#canSubmit(UUID)} to upstream
 * {@code betterquesting.questing.QuestInstance.canSubmit(EntityPlayer)} (QuestInstance.java:296-326):
 * an unfinished quest is always submittable, while a completed one is only submittable when it is unclaimed,
 * repeatable and its tasks are currently NOT satisfied (the task logic result is negated).
 */
class QuestInstanceCanSubmitTest {
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());
    private static final UUID BOB = UUID.nameUUIDFromBytes("bob".getBytes());

    @Test
    void nullUuidIsNeverSubmittable() {
        QuestInstance quest = new QuestInstance();
        assertFalse(quest.canSubmit(null));

        quest.setProperty(NativeProps.REPEAT_TIME, 0);
        assertFalse(quest.canSubmit(null));

        quest.setComplete(ALICE, 10L);
        assertFalse(quest.canSubmit(null));
    }

    @Test
    void unfinishedQuestIsSubmittableRegardlessOfTasks() {
        QuestInstance quest = new QuestInstance();
        assertTrue(quest.canSubmit(ALICE));

        ITask first = new StubTask();
        ITask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        assertFalse(quest.isComplete(ALICE));

        assertTrue(quest.canSubmit(ALICE));

        first.setComplete(ALICE);
        assertTrue(quest.canSubmit(ALICE));

        second.setComplete(ALICE);
        assertTrue(quest.canSubmit(ALICE));
    }

    @Test
    void unfinishedQuestIsSubmittableEvenWhenNotRepeatable() {
        QuestInstance quest = repeatableQuest(-1);
        quest.getTasks().add(0, new StubTask());

        assertEquals(-1, quest.getProperty(NativeProps.REPEAT_TIME));
        assertTrue(quest.canSubmit(ALICE));
    }

    @Test
    void completedAndClaimedIsNotSubmittable() {
        QuestInstance quest = repeatableQuest(0);
        quest.getTasks().add(0, new StubTask());
        NBTTagCompound entry = new NBTTagCompound();
        entry.setBoolean("claimed", true);
        entry.setLong("timestamp", 10L);
        quest.setCompletionInfo(ALICE, entry);

        assertTrue(quest.isComplete(ALICE));
        assertTrue(quest.hasClaimed(ALICE));
        assertFalse(quest.canSubmit(ALICE));
    }

    @Test
    void completedUnclaimedButNotRepeatableIsNotSubmittable() {
        QuestInstance quest = repeatableQuest(-1);
        ITask task = new StubTask();
        quest.getTasks().add(0, task);
        quest.setComplete(ALICE, 10L);

        assertTrue(quest.isComplete(ALICE));
        assertFalse(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
        assertFalse(quest.canSubmit(ALICE));

        task.setComplete(ALICE);
        assertFalse(quest.canSubmit(ALICE));

        task.resetUser(ALICE);
        assertFalse(quest.canSubmit(ALICE));
    }

    @Test
    void completedUnclaimedRepeatableWithSatisfiedTasksIsNotSubmittable() {
        QuestInstance quest = repeatableQuest(0);
        ITask first = new StubTask();
        ITask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        quest.setComplete(ALICE, 10L);

        assertEquals(EnumLogic.AND, quest.getProperty(NativeProps.LOGIC_TASK));
        assertFalse(quest.getCompletionInfo(ALICE).getBoolean("claimed"));

        // done = 1 of 2 -> AND not satisfied -> getResult false -> negated true (repeatable reset path)
        first.setComplete(ALICE);
        assertTrue(quest.canSubmit(ALICE));

        second.setComplete(ALICE);
        assertFalse(quest.canSubmit(ALICE));
    }

    @Test
    void completedUnclaimedRepeatableBecomesSubmittableOnceATaskIsReset() {
        QuestInstance quest = repeatableQuest(0);
        ITask first = new StubTask();
        ITask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        first.setComplete(ALICE);
        second.setComplete(ALICE);
        quest.setComplete(ALICE, 10L);

        assertFalse(quest.canSubmit(ALICE));

        second.resetUser(ALICE);

        assertTrue(quest.canSubmit(ALICE));

        second.setComplete(ALICE);
        assertFalse(quest.canSubmit(ALICE));
    }

    @Test
    void completedUnclaimedRepeatableWithoutTasksIsSubmittable() {
        QuestInstance quest = repeatableQuest(0);
        quest.setComplete(ALICE, 10L);

        assertTrue(quest.getTasks().size() <= 0);
        assertTrue(quest.canSubmit(ALICE));
    }

    @Test
    void ignoredTaskCountsTowardsDone() {
        QuestInstance quest = repeatableQuest(0);
        StubTask unfinished = new StubTask();
        StubTask ignored = new StubTask();
        ignored.ignoredFor.add(ALICE);
        quest.getTasks().add(0, unfinished);
        quest.getTasks().add(1, ignored);
        quest.setComplete(ALICE, 10L);

        assertFalse(unfinished.isComplete(ALICE));
        assertTrue(ignored.ignored(ALICE));
        assertEquals(EnumLogic.AND, quest.getProperty(NativeProps.LOGIC_TASK));

        // done = 1 of 2 -> AND not satisfied -> result false -> negated
        assertTrue(quest.canSubmit(ALICE));

        unfinished.setComplete(ALICE);
        assertFalse(quest.canSubmit(ALICE));
    }

    @Test
    void ignoredOnlyCountsForThePlayerItIsIgnoredFor() {
        QuestInstance quest = repeatableQuest(0);
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        second.ignoredFor.add(ALICE);
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        first.setComplete(ALICE);
        first.setComplete(BOB);
        second.setComplete(BOB);
        quest.setComplete(ALICE, 10L);
        quest.setComplete(BOB, 10L);

        // ALICE: done = 2 of 2 -> AND satisfied -> negated. BOB: done = 2 of 2 -> negated.
        assertFalse(quest.canSubmit(ALICE));
        assertFalse(quest.canSubmit(BOB));

        second.resetUser(BOB);
        // BOB: done = 1 of 2 -> AND not satisfied -> negated
        assertTrue(quest.canSubmit(BOB));
        assertFalse(quest.canSubmit(ALICE));
    }

    @Test
    void repeatTimeAboveZeroIsRepeatable() {
        QuestInstance quest = repeatableQuest(600);
        quest.getTasks().add(0, new StubTask());
        quest.setComplete(ALICE, 10L);

        assertTrue(quest.canSubmit(ALICE));
    }

    @Test
    void negatedTaskLogicFollowsConfiguredLogic() {
        QuestInstance quest = repeatableQuest(0);
        StubTask first = new StubTask();
        StubTask second = new StubTask();
        quest.getTasks().add(0, first);
        quest.getTasks().add(1, second);
        quest.setComplete(ALICE, 10L);
        quest.setProperty(NativeProps.LOGIC_TASK, EnumLogic.OR);

        // OR with done = 0 -> false -> negated
        assertTrue(quest.canSubmit(ALICE));

        first.setComplete(ALICE);
        // OR with done = 1 -> true -> negated
        assertFalse(quest.canSubmit(ALICE));
    }

    @Test
    void completionStateIsEvaluatedPerPlayer() {
        QuestInstance quest = repeatableQuest(0);
        ITask task = new StubTask();
        quest.getTasks().add(0, task);
        quest.setComplete(ALICE, 10L);
        task.setComplete(ALICE);

        // ALICE: complete, tasks satisfied -> false. BOB: no entry -> true.
        assertFalse(quest.canSubmit(ALICE));
        assertTrue(quest.canSubmit(BOB));
    }

    private static QuestInstance repeatableQuest(int repeatTime) {
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.REPEAT_TIME, repeatTime);
        return quest;
    }

    private static class StubTask implements ITask {
        final Set<UUID> complete = new HashSet<>();
        final Set<UUID> ignoredFor = new HashSet<>();

        public String getUnlocalisedName() { return "test.can_submit.task"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "can_submit"); }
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
