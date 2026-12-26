package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.lines;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.SimpleLine;
import com.google.gson.JsonObject;

public class FactorySimpleLine implements IFactoryData<IGuiLine, JsonObject> {
    public static final FactorySimpleLine INSTANCE = new FactorySimpleLine();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "line_simple");

    @Override
    public SimpleLine loadFromData(JsonObject data) {
        int stippleScale = GuiJsonHelper.getNumber(data, "stippleScale", 1).intValue();
        short stippleMask;
        try {
            stippleMask = (short) Integer.parseInt(
                GuiJsonHelper.getString(data, "stippleMask", "1111111111111111"), 2);
        } catch (NumberFormatException ignored) {
            stippleMask = (short) 0xFFFF;
        }
        return new SimpleLine(stippleScale, stippleMask);
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public SimpleLine createNew() {
        return new SimpleLine();
    }
}
