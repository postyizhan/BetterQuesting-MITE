package com.github.postyizhan.betterquesting.api2.client.gui.resources.textures;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import org.lwjgl.opengl.GL11;

public class ColorTexture implements IGuiTexture {
    private final IGuiColor baseColor;
    private final GuiRectangle rect = new GuiRectangle(0, 0, 0, 0);
    private final GuiPadding pad;
    private final IGuiRect bounds = new GuiRectangle(0, 0, 16, 16);

    public ColorTexture(IGuiColor baseColor) {
        this(baseColor, new GuiPadding(0, 0, 0, 0));
    }

    public ColorTexture(IGuiColor baseColor, GuiPadding padding) {
        this.baseColor = baseColor;
        this.pad = padding;
    }

    public IGuiColor getBaseColor() {
        return baseColor;
    }

    public GuiPadding getPadding() {
        return pad;
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick) {
        drawTexture(x, y, width, height, zDepth, partialTick, baseColor);
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zDepth, float partialTick, IGuiColor color) {
        if (width <= 0 || height <= 0) return;

        GL11.glPushMatrix();
        rect.x = x + pad.l;
        rect.y = y + pad.t;
        rect.w = width - (pad.r + pad.l);
        // Fixed upstream typo (was pad.b + pad.r).
        rect.h = height - (pad.b + pad.t);
        RenderUtils.drawColoredRect(rect, color);
        GL11.glPopMatrix();
    }

    @Override
    public ResourceKey getTexture() {
        return PresetTexture.TX_SIMPLE;
    }

    @Override
    public IGuiRect getBounds() {
        return bounds;
    }
}
