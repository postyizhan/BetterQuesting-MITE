package com.github.postyizhan.betterquesting.api2.client.gui.resources.textures;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;

public class SlideShowTexture implements IGuiTexture {
    private final IGuiTexture[] slides;
    private final float interval;

    public SlideShowTexture(float interval, IGuiTexture... slides) {
        this.slides = slides == null ? new IGuiTexture[0] : slides;
        this.interval = interval <= 0F ? 1F : interval;
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zLevel, float partialTick) {
        if (width <= 0 || height <= 0 || slides.length == 0) return;
        IGuiTexture tex = getCurrentFrame();
        if (tex != null) tex.drawTexture(x, y, width, height, zLevel, partialTick);
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick, IGuiColor color) {
        if (width <= 0 || height <= 0 || slides.length == 0) return;
        IGuiTexture tex = getCurrentFrame();
        if (tex != null) tex.drawTexture(x, y, width, height, zDepth, partialTick, color);
    }

    @Override
    public ResourceKey getTexture() {
        IGuiTexture tex = getCurrentFrame();
        return tex == null ? null : tex.getTexture();
    }

    @Override
    public IGuiRect getBounds() {
        IGuiTexture tex = getCurrentFrame();
        return tex == null ? null : tex.getBounds();
    }

    public IGuiTexture getCurrentFrame() {
        if (slides.length == 0) return null;
        int idx = (int) Math.floor((System.currentTimeMillis() / 1000D) % (slides.length * interval) / interval);
        return slides[Math.max(0, Math.min(slides.length - 1, idx))];
    }

    public IGuiTexture[] getAllFrames() {
        return slides;
    }
}
