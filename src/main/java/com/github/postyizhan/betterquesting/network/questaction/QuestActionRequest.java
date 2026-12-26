package com.github.postyizhan.betterquesting.network.questaction;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * C2S manual quest action request (ported from upstream {@code NetQuestAction}).
 */
public record QuestActionRequest(Type type, List<UUID> questIds, boolean forceChoice) {
    public static final int MAX_DETECT_IDS = 64;
    public static final int MAX_CLAIM_ALL_IDS = 128;

    public enum Type {
        DETECT,
        CLAIM_ALL
    }

    public QuestActionRequest {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(questIds, "questIds");
        questIds = List.copyOf(questIds);
    }

    public static QuestActionRequest detect(List<UUID> questIds) {
        return new QuestActionRequest(Type.DETECT, questIds, false);
    }

    public static QuestActionRequest claimAll(List<UUID> questIds, boolean forceChoice) {
        return new QuestActionRequest(Type.CLAIM_ALL, questIds, forceChoice);
    }
}
