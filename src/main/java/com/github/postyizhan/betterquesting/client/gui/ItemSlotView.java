package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** A screen-space slot with a stable ID and optional display stack. */
public record ItemSlotView(String id, CanvasRect bounds, Stack stack, boolean interactive) {
    public ItemSlotView {
        Objects.requireNonNull(bounds, "bounds");
        requireId(id);
    }

    /** A slot before layout. A null stack represents an empty slot. */
    public record Entry(String id, Stack stack, boolean interactive) {
        public Entry {
            requireId(id);
        }
    }

    /** The displayed count is independent of the amount in the item requirement. */
    public record Stack(ItemTypeSpec item, int count) {
        public Stack {
            if (count <= 0) {
                throw new IllegalArgumentException("a displayed stack needs a positive count");
            }
            item = Objects.requireNonNull(item, "item").copy();
        }

        @Override
        public ItemTypeSpec item() {
            return item.copy();
        }
    }

    public ItemSlotView withStack(Stack replacement) {
        return new ItemSlotView(id, bounds, replacement, interactive);
    }

    /** Lays out full slots in row order within the supplied viewport. */
    public static List<ItemSlotView> grid(CanvasRect viewport, BQTheme theme, List<Entry> entries) {
        int size = theme.slotSize();
        int gap = theme.slotGap();
        int step = size + gap;
        int columns = (viewport.width() + gap) / step;
        int rows = (viewport.height() + gap) / step;
        int visible = Math.min(entries.size(), columns * rows);
        List<ItemSlotView> result = new ArrayList<>(visible);
        Set<String> ids = new HashSet<>();
        int index = 0;
        for (Entry entry : entries) {
            if (!ids.add(entry.id())) {
                throw new IllegalArgumentException("duplicate slot ID: " + entry.id());
            }
            if (index < visible) {
                int x = viewport.x() + index % columns * step;
                int y = viewport.y() + index / columns * step;
                result.add(new ItemSlotView(entry.id(), new CanvasRect(x, y, size, size),
                    entry.stack(), entry.interactive()));
            }
            index++;
        }
        return List.copyOf(result);
    }

    private static void requireId(String id) {
        if (Objects.requireNonNull(id, "id").isBlank()) {
            throw new IllegalArgumentException("blank slot ID");
        }
    }
}
