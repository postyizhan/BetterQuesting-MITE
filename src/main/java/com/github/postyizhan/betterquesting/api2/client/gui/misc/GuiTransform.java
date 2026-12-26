package com.github.postyizhan.betterquesting.api2.client.gui.misc;

public final class GuiTransform implements IGuiRect {
    private IGuiRect parent;
    private final GuiAnchor anchor;
    private final GuiPadding padding;
    private int drawOrder;

    public GuiTransform() {
        this(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0);
    }

    public GuiTransform(GuiAnchor anchor) {
        this(anchor, new GuiPadding(0, 0, 0, 0), 0);
    }

    public GuiTransform(GuiAnchor anchor, int xOff, int yOff, int width, int height, int order) {
        this(
            new GuiAnchor(anchor.getX(), anchor.getY(), anchor.getX(), anchor.getY()),
            new GuiPadding(xOff, yOff, -xOff - width, -yOff - height),
            order);
    }

    public GuiTransform(GuiAnchor anchor, GuiPadding padding, int depth) {
        this.anchor = anchor.normalized();
        this.padding = padding;
        this.drawOrder = depth;
    }

    public GuiPadding getPadding() {
        return this.padding;
    }

    public GuiAnchor getAnchor() {
        return this.anchor;
    }

    public void setDrawDepth(int order) {
        this.drawOrder = order;
    }

    @Override
    public int getX() {
        int i = parent == null ? 0 : (parent.getX() + (int) Math.ceil(parent.getWidth() * this.anchor.getX()));
        return i + padding.getLeft();
    }

    @Override
    public int getY() {
        int i = parent == null ? 0 : (parent.getY() + (int) Math.ceil(parent.getHeight() * this.anchor.getY()));
        return i + padding.getTop();
    }

    @Override
    public int getWidth() {
        int start = parent == null ? 0 : (int) Math.ceil(parent.getWidth() * this.anchor.getX());
        int end = parent == null ? 0 : (int) Math.ceil(parent.getWidth() * this.anchor.getZ());
        return (end - start) - (padding.getRight() + padding.getLeft());
    }

    @Override
    public int getHeight() {
        int start = parent == null ? 0 : (int) Math.ceil(parent.getHeight() * this.anchor.getY());
        int end = parent == null ? 0 : (int) Math.ceil(parent.getHeight() * this.anchor.getW());
        return (end - start) - (padding.getBottom() + padding.getTop());
    }

    @Override
    public int getDepth() {
        return this.drawOrder;
    }

    @Override
    public IGuiRect getParent() {
        return parent;
    }

    @Override
    public void setParent(IGuiRect rect) {
        this.parent = rect;
    }

    @Override
    public boolean contains(int x3, int y3) {
        int x1 = getX();
        int y1 = getY();
        int w = getWidth();
        int h = getHeight();
        return x3 >= x1 && x3 < x1 + w && y3 >= y1 && y3 < y1 + h;
    }

    @Override
    public int compareTo(IGuiRect o) {
        return Integer.compare(o.getDepth(), this.drawOrder);
    }
}
