package com.github.postyizhan.betterquesting.network.loot;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmenter;
import com.github.postyizhan.betterquesting.network.fragment.FragmentAssemblyLimits;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragmentCodec;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/** Versioned C2S requests and S2C group summaries and refusals on the same RIC channel. */
public final class LootSyncTransportPackets {
    public static final ResourceLocation CHANNEL =
        new ResourceLocation(BetterQuestingConstants.MOD_ID, "loot_sync", false);
    private static final byte VERSION = 1;
    private static final byte READ_CODE = 1;
    private static final byte EDIT_CODE = 2;
    private static final byte IMPORT_CODE = 3;
    private static final byte CONTINUE_CODE = 4;
    private static final byte AVAILABLE_CODE = 5;
    private static final byte UNAVAILABLE_CODE = 6;
    private static final byte READ_ONLY_CODE = 7;
    private static final int HEADER_BYTES = 2 + 2 * Long.BYTES;
    private static final int CONTINUE_BYTES = HEADER_BYTES + Long.BYTES + Integer.BYTES;
    private static final int MAX_FRAGMENT_BYTES =
        PacketLimits.MAX_ENVELOPE_BYTES - HEADER_BYTES - QuestingFragmentCodec.HEADER_BYTES;
    private static final int MAX_FRAGMENTS =
        (LootSyncCodec.MAX_SNAPSHOT_BYTES + MAX_FRAGMENT_BYTES - 1) / MAX_FRAGMENT_BYTES;
    public static final FragmentAssemblyLimits FRAGMENT_LIMITS = new FragmentAssemblyLimits(
        MAX_FRAGMENT_BYTES, LootSyncCodec.MAX_SNAPSHOT_BYTES, MAX_FRAGMENTS,
        1, 34L * 1024 * 1024, 1, 30_000_000_000L);

    private static final BoundedFragmenter FRAGMENTER = new BoundedFragmenter(FRAGMENT_LIMITS);
    private static final QuestingFragmentCodec FRAGMENTS = new QuestingFragmentCodec(FRAGMENT_LIMITS);
    private static final AtomicLong NEXT_TRANSFER_ID = new AtomicLong(1L);
    private static final LootPacket REJECTED = new LootPacket(new byte[0], null);

    public enum Action {
        READ(READ_CODE), EDIT(EDIT_CODE), IMPORT(IMPORT_CODE), CONTINUE(CONTINUE_CODE);

        private final byte code;

        Action(byte code) {
            this.code = code;
        }
    }

    public enum Status {
        AVAILABLE(AVAILABLE_CODE), UNAVAILABLE(UNAVAILABLE_CODE), READ_ONLY(READ_ONLY_CODE);

        private final byte code;

        Status(byte code) {
            this.code = code;
        }
    }

    public record Request(UUID token, Action action, long transferId, int fragmentIndex) {}

    public record Reply(UUID token, Status status, QuestingFragment fragment) {}

    /** Cached projection of the world-bound registry, with one independently sendable packet per part. */
    public static final class Catalog {
        private final long transferId = NEXT_TRANSFER_ID.getAndIncrement();
        private final List<QuestingFragment> fragments;

        private Catalog(LootRegistry registry) {
            fragments = FRAGMENTER.split(transferId, LootSyncCodec.encode(registry));
        }

        public Packet first(UUID token) {
            return part(token, 0);
        }

        public Packet next(Request request) {
            int index = request.fragmentIndex();
            if (request.transferId() != transferId || index < 1 || index >= fragments.size()) {
                return null;
            }
            return part(request.token(), index);
        }

        private Packet part(UUID token, int index) {
            byte[] fragment = FRAGMENTS.encode(fragments.get(index));
            return outbound(header(HEADER_BYTES + fragment.length, Status.AVAILABLE.code, token).put(fragment));
        }
    }

    private LootSyncTransportPackets() {}

    public static Catalog capture(LootRegistry registry) {
        return new Catalog(registry);
    }

    public static Packet request(UUID token, Action action) {
        if (action == Action.CONTINUE) throw new IllegalArgumentException("Continuation needs a fragment ID and index");
        return outbound(header(HEADER_BYTES, action.code, token));
    }

    public static Packet next(UUID token, long transferId, int fragmentIndex) {
        return outbound(header(CONTINUE_BYTES, Action.CONTINUE.code, token)
            .putLong(transferId).putInt(fragmentIndex));
    }

    public static Packet result(UUID token, Status status) {
        if (status == Status.AVAILABLE) throw new IllegalArgumentException("Available reply needs a snapshot");
        return outbound(header(HEADER_BYTES, status.code, token));
    }

    public static void registerServer(BiConsumer<EntityPlayer, Request> receive) {
        PacketReader.registerServerPacketReader(CHANNEL, buffer -> {
            // An edit or import needs only its authenticated header. Its body is never decoded.
            byte[] prefix = read(buffer, CONTINUE_BYTES + 1);
            Request request = decodeRequest(prefix);
            return request == null ? REJECTED : new LootPacket(prefix, player -> receive.accept(player, request));
        });
    }

    public static void registerClient(BiConsumer<EntityPlayer, Reply> receive) {
        PacketReader.registerClientPacketReader(CHANNEL, buffer -> {
            byte[] wire = read(buffer, PacketLimits.MAX_ENVELOPE_BYTES + 1);
            Reply reply = decodeReply(wire);
            return reply == null ? REJECTED : new LootPacket(wire, player -> receive.accept(player, reply));
        });
    }

    private static Request decodeRequest(byte[] wire) {
        if (!hasHeader(wire)) return null;
        ByteBuffer input = ByteBuffer.wrap(wire, 2, wire.length - 2);
        UUID token = readToken(input);
        return switch (wire[1]) {
            case READ_CODE -> input.hasRemaining() ? null : new Request(token, Action.READ, 0L, 0);
            case EDIT_CODE -> new Request(token, Action.EDIT, 0L, 0);
            case IMPORT_CODE -> new Request(token, Action.IMPORT, 0L, 0);
            case CONTINUE_CODE -> input.remaining() == Long.BYTES + Integer.BYTES
                ? new Request(token, Action.CONTINUE, input.getLong(), input.getInt()) : null;
            default -> null;
        };
    }

    private static Reply decodeReply(byte[] wire) {
        if (!hasHeader(wire) || wire.length > PacketLimits.MAX_ENVELOPE_BYTES) return null;
        ByteBuffer input = ByteBuffer.wrap(wire, 2, wire.length - 2);
        UUID token = readToken(input);
        return switch (wire[1]) {
            case AVAILABLE_CODE -> {
                byte[] encoded = new byte[input.remaining()];
                input.get(encoded);
                yield FRAGMENTS.decode(encoded).map(part -> new Reply(token, Status.AVAILABLE, part)).orElse(null);
            }
            case UNAVAILABLE_CODE -> input.hasRemaining() ? null : new Reply(token, Status.UNAVAILABLE, null);
            case READ_ONLY_CODE -> input.hasRemaining() ? null : new Reply(token, Status.READ_ONLY, null);
            default -> null;
        };
    }

    private static boolean hasHeader(byte[] wire) {
        return wire != null && wire.length >= HEADER_BYTES && wire[0] == VERSION;
    }

    private static UUID readToken(ByteBuffer input) {
        return new UUID(input.getLong(), input.getLong());
    }

    private static ByteBuffer header(int bytes, byte code, UUID token) {
        return ByteBuffer.allocate(bytes).put(VERSION).put(code)
            .putLong(token.getMostSignificantBits()).putLong(token.getLeastSignificantBits());
    }

    private static Packet outbound(ByteBuffer frame) {
        return new LootPacket(frame.array(), null);
    }

    private static byte[] read(PacketByteBuf buffer, int limit) {
        try {
            DataInputStream input = buffer == null ? null : buffer.getInputStream();
            return input == null ? null : input.readNBytes(limit);
        } catch (IOException | RuntimeException invalid) {
            return null;
        }
    }

    private record LootPacket(byte[] wire, Consumer<EntityPlayer> receive) implements Packet {
        @Override
        public void write(PacketByteBuf buffer) {
            if (wire.length > 0) buffer.write(wire, 0, wire.length);
        }

        @Override
        public void apply(EntityPlayer player) {
            if (receive == null) return;
            try {
                receive.accept(player);
            } catch (RuntimeException | Error failure) {
                BetterQuestingMod.LOGGER.error("BetterQuesting loot_sync handler failed", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return CHANNEL;
        }
    }
}
