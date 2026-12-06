package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.operation.MutationCodec;
import com.github.postyizhan.betterquesting.network.operation.MutationRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import org.junit.jupiter.api.Test;

class QuestEditClientWiringTest {
    private static final UUID TOKEN = new UUID(1, 1);
    private static final UUID OTHER_TOKEN = new UUID(2, 2);
    private static final UUID QUEST = new UUID(3, 3);

    private final List<Packet> packets = new ArrayList<>();
    private final List<Result> results = new ArrayList<>();
    private final List<UUID> refreshed = new ArrayList<>();
    private UUID loginToken;
    private long now;
    private boolean treeSupported;
    private boolean linesSupported;
    private boolean lineDetailsSupported;
    private final QuestEditClientWiring wiring = new QuestEditClientWiring(() -> loginToken, () -> now,
        packets::add, refreshed::add, () -> treeSupported, () -> linesSupported, () -> lineDetailsSupported);

    @Test
    void permissionWaitsForLoginAndOnlyAppliesToTheMatchingTokenAndOperation() {
        wiring.requestAccess();
        assertTrue(packets.isEmpty());
        assertFalse(wiring.allowed());
        loginToken = TOKEN;
        wiring.tick();
        MutationRequest sent = lastRequest();
        assertEquals(QuestEditRequest.INSPECT_OPERATION_TYPE, sent.operationType());
        assertEquals(0, sent.payload().length);
        var allowed = new Result(Status.ALLOWED);

        wiring.receive(new QuestEditReply(OTHER_TOKEN, sent.operationId(), allowed));
        wiring.receive(new QuestEditReply(TOKEN, "other-operation", allowed));
        assertFalse(wiring.allowed());
        wiring.receive(new QuestEditReply(TOKEN, sent.operationId(), allowed));
        assertTrue(wiring.allowed());

        loginToken = OTHER_TOKEN;
        assertFalse(wiring.allowed());
        wiring.save(1, QuestEditPayload.editText(QUEST, "Changed", null), results::add);
        assertEquals(List.of(new Result(Status.DENIED)), results);
        assertEquals(1, packets.size());
    }

    @Test
    void timeoutAndCloseReleaseTheCallbackAndLateRepliesNeverRefresh() {
        loginToken = TOKEN;
        wiring.requestAccess();
        wiring.receive(new QuestEditReply(TOKEN, lastRequest().operationId(), new Result(Status.ALLOWED)));
        var patch = QuestEditPayload.editText(QUEST, "Change", null);
        wiring.save(1, patch, results::add);
        MutationRequest timedOut = lastRequest();
        now += Duration.ofSeconds(11).toNanos();
        wiring.tick();
        var failed = new Result(Status.FAILED);
        var saved = new Result(Status.SAVED, new Snapshot(2, "Change", "Description"));
        assertEquals(List.of(failed), results);

        wiring.save(1, patch, results::add);
        MutationRequest closed = lastRequest();
        wiring.receive(new QuestEditReply(TOKEN, timedOut.operationId(), saved));
        assertEquals(List.of(failed), results);
        wiring.close();
        wiring.receive(new QuestEditReply(TOKEN, closed.operationId(), saved));
        assertEquals(List.of(failed, failed), results);
        assertFalse(wiring.allowed());
        assertTrue(refreshed.isEmpty());
    }

    @Test
    void fragmentedLegacyUnicodeRoundTripsThroughRicAndRejectsTruncatedOrWrongDirectionFrames() {
        allowEditing();
        wiring.inspect(QUEST, results::add);
        var ready = new Result(Status.READY, new Snapshot(42, "题".repeat(128), "描述".repeat(8192)));
        var frames = replyFrames(ready);
        assertEquals(2, frames.size());
        assertTrue(frames.stream().allMatch(frame -> frame.length <= PacketLimits.MAX_ENVELOPE_BYTES));

        byte[] first = frames.get(0);
        deliver(Arrays.copyOf(first, first.length + 1), Arrays.copyOf(first, first.length - 1),
            new byte[PacketLimits.MAX_ENVELOPE_BYTES + 1], packets.get(packets.size() - 1).toVanilla().data);
        deliver(frames.get(1));
        assertTrue(results.isEmpty());
        deliver(first);
        assertEquals(List.of(ready), results);
    }

    @Test
    void oversizedLegacyTextCanNeverTurnACommittedSaveIntoASendFailure() {
        var snapshot = new Snapshot(42, "题", "字".repeat(22_000));
        allowEditing();
        wiring.inspect(QUEST, results::add);
        deliver(replyFrames(new Result(Status.READY, snapshot)).get(0));
        wiring.save(41, QuestEditPayload.editText(QUEST, "题", null), results::add);
        deliver(replyFrames(new Result(Status.SAVED, snapshot)).get(0));
        assertEquals(List.of(new Result(Status.FAILED), new Result(Status.REFRESH_FAILED)), results);
        assertEquals(List.of(QUEST), refreshed);
    }

    @Test
    void negotiatedTreeRoundTripsAFragmentedSnapshotAndTypedRejection() {
        allowEditing();
        wiring.inspectTree(OTHER_TOKEN, results::add);
        assertEquals(List.of(new Result(Status.DENIED)), results);
        assertEquals(1, packets.size());
        results.clear();
        treeSupported = true;
        wiring.inspectTree(OTHER_TOKEN, results::add);
        assertEquals(QuestEditRequest.TREE_INSPECT_OPERATION_TYPE, lastRequest().operationType());
        var node = new QuestTreeSnapshot.Node("题".repeat(12_000), Map.of(TOKEN, RequirementType.IMPLICIT));
        var graph = new QuestTreeSnapshot(4, OTHER_TOKEN, List.of(QUEST), 1, Map.of(QUEST, node));
        var result = Result.treeReady(graph);
        var frames = replyFrames(result);
        assertEquals(2, frames.size());
        assertTrue(frames.stream().allMatch(frame -> frame.length <= PacketLimits.MAX_ENVELOPE_BYTES));
        deliver(frames.get(1));
        assertTrue(results.isEmpty());
        deliver(frames.get(0));
        assertEquals(List.of(result), results);
        wiring.rememberTree(graph);
        wiring.requestAccess();
        assertEquals(graph, wiring.lastTree(OTHER_TOKEN).orElseThrow());
        deliver(replyFrames(new Result(Status.ALLOWED)).get(0));

        wiring.saveTree(4, QuestEditPayload.editText(QUEST, "Changed", null), results::add);
        var rejection = Result.treeRejected(Reason.STALE_REVISION);
        deliver(replyFrames(rejection).get(0));
        assertEquals(List.of(result, rejection), results);
        assertTrue(refreshed.isEmpty());
        loginToken = OTHER_TOKEN;
        assertTrue(wiring.lastTree(OTHER_TOKEN).isEmpty());
    }

    @Test
    void sequentialTreeAcknowledgementsReleaseTheirAssemblyBudget() {
        treeSupported = true;
        allowEditing();
        var edit = QuestEditPayload.editText(QUEST, "Changed", null);
        for (long revision = 0; revision < 80; revision++) {
            wiring.saveTree(revision, edit, results::add);
            deliver(replyFrames(Result.treeSaved(revision + 1)).get(0));
            assertEquals(Result.treeSaved(revision + 1), results.get((int) revision));
        }
        assertEquals(80, refreshed.size());
    }

    @Test
    void negotiatedChapterCatalogRefreshReplacesTheViewOnlyForTheMatchingConnection() {
        allowEditing();
        wiring.inspectLines(results::add);
        assertEquals(List.of(new Result(Status.DENIED)), results);
        assertEquals(1, packets.size());
        results.clear();

        linesSupported = true;
        var rename = QuestLineEditRequest.rename(6, QUEST, "新章节");
        wiring.saveLine(rename, results::add);
        assertEquals(rename, QuestLineEditRequest.decode(lastRequest()).orElseThrow());
        var saved = Result.lineSaved(7, null);
        deliver(replyFrames(saved).get(0));

        wiring.inspectLines(results::add);
        assertEquals(QuestLineEditRequest.INSPECT_OPERATION_TYPE, lastRequest().operationType());
        List<UUID> members = IntStream.range(0, 3_000).mapToObj(number -> new UUID(0, number)).toList();
        var latest = new QuestLineCatalog(7, List.of(new QuestLineCatalog.Chapter(QUEST, "新章节", members)));
        var ready = Result.lineReady(latest);
        var frames = replyFrames(ready);
        assertEquals(2, frames.size());
        wiring.receive(new QuestEditReply(OTHER_TOKEN, lastRequest().operationId(), ready));
        deliver(frames.get(1));
        assertTrue(wiring.lastLineCatalog().isEmpty());
        deliver(frames.get(0));
        assertEquals(List.of(saved, ready), results);
        assertEquals(latest, wiring.lastLineCatalog().orElseThrow());
        loginToken = OTHER_TOKEN;
        assertTrue(wiring.lastLineCatalog().isEmpty());
    }

    @Test
    void wizardPacketsRequireTheNegotiatedDetailsFeatureAndEncodeTheEmptyIcon() {
        allowEditing();
        linesSupported = true;
        var create = QuestLineEditRequest.create(0L, "Mines", "", 1, "Depths");
        wiring.saveLine(create, results::add);
        assertEquals(List.of(new Result(Status.DENIED)), results);
        assertEquals(1, packets.size());

        lineDetailsSupported = true;
        wiring.saveLine(create, results::add);
        assertEquals(2, packets.size());
        var sent = QuestLineEditRequest.decode(lastRequest()).orElseThrow();
        assertEquals(create, sent);
        assertEquals("", sent.iconId());
        assertEquals("Depths", sent.description());
    }

    private void allowEditing() {
        loginToken = TOKEN;
        wiring.requestAccess();
        deliver(replyFrames(new Result(Status.ALLOWED)).get(0));
        assertTrue(wiring.allowed());
    }

    private List<byte[]> replyFrames(Result result) {
        return new QuestEditReply(TOKEN, lastRequest().operationId(), result).packets().stream()
            .map(packet -> packet.toVanilla().data).toList();
    }

    private void deliver(byte[]... frames) {
        String channel = QuestEditRequest.CHANNEL.toString();
        var previous = PacketReader.clientReaders.remove(channel);
        try {
            QuestEditReply.registerClient((player, fragment) -> wiring.receive(fragment));
            for (byte[] frame : frames) {
                PacketReader.clientReaders.get(channel).readPacket(PacketByteBuf.in(
                    new DataInputStream(new ByteArrayInputStream(frame)))).apply(null);
            }
        } finally {
            if (previous == null) PacketReader.clientReaders.remove(channel);
            else PacketReader.clientReaders.put(channel, previous);
        }
    }

    private MutationRequest lastRequest() {
        return MutationCodec.decodeRequest(packets.get(packets.size() - 1).toVanilla().data).orElseThrow();
    }
}
