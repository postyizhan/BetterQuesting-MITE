package com.github.postyizhan.betterquesting.client.gui2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.IScene;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.SceneController;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.client.gui2.editors.GuiQuestEditor;
import com.github.postyizhan.betterquesting.client.gui2.editors.GuiQuestLinesEditor;
import com.github.postyizhan.betterquesting.client.gui2.party.GuiPartyInvite;
import com.github.postyizhan.betterquesting.client.gui2.party.GuiPartyManage;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.GuiEditLootEntry;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.GuiEditLootGroup;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskHunt;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskMeeting;
import com.github.postyizhan.betterquesting.client.gui2.standard.editors.tasks.GuiEditTaskScoreboard;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.standard.loot.LootEntry;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.tasks.ScoreOperation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class Batch2GuiRollbackAndNavTest {

    @AfterEach
    void tearDown() {
        SceneController.onGuiOpen(null);
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
    }

    @Test
    void sceneControllerClearsActiveSceneOnNonSceneGuiScreen() {
        IScene fakeScene = new FakeScene();
        SceneController.setActiveScene(fakeScene);
        assertSame(fakeScene, SceneController.getActiveScene());

        SceneController.onGuiOpen(new GuiScreen() {});
        assertNull(SceneController.getActiveScene());

        GuiScreenCanvas canvasScreen = new GuiScreenCanvas(null);
        SceneController.onGuiOpen(canvasScreen);
        assertSame(canvasScreen, SceneController.getActiveScene());

        SceneController.onGuiOpen(new GuiScreen() {});
        assertNull(SceneController.getActiveScene());
    }

    @Test
    void guiPartyInviteUnwrapsGuiPartyManageParentForCreateRedirect() throws Exception {
        GuiScreen root = new GuiScreen() {};
        GuiPartyManage manage = new GuiPartyManage(root, null);
        GuiPartyInvite fromManage = new GuiPartyInvite(manage, null);
        GuiPartyInvite fromRoot = new GuiPartyInvite(root, null);
        GuiPartyInvite fromNull = new GuiPartyInvite(null, null);

        Method helper = GuiPartyInvite.class.getDeclaredMethod("partyCreateParent");
        helper.setAccessible(true);

        assertSame(root, helper.invoke(fromManage));
        assertSame(root, helper.invoke(fromRoot));
        assertNull(helper.invoke(fromNull));
    }

    @Test
    void editTaskHuntMeetingScoreboardRevertNbtOnConfirmedDiscardEvenAfterResize() throws Exception {
        UUID questId = UUID.randomUUID();
        QuestInstance quest = new QuestInstance();
        QuestViewContext ctx = noopContext(questId, quest);

        // TaskHunt
        TaskHunt hunt = new TaskHunt();
        hunt.idName = "Zombie";
        hunt.required = 3;
        hunt.damageType = "arrow";
        NBTTagCompound huntBefore = (NBTTagCompound) hunt.writeToNBT(new NBTTagCompound()).copy();
        GuiEditTaskHunt huntEditor = new GuiEditTaskHunt(null, questId, quest, hunt, ctx);
        initScreen(huntEditor);
        hunt.required = 9;
        hunt.idName = "Skeleton";
        hunt.damageType = "magic";
        // Simulate window resize (must not overwrite constructor snapshot)
        initScreen(huntEditor);
        invokeConfirmedDiscard(huntEditor);
        assertEquals(huntBefore, hunt.writeToNBT(new NBTTagCompound()));

        // TaskHunt: sendChanges() refreshes baseline so discard reverts only unsent edits after commit
        huntEditor.sendChanges();
        hunt.required = 5;
        hunt.idName = "Creeper";
        hunt.damageType = "fire";
        NBTTagCompound huntCommitted = (NBTTagCompound) hunt.writeToNBT(new NBTTagCompound()).copy();
        huntEditor.sendChanges();
        hunt.required = 99;
        hunt.idName = "Enderman";
        invokeConfirmedDiscard(huntEditor);
        assertEquals(huntCommitted, hunt.writeToNBT(new NBTTagCompound()));

        // TaskMeeting
        TaskMeeting meeting = new TaskMeeting();
        meeting.idName = "Villager";
        meeting.amount = 2;
        meeting.range = 6;
        NBTTagCompound meetingBefore = (NBTTagCompound) meeting.writeToNBT(new NBTTagCompound()).copy();
        GuiEditTaskMeeting meetingEditor = new GuiEditTaskMeeting(null, questId, quest, meeting, ctx);
        initScreen(meetingEditor);
        meeting.idName = "Wolf";
        meeting.amount = 8;
        meeting.range = 20;
        initScreen(meetingEditor);
        invokeConfirmedDiscard(meetingEditor);
        assertEquals(meetingBefore, meeting.writeToNBT(new NBTTagCompound()));

        meeting.idName = "Cat";
        meeting.amount = 4;
        NBTTagCompound meetingCommitted = (NBTTagCompound) meeting.writeToNBT(new NBTTagCompound()).copy();
        meetingEditor.sendChanges();
        meeting.idName = "Sheep";
        meeting.amount = 42;
        invokeConfirmedDiscard(meetingEditor);
        assertEquals(meetingCommitted, meeting.writeToNBT(new NBTTagCompound()));

        // TaskScoreboard
        TaskScoreboard scoreboard = new TaskScoreboard();
        scoreboard.scoreDisp = "Kills";
        scoreboard.scoreName = "player_kills";
        scoreboard.operation = ScoreOperation.MORE_OR_EQUAL;
        scoreboard.target = 5;
        NBTTagCompound sbBefore = (NBTTagCompound) scoreboard.writeToNBT(new NBTTagCompound()).copy();
        GuiEditTaskScoreboard sbEditor = new GuiEditTaskScoreboard(null, questId, quest, scoreboard, ctx);
        initScreen(sbEditor);
        scoreboard.scoreDisp = "Deaths";
        scoreboard.scoreName = "player_deaths";
        scoreboard.operation = ScoreOperation.LESS_THAN;
        scoreboard.target = 99;
        initScreen(sbEditor);
        invokeConfirmedDiscard(sbEditor);
        assertEquals(sbBefore, scoreboard.writeToNBT(new NBTTagCompound()));

        scoreboard.scoreDisp = "Wins";
        scoreboard.target = 10;
        NBTTagCompound sbCommitted = (NBTTagCompound) scoreboard.writeToNBT(new NBTTagCompound()).copy();
        sbEditor.sendChanges();
        scoreboard.scoreDisp = "Losses";
        scoreboard.target = 77;
        invokeConfirmedDiscard(sbEditor);
        assertEquals(sbCommitted, scoreboard.writeToNBT(new NBTTagCompound()));
    }

    @Test
    void questEditorSkipsSaveOnDiscardAndIgnoresUnchangedClicks() throws Exception {
        UUID questId = UUID.randomUUID();
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.NAME, "Original Name");
        quest.setProperty(NativeProps.DESC, "Original Desc");
        AtomicInteger edits = new AtomicInteger();
        QuestDatabase db = new QuestDatabase();
        db.put(questId, quest);

        QuestViewContext ctx = new QuestViewContext() {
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
                return null;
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
                edits.incrementAndGet();
            }
        };

        GuiQuestEditor editor = new GuiQuestEditor(null, questId, ctx) {
            @Override
            public void doClose() {
                onGuiClosed();
            }
        };
        initScreen(editor);

        // Unrelated mouse click with unchanged text must not send edit packets
        editor.onMouseClick(0, 0, 0);
        assertEquals(0, edits.get());

        // Edit text, press Esc -> click "Yes" (mouse down + release) on PopChoice -> zero saves
        List<PanelTextField> fields = collectPanels(editor, PanelTextField.class);
        fields.get(0).setText("Discarded Name");
        fields.get(1).setText("Discarded Desc");
        editor.keyTyped('\u001b', 1);
        PanelButton yesButton = findPopupYesButton(editor);
        int yesX = yesButton.getTransform().getX() + yesButton.getTransform().getWidth() / 2;
        int yesY = yesButton.getTransform().getY() + yesButton.getTransform().getHeight() / 2;
        editor.onMouseClick(yesX, yesY, 0);
        assertEquals(0, edits.get(), "Mouse-down on PopChoice Yes must not save pending text");
        editor.onMouseRelease(yesX, yesY, 0);

        assertEquals(0, edits.get());
        assertEquals("Original Name", quest.getProperty(NativeProps.NAME));
        assertEquals("Original Desc", quest.getProperty(NativeProps.DESC));

        // Re-initializing resets discarding flag so subsequent close saves normally
        initScreen(editor);
        fields = collectPanels(editor, PanelTextField.class);
        fields.get(0).setText("Saved Name");
        editor.onGuiClosed();
        assertEquals(1, edits.get());
        assertEquals("Saved Name", quest.getProperty(NativeProps.NAME));
    }

    @Test
    void questLinesEditorSkipsSaveOnDiscardAndIgnoresUnchangedClicks() throws Exception {
        UUID lineId = UUID.randomUUID();
        QuestLine line = new QuestLine();
        line.setProperty(NativeProps.NAME, "Original Line");
        line.setProperty(NativeProps.DESC, "Original Line Desc");
        AtomicInteger edits = new AtomicInteger();
        QuestDatabase db = new QuestDatabase();
        List<Map.Entry<UUID, IQuestLine>> lines = List.of(new AbstractMap.SimpleEntry<>(lineId, line));

        QuestViewContext ctx = new QuestViewContext() {
            @Override
            public IQuestDatabase questDatabase() {
                return db;
            }

            @Override
            public List<Map.Entry<UUID, IQuestLine>> questLines() {
                return lines;
            }

            @Override
            public UUID viewerId() {
                return null;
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
            public void editChapter(UUID id, IQuestLine updated) {
                edits.incrementAndGet();
            }
        };

        GuiQuestLinesEditor editor = new GuiQuestLinesEditor(null, ctx) {
            @Override
            public void doClose() {
                onGuiClosed();
            }
        };
        initScreen(editor);

        Field selIdField = GuiQuestLinesEditor.class.getDeclaredField("selID");
        selIdField.setAccessible(true);
        selIdField.set(editor, lineId);
        initScreen(editor);

        // Unrelated click with unchanged text must not emit editChapter
        editor.onMouseClick(0, 0, 0);
        assertEquals(0, edits.get());

        // Edit text, press Esc -> click "Yes" (mouse down + release) on PopChoice -> zero saves
        List<PanelTextField> fields = collectPanels(editor, PanelTextField.class);
        fields.get(0).setText("Discarded Line");
        fields.get(1).setText("Discarded Line Desc");
        editor.keyTyped('\u001b', 1);
        PanelButton yesButton = findPopupYesButton(editor);
        int yesX = yesButton.getTransform().getX() + yesButton.getTransform().getWidth() / 2;
        int yesY = yesButton.getTransform().getY() + yesButton.getTransform().getHeight() / 2;
        editor.onMouseClick(yesX, yesY, 0);
        assertEquals(0, edits.get(), "Mouse-down on PopChoice Yes must not save pending text");
        editor.onMouseRelease(yesX, yesY, 0);

        assertEquals(0, edits.get());
        assertEquals("Original Line", line.getUnlocalisedName());
        assertEquals("Original Line Desc", line.getUnlocalisedDescription());

        // Re-initializing resets discarding flag so subsequent close saves normally
        initScreen(editor);
        fields = collectPanels(editor, PanelTextField.class);
        fields.get(0).setText("Saved Line");
        editor.onGuiClosed();
        assertEquals(1, edits.get());
        assertEquals("Saved Line", line.getUnlocalisedName());
    }

    @Test
    void lootGroupEditorRevertsUnsentNameAndWeightOnDiscardWithoutSendingOrWipingOthers() throws Exception {
        LootRegistry registry = new LootRegistry();
        LootGroup g0 = new LootGroup();
        g0.name = "Common";
        g0.weight = 2;
        LootGroup g1 = new LootGroup();
        g1.name = "Rare";
        g1.weight = 5;
        registry.add(0, g0);
        registry.add(1, g1);

        AtomicInteger sends = new AtomicInteger();
        GuiEditLootGroup editor = new GuiEditLootGroup(null, registry, sends::incrementAndGet);
        initScreen(editor);

        editor.selectGroup(0);
        editor.getNameField().setText("");
        editor.getNameField().writeText("DraftCommon");
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("9");
        assertEquals("DraftCommon", g0.name);
        assertEquals(9, g0.weight);

        // Window resize must not overwrite saved baseline
        initScreen(editor);
        invokeConfirmedDiscard(editor);

        assertEquals(0, sends.get());
        assertEquals("Common", g0.name);
        assertEquals(2, g0.weight);
        assertEquals("Rare", g1.name);
        assertEquals(5, g1.weight);
        assertEquals(2, registry.size());
        assertEquals(-1, editor.getSelectedID());
        assertNull(editor.getSelectedGroup());

        // Sending updates baseline so a subsequent discard reverts only changes after send
        editor.selectGroup(0);
        editor.getNameField().setText("");
        editor.getNameField().writeText("SavedCommon");
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("4");
        editor.sendChanges();
        assertEquals(1, sends.get());

        editor.getNameField().setText("");
        editor.getNameField().writeText("UnsentAfterSave");
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("12");
        invokeConfirmedDiscard(editor);

        assertEquals(1, sends.get());
        assertEquals("SavedCommon", g0.name);
        assertEquals(4, g0.weight);
    }

    @Test
    void lootEntryEditorRevertsUnsentWeightOnDiscardWithoutSendingOrWipingOthers() throws Exception {
        LootRegistry registry = new LootRegistry();
        LootGroup group = new LootGroup();
        group.name = "Treasure";
        group.weight = 10;
        LootEntry e0 = new LootEntry();
        e0.weight = 3;
        LootEntry e1 = new LootEntry();
        e1.weight = 7;
        group.add(0, e0);
        group.add(1, e1);
        registry.add(0, group);

        AtomicInteger sends = new AtomicInteger();
        GuiEditLootEntry editor = new GuiEditLootEntry(null, registry, 0, sends::incrementAndGet);
        initScreen(editor);

        editor.selectEntry(0);
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("11");
        assertEquals(11, e0.weight);

        // Window resize must not overwrite saved baseline
        initScreen(editor);
        invokeConfirmedDiscard(editor);

        assertEquals(0, sends.get());
        assertEquals(3, e0.weight);
        assertEquals(7, e1.weight);
        assertEquals(2, group.size());
        assertEquals(-1, editor.getSelectedID());
        assertNull(editor.getSelectedEntry());

        // Sending updates baseline so a subsequent discard reverts only changes after send
        editor.selectEntry(0);
        editor.getWeightField().setText("");
        editor.getWeightField().writeText("6");
        editor.sendChanges();
        assertEquals(1, sends.get());

        editor.getWeightField().setText("");
        editor.getWeightField().writeText("15");
        invokeConfirmedDiscard(editor);

        assertEquals(1, sends.get());
        assertEquals(6, e0.weight);
        assertEquals(7, e1.weight);
    }

    private static final class FakeScene extends CanvasEmpty implements IScene {
        FakeScene() {
            super(new GuiRectangle(0, 0, 10, 10));
        }

        @Override
        public void openPopup(IGuiPanel panel) {
        }

        @Override
        public void closePopup() {
        }
    }

    private static void initScreen(GuiScreenCanvas screen) {
        SceneController.onGuiOpen(screen);
        PEventBroadcaster.INSTANCE.onGuiOpen(screen);
        screen.width = 640;
        screen.height = 480;
        screen.initPanel();
    }

    private static PanelButton findPopupYesButton(GuiScreenCanvas screen) throws Exception {
        Field popupField = GuiScreenCanvas.class.getDeclaredField("popup");
        popupField.setAccessible(true);
        IGuiCanvas popup = (IGuiCanvas) popupField.get(screen);
        List<PanelButton> buttons = collectPanels(popup, PanelButton.class);
        assertEquals(2, buttons.size(), "Expected Yes/No buttons in PopChoice");
        return buttons.get(0);
    }

    private static void invokeConfirmedDiscard(GuiScreenCanvas screen) throws Exception {
        Method method = GuiScreenCanvas.class.getDeclaredMethod("onConfirmedDiscard");
        method.setAccessible(true);
        method.invoke(screen);
    }

    private static <T extends IGuiPanel> List<T> collectPanels(IGuiCanvas root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collectRecursive(root.getChildren(), type, out);
        return out;
    }

    private static <T extends IGuiPanel> void collectRecursive(
        List<IGuiPanel> panels,
        Class<T> type,
        List<T> out
    ) {
        for (IGuiPanel panel : panels) {
            if (type.isInstance(panel)) {
                out.add(type.cast(panel));
            }
            if (panel instanceof IGuiCanvas canvas) {
                collectRecursive(canvas.getChildren(), type, out);
            }
        }
    }

    private static QuestViewContext noopContext(UUID questId, IQuest quest) {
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
        };
    }
}
