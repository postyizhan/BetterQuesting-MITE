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
    ALREADY_CLAIMED,
    NOT_CLAIMABLE,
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
