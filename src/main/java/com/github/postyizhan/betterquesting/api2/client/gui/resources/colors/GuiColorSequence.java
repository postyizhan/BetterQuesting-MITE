package com.github.postyizhan.betterquesting.api2.client.gui.resources.colors;

public class GuiColorSequence implements IGuiColor {
    private final IGuiColor[] colors;
    private final float interval;

    public GuiColorSequence(float interval, IGuiColor... colors) {
        this.colors = colors == null ? new IGuiColor[0] : colors;
        this.interval = interval <= 0F ? 1F : interval;
    }

    @Override
    public int getRGB() {
        IGuiColor current = getCurrentColor();
        return current == null ? 0xFFFFFFFF : current.getRGB();
    }

    @Override
    public float getRed() {
        IGuiColor current = getCurrentColor();
        return current == null ? 1F : current.getRed();
    }

    @Override
    public float getGreen() {
        IGuiColor current = getCurrentColor();
        return current == null ? 1F : current.getGreen();
    }

    @Override
    public float getBlue() {
        IGuiColor current = getCurrentColor();
        return current == null ? 1F : current.getBlue();
    }

    @Override
    public float getAlpha() {
        IGuiColor current = getCurrentColor();
        return current == null ? 1F : current.getAlpha();
    }

    @Override
    public void applyGlColor() {
        IGuiColor current = getCurrentColor();
        if (current != null) current.applyGlColor();
    }

    public IGuiColor getCurrentColor() {
        if (colors.length == 0) return null;
        int idx = (int) Math.floor((System.currentTimeMillis() / 1000D) % (colors.length * interval) / interval);
        return colors[Math.max(0, Math.min(colors.length - 1, idx))];
    }

    public IGuiColor[] getAllColors() {
        return this.colors;
    }
}
