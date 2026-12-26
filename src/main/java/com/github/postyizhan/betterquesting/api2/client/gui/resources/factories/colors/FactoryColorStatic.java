package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.google.gson.JsonObject;

public class FactoryColorStatic implements IFactoryData<IGuiColor, JsonObject> {
    public static final FactoryColorStatic INSTANCE = new FactoryColorStatic();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "color_static");

    @Override
    public GuiColorStatic loadFromData(JsonObject data) {
        int color;
        try {
            color = (int) Long.parseLong(GuiJsonHelper.getString(data, "color", "FFFFFFFF"), 16);
        } catch (NumberFormatException ignored) {
            color = 0xFFFFFFFF;
        }
        return new GuiColorStatic(color);
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public GuiColorStatic createNew() {
        return new GuiColorStatic(0xFFFFFFFF);
    }
}
