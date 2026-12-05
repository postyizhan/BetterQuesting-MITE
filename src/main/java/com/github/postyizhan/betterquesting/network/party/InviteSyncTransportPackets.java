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

/** Direction-specific envelopes for the invite inbox codec and its commands. */
public final class InviteSyncTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "invite_sync", false);
    public static final long MAX_DURATION_MILLIS = 5 * 60 * 1000L;
    public static final int MAX_INBOX_ENTRIES = 512;

    private static final NbtLimits REQUEST_LIMITS = new NbtLimits(2, 6, 5, 0, 16, 0, 0, 160);
    private static final NbtLimits REPLY_LIMITS = new NbtLimits(
        8, 3L * MAX_INBOX_ENTRIES + 20, 4, MAX_INBOX_ENTRIES, 36, 0, MAX_INBOX_ENTRIES,
        PacketLimits.MAX_ENVELOPE_BYTES);
    private static final String ID = "id";
    private static final String COMMAND = "command";
    private static final String PARTY = "partyID";
    private static final String USERNAME = "username";
    private static final String DURATION = "duration";
    private static final String STATUS = "status";
    private static final String UPDATE = "update";

    public enum Command {
        POST(0), ACCEPT(1), DECLINE(2), ACK(3);

        private final int code;

        Command(int code) {
            this.code = code;
        }

        private static Command decode(byte code) {
            for (Command value : values()) if (value.code == code) return value;
            return null;
        }
    }

    public enum Status {
        SENT(0), ACCEPTED(1), DECLINED(2), EXPIRED(3), OFFLINE(4), NO_PARTY(5), FORBIDDEN(6),
        ALREADY_IN_PARTY(7), BLOCKED(8), DISABLED(9), UNAVAILABLE(10), NO_INVITE(11), NOT_READY(12),
        INVALID(13), OPERATION_REJECTED(14), INBOX(15), ACKNOWLEDGED(16), UNKNOWN_DELIVERY(17),
        INBOX_FULL(18);

        private final int code;

        Status(int code) {
            this.code = code;
        }

        private static Status decode(byte code) {
            for (Status value : values()) if (value.code == code) return value;
            return null;
        }

        public boolean isAckResult() {
            return this == ACKNOWLEDGED || this == UNKNOWN_DELIVERY;
        }
    }

    public record Request(long id, Command command, int partyId, String username, long durationMillis) {
        public static Request post(long id, int partyId, String username, long durationMillis) {
            return new Request(id, Command.POST, partyId, username, durationMillis);
        }

        public static Request accept(long id, int partyId) {
            return new Request(id, Command.ACCEPT, partyId, null, 0L);
        }

        public static Request decline(long id, int partyId) {
            return new Request(id, Command.DECLINE, partyId, null, 0L);
        }

        public static Request ack(long deliveryId) {
            return new Request(deliveryId, Command.ACK, -1, null, 0L);
        }
    }

    /** The ID refers to a server delivery when update is present or status is an ACK result. */
    public record Reply(long id, Status status, InviteSyncMessage update) {}

    private InviteSyncTransportPackets() {}

    public static void registerServer(BiConsumer<EntityPlayer, Request> receive, Consumer<EntityPlayer> malformed) {
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> {
            Request request = read(buffer, REQUEST_LIMITS).map(InviteSyncTransportPackets::decodeRequest).orElse(null);
            return new WirePacket(null, request == null ? malformed : player -> receive.accept(player, request));
        });
    }

    public static void registerClient(BiConsumer<EntityPlayer, Reply> receive) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> {
            Reply reply = read(buffer, REPLY_LIMITS).map(InviteSyncTransportPackets::decodeReply).orElse(null);
            return new WirePacket(null, reply == null ? null : player -> receive.accept(player, reply));
        });
    }

    public static Packet request(Request request) {
        NBTTagCompound tag = envelope(request.id());
        tag.setByte(COMMAND, (byte) request.command().code);
        if (request.command() != Command.ACK) tag.setInteger(PARTY, request.partyId());
        if (request.command() == Command.POST) {
            tag.setString(USERNAME, request.username());
            tag.setLong(DURATION, request.durationMillis());
        }
        return encode(tag, REQUEST_LIMITS);
    }

    public static Packet result(long id, Status status) {
        return update(id, status, null);
    }

    public static Packet update(long id, Status status, InviteSyncMessage message) {
        if (!validReply(status, message)) throw new IllegalArgumentException("Invalid invite-sync reply");
        NBTTagCompound tag = envelope(id);
        tag.setByte(STATUS, (byte) status.code);
        if (message != null) tag.setTag(UPDATE, InviteSyncCodec.encode(message));
        return encode(tag, REPLY_LIMITS);
    }

    private static NBTTagCompound envelope(long id) {
        if (id <= 0) throw new IllegalArgumentException("Invalid invite-sync ID");
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong(ID, id);
        return tag;
    }

    private static Request decodeRequest(NBTTagCompound tag) {
        if (NbtCompat.getTagId(tag, COMMAND) != 1) return null;
        Command command = Command.decode(tag.getByte(COMMAND));
        if (command == null) return null;
        int fields = tag.getTags().size();
        long id = tag.getLong(ID);
        if (command == Command.ACK) return fields == 2 ? Request.ack(id) : null;
        if (NbtCompat.getTagId(tag, PARTY) != 3) return null;
        int partyId = tag.getInteger(PARTY);
        if (command == Command.POST) {
            if (fields != 5 || NbtCompat.getTagId(tag, USERNAME) != 8 || NbtCompat.getTagId(tag, DURATION) != 4) {
                return null;
            }
            return Request.post(id, partyId, tag.getString(USERNAME), tag.getLong(DURATION));
        }
        return fields == 3 ? new Request(id, command, partyId, null, 0L) : null;
    }

    private static Reply decodeReply(NBTTagCompound tag) {
        if (NbtCompat.getTagId(tag, STATUS) != 1) return null;
        Status status = Status.decode(tag.getByte(STATUS));
        if (tag.getTags().size() == 2) {
            return validReply(status, null) ? new Reply(tag.getLong(ID), status, null) : null;
        }
        if (tag.getTags().size() != 3 || NbtCompat.getTagId(tag, UPDATE) != 10) return null;
        InviteSyncMessage update = InviteSyncCodec.decode(tag.getCompoundTag(UPDATE)).orElse(null);
        return update != null && validReply(status, update) ? new Reply(tag.getLong(ID), status, update) : null;
    }

    private static boolean validReply(Status status, InviteSyncMessage update) {
        if (status == null) return false;
        if (update == null) return status != Status.INBOX;
        return switch (update.kind()) {
            case INBOX -> status == Status.INBOX;
            case REVOKED -> status == Status.ACCEPTED || status == Status.DECLINED || status == Status.EXPIRED
                || status == Status.NO_PARTY;
        };
    }

    private static Packet encode(NBTTagCompound tag, NbtLimits limits) {
        return new WirePacket(BoundedNbtWireCodec.encode(tag, limits), null);
    }

    private static Optional<NBTTagCompound> read(PacketByteBuf buffer, NbtLimits limits) {
        var input = buffer == null ? null : buffer.getInputStream();
        if (input == null) return Optional.empty();
        try {
            return BoundedNbtWireCodec.decode(input.readNBytes((int) limits.maxSerializedBytes() + 1), limits)
                .filter(tag -> NbtCompat.getTagId(tag, ID) == 4 && tag.getLong(ID) > 0);
        } catch (IOException | RuntimeException malformed) {
            return Optional.empty();
        }
    }

    private record WirePacket(byte[] bytes, Consumer<EntityPlayer> dispatch) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (bytes != null) buffer.write(bytes, 0, bytes.length);
        }

        @Override
        public void apply(EntityPlayer player) {
            if (dispatch == null) return;
            try {
                dispatch.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting invite-sync handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
