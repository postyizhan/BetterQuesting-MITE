package com.github.postyizhan.betterquesting.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskRetrieval;
import com.github.postyizhan.betterquesting.storage.migration.MigrationReport;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Deterministic on-disk fixture shared by the performance cases. */
public final class QuestPerformanceFixture {
    public static final int QUESTS = 1_000;
    public static final int LINES = 200;
    public static final int LAYOUT_NODES = 500;
    public static final int NODES_PER_LAYER = 20;
    public static final int MATERIALS = 128;

    private static final String BUILD = "performance-fixture";
    private static final int SMALL_LINE_NODES = 5;
    private static final String[] BIOMES = { "Forest", "Canyon", "Wetlands", "Coast", "Highlands" };

    private final JsonDocumentStore store;
    private final MigrationReport migrationReport;

    private QuestPerformanceFixture(DirectoryWorldStorage storage) {
        store = new JsonDocumentStore(storage);
        migrationReport = new MigrationReport(storage, BUILD);
    }

    public static QuestPerformanceFixture writeTo(Path directory) throws IOException {
        var quests = new QuestDatabase();
        var lines = new QuestLineDatabase();
        for (int i = 0; i < QUESTS; i++) {
            var quest = quests.createNew(questId(i));
            String number = String.format(Locale.ROOT, "%04d", i);
            String biome = BIOMES[i % BIOMES.length];
            quest.setProperty(NativeProps.NAME, "Quest " + number + " " + biome);
            quest.setProperty(NativeProps.DESC, "Gather supplies in the " + biome
                + " and take them to station " + number + ". Return to the trail after the delivery.");
            if (i >= NODES_PER_LAYER) {
                int previousLayer = (i / NODES_PER_LAYER - 1) * NODES_PER_LAYER;
                int adjacentRow = (i + 1) % NODES_PER_LAYER;
                quest.setRequirements(List.of(questId(i - NODES_PER_LAYER), questId(previousLayer + adjacentRow)));
            }

            int material = i % MATERIALS;
            var task = new TaskRetrieval();
            task.requiredItems.add(item(material, 4));
            quest.getTasks().add(0, task);
            if (i % 5 == 0) {
                var reward = new RewardItem();
                reward.items.add(item(material, 1));
                quest.getRewards().add(0, reward);
            }
        }

        for (int i = 0; i < LINES; i++) {
            UUID id = lineId(i);
            var line = lines.createNew(id);
            line.setProperty(NativeProps.NAME, String.format(Locale.ROOT, "Chapter %03d", i));
            if (i == 0) {
                for (int member = 0; member < LAYOUT_NODES; member++) line.createNew(questId(member));
            } else {
                int start = (i - 1) * SMALL_LINE_NODES;
                for (int member = 0; member < SMALL_LINE_NODES; member++) {
                    line.createNew(questId(LAYOUT_NODES + (start + member) % (QUESTS - LAYOUT_NODES)));
                }
            }
            lines.setOrderIndex(id, i);
        }

        var fixture = new QuestPerformanceFixture(new DirectoryWorldStorage(directory));
        new QuestDatabasePersistence(quests, lines, fixture.store).save(BUILD);
        return fixture;
    }

    public Loaded load() throws IOException {
        var taskRegistry = TaskRegistry.INSTANCE;
        var rewardRegistry = RewardRegistry.INSTANCE;
        var taskFactory = FactoryTaskRetrieval.INSTANCE;
        var rewardFactory = FactoryRewardItem.INSTANCE;
        var taskId = taskFactory.getRegistryName();
        var rewardId = rewardFactory.getRegistryName();
        var taskFactories = factories(taskRegistry);
        var rewardFactories = factories(rewardRegistry);
        boolean addTask = taskRegistry.getFactory(taskId) == null;
        boolean addReward = rewardRegistry.getFactory(rewardId) == null;
        try {
            if (addTask) taskRegistry.register(taskFactory);
            if (addReward) rewardRegistry.register(rewardFactory);
            return loadDatabase();
        } finally {
            if (addReward) rewardFactories.remove(rewardId, rewardFactory);
            if (addTask) taskFactories.remove(taskId, taskFactory);
        }
    }

    private Loaded loadDatabase() throws IOException {
        var quests = new QuestDatabase();
        var lines = new QuestLineDatabase();
        var persistence = new QuestDatabasePersistence(quests, lines, store, migrationReport);
        long[] stageEnds = new long[QuestDatabasePersistence.LoadStage.values().length];
        Arrays.fill(stageEnds, Long.MIN_VALUE);
        long start = System.nanoTime();
        var outcome = persistence.load(stage -> stageEnds[stage.ordinal()] = System.nanoTime());
        long end = System.nanoTime();
        assertEquals(JsonDocumentStore.Outcome.LOADED, outcome);

        long readEnd = stageEnds[QuestDatabasePersistence.LoadStage.DOCUMENT_READ.ordinal()];
        long validationEnd = stageEnds[QuestDatabasePersistence.LoadStage.ROOT_VALIDATED.ordinal()];
        assertTrue(readEnd != Long.MIN_VALUE && validationEnd != Long.MIN_VALUE
            && readEnd - start >= 0 && validationEnd - readEnd >= 0 && end - validationEnd >= 0,
            "Load must report document read and root validation before applying definitions");
        return new Loaded(quests, lines, readEnd - start, validationEnd - readEnd, end - validationEnd);
    }

    // Both registries store registrations in their private maps and expose no removal API.
    private static Map<?, ?> factories(Object registry) {
        try {
            var field = registry.getClass().getDeclaredField("factories");
            field.setAccessible(true);
            return (Map<?, ?>) field.get(registry);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Could not access the factory registry for fixture cleanup", failure);
        }
    }

    public static UUID questId(int i) {
        return new UUID(0, i + 1L);
    }

    public static UUID lineId(int i) {
        return new UUID(1, i + 1L);
    }

    public static String materialName(int variant) {
        return "baseline:material_" + variant;
    }

    private static ItemTypeSpec item(int variant, int amount) {
        var spec = new ItemTypeSpec();
        spec.itemId = materialName(variant);
        spec.meta = variant % 4;
        spec.amount = amount;
        return spec;
    }

    public record Loaded(QuestDatabase quests, QuestLineDatabase lines,
                         long readNanos, long validationNanos, long applyNanos) {}
}
