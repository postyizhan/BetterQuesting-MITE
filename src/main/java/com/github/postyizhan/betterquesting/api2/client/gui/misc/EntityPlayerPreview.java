package com.github.postyizhan.betterquesting.api2.client.gui.misc;

import net.minecraft.EntityOtherPlayerMP;
import net.minecraft.World;

/**
 * Preview player entity for {@code PanelPlayerPortrait}, placed under {@code api2.client.gui}
 * for dedicated-server isolation. Adapted for MITE 1.6.4 (no {@code GameProfile}; guarantees a
 * non-empty username so {@code AbstractClientPlayer.setupCustomSkin()} initializes
 * {@code downloadImageCape} and avoids NPE in {@code RenderPlayer.renderSpecials}).
 */
public class EntityPlayerPreview extends EntityOtherPlayerMP {
    public EntityPlayerPreview(World worldIn) {
        this(worldIn, "Steve");
    }

    public EntityPlayerPreview(World worldIn, String username) {
        super(worldIn, sanitizeUsername(username));
    }

    private static String sanitizeUsername(String username) {
        if (username == null || username.isBlank()) {
            return "Steve";
        }
        return username;
    }

    @Override
    public String getTranslatedEntityName() {
        return "";
    }

    @Override
    public boolean getHideCape() {
        return true;
    }
}
