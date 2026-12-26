package com.github.postyizhan.betterquesting.api2.client.gui.resources.textures;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;

public interface IGuiTexture {
    void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick);

    void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick, IGuiColor color);

    ResourceKey getTexture();

    IGuiRect getBounds();
}
