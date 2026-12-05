package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.DefaultResourcePack;
import net.minecraft.FallbackResourceManager;
import net.minecraft.MetadataSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MiteCanvasItemResourcesTest {
    @Test
    void usesTheIconNameAndTheItemsSpriteSheetType() {
        assertEquals(new ResourceKey("minecraft", "textures/items/iron_ingot.png"),
            MiteCanvasResources.itemTexture("iron_ingot", 1));
        assertEquals(new ResourceKey("minecraft", "textures/blocks/stone.png"),
            MiteCanvasResources.itemTexture("stone", 0));
        assertEquals(new ResourceKey("testmod", "textures/items/tools/hammer.png"),
            MiteCanvasResources.itemTexture("testmod:tools/hammer", 1));
    }

    @Test
    void itemAndBlockPathsReadRealPngsFromTheDefaultPack(@TempDir Path assets) throws IOException {
        FallbackResourceManager resources = new FallbackResourceManager(new MetadataSerializer());
        resources.addResourcePack(new DefaultResourcePack(assets.toFile()));
        for (ResourceKey key : List.of(MiteCanvasResources.itemTexture("iron_ingot", 1),
            MiteCanvasResources.itemTexture("stone", 0))) {
            try (InputStream png = MiteCanvasResources.open(resources, key)) {
                assertNotNull(png, key.toString());
                assertNotNull(ImageIO.read(png), key.toString());
            }
        }
    }

    @Test
    void missingNamesAndUnsupportedSpriteTypesLeaveTheFallbackAvailable() {
        assertNull(MiteCanvasResources.itemTexture(null, 1));
        assertNull(MiteCanvasResources.itemTexture("   ", 0));
        assertNull(MiteCanvasResources.itemTexture("missingno", 1));
        assertNull(MiteCanvasResources.itemTexture("testmod:", 1));
        assertNull(MiteCanvasResources.itemTexture("iron_ingot", 2));
        assertNull(MiteCanvasResources.itemAppearance(new ItemTypeSpec()));
        assertFalse(new MiteCanvasDrawTarget().drawItemIcon(new CanvasRect(0, 0, 16, 16), null));
    }
}
