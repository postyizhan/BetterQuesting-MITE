package com.github.postyizhan.betterquesting.api2.client.gui.resources.lines;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;

public class GuiLineSequence implements IGuiLine {
    public final IGuiLine[] lines;
    private final float interval;

    public GuiLineSequence(float interval, IGuiLine... lines) {
        this.lines = lines == null ? new IGuiLine[0] : lines;
        this.interval = interval <= 0F ? 1F : interval;
    }

    @Override
    public void drawLine(IGuiRect start, IGuiRect end, int width, IGuiColor color, float partialTick, boolean animate) {
        IGuiLine current = getCurrentLine();
        if (current != null) current.drawLine(start, end, width, color, partialTick, animate);
    }

    @Override
    public void drawLine(IGuiRect start, IGuiRect end, int width, IGuiColor color, float partialTick) {
        IGuiLine current = getCurrentLine();
        if (current != null) current.drawLine(start, end, width, color, partialTick);
    }

    public IGuiLine getCurrentLine() {
        if (lines.length == 0) return null;
        int idx = (int) Math.floor((System.currentTimeMillis() / 1000D) % (lines.length * interval) / interval);
        return lines[Math.max(0, Math.min(lines.length - 1, idx))];
    }

    public IGuiLine[] getAllLines() {
        return lines;
    }
}
