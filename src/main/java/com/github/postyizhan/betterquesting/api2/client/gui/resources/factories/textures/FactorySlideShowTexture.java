package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SlideShowTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.client.themes.ResourceRegistry;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

public class FactorySlideShowTexture implements IFactoryData<IGuiTexture, JsonObject> {
    public static final FactorySlideShowTexture INSTANCE = new FactorySlideShowTexture();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "texture_slides");
    private static final IGuiTexture NULL_TX = new SimpleTexture(PresetTexture.TX_NULL, new GuiRectangle(0, 0, 16, 16))
        .maintainAspect(false);

    @Override
    public SlideShowTexture loadFromData(JsonObject data) {
        List<IGuiTexture> slides = new ArrayList<>();
        float interval = GuiJsonHelper.getNumber(data, "interval", 1F).floatValue();
        JsonArray jAry = GuiJsonHelper.getArray(data, "slides");
        for (JsonElement je : jAry) {
            if (!je.isJsonObject()) continue;
            JsonObject jo = je.getAsJsonObject();
            try {
                IFactoryData<IGuiTexture, JsonObject> factory = ResourceRegistry.INSTANCE.getTexReg()
                    .getFactory(ResourceKey.parse(GuiJsonHelper.getString(jo, "textureType", "minecraft:null")));
                IGuiTexture loaded = factory == null ? null : factory.loadFromData(jo);
                slides.add(loaded == null ? NULL_TX : loaded);
            } catch (Exception ignored) {
                slides.add(NULL_TX);
            }
        }
        return new SlideShowTexture(interval, slides.toArray(new IGuiTexture[0]));
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public SlideShowTexture createNew() {
        return new SlideShowTexture(1F);
    }
}
