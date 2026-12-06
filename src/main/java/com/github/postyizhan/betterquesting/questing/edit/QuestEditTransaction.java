package com.github.postyizhan.betterquesting.questing.edit;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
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
    private final Set<UUID> removedUsers = new HashSet<>();

    private QuestEditTransaction(QuestDatabase quests, QuestLineDatabase lines) {
        this.quests = quests.copyForDefinitionEdit();
        this.lines = lines.copyForDefinitionEdit();
    }

    /** The save callback uses the existing world writer while the publication locks are held. */
    public static List<UUID> apply(QuestDatabase liveQuests, QuestLineDatabase liveLines,
        QuestEditPayload edit, Save save) throws Rejected, IOException {
        QuestEditTransaction working;
        List<UUID> createdIds;
        synchronized (liveQuests) {
            synchronized (liveLines) {
                working = new QuestEditTransaction(liveQuests, liveLines);
                working.dispatch(edit);
                createdIds = List.copyOf(working.createdIds);
                QuestEditTransaction previous = new QuestEditTransaction(liveQuests, liveLines);
                try {
                    working.publish(liveQuests, liveLines);
                    save.write();
                } catch (IOException | RuntimeException | Error failure) {
                    previous.publish(liveQuests, liveLines);
                    throw failure;
                }
            }
        }
        liveQuests.markDefinitionRemovalsDirty(working.removedUsers);
        return createdIds;
    }

    private void dispatch(QuestEditPayload edit) throws Rejected {
        switch (edit.action()) {
            case CREATE -> changeDefinitions(edit.entries(), true, edit.lineId());
            case EDIT -> changeDefinitions(edit.entries(), false, null);
            case DELETE -> delete(edit.questIds());
            case SORT -> sort(edit.lineId(), edit.questIds());
            case COMPLETE -> throw new Rejected(Reason.UNSUPPORTED_ACTION);
        }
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
                edited = copyQuest(id);
            }
            NBTTagCompound config = entry.config();
            if (config != null) {
                QuestEditValidation.applyConfig(edited, config);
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
            if (quests.get(id) instanceof QuestInstance quest) quest.getUsersWithCompletionData(removedUsers);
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
        IQuest quest = quests.get(id);
        if (quest == null) throw new Rejected(Reason.UNKNOWN_QUEST);
        if (!(quest instanceof QuestInstance instance)) throw new Rejected(Reason.INVALID_FIELD);
        QuestInstance copy = instance.copyForDefinitionEdit();
        quests.put(id, copy);
        return copy;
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
        DATABASE_UNAVAILABLE("The quest database is unavailable for editing.");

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
