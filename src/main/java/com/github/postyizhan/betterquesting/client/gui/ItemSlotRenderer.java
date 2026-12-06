package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/** Paints a screen's slots, carried stack and hover tooltip in scaled GUI coordinates. */
public final class ItemSlotRenderer {
    public record Appearance(String name, ResourceKey texture) {
    }

    private final CanvasDrawTarget target;
    private final CanvasRect viewport;
    private final BQTheme theme;
    private final Function<ItemTypeSpec, Appearance> resolver;
    private final Map<ItemSlotView.Stack, Appearance> appearances = new IdentityHashMap<>();

    public ItemSlotRenderer(
        CanvasDrawTarget target, CanvasRect viewport, BQTheme theme, Function<ItemTypeSpec, Appearance> resolver
    ) {
        this.target = Objects.requireNonNull(target, "target");
        this.viewport = Objects.requireNonNull(viewport, "viewport");
        this.theme = Objects.requireNonNull(theme, "theme");
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    public void draw(List<ItemSlotView> slots, ItemSlotView pickupSource, int mouseX, int mouseY) {
        draw(slots, pickupSource, mouseX, mouseY, false);
    }

    public void draw(List<ItemSlotView> slots, ItemSlotView pickupSource, int mouseX, int mouseY, boolean claimed) {
        draw(slots, pickupSource, mouseX, mouseY, claimed, slot -> false);
    }

    void draw(List<ItemSlotView> slots, ItemSlotView pickupSource, int mouseX, int mouseY,
              boolean claimed, Predicate<ItemSlotView> selected) {
        ItemSlotView.Stack hovered = null;
        int normalColor = claimed ? theme.accentColor() : theme.controlNormal();
        for (ItemSlotView slot : slots) {
            CanvasRect bounds = slot.bounds();
            boolean hit = bounds.contains(mouseX, mouseY) && viewport.contains(mouseX, mouseY);
            int color = selected.test(slot) ? theme.accentColor() : normalColor;
            fill(bounds, slot.interactive() && hit ? theme.controlHover() : color);
            if (slot.stack() != null) {
                drawStack(bounds, slot.stack());
                if (hit) {
                    hovered = slot.stack();
                }
            }
        }
        if (pickupSource != null) {
            if (viewport.contains(mouseX, mouseY)) {
                int size = theme.slotSize();
                int offset = size / 2 + theme.slotGap();
                int x = fittedStart(mouseX + offset, viewport.x(), viewport.width(), size);
                int y = fittedStart(mouseY + offset, viewport.y(), viewport.height(), size);
                // Keep the source visually empty, even when the panel fits just one slot.
                if (CanvasRect.clip(pickupSource.bounds(), x, y, x + size, y + size) == null) {
                    drawStack(new CanvasRect(x, y, size, size), pickupSource.stack());
                }
            }
        } else if (hovered != null) {
            drawTooltip(hovered, mouseX, mouseY);
        }
    }

    private void drawStack(CanvasRect bounds, ItemSlotView.Stack stack) {
        Appearance appearance = appearances.computeIfAbsent(stack, this::resolve);
        int inset = BQTheme.SLOT_INSET;
        CanvasRect icon = new CanvasRect(bounds.x() + inset, bounds.y() + inset,
            bounds.width() - 2 * inset, bounds.height() - 2 * inset);
        boolean showCount = stack.count() > 1;
        if (appearance.texture() == null || !target.drawItemIcon(icon, appearance.texture())) {
            fill(icon, theme.accentColor());
            String initial = new String(Character.toChars(Character.toUpperCase(appearance.name().codePointAt(0))));
            int initialHeight = showCount ? Math.max(1, icon.height() - target.textHeight()) : icon.height();
            drawLabel(new CanvasRect(icon.x(), icon.y(), icon.width(), initialHeight), initial, true);
        }
        if (showCount) {
            drawLabel(icon, Integer.toString(stack.count()), false);
        }
    }

    private void drawLabel(CanvasRect bounds, String text, boolean centered) {
        int width = target.textWidth(text);
        int height = target.textHeight();
        int align = centered ? 2 : 1;
        int x = bounds.x() + Math.max(0, (bounds.width() - width) / align);
        int y = bounds.y() + Math.max(0, (bounds.height() - height) / align);
        boolean overflow = width > bounds.width() || height > bounds.height();
        if (overflow) {
            target.beginClip(bounds.x(), bounds.y(), bounds.width(), bounds.height());
        }
        try {
            target.drawText(x, y, text, theme.titleText());
        } finally {
            if (overflow) {
                target.endClip();
            }
        }
    }

    private void drawTooltip(ItemSlotView.Stack stack, int mouseX, int mouseY) {
        String name = appearances.get(stack).name();
        String count = "×" + stack.count();
        int border = Math.min(theme.borderWidth(), BQTheme.SLOT_INSET);
        int inset = border + BQTheme.SLOT_INSET;
        int lineHeight = target.textHeight();
        int width = Math.max(target.textWidth(name), target.textWidth(count)) + 2 * inset;
        int height = 2 * lineHeight + 2 * inset;
        int offset = Math.max(1, theme.slotGap());
        int x = fittedStart(mouseX + offset, viewport.x(), viewport.width(), width);
        int y = fittedStart(mouseY + offset, viewport.y(), viewport.height(), height);
        target.beginClip(viewport.x(), viewport.y(), viewport.width(), viewport.height());
        try {
            target.fillRectangle(x, y, width, height, theme.borderColor());
            target.fillRectangle(x + border, y + border, width - 2 * border, height - 2 * border,
                theme.titleBackground());
            target.drawText(x + inset, y + inset, name, theme.titleText());
            int countY = y + inset + lineHeight;
            if (countY < viewport.y() + viewport.height()) {
                target.drawText(x + inset, countY, count, theme.titleText());
            }
        } finally {
            target.endClip();
        }
    }

    private Appearance resolve(ItemSlotView.Stack stack) {
        ItemTypeSpec spec = stack.item();
        Appearance appearance = resolver.apply(spec);
        String name = appearance == null ? null : appearance.name();
        if (name == null || name.isBlank()) {
            String id = spec.itemId;
            name = id == null || id.isBlank() ? spec.oreDict : id.substring(id.indexOf(':') + 1);
        }
        return new Appearance(QuestListCanvasModel.line(name), appearance == null ? null : appearance.texture());
    }

    private void fill(CanvasRect rect, int color) {
        target.fillRectangle(rect.x(), rect.y(), rect.width(), rect.height(), color);
    }

    private static int fittedStart(int preferred, int start, int span, int size) {
        return Math.max(start, Math.min(preferred, start + span - size));
    }
}
