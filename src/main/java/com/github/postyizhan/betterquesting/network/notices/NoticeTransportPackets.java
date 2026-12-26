package com.github.postyizhan.betterquesting.network.notices;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/**
 * RIC transport wrapper for S2C {@code betterquesting:notification}.
 */
public final class NoticeTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "notification", false);

    private static final Packet REJECTED = new NoticePacket(new byte[0], null);

    private NoticeTransportPackets() {
    }

    public static void registerClient(BiConsumer<EntityPlayer, NoticeMessage> receive) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> {
            byte[] data = read(buffer, NoticeCodec.MAX_PAYLOAD_BYTES);
            return NoticeCodec.decode(data)
                .<Packet>map(msg -> new NoticePacket(new byte[0], player -> receive.accept(player, msg)))
                .orElse(REJECTED);
        });
    }

    public static Packet notice(NoticeMessage message) {
        return new NoticePacket(NoticeCodec.encode(message), null);
    }

    private static byte[] read(PacketByteBuf buffer, int max) {
        DataInputStream input = buffer == null ? null : buffer.getInputStream();
        if (input == null) return null;
        try {
            byte[] data = input.readNBytes(max + 1);
            return data.length <= max ? data : null;
        } catch (IOException ex) {
            return null;
        }
    }

    private record NoticePacket(byte[] frame, Consumer<EntityPlayer> handler) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (frame.length > 0) {
                buffer.write(frame, 0, frame.length);
            }
        }

        @Override
        public void apply(EntityPlayer player) {
            if (handler == null) return;
            try {
                handler.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting notification packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
