package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The logical draw seam: {@link CanvasRenderAdapter} dispatching a {@link CanvasModel} onto
 * {@link CanvasDrawTarget} in exact command order.
 *
 * <p>Command selection and clipping stay owned by {@link CanvasCommandComposition}; these tests pin
 * that the adapter re-uses it rather than re-deriving visibility, that one balanced clip scope wraps
 * the visible commands, and that null and invalid input draw nothing instead of throwing.</p>
 */
class CanvasRenderAdapterTest {
    private static final int OPAQUE_RED = 0xFFFF0000;
    private static final int HALF_BLUE = 0x800000FF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final CanvasRect CLIP = new CanvasRect(0, 0, 40, 30);

    @Test
    void dispatchesEveryCommandKindInExactCommandOrder() {
        RecordingCanvasDrawTarget target = new RecordingCanvasDrawTarget();
        CanvasModel model = CanvasModel.builder()
            .addRectangle(new CanvasRect(1, 2, 10, 8), OPAQUE_RED)
            .addText(3, 4, "quest", WHITE)
            .addRectangle(new CanvasRect(5, 6, 4, 4), HALF_BLUE)
            .addRectangle(new CanvasRect(7, 8, 0, 5), WHITE)
            .addText(9, 10, "line", HALF_BLUE)
            .build();

        int dispatched = new CanvasRenderAdapter(target).draw(model);

        assertEquals(4, dispatched);
        assertEquals(List.of(
            "fill:1,2,10,8,#FFFF0000",
            "text:3,4,'quest',#FFFFFFFF",
            "fill:5,6,4,4,#800000FF",
            "text:9,10,'line',#800000FF"), target.events());
        assertEquals(0, target.clipScopes());
        assertEquals(0, target.openClips());
    }

    @Test
    void appliesOneBalancedClipScopeAroundExactlyTheVisibleCommands() {
        RecordingCanvasDrawTarget target = new RecordingCanvasDrawTarget();
        CanvasModel model = CanvasModel.builder()
            .addRectangle(new CanvasRect(2, 2, 6, 6), OPAQUE_RED)
            .addText(100, 100, "offscreen", WHITE)
            .addRectangle(new CanvasRect(200, 200, 5, 5), WHITE)
            .addText(4, 5, "visible", HALF_BLUE)
            .build();

        int dispatched = new CanvasRenderAdapter(target).draw(model, CLIP);

        assertEquals(2, dispatched);
        assertEquals(List.of(
            "clip:0,0,40,30",
            "fill:2,2,6,6,#FFFF0000",
            "text:4,5,'visible',#800000FF",
            "endClip"), target.events());
        assertEquals(1, target.clipScopes());
        assertEquals(0, target.openClips());
        assertEquals(
            CanvasCommandComposition.of(model).clippedTo(CLIP).size(), dispatched);
    }

    @Test
    void drawsNothingAndOpensNoClipScopeWhenEverythingIsClippedAway() {
        RecordingCanvasDrawTarget target = new RecordingCanvasDrawTarget();
        CanvasModel model = CanvasModel.builder()
            .addRectangle(new CanvasRect(500, 500, 5, 5), OPAQUE_RED)
            .addText(600, 600, "far", WHITE)
            .build();

        assertEquals(0, new CanvasRenderAdapter(target).draw(model, new CanvasRect(0, 0, 1, 1)));
        assertEquals(List.of(), target.events());
        assertEquals(0, target.clipScopes());
    }

    @Test
    void failsClosedForNullAndInvalidInputWithoutThrowingFromADrawPath() {
        RecordingCanvasDrawTarget target = new RecordingCanvasDrawTarget();
        CanvasRenderAdapter adapter = new CanvasRenderAdapter(target);
        CanvasModel model = CanvasModel.builder()
            .addRectangle(new CanvasRect(1, 1, 4, 4), OPAQUE_RED)
            .build();

        assertEquals(0, assertDoesNotThrow(() -> adapter.draw(null)));
        assertEquals(0, assertDoesNotThrow(() -> adapter.draw(null, CLIP)));
        assertEquals(0, assertDoesNotThrow(() -> adapter.draw(model, null)));
        // Degenerate clips are rejected by the composition; the draw path must absorb that.
        assertEquals(0, assertDoesNotThrow(() -> adapter.draw(model, new CanvasRect(0, 0, 0, 30))));
        assertEquals(0, assertDoesNotThrow(() -> adapter.draw(model, new CanvasRect(0, 0, 40, 0))));
        assertEquals(0, assertDoesNotThrow(() -> adapter.draw(CanvasModel.empty())));
        assertEquals(0, assertDoesNotThrow(() -> adapter.draw(CanvasModel.empty(), CLIP)));
        assertDoesNotThrow(() -> adapter.onDraw(null, 0, 0, 0.0F));

        assertEquals(List.of(), target.events());
        assertEquals(0, target.clipScopes());
        assertEquals(0, target.openClips());

        // A missing target is a wiring error, not a draw-time input, so it is rejected eagerly.
        assertThrows(NullPointerException.class, () -> new CanvasRenderAdapter(null));
        assertThrows(
            NullPointerException.class,
            () -> new CanvasRenderAdapter(target, (PanelInteractionController) null));
        assertSame(target, adapter.target());
        assertEquals(Optional.empty(), adapter.controller());
    }

    @Test
    void closesTheClipScopeWhenAPrimitiveFailsSoNoScissorLeaks() {
        RecordingCanvasDrawTarget target = new RecordingCanvasDrawTarget();
        CanvasModel model = CanvasModel.builder()
            .addRectangle(new CanvasRect(1, 1, 4, 4), OPAQUE_RED)
            .addText(2, 2, "after", WHITE)
            .build();
        target.failNextPrimitive(new IllegalStateException("platform fill failed"));

        assertThrows(
            IllegalStateException.class, () -> new CanvasRenderAdapter(target).draw(model, CLIP));

        assertEquals(List.of("clip:0,0,40,30", "fill:1,1,4,4,#FFFF0000", "endClip"), target.events());
        assertEquals(1, target.clipScopes());
        assertEquals(0, target.openClips());
    }

    @Test
    void drawsTheControllerPublishedProjectionThroughTheScreenAdapter() {
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(new CanvasRect(0, 0, 100, 80))
            .canvas(CanvasModel.builder()
                .addRectangle(new CanvasRect(0, 0, 100, 80), HALF_BLUE)
                .addText(1, 1, "root", WHITE)
                .build())
            .addChild(
                "details",
                new CanvasRect(0, 0, 20, 20),
                CanvasModel.builder().addText(2, 2, "details", OPAQUE_RED).build())
            .build();
        PanelInteractionController controller = new PanelInteractionController(
            new PanelInteractionState(
                new PanelFocusModel(layout, List.of("details")),
                PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(4).push("home"))));
        RecordingCanvasDrawTarget target = new RecordingCanvasDrawTarget();
        CanvasRenderAdapter renderer = new CanvasRenderAdapter(target, controller);
        ProbeScreen screen = new ProbeScreen(CanvasModel.empty(), controller, renderer);

        // Detached: the draw path must stay silent rather than draw an unclipped or stale model.
        assertDoesNotThrow(() -> screen.drawScreen(0, 0, 0.0F));
        assertEquals(List.of(), target.events());

        screen.resize(100, 80).initGui();
        assertTrue(controller.isAttached());
        screen.drawScreen(5, 6, 0.25F);

        assertEquals(Optional.of(controller), renderer.controller());
        assertEquals(List.of(
            "clip:0,0,100,80",
            "fill:0,0,100,80,#800000FF",
            "text:1,1,'root',#FFFFFFFF",
            "text:2,2,'details',#FFFF0000",
            "endClip"), target.events());
        assertEquals(1, target.clipScopes());
        assertEquals(0, target.openClips());
        // The dispatched order is exactly what the projection published, not a re-derivation.
        assertEquals(controller.projection().commands(), controller.canvasModel().commands());

        screen.onGuiClosed();
        assertFalse(controller.isAttached());
        assertDoesNotThrow(() -> screen.drawScreen(1, 2, 0.0F));
        assertEquals(1, target.clipScopes());
    }

    @Test
    void dispatchesTheProjectsPublishedCommandsVerbatimAtTheHalfOpenEdge() {
        CanvasRect bounds = new CanvasRect(0, 0, 100, 80);
        // (83,66) at scale 1.2 resolves to (99.6,79.2): inside the half-open clip when selected in
        // content space, but it rounds to (100,79) and x=100 is the first column outside the clip.
        // The projection publishes it deliberately; the wired adapter must draw exactly that.
        CanvasTextCommand edgeText = new CanvasTextCommand(83, 66, "edge", WHITE);
        CanvasScrollTransform zoomed = CanvasScrollTransform.of(bounds, 200, 200, 1.2);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(bounds)
            .addChild("zoomed", bounds, CanvasModel.of(List.of(edgeText)), zoomed)
            .build();
        PanelInteractionController controller = new PanelInteractionController(
            new PanelInteractionState(
                new PanelFocusModel(layout, List.of("zoomed")),
                PanelHistorySnapshotAdapter.from(PanelHistoryModel.of(4).push("home"))));
        RecordingCanvasDrawTarget target = new RecordingCanvasDrawTarget();
        CanvasRenderAdapter renderer = new CanvasRenderAdapter(target, controller);
        ProbeScreen screen = new ProbeScreen(CanvasModel.empty(), controller, renderer);

        screen.resize(100, 80).initGui();
        renderer.onDraw(CanvasModel.empty(), 0, 0, 0.0F);

        assertEquals(List.of(new CanvasTextCommand(100, 79, "edge", WHITE)),
            controller.projection().commands());
        assertEquals(List.of(
            "clip:0,0,100,80",
            "text:100,79,'edge',#FFFFFFFF",
            "endClip"), target.events());

        // The raw-model entry still applies anchor containment: a resolved-space model handed to it
        // is filtered exactly as before, so the two paths stay deliberately distinct.
        RecordingCanvasDrawTarget rawTarget = new RecordingCanvasDrawTarget();
        assertEquals(0, new CanvasRenderAdapter(rawTarget).draw(
            CanvasModel.of(List.of(new CanvasTextCommand(100, 79, "edge", WHITE))), bounds));
        assertEquals(List.of(), rawTarget.events());
    }

    @Test
    void theDrawSeamKeepsNoPlatformRenderingDependency() throws IOException {
        List<String> forbidden = List.of(
            "net." + "minecraft", "org." + "lwjgl", "GL" + "11", "Tessellator", "Font" + "Renderer");
        Path seamRoot = Path.of("src/main/java/com/github/postyizhan/betterquesting/client/gui");
        List<Path> seamFiles = List.of(
            seamRoot.resolve("CanvasDrawTarget.java"), seamRoot.resolve("CanvasRenderAdapter.java"));

        for (Path file : seamFiles) {
            assertTrue(Files.isRegularFile(file), file::toString);
            String source = Files.readString(file);
            for (String token : forbidden) {
                assertFalse(source.contains(token), file + " must not reference " + token);
            }
        }

        // Stronger standing invariant: the screen bridge remains the only platform-touching file
        // in client/gui, so no later seam can quietly widen that surface.
        try (Stream<Path> files = Files.walk(seamRoot)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                if (file.getFileName().toString().equals("GuiScreenCanvasAdapter.java")) {
                    continue;
                }
                String source = Files.readString(file);
                for (String token : forbidden) {
                    assertFalse(source.contains(token), file + " must not reference " + token);
                }
            }
        }
    }

    private static final class ProbeScreen extends GuiScreenCanvasAdapter {
        private ProbeScreen(
            CanvasModel model, PanelInteractionController controller, CanvasAdapterListener renderer
        ) {
            super(model, controller, renderer);
            buttonList = new EmptyButtonList();
        }

        private ProbeScreen resize(int width, int height) {
            this.width = width;
            this.height = height;
            return this;
        }
    }

    /** Empty stand-in for the superclass button list, which its draw path reads before iterating. */
    private static final class EmptyButtonList extends AbstractList<Object> {
        @Override
        public int size() {
            return 0;
        }

        @Override
        public Object get(int index) {
            throw new IndexOutOfBoundsException(index);
        }
    }
}
