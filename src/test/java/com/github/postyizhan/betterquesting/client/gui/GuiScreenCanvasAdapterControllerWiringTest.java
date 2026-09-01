package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Production wiring of {@link PanelInteractionController} into {@link GuiScreenCanvasAdapter}.
 *
 * <p>The adapter contract itself stays covered by {@code GuiScreenCanvasAdapterTest}; this class
 * only pins the controller-driven path: the lifecycle and input callbacks drive the controller, the
 * draw path hands the renderer the projection the controller published, unconsumed events still
 * fall back to the superclass, and null, stale, and invalid input fail closed.</p>
 */
class GuiScreenCanvasAdapterControllerWiringTest {
    private static final CanvasRect SCREEN = new CanvasRect(0, 0, 100, 80);
    private static final CanvasRect NARROW = new CanvasRect(0, 0, 2, 2);
    private static final CanvasTextCommand ROOT = new CanvasTextCommand(1, 1, "root", 1);
    private static final CanvasTextCommand DETAILS = new CanvasTextCommand(2, 2, "details", 2);
    private static final CanvasTextCommand OTHER = new CanvasTextCommand(2, 3, "other", 3);
    /**
     * {@link #OTHER} as the projection must publish it: its panel's viewport starts at screen x=20,
     * so the content anchor (2,3) resolves to the draw coordinate (22,3). {@link #ROOT} and
     * {@link #DETAILS} sit in panels whose viewport origin is (0,0) at scale 1, so their content and
     * draw coordinates coincide.
     */
    private static final CanvasTextCommand OTHER_ON_SCREEN = new CanvasTextCommand(22, 3, "other", 3);
    /** The character the platform reports alongside key code 1, kept as a plain scan-code value. */
    private static final char ESCAPE_CHARACTER = (char) 27;
    /** The screen's own input model, deliberately unrelated to what the controller publishes. */
    private static final CanvasModel INPUT = CanvasModel.of(
        List.of(new CanvasTextCommand(9, 9, "input", 9)));
    private static final CanvasModel REPLACEMENT = CanvasModel.of(
        List.of(new CanvasTextCommand(8, 8, "replacement", 8)));
    /**
     * One shared layout value: {@link CanvasModel} compares by identity, so a rebuilt non-empty
     * canvas would produce layouts that are structurally identical but never equal.
     */
    private static final PanelLayoutSnapshot LAYOUT = PanelLayoutSnapshot.builder(SCREEN)
        .canvas(CanvasModel.of(List.of(ROOT)))
        .addChild("details", new CanvasRect(0, 0, 20, 20), CanvasModel.of(List.of(DETAILS)))
        .addChild("other", new CanvasRect(20, 0, 20, 20), CanvasModel.of(List.of(OTHER)))
        .build();

    @Test
    void initDrivesTheControllerAndTheDrawPathReadsTheProjectionItPublished() {
        PanelInteractionController controller = new PanelInteractionController(state());
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = new ProbeScreen(INPUT, controller, renderer).resize(100, 80);

        assertEquals(Optional.of(controller), screen.controller());
        assertSame(INPUT, screen.model());
        assertSame(CanvasModel.empty(), screen.drawModel());

        screen.initGui();

        assertTrue(controller.isAttached());
        assertEquals(Optional.of(SCREEN), controller.clip());
        assertSame(controller.canvasModel(), screen.drawModel());
        assertEquals(List.of(ROOT, DETAILS, OTHER_ON_SCREEN), screen.drawModel().commands());
        // The composition still decides which commands reach the draw model and in what order; it
        // selects them in content space, so only the labels may be compared with it.
        assertEquals(
            CanvasCommandLabels.of(
                CanvasCommandComposition.composeAndClip(LAYOUT, SCREEN).commands()),
            CanvasCommandLabels.of(screen.drawModel().commands()));
        assertEquals(List.of("init:100x80"), renderer.events());
        assertSame(INPUT, renderer.lastModel());

        screen.drawScreen(5, 6, 0.25F);

        assertEquals(List.of("init:100x80", "draw:5:6"), renderer.events());
        assertSame(controller.canvasModel(), renderer.lastModel());
        assertEquals(List.of(ROOT, DETAILS, OTHER_ON_SCREEN), renderer.lastModel().commands());

        screen.updateScreen();
        assertEquals("update", renderer.lastEvent());
        assertSame(INPUT, renderer.lastModel());
    }

    @Test
    void resizeRepublishesTheProjectionAgainstTheNewScreenClip() {
        PanelInteractionController controller = new PanelInteractionController(state());
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = attached(controller, renderer);

        screen.resize(2, 2).initGui();

        assertEquals(Optional.of(NARROW), controller.clip());
        assertEquals(List.of(ROOT), screen.drawModel().commands());
        assertEquals(
            CanvasCommandLabels.of(
                CanvasCommandComposition.composeAndClip(LAYOUT, NARROW).commands()),
            CanvasCommandLabels.of(screen.drawModel().commands()));

        screen.drawScreen(0, 0, 0.0F);
        assertEquals(List.of(ROOT), renderer.lastModel().commands());
    }

    @Test
    void inputConsumedByTheControllerReachesNeitherTheRendererNorTheSuperclass() {
        PanelInteractionController controller = new PanelInteractionController(state());
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = attached(controller, renderer);
        int superReads = screen.superButtonListReads();

        screen.invokeMouseDown(5, 5, 0);

        assertEquals(Optional.of("details"), controller.state().focusModel().focusedNodeId());
        assertEquals(Optional.of("details"), controller.state().activationIntent().targetNodeId());
        assertEquals(List.of("init:100x80"), renderer.events());
        assertEquals(superReads, screen.superButtonListReads());

        screen.invokeKey('\t', PanelInteractionController.KEY_TAB);

        assertEquals(Optional.of("other"), controller.state().focusModel().focusedNodeId());
        assertEquals(List.of("init:100x80"), renderer.events());
        assertEquals(superReads, screen.superButtonListReads());
    }

    @Test
    void inputTheControllerLeavesUnconsumedFallsBackToTheRendererThenTheSuperclass() {
        PanelInteractionController controller = new PanelInteractionController(state());
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = attached(controller, renderer);
        PanelInteractionState idle = controller.state();

        // (50,50) is outside every child, so the controller resolves no focus target.
        int superReads = screen.superButtonListReads();
        screen.invokeMouseDown(50, 50, 0);

        assertSame(idle, controller.state());
        assertEquals("down:50:50:0", renderer.lastEvent());
        assertSame(INPUT, renderer.lastModel());
        assertEquals(superReads + 1, screen.superButtonListReads());

        screen.invokeMouseUp(3, 4, 0);
        assertEquals("up:3:4:0", renderer.lastEvent());
        screen.invokeMouseDrag(6, 7, 0, 11L);
        assertEquals("drag:6:7:0", renderer.lastEvent());

        // A renderer that consumes the event keeps the superclass out of the path.
        renderer.consumesInput(true);
        superReads = screen.superButtonListReads();
        screen.invokeMouseDown(50, 50, 0);

        assertEquals("down:50:50:0", renderer.lastEvent());
        assertEquals(superReads, screen.superButtonListReads());
        assertSame(idle, controller.state());
    }

    @Test
    void unconsumedKeysReachTheSuperclassKeyHandler() {
        PanelInteractionController controller = new PanelInteractionController(state());
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = attached(controller, renderer);
        PanelInteractionState idle = controller.state();

        // 42 is unmapped by the controller and ignored by GuiScreen.keyTyped, so it is observable
        // only as the renderer callback plus a silent superclass call.
        assertDoesNotThrow(() -> screen.invokeKey('q', 42));
        assertEquals("key:q:42", renderer.lastEvent());
        assertSame(idle, controller.state());

        // ESCAPE is unmapped by the controller too. GuiScreen.keyTyped dereferences its Minecraft
        // field for key code 1 (javap: getfield mc -> invokevirtual displayGuiScreen), and this
        // headless probe never received one, so the NPE is evidence the key reached the superclass.
        assertThrows(
            NullPointerException.class,
            () -> screen.invokeKey(ESCAPE_CHARACTER, PanelInteractionController.KEY_ESCAPE));
        assertEquals("key:" + ESCAPE_CHARACTER + ":1", renderer.lastEvent());
        assertSame(idle, controller.state());
    }

    @Test
    void closeDetachesTheControllerSoNothingIsDrawnAndLaterInputStillFallsBack() {
        PanelInteractionController controller = new PanelInteractionController(state());
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = attached(controller, renderer);
        screen.invokeMouseDown(5, 5, 0);

        screen.onGuiClosed();

        assertFalse(controller.isAttached());
        assertEquals("close", renderer.lastEvent());
        assertSame(INPUT, renderer.lastModel());
        assertSame(CanvasModel.empty(), screen.drawModel());
        assertEquals(PanelActivationIntent.none(), controller.state().activationIntent());
        assertEquals(Optional.empty(), controller.state().focusModel().focusedNodeId());

        screen.drawScreen(1, 2, 0.0F);
        assertSame(CanvasModel.empty(), renderer.lastModel());
        assertEquals(List.of(), renderer.lastModel().commands());

        PanelInteractionState detached = controller.state();
        int superReads = screen.superButtonListReads();
        assertDoesNotThrow(() -> screen.invokeMouseDown(5, 5, 0));

        assertSame(detached, controller.state());
        assertEquals("down:5:5:0", renderer.lastEvent());
        assertEquals(superReads + 1, screen.superButtonListReads());
    }

    @Test
    void nullStaleAndInvalidInputFailClosedInsteadOfThrowingFromACallback() {
        PanelInteractionController controller = new PanelInteractionController(state());
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = new ProbeScreen(INPUT, controller, renderer);

        // Default 0x0, then a degenerate and an out-of-bounds screen size.
        assertDoesNotThrow(screen::initGui);
        assertDoesNotThrow(screen.resize(0, 80)::initGui);
        assertDoesNotThrow(screen.resize(100, 0)::initGui);
        assertDoesNotThrow(screen.resize(-1, 80)::initGui);
        assertDoesNotThrow(screen.resize(100_000, 80)::initGui);

        assertFalse(controller.isAttached());
        assertSame(CanvasModel.empty(), screen.drawModel());

        // Input before a usable size fails closed in the controller and still falls back.
        int superReads = screen.superButtonListReads();
        assertDoesNotThrow(() -> screen.invokeMouseDown(5, 5, 0));
        assertEquals("down:5:5:0", renderer.lastEvent());
        assertEquals(superReads + 1, screen.superButtonListReads());

        assertDoesNotThrow(screen::drawScreen0);
        assertSame(CanvasModel.empty(), renderer.lastModel());
        assertDoesNotThrow(screen::onGuiClosed);

        screen.resize(100, 80).initGui();
        assertTrue(controller.isAttached());

        assertThrows(
            NullPointerException.class, () -> new ProbeScreen(INPUT, null, renderer));
        assertThrows(
            NullPointerException.class, () -> new ProbeScreen(null, controller, renderer));
        assertThrows(
            NullPointerException.class, () -> new ProbeScreen(INPUT, controller, null));
    }

    @Test
    void aControllerSuppliedThroughTheListenerSlotIsStillTheDrawnProjectionSource() {
        PanelInteractionController controller = new PanelInteractionController(state());
        CanvasAdapterListener asListener = controller;

        ProbeScreen screen = new ProbeScreen(INPUT, asListener).resize(100, 80);
        screen.initGui();

        assertEquals(Optional.of(controller), screen.controller());
        assertTrue(controller.isAttached());
        assertEquals(List.of(ROOT, DETAILS, OTHER_ON_SCREEN), screen.drawModel().commands());

        screen.invokeMouseDown(5, 5, 0);
        assertEquals(Optional.of("details"), controller.state().focusModel().focusedNodeId());
    }

    @Test
    void aScreenWithoutAControllerKeepsDrawingItsOwnInputModel() {
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = new ProbeScreen(INPUT, renderer).resize(100, 80);
        screen.initGui();

        assertEquals(Optional.empty(), screen.controller());
        assertSame(INPUT, screen.drawModel());

        screen.drawScreen(1, 2, 0.0F);
        assertSame(INPUT, renderer.lastModel());

        screen.setModel(REPLACEMENT);
        assertSame(REPLACEMENT, screen.drawModel());
        screen.drawScreen(1, 2, 0.0F);
        assertSame(REPLACEMENT, renderer.lastModel());
    }

    @Test
    void replacingTheInputModelDoesNotChangeWhatTheControllerPublishes() {
        PanelInteractionController controller = new PanelInteractionController(state());
        RecordingRenderer renderer = new RecordingRenderer();
        ProbeScreen screen = attached(controller, renderer);

        screen.setModel(REPLACEMENT);

        assertSame(REPLACEMENT, screen.model());
        assertSame(controller.canvasModel(), screen.drawModel());
        assertEquals(List.of(ROOT, DETAILS, OTHER_ON_SCREEN), screen.drawModel().commands());

        screen.updateScreen();
        assertSame(REPLACEMENT, renderer.lastModel());

        screen.drawScreen(1, 2, 0.0F);
        assertSame(controller.canvasModel(), renderer.lastModel());
    }

    private static ProbeScreen attached(
        PanelInteractionController controller, RecordingRenderer renderer
    ) {
        ProbeScreen screen = new ProbeScreen(INPUT, controller, renderer).resize(100, 80);
        screen.initGui();
        // Without this, a screen that never drove its controller would let the fall-back tests
        // below pass for the wrong reason: an unattached controller consumes nothing either.
        assertTrue(controller.isAttached(), "initGui must attach the controller");
        assertSame(controller.canvasModel(), screen.drawModel());
        return screen;
    }

    private static PanelInteractionState state() {
        return new PanelInteractionState(
            new PanelFocusModel(LAYOUT, List.of("details", "other")),
            PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(4).push("home")));
    }

    /** Records every callback plus the model identity it was handed. */
    private static final class RecordingRenderer implements CanvasAdapterListener {
        private final List<String> events = new ArrayList<>();
        private final List<CanvasModel> models = new ArrayList<>();
        private boolean consumesInput;

        @Override
        public void onInit(CanvasModel model, int width, int height) {
            record("init:" + width + "x" + height, model);
        }

        @Override
        public void onClose(CanvasModel model) {
            record("close", model);
        }

        @Override
        public void onUpdate(CanvasModel model) {
            record("update", model);
        }

        @Override
        public void onDraw(CanvasModel model, int mouseX, int mouseY, float partialTicks) {
            record("draw:" + mouseX + ":" + mouseY, model);
        }

        @Override
        public boolean onKeyTyped(CanvasModel model, char character, int keyCode) {
            record("key:" + character + ":" + keyCode, model);
            return consumesInput;
        }

        @Override
        public boolean onMouseClicked(CanvasModel model, int mouseX, int mouseY, int button) {
            record("down:" + mouseX + ":" + mouseY + ":" + button, model);
            return consumesInput;
        }

        @Override
        public boolean onMouseReleased(CanvasModel model, int mouseX, int mouseY, int button) {
            record("up:" + mouseX + ":" + mouseY + ":" + button, model);
            return consumesInput;
        }

        @Override
        public boolean onMouseDragged(
            CanvasModel model, int mouseX, int mouseY, int button, long timeSinceLastClick
        ) {
            record("drag:" + mouseX + ":" + mouseY + ":" + button, model);
            return consumesInput;
        }

        private void record(String event, CanvasModel model) {
            events.add(event);
            models.add(model);
        }

        private void consumesInput(boolean value) {
            this.consumesInput = value;
        }

        private List<String> events() {
            return List.copyOf(events);
        }

        private String lastEvent() {
            return events.get(events.size() - 1);
        }

        private CanvasModel lastModel() {
            return models.get(models.size() - 1);
        }
    }

    private static final class ProbeScreen extends GuiScreenCanvasAdapter {
        private final CountingButtonList probeButtonList = new CountingButtonList();

        private ProbeScreen(CanvasModel model, CanvasAdapterListener listener) {
            super(model, listener);
            buttonList = probeButtonList;
        }

        private ProbeScreen(
            CanvasModel model,
            PanelInteractionController controller,
            CanvasAdapterListener renderer
        ) {
            super(model, controller, renderer);
            buttonList = probeButtonList;
        }

        private ProbeScreen resize(int width, int height) {
            this.width = width;
            this.height = height;
            return this;
        }

        /** Counts the reads {@link net.minecraft.GuiScreen} performs on its own button list. */
        private int superButtonListReads() {
            return probeButtonList.reads;
        }

        private void drawScreen0() {
            drawScreen(0, 0, 0.0F);
        }

        private void invokeKey(char character, int keyCode) {
            keyTyped(character, keyCode);
        }

        private void invokeMouseDown(int mouseX, int mouseY, int button) {
            mouseClicked(mouseX, mouseY, button);
        }

        private void invokeMouseUp(int mouseX, int mouseY, int button) {
            mouseMovedOrUp(mouseX, mouseY, button);
        }

        private void invokeMouseDrag(int mouseX, int mouseY, int button, long time) {
            mouseClickMove(mouseX, mouseY, button, time);
        }
    }

    /**
     * Empty stand-in for the superclass button list. {@code GuiScreen.mouseClicked} and
     * {@code GuiScreen.drawScreen} both read {@code size()} before iterating, so counting those
     * reads is how this test observes that a call really reached the superclass.
     */
    private static final class CountingButtonList extends AbstractList<Object> {
        private int reads;

        @Override
        public int size() {
            reads++;
            return 0;
        }

        @Override
        public Object get(int index) {
            throw new IndexOutOfBoundsException(index);
        }
    }
}
