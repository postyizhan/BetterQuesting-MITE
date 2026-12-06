package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.function.Function;

/** Resolves bundled chapter textures and older item identifiers for the canvas. */
public final class QuestLineIcons {
    public static final String DIRECTORY = "textures/gui/line_icons/";
    static final ResourceKey DEFAULT_TEXTURE = new ResourceKey(
        BetterQuestingConstants.RESOURCE_DOMAIN, "textures/items/quest_book.png");

    private QuestLineIcons() { }

    static ResourceKey texture(String id, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance) {
        ResourceKey key = ResourceKey.parse(id);
        String path = key.getPath();
        if (DEFAULT_TEXTURE.equals(key) || (BetterQuestingConstants.RESOURCE_DOMAIN.equals(key.getDomain())
            && path.startsWith(DIRECTORY) && path.endsWith(".png") && path.indexOf('/', DIRECTORY.length()) < 0)) {
            return key;
        }
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = id;
        try {
            ItemSlotRenderer.Appearance appearance = itemAppearance.apply(spec);
            return appearance == null ? null : appearance.texture();
        } catch (RuntimeException unavailableItem) {
            return null;
        }
    }

    static void drawPreview(CanvasDrawTarget target, BQTheme theme, CanvasRect bounds, ResourceKey texture) {
        if (bounds.width() == 0 || bounds.height() == 0) return;
        if (texture != null && target.drawItemIcon(bounds, texture)) return;
        int x = bounds.x();
        int y = bounds.y();
        int size = Math.min(bounds.width(), bounds.height());
        target.fillRectangle(x, y, bounds.width(), bounds.height(), theme.disabledColor());
        for (int i = 1; i < size - 1; i++) {
            target.fillRectangle(x + i, y + i, 1, 1, theme.titleText());
            target.fillRectangle(x + size - 1 - i, y + i, 1, 1, theme.titleText());
        }
    }
}
