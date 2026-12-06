package com.github.postyizhan.betterquesting.platform.fml.client;

import static com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType.HIDDEN;
import static com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType.NORMAL;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.SnapshotQuestLineSource;
import com.github.postyizhan.betterquesting.network.operation.MutationCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog.Chapter;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot.Node;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import org.junit.jupiter.api.Test;
import org.lwjgl.input.Keyboard;

class QuestTreeEditorRasterTest {
    private static final int WIDTH = 384;
    private static final int HEIGHT = 224;
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 360, 204);
    private static final int BACKGROUND = 0xFF1A1A1A;
    private static final int NODE = 0xFF686868;
    private static final int COMPLETE = 0xFF779AC5;
    private static final int EDGE = 0xFF3C3C3C;
    private static final int OUTLINE = 0xFFE6B865;
    private static final int TOOL_ENABLED = 0xFF404040;
    private static final int TOOL_DISABLED = 0xFF686868;
    private static final UUID TOKEN = new UUID(31, 1);
    private static final UUID LINE = new UUID(31, 2);
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);
    private static final UUID E = new UUID(0, 5);
    private static final UUID DESTINATION = new UUID(31, 3);
    private static final UUID THIRD_LINE = new UUID(31, 4);

    @Test
    void overviewPreservesEditorColumnsAndRowsAndPaintsOnlyTheSelectedName() throws Exception {
        var f = new Fixture(List.of(A, B, C, D, E), Map.of(
            A, node("Upper root"), B, new Node("Upper branch", Map.of(C, NORMAL)),
            C, node("Lower root"), D, new Node("Lower branch", Map.of(A, NORMAL)),
            E, new Node("Leaf", Map.of(B, NORMAL))), Set.of(B, C, E), Status.ALLOWED);
        f.open();
        f.click(72, 69);
        f.draw();
        assertEquals(NODE, f.raster.pixel(37, 69));
        assertEquals(COMPLETE, f.raster.pixel(37, 89));
        assertEquals(COMPLETE, f.raster.pixel(77, 69));
        assertEquals(NODE, f.raster.pixel(77, 89));
        assertEquals(COMPLETE, f.raster.pixel(117, 69));

        f.clickText("Overview");
        f.draw();
        assertTrue(f.text().contains("Canvas"));
        assertEquals(NODE, f.raster.pixel(64, 101));
        assertEquals(COMPLETE, f.raster.pixel(64, 165));
        assertEquals(COMPLETE, f.raster.pixel(192, 101));
        assertEquals(NODE, f.raster.pixel(192, 165));
        assertEquals(COMPLETE, f.raster.pixel(320, 101));
        assertEquals(OUTLINE, f.raster.pixel(192, 97));
        assertEquals(EDGE, f.raster.pixel(120, 165));
        assertEquals(EDGE, f.raster.pixel(192, 130));
        assertEquals(BACKGROUND, f.raster.pixel(193, 130), "Vertical connection is one pixel wide");
        assertEquals(List.of("Upper branch"), f.canvasText());
    }

    @Test
    void clickingTheOverviewCentersAndSelectsAnOffscreenNodeAtTheNewEditorZoom() throws Exception {
        var f = chain(18);
        f.open();
        f.clickText("Overview");
        f.draw();
        assertEquals(COMPLETE, f.raster.pixel(353, 133));
        assertEquals(BACKGROUND, f.raster.pixel(353, 136), "Overview marker is a small square");
        assertTrue(f.screen.scrollAt(353, 133, -1));
        f.draw();
        assertEquals(COMPLETE, f.raster.pixel(353, 133), "Scrolling keeps the last marker in place");
        assertEquals(BACKGROUND, f.raster.pixel(353, 136), "Scrolling leaves the fit scale unchanged");

        f.screen.mouseClicked(353, 133, 0);
        f.draw();
        assertTrue(f.text().contains("Canvas"), "The click activates on release");
        f.screen.mouseMovedOrUp(353, 133, 0);
        f.draw();
        assertTrue(f.text().contains("Overview"));
        assertTrue(f.text().contains("Node 18"));
        assertEquals(OUTLINE, f.raster.pixel(104, 126), "Centered outline at 1.25x zoom");
        assertEquals(OUTLINE, f.raster.pixel(89, 133), "24-unit node is 30 pixels wide");
        assertEquals(COMPLETE, f.raster.pixel(104, 133), "Target is at the editor viewport center");
        assertEquals(2, f.sent.size(), "Overview navigation is local");
    }

    @Test
    void evenAnAlreadyVisibleNodeIsCenteredWhenChosenInTheOverview() throws Exception {
        var f = new Fixture(List.of(A), Map.of(A, node("Visible quest")));
        f.open();
        f.clickText("Overview");
        f.click(192, 133);
        f.draw();

        assertTrue(f.text().contains("Visible quest"));
        assertEquals(OUTLINE, f.raster.pixel(104, 127));
        assertEquals(NODE, f.raster.pixel(104, 133));
        assertEquals(BACKGROUND, f.raster.pixel(37, 69), "The already-visible node also moved");
    }

    @Test
    void draggingFromAnOverviewNodeMovesTheViewportWithoutSelectingOrMovingTheMap() throws Exception {
        var f = chain(12);
        f.open();
        f.clickText("Overview");
        f.draw();
        assertEquals(NODE, f.raster.pixel(34, 133));
        assertEquals(COMPLETE, f.raster.pixel(63, 133));
        f.drag(34, 133, 63, 133);
        f.draw();
        assertTrue(f.text().contains("Canvas"));
        assertEquals(NODE, f.raster.pixel(34, 133));
        assertEquals(COMPLETE, f.raster.pixel(63, 133));
        assertTrue(f.canvasText().isEmpty());

        f.clickText("Canvas");
        f.draw();
        assertEquals(COMPLETE, f.raster.pixel(37, 69), "The second node moved into the root's old position");
        assertEquals(2, f.sent.size());
    }

    @Test
    void emptyOverviewDisplaysTheLocalizedEmptyMessageAndKeepsTheEditorOpen() throws Exception {
        var f = new Fixture(List.of(), Map.of());
        f.open();
        f.clickText("Overview");
        f.draw();
        assertEquals(List.of("No quests are available."), f.canvasText());
        assertEquals(0xFFFFFFFF, f.raster.pixel(25, 63));
        assertEquals(BACKGROUND, f.raster.pixel(192, 133));
        f.click(192, 133);
        assertTrue(f.text().contains("Canvas"));
        f.clickText("Canvas");
        f.draw();
        assertTrue(f.text().contains("New"));
        assertEquals(2, f.sent.size());
    }

    private static Fixture chain(int size) throws Exception {
        List<UUID> order = new ArrayList<>();
        Map<UUID, Node> nodes = new LinkedHashMap<>();
        Set<UUID> completed = new HashSet<>();
        for (int i = 1; i <= size; i++) {
            UUID id = new UUID(1, i);
            nodes.put(id, new Node("Node " + i, order.isEmpty() ? Map.of() : Map.of(order.get(order.size() - 1), NORMAL)));
            order.add(id);
            if (i == 2 || i == size) completed.add(id);
        }
        return new Fixture(order, nodes, completed, Status.ALLOWED);
    }

    @Test
    void deniedPermissionKeepsTheTreeButtonHiddenAndInert() throws Exception {
        Fixture f = new Fixture(List.of(A), Map.of(A, node("A")), Set.of(), Status.DENIED);
        f.draw();
        assertEquals(0xFF282828, f.raster.pixel(305, 25));
        f.click(305, 25);
        assertEquals(1, f.sent.size());
        assertFalse(f.text().contains("Edit tree"));
    }

    @Test
    void addingToAnEmptyLineDrawsANewRectangleAndSavesAPlaceholderWithAFreshId() throws Exception {
        Fixture f = new Fixture(List.of(), Map.of());
        f.open();
        f.draw();
        assertEquals(0, f.nodeCount());
        assertEquals(BACKGROUND, f.raster.pixel(32, 68));

        f.click(207, 182);
        f.draw();
        assertEquals(1, f.nodeCount());
        for (int y = 64; y < 74; y++) {
            for (int x = 26; x < 44; x++) assertEquals(NODE, f.raster.pixel(x, y));
        }
        assertEquals(OUTLINE, f.raster.pixel(25, 63));
        assertTrue(f.text().contains("Untitled quest"));
        assertEquals(2, f.sent.size(), "new node remains local until Save");

        f.save();
        var request = f.edit();
        assertEquals(7, request.revision());
        assertEquals(Action.CREATE, request.edit().action());
        assertEquals(LINE, request.edit().lineId());
        var entry = request.edit().entries().get(0);
        assertNotEquals(new UUID(0, 0), entry.questId());
        assertEquals("betterquesting.gui.quest_tree.untitled", entry.config().getCompoundTag("properties")
            .getCompoundTag(NativeProps.NAME.getKey().getDomain()).getString(NativeProps.NAME.getKey().getPath()));
        assertFalse(entry.config().hasKey("preRequisites"));
    }

    @Test
    void deletingRequiresConfirmationAndCountsDependentsOnOtherLines() throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("A"), B, new Node("B", Map.of(A, NORMAL)),
            C, new Node("C", Map.of(B, NORMAL)), D, new Node("Off-line dependent", Map.of(B, HIDDEN))));
        f.open();
        f.click(72, 69);
        f.click(320, 182);
        f.draw();
        assertTrue(f.text().contains("2 other quest(s) will lose a prerequisite."));
        assertEquals(3, f.nodeCount());
        assertEquals(NODE, f.raster.pixel(72, 68));

        f.click(310, 200);
        f.draw();
        assertEquals(3, f.nodeCount());
        assertFalse(f.text().contains("will lose"));
        f.click(320, 182);
        f.click(207, 200);
        f.draw();
        assertEquals(2, f.nodeCount());
        assertEquals(BACKGROUND, f.raster.pixel(72, 68));
        assertEquals(NODE, f.raster.pixel(32, 88));
        assertEquals(2, f.sent.size());
        f.save();
        assertEquals(Action.DELETE, f.edit().edit().action());
        assertEquals(List.of(B), f.edit().edit().questIds());
    }

    @Test
    void undoDeleteRestoresOriginalNodesAndEdgesAndRedoRemovesThemAgain() throws Exception {
        var f = new Fixture(List.of(A, B, C), Map.of(A, node("A"), B, new Node("B", Map.of(A, NORMAL)),
            C, new Node("C", Map.of(B, HIDDEN)), D, new Node("Off-line", Map.of(B, HIDDEN))));
        f.open();
        f.click(72, 69);
        assertEquals(TOOL_DISABLED, f.buttonPixel("Undo"));
        assertEquals(TOOL_DISABLED, f.buttonPixel("Redo"));
        int[] before = f.graphPixels();
        assertEquals(EDGE, f.raster.pixel(95, 69));

        f.click(320, 182);
        f.clickText("Delete quest");
        assertEquals(TOOL_ENABLED, f.buttonPixel("Undo"));
        int[] deleted = f.graphPixels();
        assertEquals(BACKGROUND, f.raster.pixel(72, 68));
        assertEquals(BACKGROUND, f.raster.pixel(95, 69));

        f.shortcut(Keyboard.KEY_Z, false);
        assertEquals(TOOL_DISABLED, f.buttonPixel("Undo"));
        assertEquals(TOOL_ENABLED, f.buttonPixel("Redo"));
        assertArrayEquals(before, f.graphPixels());
        f.click(320, 182);
        f.draw();
        assertTrue(f.text().contains("2 other quest(s) will lose a prerequisite."));
        f.click(310, 200);

        f.clickText("Redo");
        f.draw();
        assertArrayEquals(deleted, f.graphPixels());
        assertEquals(2, f.sent.size());
        assertEquals(f.snapshot, f.edits.lastTree(LINE).orElseThrow());
    }

    @Test
    void copyingPlacesADetachedNodeAndRequestsTheSameServerDefinitionWithoutPrerequisites() throws Exception {
        Fixture f = new Fixture(List.of(A, B), Map.of(A, node("A"), B, new Node("Template", Map.of(A, HIDDEN))));
        f.open();
        f.click(72, 69);
        f.click(263, 182);
        f.draw();
        assertEquals(3, f.nodeCount());
        assertEquals(NODE, f.raster.pixel(32, 88), "the copy is a root");
        assertEquals(OUTLINE, f.raster.pixel(25, 83));
        assertTrue(f.text().contains("Template"));
        assertEquals(2, f.sent.size());
        f.shortcut(Keyboard.KEY_Z, false);
        f.draw();
        assertEquals(2, f.nodeCount());
        f.shortcut(Keyboard.KEY_Y, false);
        f.draw();
        assertEquals(3, f.nodeCount());
        f.save();
        var entry = f.edit().edit().entries().get(0);
        assertEquals(Action.CREATE, f.edit().edit().action());
        assertEquals(B, entry.templateId());
        assertFalse(Set.of(A, B).contains(entry.questId()));
    }

    @Test
    void draggingTheGripShowsAPreviewThenAddsTheExpectedElbowAndOnlyOneDependency() throws Exception {
        Fixture f = new Fixture(List.of(A, B, D, C), Map.of(A, node("A"), B, new Node("B", Map.of(A, NORMAL)),
            C, node("C"), D, node("D")));
        f.open();
        f.draw();
        assertEquals(BACKGROUND, f.raster.pixel(64, 80));

        f.screen.mouseClicked(46, 69, 0);
        f.move(32, 109);
        f.draw(32, 109);
        assertEquals(OUTLINE, f.raster.pixel(40, 97));
        f.screen.mouseMovedOrUp(32, 109, 0);
        f.draw();
        assertEquals(EDGE, f.raster.pixel(52, 69));
        assertEquals(EDGE, f.raster.pixel(64, 80));
        assertEquals(EDGE, f.raster.pixel(64, 89));
        assertEquals(BACKGROUND, f.raster.pixel(63, 80));
        var connected = f.graphPixels();

        f.drag(46, 69, 71, 89);
        f.draw();
        assertArrayEquals(connected, f.graphPixels());
        assertTrue(f.text().contains("This link already exists."));
        f.shortcut(Keyboard.KEY_Z, false);
        f.draw();
        assertEquals(BACKGROUND, f.raster.pixel(64, 80));
        f.shortcut(Keyboard.KEY_Z, true);
        f.draw();
        assertArrayEquals(connected, f.graphPixels());
        assertEquals(2, f.sent.size());
        f.save();
        var edit = f.edit().edit();
        assertEquals(Action.EDIT, edit.action());
        assertEquals(C, edit.entries().get(0).questId());
        var config = edit.entries().get(0).config();
        assertEquals(List.of(A), UuidValueType.QUEST.readIds(config, "preRequisites"));
    }

    @Test
    void draggingBackOntoItselfKeepsTheGraphAndShowsTheReason() throws Exception {
        Fixture f = new Fixture(List.of(A, B), Map.of(A, node("A"), B, node("B")));
        f.open();
        f.click(32, 69);
        f.draw();
        int[] before = f.graphPixels();
        f.drag(46, 69, 32, 69);
        f.draw();
        assertEquals(BACKGROUND, f.raster.pixel(49, 69));
        assertArrayEquals(before, f.graphPixels());
        assertTrue(f.text().contains("A quest cannot require itself."));
        f.save();
        assertEquals(2, f.sent.size());
    }

    @Test
    void cyclicDropKeepsTheOriginalNodesAndEdgesAndShowsTheReason() throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("A"), B, new Node("B", Map.of(A, NORMAL)),
            C, new Node("C", Map.of(B, NORMAL))));
        f.open();
        f.click(112, 69);
        f.draw();
        var original = f.graphPixels();
        f.drag(126, 69, 32, 69);
        f.draw();
        assertEquals(NODE, f.raster.pixel(72, 68));
        assertEquals(BACKGROUND, f.raster.pixel(64, 80));
        assertArrayEquals(original, f.graphPixels());
        assertTrue(f.text().contains("This link would create a cycle."));
        f.save();
        assertEquals(2, f.sent.size());
    }

    @Test
    void draggingTheNodeBodyChangesOnlyItsColumnOrderAndSendsTheWholeLineOrder() throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("A"), B, node("B"),
            C, new Node("C", Map.of(A, NORMAL))), Set.of(A), Status.ALLOWED);
        f.open();
        f.draw();
        assertEquals(COMPLETE, f.raster.pixel(32, 68));
        f.drag(32, 69, 72, 69);
        f.save();
        assertEquals(2, f.sent.size(), "cross-column drag is not a sort");
        f.drag(32, 69, 32, 89);
        f.draw();
        assertEquals(NODE, f.raster.pixel(32, 68));
        assertEquals(COMPLETE, f.raster.pixel(32, 88));
        f.shortcut(Keyboard.KEY_Z, false);
        f.draw();
        assertEquals(COMPLETE, f.raster.pixel(32, 68));
        f.shortcut(Keyboard.KEY_Y, false);
        f.draw();
        assertEquals(COMPLETE, f.raster.pixel(32, 88));
        f.save();

        assertEquals(Action.SORT, f.edit().edit().action());
        assertEquals(LINE, f.edit().edit().lineId());
        assertEquals(List.of(B, A, C), f.edit().edit().questIds());
        f.respond(Result.treeSaved(8));
        f.screen = f.createScreen();
        f.draw();
        assertEquals(NODE, f.raster.pixel(32, 68));
        assertEquals(COMPLETE, f.raster.pixel(32, 88));
    }

    @Test
    void savingClearsBothStacksAndKeyboardAndButtonsCannotRestoreDrafts() throws Exception {
        var f = new Fixture(List.of(), Map.of());
        f.open();
        f.click(207, 182);
        f.click(207, 182);
        f.shortcut(Keyboard.KEY_Z, false);
        assertEquals(TOOL_ENABLED, f.buttonPixel("Undo"));
        assertEquals(TOOL_ENABLED, f.buttonPixel("Redo"));
        assertTrue(f.text().contains("Saving clears undo/redo."));
        f.save();
        UUID saved = f.edit().edit().entries().get(0).questId();
        assertEquals(TOOL_DISABLED, f.buttonPixel("Undo"));
        assertEquals(TOOL_DISABLED, f.buttonPixel("Redo"));
        f.shortcut(Keyboard.KEY_Z, false);
        f.shortcut(Keyboard.KEY_Y, false);
        f.respond(Result.treeSaved(8));

        f.draw();
        assertTrue(f.text().contains("Quest tree saved. Undo/redo cleared."));
        int[] afterSave = f.graphPixels();
        f.shortcut(Keyboard.KEY_Z, false);
        f.draw();
        assertEquals(1, f.nodeCount(), "Ctrl+Z keeps the acknowledged quest");
        assertEquals(TOOL_DISABLED, f.buttonPixel("Undo"));
        assertEquals(TOOL_DISABLED, f.buttonPixel("Redo"));
        f.shortcut(Keyboard.KEY_Y, false);
        f.clickText("Undo");
        f.clickText("Redo");
        f.draw();
        assertArrayEquals(afterSave, f.graphPixels());
        assertEquals(1, f.nodeCount());
        assertEquals(List.of(saved), f.edits.lastTree(LINE).orElseThrow().order());
        assertEquals(3, f.sent.size());
    }

    @Test
    void historyDropsTheOldestStepAndOnlyShowsTheLimitNoticeOnce() throws Exception {
        var f = new Fixture(List.of(), Map.of());
        f.open();
        for (int i = 0; i < 50; i++) f.click(207, 182);
        f.draw();
        assertFalse(f.text().contains("Undo limit reached."));
        f.click(207, 182);
        f.draw();
        assertTrue(f.text().contains("Undo limit reached. Oldest edit dropped."));
        f.click(207, 182);
        f.draw();
        assertFalse(f.text().contains("Undo limit reached."));
        for (int i = 0; i < 51; i++) f.shortcut(Keyboard.KEY_Z, false);
        assertEquals(TOOL_DISABLED, f.buttonPixel("Undo"));
        assertEquals(TOOL_ENABLED, f.buttonPixel("Redo"));
        assertEquals(2, f.nodeCount());
        assertEquals(2, f.sent.size());
    }

    @Test
    void rejectedSaveRestoresTheServerNodeCountAndRemovesTheDraftRectangle() throws Exception {
        Fixture f = new Fixture(List.of(A), Map.of(A, node("A")));
        f.open();
        f.draw();
        int[] serverPixels = f.graphPixels();
        int serverCount = f.nodeCount();
        f.click(207, 182);
        f.draw();
        assertEquals(serverCount + 1, f.nodeCount());
        f.save();
        f.save();
        assertEquals(3, f.sent.size());

        f.respond(Result.treeRejected(Reason.INVALID_FIELD));
        f.draw();
        assertEquals(serverCount, f.nodeCount());
        assertArrayEquals(serverPixels, f.graphPixels());
        assertTrue(f.text().contains("The server rejected an invalid quest field."));
        f.save();
        assertEquals(3, f.sent.size());
    }

    @Test
    void aLaterRejectionKeepsTheAcknowledgedCreationAndDropsUnsentSteps() throws Exception {
        Fixture f = new Fixture(List.of(A, B), Map.of(A, node("A"), B, node("B")));
        f.open();
        f.click(207, 182);
        f.drag(46, 69, 32, 109);
        f.drag(32, 69, 32, 89);
        f.draw();
        assertEquals(NODE, f.raster.pixel(72, 68));
        f.save();
        var created = f.edit().edit().entries().get(0).questId();
        assertEquals(Action.CREATE, f.edit().edit().action());
        f.respond(Result.treeSaved(8));
        f.screen.updateScreen();
        assertEquals(8, f.edit().revision());
        assertEquals(Action.EDIT, f.edit().edit().action());
        assertEquals(created, f.edit().edit().entries().get(0).questId());
        f.respond(Result.treeRejected(Reason.CROSS_LINE));
        f.screen.updateScreen();
        f.draw();
        assertEquals(3, f.nodeCount());
        assertEquals(BACKGROUND, f.raster.pixel(72, 68));
        assertEquals(BACKGROUND, f.raster.pixel(55, 69));
        assertTrue(f.text().contains("The edit refers to a quest outside its line."));
        assertEquals(4, f.sent.size());
        assertEquals(List.of(A, B, created), f.edits.lastTree(LINE).orElseThrow().order());
    }

    @Test
    void aVersionConflictRollsBackThenLoadsTheConcurrentServerState() throws Exception {
        Fixture f = new Fixture(List.of(A, B), Map.of(A, node("A"), B, node("B")));
        f.open();
        f.click(207, 182);
        f.draw();
        assertEquals(3, f.nodeCount());
        f.save();
        f.respond(Result.treeRejected(Reason.STALE_REVISION));
        assertEquals(QuestEditRequest.TREE_INSPECT_OPERATION_TYPE, f.lastRequest().operationType());
        f.draw();
        assertEquals(2, f.nodeCount());
        f.respond(Result.treeReady(new QuestTreeSnapshot(8, LINE, List.of(A), 1, Map.of(A, node("A")))));
        f.draw();
        assertEquals(1, f.nodeCount());
        assertTrue(f.text().contains("The quest database changed on the server."));
        assertEquals(8, f.edits.lastTree(LINE).orElseThrow().revision());
    }

    @Test
    void marqueeAndControlClickDrawEverySelectedOutlineAndUpdateTheCount() throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("A"), B, node("B"), C, node("C")));
        f.open();
        f.screen.mouseClicked(22, 60, 0);
        f.move(46, 96);
        f.draw(46, 96);
        assertEquals(OUTLINE, f.raster.pixel(22, 60));
        assertEquals(OUTLINE, f.raster.pixel(46, 96));
        f.screen.mouseMovedOrUp(46, 96, 0);
        f.draw();
        assertEquals(OUTLINE, f.raster.pixel(25, 63));
        assertEquals(OUTLINE, f.raster.pixel(25, 83));
        assertEquals(NODE, f.raster.pixel(25, 103));
        assertTrue(f.text().contains("Selected 2"));

        f.controlClick(32, 88);
        f.draw();
        assertEquals(NODE, f.raster.pixel(25, 83));
        assertTrue(f.text().contains("Selected 1"));
        f.controlClick(32, 108);
        f.draw();
        assertEquals(OUTLINE, f.raster.pixel(25, 63));
        assertEquals(OUTLINE, f.raster.pixel(25, 103));
        assertTrue(f.text().contains("Selected 2"));
        assertEquals(2, f.sent.size());
    }

    @Test
    void batchDeleteConfirmsBothDependencyCountsAndSendsOneDeletion() throws Exception {
        Fixture f = deletionBatch();
        f.click(320, 182);
        f.draw();
        assertTrue(f.text().contains("Delete 2 selected quests?"));
        assertTrue(f.text().contains("On the canvas, 1 quests lose 2 direct links."));
        assertTrue(f.text().contains("Outside the canvas, 1 quests lose 2 direct links."));
        assertEquals(3, f.nodeCount());
        assertEquals(2, f.sent.size());
        f.click(310, 200);
        f.draw();
        assertEquals(3, f.nodeCount());
        assertFalse(f.text().contains("Delete 2 selected quests?"));

        f.click(320, 182);
        f.clickText("Confirm");
        f.draw();
        assertEquals(1, f.nodeCount());
        assertEquals(2, f.sent.size());
        f.save();
        f.draw();
        assertEquals(1, f.nodeCount());
        assertEquals(3, f.sent.size());
        assertEquals(7, f.edit().revision());
        assertEquals(Action.DELETE, f.edit().edit().action());
        assertEquals(List.of(A, B), f.edit().edit().questIds());
        f.respond(Result.treeSaved(8));
        var confirmed = f.edits.lastTree(LINE).orElseThrow();
        assertEquals(List.of(C), confirmed.order());
        assertEquals(Set.of(C, D, E), confirmed.quests().keySet());
        assertEquals(Map.of(), confirmed.quests().get(D).parents());
        assertEquals(Map.of(C, NORMAL), confirmed.quests().get(E).parents());
    }

    @Test
    void rejectedBatchDeleteRestoresEveryNodeDependencyAndSelection() throws Exception {
        Fixture f = deletionBatch();
        f.draw();
        int[] before = f.graphPixels();
        f.click(320, 182);
        f.clickText("Confirm");
        f.save();
        f.draw();
        assertEquals(1, f.nodeCount());

        f.respond(Result.treeRejected(Reason.INVALID_FIELD));
        f.draw();
        assertEquals(3, f.nodeCount());
        assertArrayEquals(before, f.graphPixels());
        assertTrue(f.text().contains("Selected 2"));
        assertTrue(f.text().contains("The server rejected an invalid quest field."));
        assertEquals(f.snapshot, f.edits.lastTree(LINE).orElseThrow());
        assertEquals(3, f.sent.size());
    }

    @Test
    void batchPrerequisiteRejectsCyclesThroughOffChapterQuestsBeforeConfirmation() throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("A"), B, node("B"),
            C, new Node("C", Map.of(D, HIDDEN)), D, new Node("Outside", Map.of(B, NORMAL))));
        f.open();
        f.drag(22, 60, 46, 96);
        f.draw();
        int[] before = f.graphPixels();
        f.clickText("Add prereq");
        f.click(32, 108);
        f.draw();

        assertTrue(f.text().contains("This link would create a cycle."));
        assertFalse(f.text().contains("Add a prerequisite to 2 quests?"));
        assertArrayEquals(before, f.graphPixels());
        assertEquals(2, f.sent.size());
    }

    @Test
    void batchSetsAndClearsTheSamePrerequisiteWithOneEditEach() throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("Anchor"), B, node("B"), C, node("C")));
        f.open();
        f.click(32, 88);
        f.controlClick(32, 108);
        f.clickText("Add prereq");
        f.click(32, 68);
        f.draw();
        assertTrue(f.text().contains("Add a prerequisite to 2 quests?"));
        assertEquals(BACKGROUND, f.raster.pixel(55, 69));
        assertEquals(2, f.sent.size());
        f.clickText("Confirm");
        assertEquals(2, f.sent.size());
        f.shortcut(Keyboard.KEY_Z, false);
        f.draw();
        assertEquals(BACKGROUND, f.raster.pixel(55, 69));
        f.shortcut(Keyboard.KEY_Y, false);
        assertEquals(2, f.sent.size());
        f.save();
        assertEquals(Action.EDIT, f.edit().edit().action());
        assertEquals(List.of(B, C), f.edit().edit().entries().stream().map(entry -> entry.questId()).toList());
        for (var entry : f.edit().edit().entries()) {
            var parents = entry.config().getTagList("preRequisites");
            assertEquals(1, parents.tagCount());
            assertEquals(List.of(A), UuidValueType.QUEST.readIds(parents));
        }
        f.respond(Result.treeSaved(8));
        assertEquals(Map.of(A, NORMAL), f.edits.lastTree(LINE).orElseThrow().quests().get(C).parents());
        assertEquals(List.of(List.of(B, C)), f.refreshed);

        f.clickText("Clear prereq");
        f.clickText("Anchor");
        f.draw();
        assertTrue(f.text().contains("Clear a prerequisite from 2 quests?"));
        assertEquals(3, f.sent.size());
        f.clickText("Confirm");
        f.save();
        assertEquals(8, f.edit().revision());
        assertEquals(4, f.sent.size());
        assertEquals(2, f.edit().edit().entries().size());
        for (var entry : f.edit().edit().entries()) assertEquals(0, entry.config().getTagList("preRequisites").tagCount());
        f.respond(Result.treeSaved(9));
        assertEquals(Map.of(), f.edits.lastTree(LINE).orElseThrow().quests().get(C).parents());
        assertEquals(List.of(List.of(B, C), List.of(B, C)), f.refreshed);
    }

    @Test
    void clearingAllowsAnOffCanvasPrerequisiteAndPreservesOtherLinkTypes() throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("A"), B, new Node("B", Map.of(A, HIDDEN, D, NORMAL)),
            C, new Node("C", Map.of(D, HIDDEN)), D, node("External parent")));
        f.open();
        f.click(72, 69);
        f.controlClick(32, 88);
        f.clickText("Clear prereq");
        f.clickText("External parent");
        f.clickText("Confirm");
        f.save();
        assertEquals(List.of(B, C), f.edit().edit().entries().stream().map(entry -> entry.questId()).toList());
        f.respond(Result.treeSaved(8));
        var confirmed = f.edits.lastTree(LINE).orElseThrow();
        assertEquals(Map.of(A, HIDDEN), confirmed.quests().get(B).parents());
        assertEquals(Map.of(), confirmed.quests().get(C).parents());
    }

    @Test
    void droppingSelectedNodesOnAnotherTabConfirmsCutsAndPublishesBothMemberships() throws Exception {
        QuestLineCatalog catalog = chapters();
        Fixture f = movementBatch(catalog, true);
        f.screen.mouseClicked(32, 95, 0);
        var tab = f.label("Destination (1)");
        f.move(tab.x(), tab.y());
        f.draw(tab.x(), tab.y());
        assertEquals(OUTLINE, f.raster.pixel(tab.x(), tab.y() - 2));
        f.screen.mouseMovedOrUp(tab.x(), tab.y(), 0);
        assertEquals(QuestLineEditRequest.INSPECT_OPERATION_TYPE, f.lastRequest().operationType());
        f.respond(Result.lineReady(catalog));
        f.draw();
        assertTrue(f.text().contains("Move 2 quests to Destination"));
        assertTrue(f.text().contains("2 links to other quests will be removed."));
        assertTrue(f.text().contains("Links between moved quests stay."));
        assertEquals(3, f.sent.size());
        assertEquals(NODE, f.raster.pixel(112, 95));
        f.click(tab.x(), tab.y());
        f.draw();
        assertTrue(f.text().contains("Move 2 quests to Destination"));

        f.clickText("Confirm");
        f.draw();
        assertEquals(BACKGROUND, f.raster.pixel(112, 95));
        assertTrue(f.text().contains("Destination (3)"));
        assertEquals(3, f.sent.size());
        f.save();
        assertEquals(4, f.sent.size());
        var move = f.edit().edit();
        assertEquals(Action.MOVE, move.action());
        assertEquals(LINE, move.sourceLineId());
        assertEquals(DESTINATION, move.lineId());
        assertEquals(List.of(A, B), move.questIds());
        assertEquals(catalog, f.edits.lastLineCatalog().orElseThrow());
        f.respond(Result.treeSaved(8));

        assertEquals(List.of(C), f.source.load(LINE).orElseThrow().order());
        assertEquals(List.of(D, A, B), f.source.load(DESTINATION).orElseThrow().order());
        var confirmed = f.edits.lastTree(LINE).orElseThrow();
        assertEquals(Map.of(A, HIDDEN, D, NORMAL), confirmed.quests().get(B).parents());
        assertEquals(Map.of(), confirmed.quests().get(C).parents());
        f.clickText("Destination (3)");
        f.draw();
        assertEquals(NODE, f.raster.pixel(32, 95));
        assertEquals(NODE, f.raster.pixel(32, 115));
        assertEquals(NODE, f.raster.pixel(72, 95));
        assertTrue(f.text().contains("Origin (1)"));
        assertEquals(4, f.sent.size());
    }

    @Test
    void rejectedMoveRestoresTheSourceAndLeavesTheDestinationCatalogUnchanged() throws Exception {
        QuestLineCatalog catalog = chapters();
        Fixture f = movementBatch(catalog, true);
        f.edits.rememberLineCatalog(catalog);
        f.draw();
        int[] before = f.graphPixels();
        var tab = f.label("Destination (1)");
        f.drag(32, 95, tab.x(), tab.y());
        f.clickText("Confirm");
        f.save();
        f.draw();
        assertEquals(BACKGROUND, f.raster.pixel(112, 95));
        f.respond(Result.treeRejected(Reason.CROSS_LINE));

        f.draw();
        assertArrayEquals(before, f.graphPixels());
        assertEquals(catalog, f.edits.lastLineCatalog().orElseThrow());
        assertEquals(List.of(D), f.source.load(DESTINATION).orElseThrow().order());
        assertTrue(f.text().contains("Selected 2"));
        assertEquals(3, f.sent.size());
    }

    @Test
    void missingMoveAcknowledgmentRollsBackThenReadsBothChaptersFromTheServer() throws Exception {
        QuestLineCatalog catalog = chapters();
        Fixture f = movementBatch(catalog, true);
        f.edits.rememberLineCatalog(catalog);
        f.draw();
        int[] before = f.graphPixels();
        var tab = f.label("Destination (1)");
        f.drag(32, 95, tab.x(), tab.y());
        f.clickText("Confirm");
        f.save();
        f.respond(new Result(Status.FAILED));
        assertEquals(QuestEditRequest.TREE_INSPECT_OPERATION_TYPE, f.lastRequest().operationType());
        f.draw();
        assertArrayEquals(before, f.graphPixels());

        f.respond(Result.treeReady(new QuestTreeSnapshot(8, LINE, List.of(C), 1, Map.of(A, node("A"),
            B, new Node("B", Map.of(A, HIDDEN, D, NORMAL)), C, node("C"), D, node("D"), E, node("E")))));
        assertEquals(QuestLineEditRequest.INSPECT_OPERATION_TYPE, f.lastRequest().operationType());
        f.respond(Result.lineReady(new QuestLineCatalog(8, List.of(new Chapter(LINE, "Origin", List.of(C)),
            new Chapter(DESTINATION, "Destination", List.of(D, A, B)), new Chapter(THIRD_LINE, "Third", List.of(E))))));
        assertEquals(List.of(C), f.source.load(LINE).orElseThrow().order());
        assertEquals(List.of(D, A, B), f.source.load(DESTINATION).orElseThrow().order());
        f.clickText("Destination (3)");
        f.draw();
        assertEquals(NODE, f.raster.pixel(72, 95));
        assertEquals(5, f.sent.size());
    }

    @Test
    void legacyServerStillSupportsSelectionButDoesNotReceiveAMove() throws Exception {
        Fixture f = movementBatch(chapters(), false);
        var tab = f.label("Destination (1)");
        f.drag(32, 95, tab.x(), tab.y());
        f.draw();
        assertTrue(f.text().contains("Selected 2"));
        assertTrue(f.text().contains("Origin (3)"));
        assertEquals(2, f.sent.size());
    }

    @Test
    void batchMoveUndoRestoresSourceAndDestinationDraftMembershipAndGraph() throws Exception {
        var catalog = chapters();
        var f = movementBatch(catalog, true);
        f.edits.rememberLineCatalog(catalog);
        var tab = f.label("Destination (1)");
        int[] before = f.graphPixels();
        f.drag(32, 95, tab.x(), tab.y());
        f.clickText("Confirm");
        f.draw();
        assertTrue(f.text().contains("Origin (1)"));
        assertTrue(f.text().contains("Destination (3)"));
        assertEquals(BACKGROUND, f.raster.pixel(112, 95));
        assertEquals(2, f.sent.size());
        assertEquals(catalog, f.edits.lastLineCatalog().orElseThrow());
        assertEquals(List.of(A, B, C), f.source.load(LINE).orElseThrow().order());

        f.shortcut(Keyboard.KEY_Z, false);
        f.draw();
        assertArrayEquals(before, f.graphPixels());
        assertTrue(f.text().contains("Origin (3)"));
        assertTrue(f.text().contains("Destination (1)"));
        assertEquals(2, f.sent.size());
        f.shortcut(Keyboard.KEY_Z, true);
        f.draw();
        assertTrue(f.text().contains("Origin (1)"));
        assertTrue(f.text().contains("Destination (3)"));
        assertEquals(BACKGROUND, f.raster.pixel(112, 95));
        f.save();
        assertEquals(List.of(A, B), f.edit().edit().questIds());
        f.respond(Result.treeSaved(8));
        assertEquals(List.of(D, A, B), f.source.load(DESTINATION).orElseThrow().order());
    }

    @Test
    void aStaleChapterLookupLeavesExistingLocalEditsUndoable() throws Exception {
        var catalog = chapters();
        var f = movementBatch(catalog, true);
        f.click(207, 182);
        f.drag(22, 90, 91, 108);
        var tab = f.label("Destination (1)");
        f.drag(32, 95, tab.x(), tab.y());
        assertEquals(QuestLineEditRequest.INSPECT_OPERATION_TYPE, f.lastRequest().operationType());
        f.respond(Result.lineReady(new QuestLineCatalog(8, catalog.chapters())));
        f.draw();
        assertTrue(f.text().contains("The quest database changed on the server."));
        assertEquals(NODE, f.raster.pixel(32, 115));
        assertEquals(3, f.sent.size());
        f.shortcut(Keyboard.KEY_Z, false);
        f.draw();
        assertEquals(BACKGROUND, f.raster.pixel(32, 115));
        assertEquals(3, f.sent.size());
    }

    private static Fixture deletionBatch() throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("A"), B, node("B"),
            C, new Node("C", Map.of(A, NORMAL, B, HIDDEN)), D, new Node("D", Map.of(A, HIDDEN, B, NORMAL)),
            E, new Node("Indirect", Map.of(C, NORMAL))));
        f.open();
        f.drag(22, 60, 46, 96);
        return f;
    }

    private static QuestLineCatalog chapters() {
        return new QuestLineCatalog(7, List.of(new Chapter(LINE, "Origin", List.of(A, B, C)),
            new Chapter(DESTINATION, "Destination", List.of(D)), new Chapter(THIRD_LINE, "Third", List.of(E))));
    }

    private static Fixture movementBatch(QuestLineCatalog catalog, boolean moveSupported) throws Exception {
        Fixture f = new Fixture(List.of(A, B, C), Map.of(A, node("A"),
            B, new Node("B", Map.of(A, HIDDEN, D, NORMAL, E, NORMAL)), C, new Node("C", Map.of(B, HIDDEN)),
            D, node("D"), E, node("E")), Set.of(), Status.ALLOWED, catalog, moveSupported);
        f.open();
        f.drag(22, 90, 91, 108);
        return f;
    }

    private static Node node(String title) {
        return new Node(title, Map.of());
    }

    private static final class Fixture {
        final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
        final List<Packet> sent = new ArrayList<>();
        final List<List<UUID>> refreshed = new ArrayList<>();
        final QuestEditClientWiring edits;
        final QuestTreeSnapshot snapshot;
        final QuestLineSource source;
        final Properties lang = new Properties();
        MiteCanvasScreen screen;

        Fixture(List<UUID> order, Map<UUID, Node> quests) throws Exception {
            this(order, quests, Set.of(), Status.ALLOWED);
        }

        Fixture(List<UUID> order, Map<UUID, Node> quests, Set<UUID> completed, Status permission) throws Exception {
            this(order, quests, completed, permission, null, false);
        }

        Fixture(List<UUID> order, Map<UUID, Node> quests, Set<UUID> completed, Status permission, QuestLineCatalog catalog,
                boolean moveSupported) throws Exception {
            snapshot = new QuestTreeSnapshot(7, LINE, order, order.size(), quests);
            edits = new QuestEditClientWiring(() -> TOKEN, () -> 0, sent::add, refreshed::add,
                () -> true, () -> catalog != null, () -> false, () -> moveSupported);
            Map<UUID, List<UUID>> requirements = new LinkedHashMap<>();
            order.forEach(id -> requirements.put(id, List.copyOf(quests.get(id).parents().keySet())));
            source = catalog == null
                ? () -> Optional.of(new QuestLineSource.Line("A route", requirements, completed, LINE, order))
                : new SnapshotQuestLineSource(Optional::empty, Optional::empty, () -> completed, id -> Optional.empty(),
                    () -> edits.lastLineCatalog().or(() -> Optional.of(catalog)),
                    () -> edits.latestTree().or(() -> Optional.of(snapshot)));
            try (var input = new InputStreamReader(getClass().getResourceAsStream("/assets/betterquesting/lang/en_US.lang"),
                StandardCharsets.UTF_8)) {
                lang.load(input);
            }
            edits.requestAccess();
            respond(new Result(permission));
            screen = createScreen();
        }

        MiteCanvasScreen createScreen() {
            var next = MiteCanvasScreen.forQuestLine(PANEL, source, BQTheme.DEFAULT, raster,
                key -> lang.getProperty(key, key), ignored -> {}, null, ignored -> null, edits);
            next.width = WIDTH;
            next.height = HEIGHT;
            return next;
        }

        void open() {
            click(305, 25);
            var request = lastRequest();
            assertEquals(QuestEditRequest.TREE_INSPECT_OPERATION_TYPE, request.operationType());
            var buffer = ByteBuffer.wrap(request.payload());
            assertEquals(LINE, new UUID(buffer.getLong(), buffer.getLong()));
            respond(Result.treeReady(snapshot));
        }

        void save() {
            click(207, 200);
        }

        void click(int x, int y) {
            screen.mouseClicked(x, y, 0);
            screen.mouseMovedOrUp(x, y, 0);
        }

        void controlClick(int x, int y) {
            screen.pressQuestLine(x, y, true, false);
            screen.mouseMovedOrUp(x, y, 0);
        }

        void shortcut(int code, boolean shift) {
            screen.editKeyTyped('\0', code, true, shift, input -> Optional.empty());
        }

        int buttonPixel(String text) {
            var label = label(text);
            return raster.pixel(label.x() - 1, label.y());
        }

        void clickText(String text) {
            var command = label(text);
            click(command.x(), command.y());
        }

        CanvasTextCommand label(String text) {
            draw();
            return raster.textCommands().stream().filter(command -> command.text().equals(text)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing label " + text + " in " + text()));
        }

        void move(int x, int y) {
            screen.movePointer(x, HEIGHT - y - 1, WIDTH, HEIGHT);
        }

        void drag(int startX, int startY, int endX, int endY) {
            screen.mouseClicked(startX, startY, 0);
            move(endX, endY);
            screen.mouseMovedOrUp(endX, endY, 0);
        }

        void draw() {
            draw(0, 0);
        }

        void draw(int x, int y) {
            raster.clear();
            screen.drawScreen(x, y, 0);
        }

        String text() {
            return String.join(" ", raster.textCommands().stream().map(CanvasTextCommand::text).toList())
                .replaceAll("\\s+", " ");
        }

        List<String> canvasText() {
            CanvasRect content = QuestListPanelLayout.of(PANEL, BQTheme.DEFAULT).contentBounds();
            return raster.textCommands().stream().filter(command -> content.contains(command.x(), command.y()))
                .map(CanvasTextCommand::text).toList();
        }

        int nodeCount() {
            int count = 0;
            for (int x = 32; x < 189; x += 40) {
                for (int y = 68; y < 209; y += 20) {
                    int color = raster.pixel(x, y);
                    if (color == NODE || color == COMPLETE) count++;
                }
            }
            return count;
        }

        int[] graphPixels() {
            int[] pixels = new int[170 * 152];
            int index = 0;
            for (int y = 57; y < 209; y++) {
                for (int x = 19; x < 189; x++) pixels[index++] = raster.pixel(x, y);
            }
            return pixels;
        }

        void respond(Result result) {
            edits.receive(new QuestEditReply(TOKEN, lastRequest().operationId(), result));
        }

        MutationRequest lastRequest() {
            return MutationCodec.decodeRequest(sent.get(sent.size() - 1).toVanilla().data).orElseThrow();
        }

        QuestEditRequest edit() {
            assertEquals(QuestEditRequest.TREE_EDIT_OPERATION_TYPE, lastRequest().operationType());
            return QuestEditRequest.decode(lastRequest()).orElseThrow();
        }
    }
}
