package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.party.PartySyncEntry;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply.Status;
import com.github.postyizhan.betterquesting.network.party.PartySyncRequest;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;

class PartySyncServerWiringTest {
    private static final String CHANNEL = "betterquesting:party_sync";
    private static final UUID VIEWER = new UUID(0L, 1L);

    @Test
    void productionRegistersTheServerReader() {
        var previous = PacketReader.serverReaders.remove(CHANNEL);
        try {
            PartySyncServerWiring.registerReader();
            assertNotNull(PacketReader.serverReaders.get(CHANNEL));
        } finally {
            restore(PacketReader.serverReaders, previous);
        }
    }

    @Test
    void registeredReadersCarryFilteredSnapshotsAndExplicitOutcomes() {
        var parties = new PartyManager();
        parties.createNew(1).setStatus(VIEWER, EnumPartyStatus.OWNER);
        parties.createNew(2).setStatus(new UUID(0L, 2L), EnumPartyStatus.OWNER);
        parties.createNew(3);
        var replies = new ArrayList<Reply>();
        var serverReaderBefore = PacketReader.serverReaders.get(CHANNEL);
        var clientReaderBefore = PacketReader.clientReaders.get(CHANNEL);
        try {
            PartySyncTransportPackets.registerClient((player, reply) -> replies.add(reply));
            PartySyncTransportPackets.registerServer((player, request) -> deliver(PacketReader.clientReaders,
                PartySyncServerWiring.respond(request, VIEWER, parties, new QuestDatabase())));
            Packet full = PartySyncTransportPackets.request(1, PartySyncRequest.everything());
            deliver(PacketReader.serverReaders, full);
            deliver(PacketReader.serverReaders, PartySyncTransportPackets.request(2, PartySyncRequest.restrictedTo()));
            deliver(PacketReader.serverReaders, PartySyncTransportPackets.request(3, PartySyncRequest.restrictedTo(2, 3, 99)));

            parties.removeID(1);
            deliver(PacketReader.serverReaders, PartySyncTransportPackets.request(4, PartySyncRequest.everything()));
            deliver(PacketReader.clientReaders, full); // Wrong direction.
            deliver(PacketReader.serverReaders,
                PartySyncTransportPackets.reply(5, PartySyncReply.empty(Status.NO_PARTY, PartySyncRequest.everything())));
            byte[] requestData = full.toVanilla().data;
            deliver(PacketReader.serverReaders, Arrays.copyOf(requestData, requestData.length + 1));
            deliver(PacketReader.serverReaders, new byte[0]);
            deliver(PacketReader.clientReaders, new byte[PacketLimits.MAX_ENVELOPE_BYTES + 1]);

            assertEquals(List.of(1L, 2L, 3L, 4L), replies.stream().map(Reply::id).toList());
            assertEquals(List.of(Status.SNAPSHOT, Status.EMPTY_SELECTION, Status.STALE_SELECTION, Status.NO_PARTY),
                replies.stream().map(reply -> reply.result().status()).toList());
            assertEquals(List.of(1), replies.get(0).result().payload().entries().stream()
                .map(PartySyncEntry::partyId).toList());
            assertTrue(replies.get(2).result().payload().merge());
            assertTrue(replies.get(2).result().payload().entries().isEmpty());
            assertFalse(replies.get(3).result().payload().merge());
            assertTrue(replies.get(3).result().payload().entries().isEmpty());
        } finally {
            restore(PacketReader.serverReaders, serverReaderBefore);
            restore(PacketReader.clientReaders, clientReaderBefore);
        }
    }

    @Test
    void wireReplyCarriesPersonalCountsTeamUnionAndRoster() {
        var parties = new PartyManager();
        var party = parties.createNew(1);
        var teammate = new UUID(0, 2);
        var inactive = new UUID(0, 3);
        var outsider = new UUID(0, 4);
        party.setStatus(VIEWER, EnumPartyStatus.OWNER);
        party.setStatus(teammate, EnumPartyStatus.MEMBER);
        party.setStatus(inactive, EnumPartyStatus.MEMBER);
        party.getProperties().setProperty(PartyInstance.SHARE_REWARDS, true);

        var quests = new QuestDatabase();
        var overlap = quests.createNew(new UUID(1, 1));
        overlap.setComplete(VIEWER, 20);
        overlap.setComplete(teammate, 20);
        quests.createNew(new UUID(1, 2)).setComplete(VIEWER, 20);
        var global = quests.createNew(new UUID(1, 3));
        global.setProperty(NativeProps.GLOBAL, true);
        global.setComplete(outsider, 20);

        var request = new PartySyncTransportPackets.Request(1, PartySyncRequest.everything());
        var previous = PacketReader.clientReaders.get(CHANNEL);
        var replies = new ArrayList<Reply>();
        try {
            PartySyncTransportPackets.registerClient((player, reply) -> replies.add(reply));
            deliver(PacketReader.clientReaders, PartySyncServerWiring.respond(request, VIEWER, parties, quests));
        } finally {
            restore(PacketReader.clientReaders, previous);
        }

        assertEquals(1, replies.size());
        var reply = replies.get(0).result();
        assertEquals(Status.SNAPSHOT, reply.status());
        var config = reply.payload().entries().get(0).config();
        assertEquals(2, config.getInteger("completedQuests"));
        assertEquals(10, NbtCompat.getTagId(config, "memberCompletedQuests"));
        var counts = config.getCompoundTag("memberCompletedQuests");
        assertEquals(Set.of(VIEWER.toString(), teammate.toString(), inactive.toString()),
            Set.copyOf(NbtCompat.sortedKeys(counts)));
        assertEquals(2, counts.getInteger(VIEWER.toString()));
        assertEquals(1, counts.getInteger(teammate.toString()));
        assertEquals(3, NbtCompat.getTagId(counts, inactive.toString()));
        assertEquals(0, counts.getInteger(inactive.toString()));

        var roster = new PartyInstance();
        roster.readFromNBT(config);
        assertEquals(Set.of(VIEWER, teammate, inactive), Set.copyOf(roster.getMembers()));
        assertEquals(EnumPartyStatus.OWNER, roster.getStatus(VIEWER));
        assertTrue(roster.getProperties().getProperty(PartyInstance.SHARE_REWARDS));
    }

    @Test
    void oversizedMemberCountsRejectTheSnapshotAndWarnOnce() {
        var parties = new PartyManager();
        var party = parties.createNew(1);
        party.setStatus(VIEWER, EnumPartyStatus.OWNER);
        for (int i = 2; i <= 257; i++) party.setStatus(new UUID(0, i), EnumPartyStatus.MEMBER);
        var quests = new QuestDatabase();
        quests.createNew(new UUID(1, 1)).setComplete(VIEWER, 20);
        var request = new PartySyncTransportPackets.Request(1, PartySyncRequest.everything());
        var previous = PacketReader.clientReaders.get(CHANNEL);
        var replies = new ArrayList<Reply>();
        var warnings = new ArrayList<String>();
        var logger = (Logger) BetterQuestingMod.LOGGER;
        var capture = new AbstractAppender("party-sync encode warnings", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                if (event.getLevel() == Level.WARN) warnings.add(event.getMessage().getFormattedMessage());
            }
        };
        capture.start();
        logger.addAppender(capture);
        try {
            PartySyncTransportPackets.registerClient((player, reply) -> replies.add(reply));
            deliver(PacketReader.clientReaders, PartySyncServerWiring.respond(request, VIEWER, parties, quests));
        } finally {
            logger.removeAppender(capture);
            capture.stop();
            restore(PacketReader.clientReaders, previous);
        }

        assertEquals(1, replies.size());
        var reply = replies.get(0);
        assertEquals(1, reply.id());
        assertEquals(Status.TOO_LARGE, reply.result().status());
        assertTrue(reply.result().payload().entries().isEmpty());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("MAX_COMPOUND_ENTRIES"));
    }

    @Test
    void unavailableAndOversizedSnapshotsReturnBoundedOutcomes() {
        var parties = new PartyManager();
        var party = parties.createNew(1);
        party.setStatus(VIEWER, EnumPartyStatus.OWNER);
        party.getProperties().setProperty(NativeProps.NAME, "party".repeat(7000));
        var request = new PartySyncTransportPackets.Request(1, PartySyncRequest.everything());
        var previous = PacketReader.clientReaders.get(CHANNEL);
        var replies = new ArrayList<Reply>();
        try {
            PartySyncTransportPackets.registerClient((player, reply) -> replies.add(reply));
            deliver(PacketReader.clientReaders, PartySyncServerWiring.respond(request, VIEWER, null, null));
            deliver(PacketReader.clientReaders, PartySyncServerWiring.respond(request, null, parties, null));
            deliver(PacketReader.clientReaders, PartySyncServerWiring.respond(request, VIEWER, parties, null));
            deliver(PacketReader.clientReaders,
                PartySyncServerWiring.respond(request, VIEWER, parties, new QuestDatabase()));
            assertEquals(List.of(Status.UNAVAILABLE, Status.UNAVAILABLE, Status.UNAVAILABLE, Status.TOO_LARGE),
                replies.stream().map(reply -> reply.result().status()).toList());
            assertTrue(replies.stream().allMatch(reply -> reply.result().payload().entries().isEmpty()));
        } finally {
            restore(PacketReader.clientReaders, previous);
        }
    }

    @Test
    void throttlesOneConnectionAndRestoresItsBudgetAfterTheWindow() {
        var clock = new AtomicLong();
        var wiring = new PartySyncServerWiring(clock::get);
        Object noisy = new Object();
        Object other = new Object();
        assertTrue(wiring.allows(noisy));
        assertTrue(wiring.allows(noisy));
        assertFalse(wiring.allows(noisy));
        assertTrue(wiring.allows(other));
        clock.addAndGet(10_000_000_000L);
        assertTrue(wiring.allows(noisy));
    }

    private static void deliver(Map<String, PacketSupplier> readers, Packet packet) {
        var vanilla = packet.toVanilla();
        assertEquals(CHANNEL, vanilla.channel);
        assertTrue(vanilla.data.length <= PacketLimits.MAX_ENVELOPE_BYTES);
        deliver(readers, vanilla.data);
    }

    private static void deliver(Map<String, PacketSupplier> readers, byte[] data) {
        readers.get(CHANNEL).readPacket(PacketByteBuf.in(
            new DataInputStream(new ByteArrayInputStream(data)))).apply(null);
    }

    private static void restore(Map<String, PacketSupplier> readers, PacketSupplier previous) {
        if (previous == null) readers.remove(CHANNEL);
        else readers.put(CHANNEL, previous);
    }
}
