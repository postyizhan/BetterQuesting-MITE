package com.github.postyizhan.betterquesting.api2.client.gui.resources.textures;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.platform.fml.client.MiteResourceLocations;
import net.minecraft.Minecraft;
import org.lwjgl.opengl.GL11;

public class SimpleTexture implements IGuiTexture {
    private static final IGuiColor DEF_COLOR = new GuiColorStatic(255, 255, 255, 255);

    private final ResourceKey texture;
    private final IGuiRect texBounds;
    private boolean maintainAspect = false;

    public SimpleTexture(ResourceKey texture, IGuiRect bounds) {
        this.texture = texture;
        this.texBounds = bounds;
    }

    public SimpleTexture maintainAspect(boolean enable) {
        this.maintainAspect = enable;
        return this;
    }

    public boolean isMaintainingAspect() {
        return maintainAspect;
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zLevel, float partialTick) {
        drawTexture(x, y, width, height, zLevel, partialTick, DEF_COLOR);
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zLevel, float partialTick, IGuiColor color) {
        if (width <= 0 || height <= 0) return;

        GL11.glPushMatrix();

        float sx = (float) width / (float) texBounds.getWidth();
        float sy = (float) height / (float) texBounds.getHeight();
        if (maintainAspect) {
            float sa = Math.min(sx, sy);
            float dx = (sx - sa) * texBounds.getWidth() / 2F;
            float dy = (sy - sa) * texBounds.getHeight() / 2F;
            sx = sa;
            sy = sa;
            GL11.glTranslatef(x + dx, y + dy, 0F);
        } else {
            GL11.glTranslatef(x, y, 0F);
        }

        GL11.glScalef(sx, sy, 1F);
        color.applyGlColor();

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        Minecraft.getMinecraft().getTextureManager().bindTexture(MiteResourceLocations.texture(texture));
        RenderUtils.drawTexturedModalRect(
            0, 0,
            texBounds.getX(), texBounds.getY(),
            texBounds.getWidth(), texBounds.getHeight(),
            zLevel);

        GL11.glPopMatrix();
    }

    @Override
    public ResourceKey getTexture() {
        return this.texture;
    }

    @Override
    public IGuiRect getBounds() {
        return this.texBounds;
    }
}
