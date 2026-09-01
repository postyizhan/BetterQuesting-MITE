package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure recording fake of {@link CanvasDrawTarget}.
 *
 * <p>It records every primitive in call order and enforces the interface's own protocol, so an
 * adapter that emits a degenerate rectangle, an empty string, or an unbalanced clip scope fails
 * loudly here instead of being silently accepted. Nothing in this fake touches a platform type.</p>
 */
final class RecordingCanvasDrawTarget implements CanvasDrawTarget {
    private final List<String> events = new ArrayList<>();
    private int openClips;
    private int clipScopes;
    private RuntimeException nextFailure;

    @Override
    public void beginClip(int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalStateException("clip extent must be positive: " + width + "x" + height);
        }
        openClips++;
        clipScopes++;
        events.add("clip:" + x + "," + y + "," + width + "," + height);
    }

    @Override
    public void endClip() {
        if (openClips == 0) {
            throw new IllegalStateException("endClip without a matching beginClip");
        }
        openClips--;
        events.add("endClip");
    }

    @Override
    public void fillRectangle(int x, int y, int width, int height, int argb) {
        if (width <= 0 || height <= 0) {
            throw new IllegalStateException("fill extent must be positive: " + width + "x" + height);
        }
        events.add("fill:" + x + "," + y + "," + width + "," + height + ",#" + hex(argb));
        failIfRequested();
    }

    @Override
    public void drawText(int x, int y, String text, int argb) {
        if (text == null || text.isEmpty()) {
            throw new IllegalStateException("text must be non-empty");
        }
        events.add("text:" + x + "," + y + ",'" + text + "',#" + hex(argb));
        failIfRequested();
    }

    /** Makes the next primitive throw after recording itself, standing in for a platform failure. */
    void failNextPrimitive(RuntimeException failure) {
        this.nextFailure = failure;
    }

    List<String> events() {
        return List.copyOf(events);
    }

    int clipScopes() {
        return clipScopes;
    }

    int openClips() {
        return openClips;
    }

    private void failIfRequested() {
        RuntimeException failure = nextFailure;
        if (failure != null) {
            nextFailure = null;
            throw failure;
        }
    }

    private static String hex(int argb) {
        return String.format("%08X", argb);
    }
}
