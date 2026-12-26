package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import net.minecraft.Resource;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;

/**
 * Minimal texture loader retained for {@link MiteCanvasDrawTarget} and {@link MitePanelTexture}
 * (used by {@code MitePartyScreen} / {@code PartyPanel} until M3 replaces the party GUI).
 */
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
}
