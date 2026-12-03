package com.github.postyizhan.betterquesting.network.claim;

import java.util.Objects;
import java.util.UUID;

/**
 * An immutable server-to-client reward claim result.
 */
public record RewardClaimResult(UUID questId, RewardClaimStatus status) {
    public RewardClaimResult {
        Objects.requireNonNull(questId, "questId");
        Objects.requireNonNull(status, "status");
    }
}
