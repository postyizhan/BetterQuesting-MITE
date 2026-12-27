package com.github.postyizhan.betterquesting.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData.QuestRecipeEntry;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

class QuestEmiRecipeDataTest {
    private static final UUID VIEWER = UUID.fromString("00000000-0000-0000-0000-000000000077");

    private static QuestViewContext viewContext(IQuestDatabase db) {
        return viewContext(db, false);
    }

    private static QuestViewContext viewContext(IQuestDatabase db, boolean canUserEdit) {
        return new QuestViewContext() {
            @Override
            public IQuestDatabase questDatabase() {
                return db;
            }

            @Override
            public List<Map.Entry<UUID, IQuestLine>> questLines() {
                return List.of();
            }

            @Override
            public UUID viewerId() {
                return VIEWER;
            }

            @Override
            public boolean isEditMode() {
                return canUserEdit;
            }

            @Override
            public boolean canUserEdit() {
                return canUserEdit;
            }

            @Override
            public List<UUID> bookmarkedQuestIds() {
                return List.of();
            }
        };
    }

    private static QuestInstance questWithItem(String name, EnumQuestVisibility visibility, String itemId) {
        QuestInstance q = new QuestInstance();
        q.setProperty(NativeProps.NAME, name);
        q.setProperty(NativeProps.VISIBILITY, visibility);
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(spec(itemId, 1, "m"));
        q.getTasks().add(0, task);
        return q;
    }

    private static Set<UUID> collectIds(QuestViewContext ctx) {
        return QuestEmiRecipeData.collect(ctx).stream()
            .map(QuestRecipeEntry::questId)
            .collect(Collectors.toSet());
    }

    private static ItemTypeSpec spec(String id, int amount, String tagMarker) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = id;
        spec.meta = 0;
        spec.amount = amount;
        NBTTagCompound tags = new NBTTagCompound();
        tags.setString("v", tagMarker);
        spec.tags = tags;
        return spec;
    }

    private static NBTTagCompound buildStateNbt(String name, String itemIn, int inCount, String itemOut, int outCount, String marker) {
        QuestInstance temp = new QuestInstance();
        temp.setProperty(NativeProps.NAME, name);
        temp.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.ALWAYS);
        TaskRetrieval task = new TaskRetrieval();
        for (int i = 0; i < inCount; i++) {
            task.requiredItems.add(spec(itemIn, i + 1, marker));
        }
        temp.getTasks().add(0, task);
        RewardItem reward = new RewardItem();
        for (int i = 0; i < outCount; i++) {
            reward.items.add(spec(itemOut, i + 10, marker));
        }
        temp.getRewards().add(0, reward);
        return temp.writeToNBT(new NBTTagCompound());
    }

    @Test
    void collectReturnsDefensiveCopiesOfItemTypeSpecs() {
        QuestDatabase db = new QuestDatabase();
        UUID questId = UUID.fromString("50000000-0000-0000-0000-000000000001");
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.NAME, "Copy Quest");
        TaskRetrieval task = new TaskRetrieval();
        ItemTypeSpec liveSpec = spec("minecraft:stone", 4, "orig");
        task.requiredItems.add(liveSpec);
        quest.getTasks().add(0, task);
        db.put(questId, quest);

        List<QuestRecipeEntry> entries = QuestEmiRecipeData.collect(viewContext(db));
        assertEquals(1, entries.size());

        ItemTypeSpec returned = entries.get(0).inputs().get(0).spec();
        returned.amount = 999;
        returned.tags.setString("v", "mutated");

        assertEquals(4, liveSpec.amount);
        assertEquals("orig", liveSpec.tags.getString("v"));
    }

    @Test
    void concurrentCollectAndMutationsNeverThrowOrTearState() throws Exception {
        QuestDatabase db = new QuestDatabase();
        UUID mainQuestId = UUID.fromString("60000000-0000-0000-0000-000000000001");
        UUID prereqId = UUID.fromString("60000000-0000-0000-0000-000000000002");
        UUID transientId = UUID.fromString("60000000-0000-0000-0000-000000000003");

        NBTTagCompound stateA = buildStateNbt("State A", "minecraft:stone", 2, "minecraft:apple", 1, "A");
        NBTTagCompound stateB = buildStateNbt("State B", "minecraft:dirt", 3, "minecraft:bread", 2, "B");

        QuestInstance mainQuest = new QuestInstance();
        mainQuest.readFromNBT((NBTTagCompound) stateA.copy());
        db.put(mainQuestId, mainQuest);

        QuestInstance prereq = new QuestInstance();
        prereq.setProperty(NativeProps.NAME, "Prereq");
        prereq.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.ALWAYS);
        db.put(prereqId, prereq);

        QuestInstance transientQuest = new QuestInstance();
        transientQuest.readFromNBT((NBTTagCompound) stateB.copy());

        QuestViewContext ctx = viewContext(db);
        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch started = new CountDownLatch(4);

        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<?>> futures = new ArrayList<>();
        try {
            // Writer thread toggling readFromNBT and QuestDatabase membership concurrently.
            futures.add(pool.submit(() -> {
                started.countDown();
                try {
                    for (int i = 0; i < 600 && running.get(); i++) {
                        NBTTagCompound next = (i % 2 == 0) ? stateA : stateB;
                        mainQuest.readFromNBT((NBTTagCompound) next.copy());
                        // Exercise QuestDatabase.remove -> removeRequirement racing QuestEmiRecipeData Phase 3.
                        synchronized (mainQuest) {
                            mainQuest.getRequirements().add(prereqId);
                        }
                        if (i % 3 == 0) {
                            synchronized (db) {
                                db.put(transientId, transientQuest);
                                db.put(prereqId, prereq);
                            }
                        } else if (i % 3 == 1) {
                            db.remove(transientId);
                            db.remove(prereqId);
                        }
                        if (i % 2 == 0) {
                            prereq.setComplete(VIEWER, i);
                        } else {
                            prereq.resetUser(VIEWER, true);
                        }
                    }
                } catch (Throwable t) {
                    failure.compareAndSet(null, t);
                } finally {
                    running.set(false);
                }
            }));

            // Three reader threads simulating EMI ReloadWorker.
            for (int r = 0; r < 3; r++) {
                futures.add(pool.submit(() -> {
                    started.countDown();
                    try {
                        while (running.get()) {
                            List<QuestRecipeEntry> entries = QuestEmiRecipeData.collect(ctx);
                            for (QuestRecipeEntry entry : entries) {
                                if (!mainQuestId.equals(entry.questId())) {
                                    continue;
                                }
                                String title = entry.title();
                                if ("State A".equals(title)) {
                                    assertEquals(2, entry.inputs().size(), "torn input count for State A");
                                    assertEquals("minecraft:stone", entry.inputs().get(0).spec().itemId);
                                    assertEquals("A", entry.inputs().get(0).spec().tags.getString("v"));
                                    assertEquals(1, entry.outputs().size(), "torn output count for State A");
                                    assertEquals("minecraft:apple", entry.outputs().get(0).spec().itemId);
                                    assertEquals("A", entry.outputs().get(0).spec().tags.getString("v"));
                                } else if ("State B".equals(title)) {
                                    assertEquals(3, entry.inputs().size(), "torn input count for State B");
                                    assertEquals("minecraft:dirt", entry.inputs().get(0).spec().itemId);
                                    assertEquals("B", entry.inputs().get(0).spec().tags.getString("v"));
                                    assertEquals(2, entry.outputs().size(), "torn output count for State B");
                                    assertEquals("minecraft:bread", entry.outputs().get(0).spec().itemId);
                                    assertEquals("B", entry.outputs().get(0).spec().tags.getString("v"));
                                } else {
                                    throw new AssertionError("Unexpected torn title: " + title);
                                }
                            }
                        }
                    } catch (Throwable t) {
                        failure.compareAndSet(null, t);
                        running.set(false);
                    }
                }));
            }

            assertTrue(started.await(5, TimeUnit.SECONDS));
            for (Future<?> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        } finally {
            running.set(false);
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }

        Throwable err = failure.get();
        if (err != null) {
            throw new AssertionError("Concurrent collect/mutation failed", err);
        }
        assertFalse(db.isEmpty());
    }

    @Test
    void visibilityAndPrerequisiteLogicMatchQuestViewContract() {
        QuestDatabase db = new QuestDatabase();
        UUID rootDoneId = UUID.fromString("70000000-0000-0000-0000-000000000001");
        UUID rootOpenId = UUID.fromString("70000000-0000-0000-0000-000000000002");
        UUID lockedPrereqId = UUID.fromString("70000000-0000-0000-0000-000000000003");
        UUID hiddenId = UUID.fromString("70000000-0000-0000-0000-000000000004");
        UUID completedOnlyId = UUID.fromString("70000000-0000-0000-0000-000000000005");
        UUID completedDoneId = UUID.fromString("70000000-0000-0000-0000-00000000000f");
        UUID unlockedOnlyId = UUID.fromString("70000000-0000-0000-0000-000000000006");
        UUID secretLockedId = UUID.fromString("70000000-0000-0000-0000-000000000007");
        UUID secretOrUnlockedId = UUID.fromString("70000000-0000-0000-0000-000000000008");
        UUID normalShownId = UUID.fromString("70000000-0000-0000-0000-000000000009");
        UUID normalHiddenId = UUID.fromString("70000000-0000-0000-0000-00000000000a");
        UUID andLockedId = UUID.fromString("70000000-0000-0000-0000-00000000000b");
        UUID chainShownId = UUID.fromString("70000000-0000-0000-0000-00000000000c");
        UUID chainRootId = UUID.fromString("70000000-0000-0000-0000-000000000010");
        UUID chainCycleAId = UUID.fromString("70000000-0000-0000-0000-00000000000d");
        UUID chainCycleBId = UUID.fromString("70000000-0000-0000-0000-00000000000e");

        QuestInstance rootDone = questWithItem("RootDone", EnumQuestVisibility.ALWAYS, "minecraft:stone");
        rootDone.setComplete(VIEWER, 1L);
        db.put(rootDoneId, rootDone);

        QuestInstance rootOpen = questWithItem("RootOpen", EnumQuestVisibility.ALWAYS, "minecraft:dirt");
        db.put(rootOpenId, rootOpen);

        QuestInstance lockedPrereq = questWithItem("LockedPrereq", EnumQuestVisibility.UNLOCKED, "minecraft:sand");
        lockedPrereq.setRequirements(List.of(rootOpenId));
        db.put(lockedPrereqId, lockedPrereq);

        db.put(hiddenId, questWithItem("Hidden", EnumQuestVisibility.HIDDEN, "minecraft:coal"));

        QuestInstance completedOnly = questWithItem("CompletedOnly", EnumQuestVisibility.COMPLETED, "minecraft:apple");
        db.put(completedOnlyId, completedOnly);

        QuestInstance completedDone = questWithItem("CompletedDone", EnumQuestVisibility.COMPLETED, "minecraft:cake");
        completedDone.setComplete(VIEWER, 1L);
        db.put(completedDoneId, completedDone);

        QuestInstance unlockedOnly = questWithItem("UnlockedOnly", EnumQuestVisibility.UNLOCKED, "minecraft:stick");
        unlockedOnly.setRequirements(List.of(rootOpenId));
        db.put(unlockedOnlyId, unlockedOnly);

        QuestInstance secretLocked = questWithItem("SecretLocked", EnumQuestVisibility.SECRET, "minecraft:diamond");
        secretLocked.setRequirements(List.of(rootOpenId));
        db.put(secretLockedId, secretLocked);

        QuestInstance secretOrUnlocked = questWithItem("SecretOrUnlocked", EnumQuestVisibility.SECRET, "minecraft:gold_ingot");
        secretOrUnlocked.setProperty(NativeProps.LOGIC_QUEST, EnumLogic.OR);
        secretOrUnlocked.setRequirements(List.of(rootDoneId, rootOpenId));
        db.put(secretOrUnlockedId, secretOrUnlocked);

        QuestInstance andLocked = questWithItem("AndLocked", EnumQuestVisibility.UNLOCKED, "minecraft:emerald");
        andLocked.setProperty(NativeProps.LOGIC_QUEST, EnumLogic.AND);
        andLocked.setRequirements(List.of(rootDoneId, rootOpenId));
        db.put(andLockedId, andLocked);

        QuestInstance normalShown = questWithItem("NormalShown", EnumQuestVisibility.NORMAL, "minecraft:wheat");
        normalShown.setRequirements(List.of(rootOpenId));
        db.put(normalShownId, normalShown);

        QuestInstance normalHidden = questWithItem("NormalHidden", EnumQuestVisibility.NORMAL, "minecraft:obsidian");
        normalHidden.setRequirements(List.of(lockedPrereqId));
        db.put(normalHiddenId, normalHidden);

        QuestInstance chainShown = questWithItem("ChainShown", EnumQuestVisibility.CHAIN, "minecraft:bread");
        chainShown.setRequirements(List.of(rootDoneId));
        db.put(chainShownId, chainShown);

        db.put(chainRootId, questWithItem("ChainRoot", EnumQuestVisibility.CHAIN, "minecraft:sugar"));

        QuestInstance chainCycleA = questWithItem("CycleA", EnumQuestVisibility.CHAIN, "minecraft:string");
        chainCycleA.setRequirements(List.of(chainCycleBId));
        db.put(chainCycleAId, chainCycleA);

        QuestInstance chainCycleB = questWithItem("CycleB", EnumQuestVisibility.CHAIN, "minecraft:feather");
        chainCycleB.setRequirements(List.of(chainCycleAId));
        db.put(chainCycleBId, chainCycleB);

        boolean prevViewMode = BQ_Settings.viewMode;
        try {
            BQ_Settings.viewMode = false;
            Set<UUID> playerShown = collectIds(viewContext(db, false));
            assertTrue(playerShown.contains(rootDoneId));
            assertTrue(playerShown.contains(rootOpenId));
            assertTrue(playerShown.contains(completedDoneId));
            assertTrue(playerShown.contains(secretOrUnlockedId));
            assertTrue(playerShown.contains(normalShownId));
            assertTrue(playerShown.contains(chainShownId));
            assertTrue(playerShown.contains(chainRootId));
            assertFalse(playerShown.contains(hiddenId));
            assertFalse(playerShown.contains(completedOnlyId));
            assertFalse(playerShown.contains(unlockedOnlyId));
            assertFalse(playerShown.contains(secretLockedId));
            assertFalse(playerShown.contains(andLockedId));
            assertFalse(playerShown.contains(normalHiddenId));
            assertFalse(playerShown.contains(chainCycleAId));
            assertFalse(playerShown.contains(chainCycleBId));

            // viewMode reveals UNLOCKED/NORMAL/COMPLETED/CHAIN, while keeping HIDDEN and SECRET hidden.
            BQ_Settings.viewMode = true;
            Set<UUID> viewModeShown = collectIds(viewContext(db, false));
            assertTrue(viewModeShown.contains(completedOnlyId));
            assertTrue(viewModeShown.contains(unlockedOnlyId));
            assertTrue(viewModeShown.contains(andLockedId));
            assertTrue(viewModeShown.contains(normalHiddenId));
            assertTrue(viewModeShown.contains(chainCycleAId));
            assertFalse(viewModeShown.contains(hiddenId));
            assertFalse(viewModeShown.contains(secretLockedId));

            // canUserEdit bypasses HIDDEN and SECRET too.
            BQ_Settings.viewMode = false;
            Set<UUID> editorShown = collectIds(viewContext(db, true));
            assertEquals(db.size(), editorShown.size());
        } finally {
            BQ_Settings.viewMode = prevViewMode;
        }
    }
}
