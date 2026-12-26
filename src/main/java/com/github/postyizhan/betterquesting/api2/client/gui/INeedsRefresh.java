package com.github.postyizhan.betterquesting.api2.client.gui;

/**
 * Marks a screen that can refresh its live quest data without closing or losing user context.
 * Ported from upstream {@code betterquesting.api.client.gui.misc.INeedsRefresh}.
 */
public interface INeedsRefresh {
    void refreshGui();
}
