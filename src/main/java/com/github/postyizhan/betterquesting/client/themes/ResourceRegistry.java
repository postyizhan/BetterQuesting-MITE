package com.github.postyizhan.betterquesting.client.themes;

import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.registry.IRegistry;
import com.github.postyizhan.betterquesting.api.registry.SimpleRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors.FactoryColorPulse;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors.FactoryColorSequence;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.colors.FactoryColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.lines.FactoryDirectionalLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.lines.FactorySimpleLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactoryColorTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactoryLayeredTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactorySimpleTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactorySlicedTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.factories.textures.FactorySlideShowTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IResourceReg;
import com.google.gson.JsonObject;

public class ResourceRegistry implements IResourceReg {
    public static final ResourceRegistry INSTANCE = new ResourceRegistry();

    private final IRegistry<IFactoryData<IGuiTexture, JsonObject>, IGuiTexture> texReg = new SimpleRegistry<>();
    private final IRegistry<IFactoryData<IGuiColor, JsonObject>, IGuiColor> colReg = new SimpleRegistry<>();
    private final IRegistry<IFactoryData<IGuiLine, JsonObject>, IGuiLine> linReg = new SimpleRegistry<>();

    public ResourceRegistry() {
        texReg.register(FactorySimpleTexture.INSTANCE);
        texReg.register(FactorySlicedTexture.INSTANCE);
        texReg.register(FactoryLayeredTexture.INSTANCE);
        texReg.register(FactorySlideShowTexture.INSTANCE);
        texReg.register(FactoryColorTexture.INSTANCE);

        colReg.register(FactoryColorStatic.INSTANCE);
        colReg.register(FactoryColorSequence.INSTANCE);
        colReg.register(FactoryColorPulse.INSTANCE);

        linReg.register(FactorySimpleLine.INSTANCE);
        linReg.register(FactoryDirectionalLine.INSTANCE);
    }

    @Override
    public IRegistry<IFactoryData<IGuiTexture, JsonObject>, IGuiTexture> getTexReg() {
        return texReg;
    }

    @Override
    public IRegistry<IFactoryData<IGuiColor, JsonObject>, IGuiColor> getColorReg() {
        return colReg;
    }

    @Override
    public IRegistry<IFactoryData<IGuiLine, JsonObject>, IGuiLine> getLineReg() {
        return linReg;
    }
}
