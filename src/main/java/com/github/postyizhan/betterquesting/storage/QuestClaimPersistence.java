package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import java.io.IOException;
import java.util.Objects;
import java.util.UUID;

/**
 * Records network claim attempts independently of the completion-only progress file.
 * One file identifies one player and quest. Its existence reserves the payout.
 * The owning server thread serializes reads and commits.
 */
public final class QuestClaimPersistence {
    private final WorldStorage storage;

    public QuestClaimPersistence(WorldStorage storage) {
        this.storage = Objects.requireNonNull(storage, "storage");
    }

    public boolean exists(UUID playerId, UUID questId) throws IOException {
        return storage.exists(pathFor(playerId, questId));
    }

    public void record(UUID playerId, UUID questId) throws IOException {
        storage.writeAtomically(pathFor(playerId, questId), output -> output.write(1));
    }

    private static String pathFor(UUID playerId, UUID questId) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(questId, "questId");
        return "QuestClaims/" + playerId + "/" + questId + ".claim";
    }
}
