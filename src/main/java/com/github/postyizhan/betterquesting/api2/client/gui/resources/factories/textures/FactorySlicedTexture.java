package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SlicedTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SlicedTexture.SliceMode;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public class FactorySlicedTexture implements IFactoryData<IGuiTexture, JsonObject> {
    public static final FactorySlicedTexture INSTANCE = new FactorySlicedTexture();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "texture_sliced");

    @Override
    public SlicedTexture loadFromData(JsonObject data) {
        ResourceKey atlas = ResourceKey.parse(
            GuiJsonHelper.getString(data, "atlas", PresetTexture.TX_NULL.toString()));
        int rawSliceMode = GuiJsonHelper.getNumber(data, "sliceMode", 0).intValue();
        // Fixed upstream off-by-one clamp (was SliceMode.VALUES.length).
        int sliceMode = Math.max(0, Math.min(SliceMode.VALUES.length - 1, rawSliceMode));

        int[] bounds = new int[] { 0, 0, 16, 16 };
        JsonArray jAry = GuiJsonHelper.getArray(data, "bounds");
        for (int i = 0; i < jAry.size() && i < bounds.length; i++) {
            if (!jAry.get(i).isJsonPrimitive()) continue;
            try {
                bounds[i] = jAry.get(i).getAsInt();
            } catch (Exception ignored) {
            }
        }

        int[] padding = new int[] { 0, 0, 16, 16 };
        JsonArray jAry2 = GuiJsonHelper.getArray(data, "padding");
        // Fixed upstream loop bound bug (was jAry.size()).
        for (int i = 0; i < jAry2.size() && i < padding.length; i++) {
            if (!jAry2.get(i).isJsonPrimitive()) continue;
            try {
                padding[i] = jAry2.get(i).getAsInt();
            } catch (Exception ignored) {
            }
        }

        return new SlicedTexture(
            atlas,
            new GuiRectangle(bounds[0], bounds[1], bounds[2], bounds[3]),
            new GuiPadding(padding[0], padding[1], padding[2], padding[3]))
            .setSliceMode(SliceMode.VALUES[sliceMode]);
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public SlicedTexture createNew() {
        return new SlicedTexture(PresetTexture.TX_NULL, new GuiRectangle(0, 0, 16, 16), new GuiPadding(1, 1, 1, 1));
    }
}
