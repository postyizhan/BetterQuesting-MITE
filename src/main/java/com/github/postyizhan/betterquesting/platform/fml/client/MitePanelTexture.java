package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import net.minecraft.AbstractTexture;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.TextureUtil;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Owned by the texture manager so both the image and its tiled center follow resource reloads. */
final class MitePanelTexture extends AbstractTexture {
    private static final Logger LOGGER = LogManager.getLogger(MitePanelTexture.class);
    private final ResourceKey key;
    private final int border;
    private final boolean tileCenter;
    private int width;
    private int height;
    private int centerId;
    private boolean warned;

    MitePanelTexture(ResourceKey key, int border, boolean tileCenter) {
        this.key = key;
        this.border = border;
        this.tileCenter = tileCenter;
    }

    static ResourceLocation location(ResourceKey key, int border, boolean tileCenter) {
        String mode = tileCenter ? "tile" : "stretch";
        return new ResourceLocation(BetterQuestingConstants.RESOURCE_DOMAIN,
            "generated/panels/" + mode + "/" + border + "/" + key.getDomain() + "/" + key.getPath(), false);
    }

    @Override
    public void loadTexture(ResourceManager manager) {
        width = 0;
        height = 0;
        BufferedImage image = loadImage(manager);
        if (image == null) return;
        TextureUtil.uploadTextureImageAllocate(getGlTextureId(), image, false, true);
        if (tileCenter) {
            // Repeating a standalone center needs only one quad and never samples the borders.
            if (centerId == 0) centerId = TextureUtil.glGenTextures();
            BufferedImage center = image.getSubimage(border, border,
                image.getWidth() - 2 * border, image.getHeight() - 2 * border);
            TextureUtil.uploadTextureImageAllocate(centerId, center, false, false);
        }
        width = image.getWidth();
        height = image.getHeight();
    }

    BufferedImage loadImage(ResourceManager manager) {
        try {
            BufferedImage image = MiteCanvasResources.readTexture(manager, key);
            if (image.getWidth() <= 2 * border || image.getHeight() <= 2 * border
                || image.getWidth() > CanvasRect.MAX_DIMENSION || image.getHeight() > CanvasRect.MAX_DIMENSION) {
                throw new IOException("invalid nine-slice dimensions for border " + border);
            }
            warned = false;
            return image;
        } catch (IOException | RuntimeException failure) {
            if (!warned) {
                LOGGER.warn("Could not load quest book panel texture {}, using solid colors ({})",
                    key, failure.getMessage());
                warned = true;
            }
            return null;
        }
    }

    int width() { return width; }

    int height() { return height; }

    int centerId() { return centerId; }
}
