package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.BookmarkTarget;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/** Scrollable, client-local book of saved quests for the current connection. */
public final class QuestBookmarksPage {
    static final String LANG = "betterquesting.gui.bookmarks.";
    private static final int LINE_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;
    private static final int ROW_HEIGHT = 3 * LINE_HEIGHT + 4;
    private static final int REFRESH_TICKS = 20;
    private static final String CLEAR = LANG + "clear_invalid";

    private final QuestListPanelLayout panel;
    private final CanvasRect viewport;
    private final QuestLineSource source;
    private final QuestBookmarks.Profile bookmarks;
    private final UnaryOperator<String> translate;
    private final Consumer<BookmarkTarget> openQuest;
    private final BqButton clear;
    private final BqControls controls;
    private List<Row> rows = List.of();
    private Set<UUID> invalid = Set.of();
    private UUID pressed;
    private long scroll;
    private int ticks;
    private boolean saveFailed;

    public QuestBookmarksPage(QuestListPanelLayout panel, QuestLineSource source, QuestBookmarks.Profile bookmarks,
                              UnaryOperator<String> translate, Consumer<BookmarkTarget> openQuest) {
        this.panel = panel;
        this.source = source;
        this.bookmarks = bookmarks;
        this.translate = translate;
        this.openQuest = openQuest;
        CanvasRect content = panel.contentBounds();
        int footer = Math.min(LINE_HEIGHT + 4, content.height() / 3);
        viewport = new CanvasRect(content.x(), content.y(), content.width(), content.height() - footer);
        clear = new BqButton(CLEAR, new CanvasRect(content.x(), content.y() + viewport.height(), content.width(), footer),
            CLEAR, true);
        controls = new BqControls(List.of(clear));
        refresh();
    }

    public void update() {
        if (++ticks >= REFRESH_TICKS) refresh();
    }

    private void refresh() {
        ticks = 0;
        List<QuestBookmarks.Entry> entries = bookmarks == null ? List.of() : bookmarks.entries();
        if (entries.isEmpty()) {
            rows = List.of();
            invalid = Set.of();
        } else {
            var available = source.bookmarkTargets(entries);
            Map<UUID, BookmarkTarget> targets = available.orElseGet(Map::of);
            rows = entries.stream().map(entry -> new Row(entry, targets.get(entry.questId()), available.isEmpty())).toList();
            invalid = rows.stream().filter(row -> row.status() == Status.INVALID).map(row -> row.saved().questId())
                .collect(Collectors.toUnmodifiableSet());
        }
        scroll = clamp(scroll);
    }

    public void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        if (rows.isEmpty()) {
            renderer.draw(panel.contentMessage(translate.apply(LANG + "empty")), panel.contentBounds());
            return;
        }
        BQTheme theme = panel.theme();
        var canvas = CanvasModel.builder();
        int bottom = viewport.y() + viewport.height();
        int left = viewport.x();
        int right = left + viewport.width();
        int textX = left + Math.min(5, viewport.width());
        for (int i = (int) (scroll / ROW_HEIGHT); i < rows.size(); i++) {
            int y = viewport.y() + (int) (i * (long) ROW_HEIGHT - scroll);
            if (y >= bottom) break;
            Row row = rows.get(i);
            Status status = row.status();
            boolean hovered = row.target() != null && viewport.contains(mouseX, mouseY)
                && mouseY >= y && mouseY < y + ROW_HEIGHT - 1;
            int background = hovered ? row.saved().questId().equals(pressed) ? theme.controlPressed() : theme.controlHover()
                : theme.titleBackground();
            CanvasRect box = CanvasRect.clip(viewport, left, y, right, y + ROW_HEIGHT - 1);
            if (box == null) continue;
            canvas.addRectangle(box, background);
            int marker = switch (status) {
                case COMPLETE -> theme.accentColor();
                case INCOMPLETE -> theme.titleText();
                case INVALID -> theme.disabledColor();
                case PENDING -> theme.borderColor();
            };
            canvas.addRectangle(new CanvasRect(box.x(), box.y(), Math.min(2, box.width()), box.height()), marker);
            addText(canvas, textX, y + 1, row.title(), theme.titleText());
            addText(canvas, textX, y + 1 + LINE_HEIGHT, row.lineName(), theme.titleText());
            addText(canvas, textX, y + 1 + 2 * LINE_HEIGHT, LANG + status.key, theme.titleText());
        }
        renderer.draw(canvas.build(), viewport);
        if (!invalid.isEmpty()) {
            controls.move(mouseX, mouseY);
            String label = translate.apply(saveFailed ? LANG + "save_error" : CLEAR);
            renderer.draw(clear.canvas(theme, label), clear.bounds());
        }
    }

    private void addText(CanvasModel.Builder canvas, int x, int y, String text, int color) {
        if (y >= -CanvasRect.MAX_COORDINATE && y < viewport.y() + viewport.height() && y + LINE_HEIGHT > viewport.y()) {
            canvas.addText(x, y, QuestListCanvasModel.line(translate.apply(text)), color);
        }
    }

    public boolean press(int x, int y) {
        if (!invalid.isEmpty() && controls.press(x, y)) return true;
        Row row = hit(x, y);
        pressed = row == null || row.target() == null ? null : row.saved().questId();
        return row != null;
    }

    public boolean release(int x, int y) {
        if (controls.release(x, y).isPresent()) {
            refresh();
            if (!invalid.isEmpty()) {
                saveFailed = !bookmarks.removeAll(invalid);
                if (!saveFailed) refresh();
            }
            return true;
        }
        if (pressed == null) return false;
        UUID id = pressed;
        pressed = null;
        refresh();
        Row row = hit(x, y);
        if (row != null && row.target() != null && id.equals(row.saved().questId())) openQuest.accept(row.target());
        return true;
    }

    public void resetPointer() {
        controls.resetPointer();
        pressed = null;
    }

    public boolean scroll(int x, int y, int delta) {
        if (!viewport.contains(x, y) || rows.isEmpty()) return false;
        scroll = clamp(scroll + delta);
        resetPointer();
        return true;
    }

    private long clamp(long offset) {
        return Math.max(0, Math.min(rows.size() * (long) ROW_HEIGHT - viewport.height(), offset));
    }

    private Row hit(int x, int y) {
        if (!viewport.contains(x, y)) return null;
        long offset = scroll + y - viewport.y();
        int index = (int) (offset / ROW_HEIGHT);
        return index < rows.size() && offset % ROW_HEIGHT != ROW_HEIGHT - 1 ? rows.get(index) : null;
    }

    private enum Status {
        COMPLETE("complete"), INCOMPLETE("incomplete"), INVALID("invalid"), PENDING("pending");

        private final String key;

        Status(String key) {
            this.key = key;
        }
    }

    private record Row(QuestBookmarks.Entry saved, BookmarkTarget target, boolean pending) {
        Status status() {
            if (pending) return Status.PENDING;
            if (target == null) return Status.INVALID;
            return target.completed() ? Status.COMPLETE : Status.INCOMPLETE;
        }

        String title() {
            return target == null ? saved.title() : target.title();
        }

        String lineName() {
            return target == null ? saved.lineName() : target.lineName();
        }
    }
}
