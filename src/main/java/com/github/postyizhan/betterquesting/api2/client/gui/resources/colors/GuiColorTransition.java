package com.github.postyizhan.betterquesting.api2.client.gui.resources.colors;

import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import org.lwjgl.opengl.GL11;

public class GuiColorTransition implements IGuiColor {
    private final IGuiColor cNorm;
    private final IGuiColor cLow;
    private boolean useLerp = true;
    private float threshold = 1F;
    private IValueIO<Float> driver;

    public GuiColorTransition(IGuiColor cNorm, IGuiColor cLow) {
        this.cNorm = cNorm;
        this.cLow = cLow;
    }

    public GuiColorTransition setupBlending(boolean enable, float threshold) {
        this.useLerp = enable;
        this.threshold = threshold;
        return this;
    }

    public GuiColorTransition setBlendDriver(IValueIO<Float> driver) {
        this.driver = driver;
        return this;
    }

    @Override
    public int getRGB() {
        if (driver != null && driver.readValue() < threshold) {
            if (!useLerp) {
                return cLow.getRGB();
            }
            return RenderUtils.lerpRGB(cLow.getRGB(), cNorm.getRGB(), driver.readValue() / threshold);
        }
        return cNorm.getRGB();
    }

    @Override
    public float getRed() {
        return ((getRGB() >> 16) & 255) / 255F;
    }

    @Override
    public float getGreen() {
        return ((getRGB() >> 8) & 255) / 255F;
    }

    @Override
    public float getBlue() {
        return (getRGB() & 255) / 255F;
    }

    @Override
    public float getAlpha() {
        return ((getRGB() >> 24) & 255) / 255F;
    }

    @Override
    public void applyGlColor() {
        int argb = getRGB();
        GL11.glColor4f(
            ((argb >> 16) & 255) / 255F,
            ((argb >> 8) & 255) / 255F,
            (argb & 255) / 255F,
            ((argb >> 24) & 255) / 255F);
    }
}
