package com.github.postyizhan.betterquesting.network.operation;

import com.github.postyizhan.betterquesting.network.PacketLimits;

/**
 * Wire and cache bounds for the client-to-server mutation protocol.
 *
 * <p>Payload bounds are derived from {@link PacketLimits#MAX_ENVELOPE_BYTES} rather than written as
 * literals, so a change to the envelope bound cannot silently leave a frame unable to fit.</p>
 *
 * <p>Request and result payloads have <em>different</em> bounds on purpose.
 * {@link OperationDeduplicator} caps the cache by entry <em>count</em> only and has no byte budget,
 * so the cached value size is what actually bounds retained memory: worst case is
 * {@code MAX_CACHED_OPERATIONS * MAX_RESULT_PAYLOAD_BYTES}. Requests may be large because they are
 * not retained; results are kept until expiry, so they are held to a much smaller bound.</p>
 */
public final class MutationProtocol {
    /** Operation IDs and types are ASCII, so byte length equals character length. */

    public static final int MAX_OPERATION_ID_BYTES = 64;
    public static final int MAX_OPERATION_TYPE_BYTES = 64;

    /** magic + wire version + type + direction + token + idLen + typeLen + payloadLen. */
    public static final int REQUEST_HEADER_BYTES =
        Integer.BYTES + 1 + 1 + 1 + Long.BYTES * 2 + Short.BYTES + Short.BYTES + Integer.BYTES;

    /** magic + wire version + type + direction + token + idLen + outcome + reason + payloadLen. */
    public static final int RESULT_HEADER_BYTES =
        Integer.BYTES + 1 + 1 + 1 + Long.BYTES * 2 + Short.BYTES + 1 + 1 + Integer.BYTES;

    public static final int MAX_REQUEST_PAYLOAD_BYTES = PacketLimits.MAX_ENVELOPE_BYTES
        - REQUEST_HEADER_BYTES - MAX_OPERATION_ID_BYTES - MAX_OPERATION_TYPE_BYTES;

    /**
     * Bounds the cached handler response. Kept far below the request bound because these bytes are
     * retained in the deduplication cache until expiry.
     */
    public static final int MAX_RESULT_PAYLOAD_BYTES = 4096;

    /**
     * Cache bound shared by every connection on this server: {@link OperationDeduplicator} keeps one
     * global map, so this is not a per-player budget. Worst-case retained payload bytes are
     * {@code 1024 * 4096} = 4 MiB.
     */
    public static final int MAX_CACHED_OPERATIONS = 1024;

    public static final long OPERATION_EXPIRY_NANOS = 300_000_000_000L;

    public static final OperationDeduplicationLimits DEDUPLICATION_LIMITS =
        new OperationDeduplicationLimits(MAX_CACHED_OPERATIONS, OPERATION_EXPIRY_NANOS);

    private MutationProtocol() {
    }

    /**
     * Accepts only {@code [a-zA-Z0-9_.:/-]} within the given byte bound.
     *
     * <p>Restricting the character set is part of the stage 4 item 5 string validation: operation IDs
     * are client-chosen, so they must not be able to carry control characters, whitespace, or
     * non-ASCII text into identity-keyed map keys.</p>
     *
     * <p>{@code /} is included because operation types are path-shaped ({@code quest/complete}),
     * matching {@code QuestingPacket.isPathCharacter}.</p>
     */
    public static boolean isValidIdentifier(String value, int maxBytes) {
        if (value == null || value.isEmpty() || value.length() > maxBytes) {
            return false;
        }
        for (int index = 0; index < value.length(); index++) {
            if (!isIdentifierCharacter(value.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    public static boolean isValidOperationId(String operationId) {
        return isValidIdentifier(operationId, MAX_OPERATION_ID_BYTES);
    }

    public static boolean isValidOperationType(String operationType) {
        return isValidIdentifier(operationType, MAX_OPERATION_TYPE_BYTES);
    }

    private static boolean isIdentifierCharacter(char character) {
        return character >= 'a' && character <= 'z'
            || character >= 'A' && character <= 'Z'
            || character >= '0' && character <= '9'
            || character == '_'
            || character == '.'
            || character == ':'
            || character == '-'
            || character == '/';
    }
}
