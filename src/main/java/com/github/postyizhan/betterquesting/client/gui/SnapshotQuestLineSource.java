package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Combines login definitions and chapters with completion from the current remote session. */
public final class SnapshotQuestLineSource implements QuestLineSource {
    private final Supplier<Optional<LoginQuestSnapshot>> quests;
    private final Supplier<Optional<LoginChapterSnapshot>> chapters;
    private final Supplier<Set<UUID>> completed;
    private final Function<UUID, Optional<QuestDetail>> details;
    private final Supplier<Optional<QuestLineCatalog>> catalog;
    private final Supplier<Optional<QuestTreeSnapshot>> tree;
    private final Supplier<Optional<Map<UUID, Definition>>> syncedQuests;
    private final Function<UUID, Optional<List<QuestObjective>>> objectives;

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
        this(quests, chapters, completed, details, catalog, tree, Optional::empty);
    }

    public SnapshotQuestLineSource(
        Supplier<Optional<LoginQuestSnapshot>> quests, Supplier<Optional<LoginChapterSnapshot>> chapters,
        Supplier<Set<UUID>> completed, Function<UUID, Optional<QuestDetail>> details,
        Supplier<Optional<QuestLineCatalog>> catalog, Supplier<Optional<QuestTreeSnapshot>> tree,
        Supplier<Optional<Map<UUID, Definition>>> syncedQuests
    ) {
        this(quests, chapters, completed, details, catalog, tree, syncedQuests, id -> Optional.empty());
    }

    public SnapshotQuestLineSource(
        Supplier<Optional<LoginQuestSnapshot>> quests, Supplier<Optional<LoginChapterSnapshot>> chapters,
        Supplier<Set<UUID>> completed, Function<UUID, Optional<QuestDetail>> details,
        Supplier<Optional<QuestLineCatalog>> catalog, Supplier<Optional<QuestTreeSnapshot>> tree,
        Supplier<Optional<Map<UUID, Definition>>> syncedQuests, Function<UUID, Optional<List<QuestObjective>>> objectives
    ) {
        this.quests = quests;
        this.chapters = chapters;
        this.completed = completed;
        this.details = details;
        this.catalog = catalog;
        this.tree = tree;
        this.syncedQuests = syncedQuests;
        this.objectives = objectives;
    }

    @Override
    public Optional<QuestDetail> detail(UUID id) {
        return details.apply(id).map(detail -> tree.get().map(snapshot -> snapshot.quests().get(id))
            .map(node -> detail.withPrerequisites(node.parents().keySet().stream().sorted().toList())).orElse(detail));
    }

    @Override
    public Optional<List<QuestObjective>> objectives(UUID id) {
        return objectives.apply(id);
    }

    @Override
    public SearchData searchData() {
        var synced = syncedQuests.get();
        var definitions = synced.orElseGet(this::loginDefinitions);
        var confirmed = tree.get();
        if (confirmed.isPresent()) {
            Map<UUID, Definition> merged = new HashMap<>();
            confirmed.get().quests().forEach((id, node) -> {
                Definition known = definitions.get(id);
                String title = synced.isPresent() && known != null ? known.title() : node.title();
                merged.put(id, new Definition(title, known == null ? "" : known.description(),
                    List.copyOf(node.parents().keySet())));
            });
            return new SearchData(merged, searchChapters(), completed.get());
        }
        return new SearchData(definitions, searchChapters(), completed.get());
    }

    private List<Chapter> searchChapters() {
        return chapters().stream().map(chapter -> new Chapter(chapter.id(), chapter.name(), Set.copyOf(chapter.members())))
            .toList();
    }

    private Map<UUID, Definition> loginDefinitions() {
        return quests.get().stream().flatMap(snapshot -> snapshot.quests().stream())
            .collect(Collectors.toUnmodifiableMap(LoginQuestSnapshot.Quest::questId,
                quest -> new Definition(quest.name(), quest.description(),
                    quest.requirements().stream().map(LoginQuestSnapshot.Requirement::questId).toList())));
    }

    @Override
    public Optional<Map<UUID, BookmarkTarget>> bookmarkTargets(List<QuestBookmarks.Entry> bookmarks) {
        var confirmed = tree.get();
        var snapshot = quests.get();
        if (confirmed.isEmpty() && snapshot.isEmpty()) return Optional.empty();

        Map<UUID, String> titles = new HashMap<>();
        if (confirmed.isPresent()) {
            var nodes = confirmed.get().quests();
            for (var bookmark : bookmarks) {
                var node = nodes.get(bookmark.questId());
                if (node != null) titles.put(bookmark.questId(), node.title());
            }
        } else {
            Set<UUID> requested = new HashSet<>();
            bookmarks.forEach(bookmark -> requested.add(bookmark.questId()));
            for (var quest : snapshot.orElseThrow().quests()) {
                if (requested.contains(quest.questId())) titles.put(quest.questId(), quest.name());
            }
        }
        var available = chapters().stream()
            .map(chapter -> new QuestBookmarks.Chapter(chapter.id(), chapter.name(), chapter.members()))
            .toList();
        return Optional.of(QuestBookmarks.resolve(bookmarks, available, titles::get, completed.get()::contains));
    }

    @Override
    public Optional<Line> load() {
        Map<UUID, List<UUID>> graph = graph();
        List<QuestLineCatalog.Chapter> lines = chapters();
        for (var chapter : lines) {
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

    private Line loadChapter(QuestLineCatalog.Chapter chapter, Map<UUID, List<UUID>> graph) {
        List<UUID> order = chapter.members().stream().filter(graph::containsKey).toList();
        Map<UUID, List<UUID>> members = new HashMap<>();
        order.forEach(id -> members.put(id, graph.get(id)));
        return new Line(chapter.name(), members, completed.get(), chapter.id(), order);
    }

    private List<QuestLineCatalog.Chapter> chapters() {
        return catalog.get().map(QuestLineCatalog::chapters).orElseGet(() ->
            chapters.get().stream().flatMap(snapshot -> snapshot.chapters().stream())
                .map(chapter -> new QuestLineCatalog.Chapter(chapter.chapterId(), chapter.name(),
                    chapter.nodes().stream().map(LoginChapterSnapshot.Node::questId).toList(), chapter.iconId()))
                .toList());
    }

    private Map<UUID, List<UUID>> graph() {
        Map<UUID, List<UUID>> graph = new HashMap<>();
        Optional<QuestTreeSnapshot> confirmed = tree.get();
        if (confirmed.isPresent()) {
            confirmed.get().quests().forEach((id, node) -> graph.put(id, List.copyOf(node.parents().keySet())));
        } else {
            syncedQuests.get().orElseGet(this::loginDefinitions)
                .forEach((id, definition) -> graph.put(id, definition.requirements()));
        }
        return graph;
    }
}
