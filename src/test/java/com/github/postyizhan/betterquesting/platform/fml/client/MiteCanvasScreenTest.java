package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.PanelFocusModel;
import com.github.postyizhan.betterquesting.client.gui.PanelHistoryModel;
import com.github.postyizhan.betterquesting.client.gui.PanelHistorySnapshotAdapter;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionState;
import com.github.postyizhan.betterquesting.client.gui.PanelLayoutSnapshot;
import com.github.postyizhan.betterquesting.client.gui.QuestListCanvasModel;
import com.github.postyizhan.betterquesting.client.gui.QuestListQueryState;
import com.github.postyizhan.betterquesting.client.gui.QuestListScreenContent;
import com.github.postyizhan.betterquesting.client.gui.QuestListSearch;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.GuiScreen;
import org.junit.jupiter.api.Test;

class MiteCanvasScreenTest {
    private static final CanvasRect SCREEN = new CanvasRect(0, 0, 40, 30);

    /**
     * The controller clip is the whole screen here, so the chrome and the projection happen to
     * share a rectangle; this test only proves the projection wiring. That the chrome follows the
     * panel rectangle rather than the controller clip is pinned by
     * {@link #chromeFollowsThePanelRectangleInsteadOfTheControllerClip()}.
     */
    @Test
    void bridgeWiresTheControllerProjectionIntoTheRendererTarget() {
        CanvasModel input = CanvasModel.of(List.of(new CanvasTextCommand(99, 99, "input", 1)));
        CanvasModel canvas = CanvasModel.of(List.of(new CanvasTextCommand(2, 3, "published", 0xFFFFFFFF)));
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(SCREEN).canvas(canvas).build();
        PanelInteractionController controller = new PanelInteractionController(
            new PanelInteractionState(
                new PanelFocusModel(layout, List.of()),
                PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(2).push("home"))));
        RecordingTarget target = new RecordingTarget();

        MiteCanvasScreen screen = new MiteCanvasScreen(input, controller, target, SCREEN);
        screen.width = SCREEN.width();
        screen.height = SCREEN.height();
        emptyButtonList(screen);
        screen.initGui();
        screen.drawScreen(7, 8, 0.25F);

        assertSame(controller, screen.controller().orElseThrow());
        assertSame(target, screen.target());
        assertSame(controller.canvasModel(), screen.drawModel());
        assertEquals(List.of(
            "fill:0,0,40,30,#e0101010",
            "fill:0,0,40,1,#ff3c3c3c",
            "fill:0,29,40,1,#ff3c3c3c",
            "fill:0,0,1,30,#ff3c3c3c",
            "fill:39,0,1,30,#ff3c3c3c",
            "clip:0,0,40,30",
            "text:2,3,published",
            "endClip"), target.events);
    }

    @Test
    void chromeFollowsThePanelBoundsNotTheControllerClip() {
        CanvasRect panel = new CanvasRect(5, 5, 10, 10);
        CanvasModel canvas = CanvasModel.of(List.of(new CanvasTextCommand(2, 3, "published", 0xFFFFFFFF)));
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(SCREEN).canvas(canvas).build();
        PanelInteractionController controller = new PanelInteractionController(
            new PanelInteractionState(
                new PanelFocusModel(layout, List.of()),
                PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(2).push("home"))));
        RecordingTarget target = new RecordingTarget();
        MiteCanvasScreen screen = new MiteCanvasScreen(CanvasModel.empty(), controller, target, panel);

        screen.width = SCREEN.width();
        screen.height = SCREEN.height();
        emptyButtonList(screen);
        screen.initGui();
        screen.drawScreen(7, 8, 0.25F);

        assertEquals(List.of(
            "fill:5,5,10,10,#e0101010",
            "fill:5,5,10,1,#ff3c3c3c",
            "fill:5,14,10,1,#ff3c3c3c",
            "fill:5,5,1,10,#ff3c3c3c",
            "fill:14,5,1,10,#ff3c3c3c",
            "clip:0,0,40,30",
            "text:2,3,published",
            "endClip"), target.events);
    }

    @Test
    void screenWithoutPanelBoundsPaintsNoChromeButStillDrawsTheProjection() {
        CanvasModel canvas = CanvasModel.of(List.of(new CanvasTextCommand(2, 3, "published", 0xFFFFFFFF)));
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(SCREEN).canvas(canvas).build();
        PanelInteractionController controller = new PanelInteractionController(
            new PanelInteractionState(
                new PanelFocusModel(layout, List.of()),
                PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(2).push("home"))));
        RecordingTarget target = new RecordingTarget();
        MiteCanvasScreen screen = new MiteCanvasScreen(CanvasModel.empty(), controller, target);

        screen.width = SCREEN.width();
        screen.height = SCREEN.height();
        emptyButtonList(screen);
        screen.initGui();
        screen.drawScreen(7, 8, 0.25F);

        assertEquals(List.of(
            "clip:0,0,40,30",
            "text:2,3,published",
            "endClip"), target.events);
    }

    /**
     * The controller's published clip is the full screen ({@code 0,0,40,30}) while the screen was
     * built with a different panel rectangle ({@code 5,4,20,10}). The chrome must be painted into
     * the panel rectangle and only the content clip must follow the controller; painting the chrome
     * against the controller clip would produce a full-screen dark fill and a border on the screen
     * edges.
     */
    @Test
    void chromeFollowsThePanelRectangleInsteadOfTheControllerClip() {
        CanvasRect panelBounds = new CanvasRect(5, 4, 20, 10);
        CanvasModel canvas = CanvasModel.of(List.of(new CanvasTextCommand(2, 3, "published", 0xFFFFFFFF)));
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(SCREEN).canvas(canvas).build();
        PanelInteractionController controller = new PanelInteractionController(
            new PanelInteractionState(
                new PanelFocusModel(layout, List.of()),
                PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(2).push("home"))));
        RecordingTarget target = new RecordingTarget();

        MiteCanvasScreen screen = new MiteCanvasScreen(CanvasModel.empty(), controller, target, panelBounds);
        screen.width = SCREEN.width();
        screen.height = SCREEN.height();
        emptyButtonList(screen);
        screen.initGui();
        screen.drawScreen(7, 8, 0.25F);

        assertEquals(List.of(
            "fill:5,4,20,10,#e0101010",
            "fill:5,4,20,1,#ff3c3c3c",
            "fill:5,13,20,1,#ff3c3c3c",
            "fill:5,4,1,10,#ff3c3c3c",
            "fill:24,4,1,10,#ff3c3c3c",
            "clip:0,0,40,30",
            "text:2,3,published",
            "endClip"), target.events);
    }

    @Test
    void detachedScreenPaintsNoChromeAndOnlyDelegates() {
        CanvasModel input = CanvasModel.of(List.of(new CanvasTextCommand(99, 99, "input", 1)));
        PanelInteractionController controller = controller();
        RecordingTarget target = new RecordingTarget();

        MiteCanvasScreen screen = new MiteCanvasScreen(input, controller, target);
        screen.drawScreen(7, 8, 0.25F);

        assertEquals(List.of(), target.events);
    }

    @Test
    void productionBridgeUsesTheCommittedMiteTarget() {
        PanelInteractionController controller = controller();

        MiteCanvasScreen screen = new MiteCanvasScreen(CanvasModel.empty(), controller);

        assertTrue(screen.controller().isPresent());
        assertEquals(MiteCanvasDrawTarget.class, screen.target().getClass());
        assertNull(screen.queryState());
    }

    /**
     * A typed printable key must re-filter the canvas the controller projects, without closing the
     * screen: the title carries the bracketed query and the session is replaced. This calls
     * {@code keyTyped} directly — the real dispatch from a physical key through the 1.6.4 input
     * loop cannot be exercised in a headless JVM and is not verified by this test.
     */
    @Test
    void typedCharacterRefiltersTheProjectionAndKeepsTheScreenOpen() {
        CanvasRect panelBounds = new CanvasRect(5, 4, 20, 10);
        LoginQuestSnapshot snapshot = snapshot(
            quest(UUID.fromString("00000000-0000-0000-0000-000000000001"), "Quarry", "digs stone"),
            quest(UUID.fromString("00000000-0000-0000-0000-000000000002"), "Beta", "no match"));
        QuestListScreenContent content = QuestListScreenContent.of(snapshot, panelBounds);
        PanelInteractionController controller = new PanelInteractionController(content.state());
        QuestListQueryState initial = QuestListQueryState.of(snapshot, panelBounds);
        RecordingTarget target = new RecordingTarget();

        MiteCanvasScreen screen = new MiteCanvasScreen(
            content.canvas(), controller, target, panelBounds, initial);
        screen.width = SCREEN.width();
        screen.height = SCREEN.height();
        emptyButtonList(screen);
        screen.initGui();
        assertTrue(screen.controller().orElseThrow().isAttached());
        assertEquals("Quest Lines", textOf(screen.drawModel(), 0));

        screen.keyTyped('q', 16);

        assertEquals(QuestListSearch.of("q"), screen.queryState().query());
        List<String> texts = texts(screen.drawModel());
        assertEquals("Quest Lines [q] 1", texts.get(0));
        assertTrue(texts.contains("Quarry"));
        assertFalse(texts.contains("Beta"));
        assertEquals(QuestListCanvasModel.of(snapshot, QuestListSearch.of("q")).commands(),
            controller.state().focusModel().layout().canvas().commands());
        assertTrue(target.events.isEmpty(), "keyTyped must not draw");
    }

    /**
     * A backspace with nothing to delete is not a search edit: the session stays empty and the key
     * falls through to the platform. In a headless JVM {@code super.keyTyped} only reacts to
     * Escape, so the observable contract here is "no exception, no session change"; that a real
     * Backspace press reaches this path is a client-only observation.
     */
    @Test
    void backspaceOnEmptyQueryFallsThroughToThePlatform() {
        CanvasRect panelBounds = new CanvasRect(5, 4, 20, 10);
        LoginQuestSnapshot snapshot = snapshot(
            quest(UUID.fromString("00000000-0000-0000-0000-000000000001"), "Alpha", "a"));
        QuestListScreenContent content = QuestListScreenContent.of(snapshot, panelBounds);
        PanelInteractionController controller = new PanelInteractionController(content.state());
        QuestListQueryState initial = QuestListQueryState.of(snapshot, panelBounds);
        MiteCanvasScreen screen = new MiteCanvasScreen(
            content.canvas(), controller, new RecordingTarget(), panelBounds, initial);
        screen.width = SCREEN.width();
        screen.height = SCREEN.height();
        emptyButtonList(screen);
        screen.initGui();
        PanelInteractionState before = controller.state();

        screen.keyTyped('\b', 14);

        assertTrue(screen.queryState().query().isEmpty());
        assertSame(initial, screen.queryState());
        assertSame(before, controller.state());
    }

    @Test
    void typedCharacterOnDetachedControllerFallsThroughAndKeepsTheSession() {
        CanvasRect panelBounds = new CanvasRect(5, 4, 20, 10);
        LoginQuestSnapshot snapshot = snapshot(
            quest(UUID.fromString("00000000-0000-0000-0000-000000000001"), "Alpha", "a"));
        QuestListScreenContent content = QuestListScreenContent.of(snapshot, panelBounds);
        PanelInteractionController controller = new PanelInteractionController(content.state());
        QuestListQueryState initial = QuestListQueryState.of(snapshot, panelBounds);
        MiteCanvasScreen screen = new MiteCanvasScreen(
            content.canvas(), controller, new RecordingTarget(), panelBounds, initial);

        assertFalse(controller.isAttached());
        screen.keyTyped('q', 16);

        assertSame(initial, screen.queryState());
        assertFalse(controller.isAttached());
    }

    private static String textOf(CanvasModel canvas, int index) {
        return ((CanvasTextCommand) canvas.commands().get(index)).text();
    }

    private static List<String> texts(CanvasModel canvas) {
        List<String> texts = new ArrayList<>();
        for (var command : canvas.commands()) {
            if (command instanceof CanvasTextCommand text) {
                texts.add(text.text());
            }
        }
        return texts;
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

    private static PanelInteractionController controller() {
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(SCREEN).build();
        return new PanelInteractionController(new PanelInteractionState(
            new PanelFocusModel(layout, List.of()),
            PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(2).push("home"))));
    }

    private static void emptyButtonList(MiteCanvasScreen screen) {
        try {
            var field = GuiScreen.class.getDeclaredField("buttonList");
            field.setAccessible(true);
            field.set(screen, new ArrayList<>());
        } catch (ReflectiveOperationException inaccessible) {
            throw new AssertionError("headless screen setup failed", inaccessible);
        }
    }

    private static final class RecordingTarget implements CanvasDrawTarget {
        private final List<String> events = new ArrayList<>();

        @Override
        public void beginClip(int x, int y, int width, int height) {
            events.add("clip:" + x + "," + y + "," + width + "," + height);
        }

        @Override
        public void endClip() {
            events.add("endClip");
        }

        @Override
        public void fillRectangle(int x, int y, int width, int height, int argb) {
            events.add("fill:" + x + "," + y + "," + width + "," + height + ",#" + Integer.toHexString(argb));
        }

        @Override
        public void drawText(int x, int y, String text, int argb) {
            events.add("text:" + x + "," + y + "," + text);
        }
    }
}
