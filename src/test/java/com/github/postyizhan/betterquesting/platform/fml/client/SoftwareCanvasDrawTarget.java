package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ResourceManager;

/** Test rasterizer for half-open ARGB fills, nearest-neighbor images and unit-width glyphs. */
final class SoftwareCanvasDrawTarget implements CanvasDrawTarget {
    private record PanelImage(ResourceKey texture, int border, boolean tileCenter) {}

    private final int width;
    private final int[] pixels;
    private final Deque<CanvasRect> clips = new ArrayDeque<>();
    private final List<ResourceKey> attemptedTextures = new ArrayList<>();
    private final List<CanvasTextCommand> textCommands = new ArrayList<>();
    private final Map<ResourceKey, Integer> itemIconColors;
    private final List<ResourceKey> attemptedItemIcons = new ArrayList<>();
    private final int glyphHeight;
    private final ResourceManager resources;
    private final Map<PanelImage, Optional<BufferedImage>> panels = new HashMap<>();
    private final Map<ResourceKey, Optional<BufferedImage>> icons = new HashMap<>();

    SoftwareCanvasDrawTarget(int width, int height) {
        this(width, height, Map.of());
    }

    SoftwareCanvasDrawTarget(int width, int height, Map<ResourceKey, Integer> itemIconColors) {
        this(width, height, itemIconColors, 1);
    }

    SoftwareCanvasDrawTarget(int width, int height, Map<ResourceKey, Integer> itemIconColors, int glyphHeight) {
        this(width, height, itemIconColors, glyphHeight, null);
    }

    SoftwareCanvasDrawTarget(int width, int height, ResourceManager resources) {
        this(width, height, Map.of(), 1, resources);
    }

    private SoftwareCanvasDrawTarget(int width, int height, Map<ResourceKey, Integer> itemIconColors, int glyphHeight,
                                     ResourceManager resources) {
        this.width = width;
        this.glyphHeight = glyphHeight;
        this.itemIconColors = Map.copyOf(itemIconColors);
        this.resources = resources;
        pixels = new int[width * height];
        clips.push(new CanvasRect(0, 0, width, height));
    }

    void clear() {
        Arrays.fill(pixels, 0);
        attemptedTextures.clear();
        attemptedItemIcons.clear();
        textCommands.clear();
    }

    int pixel(int x, int y) {
        return pixels[y * width + x];
    }

    List<ResourceKey> attemptedTextures() {
        return List.copyOf(attemptedTextures);
    }

    List<ResourceKey> attemptedItemIcons() {
        return List.copyOf(attemptedItemIcons);
    }

    List<CanvasTextCommand> textCommands() {
        return List.copyOf(textCommands);
    }

    @Override
    public void beginClip(int x, int y, int width, int height) {
        CanvasRect previous = clips.element();
        int left = Math.max(x, previous.x());
        int top = Math.max(y, previous.y());
        int right = Math.min(x + width, previous.x() + previous.width());
        int bottom = Math.min(y + height, previous.y() + previous.height());
        clips.push(new CanvasRect(left, top, Math.max(0, right - left), Math.max(0, bottom - top)));
    }

    @Override
    public void endClip() {
        if (clips.size() == 1) {
            throw new IllegalStateException("no clip to restore");
        }
        clips.pop();
    }

    @Override
    public void fillRectangle(int x, int y, int width, int height, int argb) {
        CanvasRect clip = clips.element();
        int right = Math.min(x + width, clip.x() + clip.width());
        int bottom = Math.min(y + height, clip.y() + clip.height());
        for (int row = Math.max(y, clip.y()); row < bottom; row++) {
            for (int column = Math.max(x, clip.x()); column < right; column++) {
                int index = row * this.width + column;
                pixels[index] = over(argb, pixels[index]);
            }
        }
    }

    @Override
    public boolean drawNineSlice(CanvasRect rect, ResourceKey texture, int border) {
        return drawNineSlice(rect, texture, border, false);
    }

    @Override
    public boolean drawNineSlice(CanvasRect rect, ResourceKey texture, int border, boolean tileCenter) {
        return drawNineSlice(rect, texture, border, border, tileCenter);
    }

    @Override
    public boolean drawNineSlice(
        CanvasRect rect, ResourceKey texture, int sourceBorder, int destinationBorder, boolean tileCenter
    ) {
        attemptedTextures.add(texture);
        if (resources == null) return false;
        var key = new PanelImage(texture, sourceBorder, tileCenter);
        BufferedImage image = panels.computeIfAbsent(key, panel -> Optional.ofNullable(
            new MitePanelTexture(panel.texture(), panel.border(), panel.tileCenter()).loadImage(resources))).orElse(null);
        if (image == null) return false;
        for (var slice : CanvasDrawGeometry.nineSlices(
            rect, image.getWidth(), image.getHeight(), sourceBorder, destinationBorder, tileCenter
        )) {
            blit(image, slice.source(), slice.destination(), slice.tiled());
        }
        return true;
    }

    @Override
    public boolean drawItemIcon(CanvasRect rect, ResourceKey texture) {
        attemptedItemIcons.add(texture);
        Integer color = itemIconColors.get(texture);
        if (color != null) {
            fillRectangle(rect.x(), rect.y(), rect.width(), rect.height(), color);
            return true;
        }
        if (resources == null) return false;
        BufferedImage image = icons.computeIfAbsent(texture, key -> {
            try {
                return Optional.of(MiteCanvasResources.readTexture(resources, key));
            } catch (IOException unavailable) {
                return Optional.empty();
            }
        }).orElse(null);
        if (image == null || image.getHeight() % image.getWidth() != 0) return false;
        blit(image, new CanvasRect(0, 0, image.getWidth(), image.getWidth()), rect, false);
        return true;
    }

    private void blit(BufferedImage image, CanvasRect source, CanvasRect dest, boolean tiled) {
        CanvasRect clip = clips.element();
        int right = Math.min(dest.x() + dest.width(), clip.x() + clip.width());
        int bottom = Math.min(dest.y() + dest.height(), clip.y() + clip.height());
        for (int y = Math.max(dest.y(), clip.y()); y < bottom; y++) {
            int sourceY = source.y() + sample(y - dest.y(), source.height(), dest.height(), tiled);
            for (int x = Math.max(dest.x(), clip.x()); x < right; x++) {
                int sourceX = source.x() + sample(x - dest.x(), source.width(), dest.width(), tiled);
                int index = y * width + x;
                pixels[index] = over(image.getRGB(sourceX, sourceY), pixels[index]);
            }
        }
    }

    private static int sample(int offset, int sourceSize, int destSize, boolean tiled) {
        return tiled ? offset % sourceSize : (2 * offset + 1) * sourceSize / (2 * destSize);
    }

    @Override
    public int textHeight() {
        return glyphHeight;
    }

    @Override
    public int textWidth(String text, TextStyle style) {
        int width = textWidth(text);
        return style.bold() ? 2 * width : width;
    }

    @Override
    public void drawText(int x, int y, String text, int argb) {
        drawText(x, y, text, argb, CanvasTextCommand.DEFAULT_FONT_SIZE);
    }

    @Override
    public void drawText(int x, int y, String text, int argb, int fontSize) {
        paintText(x, y, text, argb, fontSize, textWidth(text));
    }

    @Override
    public void drawText(int x, int y, String text, int argb, TextStyle style) {
        paintText(x, y, text, argb, CanvasTextCommand.DEFAULT_FONT_SIZE, textWidth(text, style));
    }

    private void paintText(int x, int y, String text, int argb, int fontSize, int glyphWidth) {
        textCommands.add(new CanvasTextCommand(x, y, text, argb, fontSize));
        int nativeSize = CanvasTextCommand.DEFAULT_FONT_SIZE;
        int width = Math.max(1, Math.round((float) glyphWidth * fontSize / nativeSize));
        int height = Math.max(1, Math.round((float) glyphHeight * fontSize / nativeSize));
        fillRectangle(x, y, width, height, argb);
    }

    private static int over(int source, int dest) {
        int sourceAlpha = source >>> 24;
        if (sourceAlpha == 0) {
            return dest;
        }
        int destAlpha = dest >>> 24;
        if (sourceAlpha == 255 || destAlpha == 0) {
            return source;
        }
        int sourceWeight = sourceAlpha * 255;
        int destWeight = destAlpha * (255 - sourceAlpha);
        int total = sourceWeight + destWeight;
        int result = ((total + 127) / 255) << 24;
        for (int channel = 0; channel < 24; channel += 8) {
            int weighted = ((source >>> channel) & 0xFF) * sourceWeight
                + ((dest >>> channel) & 0xFF) * destWeight;
            result |= ((weighted + total / 2) / total) << channel;
        }
        return result;
    }
}
