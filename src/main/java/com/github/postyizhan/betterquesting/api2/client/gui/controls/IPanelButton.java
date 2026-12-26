package com.github.postyizhan.betterquesting.api2.client.gui.controls;

import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;

public interface IPanelButton extends IGuiPanel {
    int getButtonID();

    boolean isActive();

    void setActive(boolean state);

    void onButtonClick();
}
