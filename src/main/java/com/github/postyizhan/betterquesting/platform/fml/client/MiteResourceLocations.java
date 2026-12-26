package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.Objects;
import net.minecraft.ResourceLocation;

/**
 * Central conversion point from logical {@link ResourceKey} identifiers to MITE
 * {@link ResourceLocation} instances with resource verification disabled ({@code verify = false}).
 *
 * <p>MITE's 1-arg and 2-arg {@code ResourceLocation} constructors queue entries into a singleplayer
 * HUD verification list that only checks {@code mcDefaultResourcePack} and
 * {@code MITE_resource_pack}, spamming red errors for mod assets. Always construct mod texture
 * locations through this class.</p>
 */
public final class MiteResourceLocations {
    private MiteResourceLocations() {
    }

    public static ResourceLocation texture(ResourceKey key) {
        Objects.requireNonNull(key, "key");
        return new ResourceLocation(key.getDomain(), key.getPath(), false);
    }

    public static ResourceLocation unverified(String domain, String path) {
        Objects.requireNonNull(domain, "domain");
        Objects.requireNonNull(path, "path");
        return new ResourceLocation(domain, path, false);
    }

    public static ResourceLocation unverified(String combined) {
        Objects.requireNonNull(combined, "combined");
        return texture(ResourceKey.parse(combined));
    }
}
