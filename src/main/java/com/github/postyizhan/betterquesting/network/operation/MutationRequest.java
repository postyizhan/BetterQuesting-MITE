package com.github.postyizhan.betterquesting.network.operation;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * An immutable client-to-server mutation request.
 *
 * <p>The payload is <em>opaque</em> to this layer: the framework bounds its size and guarantees
 * envelope integrity, but never interprets it. Semantic validation — including any field allowlist —
 * is the responsibility of the {@link ServerMutationHandler} registered for the operation type. A
 * size-bounded payload can still carry fields the server must not accept.</p>
 *
 * <p>Not a record: it holds a {@code byte[]}, and records would compare payloads by reference and
 * expose the caller's array. This mirrors {@code LoginSyncFrame} and {@code QuestingPacket}.</p>
 */
public final class MutationRequest {
    private final UUID connectionToken;
    private final String operationId;
    private final String operationType;
    private final byte[] payload;

    public MutationRequest(
        UUID connectionToken,
        String operationId,
        String operationType,
        byte[] payload
    ) {
        this.connectionToken = Objects.requireNonNull(connectionToken, "connectionToken");
        this.operationId = Objects.requireNonNull(operationId, "operationId");
        this.operationType = Objects.requireNonNull(operationType, "operationType");
        Objects.requireNonNull(payload, "payload");
        if (!MutationProtocol.isValidOperationId(operationId)) {
            throw new IllegalArgumentException("invalid mutation operation ID");
        }
        if (!MutationProtocol.isValidOperationType(operationType)) {
            throw new IllegalArgumentException("invalid mutation operation type");
        }
        if (payload.length > MutationProtocol.MAX_REQUEST_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("mutation request payload exceeds "
                + MutationProtocol.MAX_REQUEST_PAYLOAD_BYTES + " bytes");
        }
        this.payload = payload.clone();
    }

    public UUID connectionToken() {
        return connectionToken;
    }

    public String operationId() {
        return operationId;
    }

    public String operationType() {
        return operationType;
    }

    public byte[] payload() {
        return payload.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MutationRequest request)) {
            return false;
        }
        return connectionToken.equals(request.connectionToken)
            && operationId.equals(request.operationId)
            && operationType.equals(request.operationType)
            && Arrays.equals(payload, request.payload);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(connectionToken, operationId, operationType);
        return 31 * result + Arrays.hashCode(payload);
    }

    @Override
    public String toString() {
        return "MutationRequest[operationId=" + operationId
            + ", operationType=" + operationType
            + ", connectionToken=" + connectionToken
            + ", payloadLength=" + payload.length + ']';
    }
}
