package com.github.postyizhan.betterquesting.api2.client.gui.misc;

import java.util.Objects;

/**
 * Pure-Java immutable 4-float anchor replacing LWJGL's {@code Vector4f} / {@code ReadableVector4f}
 * so GUI layout geometry remains headless-testable without LWJGL native utilities.
 */
public final class GuiAnchor {
    private final float x;
    private final float y;
    private final float z;
    private final float w;

    public GuiAnchor(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
    }

    public float getX() {
        return x;
    }

    public float getY() {
        return y;
    }

    public float getZ() {
        return z;
    }

    public float getW() {
        return w;
    }

    public GuiAnchor normalized() {
        return new GuiAnchor(
            Math.min(x, z),
            Math.min(y, w),
            Math.max(x, z),
            Math.max(y, w));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GuiAnchor other)) return false;
        return Float.compare(x, other.x) == 0
            && Float.compare(y, other.y) == 0
            && Float.compare(z, other.z) == 0
            && Float.compare(w, other.w) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(x, y, z, w);
    }

    @Override
    public String toString() {
        return "GuiAnchor[" + x + ", " + y + ", " + z + ", " + w + "]";
    }
}
