package com.github.postyizhan.betterquesting.api2.client.gui.misc;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.platform.fml.client.MiteResourceLocations;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.minecraft.Minecraft;
import net.minecraft.ReloadableResourceManager;
import net.minecraft.Resource;
import net.minecraft.ResourceManager;
import net.minecraft.ResourceManagerReloadListener;

/**
 * Caches PNG texture dimensions by {@link ResourceKey}, converting to MITE unverified
 * {@code ResourceLocation}s only when querying {@link ResourceManager}.
 */
public final class TextureSizeHelper {
    private static final Map<ResourceKey, GuiRectangle> DIMENSIONS = new HashMap<>();
    private static boolean listenerRegistered;

    private TextureSizeHelper() {
    }

    public static void ensureReloadListener() {
        if (listenerRegistered) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.getResourceManager() instanceof ReloadableResourceManager reloadable) {
            reloadable.registerReloadListener(new ResourceManagerReloadListener() {
                @Override
                public void onResourceManagerReload(ResourceManager manager) {
                    clearCache();
                }
            });
            listenerRegistered = true;
        }
    }

    public static void clearCache() {
        DIMENSIONS.clear();
    }

    public static IGuiRect getDimension(ResourceKey texture) {
        if (texture == null) {
            return new GuiRectangle(0, 0, 1, 1);
        }
        ensureReloadListener();
        if (!DIMENSIONS.containsKey(texture)) {
            try {
                DIMENSIONS.put(texture, loadDimension(texture));
            } catch (Exception ignored) {
                DIMENSIONS.put(texture, null);
            }
        }
        GuiRectangle dimension = DIMENSIONS.get(texture);
        return dimension != null ? dimension : new GuiRectangle(0, 0, 1, 1);
    }

    private static GuiRectangle loadDimension(ResourceKey texture) throws IOException {
        Resource resource = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(MiteResourceLocations.texture(texture));
        if (resource == null) return null;
        try (InputStream is = resource.getInputStream(); ImageInputStream iis = ImageIO.createImageInputStream(is)) {
            if (iis == null) return null;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis);
                return new GuiRectangle(0, 0, reader.getWidth(0), reader.getHeight(0));
            } finally {
                reader.dispose();
            }
        }
    }

    public static final class ResourceDimension {
        public final int height;
        public final int width;

        public ResourceDimension(int height, int width) {
            this.height = height;
            this.width = width;
        }
    }
}
