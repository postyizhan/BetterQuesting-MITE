package com.github.postyizhan.betterquesting.client.gui;

import java.util.List;

/**
 * Test helper that reduces canvas commands to geometry-free labels.
 *
 * <p>{@link PanelRenderProjection} publishes resolved screen draw coordinates while
 * {@link CanvasCommandComposition} only <em>selects</em> content-space commands, so the two can no
 * longer be compared command for command. Comparing labels still pins the part of the old assertion
 * that remains true — the projection publishes exactly the composition's selection, in the
 * composition's order — leaving the translated coordinates to be asserted literally.</p>
 */
final class CanvasCommandLabels {
    private CanvasCommandLabels() {
    }

    static List<String> of(List<? extends CanvasCommand> commands) {
        return commands.stream().map(CanvasCommandLabels::label).toList();
    }

    private static String label(CanvasCommand command) {
        if (command instanceof CanvasTextCommand textCommand) {
            return "text:" + textCommand.text() + ":#" + Integer.toHexString(textCommand.color());
        }
        if (command instanceof CanvasRectCommand rectangleCommand) {
            return "rect:#" + Integer.toHexString(rectangleCommand.color());
        }
        throw new AssertionError("unlabelled canvas command kind: " + command);
    }
}
