package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.QuestSearch.Result;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** The quest book's search field, completion filter and scrollable results. */
public final class QuestSearchPage {
    private static final String LANG = "betterquesting.gui.quest_search.";
    private static final int LINE_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;
    private static final int ROW_HEIGHT = 3 * LINE_HEIGHT + 4;

    private final QuestSearch search;
    private final QuestEditText field;
    private final CanvasDrawTarget target;
    private final BQTheme theme;
    private final UnaryOperator<String> translate;
    private final Consumer<Result> openQuest;
    private final Runnable openOverview;
    private final CanvasRect fieldBounds;
    private final CanvasRect viewport;
    private final CanvasRect noticeBounds;
    private final BqButton filter;
    private final BqButton overview;
    private final BqControls controls;
    private Result pressed;
    private long scroll;
    private boolean focused;
    private boolean clipboardUnavailable;

    public QuestSearchPage(QuestListPanelLayout panel, CanvasDrawTarget target, UnaryOperator<String> translate,
                           QuestSearch search, Consumer<Result> openQuest, Runnable openOverview) {
        this.target = target;
        this.theme = panel.theme();
        this.translate = translate;
        this.search = search;
        this.openQuest = openQuest;
        this.openOverview = openOverview;
        search.refresh();
        field = new QuestEditText(QuestSearch.QUERY_LIMITS, search.query());
        CanvasRect content = panel.contentBounds();
        int header = Math.min(LINE_HEIGHT + 4, content.height() / 2);
        int gap = Math.min(4, content.width() / 8);
        int labelWidth = 0;
        for (var mode : QuestSearch.Filter.values()) {
            labelWidth = Math.max(labelWidth, target.textWidth(translate.apply(mode.key)));
        }
        int filterWidth = Math.min(content.width() / 2, labelWidth + 2 * theme.padding());
        int fieldWidth = content.width() - filterWidth - gap;
        fieldBounds = new CanvasRect(content.x(), content.y(), fieldWidth, header);
        filter = new BqButton("filter", new CanvasRect(content.x() + fieldWidth + gap, content.y(), filterWidth, header),
            search.filter().key, true);
        overview = new BqButton("overview",
            QuestListPanelLayout.titleButtonBounds(panel.titleBounds(), 0, QuestLinePage.OVERVIEW_BUTTON_WIDTH),
            QuestLinePage.OVERVIEW_LABEL, true);
        controls = new BqControls(List.of(filter, overview));
        int footer = Math.min(LINE_HEIGHT, Math.max(0, content.height() - header - ROW_HEIGHT));
        viewport = new CanvasRect(content.x(), content.y() + header, content.width(), content.height() - header - footer);
        noticeBounds = new CanvasRect(content.x(), viewport.y() + viewport.height(), content.width(), footer);
    }

    public void update() {
        search.tick();
        scroll = clamp(scroll);
    }

    public boolean focused() { return focused; }

    public void keyTyped(QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        if (input.key() == QuestEditInput.Key.ESCAPE || input.key() == QuestEditInput.Key.TAB) {
            focus(input.key() == QuestEditInput.Key.TAB && !focused);
            return;
        }
        if (!focused) return;
        clipboardUnavailable = field.keyTyped(input, clipboard);
        if (!search.query().equals(field.value())) {
            search.setQuery(field.value());
            scroll = 0;
            resetPointer();
        }
    }

    public void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        if (fieldBounds.width() > 0 && fieldBounds.height() > 0) {
            var box = CanvasModel.builder().addRectangle(fieldBounds, theme.titleBackground());
            field.drawSingleLine(box, fieldBounds, target, theme, focused);
            if (field.value().isEmpty() && fieldBounds.width() > 2) {
                box.addText(fieldBounds.x() + 2, fieldBounds.y(), translate.apply(LANG + "placeholder"), theme.titleText());
            }
            renderer.draw(box.build(), fieldBounds);
        }
        controls.move(mouseX, mouseY);
        renderer.draw(filter.canvas(theme, translate.apply(search.filter().key)), filter.bounds());
        renderer.draw(overview.canvas(theme, translate.apply(overview.labelKey())), overview.bounds());
        drawResults(mouseX, mouseY);
        if (focused && noticeBounds.height() > 0 && noticeBounds.width() > 0) {
            String key = clipboardUnavailable ? "betterquesting.gui.quest_edit.clipboard_unavailable" : LANG + "ime_hint";
            renderer.draw(CanvasModel.builder().addText(noticeBounds.x(), noticeBounds.y(),
                translate.apply(key), theme.titleText()).build(), noticeBounds);
        }
    }

    private void drawResults(int mouseX, int mouseY) {
        if (viewport.width() == 0 || viewport.height() == 0) return;
        List<Result> rows = search.view().rows();
        target.beginClip(viewport.x(), viewport.y(), viewport.width(), viewport.height());
        try {
            if (rows.isEmpty()) {
                target.drawText(viewport.x() + Math.min(theme.padding(), viewport.width() - 1), viewport.y() + 2,
                    translate.apply(LANG + "empty"), theme.titleText());
                return;
            }
            Result hovered = hit(mouseX, mouseY);
            for (int i = (int) (scroll / ROW_HEIGHT); i < rows.size(); i++) {
                int y = viewport.y() + (int) (i * (long) ROW_HEIGHT - scroll);
                if (y >= viewport.y() + viewport.height()) break;
                drawRow(rows.get(i), y, hovered);
            }
        } finally {
            target.endClip();
        }
    }

    private void drawRow(Result row, int y, Result hovered) {
        int background = row == hovered ? row.equals(pressed) ? theme.controlPressed() : theme.controlHover()
            : theme.titleBackground();
        int left = viewport.x();
        int x = left + Math.min(5, viewport.width() - 1);
        int marker = row.completed() ? theme.accentColor() : theme.disabledColor();
        CanvasRect box = CanvasRect.clip(viewport, left, y, left + viewport.width(), y + ROW_HEIGHT - 1);
        if (box == null) return;
        target.fillRectangle(box.x(), box.y(), box.width(), box.height(), background);
        target.fillRectangle(box.x(), box.y(), Math.min(2, box.width()), box.height(), marker);
        drawRowText(x, y + 1, QuestListCanvasModel.line(row.title()));
        drawRowText(x, y + 1 + LINE_HEIGHT, QuestListCanvasModel.line(row.lineName()));
        String status = row.completed() ? "complete" : "incomplete";
        drawRowText(x, y + 1 + 2 * LINE_HEIGHT, translate.apply(QuestBookmarksPage.LANG + status));
    }

    private void drawRowText(int x, int y, String text) {
        if (y >= -CanvasRect.MAX_COORDINATE && y < viewport.y() + viewport.height() && y + LINE_HEIGHT > viewport.y()) {
            target.drawText(x, y, text, theme.titleText());
        }
    }

    public boolean press(int x, int y, boolean shift) {
        pressed = null;
        focus(fieldBounds.contains(x, y));
        if (focused) {
            field.moveTo(field.visibleLine(target, fieldBounds).offsetAt(target, x - fieldBounds.x() - 1), shift);
            return true;
        }
        if (controls.press(x, y)) return true;
        pressed = hit(x, y);
        return viewport.contains(x, y);
    }

    public boolean release(int x, int y) {
        String action = controls.release(x, y).orElse("");
        if (!action.isEmpty()) {
            if (action.equals(overview.id())) {
                openOverview.run();
            } else {
                search.cycleFilter();
                scroll = 0;
            }
            return true;
        }
        if (pressed == null) return fieldBounds.contains(x, y);
        Result previous = pressed;
        pressed = null;
        search.refresh();
        scroll = clamp(scroll);
        Result row = hit(x, y);
        if (row != null && row.questId().equals(previous.questId())
            && Objects.equals(row.lineId(), previous.lineId())) openQuest.accept(row);
        return true;
    }

    public boolean scroll(int x, int y, int delta) {
        if (!viewport.contains(x, y) || search.view().rows().isEmpty()) return false;
        scroll = clamp(scroll + delta);
        resetPointer();
        return true;
    }

    public void resetPointer() {
        controls.resetPointer();
        pressed = null;
    }

    private void focus(boolean value) {
        focused = value;
        clipboardUnavailable = false;
        field.resetInput();
    }

    private long clamp(long offset) {
        return Math.max(0, Math.min(search.view().rows().size() * (long) ROW_HEIGHT - viewport.height(), offset));
    }

    private Result hit(int x, int y) {
        if (!viewport.contains(x, y)) return null;
        long offset = scroll + y - viewport.y();
        int index = (int) (offset / ROW_HEIGHT);
        List<Result> rows = search.view().rows();
        return index < rows.size() && offset % ROW_HEIGHT != ROW_HEIGHT - 1 ? rows.get(index) : null;
    }
}
