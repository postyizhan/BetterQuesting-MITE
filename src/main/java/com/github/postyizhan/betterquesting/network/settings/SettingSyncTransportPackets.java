package com.github.postyizhan.betterquesting.network.settings;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.sync.LoginSettingsSnapshot;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/** Direction-specific RIC readers for the shared settings channel. */
public final class SettingSyncTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "setting_sync", false);

    private static final Packet REJECTED = new SettingsPacket(new byte[0], null);

    private SettingSyncTransportPackets() {}

    public static void registerServer(BiConsumer<EntityPlayer, SettingSyncCodec.Request> receive) {
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> {
            // Only the header and the presence of a trailing byte matter on this side.
            byte[] prefix = read(buffer, 3);
            return SettingSyncCodec.decodeRequest(prefix)
                .<Packet>map(request -> new SettingsPacket(prefix, player -> receive.accept(player, request)))
                .orElse(REJECTED);
        });
    }

    public static void registerClient(BiConsumer<EntityPlayer, SettingSyncCodec.Snapshot> receive) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> {
            byte[] frame = read(buffer, SettingSyncCodec.MAX_SNAPSHOT_BYTES + 1);
            return SettingSyncCodec.decodeSnapshot(frame)
                .<Packet>map(snapshot -> new SettingsPacket(frame, player -> receive.accept(player, snapshot)))
                .orElse(REJECTED);
        });
    }

    public static Packet readRequest() {
        return new SettingsPacket(SettingSyncCodec.readRequest(), null);
    }

    public static Packet readOnly() {
        return new SettingsPacket(SettingSyncCodec.readOnly(), null);
    }

    public static Packet snapshot(UUID connectionToken, LoginSettingsSnapshot settings) {
        return new SettingsPacket(SettingSyncCodec.encodeSnapshot(connectionToken, settings), null);
    }

    private static byte[] read(PacketByteBuf buffer, int limit) {
        DataInputStream input = buffer == null ? null : buffer.getInputStream();
        if (input == null) return null;
        try {
            return input.readNBytes(limit);
        } catch (IOException invalid) {
            return null;
        }
    }

    private record SettingsPacket(byte[] wire, Consumer<EntityPlayer> receive) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (wire.length > 0) buffer.write(wire, 0, wire.length);
        }

        @Override
        public void apply(EntityPlayer player) {
            if (receive == null) return;
            try {
                receive.accept(player);
            } catch (RuntimeException failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting setting_sync handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
