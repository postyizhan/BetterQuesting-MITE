package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorSequence;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.client.themes.ResourceRegistry;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

public class FactoryColorSequence implements IFactoryData<IGuiColor, JsonObject> {
    public static final FactoryColorSequence INSTANCE = new FactoryColorSequence();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "color_sequence");
    private static final IGuiColor NULL_COL = new GuiColorStatic(0xFFFFFFFF);

    @Override
    public GuiColorSequence loadFromData(JsonObject data) {
        List<IGuiColor> colors = new ArrayList<>();
        float interval = GuiJsonHelper.getNumber(data, "interval", 1F).floatValue();
        JsonArray jAry = GuiJsonHelper.getArray(data, "colors");
        for (JsonElement je : jAry) {
            if (!je.isJsonObject()) continue;
            JsonObject jo = je.getAsJsonObject();
            try {
                IFactoryData<IGuiColor, JsonObject> factory = ResourceRegistry.INSTANCE.getColorReg()
                    .getFactory(ResourceKey.parse(GuiJsonHelper.getString(jo, "colorType", "minecraft:null")));
                IGuiColor loaded = factory == null ? null : factory.loadFromData(jo);
                colors.add(loaded == null ? NULL_COL : loaded);
            } catch (Exception ignored) {
                colors.add(NULL_COL);
            }
        }
        return new GuiColorSequence(interval, colors.toArray(new IGuiColor[0]));
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public GuiColorSequence createNew() {
        return new GuiColorSequence(1F);
    }
}
