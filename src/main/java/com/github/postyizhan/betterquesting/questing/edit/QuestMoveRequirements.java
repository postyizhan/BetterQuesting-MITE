package com.github.postyizhan.betterquesting.questing.edit;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Prerequisites to remove after moving quests between chapters. */
public final class QuestMoveRequirements {
    private QuestMoveRequirements() {}

    public static Map<UUID, Set<UUID>> disconnected(Set<UUID> moving,
        Map<UUID, ? extends Collection<UUID>> chapters, Map<UUID, ? extends Collection<UUID>> prerequisites) {
        Map<UUID, Set<UUID>> membership = new HashMap<>();
        chapters.forEach((line, members) -> members.forEach(id -> {
            if (prerequisites.containsKey(id)) membership.computeIfAbsent(id, key -> new HashSet<>()).add(line);
        }));
        Map<UUID, Set<UUID>> disconnected = new HashMap<>();
        prerequisites.forEach((child, parents) -> {
            boolean childMoves = moving.contains(child);
            var childLines = membership.getOrDefault(child, Set.of());
            for (UUID parent : parents) {
                if (childMoves != moving.contains(parent)
                    && Collections.disjoint(childLines, membership.getOrDefault(parent, Set.of()))) {
                    disconnected.computeIfAbsent(child, key -> new HashSet<>()).add(parent);
                }
            }
        });
        return disconnected;
    }
}
