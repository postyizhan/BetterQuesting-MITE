package com.github.postyizhan.betterquesting.client.gui;

import static com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType.HIDDEN;
import static com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType.IMPLICIT;
import static com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType.NORMAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.client.gui.QuestTreeDraft.LinkResult;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog.Chapter;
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
    private static final UUID Y = new UUID(1, 4);
    private static final UUID DESTINATION = new UUID(1, 11);
    private static final UUID OTHER = new UUID(1, 12);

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

    @Test
    void restoringDeletionRestoresBothDirectionsOfTypedEdgesIncludingOffChapterDependents() {
        var b = new Node("B", Map.of(A, HIDDEN));
        var x = new Node("X", Map.of(B, IMPLICIT));
        var draft = draft(new Node("A", Map.of()), b, x);
        var before = draft.checkpoint();
        draft.delete(B);
        var deleted = draft.checkpoint();
        assertNull(draft.node(B));
        assertEquals(Map.of(), draft.node(X).parents());

        draft.restore(before);
        assertEquals(List.of(A, B), draft.order());
        assertEquals(b, draft.node(B));
        assertEquals(x, draft.node(X));
        assertFalse(draft.changed());
        assertTrue(draft.plan().isEmpty());

        draft.restore(deleted);
        assertEquals(List.of(A), draft.order());
        assertEquals(List.of(B), draft.plan().get(0).payload().questIds());
    }

    @Test
    void restoringMoveRestoresBothChapterOrdersAndEveryCutWithoutChangingConfirmedState() {
        var graph = Map.of(A, new Node("A", Map.of()), B, new Node("B", Map.of(A, HIDDEN, X, NORMAL)),
            X, new Node("X", Map.of()), Y, new Node("Y", Map.of(B, IMPLICIT)));
        var server = new QuestTreeSnapshot(7, LINE, List.of(A, B), 2, graph);
        var catalog = new QuestLineCatalog(7, List.of(new Chapter(LINE, "Source", List.of(A, B)),
            new Chapter(DESTINATION, "Destination", List.of(X)), new Chapter(OTHER, "Other", List.of(Y))));
        var draft = new QuestTreeDraft(server);
        draft.useCatalog(catalog);
        var before = draft.checkpoint();
        var move = draft.batchMove(DESTINATION, Set.of(A, B), draft.membership());
        assertEquals(1, move.cutCount());
        draft.stageBatch(move.step());
        var after = draft.checkpoint();
        assertEquals(List.of(), draft.membership().get(LINE));
        assertEquals(List.of(X, A, B), draft.membership().get(DESTINATION));
        assertEquals(Map.of(A, HIDDEN, X, NORMAL), draft.node(B).parents());
        assertEquals(Map.of(), draft.node(Y).parents());

        draft.restore(before);
        assertEquals(List.of(A, B), draft.order());
        assertEquals(List.of(A, B), draft.membership().get(LINE));
        assertEquals(List.of(X), draft.membership().get(DESTINATION));
        assertEquals(graph.get(Y), draft.node(Y));
        assertTrue(draft.plan().isEmpty());
        assertEquals(server, draft.confirmed());
        assertEquals(catalog, draft.confirmedCatalog());

        draft.restore(after);
        var step = draft.plan().get(0);
        draft.acknowledge(step, 8);
        assertEquals(Action.MOVE, step.payload().action());
        assertEquals(List.of(X, A, B), draft.confirmedCatalog().chapters().get(1).members());
        assertEquals(Map.of(), draft.confirmed().quests().get(Y).parents());
    }

    @Test
    void mixedDraftSavesOnlyAfterPlanningLocalLinksAndKeepsTheAcknowledgedMoveOnRollback() {
        var server = new QuestTreeSnapshot(7, LINE, List.of(A, B, X), 3,
            Map.of(A, new Node("A", Map.of()), B, new Node("B", Map.of()), X, new Node("X", Map.of()),
                Y, new Node("Y", Map.of())));
        var draft = new QuestTreeDraft(server);
        draft.useCatalog(new QuestLineCatalog(7, List.of(new Chapter(LINE, "Source", List.of(A, B, X)),
            new Chapter(DESTINATION, "Destination", List.of(Y)))));
        var copy = draft.create(B);
        assertEquals(LinkResult.ADDED, draft.link(A, B));
        draft.stageBatch(draft.batchMove(DESTINATION, Set.of(A, B), draft.membership()).step());
        draft.stageBatch(draft.batchDelete(Set.of(X, copy)));
        var steps = draft.plan();
        assertEquals(List.of(Action.CREATE, Action.EDIT, Action.MOVE, Action.DELETE),
            steps.stream().map(step -> step.payload().action()).toList());
        for (int i = 0; i < 3; i++) draft.acknowledge(steps.get(i), 8 + i);
        draft.restoreConfirmed();
        assertEquals(List.of(X, copy), draft.order());
        assertEquals(List.of(Y, A, B), draft.membership().get(DESTINATION));
        assertEquals(Map.of(A, NORMAL), draft.node(B).parents());
        assertFalse(draft.changed());
    }

    private static QuestTreeDraft draft(Node a, Node b, Node x) {
        return new QuestTreeDraft(new QuestTreeSnapshot(7, LINE, List.of(A, B), 2, Map.of(A, a, B, b, X, x)));
    }
}
