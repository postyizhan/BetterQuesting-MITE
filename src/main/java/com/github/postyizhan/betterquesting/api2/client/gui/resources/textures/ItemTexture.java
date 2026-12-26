package com.github.postyizhan.betterquesting.api2.client.gui.resources.textures;

import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import net.minecraft.Minecraft;
import org.lwjgl.opengl.GL11;

/** Wrapper allowing items to be rendered anywhere an {@link IGuiTexture} is expected. */
public class ItemTexture implements IGuiTexture {
    private static final IGuiColor DEF_COLOR = new GuiColorStatic(255, 255, 255, 255);

    private final BigItemStack stack;
    private final boolean showCount;
    private final boolean keepAspect;
    private float zDepth = 16F;
    private final IGuiRect bounds = new GuiRectangle(0, 0, 16, 16);

    public ItemTexture(BigItemStack stack) {
        this(stack, false, true);
    }

    public ItemTexture(BigItemStack stack, boolean showCount, boolean keepAspect) {
        this.stack = stack;
        this.showCount = showCount;
        this.keepAspect = keepAspect;
    }

    public ItemTexture setDepth(float z) {
        this.zDepth = z;
        return this;
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zLevel, float partialTick) {
        drawTexture(x, y, width, height, zLevel, partialTick, DEF_COLOR);
    }

    @Override
    public void drawTexture(int x, int y, int width, int height, float zLevel, float partialTick, IGuiColor color) {
        if (width <= 0 || height <= 0 || stack == null) return;

        float sx = width / 16F;
        float sy = height / 16F;
        double dx = 0;
        double dy = 0;
        if (keepAspect) {
            float sa = Math.min(sx, sy);
            dx = Math.floor((sx - sa) * 8F);
            dy = Math.floor((sy - sa) * 8F);
            sx = sa;
            sy = sa;
        }

        GL11.glPushMatrix();
        GL11.glTranslated(x + dx, y + dy, 0);
        GL11.glScalef(sx, sy, 1F);
        color.applyGlColor();

        RenderUtils.renderItemStack(
            Minecraft.getMinecraft(),
            stack.getBaseStack(),
            0, 0, zDepth,
            (showCount && stack.stackSize > 1) ? String.valueOf(stack.stackSize) : "",
            color.getRGB());
        GL11.glPopMatrix();
    }

    @Override
    public ResourceKey getTexture() {
        return PresetTexture.TX_NULL;
    }

    @Override
    public IGuiRect getBounds() {
        return bounds;
    }
}
