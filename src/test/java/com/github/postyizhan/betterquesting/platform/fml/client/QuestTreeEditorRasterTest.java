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
import com.github.postyizhan.betterquesting.network.operation.MutationCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot.Node;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import org.junit.jupiter.api.Test;

class QuestTreeEditorRasterTest {
    private static final int WIDTH = 384;
    private static final int HEIGHT = 224;
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 360, 204);
    private static final int BACKGROUND = 0xFF1A1A1A;
    private static final int NODE = 0xFF686868;
    private static final int COMPLETE = 0xFF779AC5;
    private static final int EDGE = 0xFF3C3C3C;
    private static final int OUTLINE = 0xFFE6B865;
    private static final UUID TOKEN = new UUID(31, 1);
    private static final UUID LINE = new UUID(31, 2);
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);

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

    private static Node node(String title) {
        return new Node(title, Map.of());
    }

    private static final class Fixture {
        final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
        final List<Packet> sent = new ArrayList<>();
        final QuestEditClientWiring edits = new QuestEditClientWiring(() -> TOKEN, () -> 0, sent::add, ignored -> {},
            () -> true);
        final QuestTreeSnapshot snapshot;
        final QuestLineSource source;
        final Properties lang = new Properties();
        MiteCanvasScreen screen;

        Fixture(List<UUID> order, Map<UUID, Node> quests) throws Exception {
            this(order, quests, Set.of(), Status.ALLOWED);
        }

        Fixture(List<UUID> order, Map<UUID, Node> quests, Set<UUID> completed, Status permission) throws Exception {
            snapshot = new QuestTreeSnapshot(7, LINE, order, order.size(), quests);
            Map<UUID, List<UUID>> requirements = new LinkedHashMap<>();
            order.forEach(id -> requirements.put(id, List.copyOf(quests.get(id).parents().keySet())));
            source = () -> Optional.of(new QuestLineSource.Line("A route", requirements, completed, LINE, order));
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
