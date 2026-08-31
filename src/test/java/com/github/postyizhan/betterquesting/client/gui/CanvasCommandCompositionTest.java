package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CanvasCommandCompositionTest {
    @Test
    void composesModelsInOrderAndDetachesMutableInputs() {
        CanvasRectCommand first = new CanvasRectCommand(new CanvasRect(0, 0, 2, 2), 1);
        CanvasTextCommand second = new CanvasTextCommand(3, 3, "second", 2);
        CanvasTextCommand third = new CanvasTextCommand(4, 4, "third", 3);
        List<CanvasModel> input = new ArrayList<>(List.of(
            CanvasModel.of(List.of(first, second)),
            CanvasModel.of(List.of(third))));

        CanvasCommandComposition composition = CanvasCommandComposition.compose(input);
        input.clear();

        assertEquals(List.of(first, second, third), composition.commands());
        assertEquals(List.of(first, second, third), composition.model().commands());
        assertThrows(UnsupportedOperationException.class, () -> composition.commands().clear());
        assertNotSame(composition.model(), CanvasModel.empty());
    }

    @Test
    void clipsRectanglesAndTextByFiniteHalfOpenGeometry() {
        CanvasRectCommand touching = new CanvasRectCommand(new CanvasRect(10, 2, 3, 3), 1);
        CanvasRectCommand overlapping = new CanvasRectCommand(new CanvasRect(9, 2, 3, 3), 2);
        CanvasRectCommand inside = new CanvasRectCommand(new CanvasRect(2, 3, 2, 2), 3);
        CanvasTextCommand anchorInside = new CanvasTextCommand(4, 4, "inside", 4);
        CanvasTextCommand anchorOnRightEdge = new CanvasTextCommand(10, 4, "edge", 5);
        CanvasTextCommand anchorOnBottomEdge = new CanvasTextCommand(4, 10, "edge", 6);
        CanvasModel source = CanvasModel.of(List.of(
            touching, anchorOnRightEdge, overlapping, anchorInside,
            inside, anchorOnBottomEdge));

        CanvasCommandComposition clipped = CanvasCommandComposition.of(source)
            .clippedTo(new CanvasRect(0, 0, 10, 10));

        assertEquals(List.of(overlapping, anchorInside, inside), clipped.commands());
        assertEquals(source.commands(), CanvasCommandComposition.of(source).commands());
        assertEquals(clipped.commands(), source.clippedTo(new CanvasRect(0, 0, 10, 10)).commands());
    }

    @Test
    void rejectsNullModelsInvalidClipsAndAggregateOverflow() {
        CanvasModel one = CanvasModel.of(List.of(new CanvasTextCommand(0, 0, "x", 0)));

        assertThrows(NullPointerException.class,
            () -> CanvasCommandComposition.compose((List<CanvasModel>) null));
        assertThrows(NullPointerException.class,
            () -> CanvasCommandComposition.compose(List.of(one, null)));
        assertThrows(NullPointerException.class,
            () -> CanvasCommandComposition.of(one).clippedTo(null));
        assertThrows(IllegalArgumentException.class,
            () -> CanvasCommandComposition.of(one).clippedTo(new CanvasRect(0, 0, 0, 10)));
        assertThrows(IllegalArgumentException.class,
            () -> CanvasCommandComposition.of(one).clippedTo(new CanvasRect(0, 0, 10, 0)));

        List<CanvasCommand> commands = new ArrayList<>();
        for (int i = 0; i < CanvasModel.MAX_COMMANDS; i++) {
            commands.add(new CanvasTextCommand(i, i, "x", 0));
        }
        CanvasModel full = CanvasModel.of(commands);
        assertThrows(IllegalArgumentException.class,
            () -> CanvasCommandComposition.compose(List.of(full, one)));
    }

    @Test
    void composesPanelCanvasAndChildrenInPaintOrder() {
        CanvasRect bounds = new CanvasRect(0, 0, 20, 20);
        CanvasTextCommand rootCommand = new CanvasTextCommand(1, 1, "root", 1);
        CanvasTextCommand childCommand = new CanvasTextCommand(2, 2, "child", 2);
        PanelLayoutSnapshot layout = PanelLayoutSnapshot.builder(bounds)
            .canvas(CanvasModel.of(List.of(rootCommand)))
            .addChild("child", new CanvasRect(0, 0, 10, 10), CanvasModel.of(List.of(childCommand)))
            .build();

        assertEquals(List.of(rootCommand, childCommand),
            CanvasCommandComposition.composeLayout(layout).commands());
        assertEquals(List.of(rootCommand, childCommand),
            CanvasCommandComposition.composeAndClip(layout, new CanvasRect(0, 0, 20, 20)).commands());
    }

    @Test
    void failsClosedWhenTransformedGeometryOverflows() {
        CanvasScrollTransform transform = new CanvasScrollTransform(
            new CanvasRect(16_383, 0, 1, 1),
            CanvasRect.MAX_DIMENSION,
            CanvasRect.MAX_DIMENSION,
            CanvasScrollTransform.MAX_SCALE);
        CanvasModel source = CanvasModel.of(List.of(
            new CanvasRectCommand(new CanvasRect(16_383, 0, 1, 1), 0)));

        assertEquals(List.of(), CanvasCommandComposition.of(source)
            .clippedTo(new CanvasRect(0, 0, 1, 1), transform).commands());
    }
}
