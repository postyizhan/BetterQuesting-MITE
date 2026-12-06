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
    /** Progress or the payout log shows that the claim is settled. */
    ALREADY_CLAIMED,
    NOT_CLAIMABLE,
    /** Payout stopped. An admitted retry can continue from the persisted cursor. */
    PARTIAL_FAILURE,
    REJECTED,
    CHOICE_REQUIRED,
    /** An effect may have happened before an interruption. The payout will not issue it again. */
    INTERRUPTED;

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
