package com.github.postyizhan.betterquesting.api2.client.gui.misc;

import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import java.util.Objects;

public class GuiRectLerp implements IGuiRect {
    private IGuiRect startRect;
    private IGuiRect targetRect;
    private long duration = 200L;
    private long startTimeMs;
    private final ProxyRect proxyRect;

    public GuiRectLerp(IGuiRect start) {
        Objects.requireNonNull(start, "start");
        this.startRect = start;
        this.targetRect = start;
        this.proxyRect = new ProxyRect(start);
        this.startTimeMs = System.currentTimeMillis();
    }

    public void lerpTo(IGuiRect target, long time) {
        Objects.requireNonNull(target, "target");
        if (time <= 0) return;
        this.startRect = new GuiRectangle(getX(), getY(), getWidth(), getHeight(), getDepth());
        this.targetRect = target;
        this.duration = time;
        this.startTimeMs = System.currentTimeMillis();
        this.proxyRect.changeReference(target);
    }

    public void snapTo(IGuiRect target) {
        Objects.requireNonNull(target, "target");
        this.startRect = target;
        this.targetRect = target;
        this.startTimeMs = System.currentTimeMillis();
        this.proxyRect.changeReference(target);
    }

    public IGuiRect getProxyRect() {
        return proxyRect;
    }

    public boolean isIdle() {
        if (startRect == targetRect) return true;
        if (System.currentTimeMillis() - startTimeMs >= duration) {
            this.startRect = this.targetRect;
            return true;
        }
        return false;
    }

    @Override
    public int getX() {
        return isIdle() ? targetRect.getX()
            : (int) Math.round(RenderUtils.lerpDouble(
                startRect.getX(), targetRect.getX(),
                (System.currentTimeMillis() - startTimeMs) / (double) duration));
    }

    @Override
    public int getY() {
        return isIdle() ? targetRect.getY()
            : (int) Math.round(RenderUtils.lerpDouble(
                startRect.getY(), targetRect.getY(),
                (System.currentTimeMillis() - startTimeMs) / (double) duration));
    }

    @Override
    public int getWidth() {
        return isIdle() ? targetRect.getWidth()
            : (int) Math.round(RenderUtils.lerpDouble(
                startRect.getWidth(), targetRect.getWidth(),
                (System.currentTimeMillis() - startTimeMs) / (double) duration));
    }

    @Override
    public int getHeight() {
        return isIdle() ? targetRect.getHeight()
            : (int) Math.round(RenderUtils.lerpDouble(
                startRect.getHeight(), targetRect.getHeight(),
                (System.currentTimeMillis() - startTimeMs) / (double) duration));
    }

    @Override
    public int getDepth() {
        return targetRect.getDepth();
    }

    @Override
    public IGuiRect getParent() {
        return targetRect.getParent();
    }

    @Override
    public void setParent(IGuiRect rect) {
        targetRect.setParent(rect);
    }

    @Override
    public boolean contains(int x, int y) {
        return targetRect.contains(x, y);
    }

    @Override
    public int compareTo(IGuiRect o) {
        return targetRect.compareTo(o);
    }
}
