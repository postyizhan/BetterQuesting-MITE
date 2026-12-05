package com.github.postyizhan.betterquesting.client.gui;

/** A pressable tab with a persistent selection in its tab row. */
public final class BqTab extends BqButton {
    private boolean selected;

    public BqTab(String id, CanvasRect bounds, String labelKey, boolean enabled, boolean selected) {
        super(id, bounds, labelKey, enabled);
        this.selected = selected;
    }

    public boolean selected() {
        return selected;
    }

    void setSelected(boolean selected) {
        this.selected = selected;
    }

    @Override
    int normalColor(BQTheme theme) {
        return selected ? theme.accentColor() : super.normalColor(theme);
    }

    @Override
    void addBackground(CanvasModel.Builder canvas, BQTheme theme) {
        super.addBackground(canvas, theme);
        CanvasRect bounds = bounds();
        // Keep the selection visible while the pointer temporarily changes the main fill.
        if (selected && hovered() && bounds.height() > 1) {
            canvas.addRectangle(new CanvasRect(bounds.x(), bounds.y() + bounds.height() - 1,
                bounds.width(), 1), theme.accentColor());
        }
    }
}
