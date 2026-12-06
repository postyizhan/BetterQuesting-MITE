package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** Scrollable grid of chapter icon textures, with a separate empty choice. */
final class QuestLineIconPicker {
    private static final String LANG = QuestLineManagement.LANG;
    private static final int CELL_SIZE = 24;
    private static final int CONTROL_HEIGHT = 14;
    private final CanvasRect bounds;
    private final CanvasRect grid;
    private final BQTheme theme;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final QuestLineDialog.IconField field;
    private final Consumer<String> accept;
    private final Runnable cancel;
    private final List<String> choices;
    private final int cellSize;
    private final int columns;
    private final int rows;
    private final int headerHeight;
    private final int footerHeight;
    private String selection;
    private int firstRow;
    private BqControls controls;

    QuestLineIconPicker(CanvasRect bounds, BQTheme theme, CanvasDrawTarget target, UnaryOperator<String> translate,
                        QuestLineDialog.IconField field, Consumer<String> accept, Runnable cancel) {
        this.bounds = bounds;
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        this.field = field;
        this.accept = accept;
        this.cancel = cancel;
        selection = field.value();
        var ids = new LinkedHashSet<String>();
        field.choices().forEach(key -> ids.add(key.toString()));
        if (!selection.isEmpty()) ids.add(selection);
        choices = List.copyOf(ids);

        int inset = Math.min(theme.padding(), bounds.width() / 4);
        headerHeight = Math.min(CONTROL_HEIGHT, bounds.height() / 3);
        footerHeight = Math.min(CONTROL_HEIGHT, bounds.height() / 3);
        grid = new CanvasRect(bounds.x() + inset, bounds.y() + headerHeight, bounds.width() - 2 * inset,
            bounds.height() - headerHeight - footerHeight);
        cellSize = Math.max(1, Math.min(CELL_SIZE, Math.min(grid.width(), grid.height())));
        columns = Math.max(1, grid.width() / cellSize);
        rows = grid.height() / cellSize;
        firstRow = Math.max(0, choices.indexOf(selection) / columns - rows + 1);
        rebuild();
    }

    private int lastFirstRow() {
        int totalRows = (choices.size() + columns - 1) / columns;
        return Math.max(0, totalRows - rows);
    }

    private void rebuild() {
        var buttons = new ArrayList<BqButton>();
        int arrowWidth = Math.min(16, bounds.width() / 5);
        int right = bounds.x() + bounds.width();
        if (lastFirstRow() > 0) {
            buttons.add(new BqButton("prev", new CanvasRect(right - 2 * arrowWidth, bounds.y(), arrowWidth, headerHeight),
                LANG + "icons_previous", firstRow > 0));
            buttons.add(new BqButton("next", new CanvasRect(right - arrowWidth, bounds.y(), arrowWidth, headerHeight),
                LANG + "icons_next", firstRow < lastFirstRow()));
        }
        int start = firstRow * columns;
        int size = Math.max(1, cellSize - 2);
        for (int index = start; index < Math.min(choices.size(), start + rows * columns); index++) {
            int offset = index - start;
            CanvasRect cell = new CanvasRect(grid.x() + offset % columns * cellSize,
                grid.y() + offset / columns * cellSize, size, size);
            buttons.add(new BqButton(choices.get(index), cell, "", true));
        }
        buttons.add(new BqTab("none", footer(0), LANG + "no_icon", true, selection.isEmpty()));
        buttons.add(new BqButton("apply", footer(1), LANG + "use_icon", true));
        buttons.add(new BqButton("cancel", footer(2), "betterquesting.gui.quest_edit.cancel", true));
        controls = new BqControls(buttons);
    }

    private CanvasRect footer(int index) {
        int start = bounds.width() * index / 3;
        int end = bounds.width() * (index + 1) / 3;
        return new CanvasRect(bounds.x() + start, bounds.y() + bounds.height() - footerHeight,
            end - start, footerHeight);
    }

    void draw(CanvasRenderAdapter renderer, int x, int y) {
        var background = CanvasModel.builder().addRectangle(bounds, theme.titleBackground())
            .addText(grid.x(), bounds.y() + Math.max(0, (headerHeight - QuestListCanvasModel.LINE_HEIGHT) / 2),
                translate.apply(LANG + "icon_picker_title"), theme.titleText());
        renderer.draw(background.build(), bounds);
        controls.move(x, y);
        for (BqButton button : controls.inPaintOrder()) {
            CanvasRect cell = button.bounds();
            if (!button.labelKey().isEmpty()) {
                renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), cell);
                continue;
            }
            renderer.draw(button.canvas(theme, ""), cell);
            if (button.id().equals(selection)) drawOutline(cell);
            int inset = Math.min(3, (cell.width() - 1) / 2);
            var icon = new CanvasRect(cell.x() + inset, cell.y() + inset,
                cell.width() - 2 * inset, cell.height() - 2 * inset);
            QuestLineIcons.drawPreview(target, theme, icon, field.texture(button.id()));
        }
    }

    private void drawOutline(CanvasRect cell) {
        int x = cell.x();
        int y = cell.y();
        int size = cell.width();
        int color = theme.selectionColor();
        target.fillRectangle(x, y, size, 1, color);
        target.fillRectangle(x, y + size - 1, size, 1, color);
        target.fillRectangle(x, y, 1, size, color);
        target.fillRectangle(x + size - 1, y, 1, size, color);
    }

    void press(int x, int y) {
        controls.press(x, y);
    }

    void release(int x, int y) {
        controls.release(x, y).ifPresent(id -> {
            switch (id) {
                case "prev" -> scroll(-1);
                case "next" -> scroll(1);
                case "apply" -> accept.accept(selection);
                case "cancel" -> cancel.run();
                default -> {
                    selection = "none".equals(id) ? "" : id;
                    rebuild();
                }
            }
        });
    }

    void keyTyped(QuestEditInput input) {
        switch (input.key()) {
            case ESCAPE -> cancel.run();
            case ENTER -> accept.accept(selection);
            case UP -> scroll(-1);
            case DOWN -> scroll(1);
            default -> { }
        }
    }

    void scroll(int x, int y, int delta) {
        if (bounds.contains(x, y)) scroll(Integer.signum(delta));
    }

    private void scroll(int direction) {
        int next = Math.max(0, Math.min(lastFirstRow(), firstRow + direction));
        if (next == firstRow) return;
        firstRow = next;
        rebuild();
    }

    void resetPointer() {
        controls.resetPointer();
    }
}
