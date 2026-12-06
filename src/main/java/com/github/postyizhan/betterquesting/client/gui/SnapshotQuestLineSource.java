package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog.Chapter;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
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
    private final Supplier<Optional<QuestLineCatalog>> catalog;
    private final Supplier<Optional<QuestTreeSnapshot>> tree;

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
        this(quests, chapters, completed, details, Optional::empty, Optional::empty);
    }

    public SnapshotQuestLineSource(
        Supplier<Optional<LoginQuestSnapshot>> quests, Supplier<Optional<LoginChapterSnapshot>> chapters,
        Supplier<Set<UUID>> completed, Function<UUID, Optional<QuestDetail>> details,
        Supplier<Optional<QuestLineCatalog>> catalog, Supplier<Optional<QuestTreeSnapshot>> tree
    ) {
        this.quests = quests;
        this.chapters = chapters;
        this.completed = completed;
        this.details = details;
        this.catalog = catalog;
        this.tree = tree;
    }

    @Override
    public Optional<QuestDetail> detail(UUID id) {
        return details.apply(id);
    }

    @Override
    public Optional<Line> load() {
        Map<UUID, List<UUID>> graph = graph();
        List<Chapter> lines = chapters();
        for (Chapter chapter : lines) {
            if (chapter.members().stream().anyMatch(graph::containsKey)) return Optional.of(loadChapter(chapter, graph));
        }
        if (graph.isEmpty()) {
            return lines.stream().findFirst().map(chapter -> loadChapter(chapter, graph));
        }
        return Optional.of(new Line(ALL_QUESTS_TITLE, graph, completed.get()));
    }

    @Override
    public Optional<Line> load(UUID id) {
        if (id == null) return Optional.of(new Line(ALL_QUESTS_TITLE, graph(), completed.get()));
        return chapters().stream().filter(chapter -> id.equals(chapter.id())).findFirst()
            .map(chapter -> loadChapter(chapter, graph()));
    }

    @Override
    public Optional<List<Tab>> tabs() {
        return Optional.of(chapters().stream().map(chapter ->
                new Tab(chapter.id(), chapter.name(), chapter.members().size(), chapter.iconId()))
            .toList());
    }

    private Line loadChapter(Chapter chapter, Map<UUID, List<UUID>> graph) {
        List<UUID> order = chapter.members().stream().filter(graph::containsKey).toList();
        Map<UUID, List<UUID>> members = new HashMap<>();
        order.forEach(id -> members.put(id, graph.get(id)));
        return new Line(chapter.name(), members, completed.get(), chapter.id(), order);
    }

    private List<Chapter> chapters() {
        return catalog.get().map(QuestLineCatalog::chapters).orElseGet(() ->
            chapters.get().stream().flatMap(snapshot -> snapshot.chapters().stream())
                .map(chapter -> new Chapter(chapter.chapterId(), chapter.name(),
                    chapter.nodes().stream().map(LoginChapterSnapshot.Node::questId).toList(), chapter.iconId()))
                .toList());
    }

    private Map<UUID, List<UUID>> graph() {
        Map<UUID, List<UUID>> graph = new HashMap<>();
        Optional<QuestTreeSnapshot> confirmed = tree.get();
        if (confirmed.isPresent()) {
            confirmed.get().quests().forEach((id, node) -> graph.put(id, List.copyOf(node.parents().keySet())));
        } else {
            quests.get().ifPresent(snapshot -> snapshot.quests().forEach(quest -> graph.put(quest.questId(),
                quest.requirements().stream().map(LoginQuestSnapshot.Requirement::questId).toList())));
        }
        return graph;
    }
}
