package com.github.postyizhan.betterquesting.api2.client.gui.panels.bars;

import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;

public interface IBarFill extends IGuiPanel {
    IBarFill setFillDriver(IValueIO<Float> driver);

    IBarFill setFlipped(boolean flipped);

    IBarFill setFillColor(IGuiColor color);

    IBarFill setBarTexture(IGuiTexture back, IGuiTexture front);
}
