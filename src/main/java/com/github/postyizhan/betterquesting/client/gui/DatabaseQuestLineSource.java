package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Reads the host's databases using the same lock order as definition edits and persistence. */
public final class DatabaseQuestLineSource implements QuestLineSource {
    private final QuestDatabase quests;
    private final QuestLineDatabase chapters;
    private final UUID viewer;

    public DatabaseQuestLineSource(QuestDatabase quests, QuestLineDatabase chapters, UUID viewer) {
        this.quests = quests;
        this.chapters = chapters;
        this.viewer = viewer;
    }

    @Override
    public Optional<QuestDetail> detail(UUID id) {
        synchronized (quests) {
            return Optional.ofNullable(quests.get(id)).map(QuestDetail::capture);
        }
    }

    @Override
    public Optional<Line> load() {
        synchronized (quests) {
            synchronized (chapters) {
                Line empty = null;
                // Ordering can fill in missing indices. Keep those changes off the live database.
                for (var entry : chapters.copyForDefinitionEdit().getOrderedEntries()) {
                    IQuestLine chapter = entry.getValue();
                    if (chapter != null) {
                        Line line = capture(chapter.getProperty(NativeProps.NAME), entry.getKey(), chapter.keySet());
                        if (!line.requirements().isEmpty()) {
                            if (chapter instanceof QuestLine concrete && line.order().stream().anyMatch(concrete::hasExplicitOrder)) {
                                return Optional.of(new Line(line.name(), line.requirements(), line.completed(), line.id(),
                                    concrete.orderedEntries().map(Map.Entry::getKey)
                                        .filter(line.requirements()::containsKey).toList()));
                            }
                            return Optional.of(line);
                        }
                        if (empty == null) empty = line;
                    }
                }
                if (empty != null && quests.isEmpty()) return Optional.of(empty);
                Line all = capture(ALL_QUESTS_TITLE, null, quests.keySet());
                return all.requirements().isEmpty() ? Optional.empty() : Optional.of(all);
            }
        }
    }

    private Line capture(String name, UUID lineId, Set<UUID> members) {
        Map<UUID, List<UUID>> graph = new HashMap<>();
        Set<UUID> completed = new HashSet<>();
        for (UUID id : members) {
            IQuest quest = quests.get(id);
            if (quest != null) {
                graph.put(id, List.copyOf(quest.getRequirements()));
                if (viewer != null && quest.isComplete(viewer)) {
                    completed.add(id);
                }
            }
        }
        return new Line(name, graph, completed, lineId);
    }
}
