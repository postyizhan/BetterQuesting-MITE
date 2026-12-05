package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.ExperienceAccess;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.PlayerView;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.ScoreReading;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.XpReading;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestTickDriver;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.tasks.ScoreOperation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import com.github.postyizhan.betterquesting.standard.tasks.XpCurve;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ScoreObjectiveCriteria;
import net.minecraft.Scoreboard;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestPollingBridgeTest {
    private static final UUID PLAYER = new UUID(0, 1);
    private static final UUID TEAMMATE = new UUID(0, 2);
    private static final UUID QUEST = new UUID(0, 10);
    private static final UUID PREREQUISITE = new UUID(0, 11);
    private static final Actor SURVIVOR = new Actor(PLAYER, true, false, false);
    private final QuestDatabase quests = new QuestDatabase();
    private final PartyManager parties = new PartyManager();
    private final QuestInstance quest = (QuestInstance) quests.createNew(QUEST);
    private final Scoreboard board = new Scoreboard();
    private final QuestEventBridge events = new QuestEventBridge(quests, parties, ignored -> {}, ignored -> {}, () -> 42);
    private final QuestPollingBridge polling = new QuestPollingBridge(events);
    private Object connection = new Object();
    private int dimension;
    private double x;
    private int nearby;
    private int points;
    private boolean locationFilter = true;
    private Map<String, ScoreReading> loginScores = Map.of();

    @Test
    void locationAtRadiusBoundaryCompletesAndUnlocksQuest() {
        TaskLocation location = add(0, new TaskLocation());
        location.range = 5;
        x = 5;
        QuestInstance next = (QuestInstance) quests.createNew(PREREQUISITE);
        next.setRequirements(List.of(QUEST));

        poll(19);
        assertFalse(quests.isUnlockedFor(next, PLAYER));
        poll(20);
        assertTrue(location.isComplete(PLAYER));
        assertTrue(quests.isUnlockedFor(next, PLAYER));
    }

    @Test
    void locationOutsideRadiusInOtherDimensionOrFailingTheWorldFilterDoesNotAdvance() {
        TaskLocation location = add(0, new TaskLocation());
        location.range = 5;
        x = 5.01;
        poll(20);
        assertFalse(location.isComplete(PLAYER));
        x = 5;
        dimension = -1;
        poll(40);
        assertFalse(location.isComplete(PLAYER));
        dimension = 0;
        locationFilter = false;
        poll(60);
        assertFalse(location.isComplete(PLAYER));
    }

    @Test
    void locationWithAnUnresolvedStructurePredicateIsNotCompleted() {
        TaskLocation location = add(0, new TaskLocation());
        location.structure = "Village";
        poll(20);
        assertFalse(location.isComplete(PLAYER));
    }

    @Test
    void meetingCompletesAtTheConfiguredCount() {
        TaskMeeting meeting = add(0, new TaskMeeting());
        meeting.amount = 2;
        nearby = 2;
        poll(20);
        assertTrue(meeting.isComplete(PLAYER));
        assertTrue(quest.isComplete(PLAYER));
    }

    @Test
    void recurringSightOfOneEntityDoesNotAccumulateTowardTwo() {
        TaskMeeting meeting = add(0, new TaskMeeting());
        meeting.amount = 2;
        nearby = 1;
        poll(20);
        poll(40);
        assertFalse(meeting.isComplete(PLAYER));
        assertFalse(quest.isComplete(PLAYER));
    }

    @Test
    void xpIgnoresAbsoluteLevelOnLoginAndAfterReconnect() {
        TaskXP xp = experience(0, 3, true, false);
        points = 80;
        login();
        poll(20);
        assertEquals(0L, xp.getUsersProgress(PLAYER));

        points = 90;
        poll(40);
        assertEquals(XpCurve.levelXp(1), xp.getUsersProgress(PLAYER));

        polling.disconnected(connection);
        connection = new Object();
        login();
        poll(60);
        assertEquals(XpCurve.levelXp(1), xp.getUsersProgress(PLAYER));
        assertFalse(xp.isComplete(PLAYER));
        points = 110;
        poll(80);
        assertEquals(XpCurve.levelXp(3), xp.getUsersProgress(PLAYER));
        assertTrue(quest.isComplete(PLAYER));
    }

    @Test
    void rawXpCreditsOnlyPositiveChangesAndSurvivesReload(@TempDir Path temp) throws IOException {
        var storage = new DirectoryWorldStorage(temp);
        var progress = new QuestProgressLifecycle(storage, quests);
        progress.onServerStarted();
        var serverEvents = new QuestEventBridge(quests, parties, progress, ignored -> {}, () -> 42);
        var serverPolling = new QuestPollingBridge(serverEvents);
        TaskXP xp = experience(0, 10, false, false);
        points = 91;
        serverPolling.poll(20, QuestTickDriver.pollTasks(quests), view());
        points = 86;
        serverPolling.poll(40, QuestTickDriver.pollTasks(quests), view());
        assertEquals(0L, xp.getUsersProgress(PLAYER));
        points = 92;
        serverPolling.poll(60, QuestTickDriver.pollTasks(quests), view());
        assertEquals(6L, xp.getUsersProgress(PLAYER));
        assertFalse(xp.isComplete(PLAYER));
        assertEquals(java.util.Set.of(PLAYER), progress.dirtyPlayersSnapshot());
        progress.onWorldSave();

        QuestDatabase restoredQuests = new QuestDatabase();
        TaskXP restored = new TaskXP();
        restored.levels = false;
        restored.amount = 10;
        restoredQuests.createNew(QUEST).getTasks().add(0, restored);
        new QuestProgressLifecycle(storage, restoredQuests).onServerStarted();
        assertEquals(6L, restored.getUsersProgress(PLAYER));
    }

    @Test
    void consumingLevelAndPointTasksSpendEachNewPointAtMostOnce() {
        TaskXP level = experience(0, 1, true, true);
        TaskXP raw = experience(1, 3, false, true);
        points = 27;
        login();

        points = 30;
        poll(20);
        assertTrue(level.isComplete(PLAYER));
        assertEquals(2L, raw.getUsersProgress(PLAYER));
        assertEquals(27, points);
        poll(40);
        assertEquals(2L, raw.getUsersProgress(PLAYER));
        points++;
        poll(60);
        assertTrue(raw.isComplete(PLAYER));
        assertEquals(27, points);
    }

    @Test
    void zeroCostXpTaskCompletesOnAGainWithoutSpendingIt() {
        TaskXP task = experience(0, 0, false, true);
        points = 27;
        login();
        poll(20);
        assertFalse(task.isComplete(PLAYER));
        points++;
        poll(40);
        assertTrue(task.isComplete(PLAYER));
        assertEquals(28, points);
    }

    @Test
    void scoreboardRequiresAValueChangeEvenIfTheLoginReadingPasses() {
        TaskScoreboard task = add(0, new TaskScoreboard());
        task.target = 5;
        var score = board.func_96535_a(task.scoreName, ScoreObjectiveCriteria.field_96641_b);
        var entry = board.func_96529_a("Player", score);
        entry.func_96647_c(5);
        loginScores = Map.of(task.scoreName, readScore(task.scoreName));
        login();
        poll(20);
        assertFalse(task.isComplete(PLAYER));
        polling.disconnected(connection);
        connection = new Object();
        login();
        poll(40);
        assertFalse(task.isComplete(PLAYER));
        entry.func_96647_c(6);
        poll(60);
        assertTrue(task.isComplete(PLAYER));
    }

    @Test
    void missingNativeScoreIsReadOnlyAndAChangedScoreUsesTheConfiguredComparison() {
        TaskScoreboard task = add(0, new TaskScoreboard());
        task.target = 3;
        task.operation = ScoreOperation.LESS_OR_EQUAL;
        poll(20);
        assertFalse(task.isComplete(PLAYER));
        var score = board.func_96535_a(task.scoreName, ScoreObjectiveCriteria.field_96641_b);
        poll(40);
        assertTrue(board.func_96510_d("Player").isEmpty());
        assertFalse(task.isComplete(PLAYER));
        var entry = board.func_96529_a("Player", score);
        entry.func_96647_c(4);
        poll(60);
        assertFalse(task.isComplete(PLAYER));
        entry.func_96647_c(3);
        poll(80);
        assertTrue(task.isComplete(PLAYER));
    }

    @Test
    void qualifyingPartySnapshotChecksEachRecipientsPrerequisite() {
        TaskMeeting meeting = add(0, new TaskMeeting());
        var party = parties.createNew(1);
        party.setStatus(PLAYER, EnumPartyStatus.OWNER);
        party.setStatus(TEAMMATE, EnumPartyStatus.MEMBER);
        var prerequisite = quests.createNew(PREREQUISITE);
        prerequisite.getTasks().add(0, new TaskCheckbox());
        quest.setRequirements(List.of(PREREQUISITE));
        prerequisite.setComplete(PLAYER, 42);
        nearby = 1;
        poll(20);
        assertTrue(meeting.isComplete(PLAYER));
        assertFalse(meeting.isComplete(TEAMMATE));

        prerequisite.setComplete(TEAMMATE, 42);
        poll(40);
        assertTrue(meeting.isComplete(TEAMMATE));
    }

    @Test
    void pollingRotatesAtThePerPlayerTaskLimit() {
        int limit = QuestEventBridge.TASKS_PER_PLAYER_TICK;
        for (int i = 0; i <= limit; i++) add(i, new TaskLocation());
        poll(20);
        poll(20);
        assertTrue(quest.getTasks().getValue(limit - 1).isComplete(PLAYER));
        assertFalse(quest.getTasks().getValue(limit).isComplete(PLAYER));
        poll(40);
        assertTrue(quest.isComplete(PLAYER));
    }

    private TaskXP experience(int index, int amount, boolean levels, boolean consume) {
        TaskXP task = add(index, new TaskXP());
        task.amount = amount;
        task.levels = levels;
        task.consume = consume;
        return task;
    }

    private <T extends ITask> T add(int index, T task) {
        quest.getTasks().add(index, task);
        return task;
    }

    private void login() {
        polling.connected(connection, currentXp(), loginScores);
    }

    private void poll(int tick) {
        polling.poll(tick, QuestTickDriver.pollTasks(quests), view());
    }

    private PlayerView view() {
        var xp = new ExperienceAccess(this::currentXp, value -> value / 10, level -> level * 10, cost -> points -= cost);
        return new PlayerView(SURVIVOR, connection, dimension, x, 0, 0, xp, () -> loginScores,
            this::readScore, ignored -> locationFilter, ignored -> nearby);
    }

    private XpReading currentXp() {
        return new XpReading(points, points / 10);
    }

    private ScoreReading readScore(String name) {
        return MiteQuestEvents.scoreReading(board, board.func_96510_d("Player"), name);
    }
}
