package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;

/** A button in scaled GUI coordinates. Pointer state is owned by its {@link BqControls}. */
public sealed class BqButton permits BqTab {
    private final String id;
    private final CanvasRect bounds;
    private final String labelKey;
    private final boolean enabled;
    private final Integer disabledColor;
    private boolean hovered;
    private boolean pressed;

    public BqButton(String id, CanvasRect bounds, String labelKey, boolean enabled) {
        this(id, bounds, labelKey, enabled, null);
    }

    BqButton(String id, CanvasRect bounds, String labelKey, boolean enabled, Integer disabledColor) {
        this.id = Objects.requireNonNull(id, "id");
        this.bounds = Objects.requireNonNull(bounds, "bounds");
        this.labelKey = Objects.requireNonNull(labelKey, "labelKey");
        this.enabled = enabled;
        this.disabledColor = disabledColor;
    }

    public final String id() {
        return id;
    }

    public final CanvasRect bounds() {
        return bounds;
    }

    public final String labelKey() {
        return labelKey;
    }

    public final boolean enabled() {
        return enabled;
    }

    public final boolean hovered() {
        return hovered;
    }

    public final boolean pressed() {
        return pressed;
    }

    void updatePointer(boolean hovered, boolean pressed) {
        this.hovered = hovered;
        this.pressed = pressed;
    }

    /** Builds the fill and the label. The renderer clips the label to {@link #bounds()}. */
    public final CanvasModel canvas(BQTheme theme, String label) {
        return canvas(theme, label, 0);
    }

    final CanvasModel canvas(BQTheme theme, String label, int leadingSpace) {
        if (bounds.width() == 0 || bounds.height() == 0) {
            return CanvasModel.empty();
        }
        CanvasModel.Builder canvas = CanvasModel.builder();
        addBackground(canvas, theme);
        if (!label.isEmpty()) {
            int x = bounds.x() + labelPadding(bounds, theme) + leadingSpace;
            int y = bounds.y() + Math.max(0, (bounds.height() - QuestListCanvasModel.LINE_HEIGHT) / 2);
            int end = Math.min(label.length(), CanvasTextCommand.MAX_TEXT_LENGTH);
            if (end < label.length() && Character.isSurrogatePair(label.charAt(end - 1), label.charAt(end))) {
                end--;
            }
            canvas.addText(x, y, label.substring(0, end), theme.titleText());
        }
        return canvas.build();
    }

    static int labelPadding(CanvasRect bounds, BQTheme theme) {
        return Math.min(theme.padding(), (bounds.width() - 1) / 2);
    }

    void addBackground(CanvasModel.Builder canvas, BQTheme theme) {
        canvas.addRectangle(bounds, backgroundColor(theme));
    }

    private int backgroundColor(BQTheme theme) {
        if (!enabled) {
            return disabledColor == null ? theme.disabledColor() : disabledColor;
        }
        if (pressed) {
            return theme.controlPressed();
        }
        if (hovered) {
            return theme.controlHover();
        }
        return normalColor(theme);
    }

    int normalColor(BQTheme theme) {
        return theme.controlNormal();
    }
}
