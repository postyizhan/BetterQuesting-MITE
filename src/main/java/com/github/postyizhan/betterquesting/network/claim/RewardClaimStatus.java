package com.github.postyizhan.betterquesting.network.claim;

import java.util.Optional;

/**
 * Outcome of a reward claim, as reported by the server.
 *
 * <p><strong>The wire codes are fixed and part of the protocol.</strong> They are the
 * {@code ordinal()} of this declaration order; reordering, inserting or removing a constant
 * breaks the wire protocol and must be accompanied by a {@code WIRE_VERSION} bump in
 * {@link RewardClaimCodec}.</p>
 */
public enum RewardClaimStatus {
    CLAIMED,
    /** Progress or a durable reservation shows that payout has already been attempted. */
    ALREADY_CLAIMED,
    NOT_CLAIMABLE,
    /** At least one reward failed. On the durable server path the reservation remains in force. */
    PARTIAL_FAILURE,
    REJECTED;

    public int wireCode() {
        return ordinal();
    }

    public static Optional<RewardClaimStatus> fromWireCode(int wireCode) {
        for (RewardClaimStatus status : values()) {
            if (status.wireCode() == wireCode) {
                return Optional.of(status);
            }
        }
        return Optional.empty();
    }
}
