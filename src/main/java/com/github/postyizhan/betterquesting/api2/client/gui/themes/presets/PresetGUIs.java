package com.github.postyizhan.betterquesting.api2.client.gui.themes.presets;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.GuiKey;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsCallback;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsFileBrowser;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNone;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import net.minecraft.Entity;
import net.minecraft.NBTBase;

public final class PresetGUIs {
    public static final GuiKey<GArgsNone> HOME = key("home");
    public static final GuiKey<GArgsNBT<NBTBase>> EDIT_NBT = key("edit_nbt");
    public static final GuiKey<GArgsCallback<BigItemStack>> EDIT_ITEM = key("edit_item");
    public static final GuiKey<GArgsCallback<Entity>> EDIT_ENTITY = key("edit_entity");
    public static final GuiKey<GArgsCallback<String>> EDIT_TEXT = key("edit_text");
    public static final GuiKey<GArgsFileBrowser> FILE_EXPLORE = key("file_explore");

    private PresetGUIs() {
    }

    private static <T> GuiKey<T> key(String path) {
        return new GuiKey<>(new ResourceKey(BetterQuestingConstants.RESOURCE_DOMAIN, path));
    }
}
