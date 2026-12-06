package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.Tab;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** Scrollable chapter tabs. A drag reports the destination's final position in the chapter list. */
final class QuestLineTabs {
    private static final int ICON_SIZE = 12;
    private static final int ICON_GAP = 3;
    private static final ResourceKey DEFAULT_ICON = QuestLineIcons.DEFAULT_TEXTURE;

    private final CanvasRect bounds;
    private final BQTheme theme;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance;
    private final Map<String, ResourceKey> iconTextures = new HashMap<>();
    private final int capacity;
    private List<Tab> tabs = List.of();
    private Map<UUID, Integer> draftCounts = Map.of();
    private BqControls controls = new BqControls(List.of());
    private UUID selected;
    private int first;
    private String pressed;
    private int downX;
    private int downY;
    private boolean dragged;

    QuestLineTabs(CanvasRect bounds, BQTheme theme, CanvasDrawTarget target, UnaryOperator<String> translate,
                  Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance) {
        this.bounds = bounds;
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        this.itemAppearance = itemAppearance;
        capacity = Math.max(1, bounds.width() / 95);
    }

    void replace(List<Tab> next, UUID selection) {
        tabs = List.copyOf(next);
        iconTextures.clear();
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
                next.set(i, new Tab(id, tab.name(), Math.max(0, tab.nodeCount() + difference), tab.iconId()));
                replace(next, selected);
                return;
            }
        }
    }

    void previewCounts(Map<UUID, Integer> counts) {
        if (draftCounts.equals(counts)) return;
        draftCounts = Map.copyOf(counts);
        resetPointer();
        rebuild();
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
            String suffix = " (" + draftCounts.getOrDefault(tab.id(), tab.nodeCount()) + ")";
            int pad = BqButton.labelPadding(rect, theme);
            int limit = rect.width() - pad - iconSpace(iconSize(rect)) - target.textWidth(suffix);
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

    void draw(CanvasRenderAdapter renderer, int x, int y, boolean reorder, boolean drop) {
        move(x, y);
        for (BqButton button : controls.inPaintOrder()) {
            CanvasRect area = button.bounds();
            int iconSize = button instanceof BqTab ? iconSize(area) : 0;
            renderer.draw(button.canvas(theme, button.labelKey(), iconSpace(iconSize)), area);
            if (iconSize > 0) {
                Tab chapter = tabs.get(Integer.parseInt(button.id()));
                drawIcon(chapter.iconId(), new CanvasRect(area.x() + BqButton.labelPadding(area, theme),
                    area.y() + (area.height() - iconSize) / 2, iconSize, iconSize));
            }
            if ((drop || (reorder && dragged && isTab(pressed))) && button instanceof BqTab && area.contains(x, y)) {
                target.fillRectangle(area.x(), area.y(), area.width(), 1, theme.selectionColor());
            }
        }
    }

    private int iconSize(CanvasRect area) {
        int room = area.width() - BqButton.labelPadding(area, theme) - ICON_GAP - 1;
        return Math.max(0, Math.min(ICON_SIZE, Math.min(area.height() - 2, room / 3)));
    }

    private static int iconSpace(int size) {
        return size == 0 ? 0 : size + ICON_GAP;
    }

    private void drawIcon(String iconId, CanvasRect bounds) {
        ResourceKey texture = iconId.isEmpty() ? DEFAULT_ICON : iconTextures.computeIfAbsent(iconId, this::resolveIcon);
        if (target.drawItemIcon(bounds, texture)) return;
        if (!DEFAULT_ICON.equals(texture) && target.drawItemIcon(bounds, DEFAULT_ICON)) return;
        target.fillRectangle(bounds.x(), bounds.y(), bounds.width(), bounds.height(), theme.titleText());
    }

    private ResourceKey resolveIcon(String id) {
        ResourceKey texture = QuestLineIcons.texture(id, itemAppearance);
        return texture == null ? DEFAULT_ICON : texture;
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

    Tab destinationAt(int x, int y) {
        String hit = controls.hitTest(x, y).orElse(null);
        if (!isTab(hit)) return null;
        Tab tab = tabs.get(Integer.parseInt(hit));
        return tab.id().equals(selected) ? null : tab;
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
