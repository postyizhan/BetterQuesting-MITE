package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.core.identity.DeterministicPlayerIdentityService;
import com.github.postyizhan.betterquesting.network.PacketLimits;
import com.github.postyizhan.betterquesting.network.operation.MutationProtocol;
import com.github.postyizhan.betterquesting.network.operation.OperationDeduplicator;
import com.github.postyizhan.betterquesting.network.party.InviteSyncMessage;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Reply;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.platform.fml.InviteSyncServerWiring.Connection;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import moddedmite.rustedironcore.network.PacketSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InviteSyncServerWiringTest {
    private static final String CHANNEL = "betterquesting:invite_sync";
    private static final int PARTY = 17;
    private static final long DURATION = 2_000L;

    private final AtomicLong millis = new AtomicLong(100_000L);
    private final PartyManager parties = new PartyManager(millis::get);
    private final OperationDeduplicator operations = new OperationDeduplicator(MutationProtocol.DEDUPLICATION_LIMITS);
    private final InviteSyncServerWiring wiring = new InviteSyncServerWiring(System::nanoTime);
    private final Map<String, Connection> online = new HashMap<>();
    private final ArrayDeque<Reply> decoded = new ArrayDeque<>();
    private final Endpoint owner = connect("Owner");
    private final Endpoint invitee = connect("Invitee");
    private final Endpoint outsider = connect("Outsider");
    private Connection sending;
    private PacketSupplier oldServerReader;
    private PacketSupplier oldClientReader;
    private boolean enabled = true;
    private int malformed;

    @BeforeEach
    void registerReaders() {
        parties.createNew(PARTY).setStatus(owner.id(), EnumPartyStatus.OWNER);
        oldServerReader = PacketReader.serverReaders.get(CHANNEL);
        oldClientReader = PacketReader.clientReaders.get(CHANNEL);
        InviteSyncTransportPackets.registerServer((ignored, request) -> wiring.handle(sending, request, parties,
            enabled, false, username -> online.get(username.toLowerCase(Locale.ROOT)), "blocked"::equalsIgnoreCase),
            ignored -> malformed++);
        InviteSyncTransportPackets.registerClient((ignored, reply) -> decoded.add(reply));
    }

    @AfterEach
    void restoreReaders() {
        restore(PacketReader.serverReaders, oldServerReader);
        restore(PacketReader.clientReaders, oldClientReader);
        operations.close();
    }

    @Test
    void productionRegistersTheServerReader() {
        PacketReader.serverReaders.remove(CHANNEL);
        InviteSyncServerWiring.registerReader();
        assertNotNull(PacketReader.serverReaders.get(CHANNEL));
    }

    @Test
    void postPushesOnlyTheRecipientsInboxAndOnlyThatConnectionCanAck() {
        assertTrue(parties.invitations().postInvite(outsider.id(), PARTY, DURATION,
            (partyId, playerId) -> PartyInvitations.Membership.of(null)));

        send(owner, Request.post(1, PARTY, "iNvItEe", DURATION));
        assertEquals(Status.SENT, next(owner).status());
        Reply push = next(invitee);
        assertEquals(Status.INBOX, push.status());
        assertTrue(outsider.packets().isEmpty());
        assertEquals(1, push.update().inbox().tagCount());
        var remote = new PartyInvitations(millis::get);
        remote.readFromNBT(push.update().inbox(), false);
        var expected = List.of(new PartyInvitations.Invite(invitee.id(), PARTY, 102_000L));
        assertEquals(expected, parties.invitations().invitesFor(invitee.id()));
        assertEquals(expected, remote.invitesFor(invitee.id()));
        assertTrue(remote.invitesFor(outsider.id()).isEmpty());

        send(outsider, Request.ack(push.id()));
        assertEquals(Status.UNKNOWN_DELIVERY, next(outsider).status());
        send(invitee, Request.ack(push.id()));
        assertEquals(new Reply(push.id(), Status.ACKNOWLEDGED, null), next(invitee));
        assertNull(parties.getParty(invitee.id()));
        assertEquals(expected, parties.invitations().invitesFor(invitee.id()));
    }

    @Test
    void offlineTargetGetsNoBookEntryAndSenderGetsAnExplicitResult() {
        online.remove("invitee");

        send(owner, Request.post(1, PARTY, "Invitee", DURATION));

        assertAll(
            () -> assertEquals(Status.OFFLINE, next(owner).status()),
            () -> assertEquals(List.of(), parties.invitations().invitesFor(invitee.id())),
            () -> assertTrue(invitee.packets().isEmpty())
        );
    }

    @Test
    void checksRolesTeamMembershipBlockListAndServerSettingsBeforePosting() {
        parties.getValue(PARTY).setStatus(outsider.id(), EnumPartyStatus.MEMBER);
        var blocked = connect("Blocked");

        send(outsider, Request.post(1, PARTY, "Invitee", DURATION));
        assertEquals(Status.FORBIDDEN, next(outsider).status());
        send(owner, Request.post(1, PARTY, "Outsider", DURATION));
        assertEquals(Status.ALREADY_IN_PARTY, next(owner).status());
        send(owner, Request.post(2, PARTY, "Owner", DURATION));
        assertEquals(Status.ALREADY_IN_PARTY, next(owner).status());
        send(owner, Request.post(3, PARTY, "Blocked", DURATION));
        assertEquals(Status.BLOCKED, next(owner).status());
        send(owner, Request.post(4, PARTY + 1, "Invitee", DURATION));
        assertEquals(Status.NO_PARTY, next(owner).status());
        send(owner, Request.post(5, PARTY, "Invitee", Long.MAX_VALUE));
        assertEquals(Status.INVALID, next(owner).status());
        enabled = false;
        send(owner, Request.post(6, PARTY, "Invitee", DURATION));
        assertEquals(Status.DISABLED, next(owner).status());
        assertTrue(invitee.packets().isEmpty());
        assertTrue(blocked.packets().isEmpty());
        assertTrue(parties.invitations().invitesFor(invitee.id()).isEmpty());
    }

    @Test
    void declineAndAcceptHaveDistinctResultsAndOnlyAcceptanceJoinsTheParty() {
        post(1);
        send(outsider, Request.accept(1, PARTY));
        assertEquals(Status.NO_INVITE, next(outsider).status());

        send(invitee, Request.decline(1, PARTY));
        assertRevoked(Status.DECLINED, next(invitee));
        assertEquals(Status.DECLINED, next(invitee).status());
        assertNull(parties.getParty(invitee.id()));
        assertTrue(parties.invitations().invitesFor(invitee.id()).isEmpty());

        post(2);
        int beforeAccept = parties.getValue(PARTY).getMembers().size();
        send(invitee, Request.accept(2, PARTY));
        assertRevoked(Status.ACCEPTED, next(invitee));
        assertEquals(Status.ACCEPTED, next(invitee).status());
        assertEquals(PARTY, parties.getParty(invitee.id()).getID());
        assertEquals(EnumPartyStatus.MEMBER, parties.getValue(PARTY).getStatus(invitee.id()));
        assertEquals(beforeAccept + 1, parties.getValue(PARTY).getMembers().size());
        assertTrue(parties.invitations().invitesFor(invitee.id()).isEmpty());
    }

    @Test
    void acceptAtDeadlineReturnsExpiredWithoutJoining() {
        post(1);
        millis.addAndGet(DURATION);

        send(invitee, Request.accept(1, PARTY));

        assertRevoked(Status.EXPIRED, next(invitee));
        assertEquals(Status.EXPIRED, next(invitee).status());
        assertNull(parties.getParty(invitee.id()));
        assertTrue(parties.invitations().invitesFor(invitee.id()).isEmpty());
    }

    @Test
    void sweepPushesAnExpiryResultAndLateDeclineStillReportsExpired() {
        post(1);
        millis.addAndGet(DURATION - 1);
        wiring.expire(parties.invitations(), id -> invitee.connection());
        assertTrue(invitee.packets().isEmpty());

        millis.incrementAndGet();
        wiring.expire(parties.invitations(), id -> id.equals(invitee.id()) ? invitee.connection() : null);
        assertTrue(parties.invitations().invitesFor(invitee.id()).isEmpty());
        assertRevoked(Status.EXPIRED, next(invitee));
        assertTrue(owner.packets().isEmpty());
        assertTrue(outsider.packets().isEmpty());

        send(invitee, Request.decline(1, PARTY));
        assertEquals(Status.EXPIRED, next(invitee).status());
    }

    @Test
    void cannotAcceptWhileAlreadyOnAnotherPartyAndCanStillDecline() {
        post(1);
        parties.createNew(PARTY + 1).setStatus(invitee.id(), EnumPartyStatus.OWNER);

        send(invitee, Request.accept(1, PARTY));
        assertEquals(Status.ALREADY_IN_PARTY, next(invitee).status());
        assertEquals(PartyInvitations.Status.PENDING, parties.invitations().statusOf(invitee.id(), PARTY));
        send(invitee, Request.decline(2, PARTY));
        assertRevoked(Status.DECLINED, next(invitee));
        assertEquals(Status.DECLINED, next(invitee).status());
        assertEquals(PARTY + 1, parties.getParty(invitee.id()).getID());
    }

    @Test
    void operationReplayDoesNotRefreshTheDeadlineOrPushAgain() {
        post(1);
        millis.incrementAndGet();
        send(owner, Request.post(1, PARTY, "Invitee", DURATION));

        assertEquals(Status.SENT, next(owner).status());
        assertTrue(invitee.packets().isEmpty());
        assertEquals(102_000L, parties.invitations().invitesFor(invitee.id()).get(0).expiryMillis());
        send(owner, Request.decline(1, PARTY));
        assertEquals(Status.OPERATION_REJECTED, next(owner).status());
    }

    @Test
    void inboxAtTheWireLimitIsDeliverableAndOneMoreInviteIsRefused() {
        var book = parties.invitations();
        int limit = InviteSyncTransportPackets.MAX_INBOX_ENTRIES;
        for (int id = 100; id < 100 + limit; id++) {
            assertTrue(book.postInvite(invitee.id(), id, DURATION,
                (partyId, playerId) -> PartyInvitations.Membership.of(null)));
        }
        send(owner, Request.post(1, PARTY, "Invitee", DURATION));
        assertEquals(Status.INBOX_FULL, next(owner).status());
        assertTrue(invitee.packets().isEmpty());
        assertEquals(PartyInvitations.Status.MISSING, book.statusOf(invitee.id(), PARTY));

        book.revokeInvites(invitee.id(), 100);
        send(owner, Request.post(2, PARTY, "Invitee", DURATION));
        assertEquals(Status.SENT, next(owner).status());
        Reply push = next(invitee);
        assertEquals(Status.INBOX, push.status());
        var snapshot = new PartyInvitations(millis::get);
        snapshot.readFromNBT(push.update().inbox(), false);
        assertEquals(limit, snapshot.invitesFor(invitee.id()).size());
        assertEquals(PartyInvitations.Status.PENDING, snapshot.statusOf(invitee.id(), PARTY));
    }

    @Test
    void disconnectDropsUnacknowledgedDeliveryButKeepsTheWorldInvite() {
        send(owner, Request.post(1, PARTY, "Invitee", DURATION));
        Reply push = next(invitee);

        wiring.disconnect(invitee.connection().handler());
        send(invitee, Request.ack(push.id()));

        assertEquals(Status.UNKNOWN_DELIVERY, next(invitee).status());
        assertEquals(PartyInvitations.Status.PENDING, parties.invitations().statusOf(invitee.id(), PARTY));
    }

    @Test
    void readersRejectWrongDirectionTrailingBytesAndOversizedFrames() {
        var valid = InviteSyncTransportPackets.request(Request.post(1, PARTY, "Invitee", DURATION)).toVanilla();
        var reply = InviteSyncTransportPackets.result(1, Status.SENT).toVanilla();
        deliver(PacketReader.clientReaders, valid.data);
        deliver(PacketReader.serverReaders, reply.data);
        deliver(PacketReader.serverReaders, java.util.Arrays.copyOf(valid.data, valid.data.length + 1));
        deliver(PacketReader.serverReaders, new byte[0]);
        deliver(PacketReader.serverReaders, new byte[PacketLimits.MAX_ENVELOPE_BYTES + 1]);

        assertEquals(4, malformed);
        assertTrue(decoded.isEmpty());
        assertTrue(parties.invitations().invitesFor(invitee.id()).isEmpty());
    }

    private void post(long operation) {
        send(owner, Request.post(operation, PARTY, "Invitee", DURATION));
        assertEquals(Status.SENT, next(owner).status());
        assertEquals(Status.INBOX, next(invitee).status());
    }

    private static void assertRevoked(Status status, Reply reply) {
        assertEquals(status, reply.status());
        assertEquals(InviteSyncMessage.Kind.REVOKED, reply.update().kind());
        assertArrayEquals(new int[]{PARTY}, reply.update().revokedPartyIds());
    }

    private Endpoint connect(String username) {
        var identity = new DeterministicPlayerIdentityService().resolveUsername(username).identity().orElseThrow();
        var packets = new ArrayDeque<Packet>();
        var connection = new Connection(new Object(), operations.openSession(username, identity), packets::add);
        online.put(identity.normalizedUsername(), connection);
        return new Endpoint(connection, packets);
    }

    private void send(Endpoint endpoint, Request request) {
        sending = endpoint.connection();
        var packet = InviteSyncTransportPackets.request(request).toVanilla();
        assertEquals(CHANNEL, packet.channel);
        deliver(PacketReader.serverReaders, packet.data);
    }

    private Reply next(Endpoint endpoint) {
        var packet = endpoint.packets().remove().toVanilla();
        assertEquals(CHANNEL, packet.channel);
        assertTrue(packet.data.length <= PacketLimits.MAX_ENVELOPE_BYTES);
        deliver(PacketReader.clientReaders, packet.data);
        return decoded.remove();
    }

    private static void deliver(Map<String, PacketSupplier> readers, byte[] bytes) {
        readers.get(CHANNEL).readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(bytes))))
            .apply(null);
    }

    private static void restore(Map<String, PacketSupplier> readers, PacketSupplier previous) {
        if (previous == null) readers.remove(CHANNEL);
        else readers.put(CHANNEL, previous);
    }

    private record Endpoint(Connection connection, ArrayDeque<Packet> packets) {
        UUID id() { return connection.playerId(); }
    }
}
