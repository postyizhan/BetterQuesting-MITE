package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link QuestInstance#applyPlayerTick}: one player snapshot handed to the poll-driven task
 * types (location, XP, scoreboard) through their existing {@code apply*} entry points, with every
 * other task type left untouched.
 */
class QuestInstanceTickTest {
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());
    private static final UUID BOB = UUID.nameUUIDFromBytes("bob".getBytes());

    /** Snapshot helper: position, XP and an empty scoreboard. */
    private static boolean tick(QuestInstance quest, UUID player, int dim, double x, double y, double z, long xp) {
        return quest.applyPlayerTick(player, dim, x, y, z, xp, Collections.emptyMap());
    }

    private static TaskLocation addLocation(QuestInstance quest, int id, int range) {
        TaskLocation task = new TaskLocation();
        task.x = 0;
        task.y = 0;
        task.z = 0;
        task.dim = 0;
        task.range = range;
        quest.getTasks().add(id, task);
        return task;
    }

    private static TaskXP addXp(QuestInstance quest, int id, int amount) {
        TaskXP task = new TaskXP();
        task.levels = false;
        task.amount = amount;
        task.consume = true;
        quest.getTasks().add(id, task);
        return task;
    }

    private static TaskScoreboard addScoreboard(QuestInstance quest, int id, String scoreName, int target) {
        TaskScoreboard task = new TaskScoreboard();
        task.scoreName = scoreName;
        task.target = target;
        quest.getTasks().add(id, task);
        return task;
    }

    @Nested
    class Location {
        @Test
        void snapshotInsideRangeCompletesTheTask() {
            QuestInstance quest = new QuestInstance();
            TaskLocation task = addLocation(quest, 0, 5);

            assertTrue(tick(quest, ALICE, 0, 0, 0, 3, 0L));
            assertTrue(task.isComplete(ALICE));
        }

        @Test
        void completedTaskIsNotReportedAgain() {
            QuestInstance quest = new QuestInstance();
            addLocation(quest, 0, 5);
            assertTrue(tick(quest, ALICE, 0, 0, 0, 3, 0L));

            assertFalse(tick(quest, ALICE, 0, 0, 0, 3, 0L));
        }

        @Test
        void playersAreIndependent() {
            QuestInstance quest = new QuestInstance();
            TaskLocation task = addLocation(quest, 0, 5);

            assertTrue(tick(quest, ALICE, 0, 0, 0, 3, 0L));
            assertTrue(task.isComplete(ALICE));
            assertFalse(task.isComplete(BOB));

            assertTrue(tick(quest, BOB, 0, 0, 0, 3, 0L));
            assertTrue(task.isComplete(BOB));
        }

        @Test
        void otherDimensionIsNotDispatchedAsAMatch() {
            QuestInstance quest = new QuestInstance();
            TaskLocation task = addLocation(quest, 0, 5);

            assertFalse(tick(quest, ALICE, -1, 0, 0, 3, 0L));
            assertFalse(task.isComplete(ALICE));
        }
    }

    @Nested
    class Xp {
        @Test
        void partialXpIsStoredAsProgress() {
            QuestInstance quest = new QuestInstance();
            TaskXP task = addXp(quest, 0, 100);

            assertTrue(tick(quest, ALICE, 0, 0, 0, 0, 40L));
            assertEquals(40L, task.getUsersProgress(ALICE));
            assertFalse(task.isComplete(ALICE));
        }

        @Test
        void reachingTheTargetCompletesTheTask() {
            QuestInstance quest = new QuestInstance();
            TaskXP task = addXp(quest, 0, 100);

            assertTrue(tick(quest, ALICE, 0, 0, 0, 0, 100L));
            assertEquals(100L, task.getUsersProgress(ALICE));
            assertTrue(task.isComplete(ALICE));
        }

        @Test
        void progressAccumulatesAcrossTicks() {
            QuestInstance quest = new QuestInstance();
            TaskXP task = addXp(quest, 0, 100);

            assertTrue(tick(quest, ALICE, 0, 0, 0, 0, 40L));
            assertTrue(tick(quest, ALICE, 0, 0, 0, 0, 60L));
            assertEquals(100L, task.getUsersProgress(ALICE));
            assertTrue(task.isComplete(ALICE));
        }

        @Test
        void playersAreIndependent() {
            QuestInstance quest = new QuestInstance();
            TaskXP task = addXp(quest, 0, 100);

            assertTrue(tick(quest, ALICE, 0, 0, 0, 0, 40L));
            assertEquals(40L, task.getUsersProgress(ALICE));
            assertEquals(0L, task.getUsersProgress(BOB));
            assertFalse(task.isComplete(BOB));
        }

        @Test
        void levelTargetUsesTheTasksOwnConversion() {
            QuestInstance quest = new QuestInstance();
            TaskXP task = new TaskXP();
            task.levels = true;
            task.amount = 1;
            task.consume = true;
            quest.getTasks().add(0, task);

            // rawXp is computed by the task: level 1 is XpCurve.levelXp(1) raw XP, not 1
            assertTrue(tick(quest, ALICE, 0, 0, 0, 0, task.requiredXp()));
            assertTrue(task.isComplete(ALICE));
        }

        @Test
        void oneBelowTheConvertedTargetDoesNotComplete() {
            QuestInstance quest = new QuestInstance();
            TaskXP task = new TaskXP();
            task.levels = true;
            task.amount = 1;
            task.consume = true;
            quest.getTasks().add(0, task);
            // Level 1 converts to 7 raw XP, so this differs from amount - 1 == 0
            assertEquals(7L, task.requiredXp());

            // Progress 0 -> 6 is a change, so the tick reports true while the task stays incomplete
            assertTrue(tick(quest, ALICE, 0, 0, 0, 0, task.requiredXp() - 1));
            assertEquals(6L, task.getUsersProgress(ALICE));
            assertFalse(task.isComplete(ALICE));
        }
    }

    @Nested
    class Scoreboard {
        @Test
        void matchingKeyWithEnoughPointsCompletesTheTask() {
            QuestInstance quest = new QuestInstance();
            TaskScoreboard task = addScoreboard(quest, 0, "kills", 3);
            Map<String, Integer> points = new HashMap<>();
            points.put("kills", 3);

            assertTrue(quest.applyPlayerTick(ALICE, 0, 0, 0, 0, 0L, points));
            assertTrue(task.isComplete(ALICE));
        }

        @Test
        void matchingKeyWithTooFewPointsDoesNotComplete() {
            QuestInstance quest = new QuestInstance();
            TaskScoreboard task = addScoreboard(quest, 0, "kills", 3);
            Map<String, Integer> points = new HashMap<>();
            points.put("kills", 2);

            assertFalse(quest.applyPlayerTick(ALICE, 0, 0, 0, 0, 0L, points));
            assertFalse(task.isComplete(ALICE));
        }

        @Test
        void keyMustBeTheNormalisedScoreName() {
            // readFromNBT turns "my score" into "my_score"; a caller keying by the raw name misses
            TaskScoreboard raw = new TaskScoreboard();
            raw.scoreName = "my score";
            raw.target = 1;
            NBTTagCompound nbt = raw.writeToNBT(new NBTTagCompound());
            TaskScoreboard task = new TaskScoreboard();
            task.readFromNBT(nbt);
            assertEquals("my_score", task.scoreName);

            QuestInstance wrongKey = new QuestInstance();
            wrongKey.getTasks().add(0, task);
            Map<String, Integer> rawName = new HashMap<>();
            rawName.put("my score", 99);
            assertFalse(wrongKey.applyPlayerTick(ALICE, 0, 0, 0, 0, 0L, rawName));
            assertFalse(task.isComplete(ALICE));

            QuestInstance rightKey = new QuestInstance();
            rightKey.getTasks().add(0, task);
            Map<String, Integer> normalised = new HashMap<>();
            normalised.put("my_score", 1);
            assertTrue(rightKey.applyPlayerTick(ALICE, 0, 0, 0, 0, 0L, normalised));
            assertTrue(task.isComplete(ALICE));
        }

        @Test
        void unrelatedKeyScoresZero() {
            QuestInstance quest = new QuestInstance();
            TaskScoreboard task = addScoreboard(quest, 0, "kills", 1);
            Map<String, Integer> points = new HashMap<>();
            points.put("deaths", 100);

            assertFalse(quest.applyPlayerTick(ALICE, 0, 0, 0, 0, 0L, points));
            assertFalse(task.isComplete(ALICE));
        }

        @Test
        void playersAreIndependent() {
            QuestInstance quest = new QuestInstance();
            TaskScoreboard task = addScoreboard(quest, 0, "kills", 1);
            Map<String, Integer> points = new HashMap<>();
            points.put("kills", 1);

            assertTrue(quest.applyPlayerTick(ALICE, 0, 0, 0, 0, 0L, points));
            assertTrue(task.isComplete(ALICE));
            assertFalse(task.isComplete(BOB));
        }
    }

    @Nested
    class Mixed {
        @Test
        void allPollingTasksAdvanceAndOthersAreLeftAlone() {
            QuestInstance quest = new QuestInstance();
            TaskLocation location = addLocation(quest, 0, 5);
            TaskXP xp = addXp(quest, 1, 100);
            TaskScoreboard scoreboard = addScoreboard(quest, 2, "kills", 2);
            StubTask stub = new StubTask();
            quest.getTasks().add(3, stub);
            Map<String, Integer> points = new HashMap<>();
            points.put("kills", 2);

            assertTrue(quest.applyPlayerTick(ALICE, 0, 0, 0, 3, 40L, points));

            assertTrue(location.isComplete(ALICE));
            assertEquals(40L, xp.getUsersProgress(ALICE));
            assertFalse(xp.isComplete(ALICE));
            assertTrue(scoreboard.isComplete(ALICE));
            assertFalse(stub.isComplete(ALICE));
            assertEquals(0, stub.resetCalls);
        }

        @Test
        void nothingSatisfiedReturnsFalseAndCompletesNothing() {
            QuestInstance quest = new QuestInstance();
            TaskLocation location = addLocation(quest, 0, 5);
            TaskXP xp = addXp(quest, 1, 100);
            TaskScoreboard scoreboard = addScoreboard(quest, 2, "kills", 2);
            StubTask stub = new StubTask();
            quest.getTasks().add(3, stub);
            Map<String, Integer> points = new HashMap<>();
            points.put("kills", 1);

            assertFalse(quest.applyPlayerTick(ALICE, 0, 50, 50, 50, 0L, points));

            assertFalse(location.isComplete(ALICE));
            assertEquals(0L, xp.getUsersProgress(ALICE));
            assertFalse(xp.isComplete(ALICE));
            assertFalse(scoreboard.isComplete(ALICE));
            assertFalse(stub.isComplete(ALICE));
        }

        @Test
        void unsatisfiedLocationDoesNotMaskAChangedXpTask() {
            QuestInstance quest = new QuestInstance();
            TaskLocation location = addLocation(quest, 0, 5);
            TaskXP xp = addXp(quest, 1, 100);

            assertTrue(quest.applyPlayerTick(ALICE, 0, 50, 50, 50, 100L, null));

            assertFalse(location.isComplete(ALICE));
            assertEquals(100L, xp.getUsersProgress(ALICE));
            assertTrue(xp.isComplete(ALICE));
        }

        @Test
        void questWithOnlyNonPollingTasksNeverChanges() {
            QuestInstance quest = new QuestInstance();
            StubTask stub = new StubTask();
            quest.getTasks().add(0, stub);

            assertFalse(tick(quest, ALICE, 0, 0, 0, 0, 100L));
            assertFalse(stub.isComplete(ALICE));
            assertEquals(0, stub.resetCalls);
        }

        @Test
        void emptyQuestReturnsFalse() {
            assertFalse(tick(new QuestInstance(), ALICE, 0, 0, 0, 0, 100L));
        }
    }

    @Nested
    class NullArguments {
        @Test
        void nullPlayerAppliesNothing() {
            QuestInstance quest = new QuestInstance();
            TaskLocation location = addLocation(quest, 0, 5);
            TaskXP xp = addXp(quest, 1, 100);
            TaskScoreboard scoreboard = addScoreboard(quest, 2, "kills", 1);
            Map<String, Integer> points = new HashMap<>();
            points.put("kills", 1);

            assertFalse(quest.applyPlayerTick(null, 0, 0, 0, 0, 100L, points));

            assertFalse(location.isComplete(null));
            assertEquals(0L, xp.getUsersProgress(null));
            assertFalse(scoreboard.isComplete(null));
        }

        @Test
        void nullScoreboardIsAnEmptyMap() {
            QuestInstance quest = new QuestInstance();
            TaskScoreboard scoreboard = addScoreboard(quest, 2, "kills", 1);
            TaskLocation location = addLocation(quest, 0, 5);

            assertDoesNotThrow(() -> assertFalse(quest.applyPlayerTick(ALICE, 0, 50, 50, 50, 0L, null)));
            assertFalse(scoreboard.isComplete(ALICE));
            assertFalse(location.isComplete(ALICE));
        }

        @Test
        void nullScoreboardStillDispatchesTheOtherTasks() {
            QuestInstance quest = new QuestInstance();
            TaskLocation location = addLocation(quest, 0, 5);
            TaskScoreboard scoreboard = addScoreboard(quest, 2, "kills", 1);

            assertTrue(quest.applyPlayerTick(ALICE, 0, 0, 0, 3, 0L, null));
            assertTrue(location.isComplete(ALICE));
            assertFalse(scoreboard.isComplete(ALICE));
        }
    }

    /** Non-polling task: must never be touched by {@code applyPlayerTick}. */
    private static class StubTask implements ITask {
        final Set<UUID> complete = new HashSet<>();
        int resetCalls;

        public String getUnlocalisedName() { return "test.tick.task"; }
        public ResourceKey getFactoryID() { return new ResourceKey("test", "tick"); }
        public boolean isComplete(UUID uuid) { return uuid != null && complete.contains(uuid); }
        public void setComplete(UUID uuid) { if (uuid != null) complete.add(uuid); }
        public void resetUser(UUID uuid) { resetCalls++; if (uuid != null) complete.remove(uuid); }
        public boolean ignored(UUID uuid) { return false; }
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) { return nbt; }
        public void readFromNBT(NBTTagCompound nbt) { }
        public NBTTagCompound writeProgressToNBT(NBTTagCompound nbt, List<UUID> users) { return nbt; }
        public void readProgressFromNBT(NBTTagCompound nbt, boolean merge) { }
    }
}
