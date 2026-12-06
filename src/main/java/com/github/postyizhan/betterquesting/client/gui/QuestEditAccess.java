package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import java.util.UUID;
import java.util.function.Consumer;

/** Edit permission and requests for the quest book's current connection. */
public interface QuestEditAccess {
    boolean allowed();

    void inspect(UUID questId, Consumer<Result> reply);

    void save(long revision, QuestEditPayload payload, Consumer<Result> reply);
}
