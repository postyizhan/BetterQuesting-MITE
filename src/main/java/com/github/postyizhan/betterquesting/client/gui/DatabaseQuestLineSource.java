package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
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
            if (quests.isEmpty()) {
                return Optional.empty();
            }
            synchronized (chapters) {
                // Ordering can fill in missing indices. Keep those changes off the live database.
                for (var entry : chapters.copyForDefinitionEdit().getOrderedEntries()) {
                    IQuestLine chapter = entry.getValue();
                    if (chapter != null) {
                        Optional<Line> line = capture(chapter.getProperty(NativeProps.NAME), chapter.keySet());
                        if (line.isPresent()) {
                            return line;
                        }
                    }
                }
                return capture(ALL_QUESTS_TITLE, quests.keySet());
            }
        }
    }

    private Optional<Line> capture(String name, Set<UUID> members) {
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
        return graph.isEmpty() ? Optional.empty() : Optional.of(new Line(name, graph, completed));
    }
}
