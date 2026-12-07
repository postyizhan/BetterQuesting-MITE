package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Provides a detached view of the quest line for the current player. */
@FunctionalInterface
public interface QuestLineSource {
    String ALL_QUESTS_TITLE = "betterquesting.gui.quest_line.all";

    Optional<Line> load();

    default Optional<Line> load(UUID id) {
        return load().filter(line -> Objects.equals(id, line.id()));
    }

    default Optional<List<Tab>> tabs() {
        return Optional.empty();
    }

    default Optional<QuestDetail> detail(UUID id) {
        return Optional.empty();
    }

    /** Reads the current viewer's objectives for one quest, including rows with unknown progress. */
    default Optional<List<QuestObjective>> objectives(UUID id) {
        return Optional.empty();
    }

    default SearchData searchData() {
        return new SearchData(Map.of(), List.of(), Set.of());
    }

    /** An empty optional means definitions are unavailable. Missing IDs in a present map are deleted. */
    default Optional<Map<UUID, BookmarkTarget>> bookmarkTargets(List<QuestBookmarks.Entry> bookmarks) {
        return Optional.empty();
    }

    record BookmarkTarget(UUID questId, UUID lineId, String lineName, String title, boolean completed) {}

    record SearchData(Map<UUID, Definition> quests, List<Chapter> chapters, Set<UUID> completed) {
        public SearchData {
            quests = Map.copyOf(quests);
            chapters = List.copyOf(chapters);
            completed = Set.copyOf(completed);
        }
    }

    record Definition(String title, String description, List<UUID> requirements) {
        public Definition {
            requirements = List.copyOf(requirements);
        }
    }

    record Chapter(UUID id, String name, Set<UUID> members) {
        public Chapter {
            members = Set.copyOf(members);
        }
    }

    static QuestLineSource forConnection(boolean integratedHost, QuestLineSource snapshot, QuestLineSource database) {
        return integratedHost ? database : snapshot;
    }

    record Tab(UUID id, String name, int nodeCount, String iconId) {
        public Tab(UUID id, String name, int nodeCount) {
            this(id, name, nodeCount, "");
        }

        public Tab {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            iconId = EditFieldLimits.lineIconOrEmpty(iconId);
        }
    }

    record Line(String name, Map<UUID, List<UUID>> requirements, Set<UUID> completed, UUID id, List<UUID> order) {
        public Line {
            Objects.requireNonNull(name, "name");
            requirements = requirements.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> List.copyOf(entry.getValue())));
            var ids = requirements.keySet();
            completed = completed.stream().filter(ids::contains).collect(Collectors.toUnmodifiableSet());
            order = List.copyOf(order);
            if (order.size() != ids.size() || !Set.copyOf(order).equals(ids)) {
                throw new IllegalArgumentException("Invalid quest line order");
            }
        }

        public Line(String name, Map<UUID, List<UUID>> requirements, Set<UUID> completed, UUID id) {
            this(name, requirements, completed, id, requirements.keySet().stream().sorted().toList());
        }

        public Line(String name, Map<UUID, List<UUID>> requirements, Set<UUID> completed) {
            this(name, requirements, completed, null);
        }
    }
}
