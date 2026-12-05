package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasNineSliceCommand;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import java.nio.IntBuffer;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.FontRenderer;
import net.minecraft.GLAllocation;
import net.minecraft.Gui;
import net.minecraft.Minecraft;
import net.minecraft.ReportedException;
import net.minecraft.ResourceLocation;
import net.minecraft.ScaledResolution;
import net.minecraft.SimpleTexture;
import net.minecraft.Tessellator;
import net.minecraft.TextureManager;
import net.minecraft.TextureObject;
import net.minecraft.TextureUtil;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.GL11;

/**
 * The 1.6.4-MITE implementation of the {@code client/gui} draw seam.
 *
 * <p>The target uses {@link CanvasDrawGeometry}, {@link ScissorGeometry} and
 * {@link ScissorScopeStack} for coordinate conversion and clipping. Texture loading and draw calls
 * use the running client's resource manager and GL context.</p>
 *
 * <p>Three platform facts shape the mapping, all established by bytecode in
 * {@code docs/platform-probes.md}:</p>
 * <ul>
 *   <li>{@code Gui.drawRect} is {@code public static} and takes two corner points, so extents are
 *       converted before the call. It also ignores {@code Gui.zLevel} and always draws at z=0, and it
 *       leaves {@code GL_BLEND} disabled and {@code GL_TEXTURE_2D} enabled on the way out without
 *       restoring what it found. Neither is worked around here.</li>
 *   <li>{@code FontRenderer.renderString} forces alpha 0-3 to fully opaque, so those runs are dropped
 *       rather than handed over — see {@link CanvasDrawGeometry#isTextVisible(int)}.</li>
 *   <li>MITE has no scissor facility at all, so clipping is built from {@code GL11.glScissor} plus a
 *       nesting stack of this project's own.</li>
 * </ul>
 *
 * <p>Not thread-safe: one instance belongs to one screen on the client render thread. The scissor
 * stack is per-instance, so two screens cannot corrupt each other's clip scopes.</p>
 */
public final class MiteCanvasDrawTarget implements CanvasDrawTarget {
    /**
     * {@code GL11.glGetInteger(int, IntBuffer)} checks for 16 remaining ints regardless of the
     * property being read, so a 4-int buffer would be rejected even though a scissor box is 4 ints.
     */
    private static final int SCISSOR_BOX_QUERY_CAPACITY = 16;
    private static final int TEXTURE_STATE = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
        | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT;

    private final ScissorScopeStack scopes = new ScissorScopeStack();
    /** Screen-local failures. A new screen can retry after the resource packs change. */
    private final Set<ResourceKey> failedTextureLoads = new HashSet<>();
    /** Allocated on first use, which only happens when something else already had clipping on. */
    private IntBuffer scissorBoxQuery;

    @Override
    public void beginClip(int x, int y, int width, int height) {
        Minecraft client = requireClient();
        // Rebuilt per scope rather than cached: the scale factor changes with a resize or an options
        // change, and a stale factor would put the scissor box in the wrong place.
        ScaledResolution resolution = new ScaledResolution(
            client.gameSettings, client.displayWidth, client.displayHeight);
        ScissorBox requested = ScissorGeometry.toDeviceScissor(
            x, y, width, height, resolution.getScaleFactor(), client.displayHeight);
        apply(scopes.begin(requested, this::samplePriorScissorState));
    }

    @Override
    public void endClip() {
        apply(scopes.end());
    }

    @Override
    public void fillRectangle(int x, int y, int width, int height, int argb) {
        CanvasDrawGeometry.Corners corners = CanvasDrawGeometry.fillCorners(x, y, width, height);
        Gui.drawRect(corners.left(), corners.top(), corners.right(), corners.bottom(), argb);
    }

    @Override
    public boolean drawNineSlice(CanvasRect rect, ResourceKey texture, int border) {
        if (texture == null || failedTextureLoads.contains(texture)) {
            return false;
        }
        TextureManager textures = requireClient().getTextureManager();
        ResourceLocation location = MiteCanvasResources.location(texture);
        GL11.glPushAttrib(TEXTURE_STATE);
        try {
            if (!bindTexture(textures, location, texture)) {
                return false;
            }
            double[] u = CanvasDrawGeometry.nineSliceTextureCuts(textureSize(GL11.GL_TEXTURE_WIDTH), border);
            double[] v = CanvasDrawGeometry.nineSliceTextureCuts(textureSize(GL11.GL_TEXTURE_HEIGHT), border);
            if (u == null || v == null) {
                return false;
            }
            enableTextureBlend();
            drawSlices(rect, border, u, v);
            return true;
        } finally {
            GL11.glPopAttrib();
        }
    }

    @Override
    public boolean drawItemIcon(CanvasRect rect, ResourceKey texture) {
        if (texture == null || failedTextureLoads.contains(texture)) {
            return false;
        }
        Minecraft client = Minecraft.getMinecraft();
        TextureManager textures = client == null ? null : client.getTextureManager();
        if (textures == null) {
            return false;
        }
        GL11.glPushAttrib(TEXTURE_STATE);
        try {
            if (!bindTexture(textures, MiteCanvasResources.location(texture), texture)) {
                return false;
            }
            int width = textureSize(GL11.GL_TEXTURE_WIDTH);
            int height = textureSize(GL11.GL_TEXTURE_HEIGHT);
            if (width <= 0 || height <= 0 || height % width != 0) {
                return false;
            }
            // A MITE sprite is square. An animation strip previews its top frame.
            enableTextureBlend();
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            addTexturedQuad(tessellator, rect.x(), rect.y(), rect.x() + rect.width(), rect.y() + rect.height(),
                0, 0, 1, (double) width / height);
            tessellator.draw();
            return true;
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void enableTextureBlend() {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1, 1, 1, 1);
    }

    private boolean bindTexture(TextureManager textures, ResourceLocation location, ResourceKey key) {
        TextureObject current = textures.getTexture(location);
        try {
            if ((current == null || current == TextureUtil.missingTexture)
                && !textures.loadTexture(location, new SimpleTexture(location))) {
                failedTextureLoads.add(key);
                return false;
            }
        } catch (ReportedException invalidTexture) {
            // Image decoding may report a broken texture through Minecraft's crash-report wrapper.
            failedTextureLoads.add(key);
            LogManager.getLogger(MiteCanvasDrawTarget.class).warn(
                "Could not load canvas texture {}, using its fallback", key);
            return false;
        }
        textures.bindTexture(location);
        return true;
    }

    private static int textureSize(int axis) {
        return GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, axis);
    }

    private static void drawSlices(CanvasRect rect, int border, double[] u, double[] v) {
        int[] x = CanvasNineSliceCommand.destinationCuts(rect.x(), rect.width(), border);
        int[] y = CanvasNineSliceCommand.destinationCuts(rect.y(), rect.height(), border);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        for (int row = 0; row < y.length - 1; row++) {
            for (int column = 0; column < x.length - 1; column++) {
                int right = column + 1;
                int bottom = row + 1;
                if (x[column] == x[right] || y[row] == y[bottom]) {
                    continue;
                }
                addTexturedQuad(tessellator, x[column], y[row], x[right], y[bottom],
                    u[column], v[row], u[right], v[bottom]);
            }
        }
        tessellator.draw();
    }

    private static void addTexturedQuad(
        Tessellator tessellator, int left, int top, int right, int bottom,
        double minU, double minV, double maxU, double maxV
    ) {
        tessellator.addVertexWithUV(left, bottom, 0, minU, maxV);
        tessellator.addVertexWithUV(right, bottom, 0, maxU, maxV);
        tessellator.addVertexWithUV(right, top, 0, maxU, minV);
        tessellator.addVertexWithUV(left, top, 0, minU, minV);
    }

    @Override
    public int textWidth(String text) {
        return requireFontRenderer().getStringWidth(text);
    }

    @Override
    public int textHeight() {
        return requireFontRenderer().FONT_HEIGHT;
    }

    @Override
    public void drawText(int x, int y, String text, int argb) {
        if (!CanvasDrawGeometry.isTextVisible(argb)) {
            return;
        }
        // No shadow: the seam carries no formatting state, so the plain overload is the honest match.
        requireFontRenderer().drawString(text, x, y, argb);
    }

    /** Open clip scopes, exposed so a caller can assert the frame left nothing installed. */
    public int openClipScopes() {
        return scopes.depth();
    }

    private void apply(ScissorScopeStack.Action action) {
        switch (action.kind()) {
            case ENABLE_AND_SET -> {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
                setScissor(action.box());
            }
            case SET -> setScissor(action.box());
            case DISABLE -> GL11.glDisable(GL11.GL_SCISSOR_TEST);
            default -> throw new IllegalStateException("unhandled scissor action: " + action.kind());
        }
    }

    private static void setScissor(ScissorBox box) {
        GL11.glScissor(box.x(), box.y(), box.width(), box.height());
    }

    /**
     * Reads the scissor state this mod is about to take over. Called once per outermost scope, never
     * for a nested one, because a GL state read stalls the pipeline.
     */
    private PriorScissorState samplePriorScissorState() {
        if (!GL11.glGetBoolean(GL11.GL_SCISSOR_TEST)) {
            return PriorScissorState.disabled();
        }
        IntBuffer query = scissorBoxQuery;
        if (query == null) {
            query = GLAllocation.createDirectIntBuffer(SCISSOR_BOX_QUERY_CAPACITY);
            scissorBoxQuery = query;
        }
        query.clear();
        GL11.glGetInteger(GL11.GL_SCISSOR_BOX, query);
        return PriorScissorState.enabled(
            ScissorBox.of(query.get(0), query.get(1), query.get(2), query.get(3)));
    }

    private static Minecraft requireClient() {
        Minecraft client = Minecraft.getMinecraft();
        if (client == null || client.gameSettings == null) {
            // A wiring error, not draw-time input: there is no correct rectangle to fall back to.
            throw new IllegalStateException(
                "BetterQuesting cannot clip without a running client and its game settings");
        }
        return client;
    }

    private static FontRenderer requireFontRenderer() {
        FontRenderer fontRenderer = requireClient().fontRenderer;
        if (fontRenderer == null) {
            throw new IllegalStateException(
                "BetterQuesting cannot draw text before the client font renderer exists");
        }
        return fontRenderer;
    }
}
