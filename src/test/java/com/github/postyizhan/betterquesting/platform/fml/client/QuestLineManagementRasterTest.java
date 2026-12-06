package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestEditAccess;
import com.github.postyizhan.betterquesting.client.gui.QuestLineIcons;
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
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.FallbackResourceManager;
import net.minecraft.MetadataSection;
import net.minecraft.MetadataSerializer;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.ResourcePack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.input.Keyboard;

class QuestLineManagementRasterTest {
    private static final CanvasRect PANEL = new CanvasRect(12, 12, 400, 240);
    private static final int WIDTH = 432;
    private static final int HEIGHT = 270;
    private static final int NODE = 0xFF686868;
    private static final int BACKGROUND = 0xFF1A1A1A;
    private static final int SELECTED_ICON = 0xFFE6B865;
    private static final int ENABLED_BUTTON = 0xFF404040;
    private static final int DISABLED_BUTTON = 0xFF686868;
    private static final String ICON_DIRECTORY = "assets/betterquesting/" + QuestLineIcons.DIRECTORY;
    private static final ResourceKey BANNER = icon("banner.png");
    private static final ResourceKey COMPASS = icon("compass.png");
    private static final ResourceKey BOOK = new ResourceKey("betterquesting", "textures/items/quest_book.png");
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

    @Test
    void wizardDisablesConfirmationBeyondTheNameLimit() throws Exception {
        var fixture = wizard();
        assertEquals(DISABLED_BUTTON, fixture.savePixel());
        fixture.type("A".repeat(EditFieldLimits.QUEST_TITLE.maxChars() - 1));
        assertEquals(ENABLED_BUTTON, fixture.savePixel());
        fixture.type("🚀");
        assertEquals(DISABLED_BUTTON, fixture.savePixel());
        assertTrue(fixture.has("Chapter names can have at most 128 characters."));
        fixture.clickLabel("Save");
        fixture.key(Keyboard.KEY_RETURN);
        assertTrue(fixture.writes.isEmpty());

        fixture.key(Keyboard.KEY_BACK);
        fixture.type("A");
        assertEquals(ENABLED_BUTTON, fixture.savePixel(), "128 UTF-16 units are accepted");
    }

    @Test
    void pickerDrawsEveryScannedPngAndMovesTheSelectionOutline() throws Exception {
        var fixture = wizard();
        fixture.clickLabel("Choose icon");
        try (var bundled = Files.list(bundledResources().resolve(ICON_DIRECTORY))) {
            var expected = bundled.filter(Files::isRegularFile).map(path -> path.getFileName().toString())
                .filter(name -> name.endsWith(".png")).sorted().map(QuestLineManagementRasterTest::icon).toList();
            assertFalse(expected.isEmpty());
            assertEquals(expected, fixture.gridTextures());
        }
        CanvasTextCommand picker = fixture.label("Choose chapter icon");
        int top = picker.y() + 12;
        assertEquals(SELECTED_ICON, fixture.raster.pixel(picker.x(), top));
        assertEquals(0xFF17655F, fixture.raster.pixel(picker.x() + 29, top + 5));
        fixture.clickIcon(1, 0);
        assertEquals(ENABLED_BUTTON, fixture.raster.pixel(picker.x(), top));
        assertEquals(SELECTED_ICON, fixture.raster.pixel(picker.x() + 24, top));
        fixture.key(Keyboard.KEY_ESCAPE);
        fixture.clickLabel("Choose icon");
        assertEquals(SELECTED_ICON, fixture.raster.pixel(picker.x(), top), "cancel restored the draft's earlier choice");
    }

    @Test
    void wizardSubmitsAnEmptyIconWithTheDescriptionAndRequestedPosition() throws Exception {
        var fixture = wizard();
        fixture.fillWizard("Gamma", "Explore the mines", "1");
        fixture.clickLabel("Choose icon");
        fixture.clickLabel("No icon");
        fixture.clickLabel("Use icon");
        assertTrue(fixture.has("No icon"));
        fixture.clickLabel("Save");

        assertEquals(QuestLineEditRequest.create(0, "Gamma", "", 0, "Explore the mines"), fixture.writes.get(0));
        var saved = fixture.lines.getOrderedEntries().get(0).getValue();
        assertEquals("", saved.getProperty(QuestLine.ICON_ID));
        assertEquals("Explore the mines", saved.getProperty(NativeProps.DESC));
        assertEquals("Gamma", fixture.title());
    }

    @Test
    void chapterDraftUndoRestoresTheIconAndEachFieldBeforeSaving() throws Exception {
        var f = wizard();
        assertEquals(DISABLED_BUTTON, f.historyButtonPixel("Undo"));
        assertTrue(f.has("Saving clears undo/redo."));
        f.type("Gamma");
        f.key(Keyboard.KEY_TAB);
        f.type("Draft description");
        f.clickLabel("Choose icon");
        f.clickLabel("No icon");
        f.clickLabel("Use icon");
        assertTrue(f.has("No icon"));

        f.shortcut(Keyboard.KEY_Z);
        assertFalse(f.has("No icon"));
        assertTrue(f.raster.attemptedItemIcons().contains(BANNER));
        assertEquals(ENABLED_BUTTON, f.historyButtonPixel("Redo"));
        f.shortcut(Keyboard.KEY_Z);
        assertTrue(f.has("Gamma"));
        assertFalse(f.has("Draft description"));
        f.shortcut(Keyboard.KEY_Y);
        f.clickLabel("Redo");
        assertTrue(f.has("Draft description"));
        assertTrue(f.has("No icon"));
        assertTrue(f.writes.isEmpty());

        f.clickLabel("Save");
        f.shortcut(Keyboard.KEY_Z);
        assertEquals("Gamma", f.title());
        assertFalse(f.has("Undo"));
        assertEquals(List.of(QuestLineEditRequest.create(0, "Gamma", "", 2, "Draft description")), f.writes);
    }

    @Test
    void failedCreationRetainsTheNameDescriptionPositionAndIconForRetry() throws Exception {
        var fixture = wizard();
        fixture.fillWizard("Gamma", "Explore the mines", "2");
        fixture.clickLabel("Choose icon");
        fixture.clickIcon(1, 0);
        fixture.clickLabel("Use icon");
        fixture.failNextWrite = true;
        fixture.clickLabel("Save");

        assertEquals("Alpha", fixture.title());
        assertEquals(2, fixture.lines.size());
        assertTrue(fixture.has("New quest line"));
        assertTrue(fixture.has("Gamma"));
        assertTrue(fixture.has("Explore the mines"));
        assertTrue(fixture.has("2"));
        assertTrue(fixture.has("The server could not save the chapter edit."));
        assertEquals(ENABLED_BUTTON, fixture.savePixel());
        fixture.clickLabel("Choose icon");
        CanvasTextCommand picker = fixture.label("Choose chapter icon");
        assertEquals(SELECTED_ICON, fixture.raster.pixel(picker.x() + 24, picker.y() + 12));
        fixture.clickLabel("Use icon");
        fixture.key(Keyboard.KEY_RETURN);
        var expected = QuestLineEditRequest.create(0, "Gamma", COMPASS.toString(), 1, "Explore the mines");
        assertEquals(List.of(expected, expected), fixture.writes);
        assertEquals("Gamma", fixture.title());
    }

    @Test
    void failedChapterEditKeepsTheConfirmedTitleAndTabIcon() throws Exception {
        Path bundled = bundledResources();
        var fixture = new Fixture(List.of(bundled), resources(bundled));
        fixture.lines.get(ALPHA).setProperty(QuestLine.ICON_ID, BANNER.toString());
        fixture.open();
        CanvasTextCommand tab = fixture.label("Alpha (1)");
        int tabX = tab.x() - 11;
        int tabY = tab.y() + 1;
        int original = fixture.raster.pixel(tabX, tabY);
        assertEquals(0xFF79273F, original);

        fixture.clickLabel("Manage chapters");
        fixture.clickLabel("Edit chapter");
        fixture.selectAll();
        fixture.type("New Alpha");
        fixture.clickLabel("Choose icon");
        fixture.clickIcon(1, 0);
        fixture.clickLabel("Use icon");
        fixture.failNextWrite = true;
        fixture.clickLabel("Save");

        assertEquals("Alpha", fixture.title());
        assertTrue(fixture.has("Alpha (1)"));
        assertEquals(original, fixture.raster.pixel(tabX, tabY));
        assertEquals(BANNER.toString(), fixture.lines.get(ALPHA).getProperty(QuestLine.ICON_ID));
        assertTrue(fixture.has("New Alpha"));
        assertTrue(fixture.has("The server could not save the chapter edit."));

        fixture.clickLabel("Save");
        var expected = QuestLineEditRequest.rename(0, ALPHA, "New Alpha", COMPASS.toString());
        assertEquals(List.of(expected, expected), fixture.writes);
        assertEquals("New Alpha", fixture.title());
        assertEquals(0xFF17655F, fixture.raster.pixel(tabX, tabY));
    }

    @Test
    void pickerScrollsToAnUndecodablePngAndAllowsSelectingItsPlaceholder(@TempDir Path extra) throws Exception {
        Path bundled = bundledResources();
        Path icons = Files.createDirectories(extra.resolve(ICON_DIRECTORY));
        for (int i = 0; i < 35; i++) {
            Files.copy(bundled.resolve(ICON_DIRECTORY).resolve("banner.png"), icons.resolve("extra-" + i + ".png"));
        }
        Files.writeString(icons.resolve("zz-broken.png"), "invalid PNG");
        var fixture = new Fixture(List.of(bundled, extra), resources(bundled, extra));
        fixture.clickLabel("Manage chapters");
        fixture.clickLabel("New");
        fixture.type("Gamma");
        fixture.clickLabel("Choose icon");
        ResourceKey unavailable = icon("zz-broken.png");
        assertFalse(fixture.gridTextures().contains(unavailable));
        CanvasTextCommand picker = fixture.label("Choose chapter icon");
        for (int i = 0; i < 4; i++) {
            assertTrue(fixture.screen.scrollAt(picker.x(), picker.y() + 16, 30));
        }
        fixture.draw();
        assertTrue(fixture.gridTextures().contains(unavailable));
        int x = picker.x() + 24;
        int y = picker.y() + 12 + 2 * 24;
        assertEquals(DISABLED_BUTTON, fixture.raster.pixel(x + 3, y + 3));
        assertEquals(0xFFFFFFFF, fixture.raster.pixel(x + 4, y + 4));
        fixture.clickIcon(1, 2);
        assertEquals(SELECTED_ICON, fixture.raster.pixel(x, y));
        fixture.clickLabel("Use icon");
        fixture.clickLabel("Save");
        assertEquals(unavailable.toString(), fixture.writes.get(0).iconId());
    }

    @Test
    void pickerOffersTheQuestBookWhenTheScanFindsNoPngs(@TempDir Path empty) throws Exception {
        var fixture = new Fixture(List.of(empty), resources(bundledResources()));
        fixture.clickLabel("Manage chapters");
        fixture.clickLabel("New");
        fixture.clickLabel("Choose icon");
        assertTrue(fixture.has("No icon"));
        assertEquals(List.of(BOOK, BOOK, BOOK), fixture.raster.attemptedItemIcons(),
            "two chapter tabs plus one fallback tile");
    }

    @Test
    void discoveryAlsoReadsMountedModArchives(@TempDir Path temporary) throws Exception {
        Path bundled = bundledResources();
        try (var archive = FileSystems.newFileSystem(temporary.resolve("bq.jar"), Map.of("create", "true"))) {
            Path root = archive.getPath("/");
            Path icons = Files.createDirectories(root.resolve(ICON_DIRECTORY));
            Path banner = bundled.resolve(ICON_DIRECTORY).resolve("banner.png");
            Files.copy(banner, icons.resolve("banner.png"));
            Files.copy(banner, icons.resolve("archive.png"));
            Files.copy(banner, icons.resolve("invalid id.png"));
            Files.writeString(icons.resolve("ignored.txt"), "not an icon");
            Files.copy(banner, Files.createDirectory(icons.resolve("nested")).resolve("nested.png"));
            assertEquals(List.of(icon("archive.png"), BANNER), MiteCanvasResources.scanLineIcons(List.of(root)));
            var union = MiteCanvasResources.scanLineIcons(List.of(bundled, root));
            assertEquals(MiteCanvasResources.scanLineIcons(List.of(bundled)).size() + 1, union.size());
        }
    }

    private static Fixture wizard() throws Exception {
        Path bundled = bundledResources();
        var fixture = new Fixture(List.of(bundled), resources(bundled));
        fixture.clickLabel("Manage chapters");
        fixture.clickLabel("New");
        return fixture;
    }

    private static ResourceKey icon(String filename) {
        return new ResourceKey("betterquesting", QuestLineIcons.DIRECTORY + filename);
    }

    private static Path bundledResources() throws URISyntaxException {
        return Path.of(QuestLineManagementRasterTest.class.getResource("/assets/betterquesting/lang/en_US.lang").toURI())
            .resolve("../../../..").normalize();
    }

    private static ResourceManager resources(Path... roots) {
        var manager = new FallbackResourceManager(new MetadataSerializer());
        for (Path root : roots) manager.addResourcePack(new HeadlessFolderPack(root));
        return manager;
    }

    // MITE's FolderResourcePack initializes the Minecraft client logger in a static initializer.
    private record HeadlessFolderPack(Path root) implements ResourcePack {
        @Override
        public InputStream getInputStream(ResourceLocation location) {
            try {
                return Files.newInputStream(path(location));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        @Override
        public boolean resourceExists(ResourceLocation location) {
            return Files.isRegularFile(path(location));
        }

        @Override
        public Set<String> getResourceDomains() { return Set.of("betterquesting"); }

        @Override
        public MetadataSection getPackMetadata(MetadataSerializer serializer, String section) { return null; }

        @Override
        public BufferedImage getPackImage() { return null; }

        @Override
        public String getPackName() { return root.toString(); }

        private Path path(ResourceLocation location) {
            return root.resolve("assets").resolve(location.getResourceDomain()).resolve(location.getResourcePath());
        }
    }

    private static final class Fixture {
        final SoftwareCanvasDrawTarget raster;
        final QuestDatabase quests = new QuestDatabase();
        final QuestLineDatabase lines = new QuestLineDatabase();
        final List<QuestLineEditRequest> writes = new ArrayList<>();
        final Properties lang = new Properties();
        final QuestEditAccess access;
        final List<Path> iconRoots;
        MiteCanvasScreen screen;
        long revision;
        boolean failNextWrite;

        Fixture(boolean editable, boolean emptyBeta) throws Exception {
            this(editable, emptyBeta, List.of(), null);
        }

        Fixture(List<Path> iconRoots, ResourceManager assets) throws Exception {
            this(true, false, iconRoots, assets);
        }

        private Fixture(boolean editable, boolean emptyBeta, List<Path> iconRoots, ResourceManager assets) throws Exception {
            this.iconRoots = iconRoots;
            raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT, assets);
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
                public boolean lineDetailsAllowed() { return editable && assets != null; }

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
                        var created = QuestEditTransaction.apply(quests, lines, edit, () -> {
                            if (failNextWrite) {
                                failNextWrite = false;
                                throw new IOException("simulated write failure");
                            }
                        });
                        reply.accept(Result.lineSaved(++revision, created.isEmpty() ? null : created.get(0)));
                    } catch (IOException failure) {
                        reply.accept(Result.lineRejected(Reason.SAVE_FAILED));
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
                key -> lang.getProperty(key, key), ignored -> { }, null, ignored -> null, access, id -> false,
                () -> MiteCanvasResources.scanLineIcons(iconRoots));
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

        int savePixel() {
            var save = label("Save");
            return raster.pixel(save.x() + 8, save.y() + 1);
        }

        int historyButtonPixel(String text) {
            var button = label(text);
            return raster.pixel(button.x() - 1, button.y());
        }

        List<ResourceKey> gridTextures() {
            return raster.attemptedItemIcons().stream().filter(key -> key.getPath().startsWith(QuestLineIcons.DIRECTORY)).toList();
        }

        void clickIcon(int column, int row) {
            var label = label("Choose chapter icon");
            click(label.x() + 24 * column + 5, label.y() + 12 + 24 * row + 5);
        }

        void fillWizard(String name, String description, String position) {
            type(name);
            key(Keyboard.KEY_TAB);
            type(description);
            key(Keyboard.KEY_TAB);
            selectAll();
            type(position);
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

        void shortcut(int code) {
            screen.editKeyTyped('\0', code, true, false, ignored -> Optional.empty());
            draw();
        }

        void type(String text) {
            for (char c : text.toCharArray()) screen.keyTyped(c, 0);
            draw();
        }
    }
}
