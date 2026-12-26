package com.github.postyizhan.betterquesting.api2.client.gui.themes;

import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.registry.IRegistry;
import com.google.gson.JsonObject;

/** Registry for BQ GUI resource type loaders, primarily for JSON theme loading. */
public interface IResourceReg {
    IRegistry<IFactoryData<IGuiTexture, JsonObject>, IGuiTexture> getTexReg();

    IRegistry<IFactoryData<IGuiColor, JsonObject>, IGuiColor> getColorReg();

    IRegistry<IFactoryData<IGuiLine, JsonObject>, IGuiLine> getLineReg();
}
