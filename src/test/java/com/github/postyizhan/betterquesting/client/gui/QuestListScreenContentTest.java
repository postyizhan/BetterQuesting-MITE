package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestListScreenContentTest {
    private static final CanvasRect BOUNDS = new CanvasRect(0, 0, 854, 480);
    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void buildsAnIdleRootPanelWhoseCanvasIsTheQuestListModel() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "First description"));

        QuestListScreenContent content = QuestListScreenContent.of(snapshot, BOUNDS);

        assertEquals(BOUNDS, content.layout().bounds());
        assertEquals(QuestListCanvasModel.of(snapshot).commands(), content.canvas().commands());
        assertEquals(List.of(), content.layout().children());
        assertEquals(BOUNDS, content.layout().transform().viewport());
        assertEquals(BOUNDS.width(), content.layout().transform().contentWidth());
        assertEquals(1.0, content.layout().transform().scale());
        assertEquals(0.0, content.layout().transform().scrollX());
        assertEquals(0.0, content.layout().transform().scrollY());
    }

    @Test
    void theInitialStateIsBlurredIdleAndRootedAtTheQuestListPanel() {
        QuestListScreenContent content = QuestListScreenContent.of(
            snapshot(quest(FIRST, "Alpha", "a")), BOUNDS);
        PanelInteractionState state = content.state();

        assertFalse(state.focusModel().isFocused());
        assertEquals(List.of(), state.focusModel().focusableNodeIds());
        assertTrue(state.activationIntent().isNone());
        assertTrue(state.navigationModel().isIdle());
        assertEquals(QuestListCanvasModel.PANEL_ID, state.navigationModel().currentPanelId());
        assertEquals(QuestListCanvasModel.PANEL_ID,
            state.historySnapshot().currentPanel().orElseThrow());
        assertFalse(state.historySnapshot().canBack());
        assertFalse(state.historySnapshot().canForward());
    }

    @Test
    void contentTallerThanTheViewportBecomesScrollableWhileShortContentDoesNot() {
        LoginQuestSnapshot tall = sequentialSnapshot(QuestListCanvasModel.MAX_VISIBLE_QUESTS + 6);

        CanvasScrollTransform tallTransform =
            QuestListScreenContent.of(tall, BOUNDS).layout().transform();
        CanvasScrollTransform shortTransform = QuestListScreenContent
            .of(snapshot(quest(FIRST, "Alpha", "a")), BOUNDS).layout().transform();

        assertEquals(QuestListCanvasModel.contentHeight(tall), tallTransform.contentHeight());
        assertEquals(2412.0, tallTransform.maxScrollY());
        assertEquals(BOUNDS.height(), shortTransform.contentHeight());
        assertEquals(0.0, shortTransform.maxScrollY());
    }

    @Test
    void aNullSnapshotStillProducesAUsableEmptyLabelledPanel() {
        QuestListScreenContent content = QuestListScreenContent.of(null, BOUNDS);

        assertEquals(QuestListCanvasModel.of(null).commands(), content.canvas().commands());
        assertEquals(QuestListCanvasModel.PANEL_ID,
            content.state().historySnapshot().currentPanel().orElseThrow());
    }

    @Test
    void invalidBoundsFailClosedThroughTryOfAndAreRejectedByOf() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "a"));

        assertThrows(NullPointerException.class,
            () -> QuestListScreenContent.of(snapshot, null));
        assertThrows(IllegalArgumentException.class,
            () -> QuestListScreenContent.of(snapshot, new CanvasRect(0, 0, 0, 480)));
        assertTrue(QuestListScreenContent.tryOf(snapshot, null).isEmpty());
        assertTrue(QuestListScreenContent.tryOf(snapshot, new CanvasRect(0, 0, 854, 0)).isEmpty());
        assertTrue(QuestListScreenContent.tryOf(snapshot, BOUNDS).isPresent());
    }

    @Test
    void theStateDrivesAControllerThatPublishesExactlyTheQuestListCommands() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "First description"));
        QuestListScreenContent content = QuestListScreenContent.of(snapshot, BOUNDS);
        PanelInteractionController controller = new PanelInteractionController(content.state());

        assertTrue(controller.projection().isEmpty());
        controller.onInit(content.canvas(), BOUNDS.width(), BOUNDS.height());

        assertTrue(controller.isAttached());
        assertEquals(content.canvas().commands(), controller.canvasModel().commands());
    }

    private static LoginQuestSnapshot snapshot(LoginQuestSnapshot.Quest... quests) {
        return new LoginQuestSnapshot(List.of(quests));
    }

    private static LoginQuestSnapshot sequentialSnapshot(int count) {
        List<LoginQuestSnapshot.Quest> quests = new ArrayList<>(count);
        for (int index = 1; index <= count; index++) {
            quests.add(quest(new UUID(0L, index), "Quest " + index, "Description " + index));
        }
        return new LoginQuestSnapshot(quests);
    }

    private static LoginQuestSnapshot.Quest quest(UUID questId, String name, String description) {
        return new LoginQuestSnapshot.Quest(
            questId, name, description, EnumQuestVisibility.NORMAL,
            EnumLogic.AND, EnumLogic.AND, -1, true, false, false, false,
            false, false, false, false, true, List.of());
    }
}
