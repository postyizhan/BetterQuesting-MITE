package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.List;

/**
 * Background and border for one canvas panel, expressed as plain {@link CanvasRectCommand}s.
 *
 * <p>This class is pure geometry: it selects no panel of its own and reads no controller state. The
 * caller hands it the panel rectangle (the clip a controller already published) and dispatches the
 * returned commands through the same {@link CanvasDrawTarget} the content goes to, so the chrome
 * lands in the same resolved coordinate space and is painted underneath the content.</p>
 *
 * <h2>Command order</h2>
 * <p>The order is fixed so a painter's-algorithm target gets the right result: the full-panel
 * background first, then the four one-unit borders in the order top, bottom, left, right. The left
 * and right borders run the full panel height and the top and bottom borders run the full panel
 * width, so the corners are covered twice; the border colour is opaque and the same for all four
 * sides, so the overlap is invisible.</p>
 *
 * <h2>Fail-closed and tiny panels</h2>
 * <p>{@code frame} never throws. A {@code null} panel or one with a non-positive width or height
 * yields an empty list rather than an exception or a negative-sized rectangle. A panel that is too
 * small to hold a border still gets its background: a border strip is emitted only when the strip
 * itself has positive area, which it always does for a positive-sized panel because every strip is
 * taken along a full edge and is one unit thick. The interior is never computed, so a 1x1 panel
 * produces its background plus four coincident one-unit strips and no rectangle with a zero or
 * negative extent can ever be produced.</p>
 */
public final class CanvasPanelChrome {
    /** Panel background: a dark fill at roughly 88% opacity. */
    public static final int BACKGROUND_COLOR = 0xE0101010;
    /** Panel border: an opaque dark grey, one unit thick on every side. */
    public static final int BORDER_COLOR = 0xFF3C3C3C;
    /** Thickness of every border strip, in canvas units. */
    public static final int BORDER_THICKNESS = 1;

    private CanvasPanelChrome() {
    }

    /**
     * Returns the chrome for {@code panel}: one background rectangle covering the whole panel,
     * followed by the top, bottom, left and right border strips, in that order.
     *
     * <p>Returns an empty list when {@code panel} is {@code null} or its width or height is not
     * positive. Every rectangle returned has a strictly positive width and height.</p>
     */
    public static List<CanvasRectCommand> frame(CanvasRect panel) {
        if (panel == null || panel.width() <= 0 || panel.height() <= 0) {
            return List.of();
        }
        List<CanvasRectCommand> commands = new ArrayList<>(5);
        int x = panel.x();
        int y = panel.y();
        int width = panel.width();
        int height = panel.height();
        commands.add(new CanvasRectCommand(panel, BACKGROUND_COLOR));
        commands.add(new CanvasRectCommand(new CanvasRect(x, y, width, BORDER_THICKNESS), BORDER_COLOR));
        commands.add(new CanvasRectCommand(
            new CanvasRect(x, y + height - BORDER_THICKNESS, width, BORDER_THICKNESS), BORDER_COLOR));
        commands.add(new CanvasRectCommand(
            new CanvasRect(x, y, BORDER_THICKNESS, height), BORDER_COLOR));
        commands.add(new CanvasRectCommand(
            new CanvasRect(x + width - BORDER_THICKNESS, y, BORDER_THICKNESS, height), BORDER_COLOR));
        return List.copyOf(commands);
    }
}
