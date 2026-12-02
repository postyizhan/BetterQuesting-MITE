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
 * <h2>Theming</h2>
 * <p>Colours and border thickness come from a {@link QuestListTheme}. The zero-argument
 * {@link #frame(CanvasRect)} is exactly {@link #frame(CanvasRect, QuestListTheme)} with
 * {@link QuestListTheme#DEFAULT}, so it keeps producing the legacy {@link #BACKGROUND_COLOR},
 * {@link #BORDER_COLOR} and {@link #BORDER_THICKNESS}. A {@code null} theme is treated as
 * {@link QuestListTheme#DEFAULT} rather than rejected, so a missing theme never throws.</p>
 *
 * <h2>Fail-closed and tiny panels</h2>
 * <p>{@code frame} never throws. A {@code null} panel or one with a non-positive width or height
 * yields an empty list rather than an exception or a negative-sized rectangle. A panel that is too
 * small to hold a border still gets its background: a border strip is emitted only when the strip
 * itself has positive area, which it always does for a positive-sized panel because every strip is
 * taken along a full edge and is as thick as the theme's border thickness. The interior is never
 * computed, so a 1x1 panel still only produces positive-area strips (thickness is the theme
 * value; each strip is taken along a full edge, thickness 1 is no longer assumed) and no
 * rectangle with a zero or negative extent can ever be produced.</p>
 */
public final class CanvasPanelChrome {
    /**
     * Panel background: a dark fill at roughly 88% opacity. Same value as
     * {@link QuestListTheme#DEFAULT}; kept as a compile-time constant for existing callers.
     */
    public static final int BACKGROUND_COLOR = 0xE0101010;
    /**
     * Panel border: an opaque dark grey. Same value as {@link QuestListTheme#DEFAULT}; kept as a
     * compile-time constant for existing callers.
     */
    public static final int BORDER_COLOR = 0xFF3C3C3C;
    /**
     * Thickness of every border strip, in canvas units. Same value as
     * {@link QuestListTheme#DEFAULT}; kept as a compile-time constant for existing callers.
     */
    public static final int BORDER_THICKNESS = 1;

    private CanvasPanelChrome() {
    }

    /**
     * Returns the chrome for {@code panel} under the {@link QuestListTheme#DEFAULT} theme: one
     * background rectangle covering the whole panel, followed by the top, bottom, left and right
     * border strips, in that order.
     *
     * <p>Returns an empty list when {@code panel} is {@code null} or its width or height is not
     * positive. Every rectangle returned has a strictly positive width and height.</p>
     */
    public static List<CanvasRectCommand> frame(CanvasRect panel) {
        return frame(panel, QuestListTheme.DEFAULT);
    }

    /**
     * Returns the chrome for {@code panel} under {@code theme}: one background rectangle covering
     * the whole panel, followed by the top, bottom, left and right border strips, in that order.
     * Colours and border thickness are taken from {@code theme}; a {@code null} theme is treated as
     * {@link QuestListTheme#DEFAULT}.
     *
     * <p>Returns an empty list when {@code panel} is {@code null} or its width or height is not
     * positive. Every rectangle returned has a strictly positive width and height.</p>
     */
    public static List<CanvasRectCommand> frame(CanvasRect panel, QuestListTheme theme) {
        if (panel == null || panel.width() <= 0 || panel.height() <= 0) {
            return List.of();
        }
        QuestListTheme resolved = theme == null ? QuestListTheme.DEFAULT : theme;
        int thickness = resolved.borderThickness();
        List<CanvasRectCommand> commands = new ArrayList<>(5);
        int x = panel.x();
        int y = panel.y();
        int width = panel.width();
        int height = panel.height();
        commands.add(new CanvasRectCommand(panel, resolved.background()));
        commands.add(new CanvasRectCommand(new CanvasRect(x, y, width, thickness), resolved.border()));
        commands.add(new CanvasRectCommand(
            new CanvasRect(x, y + height - thickness, width, thickness), resolved.border()));
        commands.add(new CanvasRectCommand(
            new CanvasRect(x, y, thickness, height), resolved.border()));
        commands.add(new CanvasRectCommand(
            new CanvasRect(x + width - thickness, y, thickness, height), resolved.border()));
        return List.copyOf(commands);
    }
}
