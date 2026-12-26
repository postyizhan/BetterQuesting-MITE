package com.github.postyizhan.betterquesting.client.gui2.standard.editors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.client.gui2.standard.ClientQuestEditorRegistry;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskHunt;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskMeeting;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskScoreboard;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets.C2SRequest;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets.ImportLoot;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets.RequestSync;
import com.github.postyizhan.betterquesting.network.editor.EditorLootTransportPackets.SyncUpdate;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.platform.fml.MiteStandardItems;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.loot.LootEntry;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.ScoreOperation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskScoreboard;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class M5Batch3StandardAndLootEditorsTest {

    @BeforeEach
    void setUp() {
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
    }

    @AfterEach
    void tearDown() {
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
        MiteStandardItems.registerLootEditorClient(null);
    }

    // === 1. Specialized Task Editors ===

    @Test
    void taskHuntEditorClampsAmountAndDispatchesEditQuests() {
        UUID questId = UUID.randomUUID();
        QuestInstance quest = new QuestInstance();
        TaskHunt task = new TaskHunt();
        task.required = 3;
        List<Map<UUID, IQuest>> edits = new ArrayList<>();
        QuestViewContext ctx = capturingContext(questId, quest, edits);

        GuiEditTaskHunt editor = new GuiEditTaskHunt(null, questId, quest, task, ctx);
        editor.width = 400;
        editor.height = 300;
        editor.initPanel();

        assertNotNull(editor.getAmountField());
        assertEquals("3", editor.getAmountField().getRawText());

        // Simulate typing a value <= 0 (clamped to 1 by callback)
        editor.getAmountField().setText("");
        editor.getAmountField().writeText("0");
        assertEquals(1, task.required);
        assertEquals("1", editor.getAmountField().getRawText());
        editor.getAmountField().setText("");
        editor.getAmountField().writeText("7");
        assertEquals(7, task.required);
        editor.sendChanges();
        assertEquals(1, edits.size());
        assertTrue(edits.get(0).containsKey(questId));
    }

    @Test
    void taskMeetingEditorInitializesAndDispatchesEditQuests() {
        UUID questId = UUID.randomUUID();
        QuestInstance quest = new QuestInstance();
        TaskMeeting task = new TaskMeeting();
        task.amount = 2;
        List<Map<UUID, IQuest>> edits = new ArrayList<>();
        QuestViewContext ctx = capturingContext(questId, quest, edits);

        GuiEditTaskMeeting editor = new GuiEditTaskMeeting(null, questId, quest, task, ctx);
        editor.width = 400;
        editor.height = 300;
        editor.initPanel();

        assertNotNull(editor.getAmountField());
        assertEquals("2", editor.getAmountField().getRawText());

        // Simulate typing 0 (clamped to >= 1 by callback)
        editor.getAmountField().setText("");
        editor.getAmountField().writeText("0");
        assertEquals(1, task.amount);
        assertEquals("1", editor.getAmountField().getRawText());

        editor.sendChanges();
        assertEquals(1, edits.size());
        assertTrue(edits.get(0).containsKey(questId));
    }

    @Test
    void taskScoreboardEditorCyclesOperationsAndDispatchesEditQuests() {
        UUID questId = UUID.randomUUID();
        QuestInstance quest = new QuestInstance();
        TaskScoreboard task = new TaskScoreboard();
        task.scoreDisp = "Kills";
        task.scoreName = "player_kills";
        task.operation = ScoreOperation.EQUAL;
        task.target = 10;
        List<Map<UUID, IQuest>> edits = new ArrayList<>();
        QuestViewContext ctx = capturingContext(questId, quest, edits);

        GuiEditTaskScoreboard editor = new GuiEditTaskScoreboard(null, questId, quest, task, ctx);
        editor.width = 400;
        editor.height = 300;
        editor.initPanel();

        assertEquals("Kills", editor.getDispField().getRawText());
        assertEquals("player_kills", editor.getNameField().getRawText());
        assertEquals("10", editor.getTargetField().getRawText());
        assertEquals("=", editor.getOperationButton().getText());

        editor.getDispField().setText("");
        editor.getDispField().writeText("Deaths");
        assertEquals("Deaths", task.scoreDisp);
        editor.getNameField().setText("");
        editor.getNameField().writeText("player_deaths");
        assertEquals("player_deaths", task.scoreName);
        editor.getTargetField().setText("");
        editor.getTargetField().writeText("25");
        assertEquals(25, task.target);

        ScoreOperation[] allOps = ScoreOperation.values();
        for (int i = 1; i <= allOps.length; i++) {
            ScoreOperation expected = allOps[i % allOps.length];
            assertEquals(expected, editor.cycleOperation());
            assertEquals(expected, task.operation);
            assertEquals(expected.getText(), editor.getOperationButton().getText());
        }

        editor.sendChanges();
        assertEquals(1, edits.size());
        assertTrue(edits.get(0).containsKey(questId));
    }

    @Test
    void clientQuestEditorRegistryReturnsSpecializedEditors() {
        ClientQuestEditorRegistry.registerTaskEditor(
            FactoryTaskHunt.INSTANCE.getRegistryName(),
            (parent, questId, quest, task) -> task instanceof TaskHunt hunt
                ? new GuiEditTaskHunt(parent, questId, quest, hunt) : null);
        ClientQuestEditorRegistry.registerTaskEditor(
            FactoryTaskMeeting.INSTANCE.getRegistryName(),
            (parent, questId, quest, task) -> task instanceof TaskMeeting meeting
                ? new GuiEditTaskMeeting(parent, questId, quest, meeting) : null);
        ClientQuestEditorRegistry.registerTaskEditor(
            FactoryTaskScoreboard.INSTANCE.getRegistryName(),
            (parent, questId, quest, task) -> task instanceof TaskScoreboard sb
                ? new GuiEditTaskScoreboard(parent, questId, quest, sb) : null);

        UUID qid = UUID.randomUUID();
        QuestInstance q = new QuestInstance();

        GuiScreen huntEditor = ClientQuestEditorRegistry.createTaskEditor(null, qid, q, new TaskHunt());
        GuiScreen meetingEditor = ClientQuestEditorRegistry.createTaskEditor(null, qid, q, new TaskMeeting());
        GuiScreen scoreboardEditor = ClientQuestEditorRegistry.createTaskEditor(null, qid, q, new TaskScoreboard());

        assertInstanceOf(GuiEditTaskHunt.class, huntEditor);
        assertInstanceOf(GuiEditTaskMeeting.class, meetingEditor);
        assertInstanceOf(GuiEditTaskScoreboard.class, scoreboardEditor);
    }

    // === 2. EditorLootTransportPackets ===

    @Test
    void lootTransportChannelNameLengthAndFragmentRoundTrip() {
        String channel = EditorLootTransportPackets.CHANNEL.toString();
        assertEquals("betterquesting:edl", channel);
        assertTrue(channel.length() <= 20);

        // RequestSync round-trip
        List<Packet> reqPackets = EditorLootTransportPackets.encodeC2SRequestSync();
        assertEquals(1, reqPackets.size());
        NBTTagCompound reqNbt = reassemble(reqPackets);
        assertInstanceOf(RequestSync.class, EditorLootTransportPackets.decodeC2S(reqNbt).orElseThrow());
        assertTrue(EditorLootTransportPackets.decodeS2CSync(reqNbt).isEmpty());

        // Large multi-fragment (> 32766 bytes) ImportLoot & S2C Sync round-trip
        LootRegistry large = new LootRegistry();
        for (int i = 0; i < 400; i++) {
            LootGroup group = new LootGroup();
            group.name = "Group_" + i + "_" + "X".repeat(80);
            group.weight = i + 1;
            LootEntry entry = new LootEntry();
            entry.weight = 3;
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.itemId = "minecraft:diamond";
            spec.amount = 1;
            spec.meta = 0;
            entry.items.add(spec);
            group.add(0, entry);
            large.add(i, group);
        }
        NBTTagCompound raw = large.writeToNBT(new NBTTagCompound(), null);

        List<Packet> impPackets = EditorLootTransportPackets.encodeC2SImport(raw);
        assertTrue(impPackets.size() >= 2, "Expected multi-fragment import payload, got " + impPackets.size());
        for (Packet p : impPackets) {
            byte[] data = p.toVanilla().data;
            assertNotNull(data);
            assertTrue(data.length <= PacketLimits.MAX_ENVELOPE_BYTES);
        }
        C2SRequest decodedImp = EditorLootTransportPackets.decodeC2S(reassemble(impPackets)).orElseThrow();
        ImportLoot importLoot = assertInstanceOf(ImportLoot.class, decodedImp);
        LootRegistry restoredImp = new LootRegistry();
        restoredImp.readFromNBT(importLoot.data(), false);
        assertEquals(400, restoredImp.size());
        assertEquals(large.getValue(399).name, restoredImp.getValue(399).name);

        List<Packet> syncPackets = EditorLootTransportPackets.encodeS2CSync(raw);
        assertTrue(syncPackets.size() >= 2, "Expected multi-fragment sync payload, got " + syncPackets.size());
        for (Packet p : syncPackets) {
            byte[] data = p.toVanilla().data;
            assertNotNull(data);
            assertTrue(data.length <= PacketLimits.MAX_ENVELOPE_BYTES);
        }
        NBTTagCompound syncRoot = reassemble(syncPackets);
        assertTrue(EditorLootTransportPackets.decodeC2S(syncRoot).isEmpty());
        SyncUpdate sync = EditorLootTransportPackets.decodeS2CSync(syncRoot).orElseThrow();
        LootRegistry restoredSync = new LootRegistry();
        restoredSync.readFromNBT(sync.data(), false);
        assertEquals(400, restoredSync.size());
        assertEquals(1, restoredSync.getValue(0).getValue(0).items.size());
        assertEquals("minecraft:diamond", restoredSync.getValue(0).getValue(0).items.get(0).itemId);
    }

    @Test
    void lootTransportRejectsMalformedAndWrongDirectionPayloads() {
        assertTrue(EditorLootTransportPackets.decodeC2S(null).isEmpty());
        assertTrue(EditorLootTransportPackets.decodeS2CSync(null).isEmpty());

        // REQUEST_SYNC must NOT carry extra "data"
        NBTTagCompound syncWithData = new NBTTagCompound();
        syncWithData.setByte(EditorLootTransportPackets.TAG_ACTION, EditorLootTransportPackets.ACTION_REQUEST_SYNC);
        syncWithData.setTag(EditorLootTransportPackets.TAG_DATA, new NBTTagCompound());
        assertTrue(EditorLootTransportPackets.decodeC2S(syncWithData).isEmpty());

        // IMPORT missing "data"
        NBTTagCompound importNoData = new NBTTagCompound();
        importNoData.setByte(EditorLootTransportPackets.TAG_ACTION, EditorLootTransportPackets.ACTION_IMPORT);
        assertTrue(EditorLootTransportPackets.decodeC2S(importNoData).isEmpty());

        // Unknown action byte
        NBTTagCompound badAction = new NBTTagCompound();
        badAction.setByte(EditorLootTransportPackets.TAG_ACTION, (byte) 99);
        assertTrue(EditorLootTransportPackets.decodeC2S(badAction).isEmpty());

        // Both action and kind present -> rejected in both directions
        NBTTagCompound mixed = new NBTTagCompound();
        mixed.setByte(EditorLootTransportPackets.TAG_ACTION, EditorLootTransportPackets.ACTION_IMPORT);
        mixed.setString(EditorLootTransportPackets.TAG_KIND, EditorLootTransportPackets.KIND_SYNC);
        mixed.setTag(EditorLootTransportPackets.TAG_DATA, new NBTTagCompound());
        assertTrue(EditorLootTransportPackets.decodeC2S(mixed).isEmpty());
        assertTrue(EditorLootTransportPackets.decodeS2CSync(mixed).isEmpty());

        // Wrong kind value
        NBTTagCompound badKind = new NBTTagCompound();
        badKind.setString(EditorLootTransportPackets.TAG_KIND, "other");
        badKind.setTag(EditorLootTransportPackets.TAG_DATA, new NBTTagCompound());
        assertTrue(EditorLootTransportPackets.decodeS2CSync(badKind).isEmpty());
    }

    // === 3. EditorLootServerWiring ===

    @Test
    void serverWiringAuthorizesOnlyOpOrOwnerAndStagesImportsAndEmptySync() throws Exception {
        Class<?> serverWiring = Class.forName(
            "com.github.postyizhan.betterquesting.platform.fml.EditorLootServerWiring");
        Method isAuthorized = serverWiring.getDeclaredMethod("isAuthorized", boolean.class, String.class, String.class);
        isAuthorized.setAccessible(true);

        assertTrue((boolean) isAuthorized.invoke(null, true, "Alice", null));
        assertTrue((boolean) isAuthorized.invoke(null, false, "Steve", "steve"));
        assertFalse((boolean) isAuthorized.invoke(null, false, "Bob", "Steve"));
        assertFalse((boolean) isAuthorized.invoke(null, false, "Bob", null));

        Method handleReq = serverWiring.getDeclaredMethod(
            "handleRequestForTest", C2SRequest.class, LootRegistry.class, Consumer.class, Consumer.class);
        handleReq.setAccessible(true);

        // Empty sync request when current == null
        AtomicReference<List<Packet>> sentSync = new AtomicReference<>();
        boolean syncHandled = (boolean) handleReq.invoke(
            null, new RequestSync(), null, null, (Consumer<List<Packet>>) sentSync::set);
        assertTrue(syncHandled);
        assertNotNull(sentSync.get());
        SyncUpdate emptyUpdate = EditorLootTransportPackets.decodeS2CSync(reassemble(sentSync.get())).orElseThrow();
        LootRegistry emptyDecoded = new LootRegistry();
        emptyDecoded.readFromNBT(emptyUpdate.data(), false);
        assertEquals(0, emptyDecoded.size());

        // Import stages fresh LootRegistry and broadcasts sync
        LootRegistry incoming = new LootRegistry();
        LootGroup group = new LootGroup();
        group.name = "Rare";
        group.weight = 5;
        incoming.add(10, group);
        NBTTagCompound payload = incoming.writeToNBT(new NBTTagCompound(), null);

        AtomicReference<LootRegistry> installed = new AtomicReference<>();
        sentSync.set(null);
        boolean importHandled = (boolean) handleReq.invoke(
            null,
            new ImportLoot(payload),
            new LootRegistry(),
            (Consumer<LootRegistry>) installed::set,
            (Consumer<List<Packet>>) sentSync::set);
        assertTrue(importHandled);
        assertNotNull(installed.get());
        assertEquals(1, installed.get().size());
        assertEquals("Rare", installed.get().getValue(10).name);
        assertEquals(5, installed.get().getValue(10).weight);
        assertNotNull(sentSync.get());
        SyncUpdate broadcast = EditorLootTransportPackets.decodeS2CSync(reassemble(sentSync.get())).orElseThrow();
        LootRegistry broadcastDecoded = new LootRegistry();
        broadcastDecoded.readFromNBT(broadcast.data(), false);
        assertEquals("Rare", broadcastDecoded.getValue(10).name);
    }

    // === 4. GuiEditLootGroup & GuiEditLootEntry ===

    @Test
    void lootGroupEditorCreatesSelectsRenamesClampsWeightAndDeletes() {
        LootRegistry registry = new LootRegistry();
        AtomicInteger sends = new AtomicInteger();
        GuiEditLootGroup editor = new GuiEditLootGroup(null, registry, sends::incrementAndGet);
        editor.width = 400;
        editor.height = 300;
        editor.initPanel();

        int id0 = editor.createNewGroup();
        int id1 = editor.createNewGroup();
        assertEquals(2, registry.size());
        assertEquals(2, sends.get());

        // Selecting id0 shows 50%, creating a third group updates percentage immediately without re-selecting
        editor.selectGroup(id0);
        assertEquals(id0, editor.getSelectedID());
        assertNotNull(editor.getSelectedGroup());
        assertEquals("/2 (50%)", editor.getWeightText().getText());
        int id2 = editor.createNewGroup();
        assertEquals("/3 (33.33%)", editor.getWeightText().getText());
        assertTrue(editor.deleteGroup(id2));
        assertEquals("/2 (50%)", editor.getWeightText().getText());

        // Rename & weight clamp via real text field callbacks
        editor.getNameField().setText("");
        editor.getNameField().writeText("Common");
        assertEquals("Common", editor.getSelectedGroup().name);
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("0");
        assertEquals(1, editor.getSelectedGroup().weight);
        assertEquals("1", editor.getWeightField().getRawText());
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("3");
        assertEquals(3, editor.getSelectedGroup().weight);
        assertEquals("3", editor.getWeightField().getRawText());
        assertEquals("/4 (75%)", editor.getWeightText().getText());

        // Replace backing group in registry and ensure initPanel() re-resolves selGroup (no detached reference)
        LootGroup replacement = new LootGroup();
        replacement.name = "SyncedCommon";
        replacement.weight = 4;
        registry.removeID(id0);
        registry.add(id0, replacement);
        editor.initPanel();
        assertTrue(editor.getSelectedGroup() == replacement);
        assertEquals("SyncedCommon", editor.getNameField().getRawText());
        assertEquals("4", editor.getWeightField().getRawText());

        // Deleting selected group resets selection
        assertTrue(editor.deleteGroup(id0));
        assertEquals(1, registry.size());
        assertEquals(-1, editor.getSelectedID());
        assertNull(editor.getSelectedGroup());
        assertEquals("", editor.getNameField().getRawText());

        // New button event via PEventBroadcaster
        int before = registry.size();
        editor.onPanelEvent(new PEventButton(new PanelButton(new GuiRectangle(0, 0, 10, 10, 0), 1, "New")));
        assertEquals(before + 1, registry.size());
    }

    @Test
    void lootEntryEditorManagesEntriesAndRoundTripsItemsNbt() {
        LootRegistry registry = new LootRegistry();
        LootGroup group = new LootGroup();
        group.name = "Treasure";
        group.weight = 10;
        registry.add(0, group);

        AtomicInteger sends = new AtomicInteger();
        GuiEditLootEntry editor = new GuiEditLootEntry(null, registry, 0, sends::incrementAndGet);
        editor.width = 400;
        editor.height = 300;
        editor.initPanel();

        int e0 = editor.createNewEntry();
        int e1 = editor.createNewEntry();
        assertEquals(2, group.size());
        assertEquals(2, sends.get());

        editor.selectEntry(e0);
        assertEquals(e0, editor.getSelectedID());
        assertEquals("/2 (50%)", editor.getWeightText().getText());
        // Adding a third entry updates the displayed weight/percentage immediately
        int e2 = editor.createNewEntry();
        assertEquals("/3 (33.33%)", editor.getWeightText().getText());
        assertTrue(editor.deleteEntry(e2));
        assertEquals("/2 (50%)", editor.getWeightText().getText());

        // Apply items NBTTagList and verify ItemTypeSpec round-trip
        NBTTagList items = new NBTTagList();
        ItemTypeSpec spec = new ItemTypeSpec();
        spec.itemId = "minecraft:iron_ingot";
        spec.amount = 4;
        spec.meta = 0;
        items.appendTag(spec.writeToNBT(new NBTTagCompound()));

        assertTrue(editor.applyItemsTag(e0, items));
        LootEntry updated = group.getValue(e0);
        assertEquals(1, updated.items.size());
        assertEquals("minecraft:iron_ingot", updated.items.get(0).itemId);
        assertEquals(4, updated.items.get(0).amount);

        // Full NBT round-trip via LootRegistry
        NBTTagCompound saved = registry.writeToNBT(new NBTTagCompound(), null);
        LootRegistry reloaded = new LootRegistry();
        reloaded.readFromNBT(saved, false);
        assertEquals("minecraft:iron_ingot", reloaded.getValue(0).getValue(e0).items.get(0).itemId);
        assertEquals(4, reloaded.getValue(0).getValue(e0).items.get(0).amount);

        // Weight clamped >= 1 via real text field callback
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("0");
        assertEquals(1, updated.weight);
        assertEquals("1", editor.getWeightField().getRawText());
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("3");
        assertEquals(3, updated.weight);
        assertEquals("/4 (75%)", editor.getWeightText().getText());

        // Replace backing group & entry in registry and verify initPanel() re-resolves both
        LootGroup syncedGroup = new LootGroup();
        syncedGroup.name = "SyncedTreasure";
        syncedGroup.weight = 10;
        LootEntry syncedEntry = new LootEntry();
        syncedEntry.weight = 7;
        syncedGroup.add(e0, syncedEntry);
        LootEntry sibling = new LootEntry();
        sibling.weight = 3;
        syncedGroup.add(e1, sibling);
        registry.removeID(0);
        registry.add(0, syncedGroup);
        editor.initPanel();
        assertTrue(editor.getLootGroup() == syncedGroup);
        assertTrue(editor.getSelectedEntry() == syncedEntry);
        assertEquals("7", editor.getWeightField().getRawText());
        assertEquals("/10 (70%)", editor.getWeightText().getText());

        // Delete entry resets selection
        assertTrue(editor.deleteEntry(e0));
        assertEquals(1, syncedGroup.size());
        assertEquals(-1, editor.getSelectedID());
        assertNull(editor.getSelectedEntry());
        assertNotNull(syncedGroup.getValue(e1));
    }

    // === 5. MiteStandardItems Loot Editor Callback Wiring ===

    @Test
    void miteStandardItemsWiresLootEditorCallbackWithoutTouchingItemSubclasses() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Method openLootEditor = MiteStandardItems.class.getDeclaredMethod("openLootEditor");
        openLootEditor.setAccessible(true);

        MiteStandardItems.registerLootEditorClient(calls::incrementAndGet);
        openLootEditor.invoke(null);
        assertEquals(1, calls.get());

        MiteStandardItems.registerLootEditorClient(null);
        openLootEditor.invoke(null);
        assertEquals(1, calls.get());
    }

    // === Helpers ===

    private static NBTTagCompound reassemble(List<Packet> packets) {
        try (BoundedFragmentAssembler assembler = EditorPayloadTransport.newAssembler()) {
            long now = 1L;
            for (Packet packet : packets) {
                byte[] wire = packet.toVanilla().data;
                QuestingFragment fragment = EditorPayloadTransport.decodeFragment(wire).orElseThrow();
                Optional<NBTTagCompound> done = EditorPayloadTransport.acceptAndDecode(assembler, fragment, now++);
                if (done.isPresent()) {
                    return done.get();
                }
            }
        }
        throw new AssertionError("Did not reassemble a complete NBT compound from " + packets.size() + " packet(s)");
    }

    private static QuestViewContext capturingContext(UUID questId, IQuest quest, List<Map<UUID, IQuest>> edits) {
        QuestDatabase db = new QuestDatabase();
        db.put(questId, quest);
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
                return questId;
            }

            @Override
            public boolean isEditMode() {
                return true;
            }

            @Override
            public boolean canUserEdit() {
                return true;
            }

            @Override
            public List<UUID> bookmarkedQuestIds() {
                return List.of();
            }

            @Override
            public void editQuests(Map<UUID, IQuest> quests) {
                edits.add(quests);
            }
        };
    }
}
