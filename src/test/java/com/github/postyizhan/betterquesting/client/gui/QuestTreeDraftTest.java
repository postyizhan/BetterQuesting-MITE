package com.github.postyizhan.betterquesting.client.gui;

import static com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType.HIDDEN;
import static com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType.IMPLICIT;
import static com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType.NORMAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.client.gui.QuestTreeDraft.LinkResult;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot.Node;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestTreeDraftTest {
    private static final UUID LINE = new UUID(1, 10);
    private static final UUID A = new UUID(1, 1);
    private static final UUID B = new UUID(1, 2);
    private static final UUID X = new UUID(1, 3);

    @Test
    void followsPrerequisitesOutsideTheVisibleLineWhenCheckingForCycles() {
        var draft = draft(new Node("A", Map.of(X, HIDDEN)), new Node("B", Map.of()), new Node("X", Map.of(B, IMPLICIT)));
        assertEquals(LinkResult.CYCLE, draft.link(A, B));
        assertEquals(Set.of(), draft.requirements().get(B));
        assertFalse(draft.changed());
    }

    @Test
    void deletionListsOnlyDirectDependentsOnceAndReflectsLocalChanges() {
        var draft = draft(new Node("A", Map.of()), new Node("B", Map.of(A, HIDDEN)), new Node("X", Map.of(A, IMPLICIT)));
        var copy = draft.create(B);
        assertEquals(Set.of(), draft.requirements().get(copy));
        assertEquals(LinkResult.ADDED, draft.link(A, copy));

        assertEquals(List.of(B, X, copy).stream().sorted().toList(), draft.affectedByDelete(A));
        assertEquals(List.of(), draft.affectedByDelete(B));
        draft.delete(A);
        assertEquals(Map.of(B, Set.of(), copy, Set.of()), draft.requirements());
        var steps = draft.plan();
        assertEquals(List.of(Action.CREATE, Action.DELETE), steps.stream().map(step -> step.payload().action()).toList());
        draft.acknowledge(steps.get(0), 8);
        draft.acknowledge(steps.get(1), 9);
        assertEquals(Map.of(), draft.confirmed().quests().get(X).parents());
    }

    @Test
    void copiesAnUncommittedCopyFromTheOriginalTemplateAndElidesDeletedDraftNodes() {
        var draft = draft(new Node("A", Map.of()), new Node("B", Map.of(A, NORMAL)), new Node("X", Map.of()));
        UUID temporary = draft.create(B);
        UUID retained = draft.create(temporary);
        draft.delete(temporary);
        draft.delete(B);
        var steps = draft.plan();
        assertEquals(List.of(Action.CREATE, Action.DELETE), steps.stream().map(step -> step.payload().action()).toList());
        var entry = steps.get(0).payload().entries().get(0);
        assertEquals(retained, entry.questId());
        assertEquals(B, entry.templateId());
        assertEquals(List.of(B), steps.get(1).payload().questIds());
        assertTrue(draft.changed());
    }

    private static QuestTreeDraft draft(Node a, Node b, Node x) {
        return new QuestTreeDraft(new QuestTreeSnapshot(7, LINE, List.of(A, B), 2, Map.of(A, a, B, b, X, x)));
    }
}
