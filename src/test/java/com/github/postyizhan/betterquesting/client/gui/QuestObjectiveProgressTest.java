package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.client.gui.QuestObjective.Progress;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestObjectiveProgressTest {
    private static final UUID VIEWER = new UUID(1, 1);
    private static final String DIAMOND = "minecraft:diamond";
    private static final String STICK = "minecraft:stick";
    private final IQuest quest = new QuestDatabase().createNew(new UUID(0, 1));

    @Test
    void multipleRequirementsKeepTheirFullRangeAndAnyRequirementUsesTheBestRatio() {
        var retrieval = new TaskRetrieval();
        retrieval.requiredItems.add(item(DIAMOND, Integer.MAX_VALUE));
        retrieval.requiredItems.add(item(STICK, 10));
        quest.getTasks().add(7, retrieval);
        assertEquals(4, retrieval.applyItem(VIEWER, DIAMOND, 0, false, false, null, 4));
        assertEquals(3, retrieval.applyItem(VIEWER, STICK, 0, false, false, null, 3));

        assertEquals(new Progress(7, (long) Integer.MAX_VALUE + 10, false, false), objective().progress());
        retrieval.requireOnlyOneItem = true;
        assertEquals(new Progress(3, 10, false, false), objective().progress());
        assertEquals(7, retrieval.applyItem(VIEWER, STICK, 0, false, false, null, 7));
        assertEquals(new Progress(10, 10, true, false), objective().progress());
    }

    @Test
    void ignoredOptionalObjectiveIsNotReportedAsAnItemSubmission() {
        var optional = new TaskOptionalRetrieval();
        optional.consume = true;
        optional.requiredItems.add(item(DIAMOND, 3));
        quest.getTasks().add(21, optional);
        assertTrue(optional.skip(VIEWER));
        quest.setComplete(VIEWER, 1);
        assertTrue(optional.isComplete(VIEWER), "Quest completion flags ignored tasks");

        QuestObjective objective = objective();
        assertEquals(21, objective.index());
        assertTrue(objective.optional());
        assertEquals(new Progress(0, 3, false, false), objective.progress());
    }

    @Test
    void experienceUsesConfiguredUnitsAndViewerAvailability() {
        var xp = new TaskXP();
        xp.amount = 10;
        xp.levels = true;
        xp.consume = false;
        quest.getTasks().add(4, xp);
        assertTrue(xp.applyEarnedXp(VIEWER, 3));
        assertEquals(new Progress(3, 10, false, false), objective().progress());
        assertNull(QuestObjective.capture(quest, null, index -> true).get(0).progress());
        assertNull(QuestObjective.capture(quest, VIEWER, index -> false).get(0).progress());
    }

    @Test
    void completionOnlyTasksUseTheRecordedFlagAndTheirConfiguredThresholdWhenApplicable() {
        var meeting = new TaskMeeting();
        meeting.amount = 4;
        var scoreboard = new TaskScoreboard();
        scoreboard.target = -5;
        quest.getTasks().add(8, meeting);
        quest.getTasks().add(12, scoreboard);
        assertEquals(List.of(new Progress(0, 4, false, false), new Progress(0, 1, false, false)), progress());
        assertFalse(meeting.applyMeeting(VIEWER, 3));
        assertTrue(meeting.applyMeeting(VIEWER, 4));
        assertTrue(scoreboard.applyScore(VIEWER, -5));
        assertEquals(List.of(new Progress(4, 4, true, false), new Progress(1, 1, true, false)), progress());
    }

    private QuestObjective objective() {
        return QuestObjective.capture(quest, VIEWER, index -> true).get(0);
    }

    private List<Progress> progress() {
        return QuestObjective.capture(quest, VIEWER, index -> true).stream().map(QuestObjective::progress).toList();
    }

    private static ItemTypeSpec item(String id, int amount) {
        var item = new ItemTypeSpec();
        item.itemId = id;
        item.amount = amount;
        return item;
    }
}
