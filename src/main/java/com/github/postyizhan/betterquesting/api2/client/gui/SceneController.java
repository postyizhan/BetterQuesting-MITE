package com.github.postyizhan.betterquesting.api2.client.gui;

import javax.annotation.Nullable;
import net.minecraft.GuiScreen;

/**
 * Tracks the currently active {@link IScene}. Screen transitions are reported by
 * {@code GuiScreenTransitionMixin} (replacing Forge's {@code GuiOpenEvent}).
 */
public class SceneController {
    private static IScene curScene = null;

    @Nullable
    public static IScene getActiveScene() {
        return curScene;
    }

    public static void setActiveScene(@Nullable IScene scene) {
        curScene = scene;
    }

    public static void onGuiOpen(@Nullable GuiScreen newScreen) {
        curScene = (newScreen instanceof IScene scene) ? scene : null;
    }
}
