package com.github.postyizhan.betterquesting.client.gui2.editors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.notifications.NoticeConfig;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorAction;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorActionRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.QuestNotification;
import com.github.postyizhan.betterquesting.client.gui2.GuiHome;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuest;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuestLines;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class M4Batch3CoreEditorsTest {
    private RecordingContext context;
    private UUID line1Id;
    private UUID line2Id;
    private QuestLine line1;
    private QuestLine line2;
    private UUID q1Id;
    private UUID q2Id;
    private QuestInstance q1;
    private QuestInstance q2;

    @BeforeEach
    void setUp() {
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
        QuestNotification.resetNotices();
        GuiHome.resetSessionState();
        GuiQuestLines.resetSessionState();
        GuiQuest.resetSessionState();
        BQ_Settings.questNotices = true;
        BQ_Settings.notificationStyle = "classic";

        context = new RecordingContext();
        q1Id = UUID.randomUUID();
        q2Id = UUID.randomUUID();
        q1 = new QuestInstance();
        q1.setProperty(NativeProps.NAME, "Quest One");
        q1.setProperty(NativeProps.DESC, "Desc One");
        q2 = new QuestInstance();
        q2.setProperty(NativeProps.NAME, "Quest Two");
        q2.setProperty(NativeProps.DESC, "Desc Two");
        context.db.put(q1Id, q1);
        context.db.put(q2Id, q2);

        line1Id = UUID.randomUUID();
        line2Id = UUID.randomUUID();
        line1 = new QuestLine();
        line1.setProperty(NativeProps.NAME, "Chapter One");
        line1.setProperty(NativeProps.DESC, "Chapter Desc One");
        line1.put(q1Id, new QuestLineEntry(0, 0, 24, 24));

        line2 = new QuestLine();
        line2.setProperty(NativeProps.NAME, "Chapter Two");
        line2.setProperty(NativeProps.DESC, "Chapter Desc Two");

        context.lines.add(new AbstractMap.SimpleEntry<>(line1Id, line1));
        context.lines.add(new AbstractMap.SimpleEntry<>(line2Id, line2));
    }

    @AfterEach
    void tearDown() {
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
        QuestNotification.resetNotices();
        GuiHome.resetSessionState();
        GuiQuestLines.resetSessionState();
        GuiQuest.resetSessionState();
    }

    // === 1. TextEditorSyntaxHighlighter ===

    @Test
    void syntaxHighlighterColorsCodesAndTagsWithMonotonicCursorMap() {
        TextEditorSyntaxHighlighter hl = new TextEditorSyntaxHighlighter();
        String source = "&aHi [url]http://x[/url] &#FF00AA! [img height=100]a:b[/img] [unknown]";
        PanelTextField.TextDisplayText display = hl.apply(source);

        assertNotNull(display);
        String rendered = display.getText();
        assertTrue(rendered.contains("\u00a7a&\u00a7aa"));
        assertTrue(rendered.contains("\u00a7c[url]\u00a7r"));
        assertTrue(rendered.contains("\u00a7c[/url]\u00a7r"));
        assertTrue(rendered.contains("\u00a7x\u00a7F\u00a7F\u00a70\u00a70\u00a7A\u00a7A"));
        assertTrue(rendered.contains("\u00a7c[img height=100]\u00a7r"));
        assertTrue(rendered.contains("\u00a7c[/img]\u00a7r"));
        assertFalse(rendered.contains("\u00a7c[unknown]"));

        for (int i = 0; i < source.length(); i++) {
            assertTrue(display.getDisplayIndex(i) <= display.getDisplayIndex(i + 1),
                "sourceToDisplay must be non-decreasing at " + i);
        }
        assertEquals(rendered.length(), display.getDisplayIndex(source.length()));
        // Round-trip check for non-formatting plain characters
        int plainIdx = source.indexOf("Hi");
        assertEquals(plainIdx, display.getSourceIndex(display.getDisplayIndex(plainIdx)));
    }

    // === 2. GuiTextEditor ===

    @Test
    void guiTextEditorInsertsMacroAndCallsBackOnClose() {
        AtomicReference<String> saved = new AtomicReference<>();
        GuiTextEditor editor = new GuiTextEditor(null, "hello", true, saved::set);
        initScreen(editor);

        List<PanelButton> allButtons = collectPanels(editor, PanelButton.class);
        assertTrue(allButtons.stream().anyMatch(b -> b.getButtonID() == 3),
            "imageSupport=true should show Select Image button");
        long actionCount = allButtons.stream().filter(b -> b.getButtonID() == 2).count();
        assertEquals(TextEditorActionRegistry.getAll().size() + 1, actionCount,
            "imageSupport=true should add IMAGE_MACRO plus all registry actions");

        PanelButtonStorage<?> hyperlinkBtn = allButtons.stream()
            .filter(b -> b instanceof PanelButtonStorage<?> s
                && s.getStoredValue() instanceof TextEditorAction a
                && "betterquesting.editor.macro.hyperlink".equals(a.getTranslationKey()))
            .map(b -> (PanelButtonStorage<?>) b)
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(hyperlinkBtn));
        assertTrue(editor.getRawText().contains("[url]"), "Hyperlink macro should insert [url]");
        assertTrue(editor.getRawText().contains("[/url]"), "Hyperlink macro should insert [/url]");

        editor.onGuiClosed();
        assertEquals(editor.getRawText(), saved.get());
    }

    @Test
    void guiTextEditorWithoutImageSupportHidesImageButtons() {
        GuiTextEditor editor = new GuiTextEditor(null, "plain", false, null);
        initScreen(editor);

        List<PanelButton> allButtons = collectPanels(editor, PanelButton.class);
        assertFalse(allButtons.stream().anyMatch(b -> b.getButtonID() == 3));
        assertEquals(TextEditorActionRegistry.getAll().size(),
            allButtons.stream().filter(b -> b.getButtonID() == 2).count());
    }

    // === 3. GuiQuestLinesEditor ===

    @Test
    void questLinesEditorCreateSelectDeleteReorderAndVisibilitySavesImmediately() throws Exception {
        GuiQuestLinesEditor editor = new GuiQuestLinesEditor(null, context);
        initScreen(editor);

        // Create new chapter
        PanelButton btnNew = findButtonById(editor, 1);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(btnNew));
        assertEquals(1, context.createdChapters);

        // Select line1
        List<PanelButtonStorage<?>> selectBtns = collectButtonsById(editor, 5);
        assertEquals(2, selectBtns.size());
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(selectBtns.get(0)));

        // Cycle visibility -> must immediately call editChapter (upstream bug fix)
        EnumQuestVisibility beforeVis = line1.getProperty(NativeProps.VISIBILITY);
        PanelButton btnVis = findButtonById(editor, 9);
        PanelButton btnDesign = findButtonById(editor, 4);
        assertFalse(btnVis.getTransform().getY() == btnDesign.getTransform().getY(),
            "btnVis and btnDesign must not overlap vertically");
        btnVis.onButtonClick();
        assertTrue(context.editedChapters.contains(line1Id),
            "Cycling visibility must immediately dispatch editChapter");
        assertEquals(EnumQuestVisibility.values()[(beforeVis.ordinal() + 1) % EnumQuestVisibility.values().length],
            line1.getProperty(NativeProps.VISIBILITY));

        // Move line2 up (index 1 -> swapped with index 0)
        List<PanelButtonStorage<?>> moveUpBtns = collectButtonsById(editor, 7);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(moveUpBtns.get(1)));
        assertEquals(List.of(line2Id, line1Id), context.lastReorder);

        // Delete line2
        List<PanelButtonStorage<?>> delBtns = collectButtonsById(editor, 6);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(delBtns.get(1)));
        assertEquals(List.of(line2Id), context.deletedChapters);

        // Import opens GuiImporters (no longer falls back to PopMessage)
        PanelButton btnImport = findButtonById(editor, 2);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(btnImport));
        assertNull(getPopup(editor));
    }

    // === 4. GuiQuestLineAddRemove ===

    @Test
    void questLineAddRemoveAddsNonOverlappingRemovesAndDeletesMissingErrorEntry() {
        UUID missingId = UUID.randomUUID();
        line1.put(missingId, new QuestLineEntry(100, 100, 24, 24));

        GuiQuestLineAddRemove screen = new GuiQuestLineAddRemove(null, line1Id, line1, context);
        initScreen(screen);

        // Add q2 (q1 already occupies (0,0) size 24 -> q2 should be placed at (24,24))
        List<PanelButtonStorage<?>> addBtns = collectButtonsById(screen, 2);
        PanelButtonStorage<?> addQ2 = addBtns.stream()
            .filter(b -> q2Id.equals(((Map.Entry<?, ?>) b.getStoredValue()).getKey()))
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(addQ2));
        assertNotNull(line1.get(q2Id));
        assertEquals(24, line1.get(q2Id).getPosX());
        assertEquals(24, line1.get(q2Id).getPosY());
        assertTrue(context.editedChapters.contains(line1Id));

        // Remove q1
        screen.refreshGui();
        List<PanelButtonStorage<?>> remBtns = collectButtonsById(screen, 3);
        PanelButtonStorage<?> remQ1 = remBtns.stream()
            .filter(b -> q1Id.equals(((Map.Entry<?, ?>) b.getStoredValue()).getKey()))
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(remQ1));
        assertNull(line1.get(q1Id));

        // [ERROR] delete missing entry
        List<PanelButtonStorage<?>> errBtns = collectButtonsById(screen, 6);
        assertEquals(1, errBtns.size());
        assertEquals("[ERROR]", errBtns.get(0).getText());
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(errBtns.get(0)));
        assertTrue(context.deletedQuests.contains(missingId));
    }

    // === 5. GuiQuestEditor ===

    @Test
    void questEditorCyclesVisibilityLogicAndSavesTextEdits() throws Exception {
        GuiQuestEditor editor = new GuiQuestEditor(null, q1Id, context);
        initScreen(editor);

        // Check buttons present
        for (int id : List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)) {
            assertNotNull(findButtonById(editor, id), "Expected button id " + id);
        }

        // Cycle visibility & logic
        EnumQuestVisibility visBefore = q1.getProperty(NativeProps.VISIBILITY);
        EnumLogic logicBefore = q1.getProperty(NativeProps.LOGIC_QUEST);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(editor, 5)));
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(editor, 6)));
        assertEquals(EnumQuestVisibility.values()[(visBefore.ordinal() + 1) % EnumQuestVisibility.values().length],
            q1.getProperty(NativeProps.VISIBILITY));
        assertEquals(EnumLogic.values()[(logicBefore.ordinal() + 1) % EnumLogic.values().length],
            q1.getProperty(NativeProps.LOGIC_QUEST));
        assertTrue(context.editedQuests.contains(q1Id));

        // Update name & desc fields and save on close
        context.editedQuests.clear();
        List<PanelTextField> fields = collectPanels(editor, PanelTextField.class);
        assertEquals(2, fields.size());
        fields.get(0).setText("Renamed Quest");
        fields.get(1).setText("Renamed Desc");
        editor.onGuiClosed();
        assertEquals("Renamed Quest", q1.getProperty(NativeProps.NAME));
        assertEquals("Renamed Desc", q1.getProperty(NativeProps.DESC));
        assertTrue(context.editedQuests.contains(q1Id));

        // Advanced & Icon fall back to PopMessage when unregistered
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(editor, 4)));
        assertTrue(getPopup(editor) instanceof PopMessage);
        editor.closePopup();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(editor, 8)));
        assertTrue(getPopup(editor) instanceof PopMessage);
    }

    // === 6. GuiPrerequisiteEditor ===

    @Test
    void prerequisiteEditorAddCycleTypeAndRemove() {
        GuiPrerequisiteEditor editor = new GuiPrerequisiteEditor(null, q1Id, q1, context);
        initScreen(editor);

        // Add q2 as prerequisite
        PanelButtonStorage<?> addQ2 = collectButtonsById(editor, 2).stream()
            .filter(b -> q2Id.equals(((Map.Entry<?, ?>) b.getStoredValue()).getKey()))
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(addQ2));
        assertTrue(q1.getRequirements().contains(q2Id));
        assertEquals(RequirementType.NORMAL, q1.getRequirementType(q2Id));

        // Cycle NORMAL -> IMPLICIT -> HIDDEN -> NORMAL
        editor.refreshGui();
        PanelButtonStorage<?> btnType = collectButtonsById(editor, 6).get(0);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(btnType));
        assertEquals(RequirementType.IMPLICIT, q1.getRequirementType(q2Id));
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(btnType));
        assertEquals(RequirementType.HIDDEN, q1.getRequirementType(q2Id));
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(btnType));
        assertEquals(RequirementType.NORMAL, q1.getRequirementType(q2Id));

        // Remove q2
        PanelButtonStorage<?> btnRem = collectButtonsById(editor, 3).get(0);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(btnRem));
        assertFalse(q1.getRequirements().contains(q2Id));
    }

    // === 7. GuiTaskEditor & GuiRewardEditor ===

    @Test
    void taskAndRewardEditorsAddAndRemoveFromRegistries() throws Exception {
        ResourceKey taskId = ResourceKey.parse("test_m4b3:dummy_task_" + UUID.randomUUID());
        ResourceKey rewardId = ResourceKey.parse("test_m4b3:dummy_reward_" + UUID.randomUUID());
        if (TaskRegistry.INSTANCE.getFactory(taskId) == null) {
            TaskRegistry.INSTANCE.register(new DummyTaskFactory(taskId));
        }
        if (RewardRegistry.INSTANCE.getFactory(rewardId) == null) {
            RewardRegistry.INSTANCE.register(new DummyRewardFactory(rewardId));
        }

        GuiTaskEditor taskEditor = new GuiTaskEditor(null, q1Id, q1, context);
        initScreen(taskEditor);
        PanelButtonStorage<?> addTaskBtn = collectButtonsById(taskEditor, 1).stream()
            .filter(b -> b.getStoredValue() instanceof IFactoryData<?, ?> f && taskId.equals(f.getRegistryName()))
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(addTaskBtn));
        assertEquals(1, q1.getTasks().size());
        assertTrue(context.editedQuests.contains(q1Id));

        taskEditor.refreshGui();
        PanelButtonStorage<?> editTaskBtn = collectButtonsById(taskEditor, 3).get(0);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(editTaskBtn));
        assertTrue(getPopup(taskEditor) instanceof PopMessage);

        PanelButtonStorage<?> remTaskBtn = collectButtonsById(taskEditor, 2).get(0);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(remTaskBtn));
        assertEquals(0, q1.getTasks().size());

        GuiRewardEditor rewardEditor = new GuiRewardEditor(null, q1Id, q1, context);
        initScreen(rewardEditor);
        PanelButtonStorage<?> addRewBtn = collectButtonsById(rewardEditor, 1).stream()
            .filter(b -> b.getStoredValue() instanceof IFactoryData<?, ?> f && rewardId.equals(f.getRegistryName()))
            .findFirst()
            .orElseThrow();
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(addRewBtn));
        assertEquals(1, q1.getRewards().size());

        rewardEditor.refreshGui();
        PanelButtonStorage<?> remRewBtn = collectButtonsById(rewardEditor, 2).get(0);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(remRewBtn));
        assertEquals(0, q1.getRewards().size());
    }

    // === 8. GuiQuestNotificationSettings & NoticeConfig.fromQuest ===

    @Test
    void questNotificationSettingsOverridesResetsAndNoticeConfigReadsParticleAndAnimation() {
        GuiQuestNotificationSettings screen = new GuiQuestNotificationSettings(null, q1Id, q1, context);
        initScreen(screen);

        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 1))); // style -> title
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 2))); // icon -> yes
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 3))); // anim -> none
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 3))); // anim -> fly_in
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 4))); // particle -> none
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 4))); // particle -> confetti
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 29))); // count +1 -> 0
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 29))); // count +5 -> 5
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 15))); // dur -> 1.0

        assertEquals("title", q1.getProperty(NativeProps.NOTIFICATION_STYLE));
        assertEquals("yes", q1.getProperty(NativeProps.NOTIFICATION_SHOW_ICON));
        assertEquals("fly_in", q1.getProperty(NativeProps.COMPLETION_ANIMATION));
        assertEquals("confetti", q1.getProperty(NativeProps.COMPLETION_PARTICLE));
        assertEquals(5, q1.getProperty(NativeProps.PARTICLE_COUNT));
        assertEquals(1.0F, q1.getProperty(NativeProps.NOTIFICATION_DURATION));
        assertTrue(context.editedQuests.contains(q1Id));

        NoticeConfig cfg = NoticeConfig.fromQuest(q1);
        assertEquals("confetti", cfg.particle);
        assertEquals("fly_in", cfg.animation);
        assertEquals(5, cfg.particleCount);
        assertTrue(QuestNotification.wouldShow(cfg));

        // Reset restores all sentinel defaults
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 30)));
        assertEquals("default", q1.getProperty(NativeProps.NOTIFICATION_STYLE));
        assertEquals("default", q1.getProperty(NativeProps.COMPLETION_PARTICLE));
        assertEquals("default", q1.getProperty(NativeProps.COMPLETION_ANIMATION));
        assertEquals(-1, q1.getProperty(NativeProps.PARTICLE_COUNT));
        assertEquals(-1F, q1.getProperty(NativeProps.NOTIFICATION_DURATION));
        assertEquals(Integer.MIN_VALUE, q1.getProperty(NativeProps.NOTIFICATION_POS_X));
    }

    @Test
    void questLinesEditorDisablesInputsWithoutSelectionAndPreservesLocalEditAcrossInitPanel() throws Exception {
        // Fresh snapshot provider simulating remote client returning stale pre-edit copies
        RecordingContext staleCtx = new RecordingContext() {
            @Override
            public List<Map.Entry<UUID, IQuestLine>> questLines() {
                QuestLine copy = new QuestLine();
                copy.readFromNBT(line1.writeToNBT(new NBTTagCompound()));
                copy.setProperty(NativeProps.DESC, "Stale Snapshot Desc");
                return List.of(new AbstractMap.SimpleEntry<>(line1Id, copy));
            }
        };
        staleCtx.db.put(q1Id, q1);

        GuiQuestLinesEditor editor = new GuiQuestLinesEditor(null, staleCtx);
        initScreen(editor);

        // No chapter selected -> tfName, tfDesc, and "Aa" (id=8) must be disabled
        List<PanelTextField> initialFields = collectPanels(editor, PanelTextField.class);
        assertEquals(2, initialFields.size());
        assertFalse(initialFields.get(0).isActive());
        assertFalse(initialFields.get(1).isActive());
        assertFalse(findButtonById(editor, 8).isActive());

        // Select line1 -> inputs become active
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(collectButtonsById(editor, 5).get(0)));
        List<PanelTextField> selectedFields = collectPanels(editor, PanelTextField.class);
        assertTrue(selectedFields.get(0).isActive());
        assertTrue(selectedFields.get(1).isActive());
        assertTrue(findButtonById(editor, 8).isActive());

        // Open GuiTextEditor via "Aa" callback semantics (simulate commit then immediate return initPanel)
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(editor, 8)));
        // Invoke callback directly on the editor's created GuiTextEditor logic using reflection on case 8 flow
        Field selField = GuiQuestLinesEditor.class.getDeclaredField("selected");
        selField.setAccessible(true);
        IQuestLine selectedCopy = (IQuestLine) selField.get(editor);
        selectedCopy.setProperty(NativeProps.DESC, "Fresh Edited Desc");
        Field suppressField = GuiQuestLinesEditor.class.getDeclaredField("suppressNextSync");
        suppressField.setAccessible(true);
        suppressField.setBoolean(editor, true);

        // Return from sub-screen triggers initPanel() -> must preserve edited desc, not stale snapshot
        initScreen(editor);
        List<PanelTextField> returnedFields = collectPanels(editor, PanelTextField.class);
        assertEquals("Fresh Edited Desc", returnedFields.get(1).getRawText());

        // Once S2C refreshGui() arrives, sync resumes normally
        editor.refreshGui();
        assertEquals("Stale Snapshot Desc", returnedFields.get(1).getRawText());
    }

    @Test
    void questNotificationSettingsResetRemovesPreviouslySetConfettiIcon() {
        NBTTagCompound questTag = q1.writeToNBT(new NBTTagCompound());
        NBTTagCompound props = questTag.getCompoundTag("properties");
        NBTTagCompound bq = props.getCompoundTag("betterquesting");
        NBTTagCompound iconTag = new NBTTagCompound();
        iconTag.setString("id", "");
        iconTag.setInteger("Count", 1);
        iconTag.setInteger("Damage", 0);
        bq.setTag("confetti_icon", iconTag);
        props.setTag("betterquesting", bq);
        questTag.setTag("properties", props);
        q1.readFromNBT(questTag);
        assertTrue(q1.hasProperty(NativeProps.CONFETTI_ICON));

        GuiQuestNotificationSettings screen = new GuiQuestNotificationSettings(null, q1Id, q1, context);
        initScreen(screen);

        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(screen, 30)));
        assertFalse(q1.hasProperty(NativeProps.CONFETTI_ICON));
        assertNull(q1.getProperty(NativeProps.CONFETTI_ICON));
    }

    @Test
    void guiTextEditorSkipsCallbackOnConfirmedDiscardAndSavesOnDone() throws Exception {
        AtomicReference<String> discarded = new AtomicReference<>("UNCHANGED");
        GuiTextEditor discardEditor = new GuiTextEditor(null, "draft", false, discarded::set);
        initScreen(discardEditor);
        discardEditor.onConfirmedDiscard();
        discardEditor.onGuiClosed();
        assertEquals("UNCHANGED", discarded.get());

        AtomicReference<String> saved = new AtomicReference<>();
        GuiTextEditor saveEditor = new GuiTextEditor(null, "final", false, saved::set);
        initScreen(saveEditor);
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(findButtonById(saveEditor, 0)));
        saveEditor.onGuiClosed();
        assertEquals("final", saved.get());
    }

    @Test
    void prerequisiteEditorBlocksSelfPrerequisite() {
        GuiPrerequisiteEditor editor = new GuiPrerequisiteEditor(null, q1Id, q1, context);
        initScreen(editor);

        PanelButtonStorage<?> addSelf = collectButtonsById(editor, 2).stream()
            .filter(b -> q1Id.equals(((Map.Entry<?, ?>) b.getStoredValue()).getKey()))
            .findFirst()
            .orElseThrow();
        assertFalse(addSelf.isActive(), "Self-prerequisite button must be inactive");
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(addSelf));
        assertFalse(q1.getRequirements().contains(q1Id), "Self-prerequisite must not be added");
    }

    // === 9. Tier 1 EDIT_MODE entry-point visibility ===

    @Test
    void tier1EditButtonsRespectCanUserEdit() {
        String editLabel = QuestTranslation.translate("betterquesting.btn.edit");
        String designLabel = QuestTranslation.translate("betterquesting.btn.designer");

        // GuiHome
        context.editable = false;
        GuiHome homeReadOnly = new GuiHome(null, context);
        initScreen(homeReadOnly);
        assertFalse(collectPanels(homeReadOnly, PanelButton.class).stream().anyMatch(b -> b.getButtonID() == 4));

        context.editable = true;
        GuiHome homeEdit = new GuiHome(null, context);
        initScreen(homeEdit);
        assertTrue(collectPanels(homeEdit, PanelButton.class).stream().anyMatch(b -> b.getButtonID() == 4));

        // GuiQuestLines
        context.editable = false;
        GuiQuestLines linesReadOnly = new GuiQuestLines(null, context);
        initScreen(linesReadOnly);
        assertFalse(hasButtonWithTooltip(linesReadOnly, editLabel));
        assertFalse(hasButtonWithTooltip(linesReadOnly, designLabel));

        context.editable = true;
        GuiQuestLines linesEdit = new GuiQuestLines(null, context);
        initScreen(linesEdit);
        assertTrue(hasButtonWithTooltip(linesEdit, editLabel));
        assertTrue(hasButtonWithTooltip(linesEdit, designLabel));

        // GuiQuest
        context.editable = false;
        GuiQuest questReadOnly = new GuiQuest(null, q1Id, context);
        initScreen(questReadOnly);
        assertFalse(collectPanels(questReadOnly, PanelButton.class).stream().anyMatch(b -> b.getButtonID() == 1));
        assertEquals(200, findButtonById(questReadOnly, 0).getTransform().getWidth());

        context.editable = true;
        GuiQuest questEdit = new GuiQuest(null, q1Id, context);
        initScreen(questEdit);
        assertTrue(collectPanels(questEdit, PanelButton.class).stream().anyMatch(b -> b.getButtonID() == 1));
        assertEquals(100, findButtonById(questEdit, 0).getTransform().getWidth());
    }

    // === Helpers ===

    private static void initScreen(GuiScreenCanvas screen) {
        PEventBroadcaster.INSTANCE.onGuiOpen(screen);
        screen.width = 640;
        screen.height = 480;
        screen.initPanel();
        pumpSearches(screen);
    }

    private static void pumpSearches(IGuiCanvas root) {
        for (com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasSearch<?, ?> search
            : collectPanels(root, com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasSearch.class)) {
            search.stepSearch();
        }
    }

    private static PanelButton findButtonById(GuiScreenCanvas screen, int id) {
        return collectPanels(screen, PanelButton.class).stream()
            .filter(b -> b.getButtonID() == id)
            .findFirst()
            .orElseThrow(() -> new AssertionError("Missing button id " + id));
    }

    private static List<PanelButtonStorage<?>> collectButtonsById(GuiScreenCanvas screen, int id) {
        List<PanelButtonStorage<?>> out = new ArrayList<>();
        for (PanelButton btn : collectPanels(screen, PanelButton.class)) {
            if (btn.getButtonID() == id && btn instanceof PanelButtonStorage<?> storage) {
                out.add(storage);
            }
        }
        return out;
    }

    private static boolean hasButtonWithTooltip(GuiScreenCanvas screen, String tooltip) {
        return collectPanels(screen, PanelButton.class).stream().anyMatch(b -> {
            int cx = b.getTransform().getX() + Math.max(0, b.getTransform().getWidth() / 2);
            int cy = b.getTransform().getY() + Math.max(0, b.getTransform().getHeight() / 2);
            List<String> tip = b.getTooltip(cx, cy);
            return tip != null && tip.contains(tooltip);
        });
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
        for (IGuiPanel p : panels) {
            if (type.isInstance(p)) {
                out.add(type.cast(p));
            }
            if (p instanceof IGuiCanvas canvas) {
                collectRecursive(canvas.getChildren(), type, out);
            }
        }
    }

    private static IGuiPanel getPopup(GuiScreenCanvas screen) throws Exception {
        Field f = GuiScreenCanvas.class.getDeclaredField("popup");
        f.setAccessible(true);
        return (IGuiPanel) f.get(screen);
    }

    private static class RecordingContext implements QuestViewContext {
        final QuestDatabase db = new QuestDatabase();
        final List<Map.Entry<UUID, IQuestLine>> lines = new ArrayList<>();
        final Set<UUID> editedQuests = new HashSet<>();
        final Set<UUID> deletedQuests = new HashSet<>();
        final Set<UUID> editedChapters = new HashSet<>();
        final List<UUID> deletedChapters = new ArrayList<>();
        List<UUID> lastReorder = List.of();
        int createdChapters;
        boolean editable = true;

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
            return editable;
        }

        @Override
        public boolean canUserEdit() {
            return editable;
        }

        @Override
        public List<UUID> bookmarkedQuestIds() {
            return List.of();
        }

        @Override
        public void editQuests(Map<UUID, IQuest> quests) {
            editedQuests.addAll(quests.keySet());
        }

        @Override
        public void deleteQuests(Collection<UUID> questIds) {
            deletedQuests.addAll(questIds);
        }

        @Override
        public void editChapter(UUID lineId, IQuestLine line) {
            editedChapters.add(lineId);
        }

        @Override
        public void deleteChapters(Collection<UUID> lineIds) {
            deletedChapters.addAll(lineIds);
        }

        @Override
        public void reorderChapters(List<UUID> orderedLineIds) {
            lastReorder = new ArrayList<>(orderedLineIds);
        }

        @Override
        public void createChapter(UUID requestedId, NBTTagCompound config) {
            createdChapters++;
        }
    }

    private record DummyTaskFactory(ResourceKey id) implements IFactoryData<ITask, NBTTagCompound> {
        @Override
        public ResourceKey getRegistryName() {
            return id;
        }

        @Override
        public ITask createNew() {
            return new DummyTask(id);
        }

        @Override
        public ITask loadFromData(NBTTagCompound data) {
            return new DummyTask(id);
        }
    }

    private record DummyTask(ResourceKey id) implements ITask {
        @Override
        public String getUnlocalisedName() {
            return "test.task";
        }

        @Override
        public ResourceKey getFactoryID() {
            return id;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
        }

        @Override
        public NBTTagCompound writeProgressToNBT(NBTTagCompound nbt, List<UUID> users) {
            return nbt;
        }

        @Override
        public void readProgressFromNBT(NBTTagCompound nbt, boolean merge) {
        }

        @Override
        public boolean isComplete(UUID uuid) {
            return false;
        }

        @Override
        public void setComplete(UUID uuid) {
        }

        @Override
        public void resetUser(UUID uuid) {
        }
    }

    private record DummyRewardFactory(ResourceKey id) implements IFactoryData<IReward, NBTTagCompound> {
        @Override
        public ResourceKey getRegistryName() {
            return id;
        }

        @Override
        public IReward createNew() {
            return new DummyReward(id);
        }

        @Override
        public IReward loadFromData(NBTTagCompound data) {
            return new DummyReward(id);
        }
    }

    private record DummyReward(ResourceKey id) implements IReward {
        @Override
        public String getUnlocalisedName() {
            return "test.reward";
        }

        @Override
        public ResourceKey getFactoryID() {
            return id;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
        }
    }
}
