package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import net.minecraft.Icon;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Resource;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.StringUtils;

final class MiteCanvasResources {
    private MiteCanvasResources() {
    }

    static InputStream open(ResourceManager manager, ResourceKey key) {
        Resource resource = manager == null ? null : manager.getResource(location(key));
        return resource == null ? null : resource.getInputStream();
    }

    static ResourceLocation location(ResourceKey key) {
        // The resource manager handles missing files. Keep failed lookups out of MITE's HUD queue.
        return new ResourceLocation(key.getDomain(), key.getPath(), false);
    }

    static BufferedImage readTexture(ResourceManager manager, ResourceKey key) throws IOException {
        try (InputStream input = open(manager, key)) {
            if (input == null) throw new FileNotFoundException(key.toString());
            BufferedImage image = ImageIO.read(input);
            if (image == null) throw new IOException("unrecognized image format");
            return image;
        }
    }

    static ItemSlotRenderer.Appearance itemAppearance(ItemTypeSpec spec) {
        ItemStack preview;
        Item item;
        try {
            item = spec.itemId == null ? null : MiteItemLookup.findTaskItem(spec.itemId);
            if (item == null) {
                return null;
            }
            int subtype = spec.meta < 0 || spec.meta == ItemTypeSpec.WILDCARD_META ? 0 : spec.meta;
            preview = new ItemStack(item, 1, subtype);
        } catch (RuntimeException unavailableItem) {
            return null;
        }
        preview.setTagCompound(spec.tags);
        return new ItemSlotRenderer.Appearance(displayName(preview), iconTexture(preview, item));
    }

    private static String displayName(ItemStack preview) {
        try {
            String name = preview.getDisplayName();
            return name == null ? null : StringUtils.stripControlCodes(name);
        } catch (RuntimeException invalidName) {
            return null;
        }
    }

    private static ResourceKey iconTexture(ItemStack preview, Item item) {
        try {
            Icon icon = item.getIconIndex(preview);
            return icon == null ? null : itemTexture(icon.getIconName(), item.getSpriteNumber());
        } catch (RuntimeException unavailableIcon) {
            return null;
        }
    }

    static ResourceKey itemTexture(String iconName, int spriteNumber) {
        if (iconName == null || iconName.isBlank() || "missingno".equals(iconName)) {
            return null;
        }
        String directory = switch (spriteNumber) {
            case 0 -> "blocks";
            case 1 -> "items";
            default -> null;
        };
        if (directory == null) {
            return null;
        }
        ResourceKey sprite = ResourceKey.parse(iconName);
        if (sprite.getPath().isBlank()) {
            return null;
        }
        return new ResourceKey(sprite.getDomain(), "textures/" + directory + "/" + sprite.getPath() + ".png");
    }
}
