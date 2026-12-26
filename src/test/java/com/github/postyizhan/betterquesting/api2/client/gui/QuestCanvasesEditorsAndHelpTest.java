package com.github.postyizhan.betterquesting.api2.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestState;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonCustom;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorAction;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorActionContext;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorActionRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.editors.TextEditorMacro;
import com.github.postyizhan.betterquesting.api2.client.gui.help.HelpRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.help.HelpTopic;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelEntityPreview;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasFileDirectory;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestBookmarks;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestDatabase;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestSearch;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasSearch;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleTexture;
import com.github.postyizhan.betterquesting.misc.QuestSearchEntry;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestCanvasesEditorsAndHelpTest {
    @AfterEach
    void tearDown() {
        BQ_Settings.viewMode = false;
    }

    @Test
    void nativePropsIconDefaultIsNullAndRejectsMalformedNbt() {
        assertNull(NativeProps.ICON.getDefault());
        assertNull(NativeProps.CONFETTI_ICON.getDefault());
        assertNull(NativeProps.ICON.readValue(null));
        assertNull(NativeProps.ICON.readValue(new NBTTagCompound("")));
        assertTrue(NativeProps.ICON.writeValue((BigItemStack) null) instanceof NBTTagCompound);
    }

    @Test
    void questViewContextResolvesVisibilityAndStatesAndDrivesQuestCanvases() {
        UUID viewer = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID rootId = UUID.fromString("00000000-0000-0000-0000-000000000010");
        UUID childId = UUID.fromString("00000000-0000-0000-0000-000000000011");
        UUID hiddenId = UUID.fromString("00000000-0000-0000-0000-000000000012");
        UUID completedOnlyId = UUID.fromString("00000000-0000-0000-0000-000000000013");
        UUID lineId = UUID.fromString("00000000-0000-0000-0000-000000000100");

        QuestDatabase db = new QuestDatabase();
        IQuest root = db.createNew(rootId);
        root.setProperty(NativeProps.NAME, "Root Quest");
        root.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.NORMAL);

        IQuest child = db.createNew(childId);
        child.setProperty(NativeProps.NAME, "Child Quest");
        child.setRequirements(Set.of(rootId));
        child.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.SECRET);

        IQuest hidden = db.createNew(hiddenId);
        hidden.setProperty(NativeProps.NAME, "Hidden Quest");
        hidden.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);

        IQuest completedOnly = db.createNew(completedOnlyId);
        completedOnly.setProperty(NativeProps.NAME, "Completed Only Quest");
        completedOnly.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.COMPLETED);

        QuestLineDatabase lines = new QuestLineDatabase();
        QuestLine line = new QuestLine();
        line.setProperty(NativeProps.NAME, "Main Line");
        line.put(rootId, new QuestLineEntry(0, 0, 24, 24));
        line.put(childId, new QuestLineEntry(48, 0, 24, 24));
        line.put(hiddenId, new QuestLineEntry(96, 0, 24, 24));
        line.put(completedOnlyId, new QuestLineEntry(144, 0, 24, 24));
        lines.put(lineId, line);

        QuestViewContext ctx = new StubContext(db, lines, viewer, false, List.of(rootId));

        assertEquals(EnumQuestState.UNLOCKED, ctx.resolveState(root, viewer));
        assertEquals(EnumQuestState.LOCKED, ctx.resolveState(child, viewer));
        assertTrue(ctx.isQuestShown(root, viewer));
        assertFalse(ctx.isQuestShown(child, viewer));
        assertFalse(ctx.isQuestShown(hidden, viewer));
        assertFalse(ctx.isQuestShown(completedOnly, viewer));

        CanvasQuestLine canvasLine = new CanvasQuestLine(new GuiRectangle(0, 0, 200, 120), 0, ctx);
        canvasLine.setQuestLine(line);
        assertEquals(1, canvasLine.getQuestButtons().size());

        // viewMode reveals COMPLETED-visibility quest while keeping HIDDEN and locked SECRET hidden
        BQ_Settings.viewMode = true;
        assertFalse(ctx.isQuestShown(hidden, viewer));
        assertFalse(ctx.isQuestShown(child, viewer));
        assertTrue(ctx.isQuestShown(completedOnly, viewer));
        BQ_Settings.viewMode = false;

        root.setComplete(viewer, 100L);
        assertEquals(EnumQuestState.COMPLETED, ctx.resolveState(root, viewer));
        assertEquals(EnumQuestState.UNLOCKED, ctx.resolveState(child, viewer));
        assertTrue(ctx.isQuestShown(child, viewer));
        assertFalse(ctx.isQuestShown(hidden, viewer));
        assertFalse(ctx.isQuestShown(completedOnly, viewer));

        canvasLine.refreshQuestLine();
        assertEquals(2, canvasLine.getQuestButtons().size());

        BQ_Settings.viewMode = true;
        assertFalse(ctx.isQuestShown(hidden, viewer));
        assertTrue(ctx.isQuestShown(completedOnly, viewer));
        canvasLine.refreshQuestLine();
        assertEquals(3, canvasLine.getQuestButtons().size());
        BQ_Settings.viewMode = false;

        // Editors always see HIDDEN quests
        QuestViewContext editorCtx = new StubContext(db, lines, viewer, true, List.of(rootId));
        assertTrue(editorCtx.isQuestShown(hidden, viewer));
        assertTrue(editorCtx.isQuestShown(completedOnly, viewer));

        List<UUID> dbMatches = new ArrayList<>();
        CanvasQuestDatabase dbCanvas = new CanvasQuestDatabase(new GuiRectangle(0, 0, 200, 120), ctx) {
            @Override
            protected boolean addResult(Map.Entry<UUID, IQuest> entry, int index, int cachedWidth) {
                dbMatches.add(entry.getKey());
                return true;
            }
        };
        dbCanvas.setSearchFilter("child");
        for (int i = 0; i < 5; i++) {
            dbCanvas.stepSearch();
        }
        assertEquals(List.of(childId), dbMatches);

        CanvasQuestSearch search = new CanvasQuestSearch(new GuiRectangle(0, 0, 200, 120), ctx);
        search.setSearchFilter("root");
        for (int i = 0; i < 5; i++) {
            search.stepSearch();
        }
        assertEquals(1, search.getChildren().size());

        CanvasQuestBookmarks bookmarks = new CanvasQuestBookmarks(new GuiRectangle(0, 0, 200, 120), ctx);
        bookmarks.initPanel();
        assertEquals(1, bookmarks.getChildren().size());
    }

    @Test
    void chainVisibilityHandlesCyclesAndNormalRequiresAllPrerequisitesUnlocked() {
        UUID viewer = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID aId = UUID.fromString("00000000-0000-0000-0000-000000000020");
        UUID bId = UUID.fromString("00000000-0000-0000-0000-000000000021");
        UUID lockedRootId = UUID.fromString("00000000-0000-0000-0000-000000000022");
        UUID lockedPrereqId = UUID.fromString("00000000-0000-0000-0000-000000000023");
        UUID unlockedPrereqId = UUID.fromString("00000000-0000-0000-0000-000000000024");
        UUID foreshadowId = UUID.fromString("00000000-0000-0000-0000-000000000025");

        QuestDatabase db = new QuestDatabase();
        IQuest a = db.createNew(aId);
        a.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.CHAIN);
        a.setRequirements(Set.of(bId));
        IQuest b = db.createNew(bId);
        b.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.CHAIN);
        b.setRequirements(Set.of(aId));

        IQuest lockedRoot = db.createNew(lockedRootId);
        IQuest lockedPrereq = db.createNew(lockedPrereqId);
        lockedPrereq.setRequirements(Set.of(lockedRootId));
        IQuest unlockedPrereq = db.createNew(unlockedPrereqId);
        IQuest foreshadow = db.createNew(foreshadowId);
        foreshadow.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.NORMAL);
        foreshadow.setRequirements(Set.of(unlockedPrereqId, lockedPrereqId));

        QuestViewContext ctx = new StubContext(db, new QuestLineDatabase(), viewer, false, List.of());
        assertFalse(ctx.isQuestShown(aId, a, viewer));
        assertFalse(ctx.isQuestShown(bId, b, viewer));

        // Only unlockedPrereq is unlocked; lockedPrereq is locked -> NORMAL foreshadow must stay hidden
        assertFalse(ctx.isQuestShown(foreshadowId, foreshadow, viewer));
        lockedRoot.setComplete(viewer, 100L);
        assertTrue(ctx.isQuestShown(foreshadowId, foreshadow, viewer));
    }

    @Test
    void remoteCompletionOverrideUnlocksDependentsAndUpdatesState() {
        UUID viewer = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID parentId = UUID.fromString("00000000-0000-0000-0000-000000000030");
        UUID childId = UUID.fromString("00000000-0000-0000-0000-000000000031");

        QuestDatabase db = new QuestDatabase();
        IQuest parent = db.createNew(parentId);
        IQuest child = db.createNew(childId);
        child.setRequirements(Set.of(parentId));

        Set<UUID> remoteComplete = Set.of(parentId);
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
                return viewer;
            }

            @Override
            public boolean isEditMode() {
                return false;
            }

            @Override
            public boolean canUserEdit() {
                return false;
            }

            @Override
            public List<UUID> bookmarkedQuestIds() {
                return List.of();
            }

            @Override
            public boolean isQuestComplete(@Nullable UUID questId, @Nullable IQuest quest, @Nullable UUID playerId) {
                return (questId != null && remoteComplete.contains(questId)) || (quest != null && quest.isComplete(playerId));
            }
        };

        assertEquals(EnumQuestState.COMPLETED, ctx.resolveState(parentId, parent, viewer));
        assertEquals(EnumQuestState.UNLOCKED, ctx.resolveState(childId, child, viewer));
    }

    @Test
    void bookmarksPreferSavedLineIdAndResolveOnceAndDisableHiddenButtons() {
        UUID viewer = UUID.fromString("00000000-0000-0000-0000-000000000004");
        UUID qId = UUID.fromString("00000000-0000-0000-0000-000000000040");
        UUID hiddenQId = UUID.fromString("00000000-0000-0000-0000-000000000041");
        UUID line1Id = UUID.fromString("00000000-0000-0000-0000-000000000101");
        UUID line2Id = UUID.fromString("00000000-0000-0000-0000-000000000102");

        QuestDatabase db = new QuestDatabase();
        IQuest visible = db.createNew(qId);
        visible.setProperty(NativeProps.NAME, "Dual Chapter Quest");
        IQuest hidden = db.createNew(hiddenQId);
        hidden.setProperty(NativeProps.NAME, "Hidden Search Quest");
        hidden.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);

        QuestLineDatabase lines = new QuestLineDatabase();
        QuestLine line1 = new QuestLine();
        line1.setProperty(NativeProps.NAME, "Line One");
        line1.put(qId, new QuestLineEntry(0, 0, 24, 24));
        line1.put(hiddenQId, new QuestLineEntry(32, 0, 24, 24));
        QuestLine line2 = new QuestLine();
        line2.setProperty(NativeProps.NAME, "Line Two");
        line2.put(qId, new QuestLineEntry(0, 0, 24, 24));
        lines.put(line1Id, line1);
        lines.put(line2Id, line2);

        List<QuestViewContext.BookmarkRef> refs = List.of(
            new QuestViewContext.BookmarkRef(qId, line2Id),
            new QuestViewContext.BookmarkRef(hiddenQId, line1Id)
        );
        QuestViewContext ctx = new StubContext(db, lines, viewer, false, List.of(qId, hiddenQId)) {
            @Override
            public List<BookmarkRef> bookmarkRefs() {
                return refs;
            }
        };

        List<QuestSearchEntry> resolved = new ArrayList<>();
        CanvasQuestBookmarks bookmarks = new CanvasQuestBookmarks(new GuiRectangle(0, 0, 200, 120), ctx) {
            @Override
            protected void addResult(QuestSearchEntry entry, int index, int cachedWidth) {
                resolved.add(entry);
                super.addResult(entry, index, cachedWidth);
            }
        };
        bookmarks.initPanel();
        assertEquals(2, resolved.size());
        assertEquals(line2Id, resolved.get(0).getQuestLine().getKey());
        PanelButtonQuest hiddenBookmarkBtn = bookmarks.getButtonAt(10, 40);
        assertTrue(hiddenBookmarkBtn != null);
        assertFalse(hiddenBookmarkBtn.isActive());

        CanvasQuestSearch search = new CanvasQuestSearch(new GuiRectangle(0, 0, 200, 120), ctx);
        search.setSearchFilter("hidden search");
        for (int i = 0; i < 5; i++) {
            search.stepSearch();
        }
        PanelButtonQuest hiddenSearchBtn = search.getChildren().stream()
            .filter(PanelButtonCustom.class::isInstance)
            .map(PanelButtonCustom.class::cast)
            .flatMap(c -> c.getChildren().stream())
            .filter(PanelButtonQuest.class::isInstance)
            .map(PanelButtonQuest.class::cast)
            .findFirst()
            .orElse(null);
        assertTrue(hiddenSearchBtn != null);
        assertFalse(hiddenSearchBtn.isActive());
    }

    @Test
    void resolveLineIconTextureReturnsSimpleTextureForBundledIcon() {
        QuestLine line = new QuestLine();
        line.setProperty(QuestLine.ICON_ID, "betterquesting:textures/gui/line_icons/map.png");
        IGuiTexture tex = QuestViewContext.DEFAULT.resolveLineIconTexture(line);
        assertTrue(tex instanceof SimpleTexture);
    }

    @Test
    void canvasSearchWithDeduplicatePreservesPendingQueueAcrossBatches() {
        List<String> emitted = new ArrayList<>();
        List<String> source = List.of("a", "b", "c", "d");
        CanvasSearch<String, String> search = new CanvasSearch<>(new GuiRectangle(0, 0, 200, 120), true) {
            @Override
            protected Iterator<String> getIterator() {
                return source.iterator();
            }

            @Override
            protected void queryMatches(String value, String query, ArrayDeque<String> results) {
                results.add(value + "-1");
                results.add(value + "-2");
                results.add(value + "-1"); // duplicate inside slice
            }

            @Override
            protected boolean addResult(String entry, int index, int cachedWidth) {
                emitted.add(entry);
                return true;
            }
        };
        search.setSearchFilter("");
        for (int i = 0; i < 5; i++) {
            search.stepSearch();
        }
        assertEquals(List.of("a-1", "a-2", "b-1", "b-2", "c-1", "c-2", "d-1", "d-2"), emitted);
    }

    @Test
    void panelEntityPreviewSetRotationFixedUpdatesDrivers() throws ReflectiveOperationException {
        PanelEntityPreview preview = new PanelEntityPreview(new GuiRectangle(0, 0, 64, 64), null);
        preview.setRotationFixed(45F, 90F);
        Field pitchField = PanelEntityPreview.class.getDeclaredField("pitchDriver");
        Field yawField = PanelEntityPreview.class.getDeclaredField("yawDriver");
        pitchField.setAccessible(true);
        yawField.setAccessible(true);
        @SuppressWarnings("unchecked")
        IValueIO<Float> pitch = (IValueIO<Float>) pitchField.get(preview);
        @SuppressWarnings("unchecked")
        IValueIO<Float> yaw = (IValueIO<Float>) yawField.get(preview);
        assertEquals(45F, pitch.readValue());
        assertEquals(90F, yaw.readValue());
    }

    @Test
    void canvasFileDirectoryListsDirectoriesFirstAndFilters(@TempDir Path tempDir) throws IOException {
        Files.createDirectories(tempDir.resolve("beta_dir"));
        Files.createFile(tempDir.resolve("alpha.json"));
        Files.createFile(tempDir.resolve("gamma.txt"));

        List<String> names = new ArrayList<>();
        CanvasFileDirectory browser = new CanvasFileDirectory(
            new GuiRectangle(0, 0, 200, 120), tempDir.toFile(), null) {
            @Override
            protected boolean addResult(File entry, int index, int cachedWidth) {
                names.add(entry.getName());
                return true;
            }
        };
        browser.setSearchFilter("");
        browser.stepSearch();
        assertEquals(List.of("beta_dir", "alpha.json", "gamma.txt"), names);

        names.clear();
        browser.setSearchFilter(".json");
        browser.stepSearch();
        assertEquals(List.of("alpha.json"), names);
    }

    @Test
    void textEditorActionsAndHelpRegistryWorkHeadlessly() {
        List<TextEditorAction> actions = TextEditorActionRegistry.getAll();
        assertEquals(13, actions.size());

        FakeHost host = new FakeHost("§cHello");
        TextEditorActionContext ctx = new TextEditorActionContext(host);
        ctx.clearFormatting();
        assertEquals("Hello", host.selected);

        TextEditorMacro macro = new TextEditorMacro("test.key", "[b]", "[/b]");
        assertEquals("[b]Hello[/b]", macro.wrap("Hello"));
        macro.execute(ctx);
        assertEquals("[b]Hello[/b]", host.selected);

        ResourceKey customKey = new ResourceKey("betterquesting", "test_batch3_action");
        TextEditorActionRegistry.register(customKey, macro);
        assertEquals(14, TextEditorActionRegistry.getAll().size());

        assertEquals(8, HelpRegistry.INSTANCE.getTopics().length);
        HelpTopic t1 = new HelpTopic("a", "b");
        HelpTopic t2 = new HelpTopic("a", "b");
        assertEquals(t1, t2);
        assertEquals(t1.hashCode(), t2.hashCode());
    }

    @Test
    void questSearchEntryMatchesByQuestAndLineIds() {
        UUID qId = UUID.randomUUID();
        UUID lId = UUID.randomUUID();
        QuestSearchEntry a = new QuestSearchEntry(
            new AbstractMap.SimpleImmutableEntry<>(qId, null),
            new AbstractMap.SimpleImmutableEntry<>(lId, null));
        QuestSearchEntry b = new QuestSearchEntry(
            new AbstractMap.SimpleImmutableEntry<>(qId, null),
            new AbstractMap.SimpleImmutableEntry<>(lId, null));
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    private static final class FakeHost implements TextEditorActionContext.Host {
        private String selected;

        private FakeHost(String selected) {
            this.selected = selected;
        }

        @Override
        public String getSelectedText() {
            return selected;
        }

        @Override
        public void replaceSelectedText(String text) {
            this.selected = text;
        }

        @Override
        public void openPopup(IGuiPanel panel) {
        }
    }

    private static class StubContext implements QuestViewContext {
        private final IQuestDatabase questDatabase;
        private final QuestLineDatabase lines;
        private final UUID viewerId;
        private final boolean canUserEdit;
        private final List<UUID> bookmarkedQuestIds;

        private StubContext(
            IQuestDatabase questDatabase,
            QuestLineDatabase lines,
            UUID viewerId,
            boolean canUserEdit,
            List<UUID> bookmarkedQuestIds
        ) {
            this.questDatabase = questDatabase;
            this.lines = lines;
            this.viewerId = viewerId;
            this.canUserEdit = canUserEdit;
            this.bookmarkedQuestIds = bookmarkedQuestIds;
        }

        @Override
        public IQuestDatabase questDatabase() {
            return questDatabase;
        }

        @Override
        public List<Map.Entry<UUID, IQuestLine>> questLines() {
            return lines.getOrderedEntries();
        }

        @Override
        public UUID viewerId() {
            return viewerId;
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
            return bookmarkedQuestIds;
        }
    }
}
