package com.github.postyizhan.betterquesting.network.claim;

import java.util.Objects;
import java.util.UUID;

/** Read-only claim status for a quest, correlated with a particular refresh on this connection. */
public record RewardClaimCheck(UUID questId, int requestId) {
    public RewardClaimCheck {
        Objects.requireNonNull(questId, "questId");
    }

    public enum State {
        // Wire order.
        UNAVAILABLE, INCOMPLETE, UNCLAIMED, CLAIMED, CHOICE_REQUIRED, INTERRUPTED
    }

    public record Result(RewardClaimCheck request, State state) {
        public Result {
            Objects.requireNonNull(request, "request");
            Objects.requireNonNull(state, "state");
        }
    }
}
