package com.github.postyizhan.betterquesting.network.standard;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/** Binds the standard NBT payloads and replies to their direction and login connection. */
public final class StandardChannelTransportPackets {
    public static final ResourceLocation SCORE_CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "score_sync", false);
    public static final ResourceLocation CHECKBOX_CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "task_checkbox", false);

    public static final int MAX_SCORE_ENTRIES = 240;
    private static final int VERSION = 1;
    private static final int SCORE_REQUEST = 1;
    private static final int SCORE_SNAPSHOT = 2;
    private static final int CHECKBOX_REQUEST = 3;
    private static final int CHECKBOX_RESULT = 4;
    private static final int HEADER_BYTES = 2 + 2 * Long.BYTES;
    // Root compound, data list and merge flag take 25 bytes before any score rows.
    public static final int SCORE_ENTRIES_BYTE_BUDGET = PacketLimits.MAX_ENVELOPE_BYTES - HEADER_BYTES - 25;
    private static final NbtLimits SCORE_LIMITS = new NbtLimits(
        6, 3 + 6L * MAX_SCORE_ENTRIES, 2, MAX_SCORE_ENTRIES, SCORE_ENTRIES_BYTE_BUDGET, 0, 0,
        PacketLimits.MAX_ENVELOPE_BYTES - HEADER_BYTES);
    private static final NbtLimits CLICK_LIMITS = new NbtLimits(2, 4, 3, 0, 16, 0, 0, 128);

    public record ScoreSnapshot(UUID token, ScoreSyncPayload payload) {}
    public record ClickRequest(UUID token, long id, CheckboxClick click) {}
    public record ClickReply(UUID token, long id, CheckboxStatus status) {}

    private StandardChannelTransportPackets() {}

    public static void registerServer(BiConsumer<EntityPlayer, UUID> score,
                                      BiConsumer<EntityPlayer, ClickRequest> checkbox) {
        PacketReader.registerServerPacketReader(SCORE_CHANNEL, buffer ->
            read(SCORE_CHANNEL, buffer, HEADER_BYTES, StandardChannelTransportPackets::decodeScoreRequest, score, true));
        PacketReader.registerServerPacketReader(CHECKBOX_CHANNEL, buffer ->
            read(CHECKBOX_CHANNEL, buffer, HEADER_BYTES + Long.BYTES + (int) CLICK_LIMITS.maxSerializedBytes(),
                StandardChannelTransportPackets::decodeClick, checkbox, true));
    }

    public static void registerClient(BiConsumer<EntityPlayer, ScoreSnapshot> score,
                                      BiConsumer<EntityPlayer, ClickReply> checkbox) {
        PacketReader.registerClientPacketReader(SCORE_CHANNEL, buffer ->
            read(SCORE_CHANNEL, buffer, PacketLimits.MAX_ENVELOPE_BYTES,
                StandardChannelTransportPackets::decodeSnapshot, score, false));
        PacketReader.registerClientPacketReader(CHECKBOX_CHANNEL, buffer ->
            read(CHECKBOX_CHANNEL, buffer, HEADER_BYTES + Long.BYTES + 1,
                StandardChannelTransportPackets::decodeClickReply, checkbox, false));
    }

    public static Packet scoreRequest(UUID token) {
        return outgoing(SCORE_CHANNEL, header(SCORE_REQUEST, token, 0));
    }

    public static Packet scoreSnapshot(UUID token, ScoreSyncPayload payload) {
        byte[] nbt = BoundedNbtWireCodec.encode(ScoreSyncCodec.encode(payload), SCORE_LIMITS);
        return outgoing(SCORE_CHANNEL, header(SCORE_SNAPSHOT, token, nbt.length).put(nbt));
    }

    public static int scoreEntryBytes(String objective) {
        if (objective.length() > SCORE_ENTRIES_BYTE_BUDGET) return SCORE_ENTRIES_BYTE_BUDGET + 1;
        // The fixed NBT fields from ScoreboardBQ.entry include a canonical 36-byte UUID.
        int bytes = 82;
        for (int i = 0; i < objective.length(); i++) {
            char character = objective.charAt(i);
            bytes++;
            if (character == 0 || character >= 0x80) bytes++;
            if (character >= 0x800) bytes++;
        }
        return bytes;
    }

    public static Packet click(UUID token, long id, CheckboxClick click) {
        byte[] nbt = BoundedNbtWireCodec.encode(CheckboxClickCodec.encode(click), CLICK_LIMITS);
        return outgoing(CHECKBOX_CHANNEL, header(CHECKBOX_REQUEST, token, Long.BYTES + nbt.length)
            .putLong(id).put(nbt));
    }

    public static Packet clickReply(UUID token, long id, CheckboxStatus status) {
        return outgoing(CHECKBOX_CHANNEL, header(CHECKBOX_RESULT, token, Long.BYTES + 1)
            .putLong(id).put((byte) status.code()));
    }

    private static UUID decodeScoreRequest(byte[] bytes) {
        ByteBuffer input = input(bytes, SCORE_REQUEST, 0);
        return input == null || input.remaining() != 2 * Long.BYTES ? null : readToken(input);
    }

    private static ScoreSnapshot decodeSnapshot(byte[] bytes) {
        ByteBuffer input = input(bytes, SCORE_SNAPSHOT, 1);
        if (input == null) return null;
        UUID token = readToken(input);
        return BoundedNbtWireCodec.decode(remaining(input), SCORE_LIMITS).flatMap(ScoreSyncCodec::decode)
            .map(payload -> new ScoreSnapshot(token, payload)).orElse(null);
    }

    private static ClickRequest decodeClick(byte[] bytes) {
        ByteBuffer input = input(bytes, CHECKBOX_REQUEST, Long.BYTES);
        if (input == null) return null;
        UUID token = readToken(input);
        long id = input.getLong();
        if (id <= 0) return null;
        // The three click fields are the entire body. A player selector is never accepted.
        CheckboxClick click = BoundedNbtWireCodec.decode(remaining(input), CLICK_LIMITS)
            .flatMap(CheckboxClickCodec::decode).orElse(null);
        return new ClickRequest(token, id, click);
    }

    private static ClickReply decodeClickReply(byte[] bytes) {
        ByteBuffer input = input(bytes, CHECKBOX_RESULT, Long.BYTES + 1);
        if (input == null || input.remaining() != 3 * Long.BYTES + 1) return null;
        UUID token = readToken(input);
        long id = input.getLong();
        CheckboxStatus status = CheckboxStatus.fromCode(input.get());
        return id > 0 && status != null ? new ClickReply(token, id, status) : null;
    }

    private static ByteBuffer header(int kind, UUID token, int bodyBytes) {
        return ByteBuffer.allocate(HEADER_BYTES + bodyBytes).put((byte) VERSION).put((byte) kind)
            .putLong(token.getMostSignificantBits()).putLong(token.getLeastSignificantBits());
    }

    private static ByteBuffer input(byte[] bytes, int kind, int minBodyBytes) {
        if (bytes == null || bytes.length < HEADER_BYTES + minBodyBytes) return null;
        ByteBuffer input = ByteBuffer.wrap(bytes);
        return input.get() == VERSION && input.get() == kind ? input : null;
    }

    private static UUID readToken(ByteBuffer input) {
        return new UUID(input.getLong(), input.getLong());
    }

    private static byte[] remaining(ByteBuffer input) {
        byte[] body = new byte[input.remaining()];
        input.get(body);
        return body;
    }

    private static Packet outgoing(ResourceLocation channel, ByteBuffer bytes) {
        return new WirePacket(channel, bytes.array(), null);
    }

    private static <T> Packet read(ResourceLocation channel, PacketByteBuf buffer, int limit,
                                   Function<byte[], T> decode, BiConsumer<EntityPlayer, T> receive,
                                   boolean reportMalformed) {
        T message = decode.apply(readBytes(buffer, limit));
        return new WirePacket(channel, new byte[0],
            message != null || reportMalformed ? player -> receive.accept(player, message) : null);
    }

    private static byte[] readBytes(PacketByteBuf buffer, int limit) {
        try {
            var input = buffer == null ? null : buffer.getInputStream();
            if (input == null) return null;
            byte[] bytes = input.readNBytes(limit + 1);
            return bytes.length <= limit ? bytes : null;
        } catch (IOException | RuntimeException invalid) {
            return null;
        }
    }

    private record WirePacket(ResourceLocation channel, byte[] bytes, Consumer<EntityPlayer> receiver) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            buffer.write(bytes, 0, bytes.length);
        }

        @Override
        public void apply(EntityPlayer player) {
            if (receiver == null) return;
            try {
                receiver.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting {} packet handler failed", channel, failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return channel;
        }
    }
}
