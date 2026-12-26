package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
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
 * RIC transport wrapper for bidirectional {@code betterquesting:party_action} channel.
 *
 * <p>C2S frames carry a {@link PartyActionMessage} encoded with {@link PartyActionCodec}.
 * S2C frames carry a discriminated {@link ServerUpdate} envelope tagged with {@code "kind"}:
 * {@code "action"} ({@link PartyAction#DELETE} or {@link PartyAction#KICK} only) or
 * {@code "sync"} (a {@link PartySyncReply} encoded with {@link PartySyncPayloadCodec}).</p>
 */
public final class PartyActionTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "party_action", false);

    private static final String TAG_KIND = "kind";
    private static final String KIND_ACTION = "action";
    private static final String KIND_SYNC = "sync";
    private static final String TAG_RESULT = "result";

    private static final NbtLimits C2S_LIMITS = new NbtLimits(
        8, 128, 32, 64, 1024, 0, 512, PacketLimits.MAX_ENVELOPE_BYTES);
    private static final NbtLimits S2C_LIMITS = new NbtLimits(
        12, 8192, 256, 1024, 2048, 0, 1024, PacketLimits.MAX_ENVELOPE_BYTES);

    private static final Packet REJECTED = new PartyActionPacket(null, null);

    public sealed interface ServerUpdate permits ActionNotice, SyncPush {}

    public record ActionNotice(PartyActionMessage action) implements ServerUpdate {
        public ActionNotice {
            Objects.requireNonNull(action, "action");
            if (!isAllowedServerAction(action.action())) {
                throw new IllegalArgumentException("Disallowed server party action: " + action.action());
            }
        }
    }

    public record SyncPush(PartySyncReply reply) implements ServerUpdate {
        public SyncPush {
            Objects.requireNonNull(reply, "reply");
        }
    }

    private PartyActionTransportPackets() {
    }

    private static boolean isAllowedServerAction(PartyAction action) {
        return action == PartyAction.DELETE || action == PartyAction.KICK;
    }

    public static void registerServer(BiConsumer<EntityPlayer, PartyActionMessage> receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> read(buffer, C2S_LIMITS)
            .filter(tag -> !tag.hasKey(TAG_KIND) && !tag.hasKey(TAG_RESULT))
            .flatMap(PartyActionCodec::decode)
            .<Packet>map(message -> new PartyActionPacket(null, player -> receiver.accept(player, message)))
            .orElse(REJECTED));
    }

    public static void registerClient(BiConsumer<EntityPlayer, ServerUpdate> receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> read(buffer, S2C_LIMITS)
            .flatMap(PartyActionTransportPackets::decodeServerUpdate)
            .<Packet>map(update -> new PartyActionPacket(null, player -> receiver.accept(player, update)))
            .orElse(REJECTED));
    }

    public static Packet c2s(PartyActionMessage message) {
        NBTTagCompound tag = PartyActionCodec.encode(Objects.requireNonNull(message, "message"));
        return new PartyActionPacket(BoundedNbtWireCodec.encode(tag, C2S_LIMITS), null);
    }

    public static Packet s2cAction(PartyActionMessage message) {
        Objects.requireNonNull(message, "message");
        if (!isAllowedServerAction(message.action())) {
            throw new IllegalArgumentException("Server action notice must be DELETE or KICK: " + message.action());
        }
        NBTTagCompound tag = PartyActionCodec.encode(message);
        tag.setString(TAG_KIND, KIND_ACTION);
        return new PartyActionPacket(BoundedNbtWireCodec.encode(tag, S2C_LIMITS), null);
    }

    public static Packet s2cSync(PartySyncReply reply) {
        Objects.requireNonNull(reply, "reply");
        if (reply.status().wireId() < 0) {
            throw new IllegalArgumentException("Invalid party-sync push wire status: " + reply.status());
        }
        NBTTagCompound tag = PartySyncPayloadCodec.encode(reply.payload());
        tag.setString(TAG_KIND, KIND_SYNC);
        tag.setByte(TAG_RESULT, (byte) reply.status().wireId());
        return new PartyActionPacket(BoundedNbtWireCodec.encode(tag, S2C_LIMITS), null);
    }

    static Optional<PartyActionMessage> decodeC2S(byte[] bytes) {
        if (bytes == null) return Optional.empty();
        try {
            return BoundedNbtWireCodec.decode(bytes, C2S_LIMITS)
                .filter(tag -> !tag.hasKey(TAG_KIND) && !tag.hasKey(TAG_RESULT))
                .flatMap(PartyActionCodec::decode);
        } catch (RuntimeException | StackOverflowError malformed) {
            return Optional.empty();
        }
    }

    static Optional<ServerUpdate> decodeS2C(byte[] bytes) {
        if (bytes == null) return Optional.empty();
        try {
            return BoundedNbtWireCodec.decode(bytes, S2C_LIMITS)
                .flatMap(PartyActionTransportPackets::decodeServerUpdate);
        } catch (RuntimeException | StackOverflowError malformed) {
            return Optional.empty();
        }
    }

    private static Optional<ServerUpdate> decodeServerUpdate(NBTTagCompound tag) {
        if (NbtCompat.getTagId(tag, TAG_KIND) != 8) {
            return Optional.empty();
        }
        String kind = tag.getString(TAG_KIND);
        if (KIND_ACTION.equals(kind)) {
            if (tag.hasKey(TAG_RESULT) || tag.hasKey(PartySyncPayloadCodec.TAG_MERGE)) {
                return Optional.empty();
            }
            return PartyActionCodec.decode(tag)
                .filter(msg -> isAllowedServerAction(msg.action()))
                .map(ActionNotice::new);
        }
        if (KIND_SYNC.equals(kind)) {
            if (NbtCompat.getTagId(tag, TAG_RESULT) != 1) {
                return Optional.empty();
            }
            PartySyncReply.Status status = PartySyncReply.Status.fromWire(tag.getByte(TAG_RESULT));
            if (status == null) {
                return Optional.empty();
            }
            return PartySyncPayloadCodec.decode(tag)
                .filter(payload -> status.appliesSnapshot() || payload.entries().isEmpty())
                .map(payload -> new SyncPush(new PartySyncReply(status, payload)));
        }
        return Optional.empty();
    }

    private static Optional<NBTTagCompound> read(PacketByteBuf buffer, NbtLimits limits) {
        var input = buffer == null ? null : buffer.getInputStream();
        if (input == null) {
            return Optional.empty();
        }
        try {
            byte[] data = input.readNBytes((int) limits.maxSerializedBytes() + 1);
            if (data.length > limits.maxSerializedBytes()) {
                return Optional.empty();
            }
            return BoundedNbtWireCodec.decode(data, limits);
        } catch (IOException | RuntimeException | StackOverflowError malformed) {
            return Optional.empty();
        }
    }

    private record PartyActionPacket(byte[] frame, Consumer<EntityPlayer> handler) implements Packet {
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
                BetterQuestingMod.LOGGER.error("BetterQuesting party_action packet handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
