package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GuiScreenCanvasAdapterTest {
    @Test
    void forwardsLifecycleDrawAndInputEventsInOrder() throws Exception {
        CanvasModel model = CanvasModel.of(List.of(new CanvasTextCommand(1, 2, "Quest", 0xFFFFFFFF)));
        List<String> events = new ArrayList<>();
        CanvasAdapterListener listener = new CanvasAdapterListener() {
            @Override
            public void onInit(CanvasModel value, int width, int height) {
                assertSame(model, value);
                events.add("init:" + width + "x" + height);
            }

            @Override
            public void onDraw(CanvasModel value, int mouseX, int mouseY, float partialTicks) {
                assertSame(model, value);
                events.add("draw:" + mouseX + ":" + mouseY);
            }

            @Override
            public boolean onKeyTyped(CanvasModel value, char character, int keyCode) {
                events.add("key:" + character + ":" + keyCode);
                return true;
            }

            @Override
            public boolean onMouseClicked(CanvasModel value, int mouseX, int mouseY, int button) {
                events.add("down:" + mouseX + ":" + mouseY + ":" + button);
                return true;
            }

            @Override
            public boolean onMouseReleased(CanvasModel value, int mouseX, int mouseY, int button) {
                events.add("up:" + mouseX + ":" + mouseY + ":" + button);
                return true;
            }

            @Override
            public boolean onMouseDragged(
                CanvasModel value, int mouseX, int mouseY, int button, long timeSinceLastClick
            ) {
                events.add("drag:" + mouseX + ":" + mouseY + ":" + button);
                return true;
            }

            @Override
            public void onUpdate(CanvasModel value) {
                events.add("update");
            }

            @Override
            public void onClose(CanvasModel value) {
                events.add("close");
            }
        };

        ProbeScreen screen = new ProbeScreen(model, listener);
        screen.initGui();
        screen.invokeKey('k', 42);
        screen.invokeMouseDown(10, 11, 0);
        screen.invokeMouseDrag(12, 13, 0, 7L);
        screen.invokeMouseUp(14, 15, 0);
        screen.updateScreen();
        screen.drawScreen(16, 17, 0.5F);
        screen.onGuiClosed();

        assertFalse(screen.doesGuiPauseGame());
        assertEquals(List.of(
            "init:" + screen.width + "x" + screen.height,
            "key:k:42",
            "down:10:11:0",
            "drag:12:13:0",
            "up:14:15:0",
            "update",
            "draw:16:17",
            "close"), events);
    }

    @Test
    void acceptsReplacementModelOnlyAsAnImmutableValue() {
        CanvasModel first = CanvasModel.empty();
        CanvasModel second = CanvasModel.of(List.of(new CanvasTextCommand(0, 0, "new", 0)));
        ProbeScreen screen = new ProbeScreen(first, CanvasAdapterListener.NO_OP);

        screen.setModel(second);

        assertSame(second, screen.model());
        assertTrue(screen.model().commands().get(0) instanceof CanvasTextCommand);
    }

    private static final class ProbeScreen extends GuiScreenCanvasAdapter {
        private ProbeScreen(CanvasModel model, CanvasAdapterListener listener) {
            super(model, listener);
        }

        private void invokeKey(char character, int keyCode) throws Exception {
            keyTyped(character, keyCode);
        }

        private void invokeMouseDown(int mouseX, int mouseY, int button) throws Exception {
            mouseClicked(mouseX, mouseY, button);
        }

        private void invokeMouseUp(int mouseX, int mouseY, int button) throws Exception {
            mouseMovedOrUp(mouseX, mouseY, button);
        }

        private void invokeMouseDrag(int mouseX, int mouseY, int button, long time)
            throws Exception {
            mouseClickMove(mouseX, mouseY, button, time);
        }
    }
}
