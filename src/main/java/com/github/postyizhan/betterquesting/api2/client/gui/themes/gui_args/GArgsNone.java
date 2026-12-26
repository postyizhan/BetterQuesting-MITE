package com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args;

import net.minecraft.GuiScreen;

public class GArgsNone {
    public static final GArgsNone NONE = new GArgsNone(null);

    public final GuiScreen parent;

    public GArgsNone(GuiScreen parent) {
        this.parent = parent;
    }
}
