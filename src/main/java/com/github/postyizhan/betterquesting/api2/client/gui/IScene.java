package com.github.postyizhan.betterquesting.api2.client.gui;

import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import javax.annotation.Nonnull;

/**
 * Root canvas handling top-level screen functions such as popups.
 * Ported from upstream {@code betterquesting.api2.client.gui.IScene}.
 */
public interface IScene extends IGuiCanvas {
    void openPopup(@Nonnull IGuiPanel panel);

    void closePopup();
}
