package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ColorTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.client.themes.ResourceRegistry;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public class FactoryColorTexture implements IFactoryData<IGuiTexture, JsonObject> {
    public static final FactoryColorTexture INSTANCE = new FactoryColorTexture();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "texture_color");

    @Override
    public ColorTexture loadFromData(JsonObject data) {
        int[] padding = new int[] { 0, 0, 0, 0 };
        JsonArray jAry = GuiJsonHelper.getArray(data, "padding");
        for (int i = 0; i < jAry.size() && i < padding.length; i++) {
            if (!jAry.get(i).isJsonPrimitive()) continue;
            try {
                padding[i] = jAry.get(i).getAsInt();
            } catch (Exception ignored) {
            }
        }

        IGuiColor color;
        JsonObject jCol = GuiJsonHelper.getObject(data, "color");
        try {
            IFactoryData<IGuiColor, JsonObject> factory = ResourceRegistry.INSTANCE.getColorReg()
                .getFactory(ResourceKey.parse(GuiJsonHelper.getString(jCol, "colorType", "minecraft:null")));
            color = factory == null ? null : factory.loadFromData(jCol);
            if (color == null) color = new GuiColorStatic(0xFFFFFFFF);
        } catch (Exception ignored) {
            color = new GuiColorStatic(0xFFFFFFFF);
        }

        return new ColorTexture(color, new GuiPadding(padding[0], padding[1], padding[2], padding[3]));
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public ColorTexture createNew() {
        return new ColorTexture(new GuiColorStatic(0xFFFFFFFF), new GuiPadding(0, 0, 0, 0));
    }
}
