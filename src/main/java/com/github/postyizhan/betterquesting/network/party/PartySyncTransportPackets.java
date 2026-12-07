package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import java.io.IOException;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.ResourceLocation;

/** Registers both directions of the party snapshot channel with RIC. */
public final class PartySyncTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "party_sync", false);

    private static final NbtLimits REQUEST_LIMITS = new NbtLimits(4, 32, 16, 32, 128, 0, 1024, 4352);
    private static final NbtLimits REPLY_LIMITS = new NbtLimits(
        12, 8192, 256, 1024, 2048, 0, 1024, PacketLimits.MAX_ENVELOPE_BYTES);
    private static final String REQUEST_ID = "requestId";
    private static final String RESULT = "result";
    private static final Packet REJECTED = new SyncPacket(null, null);

    public record Request(long id, PartySyncRequest selection) {}

    public record Reply(long id, PartySyncReply result) {}

    private PartySyncTransportPackets() {}

    public static void registerServer(BiConsumer<EntityPlayer, Request> receiver) {
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> read(buffer, REQUEST_LIMITS)
            .filter(tag -> !tag.hasKey(RESULT) && !tag.hasKey(PartySyncPayloadCodec.TAG_MERGE)
                && !tag.hasKey(PartySyncPayloadCodec.TAG_PARTY_LIST))
            .flatMap(tag -> PartySyncRequestCodec.decode(tag)
                .map(request -> new Request(tag.getLong(REQUEST_ID), request)))
            .<Packet>map(request -> new SyncPacket(null, player -> receiver.accept(player, request)))
            .orElse(REJECTED));
    }

    public static void registerClient(BiConsumer<EntityPlayer, Reply> receiver) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> read(buffer, REPLY_LIMITS)
            .filter(tag -> NbtCompat.getTagId(tag, RESULT) == 1
                && !tag.hasKey(PartySyncRequestCodec.TAG_PARTY_IDS))
            .flatMap(PartySyncTransportPackets::decodeReply)
            .<Packet>map(reply -> new SyncPacket(null, player -> receiver.accept(player, reply)))
            .orElse(REJECTED));
    }

    public static Packet request(long id, PartySyncRequest selection) {
        return encode(id, PartySyncRequestCodec.encode(selection), REQUEST_LIMITS);
    }

    public static Packet reply(long id, PartySyncReply result) {
        if (result.status().wireId() < 0) throw new IllegalArgumentException("Invalid party-sync wire status");
        NBTTagCompound tag = PartySyncPayloadCodec.encode(result.payload());
        tag.setByte(RESULT, (byte) result.status().wireId());
        try {
            return encode(id, tag, REPLY_LIMITS);
        } catch (IllegalArgumentException failure) {
            if (id <= 0 || !removeMemberCounts(tag)) throw failure;
            // Keep the legacy snapshot available when the optional counts exceed the existing bounds.
            return encode(id, tag, REPLY_LIMITS);
        }
    }

    private static boolean removeMemberCounts(NBTTagCompound tag) {
        var entries = tag.getTagList(PartySyncPayloadCodec.TAG_PARTY_LIST);
        boolean removed = false;
        for (int i = 0; i < entries.tagCount(); i++) {
            var config = NbtCompat.getCompoundAt(entries, i).getCompoundTag(PartySyncPayloadCodec.TAG_PARTY_CONFIG);
            if (config.hasKey(PartySyncSnapshot.MEMBER_COMPLETED_QUESTS)) {
                config.removeTag(PartySyncSnapshot.MEMBER_COMPLETED_QUESTS);
                removed = true;
            }
        }
        return removed;
    }

    private static Optional<Reply> decodeReply(NBTTagCompound tag) {
        var status = PartySyncReply.Status.fromWire(tag.getByte(RESULT));
        if (status == null) return Optional.empty();
        return PartySyncPayloadCodec.decode(tag)
            .filter(payload -> status.appliesSnapshot() || payload.entries().isEmpty())
            .map(payload -> new Reply(tag.getLong(REQUEST_ID), new PartySyncReply(status, payload)));
    }

    private static Packet encode(long id, NBTTagCompound tag, NbtLimits limits) {
        if (id <= 0) throw new IllegalArgumentException("Invalid party-sync request ID");
        tag.setLong(REQUEST_ID, id);
        return new SyncPacket(BoundedNbtWireCodec.encode(tag, limits), null);
    }

    private static Optional<NBTTagCompound> read(PacketByteBuf buffer, NbtLimits limits) {
        var input = buffer == null ? null : buffer.getInputStream();
        if (input == null) return Optional.empty();
        try {
            return BoundedNbtWireCodec.decode(input.readNBytes((int) limits.maxSerializedBytes() + 1), limits)
                .filter(tag -> NbtCompat.getTagId(tag, REQUEST_ID) == 4 && tag.getLong(REQUEST_ID) > 0);
        } catch (IOException | RuntimeException malformed) {
            return Optional.empty();
        }
    }

    private record SyncPacket(byte[] bytes, Consumer<EntityPlayer> dispatch) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (bytes != null) buffer.write(bytes, 0, bytes.length);
        }

        @Override
        public void apply(EntityPlayer player) {
            if (dispatch == null) return;
            try {
                dispatch.accept(player);
            } catch (RuntimeException failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting party-sync packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
