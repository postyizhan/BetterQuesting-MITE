package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

/** Item type associations prepared when the quest definitions change. */
final class QuestTooltipIndex {
    private static final int ANY_SUBTYPE = ItemTypeSpec.WILDCARD_META;
    private static final int MAX_SHOWN = 3;
    private static final Matches NO_MATCHES = new Matches(List.of(), 0);
    private final Map<ItemKey, Matches> byItem;

    private QuestTooltipIndex(Map<ItemKey, Matches> byItem) {
        this.byItem = Collections.unmodifiableMap(byItem);
    }

    static QuestTooltipIndex build(QuestDatabase database, Function<String, ItemType> resolver) {
        Map<ItemKey, Map<UUID, QuestItems>> items = new HashMap<>();
        Map<String, Optional<ItemType>> resolved = new HashMap<>();
        Function<String, Optional<ItemType>> resolve = id ->
            resolved.computeIfAbsent(id, key -> Optional.ofNullable(resolver.apply(key)));
        database.entrySet().stream()
            .filter(entry -> entry.getKey() != null && entry.getValue() != null)
            .sorted(Map.Entry.comparingByKey())
            .forEach(entry -> indexQuest(items, resolve, entry.getKey(), entry.getValue()));

        items.values().forEach(bucket -> bucket.values().forEach(quest -> quest.targets = List.copyOf(quest.targets)));
        Map<ItemKey, Matches> matches = new HashMap<>();
        items.forEach((item, exact) -> {
            Map<UUID, QuestItems> any = item.subtype() == ANY_SUBTYPE
                ? Map.of() : items.getOrDefault(new ItemKey(item.id(), ANY_SUBTYPE), Map.of());
            matches.put(item, merge(exact, any));
        });
        return new QuestTooltipIndex(matches);
    }

    Matches find(ItemKey item) {
        Matches exact = byItem.get(item);
        return exact != null ? exact : byItem.getOrDefault(new ItemKey(item.id(), ANY_SUBTYPE), NO_MATCHES);
    }

    private static void indexQuest(Map<ItemKey, Map<UUID, QuestItems>> items,
                                   Function<String, Optional<ItemType>> resolve, UUID id, IQuest quest) {
        String name = quest.getProperty(NativeProps.NAME);
        for (var entry : quest.getTasks().getEntries()) {
            List<ItemTypeSpec> targets;
            // Optional retrieval inherits the same item definition and counters.
            if (entry.getValue() instanceof TaskRetrieval retrieval) targets = retrieval.requiredItems;
            else if (entry.getValue() instanceof TaskCrafting crafting) targets = crafting.requiredItems;
            else continue;
            for (int slot = 0; slot < targets.size(); slot++) {
                ItemTypeSpec spec = targets.get(slot);
                QuestItems indexed = indexItem(items, resolve, id, name, spec);
                if (indexed != null) indexed.targets.add(new Target(entry.getID(), slot, spec.amount));
            }
        }
        for (var entry : quest.getRewards().getEntries()) {
            List<ItemTypeSpec> stacks;
            if (entry.getValue() instanceof RewardItem reward) stacks = reward.items;
            else if (entry.getValue() instanceof RewardChoice reward) stacks = reward.choices;
            else continue;
            for (ItemTypeSpec spec : stacks) {
                QuestItems indexed = indexItem(items, resolve, id, name, spec);
                if (indexed != null) indexed.reward = true;
            }
        }
    }

    private static QuestItems indexItem(Map<ItemKey, Map<UUID, QuestItems>> items,
                                        Function<String, Optional<ItemType>> resolve, UUID id, String name,
                                        ItemTypeSpec spec) {
        if (spec == null || spec.itemId == null || spec.itemId.isEmpty() || spec.amount <= 0) return null;
        ItemType type = resolve.apply(spec.itemId).orElse(null);
        if (type == null) return null;
        ItemKey key = new ItemKey(type.id(), type.damageable() ? ANY_SUBTYPE : spec.meta);
        return items.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
            .computeIfAbsent(id, ignored -> new QuestItems(name));
    }

    private static Matches merge(Map<UUID, QuestItems> exact, Map<UUID, QuestItems> any) {
        int total = exact.size() + any.size();
        for (UUID id : exact.keySet()) {
            if (any.containsKey(id)) total--;
        }
        // Both maps are in UUID order. Only their first three entries can contribute to the result.
        List<Match> shown = Stream.concat(exact.keySet().stream().limit(MAX_SHOWN), any.keySet().stream().limit(MAX_SHOWN))
            .distinct().sorted().limit(MAX_SHOWN)
            .map(id -> match(id, exact.get(id), any.get(id)))
            .toList();
        return new Matches(shown, total - shown.size());
    }

    private static Match match(UUID id, QuestItems exact, QuestItems any) {
        return new Match(id, exact == null ? any.name : exact.name,
            exact == null ? List.of() : exact.targets, any == null ? List.of() : any.targets,
            (exact != null && exact.reward) || (any != null && any.reward));
    }

    record ItemType(int id, boolean damageable) {}
    record ItemKey(int id, int subtype) {}
    record Target(int taskSlot, int itemSlot, int amount) {}
    record Match(UUID quest, String name, List<Target> exactTargets, List<Target> anyTargets, boolean reward) {}
    record Matches(List<Match> shown, int more) {}

    private static final class QuestItems {
        private final String name;
        private List<Target> targets = new ArrayList<>();
        private boolean reward;

        private QuestItems(String name) {
            this.name = name;
        }
    }
}
