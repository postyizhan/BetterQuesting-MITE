package com.github.postyizhan.betterquesting.network.editor;

import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmenter;
import com.github.postyizhan.betterquesting.network.fragment.FragmentAssemblyLimits;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragmentCodec;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.NBTTagCompound;

/**
 * Shared bounded fragmentation helper for editor channels so large quest/chapter edits
 * stay safely within the 32766-byte custom payload limit.
 */
public final class EditorPayloadTransport {
    public static final FragmentAssemblyLimits FRAGMENT_LIMITS = new FragmentAssemblyLimits(
        16_384,
        2 * 1024 * 1024,
        256,
        4,
        4L * 1024 * 1024,
        64,
        30_000_000_000L);

    public static final NbtLimits NBT_LIMITS = new NbtLimits(
        64,
        65_536,
        4_096,
        16_384,
        32_767,
        256,
        16_384,
        2 * 1024 * 1024);

    public static final NbtLimits SINGLE_PACKET_NBT_LIMITS = new NbtLimits(
        32,
        4_096,
        256,
        2_048,
        16_384,
        64,
        2_048,
        PacketLimits.MAX_ENVELOPE_BYTES);

    private static final BoundedFragmenter FRAGMENTER = new BoundedFragmenter(FRAGMENT_LIMITS);
    private static final QuestingFragmentCodec FRAGMENT_CODEC = new QuestingFragmentCodec(FRAGMENT_LIMITS);
    private static final AtomicLong NEXT_TRANSFER_ID = new AtomicLong(1L);

    private EditorPayloadTransport() {
    }

    public static long nextTransferId() {
        return NEXT_TRANSFER_ID.getAndIncrement();
    }

    public static BoundedFragmentAssembler newAssembler() {
        return new BoundedFragmentAssembler(FRAGMENT_LIMITS);
    }

    public static List<byte[]> encodeFragments(NBTTagCompound root) {
        return encodeFragments(nextTransferId(), root);
    }

    public static List<byte[]> encodeFragments(long transferId, NBTTagCompound root) {
        Objects.requireNonNull(root, "root");
        byte[] payload = BoundedNbtWireCodec.encode(root, NBT_LIMITS);
        List<QuestingFragment> fragments = FRAGMENTER.split(transferId, payload);
        List<byte[]> frames = new ArrayList<>(fragments.size());
        for (QuestingFragment fragment : fragments) {
            byte[] encoded = FRAGMENT_CODEC.encode(fragment);
            if (encoded.length > PacketLimits.MAX_ENVELOPE_BYTES) {
                throw new IllegalArgumentException("Encoded editor fragment exceeds 32766 bytes");
            }
            frames.add(encoded);
        }
        return frames;
    }

    public static Optional<QuestingFragment> readFragment(PacketByteBuf buffer) {
        var input = buffer == null ? null : buffer.getInputStream();
        if (input == null) {
            return Optional.empty();
        }
        try {
            int maxBytes = Math.min(FRAGMENT_CODEC.maxEncodedBytes(), PacketLimits.MAX_ENVELOPE_BYTES);
            byte[] data = input.readNBytes(maxBytes + 1);
            if (data.length == 0 || data.length > maxBytes) {
                return Optional.empty();
            }
            return FRAGMENT_CODEC.decode(data);
        } catch (IOException | RuntimeException | StackOverflowError malformed) {
            return Optional.empty();
        }
    }

    public static Optional<QuestingFragment> decodeFragment(byte[] data) {
        if (data == null || data.length == 0 || data.length > PacketLimits.MAX_ENVELOPE_BYTES) {
            return Optional.empty();
        }
        return FRAGMENT_CODEC.decode(data);
    }

    public static Optional<NBTTagCompound> acceptAndDecode(
        BoundedFragmentAssembler assembler,
        QuestingFragment fragment,
        long nowNanos
    ) {
        if (assembler == null || fragment == null) {
            return Optional.empty();
        }
        try {
            var result = assembler.accept(fragment, nowNanos);
            if (!result.isCompleted()) {
                return Optional.empty();
            }
            byte[] payload = result.payload().orElse(null);
            if (payload == null) {
                return Optional.empty();
            }
            return BoundedNbtWireCodec.decode(payload, NBT_LIMITS);
        } catch (IllegalStateException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    public static Optional<NBTTagCompound> readSinglePacketNbt(PacketByteBuf buffer, NbtLimits limits) {
        var input = buffer == null ? null : buffer.getInputStream();
        if (input == null) {
            return Optional.empty();
        }
        try {
            int maxBytes = (int) Math.min(limits.maxSerializedBytes(), PacketLimits.MAX_ENVELOPE_BYTES);
            byte[] data = input.readNBytes(maxBytes + 1);
            if (data.length == 0 || data.length > maxBytes) {
                return Optional.empty();
            }
            return BoundedNbtWireCodec.decode(data, limits);
        } catch (IOException | RuntimeException | StackOverflowError malformed) {
            return Optional.empty();
        }
    }
}
