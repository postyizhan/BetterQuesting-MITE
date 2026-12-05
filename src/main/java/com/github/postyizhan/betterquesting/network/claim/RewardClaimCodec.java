package com.github.postyizhan.betterquesting.network.claim;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;

/**
 * Strict bounded codec for reward claim frames.
 *
 * <p>Frames have a fixed length: a 7-byte header (magic 4 + version 1 + type 1 + direction 1)
 * followed by a 16-byte UUID and a 4-byte {@code choiceIndex} for requests or a 1-byte status for
 * results. The read-only check types carry a 4-byte request ID and, for replies, a 1-byte
 * state. Each decoder accepts only the exact length for its type.</p>
 *
 * <p>Direction is bound at the <em>method</em> level: {@link #decodeRequest} accepts only
 * client-to-server request frames and {@link #decodeResult} only server-to-client result frames. The
 * type and direction bytes are both checked against the method, so flipping either one alone fails.</p>
 *
 * <p>This codec only converts between bytes and value objects. It does not check that the quest
 * exists, that the player may claim from it, or that {@code choiceIndex} is in range; those are the
 * server's job.</p>
 *
 * <p>Malformed input returns {@link Optional#empty()} rather than throwing. Encoding invalid values
 * throws, because that is a bug in the caller.</p>
 */
public final class RewardClaimCodec {
    private static final int MAGIC = 0x42514331;
    private static final int WIRE_VERSION = 1;

    private static final int TYPE_REQUEST = 0;
    private static final int TYPE_RESULT = 1;
    private static final int TYPE_CHECK = 2;
    private static final int TYPE_CHECK_RESULT = 3;
    private static final int DIRECTION_CLIENT_TO_SERVER = 0;
    private static final int DIRECTION_SERVER_TO_CLIENT = 1;

    private static final int HEADER_BYTES = 7;
    private static final int UUID_BYTES = 16;
    private static final int CHOICE_INDEX_BYTES = 4;
    private static final int STATUS_BYTES = 1;

    public static final int MAX_ENCODED_REQUEST_BYTES = HEADER_BYTES + UUID_BYTES + CHOICE_INDEX_BYTES;
    public static final int MAX_ENCODED_RESULT_BYTES = HEADER_BYTES + UUID_BYTES + STATUS_BYTES;
    static final int CHECK_BYTES = HEADER_BYTES + UUID_BYTES + Integer.BYTES;
    static final int CHECK_RESULT_BYTES = CHECK_BYTES + STATUS_BYTES;

    private RewardClaimCodec() {
    }

    public static byte[] encodeRequest(RewardClaimRequest request) {
        if (request == null) {
            throw new NullPointerException("request");
        }
        ByteBuffer encoded = ByteBuffer.allocate(MAX_ENCODED_REQUEST_BYTES);
        putHeader(encoded, TYPE_REQUEST, DIRECTION_CLIENT_TO_SERVER);
        putQuestId(encoded, request.questId());
        encoded.putInt(request.choiceIndex());
        return encoded.array();
    }

    public static byte[] encodeResult(RewardClaimResult result) {
        if (result == null) {
            throw new NullPointerException("result");
        }
        ByteBuffer encoded = ByteBuffer.allocate(MAX_ENCODED_RESULT_BYTES);
        putHeader(encoded, TYPE_RESULT, DIRECTION_SERVER_TO_CLIENT);
        putQuestId(encoded, result.questId());
        encoded.put((byte) result.status().wireCode());
        return encoded.array();
    }

    public static Optional<RewardClaimRequest> decodeRequest(byte[] encoded) {
        if (encoded == null || encoded.length != MAX_ENCODED_REQUEST_BYTES) {
            return Optional.empty();
        }
        try {
            ByteBuffer input = ByteBuffer.wrap(encoded).asReadOnlyBuffer();
            if (!readHeader(input, TYPE_REQUEST, DIRECTION_CLIENT_TO_SERVER)) {
                return Optional.empty();
            }
            UUID questId = readQuestId(input);
            int choiceIndex = input.getInt();
            if (choiceIndex < RewardClaimRequest.NO_CHOICE) {
                return Optional.empty();
            }
            return Optional.of(new RewardClaimRequest(questId, choiceIndex));
        } catch (BufferUnderflowException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    public static Optional<RewardClaimResult> decodeResult(byte[] encoded) {
        if (encoded == null || encoded.length != MAX_ENCODED_RESULT_BYTES) {
            return Optional.empty();
        }
        try {
            ByteBuffer input = ByteBuffer.wrap(encoded).asReadOnlyBuffer();
            if (!readHeader(input, TYPE_RESULT, DIRECTION_SERVER_TO_CLIENT)) {
                return Optional.empty();
            }
            UUID questId = readQuestId(input);
            Optional<RewardClaimStatus> status =
                RewardClaimStatus.fromWireCode(Byte.toUnsignedInt(input.get()));
            if (!status.isPresent()) {
                return Optional.empty();
            }
            return Optional.of(new RewardClaimResult(questId, status.get()));
        } catch (BufferUnderflowException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    public static byte[] encodeCheck(RewardClaimCheck request) {
        return encodeCheckFrame(request, ByteBuffer.allocate(CHECK_BYTES), TYPE_CHECK, DIRECTION_CLIENT_TO_SERVER).array();
    }

    public static Optional<RewardClaimCheck> decodeCheck(byte[] encoded) {
        if (encoded == null || encoded.length != CHECK_BYTES) {
            return Optional.empty();
        }
        ByteBuffer input = ByteBuffer.wrap(encoded);
        return readHeader(input, TYPE_CHECK, DIRECTION_CLIENT_TO_SERVER)
            ? Optional.of(readCheck(input)) : Optional.empty();
    }

    public static byte[] encodeCheckResult(RewardClaimCheck.Result result) {
        return encodeCheckFrame(result.request(), ByteBuffer.allocate(CHECK_RESULT_BYTES),
            TYPE_CHECK_RESULT, DIRECTION_SERVER_TO_CLIENT).put((byte) result.state().ordinal()).array();
    }

    public static Optional<RewardClaimCheck.Result> decodeCheckResult(byte[] encoded) {
        if (encoded == null || encoded.length != CHECK_RESULT_BYTES) {
            return Optional.empty();
        }
        ByteBuffer input = ByteBuffer.wrap(encoded);
        if (!readHeader(input, TYPE_CHECK_RESULT, DIRECTION_SERVER_TO_CLIENT)) {
            return Optional.empty();
        }
        RewardClaimCheck request = readCheck(input);
        int code = Byte.toUnsignedInt(input.get());
        var states = RewardClaimCheck.State.values();
        return code < states.length ? Optional.of(new RewardClaimCheck.Result(request, states[code])) : Optional.empty();
    }

    private static ByteBuffer encodeCheckFrame(RewardClaimCheck request, ByteBuffer output, int type, int direction) {
        putHeader(output, type, direction);
        putQuestId(output, request.questId());
        return output.putInt(request.requestId());
    }

    private static RewardClaimCheck readCheck(ByteBuffer input) {
        return new RewardClaimCheck(readQuestId(input), input.getInt());
    }

    private static void putHeader(ByteBuffer encoded, int type, int direction) {
        encoded.putInt(MAGIC);
        encoded.put((byte) WIRE_VERSION);
        encoded.put((byte) type);
        encoded.put((byte) direction);
    }

    private static boolean readHeader(ByteBuffer input, int expectedType, int expectedDirection) {
        return input.getInt() == MAGIC
            && Byte.toUnsignedInt(input.get()) == WIRE_VERSION
            && Byte.toUnsignedInt(input.get()) == expectedType
            && Byte.toUnsignedInt(input.get()) == expectedDirection;
    }

    private static void putQuestId(ByteBuffer encoded, UUID questId) {
        encoded.putLong(questId.getMostSignificantBits());
        encoded.putLong(questId.getLeastSignificantBits());
    }

    private static UUID readQuestId(ByteBuffer input) {
        return new UUID(input.getLong(), input.getLong());
    }
}
