package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.Tab;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Scrollable chapter tabs. A drag reports the destination's final position in the chapter list. */
final class QuestLineTabs {
    private final CanvasRect bounds;
    private final BQTheme theme;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final int capacity;
    private List<Tab> tabs = List.of();
    private BqControls controls = new BqControls(List.of());
    private UUID selected;
    private int first;
    private String pressed;
    private int downX;
    private int downY;
    private boolean dragged;

    QuestLineTabs(CanvasRect bounds, BQTheme theme, CanvasDrawTarget target, UnaryOperator<String> translate) {
        this.bounds = bounds;
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        capacity = Math.max(1, bounds.width() / 95);
    }

    void replace(List<Tab> next, UUID selection) {
        tabs = List.copyOf(next);
        select(selection);
    }

    void select(UUID selection) {
        selected = selection;
        first = Math.min(first, lastFirst());
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).id().equals(selected) && (i < first || i >= first + capacity)) {
                first = Math.min(i, lastFirst());
                break;
            }
        }
        resetPointer();
        rebuild();
    }

    void changeCount(UUID id, int difference) {
        List<Tab> next = new ArrayList<>(tabs);
        for (int i = 0; i < next.size(); i++) {
            Tab tab = next.get(i);
            if (tab.id().equals(id)) {
                next.set(i, new Tab(id, tab.name(), Math.max(0, tab.nodeCount() + difference)));
                replace(next, selected);
                return;
            }
        }
    }

    private int lastFirst() {
        return Math.max(0, tabs.size() - capacity);
    }

    private void rebuild() {
        List<BqButton> buttons = new ArrayList<>();
        int visible = Math.min(capacity, tabs.size() - first);
        boolean scrollable = lastFirst() > 0;
        int arrow = scrollable ? Math.min(16, bounds.width() / 4) : 0;
        int span = bounds.width() - 2 * arrow;
        if (arrow > 0) buttons.add(new BqButton("prev", cell(0, arrow), "<", first > 0));
        for (int i = 0; i < visible; i++) {
            int start = arrow + span * i / visible;
            int end = arrow + span * (i + 1) / visible;
            Tab tab = tabs.get(first + i);
            var rect = cell(start, end - start);
            String name = QuestListCanvasModel.line(translate.apply(tab.name()), 256);
            String suffix = " (" + tab.nodeCount() + ")";
            int pad = Math.min(theme.padding(), Math.max(0, (rect.width() - 1) / 2));
            int limit = rect.width() - pad - target.textWidth(suffix);
            while (!name.isEmpty() && target.textWidth(name) > limit) {
                name = name.substring(0, name.offsetByCodePoints(name.length(), -1));
            }
            buttons.add(new BqTab(Integer.toString(first + i), rect, name + suffix, true, tab.id().equals(selected)));
        }
        if (arrow > 0) buttons.add(new BqButton("next", cell(bounds.width() - arrow, arrow), ">", first < lastFirst()));
        controls = new BqControls(buttons);
    }

    private CanvasRect cell(int start, int width) {
        return new CanvasRect(bounds.x() + start, bounds.y(), width, bounds.height());
    }

    void draw(CanvasRenderAdapter renderer, int x, int y, boolean reorder) {
        move(x, y);
        for (BqButton button : controls.inPaintOrder()) {
            renderer.draw(button.canvas(theme, button.labelKey()), button.bounds());
            if (reorder && dragged && isTab(pressed) && button instanceof BqTab
                && button.bounds().contains(x, y) && button.bounds().width() > 0 && button.bounds().height() > 0) {
                CanvasRect area = button.bounds();
                target.fillRectangle(area.x(), area.y(), area.width(), 1, theme.selectionColor());
            }
        }
    }

    boolean press(int x, int y) {
        pressed = controls.hitTest(x, y).orElse(null);
        downX = x;
        downY = y;
        dragged = false;
        return controls.press(x, y);
    }

    void move(int x, int y) {
        if (pressed != null) dragged |= Math.abs(x - downX) >= 4 || Math.abs(y - downY) >= 4;
        controls.move(x, y);
    }

    boolean captured() {
        return pressed != null;
    }

    Gesture release(int x, int y, boolean reorder) {
        move(x, y);
        String id = controls.hitTest(x, y).orElse(null);
        String from = pressed;
        boolean move = reorder && dragged && isTab(from) && isTab(id);
        resetPointer();
        if (move) {
            int position = Integer.parseInt(id);
            return new Gesture(tabs.get(Integer.parseInt(from)).id(), position);
        }
        if (id == null || !id.equals(from) || dragged) return null;
        if (isTab(id)) return new Gesture(tabs.get(Integer.parseInt(id)).id(), -1);
        scroll(id.equals("next") ? 1 : -1);
        return null;
    }

    boolean scroll(int x, int y, int delta) {
        if (!bounds.contains(x, y) || lastFirst() == 0 || delta == 0) return false;
        if (isTab(pressed)) dragged = true;
        scroll(Integer.signum(delta));
        return true;
    }

    private void scroll(int direction) {
        first = Math.max(0, Math.min(lastFirst(), first + direction));
        rebuild();
    }

    void resetPointer() {
        pressed = null;
        dragged = false;
        controls.resetPointer();
    }

    private static boolean isTab(String id) {
        return id != null && !id.equals("prev") && !id.equals("next");
    }

    record Gesture(UUID id, int index) {}
}
