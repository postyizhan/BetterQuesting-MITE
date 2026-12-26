package com.github.postyizhan.betterquesting.api2.client.gui.resources.lines;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;

public interface IGuiLine {
    default void drawLine(IGuiRect start, IGuiRect end, int width, IGuiColor color, float partialTick,
        boolean animate) {
        drawLine(start, end, width, color, partialTick);
    }

    void drawLine(IGuiRect start, IGuiRect end, int width, IGuiColor color, float partialTick);
}
