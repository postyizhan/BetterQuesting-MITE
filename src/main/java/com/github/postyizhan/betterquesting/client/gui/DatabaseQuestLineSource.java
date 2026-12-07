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
import java.util.stream.Collectors;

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
    public Optional<List<QuestObjective>> objectives(UUID id) {
        synchronized (quests) {
            return Optional.ofNullable(quests.get(id)).map(quest -> QuestObjective.capture(quest, viewer, index -> true));
        }
    }

    @Override
    public SearchData searchData() {
        synchronized (quests) {
            synchronized (chapters) {
                var lines = chapters.copyForDefinitionEdit().getOrderedEntries().stream()
                    .filter(entry -> entry.getValue() != null)
                    .map(entry -> new Chapter(entry.getKey(), entry.getValue().getProperty(NativeProps.NAME),
                        entry.getValue().keySet()))
                    .toList();
                Set<UUID> completed = new HashSet<>();
                if (viewer != null) {
                    quests.forEach((id, quest) -> {
                        if (quest != null && quest.isComplete(viewer)) completed.add(id);
                    });
                }
                return new SearchData(captureDefinitions(quests), lines, completed);
            }
        }
    }

    public static Map<UUID, Definition> captureDefinitions(QuestDatabase database) {
        synchronized (database) {
            return database.entrySet().stream().filter(entry -> entry.getValue() != null)
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> {
                    IQuest quest = entry.getValue();
                    return new Definition(quest.getProperty(NativeProps.NAME), quest.getProperty(NativeProps.DESC),
                        List.copyOf(quest.getRequirements()));
                }));
        }
    }

    @Override
    public Optional<Map<UUID, BookmarkTarget>> bookmarkTargets(List<QuestBookmarks.Entry> bookmarks) {
        synchronized (quests) {
            synchronized (chapters) {
                var available = chapters.copyForDefinitionEdit().getOrderedEntries().stream()
                    .filter(entry -> entry.getValue() != null)
                    .map(entry -> new QuestBookmarks.Chapter(entry.getKey(),
                        entry.getValue().getProperty(NativeProps.NAME), entry.getValue().keySet()))
                    .toList();
                return Optional.of(QuestBookmarks.resolve(bookmarks, available, id -> {
                    IQuest quest = quests.get(id);
                    return quest == null ? null : quest.getProperty(NativeProps.NAME);
                }, id -> viewer != null && quests.get(id).isComplete(viewer)));
            }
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
                        Line line = captureChapter(entry.getKey(), chapter);
                        if (!line.requirements().isEmpty()) {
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

    @Override
    public Optional<Line> load(UUID id) {
        synchronized (quests) {
            synchronized (chapters) {
                if (id == null) return Optional.of(capture(ALL_QUESTS_TITLE, null, quests.keySet()));
                return Optional.ofNullable(chapters.get(id)).map(chapter -> captureChapter(id, chapter));
            }
        }
    }

    @Override
    public Optional<List<Tab>> tabs() {
        synchronized (chapters) {
            return Optional.of(chapters.copyForDefinitionEdit().getOrderedEntries().stream()
                .filter(entry -> entry.getValue() != null)
                .map(entry -> new Tab(entry.getKey(), entry.getValue().getProperty(NativeProps.NAME),
                    entry.getValue().size(), entry.getValue().getProperty(QuestLine.ICON_ID)))
                .toList());
        }
    }

    private Line captureChapter(UUID id, IQuestLine chapter) {
        Line line = capture(chapter.getProperty(NativeProps.NAME), id, chapter.keySet());
        if (chapter instanceof QuestLine concrete && line.order().stream().anyMatch(concrete::hasExplicitOrder)) {
            return new Line(line.name(), line.requirements(), line.completed(), line.id(),
                concrete.orderedEntries().map(Map.Entry::getKey).filter(line.requirements()::containsKey).toList());
        }
        return line;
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
