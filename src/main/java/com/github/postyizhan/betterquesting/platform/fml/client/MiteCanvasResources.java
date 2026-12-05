package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.io.InputStream;
import net.minecraft.Resource;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;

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
}
