package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.operation.MutationCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationResult;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Entry;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.storage.QuestDatabasePersistence;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestEditServerWiringTest {
    private static final String CHANNEL = "betterquesting:quest_edit";
    private static final UUID TOKEN = new UUID(1, 1);
    private static final UUID PLAYER = new UUID(2, 2);
    private static final UUID A = new UUID(3, 3);
    private static final UUID B = new UUID(4, 4);
    private static final UUID LINE = new UUID(5, 5);

    @TempDir
    private Path directory;

    private final OperationDeduplicator dedup = new OperationDeduplicator(MutationProtocol.DEDUPLICATION_LIMITS);
    private final OperationDeduplicator.Session session = dedup.openSession("session", new PlayerIdentity(PLAYER, "alice"));
    private final RejectionThrottle throttle = new RejectionThrottle(100, 1, 2, 16);
    private final QuestEditServerWiring wiring = new QuestEditServerWiring(() -> 1L, throttle);
    private final List<String> replies = new ArrayList<>();
    private PacketSupplier previous;

    @BeforeEach
    void saveRegistration() {
        previous = PacketReader.serverReaders.remove(CHANNEL);
    }

    @AfterEach
    void restoreRegistration() {
        if (previous == null) PacketReader.serverReaders.remove(CHANNEL);
        else PacketReader.serverReaders.put(CHANNEL, previous);
        dedup.close();
    }

    @Test
    void productionRegistersTheExactServerChannel() {
        QuestEditServerWiring.registerReader();
        assertNotNull(PacketReader.serverReaders.get(CHANNEL));
        assertFalse(PacketReader.clientReaders.containsKey(CHANNEL));
        assertEquals(CHANNEL, packet(TOKEN, "create", 0, create(A)).getChannel().toString());
    }

    @Test
    void ordinaryPlayerGetsAnExplicitRefusalEveryTimeWithThrottledLogging() throws IOException {
        World world = world();
        boolean permitted = QuestEditServerWiring.isEditor(false, "alice", "host", world.database(), PLAYER);
        register(world.database(), permitted, TOKEN);
        var frame = packet(TOKEN, "ordinary", 0, create(A));

        deliver(frame);
        deliver(frame);
        deliver(frame);

        assertEquals(3, replies.size());
        assertTrue(replies.stream().allMatch(reply -> reply.contains("Only server operators")));
        assertEquals(2, throttle.pendingSuppressed("alice"));
        assertEquals(0, dedup.cachedOperationCount());
        assertTrue(world.quests().isEmpty());
        assertFalse(world.storage().exists(QuestDatabasePersistence.PATH));
    }

    @Test
    void configuredAdministratorCanCommitAndSessionDuplicateWritesNothing() throws IOException {
        Files.writeString(directory.resolve(QuestDatabaseLifecycle.EDITORS_PATH), "# Quest admins\n" + PLAYER);
        World world = world();
        var database = world.database();
        assertTrue(QuestEditServerWiring.isEditor(false, "alice", null, database, PLAYER));
        assertFalse(QuestEditServerWiring.isEditor(false, "bob", null, database, B));
        assertTrue(QuestEditServerWiring.isEditor(true, "bob", null, database, B));
        assertTrue(QuestEditServerWiring.isEditor(false, "ALICE", "alice", database, B));
        register(database, true, TOKEN);
        var frame = packet(TOKEN, "create", 0, create(A));

        deliver(frame);
        assertTrue(replies.get(0).contains("revision 1"));
        assertTrue(replies.get(0).contains(A.toString()));
        byte[] original = Files.readAllBytes(directory.resolve(QuestDatabasePersistence.PATH));
        Files.setLastModifiedTime(directory.resolve(QuestDatabasePersistence.PATH),
            FileTime.fromMillis(123_456));
        deliver(frame);

        assertEquals(replies.get(0), replies.get(1));
        assertEquals(123_456, Files.getLastModifiedTime(directory.resolve(QuestDatabasePersistence.PATH)).toMillis());
        assertArrayEquals(original, Files.readAllBytes(directory.resolve(QuestDatabasePersistence.PATH)));
        assertEquals(1, dedup.cachedOperationCount());
        assertEquals(1, database.editRevision());
        assertNotNull(world.quests().get(A));
    }

    @Test
    void registeredEditPersistsPropertiesFromAFullConfiguration() throws IOException {
        World world = world();
        var quest = world.quests().createNew(A);
        var task = new TaskCheckbox();
        quest.getTasks().add(0, task);
        var config = quest.writeToNBT(new NBTTagCompound());
        config.getCompoundTag("properties").getCompoundTag("betterquesting").setString("name", "Changed on server");
        register(world.database(), true, TOKEN);

        deliver(packet(TOKEN, "edit", 0, new QuestEditPayload(Action.EDIT,
            List.of(new Entry(A, config)), null, false)));

        assertTrue(replies.get(0).contains("revision 1"));
        assertEquals(task, world.quests().get(A).getTasks().getValue(0));
        assertEquals("Changed on server", world().quests().get(A).getProperty(NativeProps.NAME));
    }

    @Test
    void sortPersistsAndReloadedRevisionRefusesStaleEdits() throws IOException {
        World first = world();
        first.quests().createNew(A);
        first.quests().createNew(B);
        var line = first.lines().createNew(LINE);
        line.createNew(A);
        line.createNew(B);
        register(first.database(), true, TOKEN);
        deliver(packet(TOKEN, "sort", 0, new QuestEditPayload(Action.SORT, null, List.of(B, A), false, LINE)));
        assertTrue(replies.get(0).contains("revision 1"));

        World restarted = world();
        assertEquals(List.of(B, A), restarted.lines().get(LINE).orderedEntries().map(Map.Entry::getKey).toList());
        register(restarted.database(), true, TOKEN);
        deliver(packet(TOKEN, "stale", 0, delete(B)));
        assertTrue(replies.get(1).contains("current revision is 1"));
        assertNotNull(restarted.quests().get(B));
        deliver(packet(TOKEN, "stale", 1, delete(B)));
        assertTrue(replies.get(2).contains("revision 2"));
        assertNull(restarted.quests().get(B));
    }

    @Test
    void realWriteFailureLeavesOriginalFileAndLiveStateAndRetryCanCommit() throws IOException {
        World world = world();
        QuestInstance originalQuest = (QuestInstance) world.quests().createNew(A);
        originalQuest.setComplete(PLAYER, 55);
        var line = world.lines().createNew(LINE);
        line.createNew(A);
        world.database().onWorldSave();
        Path file = directory.resolve(QuestDatabasePersistence.PATH);
        byte[] originalContents = Files.readAllBytes(file);
        Path blockedTemp = Files.createDirectory(directory.resolve(QuestDatabasePersistence.PATH + ".tmp"));
        Path obstruction = Files.writeString(blockedTemp.resolve("obstruction"), "keep directory nonempty");
        register(world.database(), true, TOKEN);
        var frame = packet(TOKEN, "retry-delete", 0, delete(A));

        deliver(frame);

        assertTrue(replies.get(0).contains("could not be saved"));
        assertArrayEquals(originalContents, Files.readAllBytes(file));
        assertEquals(originalQuest, world.quests().get(A));
        assertEquals(line, world.lines().get(LINE));
        assertEquals(55L, originalQuest.getCompletionInfo(PLAYER).getLong("timestamp"));
        assertFalse(world.quests().isQuestRetired(A));
        assertEquals(0, world.database().editRevision());
        assertEquals(0, dedup.cachedOperationCount());

        Files.delete(obstruction);
        Files.delete(blockedTemp);
        deliver(frame);
        assertTrue(replies.get(1).contains("revision 1"));
        assertNull(world.quests().get(A));
        assertTrue(world.quests().isQuestRetired(A));
        assertFalse(world().lines().get(LINE).containsKey(A));
    }

    @Test
    void restartAfterDeleteLoadsOtherProgressEvenBeforePlayerFilesAreRewritten() throws IOException {
        World world = world();
        world.quests().createNew(A).setComplete(PLAYER, 20);
        world.quests().createNew(B).setComplete(PLAYER, 40);
        var progress = new QuestProgressPersistence(world.quests(), world.storage());
        progress.savePlayer(PLAYER);
        byte[] originalProgress = Files.readAllBytes(directory.resolve(QuestProgressPersistence.pathFor(PLAYER)));
        register(world.database(), true, TOKEN);
        deliver(packet(TOKEN, "delete", 0, delete(A)));

        World restarted = world();
        assertTrue(restarted.quests().isQuestRetired(A));
        assertNull(restarted.quests().get(A));
        var report = new QuestProgressPersistence(restarted.quests(), restarted.storage()).load();
        assertEquals(QuestProgressPersistence.LoadStatus.LOADED, report.status());
        assertTrue(restarted.quests().get(B).isComplete(PLAYER));
        assertArrayEquals(originalProgress, Files.readAllBytes(directory.resolve(QuestProgressPersistence.pathFor(PLAYER))));

        register(restarted.database(), true, TOKEN);
        deliver(packet(TOKEN, "recreate", 1, create(A)));
        assertTrue(replies.get(1).contains("already used quest ID"));
        assertNull(restarted.quests().get(A));
    }

    @Test
    void deletingAMigratedQuestKeepsTheLegacyManifestVerifiable() throws IOException {
        World world = world();
        world.quests().createNew(A).setComplete(PLAYER, 20);
        world.quests().createNew(B).setComplete(PLAYER, 40);
        var legacy = new NBTTagCompound();
        legacy.setTag("questProgress", world.quests().writeProgressToNBT(new NBTTagList(), null));
        new JsonDocumentStore(world.storage()).save(QuestProgressPersistence.LEGACY_PATH, legacy, true);
        var progress = new QuestProgressPersistence(world.quests(), world.storage());
        assertEquals(QuestProgressPersistence.LoadStatus.LOADED, progress.load().status());
        register(world.database(), true, TOKEN);
        deliver(packet(TOKEN, "delete-migrated", 0, delete(A)));
        progress.savePlayer(PLAYER);

        World restarted = world();
        var report = new QuestProgressPersistence(restarted.quests(), restarted.storage()).load();
        assertEquals(QuestProgressPersistence.LoadStatus.LOADED, report.status());
        assertTrue(restarted.quests().get(B).isComplete(PLAYER));
        assertEquals(40L, ((QuestInstance) restarted.quests().get(B)).getCompletionInfo(PLAYER).getLong("timestamp"));
        assertTrue(restarted.quests().isQuestRetired(A));
    }

    @Test
    void wrongDirectionOversizeBadPayloadAndWrongConnectionCannotReachTheDatabase() throws IOException {
        World world = world();
        register(world.database(), true, TOKEN);
        deliver(new byte[0]);
        deliver(new byte[PacketLimits.MAX_ENVELOPE_BYTES + 1]);
        deliver(MutationCodec.encodeResult(MutationResult.executed(TOKEN, "wrong-direction", new byte[0])));
        assertTrue(replies.isEmpty());

        deliver(MutationCodec.encodeRequest(new MutationRequest(TOKEN, "bad-nbt", QuestEditRequest.OPERATION_TYPE,
            new byte[] {1})));
        deliver(packet(B, "wrong-token", 0, create(A)));
        register(world.database(), true, null);
        deliver(packet(TOKEN, "no-login", 0, create(A)));
        assertTrue(replies.get(0).contains("Malformed quest edit"));
        assertTrue(replies.get(1).contains("current logged-in connection"));
        assertTrue(replies.get(2).contains("current logged-in connection"));
        assertTrue(world.quests().isEmpty());
        assertEquals(0, dedup.cachedOperationCount());
    }

    private World world() throws IOException {
        var storage = new DirectoryWorldStorage(directory);
        var quests = new QuestDatabase();
        var lines = new QuestLineDatabase();
        var database = new QuestDatabaseLifecycle(storage, quests, lines, "test");
        database.onServerStarted();
        return new World(storage, quests, lines, database);
    }

    private void register(QuestDatabaseLifecycle database, boolean editor, UUID token) {
        QuestEditServerWiring.registerReader((player, request) ->
            replies.add(wiring.handle(request, editor, session, token, database)));
    }

    private static Packet packet(UUID token, String operationId, long revision, QuestEditPayload edit) {
        return new QuestEditRequest(revision, edit).packet(token, operationId).orElseThrow();
    }

    private static void deliver(Packet packet) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        packet.write(PacketByteBuf.out(new DataOutputStream(bytes)));
        deliver(bytes.toByteArray());
    }

    private static void deliver(byte[] bytes) {
        PacketReader.serverReaders.get(CHANNEL)
            .readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(bytes)))).apply(null);
    }

    private static QuestEditPayload create(UUID id) {
        return new QuestEditPayload(Action.CREATE, List.of(new Entry(id, null)), null, false);
    }

    private static QuestEditPayload delete(UUID id) {
        return new QuestEditPayload(Action.DELETE, null, List.of(id), false);
    }

    private record World(DirectoryWorldStorage storage, QuestDatabase quests, QuestLineDatabase lines,
                         QuestDatabaseLifecycle database) {}
}
