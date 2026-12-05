package com.github.postyizhan.betterquesting.network.operation;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/**
 * Direction-bound RustedIronCore transport for mutation frames.
 *
 * <p>Requests arrive on {@link #C2S_CHANNEL} or a registered C2S extension channel. Results leave on
 * {@link #S2C_CHANNEL}. Each reader decodes through the matching direction-bound codec method,
 * so an inbound frame carrying result bytes is refused before reaching the dispatcher.</p>
 *
 * <p>Channel names use the three-argument {@code ResourceLocation} constructor to skip resource
 * verification: they are logical identifiers, not loadable files, and the two-argument constructor
 * would enqueue them for verification and paint a persistent error on the integrated-server HUD.</p>
 *
 * <p>{@code RIC} does not isolate {@code Packet.apply} failures from the vanilla packet lifecycle, so
 * {@code apply} swallows {@code RuntimeException} and {@code Error} rather than letting them unwind
 * into packet handling.</p>
 */
public final class MutationTransportPackets {
    /** 19 characters including the domain, within the custom-payload channel-name bound. */
    public static final ResourceLocation C2S_CHANNEL = new ResourceLocation(
        BetterQuestingConstants.MOD_ID, "mc2s", false);
    public static final ResourceLocation S2C_CHANNEL = new ResourceLocation(
        BetterQuestingConstants.MOD_ID, "ms2c", false);

    private MutationTransportPackets() {
    }

    @FunctionalInterface
    public interface RequestReceiver {
        void receive(EntityPlayer player, MutationRequest request);
    }

    @FunctionalInterface
    public interface ResultReceiver {
        void receive(EntityPlayer player, MutationResult result);
    }

    /** Registers inert readers on both channels so unknown or malformed frames are refused safely. */
    public static void register() {
        registerServer((player, request) -> { });
        registerClient((player, result) -> { });
    }

    public static void registerServer(RequestReceiver receiver) {
        registerServer(C2S_CHANNEL, receiver);
    }

    public static void registerServer(ResourceLocation channel, RequestReceiver receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerServerPacketReader(channel, buffer -> readRequest(channel, buffer, receiver));
    }

    public static void registerClient(ResultReceiver receiver) {
        Objects.requireNonNull(receiver, "receiver");
        PacketReader.registerClientPacketReader(S2C_CHANNEL, buffer -> readResult(buffer, receiver));
    }

    public static Packet c2s(MutationRequest request) {
        return c2s(C2S_CHANNEL, request);
    }

    public static Packet c2s(ResourceLocation channel, MutationRequest request) {
        if (request == null) {
            return new RejectedPacket(channel);
        }
        try {
            byte[] encoded = MutationCodec.encodeRequest(request);
            if (encoded.length > PacketLimits.MAX_ENVELOPE_BYTES) {
                return new RejectedPacket(channel);
            }
            return new EncodedPacket(channel, encoded);
        } catch (RuntimeException invalid) {
            return new RejectedPacket(channel);
        }
    }

    public static Packet s2c(MutationResult result) {
        if (result == null) {
            return new RejectedPacket(S2C_CHANNEL);
        }
        try {
            byte[] encoded = MutationCodec.encodeResult(result);
            if (encoded.length > PacketLimits.MAX_ENVELOPE_BYTES) {
                return new RejectedPacket(S2C_CHANNEL);
            }
            return new EncodedPacket(S2C_CHANNEL, encoded);
        } catch (RuntimeException invalid) {
            return new RejectedPacket(S2C_CHANNEL);
        }
    }

    public static boolean isRejected(Packet packet) {
        return packet instanceof RejectedPacket;
    }

    public static Optional<MutationRequest> extractRequest(Packet packet) {
        if (!(packet instanceof EncodedPacket encoded) || encoded.channel != C2S_CHANNEL) {
            return Optional.empty();
        }
        return MutationCodec.decodeRequest(encoded.encoded);
    }

    public static Optional<MutationResult> extractResult(Packet packet) {
        if (!(packet instanceof EncodedPacket encoded) || encoded.channel != S2C_CHANNEL) {
            return Optional.empty();
        }
        return MutationCodec.decodeResult(encoded.encoded);
    }

    private static Packet readRequest(ResourceLocation channel, PacketByteBuf buffer, RequestReceiver receiver) {
        byte[] encoded = readBytes(buffer, MutationCodec.MAX_ENCODED_REQUEST_BYTES);
        if (encoded == null) {
            return new RejectedPacket(channel);
        }
        Optional<MutationRequest> decoded = MutationCodec.decodeRequest(encoded);
        return decoded.<Packet>map(request -> new InboundRequestPacket(channel, request, receiver))
            .orElseGet(() -> new RejectedPacket(channel));
    }

    private static Packet readResult(PacketByteBuf buffer, ResultReceiver receiver) {
        byte[] encoded = readBytes(buffer, MutationCodec.MAX_ENCODED_RESULT_BYTES);
        if (encoded == null) {
            return new RejectedPacket(S2C_CHANNEL);
        }
        Optional<MutationResult> decoded = MutationCodec.decodeResult(encoded);
        return decoded.<Packet>map(result -> new InboundResultPacket(result, receiver))
            .orElseGet(() -> new RejectedPacket(S2C_CHANNEL));
    }

    /**
     * Reads at most one byte past the bound so an over-long frame is detected rather than truncated
     * into something that happens to decode.
     */
    private static byte[] readBytes(PacketByteBuf buffer, int maxEncodedBytes) {
        try {
            DataInputStream input = buffer == null ? null : buffer.getInputStream();
            if (input == null) {
                return null;
            }
            return input.readNBytes(maxEncodedBytes + 1);
        } catch (IOException | RuntimeException malformedInput) {
            return null;
        }
    }

    /**
     * Reports a receiver failure instead of dropping it silently.
     *
     * <p>Swallowing the throwable is mandatory — RIC calls {@code Packet.apply} straight out of
     * {@code NetServerHandler.handleCustomPayload} and does not isolate it, so letting it unwind
     * would reach vanilla packet handling. But swallowing it <em>silently</em> would make any future
     * receiver bug vanish, so it is logged here. A receiver is only reached by a frame that already
     * passed the codec, so a malicious client cannot drive this path; this is not a log-flood
     * primitive (rate-limited rejection logging remains plan.md stage 4 item 9).</p>
     */
    private static void logReceiverFailure(String frameKind, Throwable failure) {
        BetterQuestingMod.LOGGER.warn(
            "BetterQuesting mutation {} receiver failed; the failure was contained so it could not "
                + "unwind into vanilla packet handling", frameKind, failure);
    }

    private static final class EncodedPacket implements Packet {
        private final ResourceLocation channel;
        private final byte[] encoded;

        private EncodedPacket(ResourceLocation channel, byte[] encoded) {
            this.channel = channel;
            this.encoded = encoded.clone();
        }

        @Override
        public void write(PacketByteBuf buffer) {
            if (buffer != null) {
                buffer.write(encoded, 0, encoded.length);
            }
        }

        @Override
        public void apply(EntityPlayer player) {
        }

        @Override
        public ResourceLocation getChannel() {
            return channel;
        }
    }

    private static final class InboundRequestPacket implements Packet {
        private final ResourceLocation channel;
        private final MutationRequest request;
        private final RequestReceiver receiver;

        private InboundRequestPacket(ResourceLocation channel, MutationRequest request, RequestReceiver receiver) {
            this.channel = channel;
            this.request = request;
            this.receiver = receiver;
        }

        @Override
        public void write(PacketByteBuf buffer) {
        }

        @Override
        public void apply(EntityPlayer player) {
            try {
                receiver.receive(player, request);
            } catch (RuntimeException | Error failure) {
                logReceiverFailure("request", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return channel;
        }
    }

    private static final class InboundResultPacket implements Packet {
        private final MutationResult result;
        private final ResultReceiver receiver;

        private InboundResultPacket(MutationResult result, ResultReceiver receiver) {
            this.result = result;
            this.receiver = receiver;
        }

        @Override
        public void write(PacketByteBuf buffer) {
        }

        @Override
        public void apply(EntityPlayer player) {
            try {
                receiver.receive(player, result);
            } catch (RuntimeException | Error failure) {
                logReceiverFailure("result", failure);
            }
        }

        @Override
        public ResourceLocation getChannel() {
            return S2C_CHANNEL;
        }
    }

    private static final class RejectedPacket implements Packet {
        private final ResourceLocation channel;

        private RejectedPacket(ResourceLocation channel) {
            this.channel = channel;
        }

        @Override
        public void write(PacketByteBuf buffer) {
        }

        @Override
        public void apply(EntityPlayer player) {
        }

        @Override
        public ResourceLocation getChannel() {
            return channel;
        }
    }
}
