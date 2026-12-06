package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtUuid;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Entry;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * NBT codec for {@link QuestEditPayload} on {@code betterquesting:quest_edit}.
 * Sort and the optional create line ID extend the original {@code NetQuestEdit} layout.
 *
 * <p>Without the extensions, {@link #encode} produces what the upstream client request methods
 * ({@code requestEdit}/{@code requestDelete}/{@code requestComplete}/
 * {@code requestCreate}) wrote, including the rule that a request with no
 * content is not sent at all (here: {@link Optional#empty()}).</p>
 *
 * <p><b>Deliberate divergence from upstream: {@link #decode} is a stricter
 * inbound gate.</b> Upstream read the payload through lenient accessors:</p>
 * <ul>
 *   <li>{@code payload.getTagList("data", TAG_COMPOUND)} returned a silently
 *       <em>empty</em> list when the key was missing or had another type, and
 *       {@code getCompoundTagAt} returned an empty compound for non-compound
 *       elements;</li>
 *   <li>{@code readIds(payload, "questIDs")} had the same list behaviour and
 *       cast every element with {@code NBTTagCompound.class::cast}
 *       (upstream {@code NBTConverter.readIds(NBTTagList)}), so a
 *       non-compound element threw inside the handler;</li>
 *   <li>{@code payload.getBoolean("state")} returned {@code false} when the
 *       key was missing or had another type.</li>
 * </ul>
 * <p>This codec rejects all of those shapes with {@link Optional#empty()}
 * instead of decoding a message that differs from what the sender wrote.</p>
 *
 * <p><b>What the tightening changes.</b> Most rejected shapes were already
 * no-ops upstream, but two were not, and rejecting them is the point:</p>
 * <ul>
 *   <li>a missing or non-byte {@code state} on {@code COMPLETE} made upstream
 *       read {@code false} and run {@code quest.resetUser(playerID, true)},
 *       i.e. a malformed packet <em>wiped player progress</em>. It is now
 *       rejected, so nothing is reset;</li>
 *   <li>a non-compound {@code "config"} on an {@code EDIT} entry made upstream
 *       read an empty compound and call {@code quest.readFromNBT(empty)},
 *       i.e. a malformed packet <em>overwrote the quest config</em>. It is now
 *       rejected, so the stored config is kept;</li>
 *   <li>the remaining shapes were no-ops upstream: a missing / mistyped /
 *       empty {@code data} list made {@code editQuests}/{@code createQuests}
 *       loop over nothing; a missing / mistyped / empty {@code questIDs} list
 *       made {@code deleteQuests}/{@code completeQuests} iterate nothing
 *       ({@code deleteQuests} still broadcast an empty id list, removing
 *       nothing); a non-compound element threw a {@code ClassCastException}
 *       before any quest was touched.</li>
 * </ul>
 *
 * <p>Upstream's {@code editQuests} read the entry id with {@code readId}
 * (not {@code tryReadId}), so an {@code EDIT} entry lacking id fields became
 * the {@code (0,0)} UUID and matched no quest. This codec treats an entry
 * with <em>neither</em> id field as {@link Entry#questId() null} (the CREATE
 * "generate a fresh id" shape) but rejects an entry that carries only one of
 * the two fields, because that is a truncated id rather than an omitted one.
 * Callers must decide how to treat a {@code null} id per action.</p>
 */
public final class QuestEditCodec {

    /** Upstream {@code TAG_ACTION}: the numeric action discriminator. */
    public static final String TAG_ACTION = "action";
    /** Upstream {@code TAG_QUEST_LIST}: the entry list for EDIT/CREATE. */
    public static final String TAG_QUEST_LIST = "data";
    /** Upstream {@code TAG_QUEST}: the quest config compound inside an entry. */
    public static final String TAG_QUEST_CONFIG = "config";
    /** Upstream {@code TAG_QUEST_IDS}: the id list for DELETE/COMPLETE. */
    public static final String TAG_QUEST_IDS = "questIDs";
    /** Upstream {@code TAG_COMPLETE}: the completion flag for COMPLETE. */
    public static final String TAG_COMPLETE = "state";

    private static final int TAG_BYTE = 1;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    /**
     * The two long fields {@code NbtUuid.UuidValueType.QUEST} writes for a
     * quest id. Repeated here only to tell "no id fields" (CREATE) apart from
     * "truncated id" (rejected) without widening {@code NbtUuid}'s API.
     */
    private static final String ID_HIGH_FIELD = "questIDHigh";
    private static final String ID_LOW_FIELD = "questIDLow";
    private static final String LINE_ID_HIGH_FIELD = "questLineIDHigh";
    private static final String LINE_ID_LOW_FIELD = "questLineIDLow";
    private static final String SOURCE_LINE = "sourceLine";
    private static final String TEMPLATE_ID_HIGH_FIELD = "questTemplateIDHigh";
    private static final String TEMPLATE_ID_LOW_FIELD = "questTemplateIDLow";

    private QuestEditCodec() {
        // static utility
    }

    /**
     * Serialises one client request to its wire representation.
     *
     * <p>Mirrors upstream's "nothing to send" rule: {@link Action#EDIT} and
     * {@link Action#CREATE} with no {@code entries} return
     * {@link Optional#empty()}, as do {@link Action#DELETE} and
     * {@link Action#COMPLETE} or {@link Action#SORT} with no {@code questIds}. A {@code null} payload
     * also returns empty.</p>
     *
     * <p>EDIT/CREATE write {@code "action"} and {@code "data"} only; DELETE/
     * COMPLETE write {@code "action"} and {@code "questIDs"} only, and
     * COMPLETE additionally writes {@code "state"} as a byte. SORT uses the ID list
     * and writes the target line UUID; CREATE writes the line UUID when supplied.
     * Entry configs are deep-copied into the output.</p>
     *
     * @param payload the request to serialise, may be null
     * @return the wire compound, or empty when there is nothing to send
     */
    public static Optional<NBTTagCompound> encode(QuestEditPayload payload) {
        if (payload == null) {
            return Optional.empty();
        }

        NBTTagCompound tag = new NBTTagCompound();
        Action action = payload.action();
        switch (action) {
            case EDIT:
            case CREATE: {
                if (payload.entries().isEmpty()) {
                    return Optional.empty();
                }
                tag.setInteger(TAG_ACTION, action.wireCode());
                tag.setTag(TAG_QUEST_LIST, writeEntries(payload.entries()));
                break;
            }
            case DELETE:
            case SORT:
            case MOVE:
            case COMPLETE: {
                if (payload.questIds().isEmpty()) {
                    return Optional.empty();
                }
                tag.setInteger(TAG_ACTION, action.wireCode());
                tag.setTag(TAG_QUEST_IDS, NbtUuid.UuidValueType.QUEST.writeIds(payload.questIds()));
                if (action == Action.COMPLETE) {
                    tag.setBoolean(TAG_COMPLETE, payload.complete());
                }
                break;
            }
            default: {
                return Optional.empty();
            }
        }
        if (payload.lineId() != null) {
            NbtUuid.UuidValueType.QUEST_LINE.writeId(payload.lineId(), tag);
        }
        if (action == Action.MOVE) {
            tag.setTag(SOURCE_LINE, NbtUuid.UuidValueType.QUEST_LINE.writeId(payload.sourceLineId()));
        }
        return Optional.of(tag);
    }

    /**
     * Deserialises a quest edit request from untrusted wire data, failing closed.
     *
     * <p>Returns {@link Optional#empty()} when:</p>
     * <ul>
     *   <li>{@code payload} is null;</li>
     *   <li>{@code "action"} is missing, non-numeric, or outside the known codes;</li>
     *   <li>for EDIT/CREATE, {@code "data"} is missing or not a list, any
     *       element is not a compound, or any present {@code "config"} is not
     *       a compound, or an element carries only one of the two id fields
     *       (a truncated id; an element with neither field decodes as a null
     *       id, which is the CREATE "assign a fresh id" shape);</li>
     *   <li>for DELETE/COMPLETE, {@code "questIDs"} is missing or not a list,
     *       any element is not a compound, or any element's
     *       {@code questIDHigh}/{@code questIDLow} is missing or not a long tag;</li>
     *   <li>for COMPLETE, {@code "state"} is missing or not a byte tag;</li>
     *   <li>for SORT, the ID list or line UUID is invalid, or CREATE supplies a malformed line UUID.</li>
     * </ul>
     *
     * <p>Empty {@code "data"} / {@code "questIDs"} lists are accepted and
     * decode to empty lists, matching upstream (which loops over nothing).
     * Unknown extra keys are <em>ignored</em> so the protocol can evolve.
     * This method never throws for malformed input and never mutates
     * {@code payload}; the returned object owns deep copies of every config,
     * so mutating {@code payload} afterwards does not change the result.</p>
     *
     * @param payload the raw wire compound, may be null
     * @return the decoded payload, or empty for malformed input
     */
    public static Optional<QuestEditPayload> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }

        int actionTagId = NbtCompat.getTagId(payload, TAG_ACTION);
        if (!isNumeric(actionTagId)) {
            return Optional.empty();
        }
        double actionCode = NbtNumbers.readAsDouble(payload.getTag(TAG_ACTION));
        if (actionCode != (int) actionCode) {
            return Optional.empty();
        }
        Action action = Action.fromWireCode((int) actionCode).orElse(null);
        if (action == null) {
            return Optional.empty();
        }

        UUID lineId = null;
        if (action == Action.SORT || action == Action.MOVE || (action == Action.CREATE
                && (payload.hasKey(LINE_ID_HIGH_FIELD) || payload.hasKey(LINE_ID_LOW_FIELD)))) {
            lineId = NbtUuid.UuidValueType.QUEST_LINE.tryReadLongId(payload).orElse(null);
            if (lineId == null) return Optional.empty();
        }
        UUID targetLine = lineId;
        switch (action) {
            case EDIT:
            case CREATE: {
                Optional<List<Entry>> entries = readEntries(payload, action);
                return entries.map(list -> new QuestEditPayload(action, list, List.of(), false, targetLine));
            }
            case DELETE:
            case SORT: {
                Optional<List<UUID>> ids = readQuestIds(payload);
                return ids.map(list -> new QuestEditPayload(action, List.of(), list, false, targetLine));
            }
            case MOVE: {
                if (NbtCompat.getTagId(payload, SOURCE_LINE) != TAG_COMPOUND) return Optional.empty();
                UUID source = NbtUuid.UuidValueType.QUEST_LINE.tryReadLongId(payload.getCompoundTag(SOURCE_LINE)).orElse(null);
                if (source == null || source.equals(targetLine)) return Optional.empty();
                return readQuestIds(payload).map(ids -> QuestEditPayload.move(source, targetLine, ids));
            }
            case COMPLETE: {
                if (NbtCompat.getTagId(payload, TAG_COMPLETE) != TAG_BYTE) {
                    return Optional.empty();
                }
                Optional<List<UUID>> ids = readQuestIds(payload);
                return ids.map(list -> new QuestEditPayload(
                        action, List.of(), list, payload.getBoolean(TAG_COMPLETE)));
            }
            default: {
                return Optional.empty();
            }
        }
    }

    /**
     * Builds the upstream entry list: one compound per entry, carrying the
     * id fields when the id is known and a copied {@code "config"} when present.
     */
    private static NBTTagList writeEntries(List<Entry> entries) {
        NBTTagList list = new NBTTagList();
        for (Entry entry : entries) {
            NBTTagCompound entryTag = new NBTTagCompound();
            if (entry.questId() != null) {
                NbtUuid.UuidValueType.QUEST.writeId(entry.questId(), entryTag);
            }
            NBTTagCompound config = entry.config();
            if (config != null) {
                entryTag.setTag(TAG_QUEST_CONFIG, config);
            }
            NbtUuid.UuidValueType.QUEST_TEMPLATE.tryWriteId(entry.templateId(), entryTag);
            list.appendTag(entryTag);
        }
        return list;
    }

    /**
     * Strictly reads the {@code "data"} list; empty when the key is missing,
     * is not a list, contains a non-compound element, carries a non-compound
     * config, or carries a truncated id (only one of the two id fields).
     */
    private static Optional<List<Entry>> readEntries(NBTTagCompound payload, Action action) {
        if (NbtCompat.getTagId(payload, TAG_QUEST_LIST) != TAG_LIST) {
            return Optional.empty();
        }
        NBTTagList list = payload.getTagList(TAG_QUEST_LIST);
        int count = list.tagCount();
        List<Entry> result = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            NBTBase element = list.tagAt(index);
            if (element.getId() != TAG_COMPOUND) {
                return Optional.empty();
            }
            NBTTagCompound entry = (NBTTagCompound) element;
            // An entry with no id fields at all is the CREATE "assign a new id"
            // shape; an entry carrying only one field is a truncated id, not an
            // omitted one, so it is rejected instead of silently becoming null.
            boolean noIdFields = NbtCompat.getTagId(entry, ID_HIGH_FIELD) == 0
                    && NbtCompat.getTagId(entry, ID_LOW_FIELD) == 0;
            UUID questId;
            if (noIdFields) {
                questId = null;
            } else {
                Optional<UUID> parsed = NbtUuid.UuidValueType.QUEST.tryReadLongId(entry);
                if (parsed.isEmpty()) {
                    return Optional.empty();
                }
                questId = parsed.get();
            }
            int configTagId = NbtCompat.getTagId(entry, TAG_QUEST_CONFIG);
            if (configTagId != 0 && configTagId != TAG_COMPOUND) {
                return Optional.empty();
            }
            NBTTagCompound config = configTagId == TAG_COMPOUND
                    ? (NBTTagCompound) entry.getTag(TAG_QUEST_CONFIG)
                    : null;
            if (entry.hasKey(TEMPLATE_ID_HIGH_FIELD) || entry.hasKey(TEMPLATE_ID_LOW_FIELD)) {
                UUID template = NbtUuid.UuidValueType.QUEST_TEMPLATE.tryReadLongId(entry).orElse(null);
                if (action != Action.CREATE || questId == null || config != null || template == null) {
                    return Optional.empty();
                }
                result.add(Entry.copy(questId, template));
            } else {
                result.add(new Entry(questId, config));
            }
        }
        return Optional.of(result);
    }

    /**
     * Strictly reads the {@code "questIDs"} list; empty when the key is
     * missing, is not a list, or any element is not a compound carrying two
     * long id fields.
     */
    private static Optional<List<UUID>> readQuestIds(NBTTagCompound payload) {
        if (NbtCompat.getTagId(payload, TAG_QUEST_IDS) != TAG_LIST) {
            return Optional.empty();
        }
        NBTTagList list = payload.getTagList(TAG_QUEST_IDS);
        int count = list.tagCount();
        List<UUID> result = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            NBTBase element = list.tagAt(index);
            if (element.getId() != TAG_COMPOUND) {
                return Optional.empty();
            }
            Optional<UUID> id = NbtUuid.UuidValueType.QUEST.tryReadLongId((NBTTagCompound) element);
            if (id.isEmpty()) {
                return Optional.empty();
            }
            result.add(id.get());
        }
        return Optional.of(result);
    }

    private static boolean isNumeric(int tagId) {
        return tagId >= TAG_BYTE && tagId <= 6;
    }
}
