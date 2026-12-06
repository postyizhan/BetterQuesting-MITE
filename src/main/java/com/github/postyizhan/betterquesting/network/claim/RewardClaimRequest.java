package com.github.postyizhan.betterquesting.network.claim;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** The client asks to claim a quest or submits option indices keyed by reward slot. */
public record RewardClaimRequest(UUID questId, int choiceIndex, Map<Integer, Integer> selections) {
    public static final int NO_CHOICE = -1;
    public static final int MAX_SELECTIONS = 4092;

    public RewardClaimRequest {
        Objects.requireNonNull(questId, "questId");
        selections = Map.copyOf(selections);
        if (choiceIndex < NO_CHOICE || choiceIndex != NO_CHOICE && !selections.isEmpty()
            || selections.size() > MAX_SELECTIONS
            || selections.entrySet().stream().anyMatch(entry -> entry.getKey() < 0 || entry.getValue() < 0)) {
            throw new IllegalArgumentException("Invalid reward selections");
        }
    }

    public RewardClaimRequest(UUID questId, int choiceIndex) {
        this(questId, choiceIndex, Map.of());
    }

    public RewardClaimRequest(UUID questId, Map<Integer, Integer> selections) {
        this(questId, NO_CHOICE, selections);
    }

    public boolean hasSelection() {
        return choiceIndex != NO_CHOICE || !selections.isEmpty();
    }

    public static RewardClaimRequest of(UUID questId, int choiceIndex) {
        return new RewardClaimRequest(questId, choiceIndex);
    }
}
