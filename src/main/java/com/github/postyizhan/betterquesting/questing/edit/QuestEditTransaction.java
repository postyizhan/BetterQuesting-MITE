package com.github.postyizhan.betterquesting.questing.edit;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditValidation.EntryUpdate;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/** Stages definition edits on the server thread with copy-on-write quest and line entries. */
public final class QuestEditTransaction {
    private final QuestDatabase quests;
    private final QuestLineDatabase lines;
    private final List<UUID> createdIds = new ArrayList<>();
    private final Set<UUID> affectedProgressPlayers = new HashSet<>();
    private final List<EntryUpdate> entryUpdates = new ArrayList<>();

    private QuestEditTransaction(QuestDatabase quests, QuestLineDatabase lines) {
        this.quests = quests.copyForDefinitionEdit();
        this.lines = lines.copyForDefinitionEdit();
    }

    /** The save callback uses the existing world writer while the publication locks are held. */
    public static List<UUID> apply(QuestDatabase liveQuests, QuestLineDatabase liveLines,
        QuestEditPayload edit, Save save) throws Rejected, IOException {
        return apply(liveQuests, liveLines, working -> working.dispatch(edit), save);
    }

    public static List<UUID> apply(QuestDatabase liveQuests, QuestLineDatabase liveLines,
        QuestLineEditRequest edit, Save save) throws Rejected, IOException {
        return apply(liveQuests, liveLines, working -> working.dispatchLine(edit), save);
    }

    private static List<UUID> apply(QuestDatabase liveQuests, QuestLineDatabase liveLines,
        Stage stage, Save save) throws Rejected, IOException {
        QuestEditTransaction working;
        List<UUID> createdIds;
        synchronized (liveQuests) {
            synchronized (liveLines) {
                working = new QuestEditTransaction(liveQuests, liveLines);
                stage.prepare(working);
                createdIds = List.copyOf(working.createdIds);
                QuestEditTransaction previous = new QuestEditTransaction(liveQuests, liveLines);
                int attemptedUpdates = 0;
                boolean publishing = false;
                try {
                    for (EntryUpdate update : working.entryUpdates) {
                        attemptedUpdates++;
                        update.apply();
                    }
                    publishing = true;
                    working.publish(liveQuests, liveLines);
                    save.write();
                } catch (Rejected | IOException | RuntimeException | Error failure) {
                    for (int i = attemptedUpdates - 1; i >= 0; i--) {
                        try {
                            working.entryUpdates.get(i).restore();
                        } catch (RuntimeException | Error restoreFailure) {
                            failure.addSuppressed(restoreFailure);
                        }
                    }
                    if (publishing) previous.publish(liveQuests, liveLines);
                    throw failure;
                }
            }
        }
        liveQuests.markDefinitionProgressDirty(working.affectedProgressPlayers);
        return createdIds;
    }

    private void dispatch(QuestEditPayload edit) throws Rejected {
        switch (edit.action()) {
            case CREATE -> changeDefinitions(edit.entries(), true, edit.lineId());
            case EDIT -> changeDefinitions(edit.entries(), false, null);
            case DELETE -> delete(edit.questIds());
            case SORT -> sort(edit.lineId(), edit.questIds());
            case MOVE -> move(edit.sourceLineId(), edit.lineId(), edit.questIds());
            case COMPLETE -> throw new Rejected(Reason.UNSUPPORTED_ACTION);
        }
    }

    private void dispatchLine(QuestLineEditRequest edit) throws Rejected {
        switch (edit.action()) {
            case CREATE -> createLine(edit);
            case RENAME -> {
                QuestLine line = copyLine(edit.lineId());
                if (!EditFieldLimits.validLineName(edit.name())) throw new Rejected(Reason.INVALID_LINE_NAME);
                line.setProperty(NativeProps.NAME, edit.name());
                if (edit.iconId() != null) setLineIcon(line, edit.iconId(), true);
            }
            case DELETE -> {
                IQuestLine line = lines.get(edit.lineId());
                if (line == null) throw new Rejected(Reason.UNKNOWN_LINE);
                if (!line.isEmpty()) throw new Rejected(Reason.LINE_NOT_EMPTY);
                var order = lines.getOrderedEntries();
                order.removeIf(entry -> entry.getKey().equals(edit.lineId()));
                lines.setOrderedEntries(order);
            }
            case MOVE -> {
                if (lines.get(edit.lineId()) == null) throw new Rejected(Reason.UNKNOWN_LINE);
                var order = lines.getOrderedEntries();
                if (edit.index() < 0 || edit.index() >= order.size()) throw new Rejected(Reason.INVALID_LINE_ORDER);
                var moving = order.stream().filter(entry -> entry.getKey().equals(edit.lineId())).findFirst().orElseThrow();
                order.remove(moving);
                order.add(edit.index(), moving);
                lines.setOrderedEntries(order);
            }
        }
    }

    private void createLine(QuestLineEditRequest edit) throws Rejected {
        if (!EditFieldLimits.validLineName(edit.name())) throw new Rejected(Reason.INVALID_LINE_NAME);
        QuestLine line = new QuestLine();
        setLineIcon(line, edit.iconId(), edit.hasDetails());
        if (edit.hasDetails()) {
            if (!EditFieldLimits.validLineDescription(edit.description())) throw new Rejected(Reason.INVALID_LINE_DESCRIPTION);
            line.setProperty(NativeProps.DESC, edit.description());
        }
        var order = lines.getOrderedEntries();
        if (order.size() >= LoginChapterSnapshot.MAX_CHAPTERS) throw new Rejected(Reason.TOO_MANY_LINES);
        if (edit.index() < 0 || edit.index() > order.size()) throw new Rejected(Reason.INVALID_LINE_ORDER);
        UUID id = lines.generateKey();
        line.setProperty(NativeProps.NAME, edit.name());
        order.add(edit.index(), Map.entry(id, line));
        lines.setOrderedEntries(order);
        createdIds.add(id);
    }

    private static void setLineIcon(QuestLine line, String icon, boolean optional) throws Rejected {
        if (!(optional && icon.isEmpty()) && !EditFieldLimits.validLineIcon(icon)) {
            throw new Rejected(Reason.INVALID_LINE_ICON);
        }
        line.setProperty(QuestLine.ICON_ID, icon);
    }

    private void changeDefinitions(List<QuestEditPayload.Entry> entries, boolean create, UUID lineId)
        throws Rejected {
        if (entries.isEmpty()) throw new Rejected(Reason.EMPTY_EDIT);
        QuestLine line = lineId == null ? null : copyLine(lineId);
        Set<UUID> editedIds = new HashSet<>();
        Set<UUID> changedRequirements = new HashSet<>();
        for (QuestEditPayload.Entry entry : entries) {
            UUID id = entry.questId();
            if (id == null && create) id = quests.generateKey();
            if (id == null) throw new Rejected(Reason.UNKNOWN_QUEST);
            if (!editedIds.add(id)) throw new Rejected(Reason.DUPLICATE_QUEST);

            QuestInstance edited;
            if (create) {
                if (quests.containsKey(id) || quests.isQuestRetired(id)) throw new Rejected(Reason.DUPLICATE_QUEST);
                IQuest template = entry.templateId() == null ? null : quests.get(entry.templateId());
                if (entry.templateId() != null && template == null) throw new Rejected(Reason.UNKNOWN_QUEST);
                edited = (QuestInstance) quests.createNew(id);
                if (template != null) {
                    NBTTagCompound definition = (NBTTagCompound) template.writeToNBT(new NBTTagCompound()).copy();
                    definition.removeTag("preRequisites");
                    edited.readFromNBT(definition);
                }
                createdIds.add(id);
                if (line != null && !line.containsKey(id)) line.createNew(id);
            } else {
                edited = requireQuest(id);
            }
            NBTTagCompound config = entry.config();
            if (config != null) {
                // A new quest owns its entries, even when copied from a template. Apply those definitions now
                // so a later quest in this batch can use it as a template.
                List<EntryUpdate> updates = create ? new ArrayList<>() : entryUpdates;
                edited = QuestEditValidation.applyConfig(edited, config, updates, affectedProgressPlayers);
                if (create) for (EntryUpdate update : updates) update.apply();
                quests.put(id, edited);
                if (config.hasKey("preRequisites")) changedRequirements.add(id);
            } else if (!create) {
                throw new Rejected(Reason.INVALID_FIELD);
            }
        }
        if (!changedRequirements.isEmpty()) validateRequirements(changedRequirements);
    }

    private void delete(List<UUID> ids) throws Rejected {
        Set<UUID> removing = requireKnownQuests(ids);
        for (UUID id : removing) {
            if (quests.get(id) instanceof QuestInstance quest) quest.getUsersWithProgressData(affectedProgressPlayers);
            quests.retireQuest(id);
        }
        for (Map.Entry<UUID, IQuest> entry : quests.entrySet()) {
            IQuest quest = entry.getValue();
            if (quest == null || Collections.disjoint(quest.getRequirements(), removing)) continue;
            copyQuest(entry.getKey()).setRequirements(quest.getRequirements().stream()
                .filter(parent -> !removing.contains(parent)).toList());
        }
        for (Map.Entry<UUID, IQuestLine> entry : lines.entrySet()) {
            IQuestLine line = entry.getValue();
            if (line != null && !Collections.disjoint(line.keySet(), removing)) {
                QuestLine copy = copyLine(entry.getKey());
                removing.forEach(copy::remove);
            }
        }
    }

    private void sort(UUID lineId, List<UUID> ids) throws Rejected {
        Set<UUID> ordered = requireKnownQuests(ids);
        QuestLine line = copyLine(lineId);
        if (!line.keySet().containsAll(ordered)) throw new Rejected(Reason.CROSS_LINE);
        if (line.size() != ordered.size()) throw new Rejected(Reason.INCOMPLETE_ORDER);
        line.setQuestOrder(ids);
    }

    private void move(UUID sourceId, UUID destinationId, List<UUID> ids) throws Rejected {
        Set<UUID> moving = requireKnownQuests(ids);
        QuestLine source = copyLine(sourceId);
        QuestLine destination = copyLine(destinationId);
        if (!source.keySet().containsAll(moving)) throw new Rejected(Reason.CROSS_LINE);
        var order = new ArrayList<>(destination.orderedEntries().map(Map.Entry::getKey).toList());
        for (UUID id : ids) {
            var entry = source.remove(id);
            if (!destination.containsKey(id)) {
                destination.put(id, entry);
                order.add(id);
            }
        }
        if (order.size() > LoginChapterSnapshot.MAX_NODES_PER_CHAPTER) throw new Rejected(Reason.INVALID_FIELD);
        destination.setQuestOrder(order);

        Map<UUID, Set<UUID>> membership = new HashMap<>();
        lines.forEach((id, line) -> {
            if (line != null) membership.put(id, line.keySet());
        });
        Map<UUID, Set<UUID>> prerequisites = new HashMap<>();
        quests.forEach((id, quest) -> {
            if (quest != null) prerequisites.put(id, quest.getRequirements());
        });
        for (var cut : QuestMoveRequirements.disconnected(moving, membership, prerequisites).entrySet()) {
            var retained = prerequisites.get(cut.getKey()).stream().filter(id -> !cut.getValue().contains(id)).toList();
            copyQuest(cut.getKey()).setRequirements(retained);
        }
    }

    private Set<UUID> requireKnownQuests(List<UUID> ids) throws Rejected {
        if (ids.isEmpty()) throw new Rejected(Reason.EMPTY_EDIT);
        Set<UUID> unique = new HashSet<>();
        for (UUID id : ids) {
            if (quests.get(id) == null) throw new Rejected(Reason.UNKNOWN_QUEST);
            if (!unique.add(id)) throw new Rejected(Reason.DUPLICATE_QUEST);
        }
        return unique;
    }

    private QuestInstance copyQuest(UUID id) throws Rejected {
        QuestInstance copy = requireQuest(id).copyForDefinitionEdit();
        quests.put(id, copy);
        return copy;
    }

    private QuestInstance requireQuest(UUID id) throws Rejected {
        IQuest quest = quests.get(id);
        if (quest == null) throw new Rejected(Reason.UNKNOWN_QUEST);
        if (!(quest instanceof QuestInstance instance)) throw new Rejected(Reason.INVALID_FIELD);
        return instance;
    }

    private QuestLine copyLine(UUID id) throws Rejected {
        if (!(lines.get(id) instanceof QuestLine line)) throw new Rejected(Reason.UNKNOWN_LINE);
        QuestLine copy = line.copyForDefinitionEdit();
        lines.put(id, copy);
        return copy;
    }

    private void validateRequirements(Set<UUID> editedIds) throws Rejected {
        Map<UUID, Set<UUID>> membership = new HashMap<>();
        lines.forEach((lineId, line) -> {
            if (line != null) {
                line.keySet().forEach(id -> membership.computeIfAbsent(id, key -> new HashSet<>()).add(lineId));
            }
        });
        for (UUID id : editedIds) {
            Set<UUID> childLines = membership.getOrDefault(id, Set.of());
            for (UUID parent : quests.get(id).getRequirements()) {
                if (quests.get(parent) == null) throw new Rejected(Reason.UNKNOWN_QUEST);
                Set<UUID> parentLines = membership.getOrDefault(parent, Set.of());
                if ((!childLines.isEmpty() || !parentLines.isEmpty()) && Collections.disjoint(childLines, parentLines)) {
                    throw new Rejected(Reason.CROSS_LINE);
                }
            }
        }
        requireAcyclic(editedIds);
    }

    private void requireAcyclic(Set<UUID> roots) throws Rejected {
        Set<UUID> checked = new HashSet<>();
        Set<UUID> active = new HashSet<>();
        Deque<Visit> path = new ArrayDeque<>();
        for (UUID root : roots) {
            if (checked.contains(root)) continue;
            active.add(root);
            path.push(new Visit(root, quests.get(root).getRequirements().iterator()));
            while (!path.isEmpty()) {
                Visit visit = path.peek();
                if (!visit.parents().hasNext()) {
                    path.pop();
                    active.remove(visit.id());
                    checked.add(visit.id());
                    continue;
                }
                UUID parent = visit.parents().next();
                IQuest quest = quests.get(parent);
                if (quest == null || checked.contains(parent)) continue;
                if (!active.add(parent)) throw new Rejected(Reason.CYCLIC_REQUIREMENTS);
                path.push(new Visit(parent, quest.getRequirements().iterator()));
            }
        }
    }

    private void publish(QuestDatabase liveQuests, QuestLineDatabase liveLines) {
        liveQuests.replaceDefinitions(quests);
        liveLines.replaceDefinitions(lines);
    }

    private record Visit(UUID id, Iterator<UUID> parents) {}

    @FunctionalInterface
    private interface Stage {
        void prepare(QuestEditTransaction working) throws Rejected;
    }

    @FunctionalInterface
    public interface Save {
        void write() throws IOException;
    }

    public enum Reason {
        EMPTY_EDIT("The edit contains no quests."),
        UNKNOWN_QUEST("The edit refers to an unknown quest ID."),
        DUPLICATE_QUEST("The edit contains a duplicate or already used quest ID."),
        UNKNOWN_LINE("The edit refers to an unknown quest line."),
        CROSS_LINE("The edit refers to a quest outside its quest line."),
        INCOMPLETE_ORDER("The sort must include every quest in the line exactly once."),
        CYCLIC_REQUIREMENTS("The edit would create a quest prerequisite cycle."),
        INVALID_FIELD("A quest field is unsupported, has an invalid type, or exceeds its limit."),
        UNSUPPORTED_ACTION("This channel does not edit player completion."),
        STALE_REVISION("The quest database has changed. Refresh it and try again."),
        DATABASE_UNAVAILABLE("The quest database is unavailable for editing."),
        LINE_NOT_EMPTY("Only an empty quest line can be deleted."),
        INVALID_LINE_NAME("Enter a valid quest line name of at most 128 characters."),
        INVALID_LINE_ICON("Enter an item identifier such as minecraft:book."),
        INVALID_LINE_DESCRIPTION("Enter a valid quest line description of at most 4096 characters."),
        INVALID_LINE_ORDER("The quest line position is out of range."),
        TOO_MANY_LINES("The quest database has reached its quest line limit."),
        MALFORMED_REQUEST("The quest line request is malformed."),
        NOT_LOGGED_IN("Quest line editing requires your current logged-in connection."),
        OPERATION_UNAVAILABLE("The quest line edit could not be reserved."),
        SAVE_FAILED("The quest line edit could not be saved."),
        CATALOG_UNAVAILABLE("The quest line list could not be loaded.");

        private final String message;

        Reason(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }
    }

    public static final class Rejected extends Exception {
        private final Reason reason;

        public Rejected(Reason reason) {
            super(reason.message());
            this.reason = reason;
        }

        public Reason reason() {
            return reason;
        }
    }
}
