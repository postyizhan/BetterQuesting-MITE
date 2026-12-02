package com.github.postyizhan.betterquesting.questing;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link QuestTickDriver#applyToAll}: one player snapshot handed to a group of quests, with
 * the result counting quests (not tasks) that reported a change.
 */
class QuestTickDriverTest {
    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());

    /** 目标在 (0, 0, 0)、维度 0、半径 5 的位置任务。 */
    private static TaskLocation addLocation(QuestInstance quest, int id) {
        TaskLocation task = new TaskLocation();
        task.x = 0;
        task.y = 0;
        task.z = 0;
        task.dim = 0;
        task.range = 5;
        quest.getTasks().add(id, task);
        return task;
    }

    /** 快照：维度 0、位置 (0, 3, 0)（距原点 3，在半径 5 内）、0 XP、空计分板。 */
    private static int applyAtOrigin(Iterable<QuestInstance> quests, UUID player) {
        return QuestTickDriver.applyToAll(quests, player, 0, 0, 3, 0, 0L, Collections.emptyMap());
    }

    /** 快照：维度 0、位置 (50, 50, 50)（距原点远大于 5）、0 XP、空计分板。 */
    private static int applyFarAway(Iterable<QuestInstance> quests, UUID player) {
        return QuestTickDriver.applyToAll(quests, player, 0, 50, 50, 50, 0L, Collections.emptyMap());
    }

    @Test
    void countsOnlyQuestsThatChanged() {
        QuestInstance a = new QuestInstance();
        TaskLocation hit = addLocation(a, 0);
        QuestInstance b = new QuestInstance();
        TaskLocation miss = addLocation(b, 0);
        miss.x = 1000;

        assertEquals(1, applyAtOrigin(Arrays.asList(a, b), ALICE));

        assertTrue(hit.isComplete(ALICE));
        assertFalse(miss.isComplete(ALICE));
    }

    @Test
    void emptyCollectionReturnsZero() {
        assertEquals(0, applyAtOrigin(Collections.emptyList(), ALICE));
        assertEquals(0, applyAtOrigin(Collections.<QuestInstance>emptyList(), ALICE));
    }

    @Test
    void nullCollectionReturnsZero() {
        assertEquals(0, applyAtOrigin(null, ALICE));
    }

    @Test
    void nullPlayerReturnsZeroAndLeavesTaskStateAlone() {
        QuestInstance quest = new QuestInstance();
        TaskLocation task = addLocation(quest, 0);

        assertEquals(0, applyAtOrigin(Collections.singletonList(quest), null));

        assertFalse(task.isComplete(ALICE));

        // 同一个快照用真实玩家再跑一次仍然会完成，说明上一步确实什么都没应用
        assertEquals(1, applyAtOrigin(Collections.singletonList(quest), ALICE));
        assertTrue(task.isComplete(ALICE));
    }

    @Test
    void nullElementsAreSkipped() {
        QuestInstance a = new QuestInstance();
        TaskLocation hit = addLocation(a, 0);
        QuestInstance b = new QuestInstance();
        TaskLocation miss = addLocation(b, 0);
        miss.x = 1000;

        int changed = assertDoesNotThrow(() -> applyAtOrigin(Arrays.asList(null, a, null, b, null), ALICE));

        assertEquals(1, changed);
        assertTrue(hit.isComplete(ALICE));
        assertFalse(miss.isComplete(ALICE));
    }

    @Test
    void oneQuestCountsOnceHoweverManyTasksChanged() {
        // 契约：QuestInstance.applyPlayerTick 对一个 quest 只返回一个 boolean（内部是 changed |= task 的结果），
        // 所以即便这一次快照让该 quest 的两个任务都完成，它也只贡献 1，总计数是 1 而不是 2。
        QuestInstance quest = new QuestInstance();
        TaskLocation first = addLocation(quest, 0);
        TaskLocation second = addLocation(quest, 1);

        assertEquals(1, applyAtOrigin(Collections.singletonList(quest), ALICE));

        assertTrue(first.isComplete(ALICE));
        assertTrue(second.isComplete(ALICE));
    }

    @Test
    void nullScoreboardPointsIsTreatedAsEmpty() {
        QuestInstance withEmpty = new QuestInstance();
        TaskLocation emptyHit = addLocation(withEmpty, 0);
        QuestInstance withNull = new QuestInstance();
        TaskLocation nullHit = addLocation(withNull, 0);

        int fromEmpty = QuestTickDriver.applyToAll(
                Collections.singletonList(withEmpty), ALICE, 0, 0, 3, 0, 0L, Collections.emptyMap());
        int fromNull = assertDoesNotThrow(() -> QuestTickDriver.applyToAll(
                Collections.singletonList(withNull), ALICE, 0, 0, 3, 0, 0L, null));

        assertEquals(fromEmpty, fromNull);
        assertEquals(emptyHit.isComplete(ALICE), nullHit.isComplete(ALICE));
    }

    @Test
    void unchangedSnapshotReturnsZero() {
        QuestInstance quest = new QuestInstance();
        TaskLocation task = addLocation(quest, 0);

        assertEquals(0, applyFarAway(Collections.singletonList(quest), ALICE));
        assertFalse(task.isComplete(ALICE));
    }
}
