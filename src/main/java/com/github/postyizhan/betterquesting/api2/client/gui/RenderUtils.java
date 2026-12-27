package com.github.postyizhan.betterquesting.api2.client.gui;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.utils.TextFormattingUtils;
import com.github.postyizhan.betterquesting.platform.fml.client.PriorScissorState;
import com.github.postyizhan.betterquesting.platform.fml.client.ScissorBox;
import com.github.postyizhan.betterquesting.platform.fml.client.ScissorScopeStack;
import java.awt.Color;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.Entity;
import net.minecraft.FontRenderer;
import net.minecraft.GLAllocation;
import net.minecraft.ItemStack;
import net.minecraft.Language;
import net.minecraft.MathHelper;
import net.minecraft.Minecraft;
import net.minecraft.OpenGlHelper;
import net.minecraft.RenderHelper;
import net.minecraft.RenderItem;
import net.minecraft.RenderManager;
import net.minecraft.ScaledResolution;
import net.minecraft.Tessellator;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Client rendering helpers ported from upstream {@code betterquesting.api.utils.RenderUtils},
 * placed under {@code api2.client.gui} to preserve strict dedicated-server client isolation.
 * Adapted for MITE 1.6.4 (no GTNHLib, no Twilight Forest special cases, no Forge {@code GuiUtils},
 * no {@code OpenGlHelper.glBlendFunc}, 3-arg {@link ScaledResolution}, and nested scissor backed by
 * {@link ScissorScopeStack} with 16-int GL state buffer).
 */
public final class RenderUtils {
    public static final String REGEX_NUMBER = "[^\\.0123456789-]";
    private static RenderItem itemRender;
    private static final ScissorScopeStack SCISSOR_STACK = new ScissorScopeStack();
    private static final FloatBuffer MODELVIEW_BUFFER = GLAllocation.createDirectFloatBuffer(16);
    private static final IntBuffer SCISSOR_QUERY_BUFFER = GLAllocation.createDirectIntBuffer(16);

    private RenderUtils() {
    }

    private static RenderItem getItemRenderer() {
        if (itemRender == null) {
            itemRender = new RenderItem();
        }
        return itemRender;
    }

    /** Replacement for Forge 1.7.10 {@code GuiUtils.drawTexturedModalRect}. */
    public static void drawTexturedModalRect(int x, int y, int u, int v, int width, int height, float zLevel) {
        final float uvScale = 1F / 256F;
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(x, y + height, zLevel, u * uvScale, (v + height) * uvScale);
        tessellator.addVertexWithUV(x + width, y + height, zLevel, (u + width) * uvScale, (v + height) * uvScale);
        tessellator.addVertexWithUV(x + width, y, zLevel, (u + width) * uvScale, v * uvScale);
        tessellator.addVertexWithUV(x, y, zLevel, u * uvScale, v * uvScale);
        tessellator.draw();
    }

    public static void renderItemStack(Minecraft mc, ItemStack stack, int x, int y, String text) {
        renderItemStack(mc, stack, x, y, 16F, text, 0xFFFFFFFF);
    }

    public static void renderItemStack(Minecraft mc, ItemStack stack, int x, int y, String text, Color color) {
        renderItemStack(mc, stack, x, y, 16F, text, color.getRGB());
    }

    public static void renderItemStack(Minecraft mc, ItemStack stack, int x, int y, String text, int color) {
        renderItemStack(mc, stack, x, y, 16F, text, color);
    }

    public static void renderItemStack(Minecraft mc, ItemStack stack, int x, int y, float z, String text, int color) {
        if (stack == null || mc == null) return;

        RenderItem renderer = getItemRenderer();
        float preZ = renderer.zLevel;
        GL11.glPushMatrix();
        try {
            float a = (float) ((color >> 24) & 255) / 255.0F;
            float r = (float) ((color >> 16) & 255) / 255.0F;
            float g = (float) ((color >> 8) & 255) / 255.0F;
            float b = (float) (color & 255) / 255.0F;
            GL11.glColor4f(r, g, b, a);
            RenderHelper.enableGUIStandardItemLighting();
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_DEPTH_TEST);

            GL11.glTranslatef(0.0F, 0.0F, z);
            renderer.zLevel = -50F;

            FontRenderer font = mc.fontRenderer;
            try {
                renderer.renderItemAndEffectIntoGUI(font, mc.getTextureManager(), stack, x, y);
            } catch (Throwable e) {
                BetterQuestingMod.LOGGER.warn("Unable to render item {}", stack, e);
            }

            if (stack.stackSize != 1 || text != null) {
                String overlayText = text != null ? text : String.valueOf(stack.stackSize);
                GL11.glPushMatrix();
                int w = getStringWidth(overlayText, font);
                float tx;
                float ty;
                float s = 1F;
                if (w > 17) {
                    s = 17F / w;
                    tx = 0;
                    ty = 17 - font.FONT_HEIGHT * s;
                } else {
                    tx = 17 - w;
                    ty = 18 - font.FONT_HEIGHT;
                }

                GL11.glTranslatef(x + tx, y + ty, 0);
                GL11.glScalef(s, s, 1F);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDisable(GL11.GL_BLEND);

                font.drawString(overlayText, 0, 0, 0xFFFFFF, true);

                GL11.glEnable(GL11.GL_LIGHTING);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glPopMatrix();
            }

            try {
                renderer.renderItemOverlayIntoGUI(font, mc.getTextureManager(), stack, x, y, "");
            } catch (Throwable e) {
                BetterQuestingMod.LOGGER.warn("Unable to render item overlay {}", stack, e);
            }
        } finally {
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1F, 1F, 1F, 1F);
            renderer.zLevel = preZ;
            GL11.glPopMatrix();
        }
    }

    public static void renderEntity(int posX, int posY, int scale, float rotation, float pitch, Entity entity) {
        renderEntity(posX, posY, 64F, scale, rotation, pitch, entity);
    }

    public static void renderEntity(float posX, float posY, float posZ, int scale, float rotation, float pitch,
        Entity entity) {
        if (entity == null) return;
        float prevPlayerViewY = RenderManager.instance.playerViewY;
        GL11.glEnable(GL11.GL_COLOR_MATERIAL);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glTranslatef(posX, posY, posZ);
            GL11.glScalef(-scale, scale, scale);
            GL11.glRotatef(180F, 0F, 0F, 1F);
            GL11.glRotatef(pitch, 1F, 0F, 0F);
            GL11.glRotatef(rotation, 0F, 1F, 0F);
            RenderHelper.enableStandardItemLighting();
            RenderManager.instance.playerViewY = 180F;
            RenderManager.instance.renderEntityWithPosYaw(entity, 0D, 0D, 0D, 0F, 1F);
        } catch (Exception ignored) {
            // Invalid or technical entities may throw during preview rendering.
        } finally {
            RenderManager.instance.playerViewY = prevPlayerViewY;
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glPopMatrix();
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glDisable(GL11.GL_COLOR_MATERIAL);
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
        }
    }

    public static void drawLine(int x1, int y1, int x2, int y2, float width, int color) {
        float r = (float) ((color >> 16) & 255) / 255.0F;
        float g = (float) ((color >> 8) & 255) / 255.0F;
        float b = (float) (color & 255) / 255.0F;
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(r, g, b, 1F);
        GL11.glLineWidth(width);
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2f(x1, y1);
        GL11.glVertex2f(x2, y2);
        GL11.glEnd();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glPopMatrix();
    }

    public static void drawSplitString(FontRenderer renderer, String string, int x, int y, int width, int color,
        boolean shadow) {
        drawSplitString(renderer, string, x, y, width, color, shadow, 0,
            splitString(string, width, renderer).size() - 1);
    }

    public static void drawSplitString(FontRenderer renderer, String string, int x, int y, int width, int color,
        boolean shadow, int start, int end) {
        drawHighlightedSplitString(renderer, string, x, y, width, color, shadow, start, end, 0, 0, 0);
    }

    public static void drawHighlightedSplitString(FontRenderer renderer, String string, int x, int y, int width,
        int color, boolean shadow, int highlightColor, int highlightStart, int highlightEnd) {
        drawHighlightedSplitString(renderer, string, x, y, width, color, shadow, 0,
            splitString(string, width, renderer).size() - 1, highlightColor, highlightStart, highlightEnd);
    }

    public static void drawHighlightedSplitString(FontRenderer renderer, String string, int x, int y, int width,
        int color, boolean shadow, int start, int end, int highlightColor, int highlightStart, int highlightEnd) {
        if (renderer == null || string == null || string.isEmpty() || start > end) {
            return;
        }
        // Guard MITE's FontRenderer.renderString low-alpha coercion (alpha 0..3 becomes opaque).
        if ((color & 0xFC000000) == 0) {
            return;
        }
        string = string.replace("\r", "");
        List<String> list = splitString(string, width, renderer);
        List<String> noFormat = splitStringWithoutFormat(string, width, renderer);
        if (list.size() != noFormat.size()) {
            return;
        }

        int hlStart = Math.min(highlightStart, highlightEnd);
        int hlEnd = Math.max(highlightStart, highlightEnd);
        int idxStart = 0;
        for (int i = 0; i < start && i < noFormat.size(); i++) {
            idxStart += noFormat.get(i).length();
        }

        for (int i = start; i <= end; i++) {
            if (i < 0 || i >= list.size()) continue;
            renderer.drawString(list.get(i), x, y + (renderer.FONT_HEIGHT * (i - start)), color, shadow);

            int lineSize = noFormat.get(i).length();
            int idxEnd = idxStart + lineSize;
            int i1 = Math.max(idxStart, hlStart) - idxStart;
            int i2 = Math.min(idxEnd, hlEnd) - idxStart;
            if (!(i1 == i2 || i1 < 0 || i2 < 0 || i1 > lineSize || i2 > lineSize)) {
                String lastFormat = TextFormattingUtils.getFormatFromString(list.get(i));
                int x1 = getStringWidth(lastFormat + noFormat.get(i).substring(0, i1), renderer);
                int x2 = getStringWidth(lastFormat + noFormat.get(i).substring(0, i2), renderer);
                drawHighlightBox(
                    x + x1,
                    y + (renderer.FONT_HEIGHT * (i - start)),
                    x + x2,
                    y + (renderer.FONT_HEIGHT * (i - start)) + renderer.FONT_HEIGHT,
                    highlightColor);
            }
            idxStart = idxEnd;
        }
    }

    public static void drawHighlightedString(FontRenderer renderer, String string, int x, int y, int color,
        boolean shadow, int highlightColor, int highlightStart, int highlightEnd) {
        if (renderer == null || string == null || string.isEmpty() || (color & 0xFC000000) == 0) {
            return;
        }
        renderer.drawString(string, x, y, color, shadow);

        int hlStart = Math.min(highlightStart, highlightEnd);
        int hlEnd = Math.max(highlightStart, highlightEnd);
        int size = string.length();
        int i1 = MathHelper.clamp_int(hlStart, 0, size);
        int i2 = MathHelper.clamp_int(hlEnd, 0, size);
        if (i1 != i2) {
            int x1 = getStringWidth(string.substring(0, i1), renderer);
            int x2 = getStringWidth(string.substring(0, i2), renderer);
            drawHighlightBox(x + x1, y, x + x2, y + renderer.FONT_HEIGHT, highlightColor);
        }
    }

    public static void drawHighlightBox(IGuiRect rect, IGuiColor color) {
        drawHighlightBox(rect.getX(), rect.getY(), rect.getX() + rect.getWidth(),
            rect.getY() + rect.getHeight(), color.getRGB());
    }

    public static void drawHighlightBox(int left, int top, int right, int bottom, int color) {
        if (left < right) {
            int tmp = left;
            left = right;
            right = tmp;
        }
        if (top < bottom) {
            int tmp = top;
            top = bottom;
            bottom = tmp;
        }
        float a = (float) ((color >> 24) & 255) / 255.0F;
        float r = (float) ((color >> 16) & 255) / 255.0F;
        float g = (float) ((color >> 8) & 255) / 255.0F;
        float b = (float) (color & 255) / 255.0F;

        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator tessellator = Tessellator.instance;
        GL11.glColor4f(r, g, b, a);
        GL11.glEnable(GL11.GL_COLOR_LOGIC_OP);
        GL11.glLogicOp(GL11.GL_OR_REVERSE);
        tessellator.startDrawingQuads();
        tessellator.addVertex(left, bottom, 0.0D);
        tessellator.addVertex(right, bottom, 0.0D);
        tessellator.addVertex(right, top, 0.0D);
        tessellator.addVertex(left, top, 0.0D);
        tessellator.draw();
        GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glPopMatrix();
    }

    public static void drawColoredRect(IGuiRect rect, IGuiColor color) {
        Tessellator tessellator = Tessellator.instance;
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        color.applyGlColor();
        tessellator.startDrawingQuads();
        tessellator.addVertex(rect.getX(), rect.getY() + rect.getHeight(), 0.0D);
        tessellator.addVertex(rect.getX() + rect.getWidth(), rect.getY() + rect.getHeight(), 0.0D);
        tessellator.addVertex(rect.getX() + rect.getWidth(), rect.getY(), 0.0D);
        tessellator.addVertex(rect.getX(), rect.getY(), 0.0D);
        tessellator.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    /**
     * Nested GL scissor backed by {@link ScissorScopeStack}, converting via the active GL MODELVIEW
     * scale/translation and capturing prior GL scissor state at the outermost scope.
     */
    public static void startScissor(IGuiRect rect) {
        if (SCISSOR_STACK.depth() >= 255) {
            throw new IndexOutOfBoundsException("Exceeded the maximum number of nested scissor (255)");
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution sr = new ScaledResolution(mc.gameSettings, mc.displayWidth, mc.displayHeight);
        int f = sr.getScaleFactor();

        MODELVIEW_BUFFER.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW_BUFFER);
        float m00 = MODELVIEW_BUFFER.get(0);
        float m11 = MODELVIEW_BUFFER.get(5);
        float m30 = MODELVIEW_BUFFER.get(12);
        float m31 = MODELVIEW_BUFFER.get(13);

        long left = Math.round((rect.getX() * m00 + m30) * f);
        long right = Math.round(((rect.getX() + rect.getWidth()) * m00 + m30) * f);
        long top = Math.round((rect.getY() * m11 + m31) * f);
        long bottom = Math.round(((rect.getY() + rect.getHeight()) * m11 + m31) * f);
        long sx = left;
        long sy = mc.displayHeight - bottom;
        long sw = Math.max(0L, right - left);
        long sh = Math.max(0L, bottom - top);

        ScissorScopeStack.Action action = SCISSOR_STACK.begin(
            ScissorBox.of(sx, sy, sw, sh), RenderUtils::samplePriorScissorState);
        applyScissorAction(action);
    }

    public static void endScissor() {
        applyScissorAction(SCISSOR_STACK.end());
    }

    private static PriorScissorState samplePriorScissorState() {
        if (!GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)) {
            return PriorScissorState.disabled();
        }
        SCISSOR_QUERY_BUFFER.clear();
        GL11.glGetInteger(GL11.GL_SCISSOR_BOX, SCISSOR_QUERY_BUFFER);
        return PriorScissorState.enabled(ScissorBox.of(
            SCISSOR_QUERY_BUFFER.get(0),
            SCISSOR_QUERY_BUFFER.get(1),
            SCISSOR_QUERY_BUFFER.get(2),
            SCISSOR_QUERY_BUFFER.get(3)));
    }

    private static void applyScissorAction(ScissorScopeStack.Action action) {
        switch (action.kind()) {
            case ENABLE_AND_SET -> {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
                ScissorBox box = action.box();
                GL11.glScissor(box.x(), box.y(), box.width(), box.height());
            }
            case SET -> {
                ScissorBox box = action.box();
                GL11.glScissor(box.x(), box.y(), box.width(), box.height());
            }
            case DISABLE -> GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    private static Locale getLocale() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.getLanguageManager() != null) {
                Language lang = mc.getLanguageManager().getCurrentLanguage();
                if (lang != null) {
                    Locale locale = Locale.forLanguageTag(lang.toString().replace(" (", "-").replace(")", ""));
                    if (locale.getCountry().isEmpty()) {
                        locale = Locale.forLanguageTag(lang.getLanguageCode());
                    }
                    if (!locale.getCountry().isEmpty()) {
                        return locale;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Headless unit test environment.
        }
        return Locale.ENGLISH;
    }

    public static List<String> splitStringWithoutFormat(String str, int wrapWidth, FontRenderer font) {
        return splitString(str, wrapWidth, font, false);
    }

    public static List<String> splitString(String str, int wrapWidth, FontRenderer font) {
        return splitString(str, wrapWidth, font, true);
    }

    /** Pure-Java width-callback overload enabling headless line-wrapping unit tests. */
    public static List<String> splitString(String str, int wrapWidth, boolean withFormat, CharWidthProvider widthFn) {
        if (str == null || str.isEmpty()) return Collections.emptyList();
        // MITE's FontRenderer only interprets section-sign formatting; do not expand &g into literal &#RRGGBB.

        String[] lines = str.split("\n", -1);
        Locale locale = getLocale();
        List<String> wraps = new ArrayList<>();
        String format = "";

        int lineIdx = 1;
        for (String line : lines) {
            BreakIterator breaker = BreakIterator.getLineInstance(locale);
            breaker.setText(line);

            int start = breaker.first();
            int width = 0;
            StringBuilder buf = new StringBuilder(format);

            for (int end = breaker.next(); end != BreakIterator.DONE;) {
                String candidate = line.substring(start, end);
                String stripped = stripTrailing(candidate);
                int needWidth = getStringWidth(stripped, widthFn);
                int realWidth = getStringWidth(candidate, widthFn);

                if (width + needWidth <= wrapWidth) {
                    buf.append(candidate);
                    width += realWidth;
                    format = withFormat ? TextFormattingUtils.getFormatFromString(format + candidate) : "";
                    start = end;
                    end = breaker.next();
                } else if (needWidth > wrapWidth) {
                    if (width > 0) {
                        wraps.add(buf.toString());
                        buf = new StringBuilder(format);
                        width = 0;
                        continue;
                    }
                    int i = Math.max(1, sizeStringToWidth(candidate, wrapWidth, widthFn));
                    buf.append(candidate, 0, i);
                    String currentLine = buf.toString();
                    wraps.add(currentLine);
                    if (withFormat && (TextFormattingUtils.isAmpGradient(format)
                        || TextFormattingUtils.isSectionGradient(format))) {
                        String remaining = candidate.substring(i) + line.substring(end < 0 ? line.length() : end);
                        format = TextFormattingUtils.continueGradient(format, currentLine, remaining);
                    }
                    buf = new StringBuilder(format);
                    width = 0;
                    start += i;
                } else {
                    String currentLine = buf.toString();
                    wraps.add(currentLine);
                    if (withFormat && (TextFormattingUtils.isAmpGradient(format)
                        || TextFormattingUtils.isSectionGradient(format))) {
                        String remaining = candidate + line.substring(end < 0 ? line.length() : end);
                        format = TextFormattingUtils.continueGradient(format, currentLine, remaining);
                    }
                    buf = new StringBuilder(format);
                    width = 0;
                }
            }

            if (!withFormat && lineIdx++ != lines.length) buf.append('\n');
            wraps.add(buf.length() == 0 ? format : buf.toString());
        }
        return wraps;
    }

    private static List<String> splitString(String str, int wrapWidth, FontRenderer font, boolean withFormat) {
        return splitString(str, wrapWidth, withFormat, font::getCharWidth);
    }

    private static String stripTrailing(String value) {
        int length = value.length();
        while (length > 0 && Character.isWhitespace(value.charAt(length - 1))) {
            length--;
        }
        return value.substring(0, length);
    }

    public static int getCursorPos(String text, int x, FontRenderer font) {
        return getCursorPos(text, x, font::getCharWidth);
    }

    public static int getCursorPos(String text, int x, CharWidthProvider widthFn) {
        if (text == null || text.isEmpty()) return 0;
        int i = 0;
        for (; i < text.length(); i++) {
            if (getStringWidth(text.substring(0, i + 1), widthFn) > x) {
                break;
            }
        }
        if (i - 1 >= 0 && text.charAt(i - 1) == '\n') {
            return i - 1;
        }
        return i;
    }

    public static int getCursorPos(String text, int x, int y, int width, FontRenderer font) {
        List<String> lines = splitStringWithoutFormat(text, width, font);
        if (lines.isEmpty()) return 0;
        int row = MathHelper.clamp_int(y / font.FONT_HEIGHT, 0, lines.size() - 1);
        String lastFormat = "";
        int idx = 0;
        for (int i = 0; i < row; i++) {
            String line = lines.get(i);
            idx += line.length();
            lastFormat = TextFormattingUtils.getFormatFromString(lastFormat + line);
        }
        return idx + getCursorPos(lastFormat + lines.get(row), x, font) - lastFormat.length();
    }

    private static int sizeStringToWidth(String str, int wrapWidth, CharWidthProvider widthFn) {
        int len = str.length();
        int width = 0;
        int k = 0;
        int lastSpace = -1;
        boolean bold = false;

        for (; k < len; ++k) {
            char c0 = str.charAt(k);
            switch (c0) {
                case '\n' -> --k;
                case ' ' -> {
                    lastSpace = k;
                    width += widthFn.charWidth(c0);
                    if (bold) ++width;
                }
                case '\u00a7' -> {
                    if (k < len - 1) {
                        ++k;
                        char c1 = str.charAt(k);
                        if (c1 == 'l' || c1 == 'L') {
                            bold = true;
                        } else if (c1 == 'r' || c1 == 'R' || TextFormattingUtils.isFormatColor(c1)) {
                            bold = false;
                        }
                    }
                }
                default -> {
                    width += widthFn.charWidth(c0);
                    if (bold) ++width;
                }
            }
            if (c0 == '\n') {
                ++k;
                lastSpace = k;
                break;
            }
            if (width > wrapWidth) {
                break;
            }
        }
        return k != len && lastSpace != -1 && lastSpace < k ? lastSpace : k;
    }

    public static float lerpFloat(float f1, float f2, float blend) {
        return (f2 * blend) + (f1 * (1F - blend));
    }

    public static double lerpDouble(double d1, double d2, double blend) {
        return (d2 * blend) + (d1 * (1D - blend));
    }

    public static int lerpRGB(int c1, int c2, float blend) {
        float a1 = (c1 >> 24) & 255;
        float r1 = (c1 >> 16) & 255;
        float g1 = (c1 >> 8) & 255;
        float b1 = c1 & 255;

        float a2 = (c2 >> 24) & 255;
        float r2 = (c2 >> 16) & 255;
        float g2 = (c2 >> 8) & 255;
        float b2 = c2 & 255;

        int a3 = (int) lerpFloat(a1, a2, blend);
        int r3 = (int) lerpFloat(r1, r2, blend);
        int g3 = (int) lerpFloat(g1, g2, blend);
        int b3 = (int) lerpFloat(b1, b2, blend);

        return (a3 << 24) + (r3 << 16) + (g3 << 8) + b3;
    }

    public static void drawHoveringText(List<String> textLines, int mouseX, int mouseY, int screenWidth,
        int screenHeight, int maxTextWidth, FontRenderer font) {
        drawHoveringText(null, textLines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth, font);
    }

    public static void drawHoveringText(ItemStack stack, List<String> textLines, int mouseX, int mouseY,
        int screenWidth, int screenHeight, int maxTextWidth, FontRenderer font) {
        if (textLines == null || textLines.isEmpty() || font == null) return;

        boolean lightingWasEnabled = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean rescaleWasEnabled = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0F, 0F, 32F);
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);

            int tooltipTextWidth = 0;
            for (String line : textLines) {
                int w = getStringWidth(line, font);
                if (w > tooltipTextWidth) tooltipTextWidth = w;
            }

            boolean needsWrap = false;
            int titleLinesCount = 1;
            int tooltipX = mouseX + 12;
            if (tooltipX + tooltipTextWidth + 4 > screenWidth) {
                tooltipX = mouseX - 16 - tooltipTextWidth;
                if (tooltipX < 4) {
                    tooltipTextWidth = mouseX > screenWidth / 2 ? mouseX - 12 - 8 : screenWidth - 16 - mouseX;
                    needsWrap = true;
                }
            }
            if (maxTextWidth > 0 && tooltipTextWidth > maxTextWidth) {
                tooltipTextWidth = maxTextWidth;
                needsWrap = true;
            }

            if (needsWrap) {
                int wrappedWidth = 0;
                List<String> wrappedLines = new ArrayList<>();
                for (int i = 0; i < textLines.size(); i++) {
                    List<String> wrapped = font.listFormattedStringToWidth(textLines.get(i), Math.max(16, tooltipTextWidth));
                    if (i == 0) titleLinesCount = wrapped.size();
                    for (String line : wrapped) {
                        int w = getStringWidth(line, font);
                        if (w > wrappedWidth) wrappedWidth = w;
                        wrappedLines.add(line);
                    }
                }
                tooltipTextWidth = wrappedWidth;
                textLines = wrappedLines;
                tooltipX = mouseX > screenWidth / 2 ? mouseX - 16 - tooltipTextWidth : mouseX + 12;
            }

            int tooltipY = mouseY - 12;
            int tooltipHeight = 8;
            if (textLines.size() > 1) {
                tooltipHeight += (textLines.size() - 1) * 10;
                if (textLines.size() > titleLinesCount) tooltipHeight += 2;
            }
            if (tooltipY < 4) {
                tooltipY = 4;
            } else if (tooltipY + tooltipHeight + 4 > screenHeight) {
                tooltipY = screenHeight - tooltipHeight - 4;
            }

            int bg = 0xF0100010;
            int borderStart = 0x505000FF;
            int borderEnd = ((borderStart & 0xFEFEFE) >> 1) | (borderStart & 0xFF000000);

            drawGradientRect(0, tooltipX - 3, tooltipY - 4, tooltipX + tooltipTextWidth + 3, tooltipY - 3, bg, bg);
            drawGradientRect(0, tooltipX - 3, tooltipY + tooltipHeight + 3, tooltipX + tooltipTextWidth + 3, tooltipY + tooltipHeight + 4, bg, bg);
            drawGradientRect(0, tooltipX - 3, tooltipY - 3, tooltipX + tooltipTextWidth + 3, tooltipY + tooltipHeight + 3, bg, bg);
            drawGradientRect(0, tooltipX - 4, tooltipY - 3, tooltipX - 3, tooltipY + tooltipHeight + 3, bg, bg);
            drawGradientRect(0, tooltipX + tooltipTextWidth + 3, tooltipY - 3, tooltipX + tooltipTextWidth + 4, tooltipY + tooltipHeight + 3, bg, bg);
            drawGradientRect(0, tooltipX - 3, tooltipY - 2, tooltipX - 2, tooltipY + tooltipHeight + 2, borderStart, borderEnd);
            drawGradientRect(0, tooltipX + tooltipTextWidth + 2, tooltipY - 2, tooltipX + tooltipTextWidth + 3, tooltipY + tooltipHeight + 2, borderStart, borderEnd);
            drawGradientRect(0, tooltipX - 3, tooltipY - 3, tooltipX + tooltipTextWidth + 3, tooltipY - 2, borderStart, borderStart);
            drawGradientRect(0, tooltipX - 3, tooltipY + tooltipHeight + 2, tooltipX + tooltipTextWidth + 3, tooltipY + tooltipHeight + 3, borderEnd, borderEnd);

            GL11.glTranslatef(0F, 0F, 0.1F);
            for (int i = 0; i < textLines.size(); i++) {
                font.drawStringWithShadow(textLines.get(i), tooltipX, tooltipY, -1);
                if (i + 1 == titleLinesCount) tooltipY += 2;
                tooltipY += 10;
            }
        } finally {
            if (lightingWasEnabled) {
                GL11.glEnable(GL11.GL_LIGHTING);
                RenderHelper.enableStandardItemLighting();
            } else {
                GL11.glDisable(GL11.GL_LIGHTING);
            }
            if (rescaleWasEnabled) {
                GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            } else {
                GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            }
            GL11.glColor4f(1F, 1F, 1F, 1F);
            GL11.glPopMatrix();
        }
    }

    public static void drawGradientRect(int zDepth, int left, int top, int right, int bottom, int startColor,
        int endColor) {
        float sa = (float) ((startColor >> 24) & 255) / 255.0F;
        float sr = (float) ((startColor >> 16) & 255) / 255.0F;
        float sg = (float) ((startColor >> 8) & 255) / 255.0F;
        float sb = (float) (startColor & 255) / 255.0F;
        float ea = (float) ((endColor >> 24) & 255) / 255.0F;
        float er = (float) ((endColor >> 16) & 255) / 255.0F;
        float eg = (float) ((endColor >> 8) & 255) / 255.0F;
        float eb = (float) (endColor & 255) / 255.0F;

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(sr, sg, sb, sa);
        tessellator.addVertex(right, top, zDepth);
        tessellator.addVertex(left, top, zDepth);
        tessellator.setColorRGBA_F(er, eg, eb, ea);
        tessellator.addVertex(left, bottom, zDepth);
        tessellator.addVertex(right, bottom, zDepth);
        tessellator.draw();
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    public static int getStringWidth(String text, FontRenderer font) {
        return getStringWidth(text, font::getCharWidth);
    }

    public static int getStringWidth(String text, CharWidthProvider widthFn) {
        if (text == null || text.isEmpty()) return 0;
        int total = 0;
        boolean bold = false;
        for (int j = 0; j < text.length(); ++j) {
            char c0 = text.charAt(j);
            int k = widthFn.charWidth(c0);
            if (k < 0 && j < text.length() - 1) {
                ++j;
                c0 = text.charAt(j);
                if (c0 == 'l' || c0 == 'L') {
                    bold = true;
                } else {
                    int ci = "0123456789abcdefklmnor".indexOf(Character.toLowerCase(c0));
                    if (ci >= 0 && (ci < 16 || ci == 21)) {
                        bold = false;
                    }
                }
                k = 0;
            }
            total += k;
            if (bold && k > 0) {
                ++total;
            }
        }
        return total;
    }

    @FunctionalInterface
    public interface CharWidthProvider {
        int charWidth(char ch);
    }
}
