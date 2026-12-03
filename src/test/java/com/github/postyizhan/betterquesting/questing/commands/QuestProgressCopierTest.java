package com.github.postyizhan.betterquesting.questing.commands;

import static org.junit.jupiter.api.Assertions.*;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.commands.QuestProgressCopier.Result;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

class QuestProgressCopierTest {

    private static final UUID ALICE = UUID.nameUUIDFromBytes("alice".getBytes());
    private static final UUID BOB = UUID.nameUUIDFromBytes("bob".getBytes());
    private static final UUID Q1 = UUID.nameUUIDFromBytes("quest-1".getBytes());
    private static final UUID Q2 = UUID.nameUUIDFromBytes("quest-2".getBytes());
    private static final UUID Q3 = UUID.nameUUIDFromBytes("quest-3".getBytes());
    private static final long NOW = 1_700_000_000_000L;

    private static LinkedHashMap<UUID, QuestInstance> map(Object... pairs) {
        LinkedHashMap<UUID, QuestInstance> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            UUID id = (UUID) pairs[i];
            map.put(id, (QuestInstance) pairs[i + 1]);
        }
        return map;
    }

    @Test
    void copiesCompleteQuestToTargetWithGivenTimestamp() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 10L);

        Result result = QuestProgressCopier.copy(map(Q1, quest), ALICE, BOB, NOW);

        assertEquals(List.of(Q1), result.copiedQuestIds());
        assertEquals(1, result.count());
        assertTrue(quest.isComplete(BOB));
        assertEquals(NOW, quest.getCompletionInfo(BOB).getLong("timestamp"));
    }

    @Test
    void doesNotCopyWhenTargetAlreadyComplete() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 10L);
        quest.setComplete(BOB, 20L);

        Result result = QuestProgressCopier.copy(map(Q1, quest), ALICE, BOB, NOW);

        assertEquals(List.of(), result.copiedQuestIds());
        assertEquals(0, result.count());
        assertEquals(20L, quest.getCompletionInfo(BOB).getLong("timestamp"));
    }

    @Test
    void doesNotCopyWhenSourceIncomplete() {
        QuestInstance quest = new QuestInstance();

        Result result = QuestProgressCopier.copy(map(Q1, quest), ALICE, BOB, NOW);

        assertEquals(List.of(), result.copiedQuestIds());
        assertEquals(0, result.count());
        assertFalse(quest.isComplete(BOB));
    }

    @Test
    void skippedQuestDoesNotStopTheRestOfTheRun() {
        QuestInstance both = new QuestInstance();
        QuestInstance sourceOnly = new QuestInstance();
        QuestInstance later = new QuestInstance();
        both.setComplete(ALICE, 10L);
        both.setComplete(BOB, 20L);
        sourceOnly.setComplete(ALICE, 10L);
        later.setComplete(ALICE, 30L);
        NBTTagCompound bothBobBefore = both.getCompletionInfo(BOB);

        Result result = QuestProgressCopier.copy(map(Q1, both, Q2, sourceOnly, Q3, later), ALICE, BOB, NOW);

        assertEquals(List.of(Q2, Q3), result.copiedQuestIds());
        assertEquals(2, result.count());
        assertEquals(20L, both.getCompletionInfo(BOB).getLong("timestamp"));
        assertEquals(10L, both.getCompletionInfo(ALICE).getLong("timestamp"));
        assertSame(bothBobBefore, both.getCompletionInfo(BOB));
        assertEquals(NOW, sourceOnly.getCompletionInfo(BOB).getLong("timestamp"));
        assertEquals(NOW, later.getCompletionInfo(BOB).getLong("timestamp"));
    }

    @Test
    void returnsCopiedIdsInInputIterationOrder() {
        QuestInstance first = new QuestInstance();
        QuestInstance second = new QuestInstance();
        QuestInstance third = new QuestInstance();
        first.setComplete(ALICE, 1L);
        second.setComplete(ALICE, 2L);
        third.setComplete(ALICE, 3L);

        Result result = QuestProgressCopier.copy(map(Q1, first, Q2, second, Q3, third), ALICE, BOB, NOW);

        assertEquals(List.of(Q1, Q2, Q3), result.copiedQuestIds());
        assertEquals(3, result.count());
    }

    @Test
    void copiesOnlyQualifyingQuests() {
        QuestInstance done = new QuestInstance();
        QuestInstance undone = new QuestInstance();
        QuestInstance alreadyDone = new QuestInstance();
        done.setComplete(ALICE, 1L);
        alreadyDone.setComplete(ALICE, 1L);
        alreadyDone.setComplete(BOB, 5L);

        Result result = QuestProgressCopier.copy(map(Q1, undone, Q2, done, Q3, alreadyDone), ALICE, BOB, NOW);

        assertEquals(List.of(Q2), result.copiedQuestIds());
        assertEquals(1, result.count());
        assertFalse(undone.isComplete(BOB));
        assertEquals(5L, alreadyDone.getCompletionInfo(BOB).getLong("timestamp"));
    }

    @Test
    void sameSourceAndTargetCopiesNothing() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 10L);
        quest.setClaimed(ALICE, 50L);

        Result result = QuestProgressCopier.copy(map(Q1, quest), ALICE, ALICE, NOW);

        assertEquals(List.of(), result.copiedQuestIds());
        assertEquals(0, result.count());
        assertTrue(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
        assertEquals(50L, quest.getCompletionInfo(ALICE).getLong("timestamp"));
    }

    @Test
    void nullSourceOrTargetLeavesQuestsUntouched() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 10L);
        quest.setClaimed(ALICE, 50L);

        Result nullFrom = QuestProgressCopier.copy(map(Q1, quest), null, ALICE, NOW);

        assertEquals(List.of(), nullFrom.copiedQuestIds());
        assertEquals(0, nullFrom.count());
        assertEquals(50L, quest.getCompletionInfo(ALICE).getLong("timestamp"));
        assertTrue(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
        assertNull(quest.getCompletionInfo(BOB));

        Result nullTo = QuestProgressCopier.copy(map(Q1, quest), ALICE, null, NOW);

        assertEquals(List.of(), nullTo.copiedQuestIds());
        assertEquals(0, nullTo.count());
        assertFalse(quest.isComplete(BOB));
        assertEquals(50L, quest.getCompletionInfo(ALICE).getLong("timestamp"));
        assertTrue(quest.getCompletionInfo(ALICE).getBoolean("claimed"));
        assertNull(quest.getCompletionInfo(BOB));
    }

    @Test
    void nullQuestsReturnsEmptyResult() {
        Result result = QuestProgressCopier.copy(null, ALICE, BOB, NOW);

        assertEquals(List.of(), result.copiedQuestIds());
        assertEquals(0, result.count());
    }

    @Test
    void emptyMapReturnsEmptyResult() {
        Result result = QuestProgressCopier.copy(new LinkedHashMap<>(), ALICE, BOB, NOW);

        assertEquals(List.of(), result.copiedQuestIds());
        assertEquals(0, result.count());
    }

    @Test
    void nullValueIsSkippedAndOtherQuestsProcessed() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 10L);

        Result result = QuestProgressCopier.copy(map(Q1, null, Q2, quest), ALICE, BOB, NOW);

        assertEquals(List.of(Q2), result.copiedQuestIds());
        assertEquals(1, result.count());
        assertTrue(quest.isComplete(BOB));
    }

    @Test
    void nullKeyIsSkipped() {
        HashMap<UUID, QuestInstance> quests = new HashMap<>();
        QuestInstance orphan = new QuestInstance();
        QuestInstance quest = new QuestInstance();
        orphan.setComplete(ALICE, 1L);
        quest.setComplete(ALICE, 2L);
        quests.put(null, orphan);
        quests.put(Q2, quest);

        Result result = QuestProgressCopier.copy(quests, ALICE, BOB, NOW);

        assertEquals(List.of(Q2), result.copiedQuestIds());
        assertEquals(1, result.count());
        assertFalse(orphan.isComplete(BOB));
        assertTrue(quest.isComplete(BOB));
    }

    @Test
    void returnedListIsImmutable() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 10L);

        Result result = QuestProgressCopier.copy(map(Q1, quest), ALICE, BOB, NOW);

        assertThrows(UnsupportedOperationException.class,
                () -> result.copiedQuestIds().add(UUID.randomUUID()));
    }

    @Test
    void timestampIsWrittenUnvalidated() {
        for (long timestamp : new long[] {0L, -1L, Long.MIN_VALUE, Long.MAX_VALUE}) {
            QuestInstance quest = new QuestInstance();
            quest.setComplete(ALICE, 10L);

            Result result = QuestProgressCopier.copy(map(Q1, quest), ALICE, BOB, timestamp);

            assertEquals(1, result.count());
            assertEquals(timestamp, quest.getCompletionInfo(BOB).getLong("timestamp"));
        }
    }

    @Test
    void copiedCompletionIsUnclaimedAndLeavesOtherQuestsAlone() {
        // Locks the mechanism the copy relies on: re-marking an already claimed completion with setComplete
        // reuses the existing entry and resets its claimed flag to false.
        QuestInstance claimed = new QuestInstance();
        claimed.setComplete(BOB, 5L);
        claimed.setClaimed(BOB, 6L);
        assertTrue(claimed.getCompletionInfo(BOB).getBoolean("claimed"));
        claimed.setComplete(BOB, NOW);
        assertFalse(claimed.getCompletionInfo(BOB).getBoolean("claimed"));

        QuestInstance other = new QuestInstance();
        QuestInstance quest = new QuestInstance();
        other.setComplete(BOB, 1L);
        other.setClaimed(BOB, 2L);
        quest.setComplete(ALICE, 10L);
        assertTrue(other.getCompletionInfo(BOB).getBoolean("claimed"));
        assertEquals(2L, other.getCompletionInfo(BOB).getLong("timestamp"));

        Result result = QuestProgressCopier.copy(map(Q1, other, Q2, quest), ALICE, BOB, NOW);

        assertEquals(List.of(Q2), result.copiedQuestIds());
        assertEquals(1, result.count());
        NBTTagCompound info = quest.getCompletionInfo(BOB);
        assertNotNull(info);
        assertFalse(info.getBoolean("claimed"));
        assertEquals(NOW, info.getLong("timestamp"));
        assertTrue(other.getCompletionInfo(BOB).getBoolean("claimed"));
        assertEquals(2L, other.getCompletionInfo(BOB).getLong("timestamp"));
        assertFalse(result.copiedQuestIds().contains(Q1));
    }

    @Test
    void globalQuestIsNeverCopied() {
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.GLOBAL, true);
        quest.setComplete(ALICE, 10L);

        Result result = QuestProgressCopier.copy(map(Q1, quest), ALICE, BOB, NOW);

        assertEquals(List.of(), result.copiedQuestIds());
        assertEquals(0, result.count());
        assertNull(quest.getCompletionInfo(BOB));
    }
}
