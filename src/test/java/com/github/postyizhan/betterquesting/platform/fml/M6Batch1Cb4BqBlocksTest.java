package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

class M6Batch1Cb4BqBlocksTest {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID QUEST_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

    @TempDir
    Path tempDir;

    @Test
    void nonAdminPlayerIsDeniedForAdminActionsWithZeroStateChange() throws IOException {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.HARDCORE, false);

        QuestInstance quest = (QuestInstance) quests.createNew(QUEST_ID);
        quest.setProperty(NativeProps.NAME, "Saved Quest");
        Path defaultFile = QuestDefaultsIo.save(tempDir, null, quests, lines, settings);
        assertTrue(Files.isRegularFile(defaultFile));
        long savedSize = Files.size(defaultFile);

        // Mutate live state so a successful DEFAULT_LOAD would overwrite it.
        quest.setProperty(NativeProps.NAME, "Live Quest");

        Cb4BqActions.Result loadDenied = Cb4BqActions.execute(
            Cb4BqActions.Action.DEFAULT_LOAD, false, true, true, PLAYER_A, "Steve", false,
            quests, lines, settings, tempDir);
        assertFalse(loadDenied.executed());
        assertTrue(loadDenied.error());
        assertEquals("commands.generic.permission", loadDenied.messageKey());
        assertEquals("Live Quest", quests.get(QUEST_ID).getProperty(NativeProps.NAME));

        Cb4BqActions.Result saveDenied = Cb4BqActions.execute(
            Cb4BqActions.Action.DEFAULT_SAVE, false, true, true, PLAYER_A, "Steve", false,
            quests, lines, settings, tempDir);
        assertFalse(saveDenied.executed());
        assertTrue(saveDenied.error());
        assertEquals("commands.generic.permission", saveDenied.messageKey());
        assertEquals(savedSize, Files.size(defaultFile));

        Cb4BqActions.Result hardcoreDenied = Cb4BqActions.execute(
            Cb4BqActions.Action.HARDCORE_TOGGLE, false, true, true, PLAYER_A, "Steve", false,
            quests, lines, settings, tempDir);
        assertFalse(hardcoreDenied.executed());
        assertTrue(hardcoreDenied.error());
        assertEquals("commands.generic.permission", hardcoreDenied.messageKey());
        assertFalse(settings.getProperty(NativeProps.HARDCORE));
    }

    @Test
    void isAdminAuthorizedReturnsFalseOnNullEvenWhenUnrestricted() {
        boolean previous = BQ_Settings.unrestrictAdminCommands;
        try {
            BQ_Settings.unrestrictAdminCommands = true;
            assertFalse(Cb4BqActions.isAdminAuthorized(null, null));
        } finally {
            BQ_Settings.unrestrictAdminCommands = previous;
        }
    }

    @Test
    void executeRefusesCleanlyWhenWritableIsFalseWithZeroStateMutation() throws IOException {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.HARDCORE, false);

        QuestInstance quest = (QuestInstance) quests.createNew(QUEST_ID);
        quest.setProperty(NativeProps.NAME, "Saved Quest");
        quest.setComplete(PLAYER_A, 100L);
        QuestDefaultsIo.save(tempDir, null, quests, lines, settings);
        long savedSize = Files.size(tempDir.resolve(QuestDefaultsIo.DEFAULT_FILE));

        quest.setProperty(NativeProps.NAME, "Live Quest");

        for (Cb4BqActions.Action action : Cb4BqActions.Action.values()) {
            Cb4BqActions.Result res = Cb4BqActions.execute(
                action, true, true, false, PLAYER_A, "Admin", false,
                quests, lines, settings, tempDir);
            assertFalse(res.executed(), "Expected non-writable refusal for " + action);
            assertTrue(res.error(), "Expected error flag for " + action);
            assertEquals("betterquesting.cmd.error", res.messageKey());
        }
        assertEquals("Live Quest", quests.get(QUEST_ID).getProperty(NativeProps.NAME));
        assertFalse(settings.getProperty(NativeProps.HARDCORE));
        assertTrue(quest.isComplete(PLAYER_A));
        assertEquals(savedSize, Files.size(tempDir.resolve(QuestDefaultsIo.DEFAULT_FILE)));
    }

    @Test
    void authorizedDefaultSaveAndLoadRoundTripPreservesPlayerProgress() {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();

        QuestInstance quest = (QuestInstance) quests.createNew(QUEST_ID);
        quest.setProperty(NativeProps.NAME, "Original Title");
        quest.setComplete(PLAYER_A, 1234L);

        Cb4BqActions.Result saveResult = Cb4BqActions.execute(
            Cb4BqActions.Action.DEFAULT_SAVE, true, true, true, null, null, false,
            quests, lines, settings, tempDir);
        assertTrue(saveResult.executed());
        assertEquals("betterquesting.cmd.default.save", saveResult.messageKey());
        assertTrue(Files.isRegularFile(tempDir.resolve(QuestDefaultsIo.DEFAULT_FILE)));

        // Change definition while keeping progress.
        quest.setProperty(NativeProps.NAME, "Changed Title");

        Cb4BqActions.Result loadResult = Cb4BqActions.execute(
            Cb4BqActions.Action.DEFAULT_LOAD, true, true, true, null, null, false,
            quests, lines, settings, tempDir);
        assertTrue(loadResult.executed());
        assertEquals("betterquesting.cmd.default.load", loadResult.messageKey());
        assertEquals("Original Title", quests.get(QUEST_ID).getProperty(NativeProps.NAME));
        assertTrue(quests.get(QUEST_ID).isComplete(PLAYER_A));
    }

    @Test
    void defaultLoadReportsMissingFileWithoutMutatingState() {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        quests.createNew(QUEST_ID).setProperty(NativeProps.NAME, "Keep Me");

        Cb4BqActions.Result result = Cb4BqActions.execute(
            Cb4BqActions.Action.DEFAULT_LOAD, true, true, true, null, null, false,
            quests, lines, settings, tempDir);
        assertFalse(result.executed());
        assertEquals("betterquesting.cmd.default.none", result.messageKey());
        assertEquals("Keep Me", quests.get(QUEST_ID).getProperty(NativeProps.NAME));
    }

    @Test
    void hardcoreToggleFlipsPropertyOnAndOff() {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.HARDCORE, false);

        Cb4BqActions.Result enable = Cb4BqActions.execute(
            Cb4BqActions.Action.HARDCORE_TOGGLE, true, true, true, null, null, false,
            quests, lines, settings, tempDir);
        assertTrue(enable.executed());
        assertTrue(settings.getProperty(NativeProps.HARDCORE));
        assertEquals("betterquesting.cmd.hardcore", enable.messageKey());
        assertEquals("options.on", enable.arg());
        assertTrue(enable.argIsTranslationKey());

        Cb4BqActions.Result disable = Cb4BqActions.execute(
            Cb4BqActions.Action.HARDCORE_TOGGLE, true, true, true, null, null, false,
            quests, lines, settings, tempDir);
        assertTrue(disable.executed());
        assertFalse(settings.getProperty(NativeProps.HARDCORE));
        assertEquals("options.off", disable.arg());
        assertTrue(disable.argIsTranslationKey());
    }

    @Test
    void resetSelfResetsOnlyTargetPlayerAndLeavesOthersIntact() {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();

        QuestInstance quest = (QuestInstance) quests.createNew(QUEST_ID);
        quest.setComplete(PLAYER_A, 100L);
        quest.setComplete(PLAYER_B, 200L);

        Cb4BqActions.Result result = Cb4BqActions.execute(
            Cb4BqActions.Action.RESET_SELF, false, true, true, PLAYER_A, "Alice", false,
            quests, lines, settings, tempDir);
        assertTrue(result.executed());
        assertEquals("betterquesting.cmd.reset.player_all", result.messageKey());
        assertEquals("Alice", result.arg());
        assertFalse(result.argIsTranslationKey());
        assertEquals(Set.of(QUEST_ID), result.touchedQuests());
        assertFalse(quest.isComplete(PLAYER_A));
        assertTrue(quest.isComplete(PLAYER_B));
    }

    @Test
    void resetSelfWithNullActorIdDoesNothingAndNeverWipesAllPlayers() {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();

        QuestInstance quest = (QuestInstance) quests.createNew(QUEST_ID);
        quest.setComplete(PLAYER_A, 100L);

        Cb4BqActions.Result result = Cb4BqActions.execute(
            Cb4BqActions.Action.RESET_SELF, true, true, true, null, null, true,
            quests, lines, settings, tempDir);
        assertFalse(result.executed());
        assertTrue(quest.isComplete(PLAYER_A));
    }

    @Test
    void redstoneTriggerFailsClosedWhenCommandBlocksDisabled() {
        QuestDatabase quests = new QuestDatabase();
        QuestLineDatabase lines = new QuestLineDatabase();
        QuestSettings settings = new QuestSettings();
        settings.setProperty(NativeProps.HARDCORE, false);

        QuestInstance quest = (QuestInstance) quests.createNew(QUEST_ID);
        quest.setComplete(PLAYER_A, 100L);

        for (Cb4BqActions.Action action : Cb4BqActions.Action.values()) {
            Cb4BqActions.Result res = Cb4BqActions.execute(
                action, false, false, true, PLAYER_A, "Alice", true,
                quests, lines, settings, tempDir);
            assertFalse(res.executed(), "Expected fail-closed for " + action);
        }
        assertFalse(settings.getProperty(NativeProps.HARDCORE));
        assertTrue(quest.isComplete(PLAYER_A));
        assertFalse(Files.exists(tempDir.resolve(QuestDefaultsIo.DEFAULT_FILE)));
    }

    @Test
    void redstoneRisingEdgeTransitionsMatchExpectedTable() {
        assertEquals(0, BlockCb4BqBase.nextRedstoneMetadata(0, false));
        assertFalse(BlockCb4BqBase.isRisingEdge(0, false));

        assertEquals(1, BlockCb4BqBase.nextRedstoneMetadata(0, true));
        assertTrue(BlockCb4BqBase.isRisingEdge(0, true));

        assertEquals(1, BlockCb4BqBase.nextRedstoneMetadata(1, true));
        assertFalse(BlockCb4BqBase.isRisingEdge(1, true));

        assertEquals(0, BlockCb4BqBase.nextRedstoneMetadata(1, false));
        assertFalse(BlockCb4BqBase.isRisingEdge(1, false));

        // Preserves unrelated upper metadata bits.
        assertEquals(5, BlockCb4BqBase.nextRedstoneMetadata(4, true));
        assertTrue(BlockCb4BqBase.isRisingEdge(4, true));
        assertEquals(4, BlockCb4BqBase.nextRedstoneMetadata(5, false));
        assertFalse(BlockCb4BqBase.isRisingEdge(5, false));
    }

    @Test
    void allFourBlocksExtendBlockDirectlyWireExpectedActionsAndMatchCommandBlockProtection() throws IOException {
        String baseSuper = readSuperName(BlockCb4BqBase.class);
        assertEquals("net/minecraft/Block", baseSuper);
        assertNotEquals("net/minecraft/BlockCommandBlock", baseSuper);

        assertBlockAction(BlockDLB.class, Cb4BqActions.Action.DEFAULT_LOAD);
        assertBlockAction(BlockDSB.class, Cb4BqActions.Action.DEFAULT_SAVE);
        assertBlockAction(BlockHSB.class, Cb4BqActions.Action.HARDCORE_TOGGLE);
        assertBlockAction(BlockREB.class, Cb4BqActions.Action.RESET_SELF);

        AtomicBoolean calledUnbreakable = new AtomicBoolean();
        AtomicBoolean calledResistance = new AtomicBoolean();
        AtomicBoolean hasDropOverride = new AtomicBoolean();
        AtomicBoolean hasOnBlockAdded = new AtomicBoolean();
        inspectClass(BlockCb4BqBase.class, new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                if ("dropBlockAsEntityItem".equals(name) && "(Lnet/minecraft/BlockBreakInfo;)I".equals(desc)) {
                    hasDropOverride.set(true);
                }
                if ("onBlockAdded".equals(name) && "(Lnet/minecraft/World;III)V".equals(desc)) {
                    hasOnBlockAdded.set(true);
                }
                if (!"<init>".equals(name)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String methodName,
                                                String methodDesc, boolean isInterface) {
                        if ("setBlockUnbreakable".equals(methodName)) {
                            calledUnbreakable.set(true);
                        }
                        if ("setResistance".equals(methodName)) {
                            calledResistance.set(true);
                        }
                    }
                };
            }
        });
        assertTrue(calledUnbreakable.get(), "BlockCb4BqBase must call setBlockUnbreakable()");
        assertTrue(calledResistance.get(), "BlockCb4BqBase must call setResistance(...)");
        assertTrue(hasDropOverride.get(), "BlockCb4BqBase must override dropBlockAsEntityItem(BlockBreakInfo)");
        assertTrue(hasOnBlockAdded.get(), "BlockCb4BqBase must override onBlockAdded(World, int, int, int)");
    }

    @Test
    void registryDoesNotRegisterSurvivalCraftingRecipesForCb4BqBlocks() throws IOException {
        Set<String> forbiddenFields = Set.of("dlbBlock", "dsbBlock", "hsbBlock", "rebBlock");
        List<String> offending = new ArrayList<>();
        inspectClass(BetterQuestingRegistry.class, new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                if (!name.startsWith("lambda$registerTileEntities")) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDesc) {
                        if (forbiddenFields.contains(fieldName)) {
                            offending.add(name + " -> " + fieldName);
                        }
                    }
                };
            }
        });
        assertTrue(offending.isEmpty(),
            () -> "CB4BQ blocks must remain creative/admin-only with no crafting recipes: " + offending);
    }

    private static void assertBlockAction(Class<?> blockClass, Cb4BqActions.Action expected) throws IOException {
        String expectedSuper = BlockCb4BqBase.class.getName().replace('.', '/');
        assertEquals(expectedSuper, readSuperName(blockClass));
        assertEquals(expected.name(), readConstructorAction(blockClass));
    }

    private static String readSuperName(Class<?> clazz) throws IOException {
        String resource = clazz.getName().replace('.', '/') + ".class";
        try (InputStream in = clazz.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Missing class resource: " + resource);
            }
            return new ClassReader(in).getSuperName();
        }
    }

    private static String readConstructorAction(Class<?> clazz) throws IOException {
        String actionOwner = Cb4BqActions.Action.class.getName().replace('.', '/');
        AtomicReference<String> found = new AtomicReference<>();
        inspectClass(clazz, new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                if (!"<init>".equals(name)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDesc) {
                        if (opcode == Opcodes.GETSTATIC && actionOwner.equals(owner)) {
                            found.set(fieldName);
                        }
                    }
                };
            }
        });
        return found.get();
    }

    private static void inspectClass(Class<?> clazz, ClassVisitor visitor) throws IOException {
        String resource = clazz.getName().replace('.', '/') + ".class";
        try (InputStream in = clazz.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Missing class resource: " + resource);
            }
            new ClassReader(in).accept(visitor, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
    }
}
