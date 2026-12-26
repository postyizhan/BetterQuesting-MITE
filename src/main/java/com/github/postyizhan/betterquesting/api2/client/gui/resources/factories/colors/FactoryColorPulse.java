package com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.GuiJsonHelper;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorPulse;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.client.themes.ResourceRegistry;
import com.google.gson.JsonObject;

public class FactoryColorPulse implements IFactoryData<IGuiColor, JsonObject> {
    public static final FactoryColorPulse INSTANCE = new FactoryColorPulse();
    private static final ResourceKey RES_ID = new ResourceKey("betterquesting", "color_pulse");

    @Override
    public GuiColorPulse loadFromData(JsonObject data) {
        float period = GuiJsonHelper.getNumber(data, "period", 1F).floatValue();
        float phase = GuiJsonHelper.getNumber(data, "phase", 1F).floatValue();
        IGuiColor color1 = loadChildColor(GuiJsonHelper.getObject(data, "color1"));
        IGuiColor color2 = loadChildColor(GuiJsonHelper.getObject(data, "color2"));
        return new GuiColorPulse(color1, color2, period, phase);
    }

    private static IGuiColor loadChildColor(JsonObject jo) {
        try {
            IFactoryData<IGuiColor, JsonObject> factory = ResourceRegistry.INSTANCE.getColorReg()
                .getFactory(ResourceKey.parse(GuiJsonHelper.getString(jo, "colorType", "minecraft:null")));
            IGuiColor loaded = factory == null ? null : factory.loadFromData(jo);
            return loaded == null ? new GuiColorStatic(0xFFFFFFFF) : loaded;
        } catch (Exception ignored) {
            return new GuiColorStatic(0xFFFFFFFF);
        }
    }

    @Override
    public ResourceKey getRegistryName() {
        return RES_ID;
    }

    @Override
    public GuiColorPulse createNew() {
        return new GuiColorPulse(0xFFFFFFFF, 0xFFFFFFFF, 1F, 1F);
    }
}
