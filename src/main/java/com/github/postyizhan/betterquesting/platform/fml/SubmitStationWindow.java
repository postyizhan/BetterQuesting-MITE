package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.function.ObjIntConsumer;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;

/** Opens the station window before vanilla sends its initial inventory and cursor. */
public final class SubmitStationWindow {
    private static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "oss", false);
    private static final int VERSION = 1;

    private SubmitStationWindow() {}

    static void open(ServerPlayer player, TileSubmitStation station) {
        if (player.openContainer != player.inventoryContainer) player.closeScreen();
        player.incrementWindowID();
        ContainerSubmitStation container = new ContainerSubmitStation(player, station);
        container.windowId = player.currentWindowId;
        player.openContainer = container;
        Network.sendToClient(player, new OpenPacket(container.windowId, null));
        container.addCraftingToCrafters(player);
    }

    public static void registerClient(ObjIntConsumer<EntityPlayer> openScreen) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> {
            DataInputStream input = buffer == null ? null : buffer.getInputStream();
            return new OpenPacket(readWindowId(input), openScreen);
        });
    }

    static int readWindowId(DataInputStream input) {
        if (input == null) return 0;
        try {
            if (input.read() != VERSION) return 0;
            int id = input.read();
            return id >= 1 && id <= 100 && input.read() == -1 ? id : 0;
        } catch (IOException invalid) {
            return 0;
        }
    }

    private record OpenPacket(int windowId, ObjIntConsumer<EntityPlayer> openScreen) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            buffer.writeByte(VERSION);
            buffer.writeByte(windowId);
        }

        @Override
        public void apply(EntityPlayer player) {
            if (windowId != 0 && openScreen != null) openScreen.accept(player, windowId);
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
