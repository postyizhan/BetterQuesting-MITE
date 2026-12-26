package com.github.postyizhan.betterquesting.network.questaction;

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
 * RIC transport wrapper for C2S {@code betterquesting:quest_action}.
 */
public final class QuestActionTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "quest_action", false);

    private static final Packet REJECTED = new ActionPacket(new byte[0], null);

    private QuestActionTransportPackets() {
    }

    public static void registerServer(BiConsumer<EntityPlayer, QuestActionRequest> receive) {
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> {
            byte[] data = read(buffer, QuestActionCodec.MAX_PAYLOAD_BYTES);
            return QuestActionCodec.decode(data)
                .<Packet>map(req -> new ActionPacket(new byte[0], player -> receive.accept(player, req)))
                .orElse(REJECTED);
        });
    }

    public static Packet request(QuestActionRequest request) {
        return new ActionPacket(QuestActionCodec.encode(request), null);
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

    private record ActionPacket(byte[] frame, Consumer<EntityPlayer> handler) implements Packet {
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
                BetterQuestingMod.LOGGER.error("BetterQuesting quest_action packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
