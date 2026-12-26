package com.github.postyizhan.betterquesting.api2.client.gui.controls;

import com.github.postyizhan.betterquesting.api.misc.ICallback;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;

public class PanelButtonStorage<T> extends PanelButton {
    private T stored = null;
    private ICallback<T> callback = null;

    public PanelButtonStorage(IGuiRect rect, int id, String txt, T value) {
        super(rect, id, txt);
        this.stored = value;
    }

    public PanelButtonStorage<T> setStoredValue(T value) {
        this.stored = value;
        return this;
    }

    public T getStoredValue() {
        return stored;
    }

    public PanelButtonStorage<T> setCallback(ICallback<T> callback) {
        this.callback = callback;
        return this;
    }

    public ICallback<T> getCallback() {
        return this.callback;
    }

    @Override
    public void onButtonClick() {
        if (callback != null) this.callback.setValue(this.getStoredValue());
    }
}
