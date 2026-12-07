package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.platform.fml.CommandBlockProgressCommand.Status.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.network.questsync.QuestDatabaseQuestSyncSource;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncApplier;
import com.github.postyizhan.betterquesting.network.questsync.QuestSyncRequest;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.CommandException;
import net.minecraft.ICommandSender;
import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntityCommandBlock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CommandBlockProgressCommandTest {
    private static final UUID ALICE = new UUID(1, 1);
    private static final UUID BOB = new UUID(1, 2);
    private static final UUID QUEST = new UUID(2, 1);
    private static final UUID NEXT = new UUID(2, 2);
    private static final String PLAYER_FILE = QuestProgressPersistence.pathFor(ALICE);
    private static final long NOW = 321L;

    @TempDir Path world;
    private final QuestDatabase quests = definitions();
    private final QuestInstance quest = (QuestInstance) quests.get(QUEST);
    private final QuestInstance next = (QuestInstance) quests.get(NEXT);
    private final List<QuestEventBridge.Changes> changes = new ArrayList<>();
    private TrackingStorage storage;
    private QuestProgressLifecycle progress;
    private QuestEventBridge events;

    @BeforeEach
    void start() throws IOException {
        storage = new TrackingStorage(new DirectoryWorldStorage(world));
        progress = new QuestProgressLifecycle(storage, quests);
        progress.onServerStarted();
        events = new QuestEventBridge(quests, null, progress, update -> {
            assertTrue(storage.writes > changes.size(), "sync must follow the player commit");
            changes.add(update);
        }, () -> NOW);
    }

    @Test
    void twoAddsCommitOnceEachAndUnlockTheDependentForTheTarget() throws IOException {
        assertFalse(quests.isUnlockedFor(next, ALICE));
        assertEquals(APPLIED, progress("add", "50").status());
        assertEquals(50, storedQuest().getCommandProgress(ALICE));
        assertFalse(quests.isUnlockedFor(next, ALICE));
        assertEquals(APPLIED, progress("add", "50").status());

        assertTrue(quests.isUnlockedFor(next, ALICE));
        assertFalse(quests.isUnlockedFor(next, BOB));
        assertTrue(storedQuest().isComplete(ALICE));
        assertEquals(NOW, storedQuest().getCompletionInfo(ALICE).getLong("timestamp"));
        assertEquals(2, changes.size());
        assertEquals(Map.of(ALICE, Set.of(QUEST)), changes.get(1).players());
        assertTrue(progress.dirtyPlayersSnapshot().isEmpty());
        progress.onWorldSave();
        assertEquals(2, storage.writes);
    }

    @Test
    void repeatedSetWritesOnceAndZeroClearsTheViewerSnapshot() throws IOException {
        assertEquals(APPLIED, progress("set", "25").status());
        assertEquals(UNCHANGED, progress("set", "25").status());
        assertEquals(25, quest.getCommandProgress(ALICE));
        assertEquals(25, storedQuest().getCommandProgress(ALICE));
        assertEquals(1, storage.writes);
        assertEquals(1, changes.size());

        var client = definitions();
        var synced = (QuestInstance) client.get(QUEST);
        syncTo(client, ALICE);
        assertEquals(25, synced.getCommandProgress(ALICE));
        syncTo(client, BOB);
        assertEquals(0, synced.getCommandProgress(BOB));

        assertEquals(APPLIED, progress("set", "0").status());
        syncTo(client, ALICE);
        assertEquals(0, synced.getCommandProgress(ALICE));
        assertEquals(0, storedQuest().getCommandProgress(ALICE));
        assertEquals(2, storage.writes);
    }

    @Test
    void senderNameAndNativePermissionLevelCannotImpersonateAPlacedCommandBlock() {
        var impostor = (ICommandSender) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[] {ICommandSender.class}, (instance, method, arguments) -> switch (method.getName()) {
                case "getCommandSenderName" -> "@";
                case "canCommandSenderUseCommand" -> true;
                default -> throw new AssertionError(method.getName());
            });
        var command = new CommandBlockProgressCommand();
        for (ICommandSender sender : List.of(impostor, new TileEntityCommandBlock())) {
            assertFalse(command.canCommandSenderUseCommand(sender));
            var error = assertThrows(CommandException.class,
                () -> command.processCommand(sender, new String[] {"complete", "Alice", QUEST.toString()}));
            assertTrue(error.getMessage().startsWith("NO_PERMISSION"));
        }
        assertEquals(0, storage.writes);
    }

    @Test
    void unknownQuestAndOfflinePlayerAreRejectedWithoutMutation() {
        assertEquals(QUEST_NOT_FOUND, run("complete", "Alice", new UUID(9, 9).toString()).status());
        assertEquals(PLAYER_OFFLINE, run("complete", "Offline", QUEST.toString()).status());
        assertFalse(quest.isComplete(ALICE));
        assertEquals(0, storage.writes);
        assertTrue(changes.isEmpty());
    }

    @Test
    void syntaxAndMalformedUuidAreRejectedBeforeResolvingPlayer() {
        assertEquals(WRONG_USAGE, parseOnly("progress", "set", "Alice", QUEST.toString()));
        assertEquals(WRONG_USAGE, parseOnly("progress", "replace", "Alice", QUEST.toString(), "1"));
        assertEquals(WRONG_USAGE, parseOnly("complete", "@a", QUEST.toString()));
        assertEquals(INVALID_QUEST_ID, parseOnly("complete", "Alice", "0-0-0-0-1"));
        assertEquals(0, storage.writes);
    }

    @Test
    void invalidValueAndOutOfRangeSumLeaveThePreviousProgressUntouched() throws IOException {
        for (String value : List.of("-1", "101", "2147483648", "3.5")) {
            assertEquals(INVALID_VALUE, parseOnly("progress", "set", "Alice", QUEST.toString(), value));
        }
        assertEquals(APPLIED, progress("set", "80").status());
        assertEquals(INVALID_VALUE, progress("add", "21").status());
        assertEquals(80, quest.getCommandProgress(ALICE));
        assertEquals(80, storedQuest().getCommandProgress(ALICE));
        assertEquals(1, storage.writes);
        assertEquals(1, changes.size());
    }

    @Test
    void repeatCompleteOrSetCannotReplaceAnExistingClaim() throws IOException {
        assertEquals(APPLIED, run("complete", "Alice", QUEST.toString()).status());
        quest.setClaimed(ALICE, 500L);
        progress.onWorldSave();
        assertEquals(UNCHANGED, run("complete", "Alice", QUEST.toString()).status());
        assertEquals(UNCHANGED, progress("set", "10").status());
        var claimed = storedQuest().getCompletionInfo(ALICE);
        assertTrue(claimed.getBoolean("claimed"));
        assertEquals(500L, claimed.getLong("timestamp"));
        assertEquals(2, storage.writes);
        assertEquals(1, changes.size());
    }

    @Test
    void failedCompletionRestoresPartialProgressAndExistingOptionalTaskState() throws IOException {
        var optional = new TaskOptionalRetrieval();
        quest.getTasks().add(1, optional);
        assertTrue(optional.skip(ALICE));
        assertEquals(APPLIED, progress("set", "80").status());
        storage.failWrite = true;

        assertEquals(SAVE_FAILED, progress("add", "20").status());
        assertTrue(optional.isSkipped(ALICE));
        assertFalse(optional.isComplete(ALICE));
        assertFalse(quests.isUnlockedFor(next, ALICE));
        assertEquals(80, quest.getCommandProgress(ALICE));
        assertTrue(progress.dirtyPlayersSnapshot().isEmpty());
        assertEquals(1, storage.writes);
        assertEquals(1, changes.size());

        storage.failWrite = false;
        assertEquals(APPLIED, progress("add", "20").status());
        assertTrue(optional.isComplete(ALICE));
        assertTrue(quests.isUnlockedFor(next, ALICE));
        assertEquals(2, storage.writes);
    }

    @Test
    void globalCompletionPublishesToTheExistingGlobalSyncPath() {
        quest.setProperty(NativeProps.GLOBAL, true);
        assertEquals(APPLIED, run("complete", "Alice", QUEST.toString()).status());
        assertEquals(Set.of(QUEST), changes.get(0).globalQuests());
        assertTrue(quests.isUnlockedFor(next, BOB));
        assertEquals(1, storage.writes);
    }

    @Test
    void canonicalPlayerFileRejectsForeignCommandProgressAndUsesTheOwnersBackup() throws IOException {
        assertEquals(APPLIED, progress("set", "50").status());
        var persistence = new QuestProgressPersistence(quests, storage.directory());
        var root = persistence.snapshotPlayer(ALICE);
        var record = NbtCompat.getCompoundAt(root.getTagList("questProgress"), 0);
        assertNotNull(record);
        var foreign = new NBTTagCompound();
        foreign.setInteger(BOB.toString(), 50);
        record.setTag(QuestInstance.COMMAND_PROGRESS_TAG, foreign);
        new JsonDocumentStore(storage.directory()).save(PLAYER_FILE, root, true);
        var reloaded = definitions();
        assertEquals(QuestProgressPersistence.LoadStatus.LOADED,
            new QuestProgressPersistence(reloaded, storage.directory()).load().status());
        assertEquals(50, ((QuestInstance) reloaded.get(QUEST)).getCommandProgress(ALICE));
        assertEquals(0, ((QuestInstance) reloaded.get(QUEST)).getCommandProgress(BOB));
    }

    @Test
    void normalQuestCompletionClearsPartialCommandProgress() throws IOException {
        assertEquals(APPLIED, progress("set", "40").status());
        quest.getTasks().getValue(0).setComplete(ALICE);
        var gameplay = new QuestEventBridge(quests, null, progress, changes::add, () -> NOW);
        gameplay.onTaskChanged(ALICE, QUEST);
        progress.onWorldSave();
        assertTrue(storedQuest().isComplete(ALICE));
        assertEquals(0, storedQuest().getCommandProgress(ALICE));
    }

    private static QuestDatabase definitions() {
        var result = new QuestDatabase();
        result.createNew(QUEST).getTasks().add(0, new TaskCheckbox());
        result.createNew(NEXT).getRequirements().add(QUEST);
        return result;
    }

    private CommandBlockProgressCommand.Result progress(String action, String value) {
        return run("progress", action, "Alice", QUEST.toString(), value);
    }

    private CommandBlockProgressCommand.Result run(String... args) {
        return CommandBlockProgressCommand.execute(args, quests, progress, events,
            name -> "Alice".equals(name) ? ALICE : null, () -> NOW);
    }

    private CommandBlockProgressCommand.Status parseOnly(String... args) {
        return CommandBlockProgressCommand.execute(args, quests, progress, events, name -> {
            throw new AssertionError("Invalid arguments reached player lookup");
        }, () -> NOW).status();
    }

    private QuestInstance storedQuest() throws IOException {
        var reloaded = definitions();
        if (quest.getTasks().getValue(1) instanceof TaskOptionalRetrieval) {
            reloaded.get(QUEST).getTasks().add(1, new TaskOptionalRetrieval());
        }
        assertEquals(QuestProgressPersistence.LoadStatus.LOADED,
            new QuestProgressPersistence(reloaded, storage.directory()).load().status());
        return (QuestInstance) reloaded.get(QUEST);
    }

    private void syncTo(QuestDatabase client, UUID viewer) {
        var source = new QuestDatabaseQuestSyncSource(quests, ignored -> viewer);
        var payload = source.capture(new QuestSyncRequest(false, true, List.of(QUEST)), viewer);
        assertNotNull(payload);
        assertEquals(1, QuestSyncApplier.apply(payload, client, false));
    }

    private static final class TrackingStorage implements WorldStorage {
        private final DirectoryWorldStorage directory;
        private int writes;
        private boolean failWrite;

        TrackingStorage(DirectoryWorldStorage directory) { this.directory = directory; }
        DirectoryWorldStorage directory() { return directory; }
        @Override public boolean isAvailable() { return directory.isAvailable(); }
        @Override public Optional<Path> getDataDirectory() { return directory.getDataDirectory(); }
        @Override public Optional<String> getDisabledReason() { return directory.getDisabledReason(); }
        @Override public boolean exists(String path) throws IOException { return directory.exists(path); }
        @Override public <T> Optional<T> read(String path, InputReader<T> reader) throws IOException {
            return directory.read(path, reader);
        }
        @Override public List<String> readLines(String path) throws IOException { return directory.readLines(path); }
        @Override public List<String> list(String path, String suffix) throws IOException { return directory.list(path, suffix); }
        @Override public boolean delete(String path) throws IOException { return directory.delete(path); }
        @Override public void appendLine(String path, String line) throws IOException { directory.appendLine(path, line); }
        @Override public void writeAtomically(String path, OutputWriter writer) throws IOException {
            writeAtomically(path, writer, ReadbackValidator.NONE);
        }
        @Override public void writeAtomically(String path, OutputWriter writer, ReadbackValidator validator) throws IOException {
            assertEquals(PLAYER_FILE, path);
            if (failWrite) throw new IOException("blocked player write");
            directory.writeAtomically(path, writer, validator);
            writes++;
        }
        @Override public Optional<Path> backup(String path) throws IOException { return directory.backup(path); }
        @Override public void flush() throws IOException { directory.flush(); }
    }
}
