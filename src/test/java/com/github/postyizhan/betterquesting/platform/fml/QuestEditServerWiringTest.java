package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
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
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskHunt;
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
import java.util.Set;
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
    private final List<Result> results = new ArrayList<>();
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

    @Test
    void inspectionUsesTheEditPolicyAndDoesNotWriteOrReserveAnOperation() throws IOException {
        Files.writeString(directory.resolve(QuestDatabaseLifecycle.EDITORS_PATH), PLAYER.toString());
        World world = world();
        var database = world.database();
        var quest = world.quests().createNew(A);
        quest.setProperty(NativeProps.NAME, "任务标题");
        quest.setProperty(NativeProps.DESC, "第一行\n第二行");

        register(database, QuestEditServerWiring.isEditor(false, "bob", "host", database, B), TOKEN);
        deliver(QuestEditRequest.inspectPacket(TOKEN, "access", null));
        deliver(QuestEditRequest.inspectPacket(TOKEN, "inspect", A));
        assertEquals(List.of(new Result(Status.DENIED), new Result(Status.DENIED)), results);

        register(database, QuestEditServerWiring.isEditor(false, "alice", "host", database, PLAYER), TOKEN);
        deliver(QuestEditRequest.inspectPacket(B, "wrong-token", A));
        deliver(QuestEditRequest.inspectPacket(TOKEN, "access", null));
        deliver(QuestEditRequest.inspectPacket(TOKEN, "inspect", A));
        assertEquals(new Result(Status.DENIED), results.get(2));
        assertEquals(new Result(Status.ALLOWED), results.get(3));
        assertEquals(new Result(Status.READY, new Snapshot(0, "任务标题", "第一行\n第二行")), results.get(4));
        assertTrue(replies.isEmpty());
        assertEquals(0, database.editRevision());
        assertEquals(0, dedup.cachedOperationCount());
        assertFalse(world.storage().exists(QuestDatabasePersistence.PATH));
    }

    @Test
    void guiSaveUsesTheExistingTransactionAndReturnsTheCommittedDefinitionOrConflict() throws IOException {
        World world = world();
        var quest = world.quests().createNew(A);
        quest.setProperty(NativeProps.DESC, "Kept description");
        quest.setComplete(PLAYER, 1);
        var task = new TaskCheckbox();
        quest.getTasks().add(3, task);
        register(world.database(), true, TOKEN);
        var edit = new QuestEditRequest(0, QuestEditPayload.editText(A, "Saved title", null));

        deliver(edit.guiPacket(TOKEN, "edit-gui").orElseThrow());
        deliver(edit.packet(TOKEN, "edit-gui").orElseThrow());
        deliver(edit.guiPacket(TOKEN, "edit-gui").orElseThrow());
        deliver(edit.guiPacket(TOKEN, "different-save").orElseThrow());

        Result saved = new Result(Status.SAVED, new Snapshot(1, "Saved title", "Kept description"));
        assertEquals(List.of(saved, saved, new Result(Status.STALE)), results);
        assertEquals(1, world.database().editRevision());
        assertEquals(1, dedup.cachedOperationCount());
        assertTrue(world.quests().get(A).isComplete(PLAYER));
        assertEquals(task, world.quests().get(A).getTasks().getValue(3));
        assertEquals("Saved title", world().quests().get(A).getProperty(NativeProps.NAME));
    }

    @Test
    void treeCopyUsesTheStoredDefinitionAndDetachesTasksRewardsAndProgress() throws Exception {
        var taskFactory = FactoryTaskHunt.INSTANCE;
        if (TaskRegistry.INSTANCE.getFactory(taskFactory.getRegistryName()) == null) {
            TaskRegistry.INSTANCE.register(taskFactory);
        }
        var rewardFactory = FactoryRewardItem.INSTANCE;
        if (RewardRegistry.INSTANCE.getFactory(rewardFactory.getRegistryName()) == null) {
            RewardRegistry.INSTANCE.register(rewardFactory);
        }
        UUID copyId = new UUID(6, 6);
        World world = world();
        world.quests().createNew(A);
        var source = world.quests().createNew(B);
        source.setProperty(NativeProps.NAME, "Source quest");
        source.setProperty(NativeProps.DESC, "Stored description");
        source.setProperty(NativeProps.REPEAT_TIME, 210);
        source.setRequirements(List.of(A));
        source.setRequirementType(A, RequirementType.HIDDEN);
        source.setComplete(PLAYER, 2);
        var task = new TaskHunt();
        task.required = 9;
        task.targetTags.setString("marker", "source task");
        assertTrue(task.applyKill(PLAYER, "Zombie", true, "", new NBTTagCompound()));
        source.getTasks().add(3, task);
        var reward = new RewardItem();
        var item = new ItemTypeSpec();
        item.itemId = "minecraft:diamond";
        item.amount = 7;
        item.tags.setString("marker", "source reward");
        reward.items.add(item);
        source.getRewards().add(4, reward);
        var line = (QuestLine) world.lines().createNew(LINE);
        line.createNew(A);
        line.createNew(B);
        line.setQuestOrder(List.of(B, A));
        var request = new QuestEditRequest(0, new QuestEditPayload(Action.CREATE, List.of(Entry.copy(copyId, B)),
            List.of(), false, LINE));
        assertTrue(request.packet(TOKEN, "legacy-template").isEmpty());
        var frame = request.treePacket(TOKEN, "tree-copy").orElseThrow();

        register(world.database(), false, TOKEN);
        deliver(frame);
        assertEquals(List.of(new Result(Status.DENIED)), results);
        assertFalse(world.storage().exists(QuestDatabasePersistence.PATH));
        register(world.database(), true, TOKEN);
        deliver(frame);
        deliver(frame);
        assertEquals(List.of(new Result(Status.DENIED), Result.treeSaved(1), Result.treeSaved(1)), results);
        assertEquals(1, dedup.cachedOperationCount());

        var copy = world.quests().get(copyId);
        assertEquals("Source quest", copy.getProperty(NativeProps.NAME));
        assertEquals("Stored description", copy.getProperty(NativeProps.DESC));
        assertEquals(210, copy.getProperty(NativeProps.REPEAT_TIME));
        assertTrue(copy.getRequirements().isEmpty());
        assertFalse(copy.isComplete(PLAYER));
        TaskHunt copiedTask = (TaskHunt) copy.getTasks().getValue(3);
        assertNotSame(task, copiedTask);
        assertEquals(9, copiedTask.required);
        assertEquals(0, copiedTask.getUsersProgress(PLAYER));
        task.targetTags.setString("marker", "source changed");
        assertEquals("source task", copiedTask.targetTags.getString("marker"));
        ItemTypeSpec copiedItem = ((RewardItem) copy.getRewards().getValue(4)).items.get(0);
        assertNotSame(item, copiedItem);
        item.tags.setString("marker", "source changed");
        assertEquals("source reward", copiedItem.tags.getString("marker"));
        assertEquals(7, copiedItem.amount);
        assertEquals(Set.of(A), source.getRequirements());
        assertTrue(source.isComplete(PLAYER));
        assertEquals(List.of(B, A, copyId), world().database().editTreeSnapshot(LINE).order());
    }

    @Test
    void treeInspectionAndSequencedEditsReturnExactRevisionAndRejectionReason() throws Exception {
        UUID otherLine = new UUID(5, 6);
        World world = world();
        world.quests().createNew(A);
        world.quests().createNew(B).setRequirements(List.of(A));
        world.lines().createNew(LINE).createNew(A);
        world.lines().get(LINE).createNew(B);
        world.lines().createNew(otherLine).createNew(B);
        register(world.database(), true, TOKEN);
        deliver(QuestEditRequest.inspectTreePacket(TOKEN, "tree-inspect", LINE));
        assertEquals(Status.TREE_READY, results.get(0).status());
        assertEquals(0, results.get(0).tree().revision());
        assertEquals(Map.of(A, RequirementType.NORMAL), results.get(0).tree().quests().get(B).parents());
        assertFalse(world.storage().exists(QuestDatabasePersistence.PATH));

        var reversal = QuestEditPayload.prerequisites(A, Map.of(B, RequirementType.NORMAL));
        var invalid = new QuestEditPayload(Action.EDIT, List.of(reversal), List.of(), false);
        deliver(new QuestEditRequest(0, invalid).treePacket(TOKEN, "tree-cycle").orElseThrow());
        assertEquals(Result.treeRejected(Reason.CYCLIC_REQUIREMENTS), results.get(1));
        assertEquals(0, world.database().editRevision());
        assertTrue(world.quests().get(A).getRequirements().isEmpty());

        var sort = new QuestEditPayload(Action.SORT, List.of(), List.of(B, A), false, LINE);
        deliver(new QuestEditRequest(0, sort).treePacket(TOKEN, "tree-sort").orElseThrow());
        deliver(new QuestEditRequest(0, delete(A)).treePacket(TOKEN, "tree-delete-stale").orElseThrow());
        assertEquals(Result.treeSaved(1), results.get(2));
        assertEquals(Result.treeRejected(Reason.STALE_REVISION), results.get(3));
        assertEquals(List.of(B, A), world().database().editTreeSnapshot(LINE).order());

        deliver(new QuestEditRequest(1, delete(A)).treePacket(TOKEN, "tree-delete").orElseThrow());
        assertEquals(Result.treeSaved(2), results.get(4));
        var restarted = world();
        assertEquals(List.of(B), restarted.database().editTreeSnapshot(LINE).order());
        assertTrue(restarted.quests().get(B).getRequirements().isEmpty());
        assertNull(restarted.quests().get(A));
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
        QuestEditServerWiring.registerReader((player, request) -> {
            var response = wiring.handle(request, editor, session, token, database);
            if (response.chat() != null) replies.add(response.chat());
            if (response.result() != null) results.add(response.result());
        });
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
