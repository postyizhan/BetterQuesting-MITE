package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.LayeredTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.client.themes.ResourceRegistry;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

public class FactoryLayeredTexture implements IFactoryData<IGuiTexture, JsonObject> {
    public static final FactoryLayeredTexture INSTANCE = new FactoryLayeredTexture();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "texture_layered");
    private static final IGuiTexture NULL_TX = new SimpleTexture(PresetTexture.TX_NULL, new GuiRectangle(0, 0, 16, 16))
        .maintainAspect(false);

    @Override
    public LayeredTexture loadFromData(JsonObject data) {
        List<IGuiTexture> layers = new ArrayList<>();
        JsonArray jAry = GuiJsonHelper.getArray(data, "layers");
        for (JsonElement je : jAry) {
            if (!je.isJsonObject()) continue;
            JsonObject jo = je.getAsJsonObject();
            try {
                IFactoryData<IGuiTexture, JsonObject> factory = ResourceRegistry.INSTANCE.getTexReg()
                    .getFactory(ResourceKey.parse(GuiJsonHelper.getString(jo, "textureType", "minecraft:null")));
                IGuiTexture loaded = factory == null ? null : factory.loadFromData(jo);
                layers.add(loaded == null ? NULL_TX : loaded);
            } catch (Exception ignored) {
                layers.add(NULL_TX);
            }
        }
        return new LayeredTexture(layers.toArray(new IGuiTexture[0]));
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public LayeredTexture createNew() {
        return new LayeredTexture();
    }
}
