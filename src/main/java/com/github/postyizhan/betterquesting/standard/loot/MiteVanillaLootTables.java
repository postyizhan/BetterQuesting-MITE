package com.github.postyizhan.betterquesting.standard.loot;

import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Pure MITE 1.6.4 counterpart of Forge {@code ChestGenHooks} used by {@code ItemLootChest}
 * subtype {@code 103} (vanilla loot tables). Kept completely free of {@code net.minecraft.Item}
 * static field references so headless JVM unit tests never trigger {@code StatList.<clinit>}.
 */
public final class MiteVanillaLootTables {
    public record Entry(String itemId, int meta, int minCount, int maxCount, int weight) {
        public Entry {
            if (itemId == null || itemId.isBlank()) throw new IllegalArgumentException("itemId");
            if (minCount < 1 || maxCount < minCount) throw new IllegalArgumentException("count bounds");
            if (weight < 1) throw new IllegalArgumentException("weight");
        }
    }

    private static final Map<String, List<Entry>> TABLES = buildTables();

    private MiteVanillaLootTables() {
    }

    private static Map<String, List<Entry>> buildTables() {
        Map<String, List<Entry>> map = new LinkedHashMap<>();
        map.put("dungeonChest", List.of(
            new Entry("minecraft:iron_ingot", 0, 1, 4, 10),
            new Entry("minecraft:bread", 0, 1, 2, 10),
            new Entry("minecraft:wheat", 0, 1, 4, 10),
            new Entry("minecraft:gunpowder", 0, 1, 4, 10),
            new Entry("minecraft:string", 0, 1, 4, 10),
            new Entry("minecraft:redstone", 0, 1, 4, 10),
            new Entry("minecraft:bucket", 0, 1, 1, 5),
            new Entry("minecraft:gold_ingot", 0, 1, 3, 5),
            new Entry("minecraft:golden_apple", 0, 1, 1, 1)));
        map.put("mineshaftCorridor", List.of(
            new Entry("minecraft:iron_ingot", 0, 1, 5, 10),
            new Entry("minecraft:gold_ingot", 0, 1, 3, 5),
            new Entry("minecraft:redstone", 0, 4, 9, 5),
            new Entry("minecraft:coal", 0, 3, 8, 10),
            new Entry("minecraft:bread", 0, 1, 3, 15),
            new Entry("minecraft:diamond", 0, 1, 2, 3),
            new Entry("minecraft:rail", 0, 4, 8, 10),
            new Entry("minecraft:torch", 0, 4, 12, 10)));
        map.put("pyramidDesertyChest", List.of(
            new Entry("minecraft:diamond", 0, 1, 3, 3),
            new Entry("minecraft:iron_ingot", 0, 1, 5, 10),
            new Entry("minecraft:gold_ingot", 0, 2, 7, 15),
            new Entry("minecraft:emerald", 0, 1, 3, 2),
            new Entry("minecraft:bone", 0, 4, 6, 20),
            new Entry("minecraft:rotten_flesh", 0, 3, 7, 16)));
        map.put("pyramidJungleChest", map.get("pyramidDesertyChest"));
        map.put("strongholdCorridor", List.of(
            new Entry("minecraft:ender_pearl", 0, 1, 1, 10),
            new Entry("minecraft:diamond", 0, 1, 3, 3),
            new Entry("minecraft:iron_ingot", 0, 1, 5, 10),
            new Entry("minecraft:gold_ingot", 0, 1, 3, 5),
            new Entry("minecraft:redstone", 0, 4, 9, 5),
            new Entry("minecraft:bread", 0, 1, 3, 15),
            new Entry("minecraft:apple", 0, 1, 3, 15)));
        map.put("strongholdCrossing", List.of(
            new Entry("minecraft:iron_ingot", 0, 1, 5, 10),
            new Entry("minecraft:gold_ingot", 0, 1, 3, 5),
            new Entry("minecraft:redstone", 0, 4, 9, 5),
            new Entry("minecraft:coal", 0, 3, 8, 10),
            new Entry("minecraft:bread", 0, 1, 3, 15),
            new Entry("minecraft:apple", 0, 1, 3, 15)));
        map.put("strongholdLibrary", List.of(
            new Entry("minecraft:book", 0, 1, 3, 20),
            new Entry("minecraft:paper", 0, 2, 7, 20),
            new Entry("minecraft:empty_map", 0, 1, 1, 1),
            new Entry("minecraft:compass", 0, 1, 1, 1)));
        map.put("villageBlacksmith", List.of(
            new Entry("minecraft:diamond", 0, 1, 3, 3),
            new Entry("minecraft:iron_ingot", 0, 1, 5, 10),
            new Entry("minecraft:gold_ingot", 0, 1, 3, 5),
            new Entry("minecraft:bread", 0, 1, 3, 15),
            new Entry("minecraft:apple", 0, 1, 3, 15),
            new Entry("minecraft:obsidian", 0, 3, 7, 5),
            new Entry("minecraft:sapling", 0, 3, 7, 5)));
        map.put("bonusChest", List.of(
            new Entry("minecraft:stick", 0, 1, 12, 10),
            new Entry("minecraft:planks", 0, 1, 12, 10),
            new Entry("minecraft:log", 0, 1, 3, 10),
            new Entry("minecraft:apple", 0, 1, 2, 5),
            new Entry("minecraft:bread", 0, 2, 3, 3)));
        return Map.copyOf(map);
    }

    public static List<ItemTypeSpec> roll(String tableName, int rolls, Random rng) {
        if (rng == null || rolls <= 0) return List.of();
        String key = (tableName == null || tableName.isBlank()) ? "dungeonChest" : tableName;
        List<Entry> entries = TABLES.getOrDefault(key, TABLES.get("dungeonChest"));
        int totalWeight = 0;
        for (Entry entry : entries) totalWeight += entry.weight();
        if (totalWeight <= 0) return List.of();

        List<ItemTypeSpec> results = new ArrayList<>(rolls);
        for (int i = 0; i < rolls; i++) {
            int pick = rng.nextInt(totalWeight);
            Entry selected = entries.get(entries.size() - 1);
            for (Entry entry : entries) {
                pick -= entry.weight();
                if (pick < 0) {
                    selected = entry;
                    break;
                }
            }
            int span = selected.maxCount() - selected.minCount() + 1;
            int count = selected.minCount() + (span > 1 ? rng.nextInt(span) : 0);
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.itemId = selected.itemId();
            spec.meta = selected.meta();
            spec.amount = count;
            results.add(spec);
        }
        return results;
    }

    public static List<String> tableNames() {
        return List.copyOf(TABLES.keySet());
    }
}
