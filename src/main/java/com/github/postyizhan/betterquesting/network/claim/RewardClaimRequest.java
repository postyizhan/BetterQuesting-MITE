package com.github.postyizhan.betterquesting.network.claim;

import java.util.Objects;
import java.util.UUID;

/**
 * An immutable client-to-server reward claim request.
 *
 * <p>{@code choiceIndex} is {@code -1} when the player made no choice, otherwise the zero-based
 * index of the {@code Choice} the player selected. It is client-supplied and therefore untrusted:
 * the server must verify that the quest exists, that the index is within range, and that the player
 * is allowed to claim. Constructing this value object performs none of those checks.</p>
 */
public record RewardClaimRequest(UUID questId, int choiceIndex) {
    public static final int NO_CHOICE = -1;

    public RewardClaimRequest {
        Objects.requireNonNull(questId, "questId");
        if (choiceIndex < NO_CHOICE) {
            throw new IllegalArgumentException("choiceIndex must be >= " + NO_CHOICE + ": " + choiceIndex);
        }
    }

    public static RewardClaimRequest of(UUID questId, int choiceIndex) {
        return new RewardClaimRequest(questId, choiceIndex);
    }
}
