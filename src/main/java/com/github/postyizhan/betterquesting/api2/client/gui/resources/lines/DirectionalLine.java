package com.github.postyizhan.betterquesting.api2.client.gui.resources.lines;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import net.minecraft.MathHelper;
import net.minecraft.Tessellator;
import org.lwjgl.opengl.GL11;

public class DirectionalLine implements IGuiLine {
    // Keep batched quads below Tessellator's retained buffer limit.
    private static final int MAX_BATCH_QUADS = 4095;

    public static final float DEF_ARROW_WIDTH = 0.5F;
    public static final float DEF_ARROW_SIZE = 0.75F;
    public static final float DEF_ARROW_OPACITY = 0.2F;
    public static final float DEF_WIDTH_SCALE = 1F;

    /** Controlled by client settings (wired to ManyLib/BQ_Settings in M3). */
    public static boolean showDependencyArrows = true;

    private final float arrowWidthBase;
    private final float arrowSizeBase;
    private final float arrowOpacity;
    private final float widthScale;

    public DirectionalLine() {
        this(DEF_ARROW_WIDTH, DEF_ARROW_SIZE, DEF_ARROW_OPACITY, DEF_WIDTH_SCALE);
    }

    public DirectionalLine(float arrowWidthBase, float arrowSizeBase, float arrowOpacity, float widthScale) {
        this.arrowWidthBase = arrowWidthBase;
        this.arrowSizeBase = arrowSizeBase;
        this.arrowOpacity = arrowOpacity;
        this.widthScale = widthScale;
    }

    public float getArrowWidthBase() {
        return arrowWidthBase;
    }

    public float getArrowSizeBase() {
        return arrowSizeBase;
    }

    public float getArrowOpacity() {
        return arrowOpacity;
    }

    public float getWidthScale() {
        return widthScale;
    }

    @Override
    public void drawLine(IGuiRect startRect, IGuiRect endRect, int width, IGuiColor color, float partialTick,
        boolean animate) {
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        addLine(tessellator, startRect, endRect, width, color, animate, 0);
        tessellator.draw();
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glPopMatrix();
    }

    public int addLine(Tessellator tessellator, IGuiRect startRect, IGuiRect endRect, int width, IGuiColor color,
        boolean animate, int batchQuads) {
        float scaledWidth = width * widthScale;
        float startX = startRect.getX() + startRect.getWidth() / 2F;
        float startY = startRect.getY() + startRect.getHeight() / 2F;
        float diffX = endRect.getX() + endRect.getWidth() / 2F - startX;
        float diffY = endRect.getY() + endRect.getHeight() / 2F - startY;
        float length = (float) Math.sqrt(diffX * diffX + diffY * diffY);
        float cos = length > 0F ? diffX / length : 1F;
        float sin = length > 0F ? diffY / length : 0F;
        int argb = color.getRGB();
        setColor(tessellator, argb);
        batchQuads = beginQuad(tessellator, batchQuads, argb);
        addVertex(tessellator, startX, startY, cos, sin, 0F, scaledWidth / 2F);
        addVertex(tessellator, startX, startY, cos, sin, length, scaledWidth / 2F);
        addVertex(tessellator, startX, startY, cos, sin, length, -scaledWidth / 2F);
        addVertex(tessellator, startX, startY, cos, sin, 0F, -scaledWidth / 2F);

        if (showDependencyArrows && length > 0F) {
            int arrowAlpha = Math.max(0, Math.min(255, Math.round(arrowOpacity * ((argb >> 24) & 255))));
            int arrowColor = arrowAlpha << 24;
            setColor(tessellator, arrowColor);
            int numberOfArrows = MathHelper.ceiling_float_int(length / 20F);
            float arrowSize = scaledWidth * arrowSizeBase;
            float progressOffset = numberOfArrows % 2 == 1 ? 0F : (1F / (numberOfArrows + 1)) / 2F;
            float arrowWidth = arrowWidthBase * scaledWidth;
            for (int i = 0; i <= numberOfArrows; i++) {
                float progress = (float) i / (numberOfArrows + 1) + progressOffset;
                if (animate) {
                    double period = length * 50D;
                    double time = System.currentTimeMillis() % period;
                    progress += (float) (time / period);
                    progress %= 1F;
                }
                float arrowX = length * progress;
                float arrowLeft = arrowX - arrowWidth / 2F;
                float arrowRight = arrowX + arrowWidth / 2F;
                float tipLeft = arrowX + arrowSize - arrowWidth / 2F;
                float tipRight = arrowX + arrowSize + arrowWidth / 2F;

                batchQuads = beginQuad(tessellator, batchQuads, arrowColor);
                addVertex(tessellator, startX, startY, cos, sin, arrowLeft, scaledWidth / 2F);
                addVertex(tessellator, startX, startY, cos, sin, arrowRight, scaledWidth / 2F);
                addVertex(tessellator, startX, startY, cos, sin, tipRight, 0F);
                addVertex(tessellator, startX, startY, cos, sin, tipLeft, 0F);

                batchQuads = beginQuad(tessellator, batchQuads, arrowColor);
                addVertex(tessellator, startX, startY, cos, sin, arrowLeft, -scaledWidth / 2F);
                addVertex(tessellator, startX, startY, cos, sin, tipLeft, 0F);
                addVertex(tessellator, startX, startY, cos, sin, tipRight, 0F);
                addVertex(tessellator, startX, startY, cos, sin, arrowRight, -scaledWidth / 2F);
            }
        }
        return batchQuads;
    }

    private static int beginQuad(Tessellator tessellator, int batchQuads, int color) {
        if (batchQuads < MAX_BATCH_QUADS) return batchQuads + 1;
        tessellator.draw();
        tessellator.startDrawingQuads();
        setColor(tessellator, color);
        return 1;
    }

    private static void setColor(Tessellator tessellator, int argb) {
        tessellator.setColorRGBA((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >> 24) & 255);
    }

    private static void addVertex(Tessellator tessellator, float startX, float startY, float cos, float sin, float x,
        float y) {
        tessellator.addVertex(startX + x * cos - y * sin, startY + x * sin + y * cos, 1D);
    }

    @Override
    public void drawLine(IGuiRect start, IGuiRect end, int width, IGuiColor color, float partialTick) {
        drawLine(start, end, width, color, partialTick, false);
    }
}
