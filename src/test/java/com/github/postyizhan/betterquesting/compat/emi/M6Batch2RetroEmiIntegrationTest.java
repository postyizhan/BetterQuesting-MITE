package com.github.postyizhan.betterquesting.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData.InputEntry;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData.OutputEntry;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData.QuestRecipeEntry;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class M6Batch2RetroEmiIntegrationTest {
    private static final UUID VIEWER = UUID.fromString("00000000-0000-0000-0000-000000000042");

    private static ItemTypeSpec spec(String id, int amount) {
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = id;
        spec.meta = 0;
        spec.amount = amount;
        return spec;
    }

    private static QuestViewContext viewContext(IQuestDatabase db, boolean canEdit) {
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
                return canEdit;
            }

            @Override
            public boolean canUserEdit() {
                return canEdit;
            }

            @Override
            public List<UUID> bookmarkedQuestIds() {
                return List.of();
            }
        };
    }

    @Test
    void collectRespectsSpoilerHidingForHiddenAndLockedQuests() {
        QuestDatabase db = new QuestDatabase();

        UUID hiddenId = UUID.fromString("10000000-0000-0000-0000-000000000001");
        QuestInstance hidden = new QuestInstance();
        hidden.setProperty(NativeProps.NAME, "Hidden Quest");
        hidden.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);
        TaskRetrieval hiddenTask = new TaskRetrieval();
        hiddenTask.requiredItems.add(spec("minecraft:dirt", 1));
        hidden.getTasks().add(0, hiddenTask);
        db.put(hiddenId, hidden);

        UUID prereqId = UUID.fromString("10000000-0000-0000-0000-000000000002");
        QuestInstance prereq = new QuestInstance();
        prereq.setProperty(NativeProps.NAME, "Prereq Quest");
        TaskRetrieval prereqTask = new TaskRetrieval();
        prereqTask.requiredItems.add(spec("minecraft:cobblestone", 1));
        prereq.getTasks().add(0, prereqTask);
        db.put(prereqId, prereq);

        UUID lockedId = UUID.fromString("10000000-0000-0000-0000-000000000003");
        QuestInstance locked = new QuestInstance();
        locked.setProperty(NativeProps.NAME, "Locked Quest");
        locked.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.UNLOCKED);
        locked.setRequirements(List.of(prereqId));
        TaskRetrieval lockedTask = new TaskRetrieval();
        lockedTask.requiredItems.add(spec("minecraft:diamond", 1));
        locked.getTasks().add(0, lockedTask);
        db.put(lockedId, locked);

        List<QuestRecipeEntry> playerView = QuestEmiRecipeData.collect(viewContext(db, false));
        assertEquals(1, playerView.size());
        assertEquals(prereqId, playerView.get(0).questId());

        List<QuestRecipeEntry> editorView = QuestEmiRecipeData.collect(viewContext(db, true));
        assertEquals(3, editorView.size());
    }

    @Test
    void collectExtractsTasksAndRewardsWithFlagsAndSkipsEmptyQuests() {
        QuestDatabase db = new QuestDatabase();

        UUID questId = UUID.fromString("20000000-0000-0000-0000-000000000001");
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.NAME, "Mixed Quest");

        TaskRetrieval retrieval = new TaskRetrieval();
        retrieval.requiredItems.add(spec("minecraft:stone", 2));
        quest.getTasks().add(0, retrieval);

        TaskOptionalRetrieval optional = new TaskOptionalRetrieval();
        optional.requiredItems.add(spec("minecraft:stick", 4));
        quest.getTasks().add(1, optional);

        TaskCrafting crafting = new TaskCrafting();
        crafting.requiredItems.add(spec("minecraft:planks", 8));
        quest.getTasks().add(2, crafting);

        RewardItem rewardItem = new RewardItem();
        rewardItem.items.add(spec("minecraft:apple", 3));
        quest.getRewards().add(0, rewardItem);

        RewardChoice rewardChoice = new RewardChoice();
        rewardChoice.choices.add(spec("minecraft:iron_ingot", 1));
        rewardChoice.choices.add(spec("minecraft:gold_ingot", 1));
        quest.getRewards().add(1, rewardChoice);

        db.put(questId, quest);

        UUID emptyId = UUID.fromString("20000000-0000-0000-0000-000000000099");
        QuestInstance emptyQuest = new QuestInstance();
        emptyQuest.setProperty(NativeProps.NAME, "Empty Quest");
        db.put(emptyId, emptyQuest);

        List<QuestRecipeEntry> entries = QuestEmiRecipeData.collect(viewContext(db, false));
        assertEquals(1, entries.size());

        QuestRecipeEntry entry = entries.get(0);
        assertEquals(questId, entry.questId());
        assertEquals("Mixed Quest", entry.title());

        List<InputEntry> inputs = entry.inputs();
        assertEquals(3, inputs.size());
        assertEquals("minecraft:stone", inputs.get(0).spec().itemId);
        assertFalse(inputs.get(0).optional());
        assertEquals("minecraft:stick", inputs.get(1).spec().itemId);
        assertTrue(inputs.get(1).optional());
        assertEquals("minecraft:planks", inputs.get(2).spec().itemId);
        assertFalse(inputs.get(2).optional());

        List<OutputEntry> outputs = entry.outputs();
        assertEquals(3, outputs.size());
        assertEquals("minecraft:apple", outputs.get(0).spec().itemId);
        assertFalse(outputs.get(0).choice());
        assertEquals("minecraft:iron_ingot", outputs.get(1).spec().itemId);
        assertTrue(outputs.get(1).choice());
        assertEquals("minecraft:gold_ingot", outputs.get(2).spec().itemId);
        assertTrue(outputs.get(2).choice());

        assertThrows(UnsupportedOperationException.class, () -> entries.add(entry));
        assertThrows(UnsupportedOperationException.class, () -> inputs.add(inputs.get(0)));
        assertThrows(UnsupportedOperationException.class, () -> outputs.add(outputs.get(0)));
    }

    @Test
    void collectCapsInputsAndOutputsAtSixteenSlots() {
        QuestDatabase db = new QuestDatabase();
        UUID questId = UUID.fromString("30000000-0000-0000-0000-000000000001");
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.NAME, "Crowded Quest");

        TaskRetrieval retrieval = new TaskRetrieval();
        for (int i = 0; i < 20; i++) {
            retrieval.requiredItems.add(spec("minecraft:item_in_" + i, i + 1));
        }
        quest.getTasks().add(0, retrieval);

        RewardItem rewardItem = new RewardItem();
        for (int i = 0; i < 20; i++) {
            rewardItem.items.add(spec("minecraft:item_out_" + i, i + 1));
        }
        quest.getRewards().add(0, rewardItem);

        db.put(questId, quest);

        List<QuestRecipeEntry> entries = QuestEmiRecipeData.collect(viewContext(db, false));
        assertEquals(1, entries.size());
        assertEquals(16, entries.get(0).inputs().size());
        assertEquals(16, entries.get(0).outputs().size());
        assertEquals("minecraft:item_in_15", entries.get(0).inputs().get(15).spec().itemId);
        assertEquals("minecraft:item_out_15", entries.get(0).outputs().get(15).spec().itemId);
    }

    @Test
    void emiCompatFailsSoftWhenEmiIsAbsent() {
        assertFalse(EmiCompat.isAvailable());
        assertFalse(EmiCompat.displayRecipes(null));
        assertFalse(EmiCompat.displayUses(null));
    }

    @Test
    void panelItemSlotHandlesRAndUCleanlyWhenEmiIsAbsent() throws ReflectiveOperationException {
        PanelItemSlot slot = new PanelItemSlot(new GuiRectangle(0, 0, 18, 18), 0, null);
        Field hoveredField = PanelItemSlot.class.getDeclaredField("hovered");
        hoveredField.setAccessible(true);
        Field lastDrawField = PanelItemSlot.class.getDeclaredField("lastDrawNanos");
        lastDrawField.setAccessible(true);

        hoveredField.setBoolean(slot, true);
        lastDrawField.setLong(slot, System.nanoTime());
        assertTrue(slot.isHoverFresh());

        // LWJGL keycodes: KEY_R = 19, KEY_U = 22
        assertFalse(slot.onKeyTyped('r', 19));
        assertFalse(slot.onKeyTyped('u', 22));
    }

    @Test
    void panelItemSlotRejectsStaleHoverAfterDrawTimeout() throws ReflectiveOperationException {
        PanelItemSlot slot = new PanelItemSlot(new GuiRectangle(0, 0, 18, 18), 0, null);
        Field hoveredField = PanelItemSlot.class.getDeclaredField("hovered");
        hoveredField.setAccessible(true);
        Field lastDrawField = PanelItemSlot.class.getDeclaredField("lastDrawNanos");
        lastDrawField.setAccessible(true);

        hoveredField.setBoolean(slot, true);
        lastDrawField.setLong(slot, System.nanoTime() - 200_000_000L);
        assertFalse(slot.isHoverFresh());

        assertFalse(slot.onKeyTyped('r', 19));
        assertFalse(slot.onKeyTyped('u', 22));
    }

    @Test
    void collectUsesSynchronizedQuestDatabaseSnapshot() throws IOException {
        String dataSource = Files.readString(
            Path.of("src/main/java/com/github/postyizhan/betterquesting/compat/emi/QuestEmiRecipeData.java"));
        assertTrue(dataSource.contains("copyForDefinitionEdit()"));

        QuestDatabase db = new QuestDatabase();
        UUID questId = UUID.fromString("40000000-0000-0000-0000-000000000001");
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.NAME, "Snapshot Quest");
        TaskRetrieval task = new TaskRetrieval();
        task.requiredItems.add(spec("minecraft:wheat", 3));
        quest.getTasks().add(0, task);
        db.put(questId, quest);

        List<QuestRecipeEntry> entries = QuestEmiRecipeData.collect(viewContext(db, false));
        assertEquals(1, entries.size());
        assertEquals(questId, entries.get(0).questId());
        assertEquals(1, db.size());
    }

    @Test
    void modJsonAndSoftDepBoundaryKeepEmiOptional() throws IOException {
        String modJson = Files.readString(Path.of("src/main/resources/fml.mod.json"));
        assertTrue(modJson.contains("\"emi\": ["));
        assertTrue(modJson.contains("com.github.postyizhan.betterquesting.compat.emi.BqEmiPlugin"));
        assertTrue(modJson.contains("\"suggests\""));
        assertTrue(modJson.contains("\"emi\": \">=1.1.27\""));

        int dependsStart = modJson.indexOf("\"depends\"");
        int dependsEnd = modJson.indexOf('}', dependsStart);
        String dependsSection = modJson.substring(dependsStart, dependsEnd);
        assertFalse(dependsSection.contains("\"emi\""));

        String dataSource = Files.readString(
            Path.of("src/main/java/com/github/postyizhan/betterquesting/compat/emi/QuestEmiRecipeData.java"));
        assertFalse(dataSource.contains("dev.emi.emi."));

        String compatSource = Files.readString(
            Path.of("src/main/java/com/github/postyizhan/betterquesting/compat/emi/EmiCompat.java"));
        assertFalse(compatSource.contains("import dev.emi.emi."));
    }
}
