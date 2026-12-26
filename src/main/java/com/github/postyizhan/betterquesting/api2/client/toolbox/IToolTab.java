package com.github.postyizhan.betterquesting.api2.client.toolbox;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;

/**
 * Ported from upstream {@code betterquesting.api2.client.toolbox.IToolTab}.
 */
public interface IToolTab {
    String getUnlocalisedName();

    IGuiPanel getTabGui(IGuiRect rect, CanvasQuestLine questLine, PanelToolController toolController);
}
