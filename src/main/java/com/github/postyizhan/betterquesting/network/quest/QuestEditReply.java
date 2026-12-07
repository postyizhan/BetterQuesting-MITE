package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmenter;
import com.github.postyizhan.betterquesting.network.fragment.FragmentAssemblyLimits;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragmentCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.sync.LoginSyncProtocol;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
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
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.ResourceLocation;

/** Correlated S2C replies for the quest edit GUI on the existing quest edit channel. */
public record QuestEditReply(UUID connectionToken, String operationId, Result result) {
    private static final int MAGIC = 0x42514502; // BQE, version 2. Distinct from C2S mutation frames.
    private static final int MAX_TEXT_BYTES = 0xffff; // The modified UTF limit used by saved NBT strings.
    private static final int MAX_REPLY_BYTES = LoginSyncProtocol.MAX_TRANSFER_BYTES;
    private static final int MAX_FRAGMENT_BYTES = PacketLimits.MAX_ENVELOPE_BYTES - QuestingFragmentCodec.HEADER_BYTES;
    private static final FragmentAssemblyLimits LIMITS = new FragmentAssemblyLimits(
        MAX_FRAGMENT_BYTES, MAX_REPLY_BYTES, (MAX_REPLY_BYTES + MAX_FRAGMENT_BYTES - 1) / MAX_FRAGMENT_BYTES,
        2, 2L * MAX_REPLY_BYTES + 1024, 64, Duration.ofSeconds(10).toNanos());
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
        ALLOWED, DENIED, READY, SAVED, STALE, FAILED, REFRESH_FAILED, TREE_READY, TREE_SAVED, TREE_REJECTED,
        LINE_READY, LINE_SAVED, LINE_REJECTED
    }

    /** The entry tables and text are captured at the same database revision. */
    public record Snapshot(long revision, String title, String description, NBTTagCompound tables) {
        public Snapshot {
            if (revision < 0) throw new IllegalArgumentException("Negative quest edit revision");
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(description, "description");
            Objects.requireNonNull(tables, "tables");
            if (NbtCompat.getTagId(tables, "tasks") != 9 || NbtCompat.getTagId(tables, "rewards") != 9) {
                throw new IllegalArgumentException("Quest edit snapshot requires both entry tables");
            }
            tables = NbtCompat.copyWithNormalizedLists(tables);
        }

        public Snapshot(long revision, String title, String description) {
            this(revision, title, description, entryTables(new NBTTagList(), new NBTTagList()));
        }

        public static Snapshot capture(long revision, String title, String description, IQuest quest) {
            return new Snapshot(revision, title, description,
                entryTables(quest.getTasks().writeToNBT(new NBTTagList(), null),
                    quest.getRewards().writeToNBT(new NBTTagList(), null)));
        }

        private static NBTTagCompound entryTables(NBTTagList tasks, NBTTagList rewards) {
            NBTTagCompound tables = new NBTTagCompound();
            tables.setTag("tasks", tasks);
            tables.setTag("rewards", rewards);
            return tables;
        }

        @Override
        public NBTTagCompound tables() {
            return (NBTTagCompound) tables.copy();
        }
    }

    public record Result(Status status, Snapshot snapshot, QuestTreeSnapshot tree, long revision, Reason reason,
                         QuestLineCatalog lines, UUID createdLine) {
        public Result {
            Objects.requireNonNull(status, "status");
            if ((status == Status.READY || status == Status.SAVED) != (snapshot != null)) {
                throw new IllegalArgumentException("Quest edit reply has an unexpected snapshot");
            }
            if ((status == Status.TREE_READY) != (tree != null)
                || (status == Status.TREE_SAVED || status == Status.LINE_SAVED) != (revision >= 0)
                || (status == Status.TREE_REJECTED || status == Status.LINE_REJECTED) != (reason != null)
                || (status == Status.LINE_READY) != (lines != null)
                || (status != Status.LINE_SAVED && createdLine != null)) {
                throw new IllegalArgumentException("Quest edit reply has unexpected data");
            }
        }

        public Result(Status status, Snapshot snapshot, QuestTreeSnapshot tree, long revision, Reason reason) {
            this(status, snapshot, tree, revision, reason, null, null);
        }

        public Result(Status status, Snapshot snapshot) {
            this(status, snapshot, null, -1, null);
        }

        public Result(Status status) {
            this(status, null);
        }

        public static Result treeReady(QuestTreeSnapshot tree) {
            return new Result(Status.TREE_READY, null, tree, -1, null);
        }

        public static Result treeSaved(long revision) {
            return new Result(Status.TREE_SAVED, null, null, revision, null);
        }

        public static Result treeRejected(Reason reason) {
            return new Result(Status.TREE_REJECTED, null, null, -1, reason);
        }

        public static Result lineReady(QuestLineCatalog lines) {
            return new Result(Status.LINE_READY, null, null, -1, null, lines, null);
        }

        public static Result lineSaved(long revision, UUID createdLine) {
            return new Result(Status.LINE_SAVED, null, null, revision, null, null, createdLine);
        }

        public static Result lineRejected(Reason reason) {
            return new Result(Status.LINE_REJECTED, null, null, -1, reason);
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
        return packets(true);
    }

    public List<Packet> packets(boolean includeChapterIcons) {
        byte[] bytes = encode(result, includeChapterIcons);
        if (bytes == null) {
            // Preserve the commit outcome if a legacy value exceeds even the NBT string limit.
            Status fallback = result.status() == Status.SAVED ? Status.REFRESH_FAILED : Status.FAILED;
            bytes = encode(new Result(fallback), includeChapterIcons);
        }
        return FRAGMENTER.split(TRANSFERS.getAndIncrement(), bytes).stream()
            .<Packet>map(fragment -> new ReplyPacket(FRAGMENTS.encode(fragment), null)).toList();
    }

    private byte[] encode(Result value, boolean includeChapterIcons) {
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
                byte[] tables = BoundedNbtWireCodec.encode(snapshot.tables, QuestSyncTransportPackets.PAYLOAD_LIMITS);
                out.writeInt(tables.length);
                out.write(tables);
            }
            switch (value.status()) {
                case TREE_READY -> value.tree().write(out, MAX_REPLY_BYTES);
                case TREE_SAVED -> out.writeLong(value.revision());
                case TREE_REJECTED, LINE_REJECTED -> out.writeUTF(value.reason().name());
                case LINE_READY -> value.lines().write(out, includeChapterIcons);
                case LINE_SAVED -> {
                    out.writeLong(value.revision());
                    UUID created = value.createdLine();
                    out.writeBoolean(created != null);
                    if (created != null) {
                        out.writeLong(created.getMostSignificantBits());
                        out.writeLong(created.getLeastSignificantBits());
                    }
                }
                default -> { }
            }
        } catch (IOException | IllegalArgumentException oversizedSnapshot) {
            return null;
        }
        return bytes.size() <= MAX_REPLY_BYTES ? bytes.toByteArray() : null;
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
            Result result = switch (status) {
                case READY, SAVED -> new Result(status, readSnapshot(input));
                case TREE_READY -> Result.treeReady(QuestTreeSnapshot.read(input));
                case TREE_SAVED -> Result.treeSaved(input.readLong());
                case TREE_REJECTED -> Result.treeRejected(Reason.valueOf(input.readUTF()));
                case LINE_READY -> Result.lineReady(QuestLineCatalog.read(input));
                case LINE_SAVED -> Result.lineSaved(input.readLong(),
                    input.readBoolean() ? new UUID(input.readLong(), input.readLong()) : null);
                case LINE_REJECTED -> Result.lineRejected(Reason.valueOf(input.readUTF()));
                default -> new Result(status);
            };
            return input.read() == -1 ? Optional.of(new QuestEditReply(token, operation, result))
                : Optional.empty();
        } catch (IOException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private static Snapshot readSnapshot(DataInputStream input) throws IOException {
        long revision = input.readLong();
        String title = input.readUTF();
        String description = input.readUTF();
        int length = input.readInt();
        if (length <= 0 || length > input.available()) throw new IOException("Invalid quest edit table length");
        NBTTagCompound tables = BoundedNbtWireCodec.decode(input.readNBytes(length), QuestSyncTransportPackets.PAYLOAD_LIMITS)
            .orElseThrow(() -> new IOException("Invalid quest edit table snapshot"));
        return new Snapshot(revision, title, description, tables);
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
