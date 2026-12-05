package com.github.postyizhan.betterquesting.network.claim;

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

/** RIC readers share the channel. The claim codec checks the direction independently of RIC. */
public final class RewardClaimTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "claim", false);

    private static final Packet REJECTED = new ClaimPacket(new byte[0], null);

    private RewardClaimTransportPackets() {}

    public static void registerServer(BiConsumer<EntityPlayer, byte[]> receive) {
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> {
            byte[] frame = read(buffer, RewardClaimCodec.MAX_ENCODED_REQUEST_BYTES);
            return frame == null ? REJECTED : new ClaimPacket(frame, player -> receive.accept(player, frame));
        });
    }

    public static void registerClient(Consumer<RewardClaimResult> receive) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> {
            byte[] frame = read(buffer, RewardClaimCodec.MAX_ENCODED_RESULT_BYTES);
            return RewardClaimCodec.decodeResult(frame)
                .<Packet>map(result -> new ClaimPacket(frame, player -> receive.accept(result)))
                .orElse(REJECTED);
        });
    }

    public static Packet request(RewardClaimRequest request) {
        return new ClaimPacket(RewardClaimCodec.encodeRequest(request), null);
    }

    /** Wraps a result already encoded by {@link RewardClaimService}. */
    public static Packet result(byte[] frame) {
        if (frame == null || frame.length != RewardClaimCodec.MAX_ENCODED_RESULT_BYTES) {
            throw new IllegalArgumentException("Invalid reward claim result length");
        }
        return new ClaimPacket(frame.clone(), null);
    }

    private static byte[] read(PacketByteBuf buffer, int length) {
        DataInputStream input = buffer == null ? null : buffer.getInputStream();
        if (input == null) return null;
        try {
            byte[] frame = input.readNBytes(length + 1);
            return frame.length == length ? frame : null;
        } catch (IOException invalid) {
            return null;
        }
    }

    private record ClaimPacket(byte[] frame, Consumer<EntityPlayer> receive) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (frame.length > 0) buffer.write(frame, 0, frame.length);
        }

        @Override
        public void apply(EntityPlayer player) {
            if (receive == null) return;
            try {
                receive.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting claim packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
