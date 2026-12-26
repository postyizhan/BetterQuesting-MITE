package com.github.postyizhan.betterquesting.api2.client.gui.controls;

public interface IValueIO<T> {
    T readValue();

    void writeValue(T value);

    T readValueRaw();

    void writeValueRaw(T value);
}
