package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@link CanvasPanelChrome} turns one panel rectangle into a background plus four border strips.
 *
 * <p>These tests pin the command count, order, coordinates and colours, and the fail-closed rules:
 * a null or non-positive panel yields an empty list, and no panel - however small - can produce a
 * rectangle with a non-positive extent.</p>
 */
class CanvasPanelChromeTest {
    private static final CanvasRect PANEL = new CanvasRect(10, 20, 100, 50);

    @Test
    void framesARegularPanelAsBackgroundPlusFourBorders() {
        List<CanvasRectCommand> commands = CanvasPanelChrome.frame(PANEL);

        assertEquals(5, commands.size());
        assertEquals(new CanvasRectCommand(new CanvasRect(10, 20, 100, 50), CanvasPanelChrome.BACKGROUND_COLOR),
            commands.get(0));
        assertEquals(new CanvasRectCommand(new CanvasRect(10, 20, 100, 1), CanvasPanelChrome.BORDER_COLOR),
            commands.get(1));
        assertEquals(new CanvasRectCommand(new CanvasRect(10, 69, 100, 1), CanvasPanelChrome.BORDER_COLOR),
            commands.get(2));
        assertEquals(new CanvasRectCommand(new CanvasRect(10, 20, 1, 50), CanvasPanelChrome.BORDER_COLOR),
            commands.get(3));
        assertEquals(new CanvasRectCommand(new CanvasRect(109, 20, 1, 50), CanvasPanelChrome.BORDER_COLOR),
            commands.get(4));
    }

    @Test
    void backgroundComesFirstAndBordersFollowInTopBottomLeftRightOrder() {
        List<CanvasRectCommand> commands = CanvasPanelChrome.frame(PANEL);

        assertEquals(CanvasPanelChrome.BACKGROUND_COLOR, commands.get(0).color());
        assertEquals(PANEL, commands.get(0).rectangle());
        for (int i = 1; i < commands.size(); i++) {
            assertEquals(CanvasPanelChrome.BORDER_COLOR, commands.get(i).color());
        }
        assertEquals(20, commands.get(1).rectangle().y());
        assertEquals(69, commands.get(2).rectangle().y());
        assertEquals(10, commands.get(3).rectangle().x());
        assertEquals(109, commands.get(4).rectangle().x());
    }

    @Test
    void exposesTheCommittedColours() {
        assertEquals(0xE0101010, CanvasPanelChrome.BACKGROUND_COLOR);
        assertEquals(0xFF3C3C3C, CanvasPanelChrome.BORDER_COLOR);
    }

    @Test
    void returnsAnEmptyListForNullOrNonPositivePanels() {
        assertEquals(List.of(), assertDoesNotThrow(() -> CanvasPanelChrome.frame(null)));
        assertEquals(List.of(), CanvasPanelChrome.frame(new CanvasRect(0, 0, 0, 10)));
        assertEquals(List.of(), CanvasPanelChrome.frame(new CanvasRect(0, 0, 10, 0)));
        assertEquals(List.of(), CanvasPanelChrome.frame(new CanvasRect(0, 0, 0, 0)));
    }

    @Test
    void tinyPanelsNeverProduceANonPositiveRectangle() {
        List<CanvasRect> tiny = List.of(
            new CanvasRect(0, 0, 1, 1),
            new CanvasRect(0, 0, 2, 2),
            new CanvasRect(0, 0, 3, 1),
            new CanvasRect(0, 0, 1, 3),
            new CanvasRect(5, 7, 1, 1));

        for (CanvasRect panel : tiny) {
            List<CanvasRectCommand> commands = assertDoesNotThrow(() -> CanvasPanelChrome.frame(panel));
            assertEquals(5, commands.size(), panel.toString());
            for (CanvasRectCommand command : commands) {
                assertTrue(command.rectangle().width() > 0, panel + " -> " + command.rectangle());
                assertTrue(command.rectangle().height() > 0, panel + " -> " + command.rectangle());
            }
            assertEquals(panel, commands.get(0).rectangle());
        }
    }

    @Test
    void everyBorderStripStaysInsideThePanel() {
        for (CanvasRectCommand command : CanvasPanelChrome.frame(PANEL)) {
            CanvasRect rectangle = command.rectangle();
            assertTrue(rectangle.x() >= PANEL.x());
            assertTrue(rectangle.y() >= PANEL.y());
            assertTrue(rectangle.x() + rectangle.width() <= PANEL.x() + PANEL.width());
            assertTrue(rectangle.y() + rectangle.height() <= PANEL.y() + PANEL.height());
        }
    }
}
