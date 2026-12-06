package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmenter;
import com.github.postyizhan.betterquesting.network.fragment.FragmentAssemblyLimits;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragmentCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/** Correlated S2C replies for the quest edit GUI on the existing quest edit channel. */
public record QuestEditReply(UUID connectionToken, String operationId, Result result) {
    private static final int MAGIC = 0x42514501; // BQE, version 1. Distinct from C2S mutation frames.
    private static final int MAX_TEXT_BYTES = 0xffff; // The modified UTF limit used by saved NBT strings.
    private static final int MAX_REPLY_BYTES = 2 * MAX_TEXT_BYTES + 128;
    private static final int MAX_FRAGMENT_BYTES = PacketLimits.MAX_ENVELOPE_BYTES - QuestingFragmentCodec.HEADER_BYTES;
    private static final FragmentAssemblyLimits LIMITS = new FragmentAssemblyLimits(
        MAX_FRAGMENT_BYTES, MAX_REPLY_BYTES, (MAX_REPLY_BYTES + MAX_FRAGMENT_BYTES - 1) / MAX_FRAGMENT_BYTES,
        2, 4L * MAX_REPLY_BYTES + 1024, 64, Duration.ofSeconds(10).toNanos());
    private static final QuestingFragmentCodec FRAGMENTS = new QuestingFragmentCodec(LIMITS);
    private static final BoundedFragmenter FRAGMENTER = new BoundedFragmenter(LIMITS);
    private static final AtomicLong TRANSFERS = new AtomicLong(1L);
    private static final ReplyPacket REJECTED = new ReplyPacket(new byte[0], null);

    public QuestEditReply {
        Objects.requireNonNull(connectionToken, "connectionToken");
        Objects.requireNonNull(result, "result");
        if (!MutationProtocol.isValidOperationId(operationId)) throw new IllegalArgumentException("Invalid operation ID");
    }

    /** Ordinals are part of the reply format. */
    public enum Status {
        ALLOWED, DENIED, READY, SAVED, STALE, FAILED, REFRESH_FAILED
    }

    /** The raw strings and the database revision are captured together on the server tick thread. */
    public record Snapshot(long revision, String title, String description) {
        public Snapshot {
            if (revision < 0) throw new IllegalArgumentException("Negative quest edit revision");
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(description, "description");
        }
    }

    public record Result(Status status, Snapshot snapshot) {
        public Result {
            Objects.requireNonNull(status, "status");
            if ((status == Status.READY || status == Status.SAVED) != (snapshot != null)) {
                throw new IllegalArgumentException("Quest edit reply has an unexpected snapshot");
            }
        }

        public Result(Status status) {
            this(status, null);
        }
    }

    public static BoundedFragmentAssembler newAssembler() {
        return new BoundedFragmentAssembler(LIMITS);
    }

    public static void registerClient(BiConsumer<EntityPlayer, QuestingFragment> receive) {
        PacketReader.registerClientPacketReader(QuestEditRequest.CHANNEL, buffer -> {
            DataInputStream input = buffer == null ? null : buffer.getInputStream();
            if (input == null) return REJECTED;
            try {
                byte[] bytes = input.readNBytes(FRAGMENTS.maxEncodedBytes() + 1);
                return FRAGMENTS.decode(bytes).map(fragment -> new ReplyPacket(bytes, player -> receive.accept(player, fragment)))
                    .orElse(REJECTED);
            } catch (IOException invalid) {
                return REJECTED;
            }
        });
    }

    public List<Packet> packets() {
        byte[] bytes = encode(result);
        if (bytes == null) {
            // Preserve the commit outcome if a legacy value exceeds even the NBT string limit.
            Status fallback = result.status() == Status.SAVED ? Status.REFRESH_FAILED : Status.FAILED;
            bytes = encode(new Result(fallback));
        }
        return FRAGMENTER.split(TRANSFERS.getAndIncrement(), bytes).stream()
            .<Packet>map(fragment -> new ReplyPacket(FRAGMENTS.encode(fragment), null)).toList();
    }

    private byte[] encode(Result value) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC);
            out.writeLong(connectionToken.getMostSignificantBits());
            out.writeLong(connectionToken.getLeastSignificantBits());
            out.writeUTF(operationId);
            out.writeByte(value.status().ordinal());
            Snapshot snapshot = value.snapshot();
            if (snapshot != null) {
                if (snapshot.title().length() > MAX_TEXT_BYTES || snapshot.description().length() > MAX_TEXT_BYTES) return null;
                out.writeLong(snapshot.revision());
                out.writeUTF(snapshot.title());
                out.writeUTF(snapshot.description());
            }
        } catch (IOException oversizedText) {
            return null;
        }
        return bytes.toByteArray();
    }

    public static Optional<QuestEditReply> decode(byte[] bytes) {
        if (bytes == null || bytes.length > MAX_REPLY_BYTES) return Optional.empty();
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (input.readInt() != MAGIC) return Optional.empty();
            UUID token = new UUID(input.readLong(), input.readLong());
            String operation = input.readUTF();
            int code = input.readUnsignedByte();
            Status[] statuses = Status.values();
            if (code >= statuses.length) return Optional.empty();
            Status status = statuses[code];
            Snapshot snapshot = status == Status.READY || status == Status.SAVED
                ? new Snapshot(input.readLong(), input.readUTF(), input.readUTF()) : null;
            return input.read() == -1 ? Optional.of(new QuestEditReply(token, operation, new Result(status, snapshot)))
                : Optional.empty();
        } catch (IOException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private record ReplyPacket(byte[] bytes, Consumer<EntityPlayer> receiver) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (bytes.length > 0) buffer.write(bytes, 0, bytes.length);
        }

        @Override
        public void apply(EntityPlayer player) {
            if (receiver == null) return;
            try {
                receiver.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.warn("Could not apply a quest edit GUI reply", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return QuestEditRequest.CHANNEL;
        }
    }
}
