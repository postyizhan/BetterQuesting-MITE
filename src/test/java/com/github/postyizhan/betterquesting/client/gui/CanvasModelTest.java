package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CanvasModelTest {
    @Test
    void preservesCommandOrderAndDetachesTheInputList() {
        List<CanvasCommand> commands = new ArrayList<>();
        CanvasRectCommand rectangle = new CanvasRectCommand(
            new CanvasRect(0, 1, 20, 10), 0xFF112233);
        CanvasTextCommand text = new CanvasTextCommand(2, 3, "Quest", 0xFFFFFFFF);
        commands.add(rectangle);
        commands.add(text);

        CanvasModel model = CanvasModel.of(commands);
        commands.clear();

        assertEquals(List.of(rectangle, text), model.commands());
        assertThrows(UnsupportedOperationException.class, () -> model.commands().clear());
    }

    @Test
    void rejectsMalformedGeometryAndText() {
        assertThrows(NullPointerException.class, () -> new CanvasRectCommand(null, 0));
        assertThrows(IllegalArgumentException.class, () -> new CanvasRect(0, 0, -1, 1));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasRect(CanvasRect.MAX_COORDINATE + 1, 0, 1, 1));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasRect(CanvasRect.MAX_COORDINATE, 0, 1, 0));
        assertThrows(NullPointerException.class,
            () -> new CanvasTextCommand(0, 0, null, 0));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasTextCommand(0, 0, "", 0));
        assertThrows(IllegalArgumentException.class,
            () -> new CanvasTextCommand(0, 0, "x".repeat(CanvasTextCommand.MAX_TEXT_LENGTH + 1), 0));
    }

    @Test
    void rejectsAnOversizedCommandList() {
        List<CanvasCommand> commands = new ArrayList<>();
        for (int i = 0; i < CanvasModel.MAX_COMMANDS; i++) {
            commands.add(new CanvasTextCommand(i, i, "x", 0));
        }
        CanvasModel.of(commands);
        commands.add(new CanvasTextCommand(0, 0, "overflow", 0));

        assertThrows(IllegalArgumentException.class, () -> CanvasModel.of(commands));
    }
}
