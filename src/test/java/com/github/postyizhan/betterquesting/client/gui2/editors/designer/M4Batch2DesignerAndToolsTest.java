package com.github.postyizhan.betterquesting.client.gui2.editors.designer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineEntry;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.IScene;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.SceneController;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.GuiKey;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsCallback;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.toolbox.IToolTab;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.client.toolbox.PanelTabMain;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxRegistry;
import com.github.postyizhan.betterquesting.client.toolbox.ToolboxTabMain;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolComplete;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolCopy;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolDelete;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolFrame;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolGrab;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolIcon;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolLink;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolNew;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolOpen;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolRemove;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolReset;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolScale;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.input.Keyboard;

class M4Batch2DesignerAndToolsTest {
    private RecordingContext context;
    private UUID lineId;
    private QuestLine line;
    private UUID q1Id;
    private UUID q2Id;
    private UUID q3Id;
    private QuestInstance q1;
    private QuestInstance q2;
    private QuestInstance q3;
    private CanvasQuestLine canvas;
    private PanelToolController controller;

    @BeforeEach
    void setUp() {
        PanelToolController.clearSelectionState();
        ToolboxTabMain.INSTANCE.resetSnap();
        SceneController.setActiveScene(null);

        lineId = UUID.randomUUID();
        line = new QuestLine();
        q1Id = UUID.randomUUID();
        q2Id = UUID.randomUUID();
        q3Id = UUID.randomUUID();

        q1 = new QuestInstance();
        q1.setProperty(NativeProps.NAME, "Quest 1");
        q2 = new QuestInstance();
        q2.setProperty(NativeProps.NAME, "Quest 2");
        q3 = new QuestInstance();
        q3.setProperty(NativeProps.NAME, "Quest 3");

        line.put(q1Id, new QuestLineEntry(0, 0, 24, 24));
        line.put(q2Id, new QuestLineEntry(64, 0, 24, 24));
        line.put(q3Id, new QuestLineEntry(128, 64, 24, 24));

        context = new RecordingContext();
        context.db.put(q1Id, q1);
        context.db.put(q2Id, q2);
        context.db.put(q3Id, q3);
        context.lines.add(new AbstractMap.SimpleEntry<>(lineId, line));

        canvas = new CanvasQuestLine(new GuiRectangle(0, 0, 400, 300), 1, context);
        canvas.setQuestLine(line);
        canvas.setQuestLineId(lineId);
        canvas.setZoom(1F);
        canvas.setScrollX(0);
        canvas.setScrollY(0);

        controller = new PanelToolController(new GuiRectangle(0, 0, 400, 300), canvas);
    }

    @AfterEach
    void tearDown() {
        PanelToolController.clearSelectionState();
        ToolboxTabMain.INSTANCE.resetSnap();
        SceneController.setActiveScene(null);
    }

    private PanelButtonQuest buttonOf(UUID questId) {
        for (PanelButtonQuest btn : canvas.getQuestButtons()) {
            if (questId.equals(btn.getStoredValue().getKey())) {
                return btn;
            }
        }
        throw new AssertionError("Missing button for quest " + questId);
    }

    @Test
    void toolboxRegistryPreservesOrderAndRejectsInvalidEntries() {
        ToolboxRegistry registry = new ToolboxRegistry();
        ResourceKey idA = new ResourceKey("betterquesting", "a");
        ResourceKey idB = new ResourceKey("betterquesting", "b");
        IToolTab tabA = stubTab("tab.a");
        IToolTab tabB = stubTab("tab.b");

        assertThrows(NullPointerException.class, () -> registry.registerToolTab(null, tabA));
        assertThrows(NullPointerException.class, () -> registry.registerToolTab(idA, null));

        registry.registerToolTab(idA, tabA);
        registry.registerToolTab(idB, tabB);

        assertSame(tabA, registry.getTabByID(idA));
        assertSame(tabB, registry.getTabByID(idB));
        assertNull(registry.getTabByID(new ResourceKey("betterquesting", "missing")));
        assertEquals(List.of(tabA, tabB), new ArrayList<>(registry.getAllTabs()));
        assertThrows(IllegalArgumentException.class, () -> registry.registerToolTab(idA, tabB));
    }

    @Test
    void toolboxTabMainSnapCyclesThroughExpectedValues() {
        // Matches upstream ToolboxTabMain.java:18-19: dragSnap = 4 -> snaps[4] = 12.
        assertEquals(4, ToolboxTabMain.INSTANCE.getSnapIndex());
        assertEquals(12, ToolboxTabMain.INSTANCE.getSnapValue());

        int[] expected = { 16, 24, 32, 1, 4, 6, 8, 12 };
        for (int snap : expected) {
            ToolboxTabMain.INSTANCE.toggleSnap();
            assertEquals(snap, ToolboxTabMain.INSTANCE.getSnapValue());
        }

        assertEquals(-16, ToolboxTabMain.snapFloor(-1, 16));
        assertEquals(16, ToolboxTabMain.snapFloor(31, 16));
        assertEquals(16, ToolboxTabMain.snapNearest(9, 16));
        assertEquals(0, ToolboxTabMain.snapNearest(7, 16));
    }

    @Test
    void panelTabMainRegistersAllTwelveToolsAndAutoSelectsOpen() {
        PanelTabMain tab = new PanelTabMain(new GuiRectangle(0, 0, 64, 200), canvas, controller);
        tab.initPanel();

        assertEquals(12, tab.getTools().size());
        assertTrue(controller.getActiveTool() instanceof ToolboxToolOpen);
    }

    @Test
    void canvasQuestLineBlockingFlagDefaultsTrueAndToggles() {
        assertTrue(canvas.isBlockingEnabled());
        canvas.enableBlocking(false);
        assertFalse(canvas.isBlockingEnabled());
        canvas.enableBlocking(true);
        assertTrue(canvas.isBlockingEnabled());
        assertEquals(lineId, canvas.getQuestLineId());

        // Switching to a different quest line instance clears the stale ID
        canvas.setQuestLine(new QuestLine());
        assertNull(canvas.getQuestLineId());
    }

    @Test
    void toolControllerGetCanvasIsNonRecursiveAndSupportsSelectionShortcuts() {
        assertSame(canvas, controller.getCanvas());
        assertSame(line, controller.getQuestLine());

        Set<Integer> pressedKeys = new HashSet<>();
        controller.setKeyDownChecker(pressedKeys::contains);

        StubTool tool = new StubTool(true, true);
        controller.setActiveTool(tool);

        // Non-LMB release must not commit an active marquee selection
        assertTrue(controller.onMouseClick(100, 30, 0));
        controller.onMouseRelease(-10, -10, 1);
        assertTrue(PanelToolController.selected.isEmpty());
        // LMB release then commits the marquee normally
        controller.onMouseRelease(-10, -10, 0);
        assertEquals(Set.of(q1Id, q2Id), selectedIds());
        assertEquals(2, PanelToolController.highlights.size());

        // Shift append adds q3 without clearing q1/q2
        pressedKeys.add(Keyboard.KEY_LSHIFT);
        assertTrue(controller.onMouseClick(140, 76, 0));
        controller.onMouseRelease(140, 76, 0);
        assertEquals(Set.of(q1Id, q2Id, q3Id), selectedIds());
        pressedKeys.clear();

        // Ctrl subtract removes q2
        pressedKeys.add(Keyboard.KEY_LCONTROL);
        assertTrue(controller.onMouseClick(76, 12, 0));
        controller.onMouseRelease(76, 12, 0);
        assertEquals(Set.of(q1Id, q3Id), selectedIds());
        pressedKeys.clear();

        // RMB clears selection
        assertTrue(controller.onMouseClick(10, 10, 1));
        assertTrue(PanelToolController.selected.isEmpty());
        assertTrue(PanelToolController.highlights.isEmpty());

        // Ctrl+A selects all
        pressedKeys.add(Keyboard.KEY_LCONTROL);
        assertTrue(controller.onKeyTyped('a', Keyboard.KEY_A));
        assertEquals(Set.of(q1Id, q2Id, q3Id), selectedIds());

        // Ctrl+Shift+A clears all
        pressedKeys.add(Keyboard.KEY_LSHIFT);
        assertTrue(controller.onKeyTyped('A', Keyboard.KEY_A));
        assertTrue(PanelToolController.selected.isEmpty());

        // Scroll clamping respects active tool
        controller.getScrollX().writeValue(2.5F);
        assertEquals(1.0F, controller.getScrollX().readValueRaw(), 0.0001F);
        controller.setActiveTool(new StubTool(false, false));
        controller.getScrollX().writeValue(2.5F);
        assertEquals(2.5F, controller.getScrollX().readValueRaw(), 0.0001F);
    }

    @Test
    void guiDesignerDisablesBlockingAndPreservesScrollZoomOnRefresh() {
        // Seed stale selection from a foreign quest not present in this chapter
        UUID foreignId = UUID.randomUUID();
        PanelToolController.selected.add(
            new PanelButtonQuest(new GuiRectangle(0, 0, 24, 24), -1, "",
                new AbstractMap.SimpleImmutableEntry<>(foreignId, new QuestInstance()), context));

        GuiDesigner designer = new GuiDesigner(null, lineId, line, context);
        designer.width = 480;
        designer.height = 320;
        designer.initPanel();

        // Foreign selection cleared on init, and RMB back navigation is blocked
        assertTrue(PanelToolController.selected.isEmpty());
        assertFalse(designer.canNavigateBack());

        CanvasQuestLine cv = designer.getCanvas();
        assertNotNull(cv);
        assertFalse(cv.isBlockingEnabled());
        assertNotNull(designer.getToolController());
        assertSame(cv, designer.getToolController().getCanvas());

        cv.setZoom(1.25F);
        cv.setScrollX(40);
        cv.setScrollY(25);
        int savedX = cv.getScrollX();
        int savedY = cv.getScrollY();
        float savedZ = cv.getZoom();

        PanelToolController.selected.add(findButton(cv, q1Id));

        QuestLine updatedLine = new QuestLine();
        updatedLine.put(q1Id, new QuestLineEntry(10, 10, 24, 24));
        updatedLine.put(q2Id, new QuestLineEntry(70, 10, 24, 24));
        context.lines.clear();
        context.lines.add(new AbstractMap.SimpleEntry<>(lineId, updatedLine));

        designer.refreshGui();
        assertFalse(designer.isClosedToParent());
        assertSame(updatedLine, cv.getQuestLine());
        assertEquals(savedZ, cv.getZoom(), 0.0001F);
        assertEquals(savedX, cv.getScrollX());
        assertEquals(savedY, cv.getScrollY());
        assertEquals(1, PanelToolController.selected.size());
        assertSame(findButton(cv, q1Id), PanelToolController.selected.get(0));

        // Done button exits cleanly and clears selection state
        PEventBroadcaster.INSTANCE.postEvent(new PEventButton(new PanelButton(new GuiRectangle(0, 0, 10, 10), 0, "Done")));
        assertTrue(designer.isClosedToParent());
        assertTrue(PanelToolController.selected.isEmpty());
        assertTrue(PanelToolController.highlights.isEmpty());

        // Removing the line closes cleanly to parent and clears selection
        PanelToolController.selected.add(findButton(cv, q1Id));
        context.lines.clear();
        designer.refreshGui();
        assertTrue(designer.isClosedToParent());
        assertTrue(PanelToolController.selected.isEmpty());
        designer.onGuiClosed();
    }

    @Test
    void toolOpenDispatchesQuestId() {
        ToolboxToolOpen tool = new ToolboxToolOpen();
        AtomicReference<UUID> opened = new AtomicReference<>();
        tool.setOpenHandler(opened::set);
        tool.initTool(canvas);

        assertTrue(tool.onMouseClick(12, 12, 0));
        assertEquals(q1Id, opened.get());
        assertFalse(tool.onMouseClick(350, 250, 0));
    }

    @Test
    void toolNewSnapsPreviewAndCreatesQuestAndEditsChapter() {
        ToolboxTabMain.INSTANCE.setSnapIndex(5); // 16
        ToolboxToolNew tool = new ToolboxToolNew();
        tool.initTool(canvas);

        tool.updatePreviewPosition(33, -3);
        assertEquals(32, tool.getPreviewRect().x);
        assertEquals(-16, tool.getPreviewRect().y);
        assertEquals(24, tool.getPreviewRect().w);
        assertEquals(24, tool.getPreviewRect().h);

        assertTrue(tool.onMouseClick(33, 5, 0));
        assertEquals(1, context.createdQuests.size());
        UUID createdId = context.createdQuests.keySet().iterator().next();
        IQuestLineEntry entry = line.get(createdId);
        assertNotNull(entry);
        assertEquals(32, entry.getPosX());
        assertEquals(-16, entry.getPosY());
        assertEquals(24, entry.getSizeX());
        assertEquals(24, entry.getSizeY());
        assertEquals(lineId, context.lastEditedLineId);
    }

    @Test
    void toolGrabSnapsCancelsOnRightClickAndCommitsOnLeftClick() {
        ToolboxTabMain.INSTANCE.setSnapIndex(5); // 16
        ToolboxToolGrab tool = new ToolboxToolGrab();
        tool.initTool(canvas);

        PanelButtonQuest b1 = buttonOf(q1Id);
        PanelButtonQuest b2 = buttonOf(q2Id);
        PanelToolController.selected.addAll(List.of(b1, b2));

        // Pick up via q1 (0,0)
        assertTrue(tool.onMouseClick(12, 12, 0));
        tool.updateDrag(33, 19); // snaps to (32, 16)
        assertEquals(32, b1.rect.x);
        assertEquals(16, b1.rect.y);
        assertEquals(96, b2.rect.x);
        assertEquals(16, b2.rect.y);

        // RMB cancels and restores
        assertTrue(tool.onMouseClick(33, 19, 1));
        assertEquals(0, b1.rect.x);
        assertEquals(0, b1.rect.y);
        assertEquals(64, b2.rect.x);
        assertEquals(0, b2.rect.y);
        assertEquals(0, context.chapterEditCalls);

        // Re-pick and commit
        assertTrue(tool.onMouseClick(12, 12, 0));
        tool.updateDrag(48, 32);
        assertTrue(tool.onMouseClick(48, 32, 0));
        assertEquals(1, context.chapterEditCalls);
        assertEquals(48, line.get(q1Id).getPosX());
        assertEquals(32, line.get(q1Id).getPosY());
        assertEquals(112, line.get(q2Id).getPosX());
        assertEquals(32, line.get(q2Id).getPosY());
    }

    @Test
    void toolLinkTogglesPrerequisitesInBothDirections() {
        ToolboxToolLink tool = new ToolboxToolLink();
        tool.initTool(canvas);

        // Add q1 as prereq of q2
        assertTrue(tool.onMouseClick(12, 12, 0));
        assertTrue(tool.onMouseClick(76, 12, 0));
        assertTrue(q2.getRequirements().contains(q1Id));
        assertTrue(context.lastEditedQuests.containsKey(q2Id));

        // Toggle same link off clears both requirement and non-NORMAL RequirementType
        q2.setRequirementType(q1Id, RequirementType.IMPLICIT);
        context.lastEditedQuests.clear();
        assertTrue(tool.onMouseClick(12, 12, 0));
        assertTrue(tool.onMouseClick(76, 12, 0));
        assertFalse(q2.getRequirements().contains(q1Id));
        assertEquals(RequirementType.NORMAL, q2.getRequirementType(q1Id));
        assertTrue(context.lastEditedQuests.containsKey(q2Id));

        // Reverse link (q2 requires q1 -> pick q2 then click q1 removes q1 from q2.reqs and clears type)
        q2.getRequirements().add(q1Id);
        q2.setRequirementType(q1Id, RequirementType.HIDDEN);
        context.lastEditedQuests.clear();
        assertTrue(tool.onMouseClick(76, 12, 0));
        assertTrue(tool.onMouseClick(12, 12, 0));
        assertFalse(q2.getRequirements().contains(q1Id));
        assertEquals(RequirementType.NORMAL, q2.getRequirementType(q1Id));
        assertTrue(context.lastEditedQuests.containsKey(q2Id));

        // RMB cancels active link
        assertTrue(tool.onMouseClick(12, 12, 0));
        assertTrue(tool.onMouseClick(0, 0, 1));
        assertTrue(tool.useSelection());
    }

    @Test
    void toolCopyRemapsInternalPrerequisitesAndPreservesRequirementTypes() {
        q2.getRequirements().add(q1Id);
        q2.setRequirementType(q1Id, RequirementType.IMPLICIT);
        q2.getRequirements().add(q3Id);
        q2.setRequirementType(q3Id, RequirementType.HIDDEN);

        ToolboxTabMain.INSTANCE.setSnapIndex(5); // 16
        ToolboxToolCopy tool = new ToolboxToolCopy();
        tool.initTool(canvas);
        PanelToolController.selected.addAll(List.of(buttonOf(q1Id), buttonOf(q2Id)));

        assertTrue(tool.onMouseClick(12, 12, 0));
        tool.updateDrag(200, 100); // snaps to (192, 96) with snap=16
        assertTrue(tool.onMouseClick(200, 100, 0));

        assertEquals(2, context.createdQuests.size());
        assertEquals(1, context.chapterEditCalls);

        UUID copyQ1 = null;
        UUID copyQ2 = null;
        for (Map.Entry<UUID, IQuest> entry : context.createdQuests.entrySet()) {
            String name = entry.getValue().getProperty(NativeProps.NAME);
            if ("Quest 1".equals(name)) copyQ1 = entry.getKey();
            if ("Quest 2".equals(name)) copyQ2 = entry.getKey();
        }
        assertNotNull(copyQ1);
        assertNotNull(copyQ2);
        assertNotEquals(q1Id, copyQ1);
        assertNotEquals(q2Id, copyQ2);

        IQuest copied2 = context.createdQuests.get(copyQ2);
        assertTrue(copied2.getRequirements().contains(copyQ1));
        assertFalse(copied2.getRequirements().contains(q1Id));
        assertEquals(RequirementType.IMPLICIT, copied2.getRequirementType(copyQ1));
        // External prereq q3 stays unchanged with its RequirementType preserved
        assertTrue(copied2.getRequirements().contains(q3Id));
        assertEquals(RequirementType.HIDDEN, copied2.getRequirementType(q3Id));

        assertEquals(192, line.get(copyQ1).getPosX());
        assertEquals(96, line.get(copyQ1).getPosY());
        assertEquals(256, line.get(copyQ2).getPosX());
        assertEquals(96, line.get(copyQ2).getPosY());
    }

    @Test
    void toolScaleSupportsGroupScalingBugFreeAndShiftCenterScaling() {
        ToolboxTabMain.INSTANCE.setSnapIndex(5); // 16
        ToolboxToolScale tool = new ToolboxToolScale();
        tool.initTool(canvas);
        boolean[] shift = { false };
        tool.setShiftDownSupplier(() -> shift[0]);

        // Put q2 (larger x) BEFORE q1 (smaller x) to verify group bbox min/max calculation
        PanelButtonQuest b1 = buttonOf(q1Id);
        PanelButtonQuest b2 = buttonOf(q2Id);
        PanelToolController.selected.addAll(List.of(b2, b1));

        // BBox is (0,0) to (88,24) => w=88, h=24. Drag bottom-right to (176, 48) => 2x scale
        assertTrue(tool.onMouseClick(12, 12, 0));
        tool.updateScale(176, 48);
        assertEquals(0, b1.rect.x);
        assertEquals(48, b1.rect.w);
        assertEquals(48, b1.rect.h);
        assertEquals(128, b2.rect.x);
        assertEquals(48, b2.rect.w);
        assertEquals(48, b2.rect.h);

        // Toggle Shift -> scale around each quest's own center (q1 center=(12,12), q2 center=(76,12))
        shift[0] = true;
        tool.updateScale(176, 48);
        assertEquals(12 - 24, b1.rect.x);
        assertEquals(12 - 24, b1.rect.y);
        assertEquals(76 - 24, b2.rect.x);
        assertEquals(12 - 24, b2.rect.y);

        // RMB cancel restores original bounds
        assertTrue(tool.onMouseClick(176, 48, 1));
        assertEquals(0, b1.rect.x);
        assertEquals(24, b1.rect.w);
        assertEquals(64, b2.rect.x);
        assertEquals(24, b2.rect.w);
        assertEquals(0, context.chapterEditCalls);

        // Commit group scale
        shift[0] = false;
        assertTrue(tool.onMouseClick(12, 12, 0));
        tool.updateScale(176, 48);
        assertTrue(tool.onMouseClick(176, 48, 0));
        assertEquals(1, context.chapterEditCalls);
        assertEquals(48, line.get(q1Id).getSizeX());
        assertEquals(128, line.get(q2Id).getPosX());
    }

    @Test
    void toolDeleteAndRemoveBehaveDifferently() {
        ToolboxToolDelete deleteTool = new ToolboxToolDelete();
        deleteTool.initTool(canvas);

        assertTrue(deleteTool.onMouseClick(12, 12, 0));
        assertEquals(List.of(q1Id), context.deletedQuests);

        PanelToolController.selected.addAll(List.of(buttonOf(q2Id), buttonOf(q3Id)));
        PanelToolController.highlights.add(buttonOf(q2Id));
        assertTrue(deleteTool.onKeyPressed('\n', Keyboard.KEY_RETURN));
        assertEquals(List.of(q1Id, q2Id, q3Id), context.deletedQuests);
        assertTrue(PanelToolController.selected.isEmpty());
        assertTrue(PanelToolController.highlights.isEmpty());

        PanelToolController.clearSelectionState();
        ToolboxToolRemove removeTool = new ToolboxToolRemove();
        removeTool.initTool(canvas);

        assertTrue(removeTool.onMouseClick(12, 12, 0));
        assertNull(line.get(q1Id));
        assertNotNull(context.db.get(q1Id));
        assertEquals(1, context.chapterEditCalls);

        PanelToolController.selected.add(buttonOf(q2Id));
        assertTrue(removeTool.onKeyPressed('\n', Keyboard.KEY_RETURN));
        assertNull(line.get(q2Id));
        assertNotNull(context.db.get(q2Id));
        assertEquals(2, context.chapterEditCalls);
        assertTrue(PanelToolController.selected.isEmpty());
        assertTrue(PanelToolController.highlights.isEmpty());
    }

    @Test
    void toolCompleteAndResetDispatchExpectedFlags() {
        ToolboxToolComplete completeTool = new ToolboxToolComplete();
        completeTool.initTool(canvas);
        assertTrue(completeTool.onMouseClick(12, 12, 0));
        assertEquals(List.of(q1Id), context.completedQuests);
        assertEquals(Boolean.TRUE, context.lastCompleteFlag);

        PanelToolController.selected.add(buttonOf(q2Id));
        assertTrue(completeTool.onKeyPressed('\n', Keyboard.KEY_RETURN));
        assertEquals(List.of(q2Id), context.completedQuests);

        ToolboxToolReset resetTool = new ToolboxToolReset();
        resetTool.initTool(canvas);
        assertTrue(resetTool.onKeyPressed('\n', Keyboard.KEY_RETURN));
        assertEquals(List.of(q2Id), context.completedQuests);
        assertEquals(Boolean.FALSE, context.lastCompleteFlag);
    }

    @Test
    void toolFrameTogglesMainPropertyAcrossTargets() {
        q1.setProperty(NativeProps.MAIN, true);
        q2.setProperty(NativeProps.MAIN, false);
        ToolboxToolFrame tool = new ToolboxToolFrame();
        tool.initTool(canvas);

        PanelToolController.selected.addAll(List.of(buttonOf(q1Id), buttonOf(q2Id)));
        assertTrue(tool.onMouseClick(12, 12, 0));
        assertFalse(q1.getProperty(NativeProps.MAIN));
        assertFalse(q2.getProperty(NativeProps.MAIN));
        assertEquals(Set.of(q1Id, q2Id), context.lastEditedQuests.keySet());

        assertTrue(tool.onKeyPressed('\n', Keyboard.KEY_RETURN));
        assertTrue(q1.getProperty(NativeProps.MAIN));
        assertTrue(q2.getProperty(NativeProps.MAIN));
    }

    @Test
    @SuppressWarnings("unchecked")
    void toolIconShowsFallbackPopupWhenUnregisteredAndEditsWhenRegistered() throws Exception {
        AtomicReference<IGuiPanel> shownPopup = new AtomicReference<>();
        SceneController.setActiveScene(new StubScene(shownPopup));

        ToolboxToolIcon tool = new ToolboxToolIcon();
        tool.initTool(canvas);
        assertTrue(tool.onMouseClick(12, 12, 0));
        assertTrue(tool.wasUnavailableShown());
        assertTrue(shownPopup.get() instanceof PopMessage);

        Field defGuisField = ThemeRegistry.class.getDeclaredField("defGuis");
        defGuisField.setAccessible(true);
        Map<GuiKey<?>, Function<?, GuiScreen>> defGuis =
            (Map<GuiKey<?>, Function<?, GuiScreen>>) defGuisField.get(ThemeRegistry.INSTANCE);
        Function<?, GuiScreen> previous = defGuis.get(PresetGUIs.EDIT_ITEM);
        try {
            AtomicReference<Boolean> editorOpened = new AtomicReference<>(false);
            AtomicReference<GArgsCallback<BigItemStack>> capturedArgs = new AtomicReference<>();
            ThemeRegistry.INSTANCE.setDefaultGui(PresetGUIs.EDIT_ITEM, args -> {
                editorOpened.set(true);
                capturedArgs.set((GArgsCallback<BigItemStack>) args);
                return new GuiScreen();
            });
            PanelToolController.selected.addAll(List.of(buttonOf(q1Id), buttonOf(q2Id)));
            assertTrue(tool.onKeyPressed('\n', Keyboard.KEY_RETURN));
            assertTrue(editorOpened.get());
            assertFalse(tool.wasUnavailableShown());
            // Clearing selection AFTER opening the editor must NOT affect the snapshotted callback targets
            PanelToolController.clearSelectionState();
            capturedArgs.get().callback.setValue(null);
            assertEquals(Set.of(q1Id, q2Id), context.lastEditedQuests.keySet());
        } finally {
            if (previous == null) {
                defGuis.remove(PresetGUIs.EDIT_ITEM);
            } else {
                defGuis.put(PresetGUIs.EDIT_ITEM, previous);
            }
        }
    }

    private static final class StubScene implements IScene {
        private final AtomicReference<IGuiPanel> shownPopup;
        private final GuiRectangle rect = new GuiRectangle(0, 0, 400, 300);

        private StubScene(AtomicReference<IGuiPanel> shownPopup) {
            this.shownPopup = shownPopup;
        }

        @Override public void openPopup(IGuiPanel panel) { shownPopup.set(panel); }
        @Override public void closePopup() { shownPopup.set(null); }
        @Override public void addPanel(IGuiPanel panel) {}
        @Override public boolean removePanel(IGuiPanel panel) { return false; }
        @Override public List<IGuiPanel> getChildren() { return List.of(); }
        @Override public void resetCanvas() {}
        @Override public IGuiRect getTransform() { return rect; }
        @Override public void initPanel() {}
        @Override public void setEnabled(boolean state) {}
        @Override public boolean isEnabled() { return true; }
        @Override public void drawPanel(int mx, int my, float partialTick) {}
        @Override public boolean onMouseClick(int mx, int my, int button) { return false; }
        @Override public boolean onMouseRelease(int mx, int my, int button) { return false; }
        @Override public boolean onMouseScroll(int mx, int my, int scroll) { return false; }
        @Override public boolean onKeyTyped(char c, int keycode) { return false; }
        @Override public List<String> getTooltip(int mx, int my) { return null; }
    }

    private static Set<UUID> selectedIds() {
        Set<UUID> ids = new HashSet<>();
        for (PanelButtonQuest btn : PanelToolController.selected) {
            ids.add(btn.getStoredValue().getKey());
        }
        return ids;
    }

    private static PanelButtonQuest findButton(CanvasQuestLine cv, UUID id) {
        for (PanelButtonQuest btn : cv.getQuestButtons()) {
            if (id.equals(btn.getStoredValue().getKey())) {
                return btn;
            }
        }
        throw new AssertionError("Missing button for " + id);
    }

    private static IToolTab stubTab(String name) {
        return new IToolTab() {
            @Override
            public String getUnlocalisedName() {
                return name;
            }

            @Override
            public IGuiPanel getTabGui(IGuiRect rect, CanvasQuestLine questLine, PanelToolController toolController) {
                return null;
            }
        };
    }

    private static final class StubTool implements IToolboxTool {
        private final boolean useSelection;
        private final boolean clampScrolling;

        private StubTool(boolean useSelection, boolean clampScrolling) {
            this.useSelection = useSelection;
            this.clampScrolling = clampScrolling;
        }

        @Override public void initTool(CanvasQuestLine gui) {}
        @Override public void refresh(CanvasQuestLine gui) {}
        @Override public void disableTool() {}
        @Override public void drawCanvas(int mx, int my, float partialTick) {}
        @Override public void drawOverlay(int mx, int my, float partialTick) {}
        @Override public void onSelection(List<PanelButtonQuest> buttons) {}
        @Override public boolean onMouseClick(int mx, int my, int click) { return false; }
        @Override public boolean onMouseRelease(int mx, int my, int click) { return false; }
        @Override public boolean onMouseScroll(int mx, int my, int scroll) { return false; }
        @Override public boolean onKeyPressed(char c, int key) { return false; }
        @Override public List<String> getTooltip(int mx, int my) { return null; }
        @Override public boolean clampScrolling() { return clampScrolling; }
        @Override public boolean useSelection() { return useSelection; }
    }

    private static final class RecordingContext implements QuestViewContext {
        final QuestDatabase db = new QuestDatabase();
        final List<Map.Entry<UUID, IQuestLine>> lines = new ArrayList<>();
        final Map<UUID, IQuest> createdQuests = new HashMap<>();
        final Map<UUID, IQuest> lastEditedQuests = new HashMap<>();
        final List<UUID> deletedQuests = new ArrayList<>();
        List<UUID> completedQuests = new ArrayList<>();
        Boolean lastCompleteFlag;
        UUID lastEditedLineId;
        int chapterEditCalls;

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
        public void editQuests(Map<UUID, IQuest> quests) {
            lastEditedQuests.clear();
            lastEditedQuests.putAll(quests);
        }

        @Override
        public void deleteQuests(Collection<UUID> questIds) {
            deletedQuests.addAll(questIds);
        }

        @Override
        public void createQuests(Map<UUID, IQuest> templates) {
            createdQuests.putAll(templates);
        }

        @Override
        public void completeQuests(Collection<UUID> questIds, boolean complete) {
            completedQuests = new ArrayList<>(questIds);
            lastCompleteFlag = complete;
        }

        @Override
        public void editChapter(UUID lineId, IQuestLine line) {
            lastEditedLineId = lineId;
            chapterEditCalls++;
        }

        @Override
        public void editChapterNbt(UUID lineId, NBTTagCompound config) {
            lastEditedLineId = lineId;
            chapterEditCalls++;
        }
    }
}
