package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import com.github.postyizhan.betterquesting.client.gui.QuestListQueryState;
import com.github.postyizhan.betterquesting.client.gui.QuestListScreenContent;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.GuiScreen;
import org.junit.jupiter.api.Test;

/**
 * JVM-level coverage for {@link QuestListScreenOpener}. These tests only exercise the opener's
 * decisions — which snapshot is used, whether anything is opened, and which screen instance is
 * handed over. They do not claim the platform's real {@code displayGuiScreen} transition was
 * observed; that requires a graphical client session.
 */
class QuestListScreenOpenerTest {
    private static final CanvasRect BOUNDS = new CanvasRect(0, 0, 854, 480);
    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void noSnapshotOpensNothing() {
        RecordingBounds bounds = new RecordingBounds(BOUNDS);
        RecordingFactory screens = new RecordingFactory();
        RecordingSink sink = new RecordingSink();

        boolean opened = new QuestListScreenOpener(
            () -> Optional.empty(), bounds, screens, sink).open();

        assertFalse(opened);
        assertEquals(0, sink.opens);
        assertEquals(0, bounds.calls);
        assertEquals(0, screens.creates);
    }

    @Test
    void unusableViewportOpensNothing() {
        RecordingFactory screens = new RecordingFactory();
        RecordingSink sink = new RecordingSink();

        boolean opened = new QuestListScreenOpener(
            () -> Optional.of(snapshot(quest(FIRST, "Alpha", "a"))),
            () -> new CanvasRect(0, 0, 0, 0),
            screens,
            sink).open();

        assertFalse(opened);
        assertEquals(0, sink.opens);
        assertEquals(0, screens.creates);
    }

    @Test
    void nullViewportOpensNothing() {
        RecordingFactory screens = new RecordingFactory();
        RecordingSink sink = new RecordingSink();

        boolean opened = new QuestListScreenOpener(
            () -> Optional.of(snapshot(quest(FIRST, "Alpha", "a"))),
            () -> null,
            screens,
            sink).open();

        assertFalse(opened);
        assertEquals(0, sink.opens);
        assertEquals(0, screens.creates);
    }

    @Test
    void nullScreenFromFactoryOpensNothing() {
        RecordingFactory screens = new RecordingFactory(true);
        RecordingSink sink = new RecordingSink();

        boolean opened = new QuestListScreenOpener(
            () -> Optional.of(snapshot(quest(FIRST, "Alpha", "a"))),
            () -> BOUNDS,
            screens,
            sink).open();

        assertFalse(opened);
        assertEquals(0, sink.opens);
        assertEquals(1, screens.creates);
    }

    @Test
    void opensTheReadOnlyQuestListScreen() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "First description"));
        RecordingTarget target = new RecordingTarget();
        RecordingSink sink = new RecordingSink();

        boolean opened = new QuestListScreenOpener(
            () -> Optional.of(snapshot),
            () -> BOUNDS,
            (model, controller, panelBounds) -> new MiteCanvasScreen(model, controller, target, panelBounds),
            sink).open();

        assertTrue(opened);
        assertEquals(1, sink.opens);
        MiteCanvasScreen screen = assertInstanceOf(MiteCanvasScreen.class, sink.screen);
        assertEquals(
            QuestListScreenContent.of(snapshot, BOUNDS).canvas().commands(),
            screen.model().commands());
        assertTrue(screen.controller().isPresent());

        screen.width = BOUNDS.width();
        screen.height = BOUNDS.height();
        emptyButtonList(screen);
        screen.initGui();

        assertEquals(Optional.of(BOUNDS), screen.controller().orElseThrow().clip());
    }

    @Test
    void openHandsTheQuerySessionToTheScreenFactory() {
        LoginQuestSnapshot snapshot = snapshot(quest(FIRST, "Alpha", "First description"));
        QueryCapturingFactory screens = new QueryCapturingFactory();
        RecordingSink sink = new RecordingSink();

        boolean opened = new QuestListScreenOpener(
            () -> Optional.of(snapshot),
            () -> BOUNDS,
            screens,
            sink).open();

        assertTrue(opened);
        assertNotNull(screens.query);
        assertEquals(snapshot, screens.query.snapshot());
        assertEquals(BOUNDS, screens.query.bounds());
        assertTrue(screens.query.query().isEmpty());
        assertEquals(1, screens.creates);
        assertEquals(1, sink.opens);
        assertInstanceOf(MiteCanvasScreen.class, sink.screen);
    }

    @Test
    void boundsUnusableForQueryOpensNothing() {
        RecordingFactory screens = new RecordingFactory();
        RecordingSink sink = new RecordingSink();

        boolean opened = new QuestListScreenOpener(
            () -> Optional.of(snapshot(quest(FIRST, "Alpha", "a"))),
            () -> new CanvasRect(0, 0, 0, 100),
            screens,
            sink).open();

        assertFalse(opened);
        assertEquals(0, screens.creates);
        assertEquals(0, sink.opens);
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

    private static void emptyButtonList(GuiScreen screen) {
        try {
            var field = GuiScreen.class.getDeclaredField("buttonList");
            field.setAccessible(true);
            field.set(screen, new ArrayList<>());
        } catch (ReflectiveOperationException inaccessible) {
            throw new AssertionError("headless screen setup failed", inaccessible);
        }
    }

    private static final class RecordingBounds implements QuestListScreenOpener.BoundsSource {
        private final CanvasRect value;
        private int calls;

        private RecordingBounds(CanvasRect value) {
            this.value = value;
        }

        @Override
        public CanvasRect current() {
            calls++;
            return value;
        }
    }

    private static final class RecordingFactory implements QuestListScreenOpener.ScreenFactory {
        private final boolean nullScreen;
        private int creates;

        private RecordingFactory() {
            this(false);
        }

        private RecordingFactory(boolean nullScreen) {
            this.nullScreen = nullScreen;
        }

        @Override
        public GuiScreen create(
            CanvasModel model, PanelInteractionController controller, CanvasRect panelBounds
        ) {
            creates++;
            return nullScreen ? null : new MiteCanvasScreen(model, controller, panelBounds);
        }
    }

    private static final class QueryCapturingFactory implements QuestListScreenOpener.ScreenFactory {
        private int creates;
        private QuestListQueryState query;

        @Override
        public GuiScreen create(
            CanvasModel model, PanelInteractionController controller, CanvasRect panelBounds,
            QuestListQueryState query
        ) {
            creates++;
            this.query = query;
            return new MiteCanvasScreen(model, controller, panelBounds);
        }

        @Override
        public GuiScreen create(
            CanvasModel model, PanelInteractionController controller, CanvasRect panelBounds
        ) {
            throw new AssertionError("open() must use the 4-argument create(model, controller, panelBounds, query)");
        }
    }

    private static final class RecordingSink implements QuestListScreenOpener.ScreenSink {
        private int opens;
        private GuiScreen screen;

        @Override
        public void open(GuiScreen screen) {
            opens++;
            this.screen = screen;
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
            events.add("fill:" + x + "," + y + "," + width + "," + height);
        }

        @Override
        public void drawText(int x, int y, String text, int argb) {
            events.add("text:" + x + "," + y + "," + text);
        }
    }
}
