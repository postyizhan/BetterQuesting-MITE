package com.github.postyizhan.betterquesting.network.questsync;

/**
 * Pure decision functions for the upstream {@code NetQuestSync} merge
 * protocol (channel {@code betterquesting:quest_sync}), extracted so the
 * boolean algebra can be read and tested on its own.
 *
 * <p>Every method is a total function over its boolean arguments and
 * corresponds to exactly one expression in the upstream handler. This class
 * holds no NBT or network code; codecs and packet handlers call into it.</p>
 *
 * <p>Vocabulary: "ids provided" is upstream's {@code questIDs != null}, i.e.
 * the sync is restricted to a specific set of quests rather than the whole
 * database. It is the negation of {@link QuestSyncRequest#requestsEverything()}
 * on the request side.</p>
 */
public final class QuestSyncMerge {

    private QuestSyncMerge() {
        // static utility
    }

    /**
     * The {@code "merge"} flag the server writes into a sync payload.
     *
     * <p>Upstream {@code NetQuestSync.sendSync}, line
     * {@code payload.setBoolean(TAG_MERGE, !config || questIDs != null);}:
     * a config-only broadcast over the whole database is the only shape that
     * is <em>not</em> a merge. Anything that carries progress, or is
     * restricted to a subset of quests, must merge so the client keeps the
     * quests the packet does not mention.</p>
     *
     * @param config       whether the payload carries quest configs
     * @param idsProvided  whether the sync is restricted to specific quest ids
     * @return the value of the wire {@code "merge"} flag
     */
    public static boolean mergeFlag(boolean config, boolean idsProvided) {
        return !config || idsProvided;
    }

    /**
     * Whether the client clears its quest database before applying a sync
     * payload.
     *
     * <p>Upstream {@code NetQuestSync.onClient}, lines
     * {@code if (!merge) { QuestDatabase.INSTANCE.clear(); }}: a non-merge
     * payload is a full replacement, so every locally known quest is dropped
     * first.</p>
     *
     * @param merge the {@code "merge"} flag read from the payload
     * @return {@code true} when the database must be cleared first
     */
    public static boolean clearsBeforeApply(boolean merge) {
        return !merge;
    }

    /**
     * The second argument the client passes to
     * {@code IQuest.readProgressFromNBT} when applying a sync payload.
     *
     * <p>Upstream {@code NetQuestSync.onClient}, lines
     * {@code !resetCompletion && (merge || Minecraft.getMinecraft().isIntegratedServerRunning())}:
     * progress is merged into the existing state unless the server asked for
     * a completion reset, and a non-merge payload still merges when the
     * client hosts the integrated server (the local player's own progress
     * must survive the full replacement). A value of {@code false} means the
     * progress tag overwrites the stored state.</p>
     *
     * @param merge            the {@code "merge"} flag read from the payload
     * @param resetCompletion  the {@code "resetCompletion"} flag read from the payload
     * @param integratedServer whether {@code isIntegratedServerRunning()}
     * @return the {@code merge} argument for {@code readProgressFromNBT}
     */
    public static boolean mergesProgress(boolean merge, boolean resetCompletion, boolean integratedServer) {
        return !resetCompletion && (merge || integratedServer);
    }

    /**
     * The first early return of the server-side sender: whether the request
     * produces no packet at all.
     *
     * <p>Upstream {@code NetQuestSync.sendSync}, line
     * {@code if ((!config && !progress) || (questIDs != null && questIDs.isEmpty())) { return; }}:
     * there is nothing to send when neither configs nor progress are
     * requested, or when the sync is restricted to an empty id set. When
     * {@code idsProvided} is {@code false} the {@code idsEmpty} argument is
     * ignored, because upstream's {@code questIDs == null} collection cannot
     * be empty.</p>
     *
     * @param config      whether the payload would carry quest configs
     * @param progress    whether the payload would carry quest progress
     * @param idsProvided whether the sync is restricted to specific quest ids
     * @param idsEmpty    whether that restriction set is empty (ignored when
     *                    {@code idsProvided} is {@code false})
     * @return {@code true} when no sync packet must be sent
     */
    public static boolean sendsNothing(boolean config, boolean progress, boolean idsProvided, boolean idsEmpty) {
        return (!config && !progress) || (idsProvided && idsEmpty);
    }
}
