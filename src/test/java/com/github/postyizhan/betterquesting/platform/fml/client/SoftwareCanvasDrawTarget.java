package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Test rasterizer for half-open ARGB fills and one pixel of ink per text code point. */
final class SoftwareCanvasDrawTarget implements CanvasDrawTarget {
    private final int width;
    private final int[] pixels;
    private final Deque<CanvasRect> clips = new ArrayDeque<>();
    private final List<ResourceKey> attemptedTextures = new ArrayList<>();
    private final List<CanvasTextCommand> textCommands = new ArrayList<>();

    SoftwareCanvasDrawTarget(int width, int height) {
        this.width = width;
        pixels = new int[width * height];
        clips.push(new CanvasRect(0, 0, width, height));
    }

    int pixel(int x, int y) {
        return pixels[y * width + x];
    }

    List<ResourceKey> attemptedTextures() {
        return List.copyOf(attemptedTextures);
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
        attemptedTextures.add(texture);
        return false;
    }

    @Override
    public void drawText(int x, int y, String text, int argb) {
        textCommands.add(new CanvasTextCommand(x, y, text, argb));
        fillRectangle(x, y, text.codePointCount(0, text.length()), 1, argb);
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
