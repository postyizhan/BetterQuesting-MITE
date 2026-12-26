package com.github.postyizhan.betterquesting.api2.client.gui.panels;

import java.util.List;
import javax.annotation.Nonnull;

public interface IGuiCanvas extends IGuiPanel {
    void addPanel(IGuiPanel panel);

    boolean removePanel(IGuiPanel panel);

    @Nonnull
    List<IGuiPanel> getChildren();

    void resetCanvas();
}
