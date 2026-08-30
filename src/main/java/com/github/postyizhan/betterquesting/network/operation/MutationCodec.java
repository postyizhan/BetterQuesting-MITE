package com.github.postyizhan.betterquesting.network.operation;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;

/**
 * Strict bounded codec for mutation frames.
 *
 * <p>Direction is bound at the <em>method</em> level: {@link #decodeRequest} accepts only
 * client-to-server request frames and {@link #decodeResult} only server-to-client result frames. A
 * transport that reads a channel therefore cannot be tricked into accepting the opposite direction,
 * and the direction byte is still verified against the frame type so flipping either one alone
 * fails.</p>
 *
 * <p>Malformed input returns {@link Optional#empty()} rather than throwing, matching
 * {@code LoginSyncFrameCodec}. Encoding invalid values throws, because that is a server-side bug.</p>
 */
public final class MutationCodec {
    private static final int MAGIC = 0x42514d31;
    private static final int WIRE_VERSION = MutationProtocol.MUTATION_WIRE_VERSION;

    private static final int TYPE_REQUEST = 0;
    private static final int TYPE_RESULT = 1;
    private static final int DIRECTION_CLIENT_TO_SERVER = 0;
    private static final int DIRECTION_SERVER_TO_CLIENT = 1;

    public static final int MAX_ENCODED_REQUEST_BYTES = MutationProtocol.REQUEST_HEADER_BYTES
        + MutationProtocol.MAX_OPERATION_ID_BYTES
        + MutationProtocol.MAX_OPERATION_TYPE_BYTES
        + MutationProtocol.MAX_REQUEST_PAYLOAD_BYTES;

    public static final int MAX_ENCODED_RESULT_BYTES = MutationProtocol.RESULT_HEADER_BYTES
        + MutationProtocol.MAX_OPERATION_ID_BYTES
        + MutationProtocol.MAX_RESULT_PAYLOAD_BYTES;

    private MutationCodec() {
    }

    public static byte[] encodeRequest(MutationRequest request) {
        if (request == null) {
            throw new NullPointerException("request");
        }
        byte[] operationId = asciiBytes(request.operationId());
        byte[] operationType = asciiBytes(request.operationType());
        byte[] payload = request.payload();

        ByteBuffer encoded = ByteBuffer.allocate(MutationProtocol.REQUEST_HEADER_BYTES
            + operationId.length + operationType.length + payload.length);
        putPrologue(encoded, TYPE_REQUEST, DIRECTION_CLIENT_TO_SERVER, request.connectionToken());
        putLengthPrefixed(encoded, operationId);
        putLengthPrefixed(encoded, operationType);
        encoded.putInt(payload.length);
        encoded.put(payload);
        return encoded.array();
    }

    public static byte[] encodeResult(MutationResult result) {
        if (result == null) {
            throw new NullPointerException("result");
        }
        byte[] operationId = asciiBytes(result.operationId());
        byte[] payload = result.payload();

        ByteBuffer encoded = ByteBuffer.allocate(MutationProtocol.RESULT_HEADER_BYTES
            + operationId.length + payload.length);
        putPrologue(encoded, TYPE_RESULT, DIRECTION_SERVER_TO_CLIENT, result.connectionToken());
        putLengthPrefixed(encoded, operationId);
        encoded.put((byte) result.outcome().ordinal());
        encoded.put((byte) result.rejectionReason().ordinal());
        encoded.putInt(payload.length);
        encoded.put(payload);
        return encoded.array();
    }

    public static Optional<MutationRequest> decodeRequest(byte[] encoded) {
        if (encoded == null
            || encoded.length < MutationProtocol.REQUEST_HEADER_BYTES
            || encoded.length > MAX_ENCODED_REQUEST_BYTES) {
            return Optional.empty();
        }
        try {
            ByteBuffer input = ByteBuffer.wrap(encoded).asReadOnlyBuffer();
            UUID token = readPrologue(input, TYPE_REQUEST, DIRECTION_CLIENT_TO_SERVER);
            if (token == null) {
                return Optional.empty();
            }
            String operationId = readIdentifier(input, MutationProtocol.MAX_OPERATION_ID_BYTES);
            String operationType = readIdentifier(input, MutationProtocol.MAX_OPERATION_TYPE_BYTES);
            if (operationId == null || operationType == null) {
                return Optional.empty();
            }
            byte[] payload = readPayload(input, MutationProtocol.MAX_REQUEST_PAYLOAD_BYTES);
            if (payload == null) {
                return Optional.empty();
            }
            return Optional.of(new MutationRequest(token, operationId, operationType, payload));
        } catch (BufferUnderflowException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    public static Optional<MutationResult> decodeResult(byte[] encoded) {
        if (encoded == null
            || encoded.length < MutationProtocol.RESULT_HEADER_BYTES
            || encoded.length > MAX_ENCODED_RESULT_BYTES) {
            return Optional.empty();
        }
        try {
            ByteBuffer input = ByteBuffer.wrap(encoded).asReadOnlyBuffer();
            UUID token = readPrologue(input, TYPE_RESULT, DIRECTION_SERVER_TO_CLIENT);
            if (token == null) {
                return Optional.empty();
            }
            String operationId = readIdentifier(input, MutationProtocol.MAX_OPERATION_ID_BYTES);
            if (operationId == null) {
                return Optional.empty();
            }
            int outcomeId = Byte.toUnsignedInt(input.get());
            int reasonId = Byte.toUnsignedInt(input.get());
            if (outcomeId >= OperationDeduplicator.Outcome.values().length
                || reasonId >= MutationRejectionReason.values().length) {
                return Optional.empty();
            }
            byte[] payload = readPayload(input, MutationProtocol.MAX_RESULT_PAYLOAD_BYTES);
            if (payload == null) {
                return Optional.empty();
            }
            return Optional.of(new MutationResult(
                token,
                operationId,
                OperationDeduplicator.Outcome.values()[outcomeId],
                MutationRejectionReason.values()[reasonId],
                payload));
        } catch (BufferUnderflowException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private static void putPrologue(ByteBuffer encoded, int type, int direction, UUID token) {
        encoded.putInt(MAGIC);
        encoded.put((byte) WIRE_VERSION);
        encoded.put((byte) type);
        encoded.put((byte) direction);
        encoded.putLong(token.getMostSignificantBits());
        encoded.putLong(token.getLeastSignificantBits());
    }

    /** Returns the connection token, or null when the prologue is not the expected type/direction. */
    private static UUID readPrologue(ByteBuffer input, int expectedType, int expectedDirection) {
        if (input.getInt() != MAGIC || Byte.toUnsignedInt(input.get()) != WIRE_VERSION) {
            return null;
        }
        if (Byte.toUnsignedInt(input.get()) != expectedType
            || Byte.toUnsignedInt(input.get()) != expectedDirection) {
            return null;
        }
        return new UUID(input.getLong(), input.getLong());
    }

    private static void putLengthPrefixed(ByteBuffer encoded, byte[] value) {
        encoded.putShort((short) value.length);
        encoded.put(value);
    }

    /**
     * Reads a length-prefixed ASCII identifier, rejecting anything outside the identifier character
     * set byte by byte. Decoding through a charset is deliberately avoided: it would silently map
     * invalid bytes to replacement characters instead of refusing the frame.
     */
    private static String readIdentifier(ByteBuffer input, int maxBytes) {
        int length = Short.toUnsignedInt(input.getShort());
        if (length == 0 || length > maxBytes || input.remaining() < length) {
            return null;
        }
        StringBuilder value = new StringBuilder(length);
        for (int index = 0; index < length; index++) {
            int character = Byte.toUnsignedInt(input.get());
            if (character > 0x7f) {
                return null;
            }
            value.append((char) character);
        }
        String identifier = value.toString();
        return MutationProtocol.isValidIdentifier(identifier, maxBytes) ? identifier : null;
    }

    /** Requires the declared payload length to consume the buffer exactly, so trailing bytes fail. */
    private static byte[] readPayload(ByteBuffer input, int maxBytes) {
        int length = input.getInt();
        if (length < 0 || length > maxBytes || input.remaining() != length) {
            return null;
        }
        byte[] payload = new byte[length];
        input.get(payload);
        return payload;
    }

    private static byte[] asciiBytes(String value) {
        byte[] bytes = new byte[value.length()];
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character > 0x7f) {
                throw new IllegalArgumentException("mutation identifier must be ASCII");
            }
            bytes[index] = (byte) character;
        }
        return bytes;
    }
}
