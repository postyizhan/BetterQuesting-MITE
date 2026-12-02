package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.ArrayList;
import java.util.List;
import net.minecraft.GuiScreen;
import org.junit.jupiter.api.Test;

class MiteCanvasScreenTest {
    private static final CanvasRect SCREEN = new CanvasRect(0, 0, 40, 30);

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

        MiteCanvasScreen screen = new MiteCanvasScreen(input, controller, target);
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
