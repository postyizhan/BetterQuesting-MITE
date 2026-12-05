package com.github.postyizhan.betterquesting.network.claim;

import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.UUID;

/** Reads quest definitions from the active server's database without creating progress. */
public final class QuestDatabaseClaimLookup implements RewardClaimDispatcher.QuestLookup {
    private final QuestDatabase database;

    public QuestDatabaseClaimLookup(QuestDatabase database) {
        this.database = database;
    }

    @Override
    public QuestInstance find(UUID questId) {
        return database != null && database.get(questId) instanceof QuestInstance quest ? quest : null;
    }
}
