package com.github.postyizhan.betterquesting.network.operation;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * An immutable server-to-client mutation result.
 *
 * <p>The constructor enforces that outcome and rejection reason cannot contradict each other, so a
 * result claiming {@code EXECUTED} while carrying {@code PERMISSION_DENIED} is unrepresentable.
 * A rejected result carries no payload.</p>
 *
 * <p>The payload is bounded by {@link MutationProtocol#MAX_RESULT_PAYLOAD_BYTES}, which is much
 * smaller than the request bound because these bytes are retained in the deduplication cache until
 * expiry and replayed on duplicate requests.</p>
 */
public final class MutationResult {
    private static final byte[] NO_PAYLOAD = new byte[0];

    private final UUID connectionToken;
    private final String operationId;
    private final OperationDeduplicator.Outcome outcome;
    private final MutationRejectionReason rejectionReason;
    private final byte[] payload;

    public MutationResult(
        UUID connectionToken,
        String operationId,
        OperationDeduplicator.Outcome outcome,
        MutationRejectionReason rejectionReason,
        byte[] payload
    ) {
        this.connectionToken = Objects.requireNonNull(connectionToken, "connectionToken");
        this.operationId = Objects.requireNonNull(operationId, "operationId");
        this.outcome = Objects.requireNonNull(outcome, "outcome");
        this.rejectionReason = Objects.requireNonNull(rejectionReason, "rejectionReason");
        Objects.requireNonNull(payload, "payload");
        if (!MutationProtocol.isValidOperationId(operationId)) {
            throw new IllegalArgumentException("invalid mutation operation ID");
        }
        boolean rejected = outcome == OperationDeduplicator.Outcome.REJECTED;
        if (rejected != (rejectionReason != MutationRejectionReason.NONE)) {
            throw new IllegalArgumentException(
                "mutation outcome " + outcome + " contradicts rejection reason " + rejectionReason);
        }
        if (rejected && payload.length != 0) {
            throw new IllegalArgumentException("rejected mutation result must carry no payload");
        }
        if (payload.length > MutationProtocol.MAX_RESULT_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("mutation result payload exceeds "
                + MutationProtocol.MAX_RESULT_PAYLOAD_BYTES + " bytes");
        }
        this.payload = payload.clone();
    }

    public static MutationResult executed(UUID connectionToken, String operationId, byte[] payload) {
        return new MutationResult(connectionToken, operationId,
            OperationDeduplicator.Outcome.EXECUTED, MutationRejectionReason.NONE, payload);
    }

    public static MutationResult duplicate(UUID connectionToken, String operationId, byte[] payload) {
        return new MutationResult(connectionToken, operationId,
            OperationDeduplicator.Outcome.DUPLICATE, MutationRejectionReason.NONE, payload);
    }

    public static MutationResult rejected(
        UUID connectionToken,
        String operationId,
        MutationRejectionReason reason
    ) {
        if (Objects.requireNonNull(reason, "reason") == MutationRejectionReason.NONE) {
            throw new IllegalArgumentException("a rejected mutation result requires a reason");
        }
        return new MutationResult(connectionToken, operationId,
            OperationDeduplicator.Outcome.REJECTED, reason, NO_PAYLOAD);
    }

    public UUID connectionToken() {
        return connectionToken;
    }

    public String operationId() {
        return operationId;
    }

    public OperationDeduplicator.Outcome outcome() {
        return outcome;
    }

    public MutationRejectionReason rejectionReason() {
        return rejectionReason;
    }

    public byte[] payload() {
        return payload.clone();
    }

    public boolean isRejected() {
        return outcome == OperationDeduplicator.Outcome.REJECTED;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MutationResult result)) {
            return false;
        }
        return connectionToken.equals(result.connectionToken)
            && operationId.equals(result.operationId)
            && outcome == result.outcome
            && rejectionReason == result.rejectionReason
            && Arrays.equals(payload, result.payload);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(connectionToken, operationId, outcome, rejectionReason);
        return 31 * result + Arrays.hashCode(payload);
    }

    @Override
    public String toString() {
        return "MutationResult[operationId=" + operationId
            + ", outcome=" + outcome
            + ", rejectionReason=" + rejectionReason
            + ", payloadLength=" + payload.length + ']';
    }
}
