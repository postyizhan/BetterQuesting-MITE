package com.github.postyizhan.betterquesting.network.questsync;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtUuid;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * NBT codec for {@link QuestSyncRequest}, matching the upstream
 * {@code NetQuestSync.requestSync} wire layout exactly (channel
 * {@code betterquesting:quest_sync}).
 *
 * <p>{@link #encode} writes exactly the keys upstream wrote: the two boolean
 * flags are always written as byte tags, and {@code "requestIDs"} is written
 * only when the request restricts the sync to specific quests. A request for
 * every quest carries no {@code "requestIDs"} key at all.</p>
 *
 * <p><b>Deliberate divergence from upstream: {@link #decode} is a stricter
 * inbound gate.</b> Upstream's {@code onServer} read the payload through
 * lenient accessors:</p>
 * <ul>
 *   <li>{@code payload.hasKey(TAG_REQUEST_IDS, TAG_LIST)} made a mistyped
 *       {@code "requestIDs"} silently fall back to "every quest", i.e. a
 *       malformed packet was upgraded to a full-database request;</li>
 *   <li>{@code NBTConverter.UuidValueType.QUEST.readIds} skipped
 *       non-compound elements and read missing id fields as {@code 0},
 *       silently turning truncated entries into other ids;</li>
 *   <li>{@code payload.getBoolean(...)} returned {@code false} when a flag
 *       was missing or had another type, so a malformed packet could be
 *       downgraded to a request that sends nothing.</li>
 * </ul>
 * <p>This codec rejects all of those shapes with {@link Optional#empty()}
 * instead of acting on a message that differs from what the sender wrote.</p>
 */
public final class QuestSyncRequestCodec {

    /** Upstream {@code TAG_REQUEST_IDS}: the optional quest id restriction list. */
    public static final String TAG_REQUEST_IDS = "requestIDs";
    /** Upstream {@code TAG_GET_CONFIG}: whether quest configs are requested. */
    public static final String TAG_GET_CONFIG = "getConfig";
    /** Upstream {@code TAG_GET_PROGRESS}: whether quest progress is requested. */
    public static final String TAG_GET_PROGRESS = "getProgress";

    private static final int TAG_BYTE = 1;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    private QuestSyncRequestCodec() {
        // static utility
    }

    /**
     * Serialises one client request to its wire representation, key for key
     * as upstream {@code NetQuestSync.requestSync} did.
     *
     * <p>{@code "getConfig"} and {@code "getProgress"} are always written as
     * byte tags, even when {@code false}. {@code "requestIDs"} is written
     * whenever {@link QuestSyncRequest#idsSpecified()} is true, including an
     * empty list (which upstream sent too); a request for every quest omits
     * the key entirely. No other keys are written.</p>
     *
     * @param request the request to serialise, never null
     * @return the wire compound
     * @throws NullPointerException if {@code request} is null
     */
    public static NBTTagCompound encode(QuestSyncRequest request) {
        Objects.requireNonNull(request, "request");

        NBTTagCompound tag = new NBTTagCompound();
        if (request.idsSpecified()) {
            tag.setTag(TAG_REQUEST_IDS, NbtUuid.UuidValueType.QUEST.writeIds(request.requestIds()));
        }
        tag.setBoolean(TAG_GET_CONFIG, request.getConfig());
        tag.setBoolean(TAG_GET_PROGRESS, request.getProgress());
        return tag;
    }

    /**
     * Deserialises a quest sync request from untrusted wire data, failing closed.
     *
     * <p>Returns {@link Optional#empty()} when:</p>
     * <ul>
     *   <li>{@code payload} is null;</li>
     *   <li>{@code "getConfig"} or {@code "getProgress"} is missing or not a
     *       byte tag;</li>
     *   <li>{@code "requestIDs"} is present but not a list, contains a
     *       non-compound element, or an element's {@code questIDHigh} /
     *       {@code questIDLow} is missing or non-numeric.</li>
     * </ul>
     *
     * <p>A missing {@code "requestIDs"} key decodes to
     * {@link QuestSyncRequest#requestsEverything()}; an empty list that is
     * present decodes to an explicit empty restriction
     * ({@link QuestSyncRequest#idsSpecified()} true, no ids), which upstream
     * answered by sending nothing. The two shapes are deliberately kept
     * apart. Unknown extra keys are <em>ignored</em> so the protocol can
     * evolve.
     * This method never throws for malformed input and never mutates
     * {@code payload}.</p>
     *
     * @param payload the raw wire compound, may be null
     * @return the decoded request, or empty for malformed input
     */
    public static Optional<QuestSyncRequest> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_GET_CONFIG) != TAG_BYTE
                || NbtCompat.getTagId(payload, TAG_GET_PROGRESS) != TAG_BYTE) {
            return Optional.empty();
        }

        boolean idsSpecified = NbtCompat.getTagId(payload, TAG_REQUEST_IDS) != 0;
        Optional<List<UUID>> ids = readRequestIds(payload);
        if (ids.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(new QuestSyncRequest(
                payload.getBoolean(TAG_GET_CONFIG),
                payload.getBoolean(TAG_GET_PROGRESS),
                ids.get(),
                idsSpecified));
    }

    /**
     * Strictly reads the {@code "requestIDs"} list; a missing key is an
     * empty list, while a list that is present must contain only compounds
     * carrying two numeric id fields.
     */
    private static Optional<List<UUID>> readRequestIds(NBTTagCompound payload) {
        int tagId = NbtCompat.getTagId(payload, TAG_REQUEST_IDS);
        if (tagId == 0) {
            return Optional.of(List.of());
        }
        if (tagId != TAG_LIST) {
            return Optional.empty();
        }

        NBTTagList list = payload.getTagList(TAG_REQUEST_IDS);
        int count = list.tagCount();
        List<UUID> result = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            NBTBase element = list.tagAt(index);
            if (element.getId() != TAG_COMPOUND) {
                return Optional.empty();
            }
            Optional<UUID> id = NbtUuid.UuidValueType.QUEST.tryReadId((NBTTagCompound) element);
            if (id.isEmpty()) {
                return Optional.empty();
            }
            result.add(id.get());
        }
        return Optional.of(result);
    }
}
