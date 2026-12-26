package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.HeldItem;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestItemFlowBridgeTest {
    private static final UUID PLAYER = new UUID(0, 1);
    private static final UUID TEAMMATE = new UUID(0, 2);
    private static final UUID QUEST = new UUID(0, 10);
    private static final UUID PREREQUISITE = new UUID(0, 11);
    private static final Actor SURVIVOR = new Actor(PLAYER, true, false, false);
    private static final HeldItem PLANKS = new HeldItem("tile.wood", 2, false, null, "minecraft:planks"::equals);
    private static final HeldItem STICK = new HeldItem("item.stick", 0, false, null, "minecraft:stick"::equals);
    @TempDir
    Path directory;
    private final QuestDatabase quests = new QuestDatabase();
    private final PartyManager parties = new PartyManager();
    private final List<QuestEventBridge.Changes> sent = new ArrayList<>();
    private DirectoryWorldStorage storage;
    private QuestProgressLifecycle progress;
    private QuestInstance quest;
    private QuestEventBridge events;

    @BeforeEach
    void start() throws IOException {
        storage = new DirectoryWorldStorage(directory);
        progress = new QuestProgressLifecycle(storage, quests);
        progress.onServerStarted();
        quest = (QuestInstance) quests.createNew(QUEST);
        events = new QuestEventBridge(quests, parties, progress, sent::add, () -> 42);
    }

    @Test
    void retrievalChargesTheStackOnceAndChecksEachRecipientsPrerequisite() {
        TaskRetrieval task = retrieval(new TaskRetrieval(), 3);
        var prerequisite = lockQuestAndMakeParty();
        prerequisite.setComplete(PLAYER, 40);
        var debit = new AtomicInteger();
        var ref = events.findTask(QUEST, 0);

        assertEquals(2, events.onSubmit(PLAYER, 1, ref, STICK, 2, debit::addAndGet));
        assertEquals(2, debit.get());
        assertEquals(0, task.getUsersProgress(TEAMMATE)[0]);

        prerequisite.setComplete(TEAMMATE, 41);
        assertEquals(1, events.onSubmit(PLAYER, 1, ref, STICK, 5, debit::addAndGet));
        assertEquals(3, debit.get());
        assertEquals(3, task.getUsersProgress(PLAYER)[0]);
        assertEquals(1, task.getUsersProgress(TEAMMATE)[0]);
        assertTrue(quest.isComplete(PLAYER));
        assertFalse(quest.isComplete(TEAMMATE));
        assertEquals(Set.of(PLAYER, TEAMMATE), sent.get(1).players().keySet());
    }

    @Test
    void lockedOwnersWrongItemsAndNonConsumingTasksDoNotDebitTheStation() {
        TaskRetrieval task = retrieval(new TaskRetrieval(), 3);
        var prerequisite = lockQuestAndMakeParty();
        prerequisite.setComplete(TEAMMATE, 40);
        var debit = new AtomicInteger();
        var ref = events.findTask(QUEST, 0);
        assertEquals(0, events.onSubmit(PLAYER, 1, ref, STICK, 2, debit::addAndGet));

        prerequisite.setComplete(PLAYER, 41);
        assertEquals(0, events.onSubmit(PLAYER, 1, ref, PLANKS, 2, debit::addAndGet));
        task.consume = false;
        assertEquals(0, events.onSubmit(PLAYER, 1, ref, STICK, 2, debit::addAndGet));
        assertEquals(0, debit.get());
        assertEquals(0, task.getUsersProgress(PLAYER)[0]);
        assertEquals(0, task.getUsersProgress(TEAMMATE)[0]);
        assertTrue(sent.isEmpty());
    }

    @Test
    void optionalSkipPersistsWithoutAQuestCompletionAndBlocksFurtherSubmission() throws IOException {
        TaskOptionalRetrieval task = retrieval(new TaskOptionalRetrieval(), 3);
        quest.getTasks().add(1, new TaskCheckbox());
        var debit = new AtomicInteger();
        var ref = events.findTask(QUEST, 0);
        assertEquals(1, events.onSubmit(PLAYER, 1, ref, STICK, 1, debit::addAndGet));
        assertTrue(events.skipOptional(SURVIVOR, 1, QUEST, 0));
        assertTrue(task.isSkipped(PLAYER));
        assertFalse(task.isComplete(PLAYER));
        assertFalse(quest.isComplete(PLAYER));
        assertEquals(Set.of(PLAYER), progress.dirtyPlayersSnapshot());
        progress.onWorldSave();

        QuestDatabase reloadedQuests = new QuestDatabase();
        var reloaded = reloadedQuests.createNew(QUEST);
        var restoredTask = new TaskOptionalRetrieval();
        restoredTask.requiredItems.add(spec("minecraft:stick", 0, 3));
        restoredTask.consume = true;
        reloaded.getTasks().add(0, restoredTask);
        reloaded.getTasks().add(1, new TaskCheckbox());
        new QuestProgressLifecycle(storage, reloadedQuests).onServerStarted();
        assertTrue(restoredTask.isSkipped(PLAYER));
        assertEquals(1, restoredTask.getUsersProgress(PLAYER)[0]);
        assertFalse(restoredTask.isSkipped(TEAMMATE));
        assertEquals(0, restoredTask.submitItem(PLAYER, STICK.matchesId(), 0, false, null, 2));

        reloaded.resetUser(PLAYER, true);
        assertFalse(restoredTask.isSkipped(PLAYER));
        assertEquals(2, restoredTask.submitItem(PLAYER, STICK.matchesId(), 0, false, null, 2));
    }

    @Test
    void optionalSkipIsPersonalAndRejectsDuplicatesLockedTargetsAndRequiredTasks() {
        TaskOptionalRetrieval task = retrieval(new TaskOptionalRetrieval(), 3);
        quest.getTasks().add(1, new TaskRetrieval());
        var prerequisite = lockQuestAndMakeParty();
        assertFalse(events.skipOptional(SURVIVOR, 1, QUEST, 0));
        prerequisite.setComplete(PLAYER, 41);
        assertFalse(events.skipOptional(SURVIVOR, 1, QUEST, 1));
        assertTrue(events.skipOptional(SURVIVOR, 1, QUEST, 0));
        assertFalse(events.skipOptional(SURVIVOR, 1, QUEST, 0));
        assertTrue(task.isSkipped(PLAYER));
        assertFalse(task.isSkipped(TEAMMATE));
        assertEquals(1, sent.size());
    }

    @Test
    void craftingCreditsActualResultCountAndRestoresPartialProgress() throws IOException {
        TaskCrafting task = crafting(quests, 0, 6);
        events.onCrafted(SURVIVOR, 1, PLANKS, 4);
        assertEquals(4, task.getUsersProgress(PLAYER)[0]);
        assertFalse(task.isComplete(PLAYER));
        progress.onWorldSave();

        QuestDatabase restoredQuests = new QuestDatabase();
        restoredQuests.createNew(QUEST);
        TaskCrafting restored = crafting(restoredQuests, 0, 6);
        new QuestProgressLifecycle(storage, restoredQuests).onServerStarted();
        assertEquals(4, restored.getUsersProgress(PLAYER)[0]);

        events.onCrafted(SURVIVOR, 1, PLANKS, 4);
        assertEquals(6, task.getUsersProgress(PLAYER)[0]);
        assertTrue(quest.isComplete(PLAYER));
    }

    @Test
    void craftDisabledWrongSubtypeAndPreviewDoNotCountButCreativeDoes() {
        TaskCrafting task = crafting(quests, 0, 6);
        task.allowCraft = false;
        events.onCrafted(SURVIVOR, 1, PLANKS, 4);
        task.allowCraft = true;
        events.onCrafted(SURVIVOR, 1, new HeldItem(PLANKS.id(), 1, false, null, PLANKS.matchesId()), 4);
        events.onCrafted(SURVIVOR, 1, PLANKS, 0);
        assertEquals(0, task.getUsersProgress(PLAYER)[0]);
        assertTrue(progress.dirtyPlayersSnapshot().isEmpty());
        assertTrue(sent.isEmpty());

        events.onCrafted(new Actor(PLAYER, true, true, false), 1, PLANKS, 4);
        assertEquals(4, task.getUsersProgress(PLAYER)[0]);
        assertEquals(Set.of(PLAYER), progress.dirtyPlayersSnapshot());
        assertEquals(1, sent.size());
    }

    @Test
    void craftingUsesTheSharedTickBudgetAndDrainsOverflowWithNoExtraCredit() {
        TaskCrafting task = crafting(quests, 0, QuestEventBridge.TASKS_PER_PLAYER_TICK + 2);
        assertTrue(events.reserve(1, PLAYER)); // A poll or submission used a slot first.
        for (int i = 0; i <= QuestEventBridge.TASKS_PER_PLAYER_TICK; i++) events.onCrafted(SURVIVOR, 1, PLANKS, 1);
        events.drainPending(1);
        assertEquals(QuestEventBridge.TASKS_PER_PLAYER_TICK - 1, task.getUsersProgress(PLAYER)[0]);
        events.drainPending(2);
        events.drainPending(3);
        assertEquals(QuestEventBridge.TASKS_PER_PLAYER_TICK + 1, task.getUsersProgress(PLAYER)[0]);
    }

    private <T extends TaskRetrieval> T retrieval(T task, int amount) {
        task.requiredItems.add(spec("minecraft:stick", 0, amount));
        task.consume = true;
        quest.getTasks().add(0, task);
        return task;
    }

    private static TaskCrafting crafting(QuestDatabase definitions, int index, int amount) {
        TaskCrafting task = new TaskCrafting();
        task.requiredItems.add(spec("minecraft:planks", 2, amount));
        definitions.get(QUEST).getTasks().add(index, task);
        return task;
    }

    private static ItemTypeSpec spec(String id, int subtype, int amount) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = id;
        spec.meta = subtype;
        spec.amount = amount;
        return spec;
    }

    private QuestInstance lockQuestAndMakeParty() {
        var party = parties.createNew(1);
        party.setStatus(PLAYER, EnumPartyStatus.OWNER);
        party.setStatus(TEAMMATE, EnumPartyStatus.MEMBER);
        var prerequisite = (QuestInstance) quests.createNew(PREREQUISITE);
        quest.setRequirements(List.of(PREREQUISITE));
        return prerequisite;
    }
}
