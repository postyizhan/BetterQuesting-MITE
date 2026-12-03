package com.github.postyizhan.betterquesting.network.questsync;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * An immutable value object representing one quest sync request wire message
 * (the message upstream {@code NetQuestSync.requestSync} sent to the server
 * on channel {@code betterquesting:quest_sync}).
 *
 * <p>An <em>empty</em> {@code requestIds} list means "request every quest".
 * It is the port-side representation of upstream's {@code questIDs == null}:
 * upstream only wrote the {@code "requestIDs"} key when the collection was
 * non-null, and the server treated a missing key as "no restriction". The
 * empty list is therefore never serialised to the wire.</p>
 *
 * <p>Invariants: {@code requestIds} is never {@code null}, is unmodifiable
 * and contains no {@code null} elements.</p>
 *
 * <p>Note on equality: {@code equals}/{@code hashCode} are deliberately not
 * implemented; identity comparison is the only supported semantics.</p>
 */
public final class QuestSyncRequest {

    private final boolean getConfig;
    private final boolean getProgress;
    private final List<UUID> requestIds;
    private final boolean idsSpecified;

    /**
     * Sole constructor; defensively copies the id list.
     *
     * @param getConfig    whether quest configs are requested
     * @param getProgress  whether quest progress is requested
     * @param requestIds   the ids to restrict the sync to; an empty list means
     *                     "request every quest" (upstream: no
     *                     {@code "requestIDs"} key), never null
     * @throws NullPointerException if {@code requestIds} is null or contains
     *                              a null element
     */
    public QuestSyncRequest(boolean getConfig, boolean getProgress, List<UUID> requestIds) {
        this(getConfig, getProgress, requestIds, requestIds != null && !requestIds.isEmpty());
    }

    /**
     * Full constructor.
     *
     * <p>An {@code idsSpecified == false} request omits the {@code "requestIDs"}
     * key on the wire and asks for the whole database. An {@code idsSpecified
     * == true} request with an <em>empty</em> id list is the opposite of that:
     * upstream wrote an empty list and the server then hit its
     * {@code questIDs != null && questIDs.isEmpty()} early return, sending
     * nothing. Keeping the two apart is why this flag exists.</p>
     *
     * @param getConfig    whether quest configs are requested
     * @param getProgress  whether quest progress is requested
     * @param requestIds   the ids to restrict the sync to; never null
     * @param idsSpecified whether the id restriction was present on the wire
     */
    public QuestSyncRequest(boolean getConfig, boolean getProgress, List<UUID> requestIds,
                            boolean idsSpecified) {
        this.getConfig = getConfig;
        this.getProgress = getProgress;
        this.requestIds = List.copyOf(Objects.requireNonNull(requestIds, "requestIds"));
        this.idsSpecified = idsSpecified;
    }

    /**
     * @return whether quest configs are requested
     */
    public boolean getConfig() {
        return getConfig;
    }

    /**
     * @return whether quest progress is requested
     */
    public boolean getProgress() {
        return getProgress;
    }

    /**
     * @return the requested ids in request order, never null; empty means
     *         "request every quest"
     */
    public List<UUID> requestIds() {
        return requestIds;
    }

    /**
     * @return whether the request carried an explicit id restriction on the
     *         wire ({@code "requestIDs"} present, possibly empty)
     */
    public boolean idsSpecified() {
        return idsSpecified;
    }

    /**
     * @return {@code true} when no id restriction was carried at all, i.e. the
     *         wire message had no {@code "requestIDs"} key; an explicit empty
     *         restriction is <em>not</em> "everything" (upstream sends nothing
     *         for it)
     */
    public boolean requestsEverything() {
        return !idsSpecified && requestIds.isEmpty();
    }
}
