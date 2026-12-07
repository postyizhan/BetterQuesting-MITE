package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.placeholders.tasks.TaskPlaceholder;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.client.gui.SnapshotQuestLineSource;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.operation.MutationCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.operation.MutationResult;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Entry;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshotCodec;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditEntry;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.factory.FactoryRewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.factory.FactoryTaskCheckbox;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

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
        for (var factory : List.of(FactoryTaskCheckbox.INSTANCE, FactoryTaskHunt.INSTANCE)) {
            if (TaskRegistry.INSTANCE.getFactory(factory.getRegistryName()) == null) TaskRegistry.INSTANCE.register(factory);
        }
        var reward = FactoryRewardXP.INSTANCE;
        if (RewardRegistry.INSTANCE.getFactory(reward.getRegistryName()) == null) RewardRegistry.INSTANCE.register(reward);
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
        NbtCompat.getCompoundAt(config.getTagList("tasks"), 0).setInteger("sourceIndex", 0);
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
    void batchMoveIsAtomicAndPreservesProgressAndLinksSharingAChapterAfterReload() throws Exception {
        World world = world();
        UUID destination = new UUID(5, 6);
        UUID third = new UUID(5, 7);
        UUID c = new UUID(3, 5);
        UUID d = new UUID(3, 6);
        UUID e = new UUID(3, 7);
        UUID staysInSource = new UUID(3, 8);
        for (UUID id : List.of(A, B, c, d, e, staysInSource)) world.quests().createNew(id);
        var b = world.quests().get(B);
        b.setComplete(PLAYER, 95);
        b.setRequirements(List.of(A, d, e, staysInSource));
        b.setRequirementType(A, RequirementType.HIDDEN);
        b.setRequirementType(d, RequirementType.IMPLICIT);
        world.quests().get(c).setRequirements(List.of(B));

        QuestLine source = (QuestLine) world.lines().createNew(LINE);
        for (UUID id : List.of(A, B, c, staysInSource)) source.createNew(id);
        source.setQuestOrder(List.of(c, B, A, staysInSource));
        source.get(B).setPosition(18, 19);
        QuestLine target = (QuestLine) world.lines().createNew(destination);
        target.createNew(d);
        target.createNew(A).setPosition(29, 30);
        target.setQuestOrder(List.of(d, A));
        var shared = world.lines().createNew(third);
        shared.createNew(e);
        shared.createNew(B);
        world.database().onWorldSave();
        new QuestProgressPersistence(world.quests(), world.storage()).savePlayer(PLAYER);
        Path file = directory.resolve(QuestDatabasePersistence.PATH);
        byte[] before = Files.readAllBytes(file);
        register(world.database(), true, TOKEN);

        var invalid = new QuestEditRequest(0, QuestEditPayload.move(LINE, destination, List.of(B, d)));
        deliver(invalid.treePacket(TOKEN, "move-wrong-source").orElseThrow());
        assertEquals(Result.treeRejected(Reason.CROSS_LINE), results.get(0));
        var edit = new QuestEditRequest(0, QuestEditPayload.move(LINE, destination, List.of(B, A)));
        byte[] frame = serialize(edit.treePacket(TOKEN, "move-retry").orElseThrow());
        Path blockedTemp = Files.createDirectory(directory.resolve(QuestDatabasePersistence.PATH + ".tmp"));
        Path obstruction = Files.writeString(blockedTemp.resolve("obstruction"), "keep directory nonempty");
        deliver(frame);
        assertEquals(Status.FAILED, results.get(1).status());
        assertArrayEquals(before, Files.readAllBytes(file));
        assertSame(source, world.lines().get(LINE));
        assertSame(target, world.lines().get(destination));
        assertSame(b, world.quests().get(B));
        assertEquals(Set.of(A, d, e, staysInSource), b.getRequirements());
        assertEquals(Set.of(B), world.quests().get(c).getRequirements());
        assertEquals(0, world.database().editRevision());

        Files.delete(obstruction);
        Files.delete(blockedTemp);
        deliver(frame);
        deliver(frame);
        assertEquals(List.of(Result.treeSaved(1), Result.treeSaved(1)), results.subList(2, 4));
        assertEquals(1, dedup.cachedOperationCount());
        World restarted = world();
        assertEquals(1, restarted.database().editRevision());
        assertEquals(List.of(c, staysInSource), restarted.database().editTreeSnapshot(LINE).order());
        assertEquals(List.of(d, A, B), restarted.database().editTreeSnapshot(destination).order());
        assertEquals(Set.of(e, B), restarted.lines().get(third).keySet());
        assertEquals(29, restarted.lines().get(destination).get(A).getPosX());
        assertEquals(18, restarted.lines().get(destination).get(B).getPosX());
        var moved = restarted.quests().get(B);
        assertEquals(Set.of(A, d, e), moved.getRequirements());
        assertEquals(RequirementType.HIDDEN, moved.getRequirementType(A));
        assertEquals(RequirementType.IMPLICIT, moved.getRequirementType(d));
        assertTrue(restarted.quests().get(c).getRequirements().isEmpty());
        assertEquals(QuestProgressPersistence.LoadStatus.LOADED,
            new QuestProgressPersistence(restarted.quests(), restarted.storage()).load().status());
        assertEquals(95L, moved.getCompletionInfo(PLAYER).getLong("timestamp"));
    }

    @Test
    void sixtyPrerequisitePatchesAndSixtyDeletionsEachFitOneTreeWrite() throws Exception {
        World world = world();
        var line = world.lines().createNew(LINE);
        world.quests().createNew(A);
        line.createNew(A);
        var ids = IntStream.rangeClosed(1, 60).mapToObj(i -> new UUID(7, i)).toList();
        ids.forEach(id -> {
            world.quests().createNew(id);
            line.createNew(id);
        });
        var patches = ids.stream().map(id -> QuestEditPayload.prerequisites(id, Map.of(A, RequirementType.NORMAL))).toList();
        var edit = new QuestEditRequest(0, new QuestEditPayload(Action.EDIT, patches, List.of(), false));
        register(world.database(), true, TOKEN);
        deliver(edit.treePacket(TOKEN, "60-prerequisites").orElseThrow());
        assertEquals(Result.treeSaved(1), results.get(0));
        ids.forEach(id -> assertEquals(Set.of(A), world.quests().get(id).getRequirements()));

        var deletion = new QuestEditRequest(1, new QuestEditPayload(Action.DELETE, List.of(), ids, false));
        deliver(deletion.treePacket(TOKEN, "60-deletions").orElseThrow());
        assertEquals(Result.treeSaved(2), results.get(1));
        assertEquals(List.of(A), world().database().editTreeSnapshot(LINE).order());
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

        Result saved = new Result(Status.SAVED, Snapshot.capture(1, "Saved title", "Kept description", quest));
        assertEquals(List.of(saved, saved, new Result(Status.STALE)), results);
        assertEquals(1, world.database().editRevision());
        assertEquals(1, dedup.cachedOperationCount());
        assertTrue(world.quests().get(A).isComplete(PLAYER));
        assertEquals(task, world.quests().get(A).getTasks().getValue(3));
        assertEquals("Saved title", world().quests().get(A).getProperty(NativeProps.NAME));
    }

    @Test
    void guiInsertionAndDeletionPreserveTaskIdentityAndReloadProgressAtTheNewIndex() throws IOException {
        World world = world();
        var progress = new QuestProgressLifecycle(world.storage(), world.quests());
        progress.onServerStarted();
        var quest = world.quests().createNew(A);
        var kept = hunt("Skeleton", 12);
        quest.getTasks().add(0, kept);
        for (int i = 0; i < 3; i++) {
            assertTrue(kept.applyKill(PLAYER, "Skeleton", true, "", new NBTTagCompound()));
        }
        world.database().onWorldSave();
        progress.markDirty(PLAYER);
        progress.onWorldSave();
        register(world.database(), true, TOKEN);

        var insertion = QuestEditPayload.editEntries(A, null, null,
            List.of(QuestEditEntry.task(hunt("Zombie", 8), -1), QuestEditEntry.task(kept, 0)), null);
        deliver(new QuestEditRequest(0, insertion).guiPacket(TOKEN, "insert").orElseThrow());
        var inserted = roundTripReply("insert", results.get(0));
        assertEquals(Status.SAVED, inserted.status());
        assertEquals(1, inserted.snapshot().revision());
        var liveTasks = world.quests().get(A).getTasks();
        var added = assertInstanceOf(TaskHunt.class, liveTasks.getValue(0));
        assertEquals("Zombie", added.idName);
        assertEquals(0, added.getUsersProgress(PLAYER));
        assertEquals(3, assertInstanceOf(TaskHunt.class, liveTasks.getValue(1)).getUsersProgress(PLAYER));
        assertSame(kept, liveTasks.getValue(1));
        assertEquals(2, inserted.snapshot().tables().getTagList("tasks").tagCount());
        assertEquals(Set.of(PLAYER), progress.dirtyPlayersSnapshot());
        progress.onWorldSave();

        var reloaded = loadWithProgress();
        var reloadedTasks = reloaded.quests().get(A).getTasks();
        assertEquals(2, reloadedTasks.size());
        assertEquals("Zombie", ((TaskHunt) reloadedTasks.getValue(0)).idName);
        assertEquals(0, ((TaskHunt) reloadedTasks.getValue(0)).getUsersProgress(PLAYER));
        assertEquals("Skeleton", ((TaskHunt) reloadedTasks.getValue(1)).idName);
        assertEquals(3, ((TaskHunt) reloadedTasks.getValue(1)).getUsersProgress(PLAYER));

        UUID removedPlayer = new UUID(9, 9);
        assertTrue(added.applyKill(removedPlayer, "Zombie", true, "", new NBTTagCompound()));
        progress.markDirty(removedPlayer);
        progress.onWorldSave();
        var deletion = QuestEditPayload.editEntries(A, null, null, List.of(QuestEditEntry.task(kept, 1)), null);
        deliver(new QuestEditRequest(1, deletion).guiPacket(TOKEN, "delete-entry").orElseThrow());
        assertEquals(Status.SAVED, results.get(1).status());
        assertEquals(2, results.get(1).snapshot().revision());
        assertEquals(1, world.quests().get(A).getTasks().size());
        assertSame(kept, world.quests().get(A).getTasks().getValue(0));
        assertEquals(3, kept.getUsersProgress(PLAYER));
        assertEquals(Set.of(PLAYER, removedPlayer), progress.dirtyPlayersSnapshot());
        progress.onWorldSave();

        reloadedTasks = loadWithProgress().quests().get(A).getTasks();
        assertEquals(1, reloadedTasks.size());
        var remaining = assertInstanceOf(TaskHunt.class, reloadedTasks.getValue(0));
        assertEquals("Skeleton", remaining.idName);
        assertEquals(3, remaining.getUsersProgress(PLAYER));
        assertEquals(0, remaining.getUsersProgress(removedPlayer));
        assertFalse(Files.readString(directory.resolve(QuestDatabasePersistence.PATH)).contains("sourceIndex"));
    }

    @Test
    void guiUpdatesExistingTaskAndRewardDefinitionsOnTheOriginalObjects() throws IOException {
        World world = world();
        var quest = world.quests().createNew(A);
        var keptTask = hunt("Skeleton", 8);
        assertTrue(keptTask.applyKill(PLAYER, "Skeleton", true, "", new NBTTagCompound()));
        quest.getTasks().add(0, keptTask);
        var keptReward = new RewardXP();
        quest.getRewards().add(7, keptReward);
        quest.getRewards().add(10, new RewardXP());
        var editedReward = new RewardXP();
        editedReward.amount = 42;
        var addedReward = new RewardXP();
        addedReward.amount = 17;
        var edit = QuestEditPayload.editEntries(A, null, null,
            List.of(QuestEditEntry.task(hunt("Spider", 21), 0)),
            List.of(QuestEditEntry.reward(addedReward, -1), QuestEditEntry.reward(editedReward, 7)));

        register(world.database(), true, TOKEN);
        deliver(new QuestEditRequest(0, edit).guiPacket(TOKEN, "update-entries").orElseThrow());

        var saved = roundTripReply("update-entries", results.get(0));
        assertEquals(Status.SAVED, saved.status());
        assertEquals("Spider", NbtCompat.getCompoundAt(saved.snapshot().tables().getTagList("tasks"), 0)
            .getString("target"));
        var edited = world.quests().get(A);
        assertSame(keptTask, edited.getTasks().getValue(0));
        assertEquals(1, keptTask.getUsersProgress(PLAYER));
        assertSame(keptReward, edited.getRewards().getValue(1));
        assertEquals(42, keptReward.amount);
        var reloaded = world().quests().get(A);
        assertEquals("Spider", ((TaskHunt) reloaded.getTasks().getValue(0)).idName);
        assertEquals(21, ((TaskHunt) reloaded.getTasks().getValue(0)).required);
        assertEquals(2, reloaded.getRewards().size());
        assertEquals(17, ((RewardXP) reloaded.getRewards().getValue(0)).amount);
        assertEquals(42, ((RewardXP) reloaded.getRewards().getValue(1)).amount);
    }

    @Test
    void missingSourceIndexCreatesAFreshEntryFromDefinitionFieldsOnly() throws IOException {
        World world = world();
        var original = hunt("Skeleton", 8);
        assertTrue(original.applyKill(PLAYER, "Skeleton", true, "", new NBTTagCompound()));
        world.quests().createNew(A).getTasks().add(0, original);
        var edit = QuestEditPayload.editEntries(A, null, null, List.of(QuestEditEntry.task(original, 0)), null);
        var config = edit.entries().get(0).config();
        var row = NbtCompat.getCompoundAt(config.getTagList("tasks"), 0);
        row.removeTag("sourceIndex");
        original.writeProgressToNBT(row, List.of(PLAYER));

        register(world.database(), true, TOKEN);
        deliver(new QuestEditRequest(0, new QuestEditPayload(Action.EDIT, List.of(new Entry(A, config)), null, false))
            .guiPacket(TOKEN, "no-source").orElseThrow());

        assertEquals(Status.SAVED, results.get(0).status());
        var added = assertInstanceOf(TaskHunt.class, world.quests().get(A).getTasks().getValue(0));
        assertNotSame(original, added);
        assertEquals(0, added.getUsersProgress(PLAYER));
        assertEquals("Skeleton", added.idName);
    }

    @Test
    void editingTheTableKeepsAnOpaqueImportedEntryAndItsProgress() throws IOException {
        World world = world();
        var task = new TaskPlaceholder();
        var opaque = new NBTTagCompound();
        opaque.setString("taskID", "missing_mod:goal");
        opaque.setTag("unused", new NBTTagList());
        task.setTaskConfigData(opaque);
        var savedProgress = new NBTTagCompound();
        savedProgress.setInteger("originalCounter", 3);
        task.setTaskProgressData(savedProgress);
        world.quests().createNew(A).getTasks().add(5, task);
        var edit = QuestEditPayload.editEntries(A, null, null,
            List.of(QuestEditEntry.task(task, 5), QuestEditEntry.task(new TaskCheckbox(), -1)), null);
        register(world.database(), true, TOKEN);

        deliver(new QuestEditRequest(0, edit).guiPacket(TOKEN, "keep-placeholder").orElseThrow());

        assertEquals(Status.SAVED, results.get(0).status());
        assertSame(task, world.quests().get(A).getTasks().getValue(0));
        assertEquals(opaque, task.getTaskConfigData());
        assertEquals(savedProgress, task.getTaskProgressData());
        var reloaded = assertInstanceOf(TaskPlaceholder.class, world().quests().get(A).getTasks().getValue(0));
        assertEquals("missing_mod:goal", reloaded.getTaskConfigData().getString("taskID"));

        var config = QuestEditPayload.editEntries(A, null, null,
            List.of(QuestEditEntry.task(task, 0)), null).entries().get(0).config();
        NbtCompat.getCompoundAt(config.getTagList("tasks"), 0).getCompoundTag("orig_data").setInteger("added", 2);
        var replacement = new QuestEditPayload(Action.EDIT, List.of(new Entry(A, config)), null, false);
        deliver(new QuestEditRequest(1, replacement).treePacket(TOKEN, "rewrite-placeholder").orElseThrow());

        assertEquals(Result.treeRejected(Reason.INVALID_FIELD), results.get(1));
        assertEquals(1, world.database().editRevision());
        assertEquals(opaque, task.getTaskConfigData());
        assertEquals(savedProgress, task.getTaskProgressData());
    }

    @Test
    void guiAcceptsExactlyTheEntryTableLimit() throws IOException {
        World world = world();
        world.quests().createNew(A);
        int limit = EditFieldLimits.MAX_ENTRIES_PER_TABLE;
        register(world.database(), true, TOKEN);
        var tasks = QuestEditPayload.editEntries(A, null, null,
            Collections.nCopies(limit, QuestEditEntry.task(new TaskCheckbox(), -1)), null);
        var rewards = QuestEditPayload.editEntries(A, null, null, null,
            Collections.nCopies(limit, QuestEditEntry.reward(new RewardXP(), -1)));

        deliver(new QuestEditRequest(0, tasks).guiPacket(TOKEN, "task-limit").orElseThrow());
        deliver(new QuestEditRequest(1, rewards).guiPacket(TOKEN, "reward-limit").orElseThrow());

        assertEquals(List.of(Status.SAVED, Status.SAVED), results.stream().map(Result::status).toList());
        var quest = world().quests().get(A);
        assertEquals(limit, quest.getTasks().size());
        assertEquals(limit, quest.getRewards().size());
        assertInstanceOf(TaskCheckbox.class, quest.getTasks().getValue(limit - 1));
        assertInstanceOf(RewardXP.class, quest.getRewards().getValue(limit - 1));
    }

    private enum InvalidEntryTable {
        NON_LIST, NON_COMPOUND_ROW, UNKNOWN_TASK_ID, UNKNOWN_REWARD_ID, MISSING_TASK_ID, NON_STRING_TASK_ID,
        MISSING_INDEX, NON_INT_INDEX,
        INDEX_HOLE, DUPLICATE_INDEX, NEGATIVE_INDEX, NEGATIVE_SOURCE, MISSING_SOURCE_ENTRY, NON_INT_SOURCE,
        DUPLICATE_SOURCE, SOURCE_TYPE_MISMATCH, NEW_PLACEHOLDER, TOO_MANY_TASKS, TOO_MANY_REWARDS
    }

    @ParameterizedTest
    @EnumSource(InvalidEntryTable.class)
    void invalidEntryTableRejectsTheWholeEditWithoutChangingLiveOrSavedDefinitions(InvalidEntryTable invalid)
        throws IOException {
        World world = world();
        var quest = world.quests().createNew(A);
        var kept = hunt("Skeleton", 8);
        assertTrue(kept.applyKill(PLAYER, "Skeleton", true, "", new NBTTagCompound()));
        var reward = new RewardXP();
        quest.getTasks().add(0, kept);
        quest.getRewards().add(0, reward);
        world.database().onWorldSave();
        var document = directory.resolve(QuestDatabasePersistence.PATH);
        byte[] before = Files.readAllBytes(document);
        var draft = QuestEditPayload.editEntries(A, "Edited", null,
            List.of(QuestEditEntry.task(hunt("Spider", 4), 0), QuestEditEntry.task(hunt("Zombie", 1), -1)),
            List.of(QuestEditEntry.reward(new RewardXP(), 0)));
        NBTTagCompound config = draft.entries().get(0).config();
        NBTTagCompound secondTask = NbtCompat.getCompoundAt(config.getTagList("tasks"), 1);
        switch (invalid) {
            case NON_LIST -> config.setString("tasks", "not a list");
            case NON_COMPOUND_ROW -> {
                var list = new NBTTagList();
                list.appendTag(new NBTTagString("", "not a compound"));
                config.setTag("tasks", list);
            }
            case UNKNOWN_TASK_ID -> secondTask.setString("taskID", "fixture:missing");
            case UNKNOWN_REWARD_ID -> NbtCompat.getCompoundAt(config.getTagList("rewards"), 0)
                .setString("rewardID", "fixture:missing");
            case MISSING_TASK_ID -> secondTask.removeTag("taskID");
            case NON_STRING_TASK_ID -> secondTask.setInteger("taskID", 1);
            case MISSING_INDEX -> secondTask.removeTag("index");
            case NON_INT_INDEX -> secondTask.setString("index", "1");
            case INDEX_HOLE -> secondTask.setInteger("index", 2);
            case DUPLICATE_INDEX -> secondTask.setInteger("index", 0);
            case NEGATIVE_INDEX -> secondTask.setInteger("index", -1);
            case NEGATIVE_SOURCE -> secondTask.setInteger("sourceIndex", -2);
            case MISSING_SOURCE_ENTRY -> secondTask.setInteger("sourceIndex", 42);
            case NON_INT_SOURCE -> secondTask.setString("sourceIndex", "-1");
            case DUPLICATE_SOURCE -> secondTask.setInteger("sourceIndex", 0);
            case SOURCE_TYPE_MISMATCH -> {
                secondTask.setInteger("sourceIndex", 0);
                NbtCompat.getCompoundAt(config.getTagList("tasks"), 0).setInteger("sourceIndex", -1);
                secondTask.setString("taskID", new TaskCheckbox().getFactoryID().toString());
            }
            case NEW_PLACEHOLDER -> secondTask.setString("taskID", new TaskPlaceholder().getFactoryID().toString());
            case TOO_MANY_TASKS -> config.setTag("tasks", QuestEditEntry.writeTable(
                Collections.nCopies(EditFieldLimits.MAX_ENTRIES_PER_TABLE + 1,
                    QuestEditEntry.task(new TaskCheckbox(), -1)), false));
            case TOO_MANY_REWARDS -> config.setTag("rewards", QuestEditEntry.writeTable(
                Collections.nCopies(EditFieldLimits.MAX_ENTRIES_PER_TABLE + 1,
                    QuestEditEntry.reward(new RewardXP(), -1)), true));
        }
        var request = new QuestEditRequest(0, new QuestEditPayload(Action.EDIT, List.of(new Entry(A, config)), null, false));
        register(world.database(), true, TOKEN);

        deliver(request.treePacket(TOKEN, "invalid-table").orElseThrow());

        assertEquals(List.of(Result.treeRejected(Reason.INVALID_FIELD)), results);
        assertSame(quest, world.quests().get(A));
        assertSame(kept, quest.getTasks().getValue(0));
        assertSame(reward, quest.getRewards().getValue(0));
        assertEquals("Skeleton", kept.idName);
        assertEquals(8, kept.required);
        assertEquals(1, kept.getUsersProgress(PLAYER));
        assertEquals("New Quest", quest.getProperty(NativeProps.NAME));
        assertEquals(0, world.database().editRevision());
        assertArrayEquals(before, Files.readAllBytes(document));
    }

    private World loadWithProgress() throws IOException {
        World restarted = world();
        var report = new QuestProgressPersistence(restarted.quests(), restarted.storage()).load();
        assertEquals(QuestProgressPersistence.LoadStatus.LOADED, report.status());
        return restarted;
    }

    private static TaskHunt hunt(String target, int required) {
        var task = new TaskHunt();
        task.idName = target;
        task.required = required;
        return task;
    }

    @Test
    void treeCopyUsesTheStoredDefinitionAndDetachesTasksRewardsAndProgress() throws Exception {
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

    @Test
    void onlyAnEmptyLineCanBeDeletedEvenWhenANonemptyLineHasDanglingMembership() throws IOException {
        World world = world();
        UUID empty = new UUID(5, 6);
        world.lines().createNew(LINE).createNew(A);
        world.lines().createNew(empty);
        world.database().onWorldSave();
        Path document = directory.resolve(QuestDatabasePersistence.PATH);
        byte[] before = Files.readAllBytes(document);
        register(world.database(), true, TOKEN);

        deliver(QuestLineEditRequest.delete(0, LINE).packet(TOKEN, "reject-delete").orElseThrow());
        assertEquals(Result.lineRejected(Reason.LINE_NOT_EMPTY), results.get(0));
        assertArrayEquals(before, Files.readAllBytes(document));
        assertEquals(0, world.database().editRevision());

        deliver(QuestLineEditRequest.delete(0, empty).packet(TOKEN, "accept-delete").orElseThrow());
        assertEquals(Result.lineSaved(1, null), results.get(1));
        var reloaded = world();
        assertEquals(Set.of(LINE), reloaded.lines().keySet());
        assertEquals(Set.of(A), reloaded.lines().get(LINE).keySet());
    }

    @Test
    void lineRenameRefreshAndReconnectUseTheSameNameAndMembership() throws IOException {
        World world = world();
        var quest = world.quests().createNew(A);
        quest.setProperty(NativeProps.NAME, "Node A");
        var line = world.lines().createNew(LINE);
        line.setProperty(NativeProps.NAME, "Original chapter");
        line.setProperty(NativeProps.DESC, "Keep this lore");
        line.setProperty(QuestLine.ICON_ID, "minecraft:book");
        line.createNew(A);
        LoginChapterSnapshot login = LoginChapterSnapshot.capture(world.lines());
        register(world.database(), true, TOKEN);

        deliver(QuestLineEditRequest.rename(0, LINE, "矿石 🚀").packet(TOKEN, "rename").orElseThrow());
        deliver(QuestLineEditRequest.inspectPacket(TOKEN, "refresh-lines"));
        assertEquals(Result.lineSaved(1, null), results.get(0));
        Result refreshed = roundTripReply("refresh-lines", results.get(1));
        assertEquals(Status.LINE_READY, refreshed.status());
        assertEquals(1, refreshed.lines().revision());
        assertEquals("minecraft:book", refreshed.lines().chapters().get(0).iconId());
        Result legacy = roundTripReply("refresh-lines", results.get(1), false);
        assertEquals("", legacy.lines().chapters().get(0).iconId());
        assertEquals(List.of(A), legacy.lines().chapters().get(0).members());
        var connected = new SnapshotQuestLineSource(() -> Optional.of(LoginQuestSnapshot.capture(world.quests())),
            () -> Optional.of(login), () -> Set.of(A), id -> Optional.empty(),
            () -> Optional.of(refreshed.lines()), Optional::empty);

        World reloaded = world();
        var pull = LoginChapterSnapshotCodec.decode(LoginChapterSnapshotCodec.encode(
            LoginChapterSnapshot.capture(reloaded.lines())));
        var reconnected = new SnapshotQuestLineSource(() -> Optional.of(LoginQuestSnapshot.capture(reloaded.quests())),
            () -> pull, () -> Set.of(A));
        assertEquals("矿石 🚀", connected.load(LINE).orElseThrow().name());
        assertEquals(Set.of(A), connected.load(LINE).orElseThrow().requirements().keySet());
        assertEquals(connected.load(LINE), reconnected.load(LINE));
        assertEquals(connected.tabs(), reconnected.tabs());
        assertEquals("minecraft:book", reconnected.tabs().orElseThrow().get(0).iconId());
        assertEquals("Keep this lore", reloaded.lines().get(LINE).getProperty(NativeProps.DESC));
    }

    @Test
    void creationAndMovePersistThePositionalOrderAndReplayTheSameCreation() throws IOException {
        World world = world();
        UUID third = new UUID(5, 6);
        world.lines().createNew(LINE);
        world.lines().setOrderIndex(LINE, 0);
        world.lines().createNew(third);
        world.lines().setOrderIndex(third, 1);
        world.quests().createNew(B);
        world.lines().get(third).createNew(B);
        register(world.database(), true, TOKEN);
        var createLine = QuestLineEditRequest.create(0, "New chapter", "x:book", 1)
            .packet(TOKEN, "create-line").orElseThrow();

        deliver(createLine);
        deliver(createLine);
        Result created = roundTripReply("create-line", results.get(0));
        assertEquals(Status.LINE_SAVED, created.status());
        assertNotNull(created.createdLine());
        assertEquals(created, results.get(1));
        assertEquals(1, dedup.cachedOperationCount());
        assertEquals(List.of(LINE, created.createdLine(), third), orderedLines(world));
        assertEquals("x:book", world.lines().get(created.createdLine()).getProperty(QuestLine.ICON_ID));
        assertTrue(world.lines().get(created.createdLine()).isEmpty());

        deliver(QuestLineEditRequest.move(1, third, 0).packet(TOKEN, "move-third").orElseThrow());
        deliver(packet(TOKEN, "quest-at-stale-revision", 1, create(A)));
        deliver(QuestLineEditRequest.move(2, LINE, 3).packet(TOKEN, "out-of-range").orElseThrow());
        assertEquals(Result.lineSaved(2, null), results.get(2));
        assertTrue(replies.get(0).contains("current revision is 2"));
        assertEquals(Result.lineRejected(Reason.INVALID_LINE_ORDER), results.get(3));

        var reloaded = world();
        var expected = List.of(third, LINE, created.createdLine());
        assertEquals(expected, orderedLines(reloaded));
        assertEquals(expected, LoginChapterSnapshot.capture(reloaded.lines()).chapters().stream()
            .map(LoginChapterSnapshot.Chapter::chapterId).toList());
        assertEquals(Set.of(B), reloaded.lines().get(third).keySet());
        assertEquals("New chapter", reloaded.lines().get(created.createdLine()).getProperty(NativeProps.NAME));
        assertEquals("x:book", reloaded.lines().get(created.createdLine()).getProperty(QuestLine.ICON_ID));
        assertEquals(2, reloaded.database().editRevision());
    }

    @Test
    void lineRequestValidatesPermissionTokenShapeNameIconAndTarget() throws IOException {
        World world = world();
        var frame = QuestLineEditRequest.create(0, "Valid name", "minecraft:book", 0).packet(TOKEN, "new").orElseThrow();
        register(world.database(), false, TOKEN);
        deliver(frame);
        deliver(QuestLineEditRequest.inspectPacket(TOKEN, "inspect-denied"));
        register(world.database(), true, B);
        deliver(frame);
        register(world.database(), true, TOKEN);
        deliver(MutationCodec.encodeRequest(new MutationRequest(TOKEN, "bad-line-edit",
            QuestLineEditRequest.EDIT_OPERATION_TYPE, new byte[] {1})));
        deliver(QuestLineEditRequest.create(0, "bad\uD800", "minecraft:book", 0).packet(TOKEN, "bad-name").orElseThrow());
        deliver(QuestLineEditRequest.create(0, "name", "not namespaced", 0).packet(TOKEN, "bad-icon").orElseThrow());
        deliver(QuestLineEditRequest.rename(0, LINE, "Valid name").packet(TOKEN, "missing").orElseThrow());
        assertEquals(List.of(new Result(Status.DENIED), new Result(Status.DENIED),
            Result.lineRejected(Reason.NOT_LOGGED_IN), Result.lineRejected(Reason.MALFORMED_REQUEST),
            Result.lineRejected(Reason.INVALID_LINE_NAME), Result.lineRejected(Reason.INVALID_LINE_ICON),
            Result.lineRejected(Reason.UNKNOWN_LINE)), results);
        assertEquals(0, dedup.cachedOperationCount());
        assertEquals(0, world.database().editRevision());
        assertFalse(world.storage().exists(QuestDatabasePersistence.PATH));
    }

    @Test
    void wizardCreationAndChapterIconEditsPersistThroughTheExistingActions() throws IOException {
        World world = world();
        world.lines().createNew(LINE);
        world.lines().setOrderIndex(LINE, 0);
        register(world.database(), true, TOKEN);
        String description = "矿".repeat(EditFieldLimits.QUEST_DESCRIPTION.maxChars());
        String textureId = "betterquesting:textures/gui/line_icons/gem.png";

        deliver(QuestLineEditRequest.create(0, "Mines", "", 0, description).packet(TOKEN, "wizard-create").orElseThrow());
        var created = roundTripReply("wizard-create", results.get(0));
        UUID id = created.createdLine();
        assertEquals(Status.LINE_SAVED, created.status());
        assertNotNull(id);
        assertEquals(List.of(id, LINE), orderedLines(world));
        assertEquals("", world.lines().get(id).getProperty(QuestLine.ICON_ID));
        assertEquals(description, world.lines().get(id).getProperty(NativeProps.DESC));

        deliver(QuestLineEditRequest.rename(1, id, "Deep mines", textureId).packet(TOKEN, "wizard-edit").orElseThrow());
        deliver(QuestLineEditRequest.inspectPacket(TOKEN, "wizard-inspect"));
        assertEquals(Result.lineSaved(2, null), results.get(1));
        var chapter = roundTripReply("wizard-inspect", results.get(2)).lines().chapters().get(0);
        assertEquals("Deep mines", chapter.name());
        assertEquals(textureId, chapter.iconId());
        assertEquals(textureId, world().lines().get(id).getProperty(QuestLine.ICON_ID));

        deliver(QuestLineEditRequest.rename(2, id, "Deep mines", "").packet(TOKEN, "clear-icon").orElseThrow());
        assertEquals(Result.lineSaved(3, null), results.get(3));
        var reloaded = world();
        assertEquals(List.of(id, LINE), orderedLines(reloaded));
        assertEquals("Deep mines", reloaded.lines().get(id).getProperty(NativeProps.NAME));
        assertEquals(description, reloaded.lines().get(id).getProperty(NativeProps.DESC));
        assertEquals("", reloaded.lines().get(id).getProperty(QuestLine.ICON_ID));
    }

    @Test
    void optionalFieldsPreserveLegacyAndExtendedChapterValidation() throws IOException {
        World world = world();
        world.lines().createNew(LINE);
        register(world.database(), true, TOKEN);
        var legacy = QuestLineEditRequest.create(0, "Mines", "", 0);
        var badName = QuestLineEditRequest.create(0, "a".repeat(129), "", 0, "");
        var badIcon = QuestLineEditRequest.rename(0, LINE, "Mines", "not namespaced");
        var badDescription = QuestLineEditRequest.create(0, "Mines", "", 0, "bad\u0000description");

        deliver(legacy.packet(TOKEN, "legacy-blank-icon").orElseThrow());
        deliver(badName.packet(TOKEN, "wizard-bad-name").orElseThrow());
        deliver(badIcon.packet(TOKEN, "wizard-bad-icon").orElseThrow());
        deliver(badDescription.packet(TOKEN, "wizard-bad-description").orElseThrow());

        assertEquals(List.of(Result.lineRejected(Reason.INVALID_LINE_ICON), Result.lineRejected(Reason.INVALID_LINE_NAME),
            Result.lineRejected(Reason.INVALID_LINE_ICON), Result.lineRejected(Reason.INVALID_LINE_DESCRIPTION)), results);
        assertEquals(0, world.database().editRevision());
        assertFalse(world.storage().exists(QuestDatabasePersistence.PATH));
    }

    @Test
    void failedChapterWriteRestoresTheNameOrderAndRevision() throws IOException {
        World world = world();
        var first = world.lines().createNew(LINE);
        first.setProperty(NativeProps.NAME, "Original");
        first.setProperty(QuestLine.ICON_ID, "minecraft:book");
        world.lines().setOrderIndex(LINE, 0);
        UUID second = new UUID(5, 6);
        world.lines().createNew(second);
        world.lines().setOrderIndex(second, 1);
        Path document = directory.resolve(QuestDatabasePersistence.PATH);
        Files.createDirectory(document);
        register(world.database(), true, TOKEN);

        deliver(QuestLineEditRequest.rename(0, LINE, "Changed", "").packet(TOKEN, "rename-failing").orElseThrow());
        deliver(QuestLineEditRequest.move(0, second, 0).packet(TOKEN, "move-failing").orElseThrow());
        assertEquals(List.of(Result.lineRejected(Reason.SAVE_FAILED), Result.lineRejected(Reason.SAVE_FAILED)), results);
        assertSame(first, world.lines().get(LINE));
        assertEquals("Original", world.lines().get(LINE).getProperty(NativeProps.NAME));
        assertEquals("minecraft:book", world.lines().get(LINE).getProperty(QuestLine.ICON_ID));
        assertEquals(List.of(LINE, second), orderedLines(world));
        assertEquals(0, world.database().editRevision());
    }

    private static List<UUID> orderedLines(World world) {
        return world.lines().getOrderedEntries().stream().map(Map.Entry::getKey).toList();
    }

    private static Result roundTripReply(String operationId, Result result) {
        return roundTripReply(operationId, result, true);
    }

    private static Result roundTripReply(String operationId, Result result, boolean includeIcons) {
        var assembler = QuestEditReply.newAssembler();
        var received = new AtomicReference<QuestEditReply>();
        PacketSupplier previousClient = PacketReader.clientReaders.get(CHANNEL);
        try {
            QuestEditReply.registerClient((ignored, fragment) -> assembler.accept(fragment, 1L).payload()
                .flatMap(QuestEditReply::decode).ifPresent(received::set));
            for (Packet packet : new QuestEditReply(TOKEN, operationId, result).packets(includeIcons)) {
                PacketReader.clientReaders.get(CHANNEL).readPacket(PacketByteBuf.in(
                    new DataInputStream(new ByteArrayInputStream(serialize(packet))))).apply(null);
            }
            assertNotNull(received.get());
            assertEquals(TOKEN, received.get().connectionToken());
            assertEquals(operationId, received.get().operationId());
            return received.get().result();
        } finally {
            assembler.close();
            if (previousClient == null) PacketReader.clientReaders.remove(CHANNEL);
            else PacketReader.clientReaders.put(CHANNEL, previousClient);
        }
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
        deliver(serialize(packet));
    }

    private static byte[] serialize(Packet packet) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        packet.write(PacketByteBuf.out(new DataOutputStream(bytes)));
        return bytes.toByteArray();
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
