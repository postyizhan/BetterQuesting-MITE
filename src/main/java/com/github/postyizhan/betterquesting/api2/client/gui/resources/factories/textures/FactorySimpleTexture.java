package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public class FactorySimpleTexture implements IFactoryData<IGuiTexture, JsonObject> {
    public static final FactorySimpleTexture INSTANCE = new FactorySimpleTexture();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "texture_simple");

    @Override
    public SimpleTexture loadFromData(JsonObject data) {
        ResourceKey atlas = ResourceKey.parse(
            GuiJsonHelper.getString(data, "atlas", PresetTexture.TX_NULL.toString()));
        boolean aspect = !GuiJsonHelper.getBoolean(data, "stretch", false);

        int[] bounds = new int[] { 0, 0, 16, 16 };
        JsonArray jAry = GuiJsonHelper.getArray(data, "bounds");
        for (int i = 0; i < jAry.size() && i < bounds.length; i++) {
            if (!jAry.get(i).isJsonPrimitive()) continue;
            try {
                bounds[i] = jAry.get(i).getAsInt();
            } catch (Exception ignored) {
            }
        }

        return new SimpleTexture(atlas, new GuiRectangle(bounds[0], bounds[1], bounds[2], bounds[3]))
            .maintainAspect(aspect);
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public SimpleTexture createNew() {
        return new SimpleTexture(PresetTexture.TX_NULL, new GuiRectangle(0, 0, 16, 16));
    }
}
