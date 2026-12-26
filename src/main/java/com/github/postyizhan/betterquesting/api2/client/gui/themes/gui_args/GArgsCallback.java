package com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import net.minecraft.GuiScreen;

public class GArgsCallback<T> extends GArgsNone {
    public final T value;
    public final ICallback<T> callback;

    public GArgsCallback(GuiScreen parent, T value, ICallback<T> callback) {
        super(parent);
        this.value = value;
        this.callback = callback;
    }
}
