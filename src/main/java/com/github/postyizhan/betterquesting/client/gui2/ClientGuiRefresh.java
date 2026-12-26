package com.github.postyizhan.betterquesting.client.gui2;

import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import net.minecraft.Minecraft;

/**
 * Triggers live {@link INeedsRefresh#refreshGui()} on the currently displayed screen when synced
 * quest, reward, scoreboard, chapter, or setting data arrives on the client main thread.
 */
public final class ClientGuiRefresh {
    private ClientGuiRefresh() {
    }

    public static void refreshIfNeeded() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.currentScreen instanceof INeedsRefresh refreshable) {
                refreshable.refreshGui();
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
    }
}
