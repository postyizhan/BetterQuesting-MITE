package com.github.postyizhan.betterquesting.api2.client.gui.resources.textures;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;

/** Wraps an existing {@link IGuiTexture} with an {@link IGuiColor}. */
public class GuiTextureColored implements IGuiTexture {
    private final IGuiTexture texture;
    private final IGuiColor color;

    public GuiTextureColored(IGuiTexture texture, IGuiColor color) {
        this.texture = texture;
        this.color = color;
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick) {
        if (width <= 0 || height <= 0) return;
        texture.drawTexture(x, y, width, height, zDepth, partialTick, color);
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick, IGuiColor c) {
        if (width <= 0 || height <= 0) return;
        texture.drawTexture(x, y, width, height, zDepth, partialTick, c);
    }

    @Override
    public ResourceKey getTexture() {
        return texture.getTexture();
    }

    @Override
    public IGuiRect getBounds() {
        return texture.getBounds();
    }
}
