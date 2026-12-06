package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestEditAccess;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.lwjgl.input.Keyboard;

class QuestLineManagementRasterTest {
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 400, 240);
    private static final int WIDTH = 432;
    private static final int HEIGHT = 270;
    private static final int NODE = 0xFF686868;
    private static final int BACKGROUND = 0xFF1A1A1A;
    private static final UUID ALPHA = new UUID(1, 1);
    private static final UUID BETA = new UUID(1, 2);
    private static final UUID A = new UUID(2, 1);
    private static final UUID B = new UUID(2, 2);
    private static final UUID C = new UUID(2, 3);
    private static final String DISCARD = "Discard unsaved changes and switch quest lines?";

    @Test
    void readOnlyTabsShowEveryChapterAndReloadBothEmptyAndPopulatedCanvases() throws Exception {
        var fixture = new Fixture(false, true);
        assertTrue(fixture.has("Alpha (1)"));
        assertTrue(fixture.has("Beta (0)"));
        assertFalse(fixture.has("Manage chapters"));
        assertEquals("Alpha", fixture.title());
        assertEquals(NODE, fixture.raster.pixel(32, 95));

        fixture.clickLabel("Beta (0)");
        assertEquals("Beta", fixture.title());
        assertTrue(fixture.has("No quests are available."));
        assertEquals(BACKGROUND, fixture.raster.pixel(32, 95));

        fixture.clickLabel("Alpha (1)");
        assertEquals("Alpha", fixture.title());
        assertEquals(NODE, fixture.raster.pixel(32, 95));
    }

    @Test
    void managementCreatesRenamesReordersAndDeletesOnlyAnEmptyChapter() throws Exception {
        var fixture = new Fixture(true, false);
        fixture.clickLabel("Manage chapters");
        fixture.clickLabel("Delete");
        assertEquals(List.of(), fixture.writes);
        assertFalse(fixture.has("Delete this empty quest line?"));
        fixture.clickLabel("New");
        fixture.type("Gamma");
        fixture.key(Keyboard.KEY_TAB);
        fixture.selectAll();
        fixture.type("test:icon");
        fixture.key(Keyboard.KEY_RETURN);
        assertTrue(fixture.has("Gamma (0)"));
        assertEquals("Gamma", fixture.title());
        var created = fixture.lines.getOrderedEntries().get(2);
        assertEquals("test:icon", created.getValue().getProperty(QuestLine.ICON_ID));
        assertEquals(QuestLineEditRequest.create(0, "Gamma", "test:icon", 2), fixture.writes.get(0));

        fixture.clickLabel("Rename");
        fixture.selectAll();
        fixture.type("Delta");
        fixture.key(Keyboard.KEY_RETURN);
        assertEquals("Delta", fixture.title());
        assertTrue(fixture.has("Delta (0)"));

        fixture.drag("Delta (0)", "Alpha (1)");
        assertEquals(QuestLineEditRequest.move(2, created.getKey(), 0), fixture.writes.get(2));
        assertTrue(fixture.label("Delta (0)").x() < fixture.label("Alpha (1)").x());
        fixture.clickLabel("Delete");
        assertTrue(fixture.has("Delete this empty quest line?"));
        fixture.key(Keyboard.KEY_RETURN);
        assertEquals(List.of(ALPHA, BETA), fixture.lines.getOrderedEntries().stream().map(Map.Entry::getKey).toList());
        assertEquals(QuestLineEditRequest.delete(3, created.getKey()), fixture.writes.get(3));
        assertFalse(fixture.has("Delta (0)"));
        assertEquals("Alpha", fixture.title());
    }

    @Test
    void switchingWithAnUnsavedTreePromptsAndCancelPreservesTheDraft() throws Exception {
        var fixture = new Fixture(true, false);
        fixture.clickLabel("Edit tree");
        fixture.clickLabel("New");
        int draftNodeY = 115;
        assertEquals(NODE, fixture.raster.pixel(32, draftNodeY));
        assertFalse(fixture.has("Alpha (2)"));

        fixture.clickLabel("Beta (2)");
        assertTrue(fixture.has(DISCARD), "switch must show the discard confirmation");
        assertEquals("Alpha", fixture.title());
        fixture.key(Keyboard.KEY_ESCAPE);
        assertEquals(NODE, fixture.raster.pixel(32, draftNodeY));
        assertEquals("Alpha", fixture.title());

        fixture.clickLabel("Beta (2)");
        fixture.clickLabel("Discard");
        assertEquals("Beta", fixture.title());
        assertEquals(NODE, fixture.raster.pixel(72, 95));
        fixture.clickLabel("Alpha (1)");
        assertEquals(BACKGROUND, fixture.raster.pixel(32, draftNodeY));
        assertEquals(List.of(), fixture.writes);
    }

    @Test
    void switchingWithATaskFormOrChapterRenameDraftRetainsTheEditedTextUntilConfirmed() throws Exception {
        var fixture = new Fixture(true, false);
        fixture.click(32, 95);
        fixture.clickLabel("Edit");
        fixture.key(Keyboard.KEY_END);
        fixture.type(" draft");
        fixture.clickLabel("Beta (2)");
        assertTrue(fixture.has(DISCARD));
        fixture.key(Keyboard.KEY_ESCAPE);
        assertTrue(fixture.has("First quest draft"));
        fixture.clickLabel("Beta (2)");
        fixture.key(Keyboard.KEY_RETURN);
        assertEquals("Beta", fixture.title());
        assertEquals("First quest", fixture.quests.get(A).getProperty(NativeProps.NAME));

        fixture.clickLabel("Manage chapters");
        fixture.clickLabel("Rename");
        fixture.type(" draft");
        fixture.clickLabel("Alpha (1)");
        assertTrue(fixture.has(DISCARD));
        fixture.key(Keyboard.KEY_ESCAPE);
        assertTrue(fixture.has("Beta draft"));
        fixture.clickLabel("Alpha (1)");
        fixture.clickLabel("Discard");
        assertEquals("Alpha", fixture.title());
        assertTrue(fixture.has("Beta (2)"));
        assertEquals(List.of(), fixture.writes);
    }

    @Test
    void overflowTabsCanBeReachedAndDraggedAcrossVisiblePages() throws Exception {
        var fixture = new Fixture(true, false);
        for (int i = 3; i <= 6; i++) fixture.addChapter(new UUID(1, i), "Chapter " + i, List.of());
        fixture.open();
        fixture.clickLabel("Manage chapters");
        fixture.clickLabel(">");
        assertTrue(fixture.has("Chapter 5 (0)"));
        fixture.clickLabel(">");
        assertTrue(fixture.has("Chapter 6 (0)"));
        var far = fixture.label("Chapter 6 (0)");
        fixture.screen.mouseClicked(far.x(), far.y(), 0);
        assertTrue(fixture.screen.scrollAt(far.x(), far.y(), -1));
        assertTrue(fixture.screen.scrollAt(far.x(), far.y(), -1));
        fixture.draw();
        var first = fixture.label("Alpha (1)");
        fixture.move(first.x(), first.y());
        fixture.screen.mouseMovedOrUp(first.x(), first.y(), 0);
        fixture.draw();
        assertEquals(QuestLineEditRequest.move(0, new UUID(1, 6), 0), fixture.writes.get(0));
        assertTrue(fixture.label("Chapter 6 (0)").x() < fixture.label("Alpha (1)").x());
    }

    private static final class Fixture {
        final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
        final QuestDatabase quests = new QuestDatabase();
        final QuestLineDatabase lines = new QuestLineDatabase();
        final List<QuestLineEditRequest> writes = new ArrayList<>();
        final Properties lang = new Properties();
        final QuestEditAccess access;
        MiteCanvasScreen screen;
        long revision;

        Fixture(boolean editable, boolean emptyBeta) throws Exception {
            quests.createNew(A).setProperty(NativeProps.NAME, "First quest");
            quests.createNew(B).setProperty(NativeProps.NAME, "Second quest");
            quests.createNew(C).setRequirements(List.of(B));
            addChapter(ALPHA, "Alpha", List.of(A));
            addChapter(BETA, "Beta", emptyBeta ? List.of() : List.of(B, C));
            try (var stream = getClass().getResourceAsStream("/assets/betterquesting/lang/en_US.lang")) {
                lang.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            }
            access = new QuestEditAccess() {
                @Override
                public boolean allowed() { return editable; }

                @Override
                public boolean treeAllowed() { return editable; }

                @Override
                public boolean linesAllowed() { return editable; }

                @Override
                public void inspect(UUID id, Consumer<Result> reply) {
                    reply.accept(new Result(Status.READY,
                        new Snapshot(revision, quests.get(id).getProperty(NativeProps.NAME), "")));
                }

                @Override
                public void inspectTree(UUID id, Consumer<Result> reply) {
                    var graph = Map.of(A, new QuestTreeSnapshot.Node("First quest", Map.of()),
                        B, new QuestTreeSnapshot.Node("Second quest", Map.of()),
                        C, new QuestTreeSnapshot.Node("Third quest", Map.of()));
                    reply.accept(Result.treeReady(new QuestTreeSnapshot(revision, id,
                        lines.get(id).orderedEntries().map(Map.Entry::getKey).toList(), 0, graph)));
                }

                @Override
                public void inspectLines(Consumer<Result> reply) {
                    reply.accept(Result.lineReady(QuestLineCatalog.capture(revision, lines)));
                }

                @Override
                public void save(long expected, QuestEditPayload payload, Consumer<Result> reply) {
                    throw new AssertionError("Unexpected quest save");
                }

                @Override
                public void saveLine(QuestLineEditRequest edit, Consumer<Result> reply) {
                    assertEquals(revision, edit.revision());
                    writes.add(edit);
                    try {
                        var created = QuestEditTransaction.apply(quests, lines, edit, () -> { });
                        reply.accept(Result.lineSaved(++revision, created.isEmpty() ? null : created.get(0)));
                    } catch (Exception failure) {
                        throw new AssertionError(failure);
                    }
                }
            };
            open();
        }

        void addChapter(UUID id, String name, List<UUID> members) {
            var line = lines.createNew(id);
            line.setProperty(NativeProps.NAME, name);
            lines.setOrderIndex(id, lines.size() - 1);
            members.forEach(line::createNew);
        }

        void open() {
            var source = new DatabaseQuestLineSource(quests, lines, null);
            screen = MiteCanvasScreen.forQuestLine(PANEL, source, BQTheme.DEFAULT, raster,
                key -> lang.getProperty(key, key), ignored -> { }, null, ignored -> null, access);
            screen.width = WIDTH;
            screen.height = HEIGHT;
            draw();
        }

        void draw() {
            raster.clear();
            screen.drawScreen(0, 0, 0);
        }

        String title() {
            return raster.textCommands().get(0).text();
        }

        boolean has(String text) {
            return raster.textCommands().stream().anyMatch(command -> command.text().equals(text));
        }

        CanvasTextCommand label(String text) {
            return raster.textCommands().stream().filter(command -> command.text().equals(text)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing " + text + " in " + raster.textCommands()));
        }

        void clickLabel(String text) {
            var label = label(text);
            click(label.x(), label.y());
        }

        void click(int x, int y) {
            screen.mouseClicked(x, y, 0);
            screen.mouseMovedOrUp(x, y, 0);
            draw();
        }

        void move(int x, int y) {
            screen.movePointer(x, HEIGHT - y - 1, WIDTH, HEIGHT);
        }

        void drag(String from, String to) {
            var start = label(from);
            var end = label(to);
            screen.mouseClicked(start.x(), start.y(), 0);
            move(end.x(), end.y());
            screen.mouseMovedOrUp(end.x(), end.y(), 0);
            draw();
        }

        void key(int code) {
            screen.keyTyped('\0', code);
            draw();
        }

        void selectAll() {
            screen.editKeyTyped('a', Keyboard.KEY_A, true, false, ignored -> Optional.empty());
        }

        void type(String text) {
            for (char c : text.toCharArray()) screen.keyTyped(c, 0);
            draw();
        }
    }
}
