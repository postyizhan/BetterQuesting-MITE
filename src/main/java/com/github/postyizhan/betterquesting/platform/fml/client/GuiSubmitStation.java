package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui2.ClientGuiRefresh;
import com.github.postyizhan.betterquesting.platform.fml.ContainerSubmitStation;
import com.github.postyizhan.betterquesting.platform.fml.SubmitStationWindow;
import com.github.postyizhan.betterquesting.platform.fml.SubmitStationWindow.OpenData;
import com.github.postyizhan.betterquesting.platform.fml.SubmitStationWindow.SyncData;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;

/**
 * Client-side opener and binding-sync dispatcher for the {@code GuiContainerCanvas}-based
 * {@link com.github.postyizhan.betterquesting.client.gui2.inventory.GuiSubmitStation}.
 */
final class GuiSubmitStation {
    private GuiSubmitStation() {
    }

    static void handleMessage(EntityPlayer player, SubmitStationWindow.Message message) {
        Minecraft client = Minecraft.getMinecraft();
        if (player == null || client == null || player != client.thePlayer
            || player.worldObj == null || !player.worldObj.isRemote) {
            return;
        }
        if (message instanceof OpenData open) {
            ContainerSubmitStation container = ContainerSubmitStation.client(
                player, open.x(), open.y(), open.z(), open.bound(), open.questId(), open.taskId());
            container.windowId = open.windowId();
            client.displayGuiScreen(
                new com.github.postyizhan.betterquesting.client.gui2.inventory.GuiSubmitStation(null, container));
        } else if (message instanceof SyncData sync
            && player.openContainer instanceof ContainerSubmitStation container
            && container.windowId == sync.windowId()) {
            container.applyBinding(sync.bound(), sync.questId(), sync.taskId());
            ClientGuiRefresh.refreshIfNeeded();
        }
    }
}
