package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.standard.CheckboxClick;
import com.github.postyizhan.betterquesting.network.standard.CheckboxClickCodec;
import com.github.postyizhan.betterquesting.network.standard.CheckboxStatus;
import com.github.postyizhan.betterquesting.network.standard.ScoreSyncPayload;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets.ClickReply;
import com.github.postyizhan.betterquesting.network.standard.StandardChannelTransportPackets.ScoreSnapshot;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.platform.fml.StandardChannelServerWiring.Connection;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.ScoreboardBQ;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCheckbox;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.storage.QuestProgressPersistence;
import net.minecraft.NBTTagCompound;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import net.minecraft.ScoreObjectiveCriteria;
import net.minecraft.Scoreboard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

class StandardChannelServerWiringTest {
    private static final String SCORE_CHANNEL = "betterquesting:score_sync";
    private static final String CHECKBOX_CHANNEL = "betterquesting:task_checkbox";
    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);
    private static final UUID ALICE_TOKEN = new UUID(1, 1);
    private static final UUID BOB_TOKEN = new UUID(1, 2);
    private static final UUID QUEST = new UUID(2, 1);
    private static final UUID PREREQUISITE = new UUID(2, 2);
    private static final int TASK = 2;
    private static final NbtLimits TEST_NBT_LIMITS = new NbtLimits(2, 10, 6, 0, 36, 0, 0, 256);

    @TempDir Path world;
    private final QuestDatabase quests = new QuestDatabase();
    private final TaskCheckbox checkbox = new TaskCheckbox();
    private final OperationDeduplicator operations = new OperationDeduplicator(MutationProtocol.DEDUPLICATION_LIMITS);
    private final Connection alice = connection("alice", ALICE, ALICE_TOKEN);
    private final Connection bob = connection("bob", BOB, BOB_TOKEN);
    private final Map<String, PacketSupplier> priorServer = new HashMap<>();
    private final Map<String, PacketSupplier> priorClient = new HashMap<>();
    private final List<Report> reports = new ArrayList<>();
    private final List<ClickReply> replies = new ArrayList<>();
    private final List<ScoreSnapshot> snapshots = new ArrayList<>();
    private final List<Integer> scorePacketSizes = new ArrayList<>();
    private long now = 1;
    private QuestProgressLifecycle progress;
    private Connection sender = alice;
    private Map<String, Integer> scores = Map.of();
    private int scoreCaptures;
    private StandardChannelServerWiring wiring = wiring(20, 40, 20, 40);

    @BeforeEach
    void start() throws IOException {
        for (String channel : List.of(SCORE_CHANNEL, CHECKBOX_CHANNEL)) {
            priorServer.put(channel, PacketReader.serverReaders.get(channel));
            priorClient.put(channel, PacketReader.clientReaders.get(channel));
        }
        quests.createNew(QUEST).getTasks().add(TASK, checkbox);
        progress = new QuestProgressLifecycle(new DirectoryWorldStorage(world), quests);
        progress.onServerStarted();
        StandardChannelTransportPackets.registerServer(
            (player, token) -> wiring.sendScores(sender, token, viewer -> {
                assertEquals(sender.session().playerIdentity().id(), viewer);
                scoreCaptures++;
                return scores;
            }, this::sendToClient),
            (player, request) -> wiring.handleClick(sender, request, quests, progress, this::sendToClient));
        StandardChannelTransportPackets.registerClient((player, snapshot) -> snapshots.add(snapshot),
            (player, reply) -> replies.add(reply));
    }

    @AfterEach
    void restoreReaders() {
        restore(PacketReader.serverReaders, priorServer);
        restore(PacketReader.clientReaders, priorClient);
        operations.close();
    }

    @Test
    void bootstrapRegistersTheTwoServerReadersAndLoginPublishesScores() throws IOException {
        PacketReader.serverReaders.remove(SCORE_CHANNEL);
        PacketReader.serverReaders.remove(CHECKBOX_CHANNEL);
        StandardChannelServerWiring.registerReaders();
        assertNotNull(PacketReader.serverReaders.get(SCORE_CHANNEL));
        assertNotNull(PacketReader.serverReaders.get(CHECKBOX_CHANNEL));
        assertEquals(List.of("initialize:registerReaders"), wiringCalls(CommonBootstrap.class));
        assertEquals(List.of("receiveFromRic:sendOnLogin"), wiringCalls(LoginSyncServerWiring.class));
    }

    @Test
    void aCheckboxClickCommitsOnlyTheSenderAndLoadsFromDiskImmediately() throws IOException {
        ClickReply reply = click(ALICE_TOKEN, 1, QUEST, TASK);
        assertEquals(new ClickReply(ALICE_TOKEN, 1, CheckboxStatus.CHECKED), reply);
        assertTrue(checkbox.isComplete(ALICE));
        assertFalse(checkbox.isComplete(BOB));
        assertFalse(Files.exists(world.resolve(QuestProgressPersistence.pathFor(BOB))));

        QuestDatabase reloaded = new QuestDatabase();
        var restored = new TaskCheckbox();
        reloaded.createNew(QUEST).getTasks().add(TASK, restored);
        var report = new QuestProgressPersistence(reloaded, new DirectoryWorldStorage(world)).load();
        assertEquals(QuestProgressPersistence.LoadStatus.LOADED, report.status());
        assertEquals(List.of(ALICE), report.loadedPlayers());
        assertTrue(restored.isComplete(ALICE));
        assertFalse(restored.isComplete(BOB));
    }

    @Test
    void anotherConnectionsTokenCannotClick() {
        assertEquals(new ClickReply(ALICE_TOKEN, 1, CheckboxStatus.FORBIDDEN), click(BOB_TOKEN, 1, QUEST, TASK));
        assertFalse(checkbox.isComplete(ALICE));
        assertFalse(checkbox.isComplete(BOB));
        assertFalse(Files.exists(world.resolve(QuestProgressPersistence.pathFor(ALICE))));
    }

    @Test
    void completedCheckboxStaysCheckedAndReturnsAnExplicitResultForANewClick() {
        assertEquals(CheckboxStatus.CHECKED, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        assertEquals(CheckboxStatus.ALREADY_COMPLETED, click(ALICE_TOKEN, 2, QUEST, TASK).status());
        assertTrue(checkbox.isComplete(ALICE));
    }

    @Test
    void replayOfAnAcceptedClickStaysADuplicateEvenAfterReset() {
        assertEquals(CheckboxStatus.CHECKED, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        quests.get(QUEST).resetUser(ALICE, true);
        assertEquals(CheckboxStatus.DUPLICATE, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        assertFalse(checkbox.isComplete(ALICE));
        assertEquals(CheckboxStatus.CHECKED, click(ALICE_TOKEN, 2, QUEST, TASK).status());
    }

    @Test
    void onlyTheSendersPrerequisitesUnlockTheCheckbox() {
        quests.get(QUEST).setRequirements(List.of(PREREQUISITE));
        var requirement = quests.createNew(PREREQUISITE);
        requirement.setComplete(BOB, 1L);
        assertEquals(CheckboxStatus.NOT_CLICKABLE, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        assertFalse(checkbox.isComplete(ALICE));

        requirement.setComplete(ALICE, 1L);
        assertEquals(CheckboxStatus.CHECKED, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        assertFalse(checkbox.isComplete(BOB));
        assertEquals(Set.of(BOB), progress.dirtyPlayersSnapshot());
    }

    @Test
    void hiddenOrCompletedQuestCannotBeChecked() {
        var quest = quests.get(QUEST);
        quest.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);
        assertEquals(CheckboxStatus.NOT_CLICKABLE, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        quest.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.NORMAL);
        quest.setComplete(ALICE, 1L);
        assertEquals(CheckboxStatus.NOT_CLICKABLE, click(ALICE_TOKEN, 2, QUEST, TASK).status());
        assertFalse(checkbox.isComplete(ALICE));
    }

    @Test
    void unknownQuestUnknownIndexAndWrongTaskTypeHaveDefinedResults() {
        quests.get(QUEST).getTasks().add(TASK + 1, new TaskScoreboard());
        assertEquals(CheckboxStatus.UNKNOWN_TASK, click(ALICE_TOKEN, 1, PREREQUISITE, TASK).status());
        assertEquals(CheckboxStatus.UNKNOWN_TASK, click(ALICE_TOKEN, 2, QUEST, TASK + 2).status());
        assertEquals(CheckboxStatus.NOT_CLICKABLE, click(ALICE_TOKEN, 3, QUEST, TASK + 1).status());
        assertFalse(checkbox.isComplete(ALICE));
    }

    @Test
    void unavailableProgressRejectsTheClickWithoutChangingTheTask() {
        progress = null;
        assertEquals(CheckboxStatus.UNAVAILABLE, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        assertFalse(checkbox.isComplete(ALICE));
    }

    @Test
    void invalidCheckboxBodyCannotSupplyAPlayerSelector() {
        CheckboxClick click = new CheckboxClick(QUEST, TASK);
        byte[] frame = StandardChannelTransportPackets.click(ALICE_TOKEN, 1, click).toVanilla().data;
        var original = CheckboxClickCodec.encode(click);
        byte[] originalBody = BoundedNbtWireCodec.encode(original, TEST_NBT_LIMITS);
        original.setString("uuid", BOB.toString());
        byte[] body = BoundedNbtWireCodec.encode(original, TEST_NBT_LIMITS);
        int header = frame.length - originalBody.length;
        byte[] forged = Arrays.copyOf(frame, header + body.length);
        System.arraycopy(body, 0, forged, header, body.length);
        deliver(PacketReader.serverReaders, CHECKBOX_CHANNEL, forged);

        assertEquals(List.of(new ClickReply(ALICE_TOKEN, 1, CheckboxStatus.INVALID_REQUEST)), replies);
        assertFalse(checkbox.isComplete(ALICE));
        assertFalse(checkbox.isComplete(BOB));
    }

    @Test
    void preCommitFailureRollsBackAndTheSameRequestCanRetry() throws IOException {
        Path file = world.resolve(QuestProgressPersistence.pathFor(ALICE));
        Files.createDirectories(file);
        assertEquals(CheckboxStatus.SAVE_FAILED, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        assertFalse(checkbox.isComplete(ALICE));
        assertEquals(1, reports.size());
        Files.delete(file);

        assertEquals(CheckboxStatus.CHECKED, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        assertTrue(checkbox.isComplete(ALICE));
        assertTrue(Files.isRegularFile(file));
    }

    @Test
    void liveScoreboardYieldsOnlyExistingVisibleReadingsForTheNamedPlayer() {
        Scoreboard board = new Scoreboard();
        var displayed = board.func_96535_a("public", ScoreObjectiveCriteria.field_96641_b);
        var hidden = board.func_96535_a("hidden", ScoreObjectiveCriteria.field_96641_b);
        var questScore = board.func_96535_a("quest.reputation.points", ScoreObjectiveCriteria.field_96641_b);
        var otherQuestScore = board.func_96535_a("secretQuest", ScoreObjectiveCriteria.field_96641_b);
        board.func_96530_a(1, displayed);
        board.func_96529_a("Alice", displayed).func_96647_c(-9);
        board.func_96529_a("Bob", displayed).func_96647_c(77);
        board.func_96529_a("Alice", hidden).func_96647_c(500);
        board.func_96529_a("Alice", questScore).func_96647_c(12);
        board.func_96529_a("Alice", otherQuestScore).func_96647_c(889);
        addScoreTask(QUEST, "quest.reputation.points");
        quests.createNew(PREREQUISITE).setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);
        addScoreTask(PREREQUISITE, "secretQuest");

        assertEquals(Map.of("public", -9, "quest.reputation.points", 12),
            StandardChannelServerWiring.visibleScores(board, "Alice", quests, ALICE));
        assertEquals(Map.of("public", 77), StandardChannelServerWiring.visibleScores(board, "Bob", quests, BOB));
        assertEquals(Map.of(), StandardChannelServerWiring.visibleScores(board, "new", quests, ALICE));
        assertEquals(5, board.func_96528_e().size());
    }

    @Test
    void scoreRefreshThroughRicReplacesStaleRowsAndChunksWithoutExceedingThePlatformLimit() {
        var expected = new HashMap<String, Integer>();
        for (int i = 0; i <= StandardChannelTransportPackets.MAX_SCORE_ENTRIES; i++) {
            expected.put("界".repeat(16 - Integer.toString(i).length()) + i, i);
        }
        scores = expected;
        receive(StandardChannelTransportPackets.scoreRequest(ALICE_TOKEN));
        assertEquals(2, snapshots.size());
        assertEquals(ALICE_TOKEN, snapshots.get(0).token());
        assertFalse(snapshots.get(0).payload().merge());
        assertTrue(snapshots.get(1).payload().merge());
        assertTrue(scorePacketSizes.stream().allMatch(size -> size <= PacketLimits.MAX_ENVELOPE_BYTES));
        var display = new ScoreboardBQ();
        snapshots.forEach(snapshot -> assertTrue(display.apply(snapshot.payload())));
        assertEquals(expected, display.view());

        scores = Map.of();
        receive(StandardChannelTransportPackets.scoreRequest(ALICE_TOKEN));
        assertTrue(display.apply(snapshots.get(2).payload()));
        assertEquals(Map.of(), display.view());
    }

    @Test
    void scoreRequestsRejectForeignTokensAndWrongDirectionBeforeCapturing() {
        receive(StandardChannelTransportPackets.scoreRequest(BOB_TOKEN));
        receive(StandardChannelTransportPackets.scoreSnapshot(ALICE_TOKEN, ScoreSyncPayload.of(List.of(), false)));
        receive(StandardChannelTransportPackets.clickReply(ALICE_TOKEN, 3, CheckboxStatus.CHECKED));
        deliver(PacketReader.serverReaders, SCORE_CHANNEL, null);
        var oversized = Arrays.copyOf(StandardChannelTransportPackets.scoreRequest(ALICE_TOKEN).toVanilla().data, 128);
        deliver(PacketReader.serverReaders, SCORE_CHANNEL, oversized);

        assertEquals(0, scoreCaptures);
        assertEquals(List.of(), snapshots);
        assertEquals(List.of(), replies);
        assertFalse(checkbox.isComplete(ALICE));
    }

    @Test
    void scorePackingCountsWireBytesAndKeepsRepresentableObjectives() {
        // One row adds 107 NBT bytes and the transport envelope adds 18.
        // NUL, é, €, and the emoji take 2, 2, 3, and 6 modified UTF-8 bytes.
        String atLimit = "\0é€😀" + "a".repeat(PacketLimits.MAX_ENVELOPE_BYTES - 125 - 13);
        String wide = "界".repeat(8_000);
        scores = Map.of(atLimit, 1, wide, 2, "界".repeat(11_000), 3);
        receive(StandardChannelTransportPackets.scoreRequest(ALICE_TOKEN));

        assertEquals(List.of(PacketLimits.MAX_ENVELOPE_BYTES, 24_125), scorePacketSizes);
        assertEquals(2, snapshots.size());
        var view = new ScoreboardBQ();
        snapshots.forEach(snapshot -> assertTrue(view.apply(snapshot.payload())));
        assertEquals(Map.of(atLimit, 1, wide, 2), view.view());
        assertEquals(List.of(new Report("alice", "score_sync objective name exceeds payload limit", 0)), reports);
    }

    @Test
    void bothChannelsLimitRequestsAndTheirRejectionLogsSharePlayerAndGlobalBudgets() {
        wiring = wiring(1, 2, 1, 2);
        receive(StandardChannelTransportPackets.scoreRequest(ALICE_TOKEN));
        receive(StandardChannelTransportPackets.scoreRequest(ALICE_TOKEN));
        assertEquals(1, scoreCaptures);
        assertEquals(CheckboxStatus.UNKNOWN_TASK, click(ALICE_TOKEN, 1, PREREQUISITE, TASK).status());
        assertEquals(CheckboxStatus.RATE_LIMITED, click(ALICE_TOKEN, 2, QUEST, TASK).status());
        assertFalse(checkbox.isComplete(ALICE));

        sender = bob;
        assertEquals(CheckboxStatus.FORBIDDEN, click(ALICE_TOKEN, 1, QUEST, TASK).status());
        receive(StandardChannelTransportPackets.scoreRequest(BOB_TOKEN));
        assertEquals(2, scoreCaptures);
        sender = connection("carol", new UUID(0, 3), new UUID(1, 3));
        receive(StandardChannelTransportPackets.scoreRequest(sender.token()));
        assertEquals(2, scoreCaptures);
        assertEquals(CheckboxStatus.RATE_LIMITED, click(sender.token(), 1, QUEST, TASK).status());
        assertEquals(List.of(new Report("alice", "score_sync RATE_LIMITED", 0),
            new Report("bob", "task_checkbox FORBIDDEN", 0)), reports);

        now += 1_000;
        sender = alice;
        receive(StandardChannelTransportPackets.scoreRequest(ALICE_TOKEN));
        assertEquals(3, scoreCaptures);
        assertEquals(CheckboxStatus.CHECKED, click(ALICE_TOKEN, 2, QUEST, TASK).status());
        receive(StandardChannelTransportPackets.scoreRequest(ALICE_TOKEN));
        assertEquals(new Report("alice", "score_sync RATE_LIMITED", 4), reports.get(2));
    }

    @Test
    void editModeAllowsLockedHiddenAndClaimedCheckboxesWithoutResettingClaimed() {
        var synced = new ArrayList<QuestEventBridge.Changes>();
        var events = new QuestEventBridge(quests, null, progress, synced::add, () -> 500L);
        var editWiring = wiring(20, 40, 20, 40, true);

        // 1. Locked incomplete quest -> CHECKED, task complete, quest complete & synced.
        var lockedQuest = quests.get(QUEST);
        lockedQuest.setRequirements(List.of(PREREQUISITE));
        quests.createNew(PREREQUISITE);
        assertEquals(CheckboxStatus.CHECKED, clickDirect(editWiring, alice, ALICE_TOKEN, 1, QUEST, TASK, events).status());
        assertTrue(checkbox.isComplete(ALICE));
        assertTrue(lockedQuest.isComplete(ALICE));
        assertEquals(1, synced.size());
        assertTrue(synced.get(0).players().get(ALICE).contains(QUEST));
        assertTrue(synced.get(0).completedQuests().get(ALICE).contains(QUEST));

        // 2. Hidden quest with incomplete checkbox -> CHECKED.
        UUID hiddenId = new UUID(2, 3);
        var hiddenCheckbox = new TaskCheckbox();
        var hiddenQuest = quests.createNew(hiddenId);
        hiddenQuest.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.HIDDEN);
        hiddenQuest.getTasks().add(TASK, hiddenCheckbox);
        assertEquals(CheckboxStatus.CHECKED, clickDirect(editWiring, alice, ALICE_TOKEN, 2, hiddenId, TASK, events).status());
        assertTrue(hiddenCheckbox.isComplete(ALICE));
        assertTrue(hiddenQuest.isComplete(ALICE));

        // 3. Already-completed & already-claimed quest with incomplete checkbox -> CHECKED, claimed stays true.
        UUID claimedId = new UUID(2, 4);
        var claimedCheckbox = new TaskCheckbox();
        QuestInstance claimedQuest = (QuestInstance) quests.createNew(claimedId);
        claimedQuest.getTasks().add(TASK, claimedCheckbox);
        claimedQuest.getRewards().add(0, new RewardXP());
        NBTTagCompound info = new NBTTagCompound();
        info.setBoolean("claimed", true);
        info.setLong("timestamp", 123L);
        claimedQuest.setCompletionInfo(ALICE, info);
        assertEquals(CheckboxStatus.CHECKED, clickDirect(editWiring, alice, ALICE_TOKEN, 3, claimedId, TASK, events).status());
        assertTrue(claimedCheckbox.isComplete(ALICE));
        assertTrue(claimedQuest.hasClaimed(ALICE));
        assertTrue(claimedQuest.getCompletionInfo(ALICE).getBoolean("claimed"),
            "EDIT_MODE checkbox click must not reset claimed on an already-claimed quest");
        assertEquals(123L, claimedQuest.getCompletionInfo(ALICE).getLong("timestamp"));
    }

    @Test
    void normalModeAllowsLockedProgressCheckboxWithoutCompletingLockedQuest() {
        var synced = new ArrayList<QuestEventBridge.Changes>();
        var events = new QuestEventBridge(quests, null, progress, synced::add, () -> 500L);
        var quest = quests.get(QUEST);
        quest.setRequirements(List.of(PREREQUISITE));
        quests.createNew(PREREQUISITE);
        quest.setProperty(NativeProps.LOCKED_PROGRESS, true);

        assertEquals(CheckboxStatus.CHECKED, clickDirect(wiring, alice, ALICE_TOKEN, 1, QUEST, TASK, events).status());
        assertTrue(checkbox.isComplete(ALICE));
        assertFalse(quest.isComplete(ALICE));
        assertEquals(1, synced.size());
        assertTrue(synced.get(0).completedQuests().isEmpty());
    }

    @Test
    void normalModeAllowsRepeatableUnclaimedQuestWithIncompleteCheckbox() {
        var synced = new ArrayList<QuestEventBridge.Changes>();
        var events = new QuestEventBridge(quests, null, progress, synced::add, () -> 500L);
        var quest = (QuestInstance) quests.get(QUEST);
        quest.setProperty(NativeProps.REPEAT_TIME, 100);
        quest.getRewards().add(0, new RewardXP());
        quest.setComplete(ALICE, 1L);

        assertEquals(CheckboxStatus.CHECKED, clickDirect(wiring, alice, ALICE_TOKEN, 1, QUEST, TASK, events).status());
        assertTrue(checkbox.isComplete(ALICE));
        assertTrue(quest.isComplete(ALICE));
        assertEquals(500L, quest.getCompletionInfo(ALICE).getLong("timestamp"));

        // Claimed repeatable quest with incomplete checkbox -> NOT_CLICKABLE in normal mode.
        quest.resetUser(ALICE, false);
        NBTTagCompound claimed = new NBTTagCompound();
        claimed.setBoolean("claimed", true);
        claimed.setLong("timestamp", 500L);
        quest.setCompletionInfo(ALICE, claimed);
        assertEquals(CheckboxStatus.NOT_CLICKABLE, clickDirect(wiring, alice, ALICE_TOKEN, 2, QUEST, TASK, events).status());
        assertFalse(checkbox.isComplete(ALICE));

        // After soft reset (claimed=false, timestamp=0) -> CHECKED again in normal mode.
        quest.resetUser(ALICE, false);
        assertEquals(CheckboxStatus.CHECKED, clickDirect(wiring, alice, ALICE_TOKEN, 3, QUEST, TASK, events).status());
        assertTrue(checkbox.isComplete(ALICE));
    }

    private void addScoreTask(UUID quest, String name) {
        var task = new TaskScoreboard();
        task.scoreName = name;
        quests.get(quest).getTasks().add(TASK + 1, task);
    }

    private StandardChannelServerWiring wiring(int scorePer, int scoreGlobal, int clickPer, int clickGlobal) {
        return new StandardChannelServerWiring(() -> now, new RejectionThrottle(100, scorePer, scoreGlobal, 16),
            new RejectionThrottle(100, clickPer, clickGlobal, 16), new RejectionThrottle(1_000, 1, 2, 16),
            (player, reason, suppressed, failure) -> reports.add(new Report(player, reason, suppressed)));
    }

    private StandardChannelServerWiring wiring(int scorePer, int scoreGlobal, int clickPer, int clickGlobal,
                                               boolean editMode) {
        return new StandardChannelServerWiring(() -> now, new RejectionThrottle(100, scorePer, scoreGlobal, 16),
            new RejectionThrottle(100, clickPer, clickGlobal, 16), new RejectionThrottle(1_000, 1, 2, 16),
            (player, reason, suppressed, failure) -> reports.add(new Report(player, reason, suppressed)),
            () -> editMode);
    }

    private ClickReply clickDirect(StandardChannelServerWiring target, Connection conn, UUID token, long requestId,
                                   UUID quest, int task, QuestEventBridge events) {
        int before = replies.size();
        var req = new StandardChannelTransportPackets.ClickRequest(token, requestId, new CheckboxClick(quest, task));
        target.handleClick(conn, req, quests, progress, this::sendToClient, events);
        assertEquals(before + 1, replies.size());
        return replies.get(before);
    }

    private Connection connection(String name, UUID id, UUID token) {
        return new Connection(name, token, operations.openSession(name, new PlayerIdentity(id, name)));
    }

    private ClickReply click(UUID token, long requestId, UUID quest, int task) {
        int before = replies.size();
        receive(StandardChannelTransportPackets.click(token, requestId, new CheckboxClick(quest, task)));
        assertEquals(before + 1, replies.size());
        return replies.get(before);
    }

    private void receive(Packet packet) {
        var vanilla = packet.toVanilla();
        deliver(PacketReader.serverReaders, vanilla.channel, vanilla.data);
    }

    private void sendToClient(Packet packet) {
        var vanilla = packet.toVanilla();
        if (SCORE_CHANNEL.equals(vanilla.channel)) scorePacketSizes.add(vanilla.data.length);
        deliver(PacketReader.clientReaders, vanilla.channel, vanilla.data);
    }

    private static void deliver(Map<String, PacketSupplier> readers, String channel, byte[] bytes) {
        var buffer = bytes == null ? null : PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(bytes)));
        readers.get(channel).readPacket(buffer).apply(null);
    }

    private static void restore(Map<String, PacketSupplier> readers, Map<String, PacketSupplier> previous) {
        previous.forEach((channel, reader) -> {
            if (reader == null) readers.remove(channel);
            else readers.put(channel, reader);
        });
    }

    private static List<String> wiringCalls(Class<?> type) throws IOException {
        var calls = new ArrayList<String>();
        try (var bytes = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String descriptor,
                                                 String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name,
                                                    String descriptor, boolean isInterface) {
                            if (owner.equals(Type.getInternalName(StandardChannelServerWiring.class))) {
                                calls.add(method + ":" + name);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return calls;
    }

    private record Report(String player, String reason, long suppressed) {}
}
