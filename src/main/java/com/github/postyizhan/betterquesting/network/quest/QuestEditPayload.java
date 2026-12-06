package com.github.postyizhan.betterquesting.network.quest;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditEntry;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * An immutable value object representing one quest edit wire message
 * (the message type handled by upstream {@code NetQuestEdit} on channel
 * {@code betterquesting:quest_edit}).
 *
 * <p>Field availability depends on the {@link Action}:</p>
 * <ul>
 *   <li>{@code entries} are meaningful only for {@link Action#EDIT} and
 *       {@link Action#CREATE};</li>
 *   <li>{@code questIds} are meaningful only for {@link Action#DELETE} and
 *       {@link Action#COMPLETE} and {@link Action#SORT};</li>
 *   <li>{@code lineId} selects the line for {@link Action#SORT} and may place
 *       a batch of new quests in one line for {@link Action#CREATE};</li>
 *   <li>{@code complete} is meaningful only for {@link Action#COMPLETE}.</li>
 * </ul>
 *
 * <p>Invariants: {@code entries} and {@code questIds} are never {@code null}
 * and are unmodifiable lists free of {@code null} elements. Every
 * {@link Entry} owns a deep copy of its config, so the payload never shares
 * NBT state with its caller.</p>
 *
 * <p>Note on equality: {@code equals}/{@code hashCode} are deliberately not
 * implemented. The embedded {@link NBTTagCompound} is mutable, so
 * value-based comparison would be misleading (two payloads could be equal
 * one moment and unequal the next). Identity comparison is the only
 * supported semantics.</p>
 */
public final class QuestEditPayload {

    private final Action action;
    private final List<Entry> entries;
    private final List<UUID> questIds;
    private final boolean complete;
    private final UUID lineId;
    private final UUID sourceLineId;

    /**
     * Normalizes the action-dependent fields so the
     * documented invariants hold for every instance, and defensively copies
     * the lists so the payload owns its state.
     *
     * <p>Normalization is silent on purpose: a network decoder or platform
     * caller that fills a field the action does not use is a harmless
     * redundancy, not a protocol error. Concretely, for an action that does
     * not carry entries they are replaced with an empty list, for an action
     * that does not carry ids they are replaced with an empty list, and
     * {@code complete} becomes {@code false} for anything but
     * {@link Action#COMPLETE}. {@code encode} would ignore those fields
     * anyway; normalizing keeps {@link #entries()}, {@link #questIds()} and
     * {@link #complete()} honest.</p>
     *
     * @param action   the action, never null
     * @param entries  the edit/create entries; validated and copied only for
     *                 {@link Action#EDIT}/{@link Action#CREATE}, ignored
     *                 (even when {@code null}) for the other actions
     * @param questIds the delete/complete/sort target ids; validated and copied only
     *                 for {@link Action#DELETE}/{@link Action#COMPLETE}/{@link Action#SORT}, ignored
     *                 (even when {@code null}) for the other actions
     * @param complete the completion flag, meaningful only for {@link Action#COMPLETE}
     * @throws NullPointerException if {@code action} is null, or if a list the
     *                              action actually uses is null or contains a null element
     */
    public QuestEditPayload(Action action, List<Entry> entries, List<UUID> questIds, boolean complete) {
        this(action, entries, questIds, complete, null);
    }

    public QuestEditPayload(Action action, List<Entry> entries, List<UUID> questIds, boolean complete, UUID lineId) {
        this(action, entries, questIds, complete, lineId, null);
    }

    private QuestEditPayload(Action action, List<Entry> entries, List<UUID> questIds, boolean complete, UUID lineId,
                             UUID sourceLineId) {
        this.action = Objects.requireNonNull(action, "action");
        boolean usesEntries = action == Action.EDIT || action == Action.CREATE;
        boolean usesIds = action == Action.DELETE || action == Action.COMPLETE || action == Action.SORT || action == Action.MOVE;
        this.entries = List.copyOf(
                usesEntries ? Objects.requireNonNull(entries, "entries") : List.<Entry>of());
        if (action != Action.CREATE && this.entries.stream().anyMatch(entry -> entry.templateId() != null)) {
            throw new IllegalArgumentException("Only CREATE can use a quest template");
        }
        this.questIds = List.copyOf(
                usesIds ? Objects.requireNonNull(questIds, "questIds") : List.<UUID>of());
        this.complete = action == Action.COMPLETE && complete;
        this.lineId = switch (action) {
            case CREATE -> lineId;
            case SORT, MOVE -> Objects.requireNonNull(lineId, "lineId");
            default -> null;
        };
        this.sourceLineId = action == Action.MOVE ? Objects.requireNonNull(sourceLineId, "sourceLineId") : null;
    }

    public static QuestEditPayload move(UUID source, UUID destination, List<UUID> quests) {
        if (source.equals(destination)) throw new IllegalArgumentException("Quest move requires a different line");
        return new QuestEditPayload(Action.MOVE, List.of(), quests, false, destination, source);
    }

    /** Creates a text-only property patch. A null field keeps the stored value. */
    public static QuestEditPayload editText(UUID quest, String title, String description) {
        return editEntries(quest, title, description, null, null);
    }

    /** Builds a quest patch. A null table keeps the stored table, while an empty one removes its entries. */
    public static QuestEditPayload editEntries(UUID quest, String title, String description,
                                                List<QuestEditEntry> tasks, List<QuestEditEntry> rewards) {
        NBTTagCompound config = textConfig(title, description);
        if (tasks != null) config.setTag("tasks", QuestEditEntry.writeTable(tasks, false));
        if (rewards != null) config.setTag("rewards", QuestEditEntry.writeTable(rewards, true));
        return new QuestEditPayload(Action.EDIT, List.of(new Entry(quest, config)), List.of(), false);
    }

    public static Entry newQuest(UUID quest, String title) {
        return new Entry(quest, textConfig(title, ""));
    }

    /** Replaces the prerequisite list while retaining the types of existing links. */
    public static Entry prerequisites(UUID quest, Map<UUID, RequirementType> parents) {
        NBTTagCompound config = new NBTTagCompound();
        NBTTagList requirements = new NBTTagList();
        parents.forEach((id, type) -> {
            NBTTagCompound tag = UuidValueType.QUEST.writeId(id);
            tag.setByte("type", type.id());
            requirements.appendTag(tag);
        });
        config.setTag("preRequisites", requirements);
        return new Entry(quest, config);
    }

    private static NBTTagCompound textConfig(String title, String description) {
        NBTTagCompound config = new NBTTagCompound();
        NBTTagCompound properties = new NBTTagCompound();
        NBTTagCompound values = new NBTTagCompound();
        if (title != null) values.setTag(NativeProps.NAME.getKey().getPath(), NativeProps.NAME.writeValue(title));
        if (description != null) values.setTag(NativeProps.DESC.getKey().getPath(), NativeProps.DESC.writeValue(description));
        properties.setTag(NativeProps.NAME.getKey().getDomain(), values);
        config.setTag("properties", properties);
        return config;
    }

    /**
     * @return the requested action, never null
     */
    public Action action() {
        return action;
    }

    /**
     * @return the edit/create entries, never null (empty when not applicable)
     */
    public List<Entry> entries() {
        return entries;
    }

    /**
     * @return the delete/complete/sort target ids, never null (empty when not applicable)
     */
    public List<UUID> questIds() {
        return questIds;
    }

    /**
     * @return the completion flag; {@code false} for every action other than
     * {@link Action#COMPLETE}
     */
    public boolean complete() {
        return complete;
    }

    public UUID lineId() {
        return lineId;
    }

    public UUID sourceLineId() {
        return sourceLineId;
    }

    /**
     * The original four wire codes followed by the port's line-scoped actions.
     */
    public enum Action {
        EDIT(0),
        DELETE(1),
        COMPLETE(2),
        CREATE(3),
        SORT(4),
        MOVE(5);

        private final int wireCode;

        Action(int wireCode) {
            this.wireCode = wireCode;
        }

        /**
         * @return the integer written to the {@code "action"} tag
         */
        public int wireCode() {
            return wireCode;
        }

        /**
         * @param code the raw {@code "action"} value
         * @return the matching action, or empty for an unknown code
         */
        public static Optional<Action> fromWireCode(int code) {
            for (Action action : values()) {
                if (action.wireCode == code) {
                    return Optional.of(action);
                }
            }
            return Optional.empty();
        }
    }

    /**
     * One quest edit/create entry: a quest id plus an optional quest config.
     *
     * <p>{@code questId} may be {@code null} (upstream {@code tryReadId}
     * failure lets the server generate a fresh id for {@link Action#CREATE}).
     * {@code config} may be {@code null} and is defensively copied when
     * present.</p>
     */
    public static final class Entry {
        private final UUID questId;
        private final NBTTagCompound config;
        private final UUID templateId;

        /**
         * @param questId the quest id, may be null
         * @param config  the quest config, may be null (copied when non-null)
         */
        public Entry(UUID questId, NBTTagCompound config) {
            this(questId, config, null);
        }

        private Entry(UUID questId, NBTTagCompound config, UUID templateId) {
            this.questId = questId;
            this.config = config == null ? null : (NBTTagCompound) config.copy();
            this.templateId = templateId;
        }

        /** The server takes the definition from this existing quest at the requested revision. */
        public static Entry copy(UUID questId, UUID templateId) {
            return new Entry(Objects.requireNonNull(questId), null, Objects.requireNonNull(templateId));
        }

        public UUID templateId() {
            return templateId;
        }

        /**
         * @return the quest id, or {@code null} when the entry carries none
         */
        public UUID questId() {
            return questId;
        }

        /**
         * Returns a deep copy of the quest config so callers cannot mutate
         * this entry's internal state.
         *
         * @return a copy of the config compound, or {@code null} when absent
         */
        public NBTTagCompound config() {
            return config == null ? null : (NBTTagCompound) config.copy();
        }
    }
}
