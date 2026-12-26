package com.github.postyizhan.betterquesting.api2.client.gui.resources.textures;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;

public class LayeredTexture implements IGuiTexture {
    private final IGuiTexture[] layers;

    public LayeredTexture(IGuiTexture... layers) {
        this.layers = layers == null ? new IGuiTexture[0] : layers;
    }

    public IGuiTexture[] getLayers() {
        return layers;
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick) {
        if (width <= 0 || height <= 0) return;
        for (IGuiTexture tex : layers) {
            if (tex != null) tex.drawTexture(x, y, width, height, zDepth, partialTick);
        }
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick, IGuiColor color) {
        if (width <= 0 || height <= 0) return;
        for (IGuiTexture tex : layers) {
            if (tex != null) tex.drawTexture(x, y, width, height, zDepth, partialTick, color);
        }
    }

    @Override
    public ResourceKey getTexture() {
        return layers.length <= 0 || layers[0] == null ? null : layers[0].getTexture();
    }

    @Override
    public IGuiRect getBounds() {
        return layers.length <= 0 || layers[0] == null ? null : layers[0].getBounds();
    }
}
