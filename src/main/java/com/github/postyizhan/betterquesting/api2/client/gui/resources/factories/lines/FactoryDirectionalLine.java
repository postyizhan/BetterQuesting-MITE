package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.lines;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.DirectionalLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.google.gson.JsonObject;

public class FactoryDirectionalLine implements IFactoryData<IGuiLine, JsonObject> {
    public static final FactoryDirectionalLine INSTANCE = new FactoryDirectionalLine();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "line_directional");

    @Override
    public DirectionalLine loadFromData(JsonObject data) {
        float arrowWidth = GuiJsonHelper.getNumber(data, "arrowWidth", DirectionalLine.DEF_ARROW_WIDTH).floatValue();
        float arrowSize = GuiJsonHelper.getNumber(data, "arrowSize", DirectionalLine.DEF_ARROW_SIZE).floatValue();
        float arrowOpacity = GuiJsonHelper.getNumber(data, "arrowOpacity", DirectionalLine.DEF_ARROW_OPACITY).floatValue();
        float widthScale = GuiJsonHelper.getNumber(data, "widthScale", DirectionalLine.DEF_WIDTH_SCALE).floatValue();
        return new DirectionalLine(arrowWidth, arrowSize, arrowOpacity, widthScale);
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public DirectionalLine createNew() {
        return new DirectionalLine();
    }
}
