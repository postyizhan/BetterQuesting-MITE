package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer;
import com.github.postyizhan.betterquesting.client.gui.QuestLineIcons;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import net.minecraft.Icon;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.Resource;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.ResourcePackRepositoryEntry;
import net.minecraft.StringUtils;
import net.xiaoyu233.fml.FishModLoader;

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

    static List<String> themes(Minecraft client) {
        List<Path> roots = new ArrayList<>(FishModLoader.getModContainer(BetterQuestingConstants.MOD_ID)
            .map(mod -> mod.getRootPaths()).orElseGet(List::of));
        var repository = client.getResourcePackRepository();
        if (repository != null) {
            Path directory = repository.getDirResourcepacks().toPath();
            for (Object selected : repository.getRepositoryEntries()) {
                if (selected instanceof ResourcePackRepositoryEntry entry) {
                    roots.add(directory.resolve(entry.getResourcePackName()));
                }
            }
        }
        return scanThemes(roots);
    }

    static List<String> scanThemes(List<Path> roots) {
        String prefix = "assets/" + BetterQuestingConstants.RESOURCE_DOMAIN + "/" + ThemeRegistry.DIRECTORY;
        var ids = new TreeSet<String>();
        for (Path root : roots) {
            try {
                if (Files.isRegularFile(root)) {
                    try (var zip = new ZipFile(root.toFile())) {
                        zip.stream().filter(entry -> !entry.isDirectory()).map(ZipEntry::getName)
                            .filter(name -> name.startsWith(prefix))
                            .forEach(name -> addThemeId(ids, name.substring(prefix.length())));
                    }
                } else {
                    Path directory = root.resolve(prefix);
                    if (!Files.isDirectory(directory)) continue;
                    try (var entries = Files.list(directory)) {
                        entries.filter(Files::isRegularFile)
                            .forEach(path -> addThemeId(ids, path.getFileName().toString()));
                    }
                }
            } catch (IOException | UncheckedIOException unavailable) {
                // Other packs and the default theme remain available.
            }
        }
        return List.copyOf(ids);
    }

    private static void addThemeId(TreeSet<String> ids, String name) {
        if (name.endsWith(".json")) {
            String id = name.substring(0, name.length() - ".json".length());
            if (ThemeRegistry.isThemeId(id)) ids.add(id);
        }
    }

    static List<ResourceKey> lineIcons() {
        return FishModLoader.getModContainer(BetterQuestingConstants.MOD_ID)
            .map(mod -> scanLineIcons(mod.getRootPaths())).orElseGet(List::of);
    }

    static List<ResourceKey> scanLineIcons(List<Path> roots) {
        String domain = BetterQuestingConstants.RESOURCE_DOMAIN;
        var paths = new TreeSet<String>();
        for (Path root : roots) {
            Path directory = root.resolve("assets").resolve(domain).resolve(QuestLineIcons.DIRECTORY);
            if (!Files.isDirectory(directory)) continue;
            try (var entries = Files.list(directory)) {
                entries.filter(Files::isRegularFile)
                    .map(path -> QuestLineIcons.DIRECTORY + path.getFileName())
                    .filter(path -> path.endsWith(".png") && EditFieldLimits.validLineIcon(domain + ":" + path))
                    .forEach(paths::add);
            } catch (IOException | UncheckedIOException unavailable) {
                // Other roots and the built-in quest book can still supply choices.
            }
        }
        return paths.stream().map(path -> new ResourceKey(domain, path)).toList();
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
