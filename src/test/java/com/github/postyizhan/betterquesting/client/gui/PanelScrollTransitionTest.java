package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The minimal wheel-to-scroll path: a scroll delta must change the published layout's transform
 * and the already-published projection must follow it, while every non-scroll (short content, a
 * boundary, a zero or non-finite delta, a detached controller) must leave the state untouched.
 */
class PanelScrollTransitionTest {
    private static final CanvasRect BOUNDS = new CanvasRect(0, 0, 320, 120);
    private static final CanvasModel MODEL = CanvasModel.empty();
    /** Quest name the list model draws verbatim, in canonical UUID order. */
    private static final String FIRST_NAME = "Quest 1";
    private static final String LAST_NAME = "Quest 40";
    private static final int SHIFTED_ROW_INDEX = 2;
    private static final String SHIFTED_ROW_NAME = "Quest 3";

    @Test
    void scrollShiftsPublishedRowsUpByTheDelta() {
        PanelInteractionController controller = attached(sequentialSnapshot(40));
        List<CanvasCommand> before = controller.projection().commands();
        int yBefore = textY(before, SHIFTED_ROW_NAME);
        assertEquals(nameY(SHIFTED_ROW_INDEX), yBefore);
        Optional<CanvasRect> clipBefore = controller.clip();

        assertTrue(controller.onScroll(MODEL, 30.0));

        List<CanvasCommand> after = controller.projection().commands();
        assertEquals(yBefore - 30, textY(after, SHIFTED_ROW_NAME));
        assertEquals(30.0, controller.state().focusModel().layout().transform().scrollY());
        assertEquals(clipBefore, controller.clip());
        assertEquals(BOUNDS, controller.clip().orElseThrow());
        assertNotSame(before, after);
    }

    @Test
    void scrollClampsAtTheContentTop() {
        PanelInteractionController controller = attached(sequentialSnapshot(40));
        List<CanvasCommand> top = controller.projection().commands();

        assertTrue(controller.onScroll(MODEL, 45.0));
        assertEquals(45.0, transform(controller).scrollY());

        assertTrue(controller.onScroll(MODEL, -1.0e6)); // clamping to the top is a change

        assertEquals(0.0, transform(controller).scrollY());
        assertEquals(top, controller.projection().commands());
        PanelInteractionState atTop = controller.state();
        assertFalse(controller.onScroll(MODEL, -30.0)); // already at the top
        assertSame(atTop, controller.state());
    }

    @Test
    void scrollClampsAtTheContentBottom() {
        PanelInteractionController controller = attached(sequentialSnapshot(40));

        assertTrue(controller.onScroll(MODEL, 1.0e6));

        CanvasScrollTransform transform = transform(controller);
        assertEquals(transform.maxScrollY(), transform.scrollY());
        // 40 quests all fit the command bound: no overflow notice is drawn, so the content ends
        // one block below the last quest's name.
        assertEquals(contentHeight(40) - BOUNDS.height(), transform.maxScrollY());
        assertEquals(1382.0 - BOUNDS.height(), transform.maxScrollY());
        List<CanvasCommand> bottom = controller.projection().commands();
        assertEquals(nameY(39) - transform.maxScrollY(), textY(bottom, LAST_NAME));
        assertFalse(hasText(bottom, FIRST_NAME));

        PanelInteractionState atBottom = controller.state();
        assertFalse(controller.onScroll(MODEL, 30.0));
        assertSame(atBottom, controller.state());
        assertEquals(bottom, controller.projection().commands());
    }

    @Test
    void shortContentCannotScroll() {
        PanelInteractionController controller = attached(snapshot(
            quest(new UUID(0L, 1L), "Alpha", "a")));

        assertEquals(0.0, controller.state().focusModel().layout().transform().maxScrollY());
        PanelInteractionState idle = controller.state();
        List<CanvasCommand> published = controller.projection().commands();

        assertFalse(controller.onScroll(MODEL, 30.0));
        assertFalse(controller.onScroll(MODEL, -30.0));

        assertSame(idle, controller.state());
        assertEquals(published, controller.projection().commands());
    }

    @Test
    void detachedControllerDoesNotScroll() {
        PanelInteractionController controller = new PanelInteractionController(
            QuestListScreenContent.of(sequentialSnapshot(40), BOUNDS).state());

        assertFalse(controller.onScroll(MODEL, 30.0));

        assertSame(CanvasModel.empty(), controller.canvasModel());
        assertFalse(controller.isAttached());
        assertEquals(0.0, controller.state().focusModel().layout().transform().scrollY());
    }

    @Test
    void zeroOrNonFiniteDeltaIsIgnored() {
        PanelInteractionController controller = attached(sequentialSnapshot(40));
        PanelInteractionState idle = controller.state();

        assertFalse(controller.onScroll(MODEL, 0.0));
        assertFalse(controller.onScroll(MODEL, -0.0));
        assertFalse(controller.onScroll(MODEL, Double.NaN));
        assertFalse(controller.onScroll(MODEL, Double.POSITIVE_INFINITY));
        assertFalse(controller.onScroll(MODEL, Double.NEGATIVE_INFINITY));
        assertFalse(controller.onScroll(null, 30.0));

        assertSame(idle, controller.state());
        assertEquals(idle, controller.state().scrollContentBy(0.0));
        assertEquals(idle, controller.state().scrollContentBy(Double.NaN));
    }

    @Test
    void relayoutKeepsFocus() {
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(new CanvasRect(0, 0, 40, 30))
            .transform(new CanvasScrollTransform(
                new CanvasRect(0, 0, 40, 30), 40, 300))
            .addChild("a", new CanvasRect(0, 0, 40, 10))
            .addChild("b", new CanvasRect(0, 10, 40, 10))
            .build();
        PanelInteractionState state = new PanelInteractionState(
            new PanelFocusModel(layout, List.of("a", "b")).focus("b"),
            PanelHistorySnapshotAdapter.from(PanelHistoryModel.initial("betterquesting:quest_list")));

        PanelInteractionState scrolled = state.scrollContentBy(5.0);

        assertNotSame(state, scrolled);
        assertEquals(Optional.of("b"), scrolled.focusModel().focusedNodeId());
        assertEquals(List.of("a", "b"), scrolled.focusModel().focusableNodeIds());
        assertEquals(5.0, scrolled.focusModel().layout().transform().scrollY());
        assertEquals(List.of("a", "b"), scrolled.focusModel().layout().children().stream()
            .map(PanelLayoutSnapshot.Node::id).toList());
        assertEquals(state.activationIntent(), scrolled.activationIntent());
        assertEquals(state.navigationModel(), scrolled.navigationModel());
        assertEquals(state.historySnapshot(), scrolled.historySnapshot());
        assertSame(state.focusModel(), state.focusModel().relayout(null));
        assertSame(state.focusModel(), state.focusModel().relayout(layout));
        assertEquals("b", scrolled.focusModel().focusedNode().orElseThrow().id());
        assertEquals(Optional.of("b"), scrolled.focusModel().hitRoute().targetId(5, 5 + 5));
    }

    @Test
    void adapterRoutesScrollToTheController() {
        PanelInteractionController controller = new PanelInteractionController(
            QuestListScreenContent.of(sequentialSnapshot(40), BOUNDS).state());
        ProbeScreen withController = new ProbeScreen(controller);
        withController.width = BOUNDS.width();
        withController.height = BOUNDS.height();
        withController.initGui();
        assertTrue(controller.isAttached());

        assertTrue(withController.handleScroll(30.0));
        assertEquals(30.0, controller.state().focusModel().layout().transform().scrollY());

        ProbeScreen listenerOnly = new ProbeScreen(CanvasAdapterListener.NO_OP);
        listenerOnly.width = BOUNDS.width();
        listenerOnly.height = BOUNDS.height();
        listenerOnly.initGui();

        assertFalse(listenerOnly.handleScroll(30.0));
    }

    private static PanelInteractionController attached(LoginQuestSnapshot snapshot) {
        QuestListScreenContent content = QuestListScreenContent.of(snapshot, BOUNDS);
        PanelInteractionController controller = new PanelInteractionController(content.state());
        controller.onInit(content.canvas(), BOUNDS.width(), BOUNDS.height());
        assertTrue(controller.isAttached(), "onInit must attach the controller");
        // The composition selects in content space against the 120px clip, so compare labels
        // with it rather than with the unclipped canvas, which also holds the rows below 120.
        assertEquals(
            CanvasCommandLabels.of(
                CanvasCommandComposition
                    .composeAndClip(content.layout(), BOUNDS).commands()),
            CanvasCommandLabels.of(controller.canvasModel().commands()));
        return controller;
    }

    private static CanvasScrollTransform transform(PanelInteractionController controller) {
        return controller.state().focusModel().layout().transform();
    }

    private static int nameY(int index) {
        return QuestListCanvasModel.PADDING
            + QuestListCanvasModel.LINE_HEIGHT
            + QuestListCanvasModel.QUEST_SPACING
            + index * (QuestListCanvasModel.COMMANDS_PER_QUEST * QuestListCanvasModel.LINE_HEIGHT
                + QuestListCanvasModel.QUEST_SPACING);
    }

    private static int contentHeight(int questCount) {
        return nameY(questCount - 1)
            + 2 * QuestListCanvasModel.LINE_HEIGHT
            + QuestListCanvasModel.LINE_HEIGHT
            + QuestListCanvasModel.PADDING;
    }

    private static boolean hasText(List<CanvasCommand> commands, String text) {
        for (CanvasCommand command : commands) {
            if (command instanceof CanvasTextCommand textCommand && textCommand.text().equals(text)) {
                return true;
            }
        }
        return false;
    }

    private static int textY(List<CanvasCommand> commands, String text) {
        for (CanvasCommand command : commands) {
            if (command instanceof CanvasTextCommand textCommand && textCommand.text().equals(text)) {
                return textCommand.y();
            }
        }
        throw new AssertionError("no published text command labelled " + text);
    }

    private static LoginQuestSnapshot sequentialSnapshot(int count) {
        List<LoginQuestSnapshot.Quest> quests = new ArrayList<>(count);
        for (int index = 1; index <= count; index++) {
            quests.add(quest(new UUID(0L, index), "Quest " + index, "Description " + index));
        }
        return new LoginQuestSnapshot(quests);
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

    private static final class ProbeScreen extends GuiScreenCanvasAdapter {
        ProbeScreen(PanelInteractionController controller) {
            super(MODEL, controller, CanvasAdapterListener.NO_OP);
        }

        ProbeScreen(CanvasAdapterListener listener) {
            super(MODEL, listener);
        }
    }
}
