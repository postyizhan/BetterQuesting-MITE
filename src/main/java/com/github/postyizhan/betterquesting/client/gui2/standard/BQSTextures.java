package com.github.postyizhan.betterquesting.client.gui2.standard;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IThemeRegistry;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;

/**
 * Standard task/reward icon textures ported from upstream
 * {@code bq_standard.client.theme.BQSTextures} (lines 14-51).
 */
public enum BQSTextures {
    LOOT_CHEST("loot_chest"),
    LOOT_GLOW("loot_glow"),
    HAND_LEFT("hand_left"),
    HAND_RIGHT("hand_right"),
    ATK_SYMB("attack_symb"),
    USE_SYMB("use_symb");

    public static final ResourceKey TX_UI_ELEMENTS = new ResourceKey("bq_standard", "textures/gui/gui_elements.png");

    private final ResourceKey key;

    BQSTextures(String path) {
        this.key = new ResourceKey("bq_standard", path);
    }

    public ResourceKey getKey() {
        return key;
    }

    public IGuiTexture getTexture() {
        return ThemeRegistry.INSTANCE.getTexture(key);
    }

    public static void registerTextures() {
        registerTextures(ThemeRegistry.INSTANCE);
    }

    public static void registerTextures(IThemeRegistry registry) {
        registry.setDefaultTexture(LOOT_CHEST.key, new SimpleTexture(TX_UI_ELEMENTS, new GuiRectangle(0, 0, 128, 68)));
        registry.setDefaultTexture(LOOT_GLOW.key, new SimpleTexture(TX_UI_ELEMENTS, new GuiRectangle(128, 0, 32, 32)));
        registry.setDefaultTexture(HAND_LEFT.key, new SimpleTexture(TX_UI_ELEMENTS, new GuiRectangle(0, 80, 16, 16)));
        registry.setDefaultTexture(HAND_RIGHT.key, new SimpleTexture(TX_UI_ELEMENTS, new GuiRectangle(16, 80, 16, 16)));
        registry.setDefaultTexture(ATK_SYMB.key, new SimpleTexture(TX_UI_ELEMENTS, new GuiRectangle(32, 80, 16, 16)));
        registry.setDefaultTexture(USE_SYMB.key, new SimpleTexture(TX_UI_ELEMENTS, new GuiRectangle(48, 80, 16, 16)));
    }
}
