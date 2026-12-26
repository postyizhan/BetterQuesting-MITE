package com.github.postyizhan.betterquesting.client.gui2.editors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.client.importers.IImporter;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.questing.IQuestLineDatabase;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasFileDirectory;
import com.github.postyizhan.betterquesting.client.importers.ImportedQuestLines;
import com.github.postyizhan.betterquesting.client.importers.ImportedQuests;
import com.github.postyizhan.betterquesting.client.importers.ImporterRegistry;
import com.github.postyizhan.betterquesting.client.importers.NativeJsonImporter;
import com.github.postyizhan.betterquesting.core.storage.json.NbtJsonCodec;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.editor.EditorImportTransportPackets;
import com.github.postyizhan.betterquesting.network.editor.EditorPayloadTransport;
import com.github.postyizhan.betterquesting.network.fragment.BoundedFragmentAssembler;
import com.github.postyizhan.betterquesting.network.fragment.QuestingFragment;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.platform.api.DirtyPlayerSink;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineEntry;
import java.io.File;
import java.io.FileFilter;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class M5Batch2FileBrowserAndImporterTest {
    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
    }

    @AfterEach
    void tearDown() {
        PEventBroadcaster.INSTANCE.onGuiOpen(null);
    }

    // === 1. GuiFileBrowser & CanvasFileDirectory ===

    @Test
    void fileBrowserSupportsSingleAndMultiSelectAndFilter() throws IOException {
        Path subDir = Files.createDirectory(tempDir.resolve("subdir"));
        Path jsonA = Files.writeString(tempDir.resolve("a.json"), "{}");
        Path jsonB = Files.writeString(tempDir.resolve("b.json"), "{}");
        Path txtC = Files.writeString(tempDir.resolve("c.txt"), "ignored");

        FileFilter jsonFilter = NativeJsonImporter.INSTANCE.getFileFilter();
        assertTrue(jsonFilter.accept(subDir.toFile()));
        assertTrue(jsonFilter.accept(jsonA.toFile()));
        assertFalse(jsonFilter.accept(txtC.toFile()));

        // Multi-select (default true)
        AtomicReference<File[]> captured = new AtomicReference<>();
        GuiFileBrowser multi = new GuiFileBrowser(null, captured::set, tempDir.toFile(), jsonFilter);
        assertTrue(multi.isMultiSelect());
        multi.selectFile(jsonA.toFile());
        multi.selectFile(jsonB.toFile());
        multi.selectFile(jsonA.toFile()); // duplicate ignored
        multi.selectFile(subDir.toFile()); // directory ignored
        assertEquals(2, multi.getSelectedFiles().size());

        multi.removeSelectedFile(jsonA.toFile());
        assertEquals(List.of(jsonB.toFile()), multi.getSelectedFiles());

        multi.onPanelEvent(new PEventButton(new PanelButton(new GuiRectangle(0, 0, 10, 10), 0, "Done")));
        assertNotNull(captured.get());
        assertEquals(1, captured.get().length);
        assertEquals(jsonB.toFile(), captured.get()[0]);

        // Single-select
        GuiFileBrowser single = new GuiFileBrowser(null, null, tempDir.toFile(), jsonFilter).allowMultiSelect(false);
        assertFalse(single.isMultiSelect());
        single.selectFile(jsonA.toFile());
        single.selectFile(jsonB.toFile());
        assertEquals(List.of(jsonB.toFile()), single.getSelectedFiles());

        // Switching multi-select off after multiple selections trims to last selected entry
        GuiFileBrowser trimmed = new GuiFileBrowser(null, null, tempDir.toFile(), jsonFilter);
        trimmed.selectFile(jsonA.toFile());
        trimmed.selectFile(jsonB.toFile());
        assertEquals(2, trimmed.getSelectedFiles().size());
        trimmed.allowMultiSelect(false);
        assertEquals(List.of(jsonB.toFile()), trimmed.getSelectedFiles());

        // Done must call openScreen(this.parent) BEFORE invoking callback
        String browserSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/client/gui2/editors/GuiFileBrowser.java"));
        int openIdx = browserSrc.indexOf("openScreen(this.parent);");
        int cbIdx = browserSrc.indexOf("callback.setValue(chosen);");
        assertTrue(openIdx > 0 && cbIdx > openIdx,
            "GuiFileBrowser Done must open parent screen before invoking callback");

        // Navigate up / directory normalization when given a file path
        GuiFileBrowser fromFile = new GuiFileBrowser(null, null, jsonA.toFile(), jsonFilter);
        assertEquals(tempDir.toFile().getAbsoluteFile(), fromFile.getCurrentDirectory());
        assertDoesNotThrow(() -> fromFile.navigateTo(null));
        assertDoesNotThrow(fromFile::navigateUp);

        // CanvasFileDirectory lists directories + filtered files safely
        List<String> names = new ArrayList<>();
        CanvasFileDirectory dirCanvas = new CanvasFileDirectory(
            new GuiRectangle(0, 0, 200, 100), tempDir.toFile(), jsonFilter) {
            @Override
            protected boolean addResult(File entry, int index, int width) {
                names.add(entry.getName());
                return true;
            }
        };
        dirCanvas.initPanel();
        dirCanvas.stepSearch();
        assertTrue(names.contains("subdir"));
        assertTrue(names.contains("a.json"));
        assertTrue(names.contains("b.json"));
        assertFalse(names.contains("c.txt"));
        assertEquals("subdir", names.get(0)); // directories sorted before files
    }

    // === 2. ImporterRegistry, ImportedQuests & NativeJsonImporter ===

    @Test
    void importerRegistryRejectsNullAndDuplicates() {
        assertThrows(NullPointerException.class, () -> ImporterRegistry.INSTANCE.registerImporter(null));
        IImporter dummy = new IImporter() {
            @Override
            public String getUnlocalisedName() {
                return "test.dummy.name";
            }

            @Override
            public String getUnlocalisedDescription() {
                return "test.dummy.desc";
            }

            @Override
            public FileFilter getFileFilter() {
                return f -> true;
            }

            @Override
            public void loadFiles(IQuestDatabase questDB, IQuestLineDatabase lineDB, File[] files) {
            }
        };
        try {
            ImporterRegistry.INSTANCE.registerImporter(dummy);
            assertTrue(ImporterRegistry.INSTANCE.getImporters().contains(dummy));
            assertThrows(IllegalArgumentException.class, () -> ImporterRegistry.INSTANCE.registerImporter(dummy));
        } finally {
            ImporterRegistry.INSTANCE.getImporters().remove(dummy);
        }
    }

    @Test
    void importedQuestsIgnoresProgressSerialization() {
        ImportedQuests db = new ImportedQuests();
        UUID qid = new UUID(1, 1);
        UUID player = new UUID(2, 2);
        QuestInstance q = (QuestInstance) db.createNew(qid);
        q.setComplete(player, 12345L);
        NBTTagList progress = db.writeProgressToNBT(new NBTTagList(), List.of(player));
        assertEquals(0, progress.tagCount());

        NBTTagList incoming = new NBTTagList();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("questIDHigh", qid.getMostSignificantBits());
        tag.setLong("questIDLow", qid.getLeastSignificantBits());
        incoming.appendTag(tag);
        assertDoesNotThrow(() -> db.readProgressFromNBT(incoming, false));
    }

    @Test
    void nativeJsonImporterLoadsValidFormatRemapsAcrossFilesAndSkipsCorruptFiles() throws IOException {
        UUID sharedQ1 = UUID.fromString("00000000-0000-0000-0000-000000000101");
        UUID sharedQ2 = UUID.fromString("00000000-0000-0000-0000-000000000102");
        UUID sharedLine = UUID.fromString("00000000-0000-0000-0000-000000000201");

        Path file1 = writeFormat310Json(tempDir.resolve("pack1.json"),
            sharedQ1, "Pack 1 Root", sharedQ2, "Pack 1 Child",
            IQuest.RequirementType.HIDDEN, sharedLine, "Chapter One");
        Path file2 = writeFormat310Json(tempDir.resolve("pack2.json"),
            sharedQ1, "Pack 2 Root", sharedQ2, "Pack 2 Child",
            IQuest.RequirementType.IMPLICIT, sharedLine, "Chapter Two");

        Path corrupt = Files.writeString(tempDir.resolve("corrupt.json"), "{broken json", StandardCharsets.UTF_8);
        Path arrayRoot = Files.writeString(tempDir.resolve("array.json"), "[1, 2, 3]", StandardCharsets.UTF_8);
        Path badTypes = Files.writeString(tempDir.resolve("bad_types.json"),
            "{\"questDatabase:8\":\"oops\",\"questLines:9\":{}}", StandardCharsets.UTF_8);
        Path missingKeys = Files.writeString(tempDir.resolve("missing.json"),
            "{\"format:8\":\"3.1.0\"}", StandardCharsets.UTF_8);

        ImportedQuests questDB = new ImportedQuests();
        ImportedQuestLines lineDB = new ImportedQuestLines();
        assertDoesNotThrow(() -> NativeJsonImporter.INSTANCE.loadFiles(
            questDB, lineDB, new File[] {
                file1.toFile(), corrupt.toFile(), arrayRoot.toFile(), badTypes.toFile(),
                missingKeys.toFile(), file2.toFile()
            }));

        assertEquals(4, questDB.size(), "Two files with colliding UUIDs must produce 4 distinct quests");
        assertEquals(2, lineDB.size(), "Two files with colliding chapter UUIDs must produce 2 distinct chapters");

        List<Map.Entry<UUID, IQuestLine>> lines = lineDB.getOrderedEntries();
        assertEquals("Chapter One", lines.get(0).getValue().getProperty(NativeProps.NAME));
        assertEquals("Chapter Two", lines.get(1).getValue().getProperty(NativeProps.NAME));

        // Verify internal prereqs + RequirementType stayed isolated per chapter
        verifyChapterLink(questDB, lines.get(0).getValue(), "Pack 1 Root", "Pack 1 Child",
            IQuest.RequirementType.HIDDEN);
        verifyChapterLink(questDB, lines.get(1).getValue(), "Pack 2 Root", "Pack 2 Child",
            IQuest.RequirementType.IMPLICIT);
    }

    private static void verifyChapterLink(QuestDatabase db, IQuestLine line, String rootName, String childName,
        IQuest.RequirementType expectedType) {
        assertEquals(2, line.size());
        UUID rootId = null;
        UUID childId = null;
        for (UUID qid : line.keySet()) {
            IQuest q = db.get(qid);
            assertNotNull(q);
            String name = q.getProperty(NativeProps.NAME);
            if (rootName.equals(name)) rootId = qid;
            if (childName.equals(name)) childId = qid;
        }
        assertNotNull(rootId);
        assertNotNull(childId);
        IQuest child = db.get(childId);
        assertEquals(Set.of(rootId), child.getRequirements());
        assertEquals(expectedType, child.getRequirementType(rootId));
    }

    private static Path writeFormat310Json(Path path, UUID q1Id, String q1Name, UUID q2Id, String q2Name,
        IQuest.RequirementType reqType, UUID lineId, String lineName) throws IOException {
        QuestDatabase qdb = new QuestDatabase();
        QuestInstance q1 = (QuestInstance) qdb.createNew(q1Id);
        q1.setProperty(NativeProps.NAME, q1Name);
        QuestInstance q2 = (QuestInstance) qdb.createNew(q2Id);
        q2.setProperty(NativeProps.NAME, q2Name);
        q2.setRequirements(Set.of(q1Id));
        q2.setRequirementType(q1Id, reqType);

        QuestLineDatabase ldb = new QuestLineDatabase();
        QuestLine line = (QuestLine) ldb.createNew(lineId);
        line.setProperty(NativeProps.NAME, lineName);
        line.put(q1Id, new QuestLineEntry(0, 0, 24, 24));
        line.put(q2Id, new QuestLineEntry(32, 0, 24, 24));
        line.setQuestOrder(List.of(q1Id, q2Id));

        NBTTagCompound root = new NBTTagCompound();
        root.setString("format", "3.1.0");
        root.setTag("questDatabase", qdb.writeToNBT(new NBTTagList(), null));
        root.setTag("questLines", ldb.writeToNBT(new NBTTagList(), null));

        String json = new NbtJsonCodec().toJson(root, true).toString();
        return Files.writeString(path, json, StandardCharsets.UTF_8);
    }

    // === 3. EditorImportTransportPackets ===

    @Test
    void importTransportChannelAndMultiFragmentRoundTrip() throws IOException {
        String channel = EditorImportTransportPackets.CHANNEL.toString();
        assertEquals("betterquesting:imp", channel);
        assertTrue(channel.length() <= 20);

        // Build > 40 KiB payload to force multi-fragment splitting
        NBTTagList quests = new NBTTagList();
        String bigDesc = "D".repeat(4_000);
        for (int i = 0; i < 12; i++) {
            NBTTagCompound q = new NBTTagCompound();
            q.setString("name", "Q" + i);
            q.setString("desc", bigDesc);
            quests.appendTag(q);
        }
        NBTTagList chapters = new NBTTagList();
        NBTTagCompound ch = new NBTTagCompound();
        ch.setString("name", "Big Chapter");
        chapters.appendTag(ch);

        List<Packet> packets = EditorImportTransportPackets.encodeC2S(quests, chapters);
        assertTrue(packets.size() >= 2, "Payload > 32766 bytes must split into multiple fragments");

        BoundedFragmentAssembler assembler = EditorPayloadTransport.newAssembler();
        try {
            NBTTagCompound decoded = null;
            for (Packet packet : packets) {
                assertEquals(EditorImportTransportPackets.CHANNEL, packet.getChannel());
                byte[] frame = packet.toVanilla().data;
                assertTrue(frame.length <= PacketLimits.MAX_ENVELOPE_BYTES,
                    "Every fragment must be <= 32766 bytes, got " + frame.length);

                Optional<QuestingFragment> frag = EditorPayloadTransport.decodeFragment(frame);
                assertTrue(frag.isPresent());
                Optional<NBTTagCompound> maybeRoot = EditorPayloadTransport.acceptAndDecode(
                    assembler, frag.get(), 1_000L);
                if (maybeRoot.isPresent()) {
                    decoded = maybeRoot.get();
                }
            }
            assertNotNull(decoded);
            var req = EditorImportTransportPackets.decodeC2S(decoded).orElseThrow();
            assertEquals(12, req.quests().tagCount());
            assertEquals(1, req.chapters().tagCount());
        } finally {
            assembler.close();
        }

        // Malformed / missing fields rejected
        assertTrue(EditorImportTransportPackets.decodeC2S(null).isEmpty());
        assertTrue(EditorImportTransportPackets.decodeC2S(new NBTTagCompound()).isEmpty());
        NBTTagCompound missingChapters = new NBTTagCompound();
        missingChapters.setTag("quests", new NBTTagList());
        assertTrue(EditorImportTransportPackets.decodeC2S(missingChapters).isEmpty());
        NBTTagCompound wrongType = new NBTTagCompound();
        wrongType.setString("quests", "bad");
        wrongType.setTag("chapters", new NBTTagList());
        assertTrue(EditorImportTransportPackets.decodeC2S(wrongType).isEmpty());
    }

    // === 4. EditorImportServerWiring ===

    @Test
    void serverImportRemapsFreshIdsPreservesTypesAndRejectsOutOfBoundsWithoutMutation() throws Exception {
        Set<UUID> dirtyPlayers = new HashSet<>();
        QuestDatabase liveQuests = new QuestDatabase(new DirtyPlayerSink() {
            @Override
            public void markDirty(UUID uuid) {
                if (uuid != null) dirtyPlayers.add(uuid);
            }

            @Override
            public void markDirty(Collection<UUID> uuids) {
                dirtyPlayers.addAll(uuids);
            }
        });
        QuestLineDatabase liveLines = new QuestLineDatabase();

        UUID existingQ = UUID.fromString("00000000-0000-0000-0000-000000001001");
        UUID existingLine = UUID.fromString("00000000-0000-0000-0000-000000002001");
        QuestInstance eq = (QuestInstance) liveQuests.createNew(existingQ);
        eq.setProperty(NativeProps.NAME, "Existing Quest");
        QuestLine el = (QuestLine) liveLines.createNew(existingLine);
        el.setProperty(NativeProps.NAME, "Existing Chapter");
        el.put(existingQ, new QuestLineEntry(0, 0, 24, 24));

        // Imported payload intentionally collides with existingQ & existingLine
        UUID danglingReq = UUID.fromString("00000000-0000-0000-0000-000000009999");
        UUID impQ2 = UUID.fromString("00000000-0000-0000-0000-000000001002");

        QuestDatabase impQuests = new QuestDatabase();
        QuestInstance iq1 = (QuestInstance) impQuests.createNew(existingQ);
        iq1.setProperty(NativeProps.NAME, "Imported Root");
        QuestInstance iq2 = (QuestInstance) impQuests.createNew(impQ2);
        iq2.setProperty(NativeProps.NAME, "Imported Child");
        iq2.setRequirements(Set.of(existingQ, danglingReq));
        iq2.setRequirementType(existingQ, IQuest.RequirementType.HIDDEN);

        QuestLineDatabase impLines = new QuestLineDatabase();
        QuestLine il = (QuestLine) impLines.createNew(existingLine);
        il.setProperty(NativeProps.NAME, "Imported Chapter");
        il.put(existingQ, new QuestLineEntry(10, 10, 24, 24));
        il.put(impQ2, new QuestLineEntry(40, 10, 24, 24));
        il.put(danglingReq, new QuestLineEntry(70, 10, 24, 24)); // unmapped -> skipped
        il.setQuestOrder(List.of(impQ2, existingQ));

        NBTTagList questsTag = impQuests.writeToNBT(new NBTTagList(), null);
        NBTTagList linesTag = impLines.writeToNBT(new NBTTagList(), null);

        Object outcome = invokeApplyImport(null, questsTag, linesTag, liveQuests, liveLines);
        assertTrue((boolean) invokeNoArg(outcome, "committed"));

        @SuppressWarnings("unchecked")
        Set<UUID> addedQuests = (Set<UUID>) invokeNoArg(outcome, "addedQuestIds");
        @SuppressWarnings("unchecked")
        Set<UUID> addedLines = (Set<UUID>) invokeNoArg(outcome, "addedChapterIds");

        assertEquals(2, addedQuests.size());
        assertEquals(1, addedLines.size());
        assertFalse(addedQuests.contains(existingQ), "Imported quests must receive fresh non-colliding UUIDs");
        assertFalse(addedQuests.contains(impQ2), "Imported quests must receive fresh non-colliding UUIDs");
        assertFalse(addedLines.contains(existingLine), "Imported chapters must receive fresh non-colliding UUIDs");

        // Original entries remain intact
        assertEquals("Existing Quest", liveQuests.get(existingQ).getProperty(NativeProps.NAME));
        assertEquals("Existing Chapter", liveLines.get(existingLine).getProperty(NativeProps.NAME));

        UUID newLineId = addedLines.iterator().next();
        IQuestLine newLine = liveLines.get(newLineId);
        assertEquals("Imported Chapter", newLine.getProperty(NativeProps.NAME));
        assertEquals(2, newLine.size(), "Unmapped dangling quest entry must be skipped");

        List<UUID> orderedInChapter = newLine.orderedEntries().map(Map.Entry::getKey).toList();
        UUID newChildId = orderedInChapter.get(0);
        UUID newRootId = orderedInChapter.get(1);
        assertEquals("Imported Child", liveQuests.get(newChildId).getProperty(NativeProps.NAME));
        assertEquals("Imported Root", liveQuests.get(newRootId).getProperty(NativeProps.NAME));
        assertEquals(Set.of(newRootId), liveQuests.get(newChildId).getRequirements(),
            "Internal prereq must be remapped and dangling ref dropped");
        assertEquals(IQuest.RequirementType.HIDDEN, liveQuests.get(newChildId).getRequirementType(newRootId));

        // Completing an imported quest must trigger liveQuests' DirtyPlayerSink
        UUID testPlayer = UUID.fromString("00000000-0000-0000-0000-00000000abcd");
        dirtyPlayers.clear();
        liveQuests.get(newRootId).setComplete(testPlayer, 5000L);
        assertTrue(dirtyPlayers.contains(testPlayer),
            "Imported quest must inherit liveQuests DirtyPlayerSink");

        // Out-of-bounds chapter name rejected with zero mutation to live DBs
        int questsBefore = liveQuests.size();
        int linesBefore = liveLines.size();
        QuestLineDatabase badLines = new QuestLineDatabase();
        QuestLine badLine = (QuestLine) badLines.createNew(UUID.randomUUID());
        badLine.setProperty(NativeProps.NAME, "X".repeat(LoginChapterSnapshot.MAX_NAME_UTF16 + 1));
        badLine.put(existingQ, new QuestLineEntry(0, 0, 24, 24));
        Object rejected = invokeApplyImport(
            null,
            impQuests.writeToNBT(new NBTTagList(), null),
            badLines.writeToNBT(new NBTTagList(), null),
            liveQuests,
            liveLines);
        assertFalse((boolean) invokeNoArg(rejected, "committed"));
        assertEquals(questsBefore, liveQuests.size());
        assertEquals(linesBefore, liveLines.size());

        // Check permission check occurs BEFORE fragment buffering in source
        String wiringSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/platform/fml/EditorImportServerWiring.java"));
        int permIdx = wiringSrc.indexOf("QuestEditServerWiring.isEditor");
        int writableIdx = wiringSrc.indexOf("CommonBootstrap.writableQuestDatabase");
        int bufferIdx = wiringSrc.indexOf("ASSEMBLERS.computeIfAbsent");
        assertTrue(writableIdx > 0 && permIdx > 0 && bufferIdx > permIdx && bufferIdx > writableIdx,
            "writableQuestDatabase and isEditor checks must precede ASSEMBLERS allocation");
        assertTrue(wiringSrc.contains("REJECTIONS.onRejection"));
        assertTrue(wiringSrc.contains("EditorChapterTransportPackets.encodeS2CSync"));
        assertTrue(wiringSrc.contains("QuestSyncPayloadCodec.TAG_QUEST_LIST"));

        String importerSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/client/importers/NativeJsonImporter.java"));
        assertTrue(importerSrc.contains("LinkOption.NOFOLLOW_LINKS"));
    }

    private static Object invokeNoArg(Object target, String methodName) throws Exception {
        Method m = target.getClass().getDeclaredMethod(methodName);
        m.setAccessible(true);
        return m.invoke(target);
    }

    private static Object invokeApplyImport(MinecraftServer server, NBTTagList questsTag, NBTTagList chaptersTag,
        QuestDatabase liveQuests, QuestLineDatabase liveLines) throws Exception {
        Class<?> cls = Class.forName(
            "com.github.postyizhan.betterquesting.platform.fml.EditorImportServerWiring");
        Method m = cls.getDeclaredMethod("applyImport",
            MinecraftServer.class, NBTTagList.class, NBTTagList.class,
            QuestDatabase.class, QuestLineDatabase.class);
        m.setAccessible(true);
        return m.invoke(null, server, questsTag, chaptersTag, liveQuests, liveLines);
    }

    // === 5. GuiImporters & GuiQuestLinesEditor wiring ===

    @Test
    void guiImportersDispatchesToViewContextAndGuiQuestLinesEditorWiresImportButton() throws IOException {
        AtomicInteger imports = new AtomicInteger();
        AtomicReference<IQuestDatabase> receivedQuests = new AtomicReference<>();
        AtomicReference<IQuestLineDatabase> receivedLines = new AtomicReference<>();

        QuestViewContext ctx = new QuestViewContext() {
            @Override
            public IQuestDatabase questDatabase() {
                return new QuestDatabase();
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
            public void importQuests(IQuestDatabase quests, IQuestLineDatabase lines) {
                imports.incrementAndGet();
                receivedQuests.set(quests);
                receivedLines.set(lines);
            }
        };

        GuiImporters screen = new GuiImporters(null, ctx);
        screen.setLastImporter(NativeJsonImporter.INSTANCE);

        // Empty / invalid file must not call importQuests
        Path badFile = Files.writeString(tempDir.resolve("bad.json"), "not json", StandardCharsets.UTF_8);
        screen.setValue(new File[] { badFile.toFile() });
        assertEquals(0, imports.get());

        // Valid file triggers viewContext.importQuests
        UUID q1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        UUID lid = UUID.randomUUID();
        Path validFile = writeFormat310Json(tempDir.resolve("valid.json"),
            q1, "Start", q2, "Next", IQuest.RequirementType.NORMAL, lid, "Main");
        screen.setValue(new File[] { validFile.toFile() });
        assertEquals(1, imports.get());
        assertEquals(2, receivedQuests.get().size());
        assertEquals(1, receivedLines.get().size());

        // Source wiring checks
        String editorSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/client/gui2/editors/GuiQuestLinesEditor.java"));
        assertTrue(editorSrc.contains("case 2 -> openScreen(new GuiImporters(this, viewContext));"));
        assertFalse(editorSrc.contains("case 2 -> openPopup("));

        String clientModSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/BetterQuestingClientMod.java"));
        assertTrue(clientModSrc.contains("ThemeRegistry.INSTANCE.setDefaultGui(PresetGUIs.FILE_EXPLORE"));
        assertTrue(clientModSrc.contains("ImporterRegistry.INSTANCE.registerImporter(NativeJsonImporter.INSTANCE)"));

        String bridgeSrc = Files.readString(Path.of(
            "src/main/java/com/github/postyizhan/betterquesting/platform/fml/client/ClientQuestViewBridge.java"));
        assertTrue(bridgeSrc.contains("EditorImportClientWiring.requestImport(quests, lines);"));
    }
}
