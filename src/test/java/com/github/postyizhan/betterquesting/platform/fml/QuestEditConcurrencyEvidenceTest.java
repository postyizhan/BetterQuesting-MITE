package com.github.postyizhan.betterquesting.platform.fml;

import static com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status.READY;
import static com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status.SAVED;
import static com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status.STALE;
import static com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status.TREE_READY;
import static com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status.TREE_SAVED;
import static com.github.postyizhan.betterquesting.platform.fml.ConcurrentEvidenceRequests.ROUNDS;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.core.storage.DirectoryWorldStorage;
import com.github.postyizhan.betterquesting.core.storage.json.JsonDocumentStore.Outcome;
import com.github.postyizhan.betterquesting.network.operation.MutationCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.operation.RejectionThrottle;
import com.github.postyizhan.betterquesting.network.operation.ThrottledRejectionReporter;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLine;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.IntFunction;
import moddedmite.rustedironcore.network.Packet;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.io.TempDir;

/** Concurrency evidence for the server edit handler and the on-disk definition transaction. */
class QuestEditConcurrencyEvidenceTest {
    private static final UUID QUEST = new UUID(0, 1);
    private static final UUID LINE = new UUID(0, 10);
    private static final Snapshot INITIAL = new Snapshot(0, "Initial title", "Initial description");

    @TempDir Path directory;

    private final OperationDeduplicator operations = new OperationDeduplicator(MutationProtocol.DEDUPLICATION_LIMITS);
    private final Editor alice = editor(1, "alice");
    private final Editor bob = editor(2, "bob");
    private final QuestEditServerWiring handler = new QuestEditServerWiring(System::nanoTime,
        new RejectionThrottle(ThrottledRejectionReporter.DEFAULT_WINDOW_NANOS,
            ThrottledRejectionReporter.DEFAULT_MAX_PER_WINDOW,
            ThrottledRejectionReporter.DEFAULT_MAX_GLOBAL_PER_WINDOW,
            ThrottledRejectionReporter.DEFAULT_MAX_TRACKED_KEYS));

    @RepeatedTest(value = ROUNDS, name = RepeatedTest.LONG_DISPLAY_NAME)
    void simultaneousFieldEditsSaveOneWholeDraftAndTheLoserCanRetry(RepetitionInfo repetition) throws Exception {
        saveInitialDefinitions(List.of(QUEST));
        var live = openDatabase(Outcome.LOADED).lifecycle();
        Result aliceRead = inspectFields(live, alice, "inspect-before");
        Result bobRead = inspectFields(live, bob, "inspect-before");
        assertEquals(new Result(READY, INITIAL), aliceRead);
        assertEquals(aliceRead, bobRead);

        var aliceDraft = new Snapshot(1, "Alice title", "Alice description\nSecond line A");
        var bobDraft = new Snapshot(1, "Bob title", "Bob description\nSecond line B");
        List<Result> replies = submitTogether(live, caller -> caller == 0
            ? new PendingEdit(alice, fieldsPacket(alice, "save", aliceRead.snapshot().revision(), aliceDraft))
            : new PendingEdit(bob, fieldsPacket(bob, "save", bobRead.snapshot().revision(), bobDraft)));
        var saved = openDatabase(Outcome.LOADED).lifecycle().editSnapshot(QUEST);
        System.out.printf("fields round=%d replies=%s stored=%s%n", repetition.getCurrentRepetition(), replies, saved);

        assertEquals(1, replies.stream().filter(reply -> reply.status() == SAVED).count(), replies::toString);
        assertEquals(1, replies.stream().filter(reply -> reply.status() == STALE).count(), replies::toString);
        boolean aliceWon = replies.get(0).status() == SAVED;
        Snapshot winner = aliceWon ? aliceDraft : bobDraft;
        Editor loser = aliceWon ? bob : alice;
        Snapshot losingDraft = aliceWon ? bobDraft : aliceDraft;
        assertEquals(new Result(SAVED, winner), replies.get(aliceWon ? 0 : 1));
        assertEquals(winner, saved);

        Result refreshed = inspectFields(live, loser, "inspect-after-conflict");
        assertEquals(new Result(READY, winner), refreshed);
        Result retry = handle(live, loser, fieldsPacket(loser, "retry", refreshed.snapshot().revision(), losingDraft));
        var afterRetry = openDatabase(Outcome.LOADED).lifecycle().editSnapshot(QUEST);
        System.out.printf("fields round=%d retry=%s stored=%s%n", repetition.getCurrentRepetition(), retry, afterRetry);
        var retried = new Snapshot(2, losingDraft.title(), losingDraft.description());
        assertEquals(new Result(SAVED, retried), retry);
        assertEquals(retried, afterRetry);
    }

    @RepeatedTest(value = ROUNDS, name = RepeatedTest.LONG_DISPLAY_NAME)
    void simultaneousSortsSaveOneCompleteOrder(RepetitionInfo repetition) throws Exception {
        UUID b = new UUID(0, 2);
        UUID c = new UUID(0, 3);
        UUID d = new UUID(0, 4);
        UUID e = new UUID(0, 5);
        var initialOrder = List.of(QUEST, b, c, d, e);
        var aliceOrder = List.of(c, e, b, QUEST, d);
        var bobOrder = List.of(d, QUEST, e, b, c);
        saveInitialDefinitions(initialOrder);
        var live = openDatabase(Outcome.LOADED).lifecycle();
        Result aliceRead = inspectOrder(live, alice);
        Result bobRead = inspectOrder(live, bob);
        assertEquals(TREE_READY, aliceRead.status());
        assertEquals(0, aliceRead.tree().revision());
        assertEquals(initialOrder, aliceRead.tree().order());
        assertEquals(aliceRead, bobRead);

        List<Result> replies = submitTogether(live, caller -> caller == 0
            ? new PendingEdit(alice, sortPacket(alice, aliceRead.tree().revision(), aliceOrder))
            : new PendingEdit(bob, sortPacket(bob, bobRead.tree().revision(), bobOrder)));
        var saved = openDatabase(Outcome.LOADED).lifecycle().editTreeSnapshot(LINE);
        System.out.printf("sort round=%d replies=%s stored=%s%n", repetition.getCurrentRepetition(), replies, saved.order());

        assertEquals(1, replies.stream().filter(reply -> reply.status() == TREE_SAVED).count(), replies::toString);
        boolean aliceWon = replies.get(0).status() == TREE_SAVED;
        assertEquals(Result.treeSaved(1), replies.get(aliceWon ? 0 : 1));
        assertEquals(Result.treeRejected(Reason.STALE_REVISION), replies.get(aliceWon ? 1 : 0));
        assertEquals(1, saved.revision());
        assertEquals(aliceWon ? aliceOrder : bobOrder, saved.order());
    }

    private void saveInitialDefinitions(List<UUID> order) throws IOException {
        var database = openDatabase(Outcome.ABSENT);
        var line = (QuestLine) database.lines().createNew(LINE);
        for (UUID id : order) {
            var quest = database.quests().createNew(id);
            quest.setProperty(NativeProps.NAME, INITIAL.title());
            quest.setProperty(NativeProps.DESC, INITIAL.description());
            line.createNew(id);
        }
        line.setQuestOrder(order);
        database.lifecycle().onWorldSave();
        new DirectoryWorldStorage(directory).writeAtomically(QuestDatabaseLifecycle.EDITORS_PATH,
            out -> out.write((alice.id() + "\n" + bob.id() + "\n").getBytes(StandardCharsets.UTF_8)));
    }

    private Database openDatabase(Outcome expected) throws IOException {
        var quests = new QuestDatabase();
        var lines = new QuestLineDatabase();
        var lifecycle = new QuestDatabaseLifecycle(new DirectoryWorldStorage(directory), quests, lines, "concurrency-evidence");
        assertEquals(expected, lifecycle.onServerStarted());
        return new Database(quests, lines, lifecycle);
    }

    private Result inspectFields(QuestDatabaseLifecycle live, Editor editor, String operation) {
        return handle(live, editor, QuestEditRequest.inspectPacket(editor.token(), operation, QUEST));
    }

    private static Packet fieldsPacket(Editor editor, String operation, long revision, Snapshot draft) {
        var edit = new QuestEditRequest(revision, QuestEditPayload.editText(QUEST, draft.title(), draft.description()));
        return edit.guiPacket(editor.token(), operation).orElseThrow();
    }

    private Result inspectOrder(QuestDatabaseLifecycle live, Editor editor) {
        return handle(live, editor, QuestEditRequest.inspectTreePacket(editor.token(), "inspect-order", LINE));
    }

    private static Packet sortPacket(Editor editor, long revision, List<UUID> order) {
        var sort = new QuestEditPayload(Action.SORT, List.of(), order, false, LINE);
        return new QuestEditRequest(revision, sort).treePacket(editor.token(), "sort").orElseThrow();
    }

    private Result handle(QuestDatabaseLifecycle live, Editor editor, Packet packet) {
        var request = MutationCodec.decodeRequest(packet.toVanilla().data).orElseThrow();
        return handler.handle(request, live.isQuestEditor(editor.id()), editor.session(), editor.token(), live).result();
    }

    private Editor editor(long number, String username) {
        var id = new UUID(1, number);
        var session = operations.openSession(username, new PlayerIdentity(id, username));
        return new Editor(id, new UUID(2, number), session);
    }

    private List<Result> submitTogether(QuestDatabaseLifecycle live, IntFunction<PendingEdit> request) throws Exception {
        var replies = new HashMap<Editor, Result>();
        // The MITE server tick drains all queued requests on its owning thread.
        for (var pending : ConcurrentEvidenceRequests.arriveTogether(2, request)) {
            replies.put(pending.editor(), handle(live, pending.editor(), pending.packet()));
        }
        return List.of(replies.get(alice), replies.get(bob));
    }

    private record PendingEdit(Editor editor, Packet packet) {}

    private record Database(QuestDatabase quests, QuestLineDatabase lines, QuestDatabaseLifecycle lifecycle) {}

    private record Editor(UUID id, UUID token, OperationDeduplicator.Session session) {}
}
