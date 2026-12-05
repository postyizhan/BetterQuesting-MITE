package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/** Combines login definitions and chapters with completion from the current remote session. */
public final class SnapshotQuestLineSource implements QuestLineSource {
    private final Supplier<Optional<LoginQuestSnapshot>> quests;
    private final Supplier<Optional<LoginChapterSnapshot>> chapters;
    private final Supplier<Set<UUID>> completed;
    private final Function<UUID, Optional<QuestDetail>> details;

    public SnapshotQuestLineSource(
        Supplier<Optional<LoginQuestSnapshot>> quests, Supplier<Optional<LoginChapterSnapshot>> chapters,
        Supplier<Set<UUID>> completed
    ) {
        this(quests, chapters, completed, id -> Optional.empty());
    }

    public SnapshotQuestLineSource(
        Supplier<Optional<LoginQuestSnapshot>> quests, Supplier<Optional<LoginChapterSnapshot>> chapters,
        Supplier<Set<UUID>> completed, Function<UUID, Optional<QuestDetail>> details
    ) {
        this.quests = quests;
        this.chapters = chapters;
        this.completed = completed;
        this.details = details;
    }

    @Override
    public Optional<QuestDetail> detail(UUID id) {
        return details.apply(id);
    }

    @Override
    public Optional<Line> load() {
        List<LoginQuestSnapshot.Quest> definitions = quests.get().map(LoginQuestSnapshot::quests).orElse(List.of());
        if (definitions.isEmpty()) {
            return Optional.empty();
        }
        Map<UUID, List<UUID>> graph = new HashMap<>();
        for (LoginQuestSnapshot.Quest quest : definitions) {
            graph.put(quest.questId(), quest.requirements().stream().map(LoginQuestSnapshot.Requirement::questId).toList());
        }
        for (LoginChapterSnapshot.Chapter chapter : chapters.get().map(LoginChapterSnapshot::chapters).orElse(List.of())) {
            Map<UUID, List<UUID>> members = new HashMap<>();
            for (LoginChapterSnapshot.Node node : chapter.nodes()) {
                List<UUID> requirements = graph.get(node.questId());
                if (requirements != null) {
                    members.put(node.questId(), requirements);
                }
            }
            if (!members.isEmpty()) {
                return Optional.of(new Line(chapter.name(), members, completed.get()));
            }
        }
        return Optional.of(new Line(ALL_QUESTS_TITLE, graph, completed.get()));
    }
}
