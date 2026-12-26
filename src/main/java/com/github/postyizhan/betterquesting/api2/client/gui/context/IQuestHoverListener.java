package com.github.postyizhan.betterquesting.api2.client.gui.context;

import javax.annotation.Nullable;

/** Receives changes to the raw target currently hovered in the quest UI. */
public interface IQuestHoverListener {
    void onQuestHoverChanged(@Nullable Object target);
}
