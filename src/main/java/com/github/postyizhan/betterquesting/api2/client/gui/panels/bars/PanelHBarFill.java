package com.github.postyizhan.betterquesting.api2.client.gui.panels.bars;

import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import java.util.List;
import net.minecraft.MathHelper;
import org.lwjgl.opengl.GL11;

public class PanelHBarFill implements IBarFill {
    private final IGuiRect transform;
    private boolean enabled = true;

    private IGuiTexture texBack;
    private IGuiTexture texFill;
    private IValueIO<Float> fillDriver;
    private boolean flipBar = false;
    private IGuiColor color = new GuiColorStatic(0xFFFFFFFF);

    public PanelHBarFill(IGuiRect rect) {
        this.texBack = PresetTexture.METER_H_0.getTexture();
        this.texFill = PresetTexture.METER_H_1.getTexture();
        this.transform = rect;
    }

    @Override
    public PanelHBarFill setFillDriver(IValueIO<Float> driver) {
        this.fillDriver = driver;
        return this;
    }

    @Override
    public PanelHBarFill setFlipped(boolean flipped) {
        this.flipBar = flipped;
        return this;
    }

    @Override
    public PanelHBarFill setFillColor(IGuiColor color) {
        this.color = color;
        return this;
    }

    @Override
    public PanelHBarFill setBarTexture(IGuiTexture back, IGuiTexture front) {
        this.texBack = back;
        this.texFill = front;
        return this;
    }

    @Override
    public void initPanel() {
    }

    @Override
    public void setEnabled(boolean state) {
        this.enabled = state;
    }

    @Override
    public boolean isEnabled() {
        return this.enabled;
    }

    @Override
    public IGuiRect getTransform() {
        return transform;
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        IGuiRect bounds = this.getTransform();
        GL11.glPushMatrix();
        GL11.glColor4f(1F, 1F, 1F, 1F);

        if (texBack != null) {
            texBack.drawTexture(bounds.getX(), bounds.getY(), bounds.getWidth(), bounds.getHeight(), 0F, partialTick);
        }

        float f = fillDriver == null ? 0F : MathHelper.clamp_float(fillDriver.readValue(), 0F, 1F);
        int fillW = (int) (bounds.getWidth() * f);
        GuiRectangle scissorRect = this.flipBar
            ? new GuiRectangle(bounds.getX() + (bounds.getWidth() - fillW), bounds.getY(), fillW, bounds.getHeight(), 0)
            : new GuiRectangle(bounds.getX(), bounds.getY(), fillW, bounds.getHeight(), 0);

        RenderUtils.startScissor(scissorRect);
        try {
            if (texFill != null) {
                texFill.drawTexture(
                    bounds.getX(),
                    bounds.getY(),
                    bounds.getWidth(),
                    bounds.getHeight(),
                    0F,
                    partialTick,
                    color);
            }
        } finally {
            RenderUtils.endScissor();
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        return false;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int click) {
        return false;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        return false;
    }

    @Override
    public boolean onKeyTyped(char c, int keycode) {
        return false;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        return null;
    }
}
