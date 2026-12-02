package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestListQueryContentTest {
    private static final CanvasRect BOUNDS = new CanvasRect(10, 20, 300, 120);
    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID THIRD = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Test
    void typingFiltersTheCanvasAndResetsScrollToTop() {
        LoginQuestSnapshot snapshot = snapshot(
            quest(FIRST, "Alpha", "first"),
            quest(SECOND, "Beta", "second"),
            quest(THIRD, "Gamma", "third"));
        QuestListQueryState empty = session(snapshot, "");
        PanelInteractionController controller = attachedController(snapshot);
        assertTrue(controller.onScroll(controller.canvasModel(), 40.0));
        assertTrue(controller.state().focusModel().layout().transform().scrollY() > 0.0);

        QuestListQueryState typed = empty.appended('h');
        assertTrue(controller.replaceContent(typed.canvas(), typed.contentHeight()));

        CanvasScrollTransform transform = controller.state().focusModel().layout().transform();
        assertEquals(0.0, transform.scrollY());
        assertEquals(BOUNDS.width(), transform.contentWidth());
        assertEquals(BOUNDS, transform.viewport());
        assertEquals(1.0, transform.scale());
        assertEquals(QuestListCanvasModel.of(snapshot, QuestListSearch.of("h")).commands(),
            controller.state().focusModel().layout().canvas().commands());
        assertEquals(2, typed.visibleQuestCount());
        assertEquals(Math.max(BOUNDS.height(), typed.contentHeight()), transform.contentHeight());
        assertEquals(controller.state().focusModel().layout().canvas().commands(),
            typed.canvas().commands());
        assertEquals(List.of(
            new CanvasTextCommand(6, 6, "Quest Lines [h] 2", QuestListCanvasModel.TITLE_COLOR),
            new CanvasTextCommand(6, 20, "Alpha", QuestListCanvasModel.NAME_COLOR)),
            controller.state().focusModel().layout().canvas().commands().subList(0, 2));
        assertTrue(empty.canvas().commands().size() > typed.canvas().commands().size());
    }

    @Test
    void backspaceRestoresThePreviousCanvas() {
        LoginQuestSnapshot snapshot = snapshot(
            quest(FIRST, "Quarry", "digs stone"),
            quest(SECOND, "Beta", "no match here"));
        QuestListQueryState empty = session(snapshot, "");
        QuestListQueryState typed = empty.appended('q');

        assertNotEquals(empty.canvas().commands(), typed.canvas().commands());
        assertEquals(1, typed.visibleQuestCount());
        assertEquals(QuestListSearch.of("q"), typed.query());
        assertEquals(empty.canvas().commands(), typed.withoutLastCharacter().canvas().commands());
        assertEquals(empty.contentHeight(), typed.withoutLastCharacter().contentHeight());
        assertEquals(QuestListSearch.empty(), typed.withoutLastCharacter().query());
        QuestListQueryState emptied = typed.withoutLastCharacter();
        assertEquals(QuestListSearch.empty(), emptied.query());
        assertSame(emptied, emptied.withoutLastCharacter());
    }

    @Test
    void whitespaceOnlyQueryCollapsesToEmpty() {
        LoginQuestSnapshot snapshot = snapshot(
            quest(FIRST, "Alpha", "a"), quest(SECOND, "Beta", "b"));
        QuestListQueryState empty = session(snapshot, "");

        QuestListQueryState spaced = empty.appended(' ');

        assertTrue(spaced.query().isEmpty());
        assertEquals(QuestListSearch.empty(), spaced.query());
        assertEquals(empty.canvas().commands(), spaced.canvas().commands());
        assertEquals(empty.contentHeight(), spaced.contentHeight());
    }

    @Test
    void bindingKeepsCommandBudget() {
        List<LoginQuestSnapshot.Quest> quests = new ArrayList<>();
        for (int index = 1; index <= QuestListCanvasModel.MAX_VISIBLE_QUESTS + 20; index++) {
            quests.add(quest(new UUID(0L, index), "Quest " + index, "Description " + index));
        }
        QuestListQueryState typed = session(new LoginQuestSnapshot(quests), "").appended('q');

        assertEquals(QuestListCanvasModel.MAX_VISIBLE_QUESTS, typed.visibleQuestCount());
        assertEquals(20, QuestListCanvasModel.hiddenQuestCount(typed.snapshot(), typed.query()));
        assertTrue(typed.canvas().commands().size() <= CanvasModel.MAX_COMMANDS);
        assertEquals(1 + QuestListCanvasModel.MAX_VISIBLE_QUESTS * QuestListCanvasModel.COMMANDS_PER_QUEST + 1,
            typed.canvas().commands().size());
    }

    @Test
    void replaceContentOnDetachedControllerIsRejected() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "a"));
        QuestListQueryState typed = session(snapshot, "").appended('a');
        PanelInteractionController controller = new PanelInteractionController(
            QuestListScreenContent.of(snapshot, BOUNDS).state());
        PanelInteractionState before = controller.state();

        assertFalse(controller.replaceContent(typed.canvas(), typed.contentHeight()));
        assertFalse(controller.isAttached());
        assertSame(before, controller.state());
        assertTrue(controller.projection().isEmpty());
    }

    @Test
    void withContentRejectsNullAndNonPositive() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "a"));
        PanelInteractionState state = QuestListScreenContent.of(snapshot, BOUNDS).state();
        CanvasModel canvas = session(snapshot, "").appended('a').canvas();

        assertSame(state, state.withContent(null, 100));
        assertSame(state, state.withContent(canvas, 0));
        assertSame(state, state.withContent(canvas, -5));
        assertSame(state, state.withContent(canvas, Integer.MAX_VALUE));
    }

    @Test
    void replacingWithTheSameCanvasAtTheSameHeightIsANoOp() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "a"));
        PanelInteractionController controller = attachedController(snapshot);
        PanelInteractionState before = controller.state();
        CanvasModel canvas = before.focusModel().layout().canvas();
        int height = before.focusModel().layout().transform().contentHeight();

        assertSame(before, before.withContent(canvas, height));
        assertFalse(controller.replaceContent(canvas, height));
        assertSame(before, controller.state());
        assertNotSame(before, before.withContent(canvas, height + 10));
    }

    @Test
    void clampsScrollWhenContentShrinks() {
        List<LoginQuestSnapshot.Quest> tallQuests = new ArrayList<>();
        for (int index = 1; index <= QuestListCanvasModel.MAX_VISIBLE_QUESTS + 6; index++) {
            tallQuests.add(quest(new UUID(0L, index), "Quest " + index, "Description " + index));
        }
        tallQuests.add(quest(new UUID(0L, 10_000L), "Needle", "Haystack"));
        LoginQuestSnapshot tall = new LoginQuestSnapshot(tallQuests);
        PanelInteractionController controller = attachedController(tall);
        assertTrue(controller.onScroll(controller.canvasModel(), 1_000_000.0));
        CanvasScrollTransform scrolled = controller.state().focusModel().layout().transform();
        assertEquals(scrolled.maxScrollY(), scrolled.scrollY());
        assertTrue(scrolled.scrollY() > 0.0);

        QuestListQueryState typed = session(tall, "").appended('n').appended('e').appended('e')
            .appended('d').appended('l').appended('e');
        assertEquals(1, typed.visibleQuestCount());
        assertTrue(typed.contentHeight() < BOUNDS.height());
        assertTrue(controller.replaceContent(typed.canvas(), typed.contentHeight()));

        CanvasScrollTransform transform = controller.state().focusModel().layout().transform();
        assertEquals(0.0, transform.scrollY());
        assertEquals(0.0, transform.maxScrollY());
        assertEquals(BOUNDS.height(), transform.contentHeight());
        assertEquals(typed.canvas().commands(),
            controller.state().focusModel().layout().canvas().commands());
    }

    @Test
    void filteringToStillTallContentStillResetsScroll() {
        List<LoginQuestSnapshot.Quest> tallQuests = new ArrayList<>();
        for (int index = 1; index <= QuestListCanvasModel.MAX_VISIBLE_QUESTS; index++) {
            tallQuests.add(quest(new UUID(0L, index), "Queue " + index, "queue item " + index));
        }
        LoginQuestSnapshot tall = new LoginQuestSnapshot(tallQuests);
        PanelInteractionController controller = attachedController(tall);
        assertTrue(controller.onScroll(controller.canvasModel(), QuestListCanvasModel.LINE_HEIGHT));
        CanvasScrollTransform scrolled = controller.state().focusModel().layout().transform();
        assertTrue(scrolled.scrollY() > 0.0);
        assertTrue(scrolled.maxScrollY() > 0.0);
        assertTrue(scrolled.scrollY() < scrolled.maxScrollY());

        QuestListQueryState typed = session(tall, "").appended('q');
        assertEquals(QuestListCanvasModel.MAX_VISIBLE_QUESTS, typed.visibleQuestCount());
        assertTrue(typed.contentHeight() > BOUNDS.height());

        assertTrue(controller.replaceContent(typed.canvas(), typed.contentHeight()));

        CanvasScrollTransform transform = controller.state().focusModel().layout().transform();
        assertEquals(0.0, transform.scrollY());
        assertEquals(typed.contentHeight(), transform.contentHeight());
        assertTrue(transform.contentHeight() > BOUNDS.height());
        assertTrue(transform.maxScrollY() > 0.0);
        assertEquals(typed.canvas().commands(),
            controller.state().focusModel().layout().canvas().commands());
    }

    @Test
    void tryOfFailsClosedForUnusableBounds() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "a"));

        assertFalse(QuestListQueryState.tryOf(snapshot, null).isPresent());
        assertFalse(QuestListQueryState.tryOf(snapshot, new CanvasRect(0, 0, 0, 100)).isPresent());
        assertFalse(QuestListQueryState.tryOf(snapshot, new CanvasRect(0, 0, 100, 0)).isPresent());

        QuestListQueryState session = QuestListQueryState.tryOf(snapshot, BOUNDS).orElseThrow();
        assertEquals(QuestListSearch.empty(), session.query());
    }

    @Test
    void clearedResetsANonEmptyQuery() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "a"), quest(SECOND, "Beta", "b"));
        QuestListQueryState empty = session(snapshot, "");
        QuestListQueryState typed = session(snapshot, "ab");

        QuestListQueryState cleared = typed.cleared();
        assertEquals(QuestListSearch.empty(), cleared.query());
        assertEquals(empty.canvas().commands(), cleared.canvas().commands());
        assertSame(empty, empty.cleared());
    }

    private static QuestListQueryState session(LoginQuestSnapshot snapshot, String rawQuery) {
        QuestListQueryState session = QuestListQueryState.of(snapshot, BOUNDS);
        for (int index = 0; index < rawQuery.length(); index++) {
            session = session.appended(rawQuery.charAt(index));
        }
        return session;
    }

    private static PanelInteractionController attachedController(LoginQuestSnapshot snapshot) {
        QuestListScreenContent content = QuestListScreenContent.of(snapshot, BOUNDS);
        PanelInteractionController controller = new PanelInteractionController(content.state());
        controller.onInit(content.canvas(), BOUNDS.width(), BOUNDS.height());
        assertTrue(controller.isAttached());
        return controller;
    }

    private static LoginQuestSnapshot snapshot(LoginQuestSnapshot.Quest... quests) {
        return new LoginQuestSnapshot(List.of(quests));
    }

    private static LoginQuestSnapshot.Quest quest(UUID questId, String name, String description) {
        return new LoginQuestSnapshot.Quest(
            questId, name, description, EnumQuestVisibility.NORMAL,
            EnumLogic.AND, EnumLogic.AND, -1, true, false, false, false,
            false, false, false, false, true, List.of());
    }
}
