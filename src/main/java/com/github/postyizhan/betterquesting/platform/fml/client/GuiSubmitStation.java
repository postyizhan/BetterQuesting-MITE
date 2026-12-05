package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.platform.fml.ContainerSubmitStation;
import net.minecraft.EntityPlayer;
import net.minecraft.GuiContainer;
import net.minecraft.I18n;
import net.minecraft.Minecraft;
import net.minecraft.Slot;

final class GuiSubmitStation extends GuiContainer {
    private final ContainerSubmitStation station;

    private GuiSubmitStation(ContainerSubmitStation station) {
        super(station);
        this.station = station;
    }

    static void open(EntityPlayer player, int windowId) {
        Minecraft client = Minecraft.getMinecraft();
        if (player == null || player != client.thePlayer || player.worldObj == null || !player.worldObj.isRemote) return;
        ContainerSubmitStation station = ContainerSubmitStation.client(player);
        station.windowId = windowId;
        client.displayGuiScreen(new GuiSubmitStation(station));
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRenderer.drawString(I18n.getString("betterquesting.title.submit_station"), 8, 7, 0x404040);
        fontRenderer.drawString(I18n.getString("betterquesting.submit_station.input"), 44, 24, 0x404040);
        fontRenderer.drawString(I18n.getString("betterquesting.submit_station.output"), 116, 24, 0x404040);
        if (!station.isBound()) {
            fontRenderer.drawString(I18n.getString("betterquesting.submit_station.unbound"), 8, 57, 0x404040);
        }
        fontRenderer.drawString(I18n.getString("container.inventory"), 8, 70, 0x404040);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTick, int mouseX, int mouseY) {
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xffc6c6c6);
        for (Object entry : station.inventorySlots) {
            Slot slot = (Slot) entry;
            int x = guiLeft + slot.xDisplayPosition;
            int y = guiTop + slot.yDisplayPosition;
            drawRect(x - 1, y - 1, x + 17, y + 17, 0xfff0f0f0);
            drawRect(x - 1, y - 1, x + 16, y + 16, 0xff8b8b8b);
        }
    }
}
