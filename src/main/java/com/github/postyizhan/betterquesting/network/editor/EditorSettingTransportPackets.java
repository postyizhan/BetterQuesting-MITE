package com.github.postyizhan.betterquesting.network.editor;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.settings.SettingSync;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.ResourceLocation;

/**
 * Single-packet C2S channel for editing global {@code QuestSettings}
 * ({@code betterquesting:eds}, 18 chars &lt;= 20), reusing {@link SettingSync#encode}
 * and {@link SettingSync#decide}.
 */
public final class EditorSettingTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "eds", false);

    private static final Packet REJECTED = new SettingPacket(null, null);

    private EditorSettingTransportPackets() {
    }

    public static void registerServer(BiConsumer<EntityPlayer, NBTTagCompound> receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerServerPacketReader(CHANNEL, buffer ->
            EditorPayloadTransport.readSinglePacketNbt(buffer, EditorPayloadTransport.SINGLE_PACKET_NBT_LIMITS)
                .<Packet>map(envelope -> new SettingPacket(null, player -> receiver.accept(player, envelope)))
                .orElse(REJECTED));
    }

    public static Packet encodeC2S(NBTTagCompound settingsTag) {
        Objects.requireNonNull(settingsTag, "settingsTag");
        NBTTagCompound envelope = SettingSync.encode(settingsTag);
        byte[] bytes = BoundedNbtWireCodec.encode(envelope, EditorPayloadTransport.SINGLE_PACKET_NBT_LIMITS);
        if (bytes.length > PacketLimits.MAX_ENVELOPE_BYTES) {
            throw new IllegalArgumentException("Settings edit payload exceeds 32766 bytes");
        }
        return new SettingPacket(bytes, null);
    }

    private record SettingPacket(byte[] frame, Consumer<EntityPlayer> handler) implements Packet {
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
                BetterQuestingMod.LOGGER.error("BetterQuesting eds packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
