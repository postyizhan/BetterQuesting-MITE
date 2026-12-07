package com.github.postyizhan.betterquesting.questing.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Entry;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Rejected;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskHunt;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QuestEditTransactionTest {
    private static final UUID A = new UUID(1, 11);
    private static final UUID B = new UUID(2, 22);
    private static final UUID C = new UUID(3, 33);
    private static final UUID UNKNOWN = new UUID(4, 44);
    private static final UUID LINE = new UUID(5, 55);
    private static final UUID OTHER_LINE = new UUID(6, 66);
    private static final UUID PLAYER = new UUID(7, 77);

    private final QuestDatabase quests = new QuestDatabase();
    private final QuestLineDatabase lines = new QuestLineDatabase();
    private final AtomicInteger saves = new AtomicInteger();

    @BeforeEach
    void registerEntryFactories() {
        for (var factory : List.of(FactoryTaskCheckbox.INSTANCE, FactoryTaskHunt.INSTANCE)) {
            if (TaskRegistry.INSTANCE.getFactory(factory.getRegistryName()) == null) TaskRegistry.INSTANCE.register(factory);
        }
        var reward = FactoryRewardXP.INSTANCE;
        if (RewardRegistry.INSTANCE.getFactory(reward.getRegistryName()) == null) RewardRegistry.INSTANCE.register(reward);
    }

    @Test
    void createResolvesForwardPrerequisitesAndAssignsMissingIdsBeforeOneSave() throws Exception {
        QuestLine oldLine = (QuestLine) lines.createNew(LINE);
        var request = new QuestEditPayload(Action.CREATE, List.of(new Entry(B, requirements(A)),
            new Entry(A, properties("name", "First")), new Entry(null, null)), null, false, LINE);

        List<UUID> created = QuestEditTransaction.apply(quests, lines, request, () -> {
            assertEquals(3, quests.size());
            assertEquals(Set.of(A), quests.get(B).getRequirements());
            assertEquals(3, lines.get(LINE).size());
            assertTrue(oldLine.isEmpty());
            saves.incrementAndGet();
        });

        assertEquals(List.of(B, A), created.subList(0, 2));
        assertEquals(3, Set.copyOf(created).size());
        assertEquals(Set.copyOf(created), lines.get(LINE).keySet());
        assertEquals("First", quests.get(A).getProperty(NativeProps.NAME));
        assertEquals(1, saves.get());
    }

    @Test
    void editPreservesServerOwnedTasksRewardsCompletionAndUntouchedQuestIdentity() throws Exception {
        QuestInstance first = (QuestInstance) quests.createNew(A);
        var untouched = quests.createNew(B);
        var task = new TaskCheckbox();
        var reward = new RewardXP();
        first.getTasks().add(0, task);
        first.getRewards().add(0, reward);
        task.setComplete(PLAYER);
        first.setComplete(PLAYER, 400);
        NBTTagCompound config = first.writeToNBT(new NBTTagCompound());
        NbtCompat.getCompoundAt(config.getTagList("tasks"), 0).setInteger("sourceIndex", 0);
        NbtCompat.getCompoundAt(config.getTagList("rewards"), 0).setInteger("sourceIndex", 0);
        config.getCompoundTag("properties").getCompoundTag("betterquesting").setString("name", "Revised");
        NBTTagCompound parent = UuidValueType.QUEST.writeId(B);
        parent.setByte("type", RequirementType.HIDDEN.id());
        config.getTagList("preRequisites").appendTag(parent);

        apply(edit(new Entry(A, config)));

        QuestInstance edited = (QuestInstance) quests.get(A);
        assertSame(untouched, quests.get(B));
        assertSame(task, edited.getTasks().getValue(0));
        assertSame(reward, edited.getRewards().getValue(0));
        assertTrue(task.isComplete(PLAYER));
        assertEquals(400L, edited.getCompletionInfo(PLAYER).getLong("timestamp"));
        assertEquals("New Quest", first.getProperty(NativeProps.NAME));
        assertEquals("Revised", edited.getProperty(NativeProps.NAME));
        assertEquals(RequirementType.HIDDEN, edited.getRequirementType(B));
        assertEquals(1, saves.get());
    }

    @Test
    void unknownTargetRejectsTheEntireEditAndDeleteBatch() {
        var first = quests.createNew(A);
        lines.createNew(LINE).createNew(A);
        assertRejected(Reason.UNKNOWN_QUEST, edit(new Entry(A, properties("name", "Revised")),
            new Entry(UNKNOWN, properties("name", "Missing"))));
        assertRejected(Reason.UNKNOWN_QUEST, ids(Action.DELETE, null, A, UNKNOWN));
        assertEquals("New Quest", first.getProperty(NativeProps.NAME));
        assertSame(first, quests.get(A));
        assertTrue(lines.get(LINE).containsKey(A));
        assertFalse(quests.isQuestRetired(A));
    }

    @Test
    void rejectsMissingPrerequisiteAfterStagingOtherCreates() {
        assertRejected(Reason.UNKNOWN_QUEST, new QuestEditPayload(Action.CREATE,
            List.of(new Entry(A, null), new Entry(B, requirements(UNKNOWN))), null, false));
        assertTrue(quests.isEmpty());
    }

    @Test
    void rejectsCycleThroughUneditedQuestsAndDiscardsTheWholeBatch() {
        var first = quests.createNew(A);
        quests.createNew(B).setRequirements(List.of(C));
        quests.createNew(C).setRequirements(List.of(A));
        var other = quests.createNew(UNKNOWN);
        assertRejected(Reason.CYCLIC_REQUIREMENTS, edit(new Entry(UNKNOWN, properties("name", "Also edited")),
            new Entry(A, requirements(B))));
        assertSame(first, quests.get(A));
        assertSame(other, quests.get(UNKNOWN));
        assertTrue(first.getRequirements().isEmpty());
    }

    @Test
    void rejectsSelfCycleOnCreate() {
        assertRejected(Reason.CYCLIC_REQUIREMENTS, new QuestEditPayload(Action.CREATE,
            List.of(new Entry(A, requirements(A))), null, false));
        assertTrue(quests.isEmpty());
    }

    @Test
    void rejectsPrerequisitesThatDoNotShareAQuestLine() throws Exception {
        quests.createNew(A);
        quests.createNew(B);
        quests.createNew(C);
        lines.createNew(LINE).createNew(A);
        lines.createNew(OTHER_LINE).createNew(B);
        assertRejected(Reason.CROSS_LINE, edit(new Entry(A, requirements(B))));
        assertRejected(Reason.CROSS_LINE, edit(new Entry(A, requirements(C))));

        lines.get(LINE).createNew(B);
        apply(edit(new Entry(A, requirements(B))));
        assertEquals(Set.of(B), quests.get(A).getRequirements());
    }

    @Test
    void rejectsOutOfBoundsAndUntrustedConfigFieldsBeforeSaving() {
        var first = quests.createNew(A);
        NBTTagCompound namespaced = properties("name", "x".repeat(129));
        assertRejected(Reason.INVALID_FIELD, edit(new Entry(A, namespaced)));
        var data = nameSpace(namespaced);
        data.setString("name", "Valid");
        data.setString("visibility", "NOT_A_VISIBILITY");
        assertRejected(Reason.INVALID_FIELD, edit(new Entry(A, namespaced)));
        data.removeTag("visibility");
        data.setInteger("repeatTime", -2);
        assertRejected(Reason.INVALID_FIELD, edit(new Entry(A, namespaced)));
        data.setInteger("repeatTime", -1);
        data.setInteger("notification_effect", 7);
        assertRejected(Reason.INVALID_FIELD, edit(new Entry(A, namespaced)));
        data.removeTag("notification_effect");
        data.setFloat("notification_title_scale", Float.POSITIVE_INFINITY);
        assertRejected(Reason.INVALID_FIELD, edit(new Entry(A, namespaced)));
        assertRejected(Reason.INVALID_FIELD, edit(new Entry(A, requirementsWithStringElement())));
        var progress = new NBTTagCompound();
        progress.setTag("completed", new NBTTagList());
        assertRejected(Reason.INVALID_FIELD, edit(new Entry(A, progress)));
        assertSame(first, quests.get(A));
        assertEquals("New Quest", first.getProperty(NativeProps.NAME));
    }

    @Test
    void sortsExactlyTheKnownMembersOfOneLineKeepingLayout() throws Exception {
        quests.createNew(A);
        quests.createNew(B);
        quests.createNew(C);
        var line = lines.createNew(LINE);
        line.createNew(A).setPosition(-90, 48);
        line.createNew(B);
        lines.createNew(OTHER_LINE).createNew(C);

        assertRejected(Reason.UNKNOWN_QUEST, ids(Action.SORT, LINE, A, UNKNOWN));
        assertRejected(Reason.UNKNOWN_LINE, ids(Action.SORT, UNKNOWN, A, B));
        assertRejected(Reason.CROSS_LINE, ids(Action.SORT, LINE, A, C));
        assertRejected(Reason.DUPLICATE_QUEST, ids(Action.SORT, LINE, A, A));
        assertRejected(Reason.INCOMPLETE_ORDER, ids(Action.SORT, LINE, A));
        apply(ids(Action.SORT, LINE, B, A));

        assertEquals(List.of(B, A), lines.get(LINE).orderedEntries().map(Map.Entry::getKey).toList());
        assertEquals(-90, lines.get(LINE).get(A).getPosX());
        assertEquals(48, lines.get(LINE).get(A).getPosY());
        assertEquals(Set.of(C), lines.get(OTHER_LINE).keySet());
        assertEquals(1, saves.get());
    }

    @Test
    void deleteRemovesLineEntriesAndPrerequisitesAndNotifiesDirtyPlayersAfterSave() throws Exception {
        QuestInstance first = (QuestInstance) quests.createNew(A);
        first.setComplete(PLAYER, 100);
        var second = quests.createNew(B);
        second.setRequirements(List.of(A));
        second.setRequirementType(A, RequirementType.HIDDEN);
        lines.createNew(LINE).createNew(A);
        lines.createNew(OTHER_LINE).createNew(A);
        List<UUID> dirty = new ArrayList<>();
        quests.setDirtyPlayerSink(dirty::add);

        QuestEditTransaction.apply(quests, lines, ids(Action.DELETE, null, A), () -> {
            assertNull(quests.get(A));
            assertTrue(quests.get(B).getRequirements().isEmpty());
            assertFalse(lines.get(LINE).containsKey(A));
            assertFalse(lines.get(OTHER_LINE).containsKey(A));
            assertTrue(dirty.isEmpty());
            saves.incrementAndGet();
        });

        assertEquals(RequirementType.NORMAL, quests.get(B).getRequirementType(A));
        assertTrue(quests.isQuestRetired(A));
        assertEquals(List.of(PLAYER), dirty);
        assertEquals(1, saves.get());
    }

    @Test
    void failedSaveRestoresBothDatabasesAndKeepsDirtyPlayersUnchanged() {
        QuestInstance first = (QuestInstance) quests.createNew(A);
        first.setComplete(PLAYER, 90);
        var child = quests.createNew(B);
        child.setRequirements(List.of(A));
        var line = lines.createNew(LINE);
        line.createNew(A);
        List<UUID> dirty = new ArrayList<>();
        quests.setDirtyPlayerSink(dirty::add);

        IOException failure = assertThrows(IOException.class, () -> QuestEditTransaction.apply(
            quests, lines, ids(Action.DELETE, null, A), () -> {
                assertTrue(quests.isQuestRetired(A));
                assertNull(quests.get(A));
                assertTrue(quests.get(B).getRequirements().isEmpty());
                assertTrue(lines.get(LINE).isEmpty());
                saves.incrementAndGet();
                throw new IOException("disk failure");
            }));

        assertEquals("disk failure", failure.getMessage());
        assertSame(first, quests.get(A));
        assertSame(child, quests.get(B));
        assertSame(line, lines.get(LINE));
        assertEquals(Set.of(A), quests.get(B).getRequirements());
        assertTrue(line.containsKey(A));
        assertFalse(quests.isQuestRetired(A));
        assertTrue(dirty.isEmpty());
        assertEquals(1, saves.get());
    }

    @Test
    void failedSaveRestoresOriginalTablesRetainedFieldsAndProgress() {
        var quest = quests.createNew(A);
        var task = new TaskHunt();
        task.required = 5;
        assertTrue(task.applyKill(PLAYER, "Zombie", true, "", new NBTTagCompound()));
        var reward = new RewardXP();
        reward.amount = 3;
        quest.getTasks().add(9, task);
        quest.getRewards().add(7, reward);
        List<UUID> dirty = new ArrayList<>();
        quests.setDirtyPlayerSink(dirty::add);
        var changedTask = new TaskHunt();
        changedTask.required = 8;
        var changedReward = new RewardXP();
        changedReward.amount = 11;
        var request = QuestEditPayload.editEntries(A, "New name", null,
            List.of(QuestEditEntry.task(new TaskCheckbox(), -1), QuestEditEntry.task(changedTask, 9)),
            List.of(QuestEditEntry.reward(changedReward, 7)));

        assertThrows(IOException.class, () -> QuestEditTransaction.apply(quests, lines, request, () -> {
            assertSame(task, quests.get(A).getTasks().getValue(1));
            assertSame(reward, quests.get(A).getRewards().getValue(0));
            assertEquals(8, task.required);
            assertEquals(11, reward.amount);
            assertTrue(dirty.isEmpty());
            throw new IOException("disk failure");
        }));

        assertSame(quest, quests.get(A));
        assertEquals("New Quest", quest.getProperty(NativeProps.NAME));
        assertSame(task, quest.getTasks().getValue(9));
        assertEquals(1, quest.getTasks().size());
        assertSame(reward, quest.getRewards().getValue(7));
        assertEquals(5, task.required);
        assertEquals(3, reward.amount);
        assertEquals(1, task.getUsersProgress(PLAYER));
        assertTrue(dirty.isEmpty());
    }

    @Test
    void laterDefinitionReaderFailureRestoresAllAttemptedRetainedUpdates() {
        var quest = quests.createNew(A);
        var task = new TaskHunt();
        task.required = 5;
        assertTrue(task.applyKill(PLAYER, "Zombie", true, "", new NBTTagCompound()));
        var failingTask = new TaskHunt() {
            @Override
            public void readFromNBT(NBTTagCompound definition) {
                super.readFromNBT(definition);
                if (required == 8) throw new IllegalArgumentException("invalid target");
            }
        };
        failingTask.required = 6;
        quest.getTasks().add(2, task);
        quest.getTasks().add(4, failingTask);
        var changed = new TaskHunt();
        changed.required = 8;

        assertRejected(Reason.INVALID_FIELD, QuestEditPayload.editEntries(A, null, null,
            List.of(QuestEditEntry.task(changed, 2), QuestEditEntry.task(changed, 4)), null));

        assertSame(quest, quests.get(A));
        assertSame(task, quest.getTasks().getValue(2));
        assertSame(failingTask, quest.getTasks().getValue(4));
        assertEquals(5, task.required);
        assertEquals(6, failingTask.required);
        assertEquals(1, task.getUsersProgress(PLAYER));
    }

    @Test
    void invalidPrerequisiteInALaterQuestDiscardsStagedEntryChanges() {
        var original = quests.createNew(A);
        var task = new TaskHunt();
        task.required = 5;
        original.getTasks().add(2, task);
        var later = quests.createNew(B);
        var changed = new TaskHunt();
        changed.required = 8;
        var patch = QuestEditPayload.editEntries(A, "Edited", null,
            List.of(QuestEditEntry.task(changed, 2)), null).entries().get(0);

        assertRejected(Reason.UNKNOWN_QUEST, edit(patch, new Entry(B, requirements(UNKNOWN))));

        assertSame(original, quests.get(A));
        assertSame(task, quests.get(A).getTasks().getValue(2));
        assertEquals(5, task.required);
        assertEquals("New Quest", original.getProperty(NativeProps.NAME));
        assertSame(later, quests.get(B));
        assertTrue(later.getRequirements().isEmpty());
    }

    @Test
    void rejectsLegacyCompletionActionWithoutChangingPlayerState() {
        QuestInstance first = (QuestInstance) quests.createNew(A);
        first.setComplete(PLAYER, 15);
        assertRejected(Reason.UNSUPPORTED_ACTION, ids(Action.COMPLETE, null, A));
        assertTrue(first.isComplete(PLAYER));
        assertEquals(15, first.getCompletionInfo(PLAYER).getLong("timestamp"));
    }

    private void assertRejected(Reason reason, QuestEditPayload request) {
        assertEquals(reason, assertThrows(Rejected.class, () -> apply(request)).reason());
        assertEquals(0, saves.get());
    }

    private void apply(QuestEditPayload request) throws IOException, Rejected {
        QuestEditTransaction.apply(quests, lines, request, saves::incrementAndGet);
    }

    private static QuestEditPayload edit(Entry... entries) {
        return new QuestEditPayload(Action.EDIT, List.of(entries), null, false);
    }

    private static QuestEditPayload ids(Action action, UUID line, UUID... ids) {
        return new QuestEditPayload(action, null, List.of(ids), false, line);
    }

    private static NBTTagCompound properties(String field, String value) {
        NBTTagCompound config = new NBTTagCompound();
        NBTTagCompound properties = new NBTTagCompound();
        NBTTagCompound namespace = new NBTTagCompound();
        namespace.setString(field, value);
        properties.setTag("betterquesting", namespace);
        config.setTag("properties", properties);
        return config;
    }

    private static NBTTagCompound nameSpace(NBTTagCompound config) {
        return config.getCompoundTag("properties").getCompoundTag("betterquesting");
    }

    private static NBTTagCompound requirements(UUID... parents) {
        NBTTagCompound config = new NBTTagCompound();
        config.setTag("preRequisites", UuidValueType.QUEST.writeIds(List.of(parents)));
        return config;
    }

    private static NBTTagCompound requirementsWithStringElement() {
        var config = new NBTTagCompound();
        var list = new NBTTagList();
        list.appendTag(new NBTTagString("", "not a UUID tag"));
        config.setTag("preRequisites", list);
        return config;
    }
}
