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
            int max = Math.max(RewardClaimCodec.MAX_ENCODED_REQUEST_BYTES, RewardClaimCodec.CHECK_BYTES);
            byte[] frame = read(buffer, max);
            if (frame == null || (frame.length != RewardClaimCodec.MAX_ENCODED_REQUEST_BYTES
                && frame.length != RewardClaimCodec.CHECK_BYTES)) {
                return REJECTED;
            }
            return new ClaimPacket(frame, player -> receive.accept(player, frame));
        });
    }

    public static void registerClient(Consumer<RewardClaimResult> receive) {
        registerClient((player, result) -> receive.accept(result), (player, check) -> {});
    }

    public static void registerClient(
        BiConsumer<EntityPlayer, RewardClaimResult> receive, BiConsumer<EntityPlayer, RewardClaimCheck.Result> receiveCheck
    ) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> {
            int max = Math.max(RewardClaimCodec.MAX_ENCODED_RESULT_BYTES, RewardClaimCodec.CHECK_RESULT_BYTES);
            byte[] frame = read(buffer, max);
            return RewardClaimCodec.decodeResult(frame)
                .<Packet>map(result -> new ClaimPacket(frame, player -> receive.accept(player, result)))
                .orElseGet(() -> RewardClaimCodec.decodeCheckResult(frame)
                    .<Packet>map(result -> new ClaimPacket(frame, player -> receiveCheck.accept(player, result)))
                    .orElse(REJECTED));
        });
    }

    public static Packet check(RewardClaimCheck check) {
        return new ClaimPacket(RewardClaimCodec.encodeCheck(check), null);
    }

    public static Packet checkResult(RewardClaimCheck.Result result) {
        return new ClaimPacket(RewardClaimCodec.encodeCheckResult(result), null);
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

    private static byte[] read(PacketByteBuf buffer, int maximum) {
        DataInputStream input = buffer == null ? null : buffer.getInputStream();
        if (input == null) return null;
        try {
            byte[] frame = input.readNBytes(maximum + 1);
            return frame.length <= maximum ? frame : null;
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
