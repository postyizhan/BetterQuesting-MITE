package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec.Group;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** Edit permission and requests for the quest book's current connection. */
public interface QuestEditAccess {
    boolean allowed();

    void inspect(UUID questId, Consumer<Result> reply);

    void save(long revision, QuestEditPayload payload, Consumer<Result> reply);

    default List<Group> lootGroups() {
        return List.of();
    }

    default boolean treeAllowed() {
        return false;
    }

    default boolean questMoveAllowed() {
        return false;
    }

    default void inspectTree(UUID lineId, Consumer<Result> reply) {
        reply.accept(new Result(Status.DENIED));
    }

    default void saveTree(long revision, QuestEditPayload payload, Consumer<Result> reply) {
        reply.accept(new Result(Status.DENIED));
    }

    default Optional<QuestTreeSnapshot> lastTree(UUID lineId) {
        return Optional.empty();
    }

    default void rememberTree(QuestTreeSnapshot tree) { }

    default boolean linesAllowed() {
        return false;
    }

    default boolean lineDetailsAllowed() {
        return false;
    }

    default void inspectLines(Consumer<Result> reply) {
        reply.accept(new Result(Status.DENIED));
    }

    default void saveLine(QuestLineEditRequest edit, Consumer<Result> reply) {
        reply.accept(new Result(Status.DENIED));
    }

    default Optional<QuestLineCatalog> lastLineCatalog() {
        return Optional.empty();
    }

    default void rememberLineCatalog(QuestLineCatalog catalog) { }
}
