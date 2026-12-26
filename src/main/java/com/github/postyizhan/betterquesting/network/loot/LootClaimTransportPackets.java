package com.github.postyizhan.betterquesting.network.loot;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.ResourceLocation;

/**
 * S2C RIC transport wrapper for {@code bq_standard:loot_claim} (upstream {@code NetLootClaim}).
 */
public final class LootClaimTransportPackets {
    public static final ResourceLocation CHANNEL = new ResourceLocation("bq_standard", "loot_claim", false);

    private static final NbtLimits LIMITS = new NbtLimits(
        10, 4096, 128, 256, 1024, 0, 512, PacketLimits.MAX_ENVELOPE_BYTES);
    private static final Packet REJECTED = new ClaimPacket(null, null);

    private LootClaimTransportPackets() {
    }

    public static void registerClient(BiConsumer<EntityPlayer, LootClaimFrame> receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> read(buffer)
            .flatMap(LootClaimFrame::decode)
            .<Packet>map(frame -> new ClaimPacket(null, player -> receiver.accept(player, frame)))
            .orElse(REJECTED));
    }

    public static Packet s2c(LootClaimFrame frame) {
        NBTTagCompound tag = Objects.requireNonNull(frame, "frame").writeToNBT(new NBTTagCompound());
        return new ClaimPacket(BoundedNbtWireCodec.encode(tag, LIMITS), null);
    }

    static Optional<LootClaimFrame> decode(byte[] bytes) {
        if (bytes == null) return Optional.empty();
        try {
            return BoundedNbtWireCodec.decode(bytes, LIMITS).flatMap(LootClaimFrame::decode);
        } catch (RuntimeException | StackOverflowError malformed) {
            return Optional.empty();
        }
    }

    private static Optional<NBTTagCompound> read(PacketByteBuf buffer) {
        var input = buffer == null ? null : buffer.getInputStream();
        if (input == null) return Optional.empty();
        try {
            byte[] data = input.readNBytes((int) LIMITS.maxSerializedBytes() + 1);
            if (data.length > LIMITS.maxSerializedBytes()) {
                return Optional.empty();
            }
            return BoundedNbtWireCodec.decode(data, LIMITS);
        } catch (IOException | RuntimeException | StackOverflowError malformed) {
            return Optional.empty();
        }
    }

    private record ClaimPacket(byte[] frame, Consumer<EntityPlayer> handler) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (frame != null && frame.length > 0) {
                buffer.write(frame, 0, frame.length);
            }
        }

        @Override
        public void apply(EntityPlayer player) {
            if (handler == null) return;
            try {
                handler.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting loot_claim packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
