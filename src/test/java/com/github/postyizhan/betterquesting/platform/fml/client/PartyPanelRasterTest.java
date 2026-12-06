package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasTextCommand;
import com.github.postyizhan.betterquesting.client.gui.PartyPanel;
import com.github.postyizhan.betterquesting.client.gui.PartyPanel.InvitationAction;
import com.github.postyizhan.betterquesting.client.gui.PartyPanel.Roster;
import com.github.postyizhan.betterquesting.network.party.InviteSyncMessage;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Request;
import com.github.postyizhan.betterquesting.network.party.InviteSyncTransportPackets.Status;
import com.github.postyizhan.betterquesting.network.party.PartySyncRequest;
import com.github.postyizhan.betterquesting.network.party.PartySyncSnapshot;
import com.github.postyizhan.betterquesting.network.party.PartySyncTransportPackets;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import moddedmite.rustedironcore.network.PacketReader;
import org.junit.jupiter.api.Test;

class PartyPanelRasterTest {
    private static final int WIDTH = 380;
    private static final int HEIGHT = 240;
    private static final CanvasRect PANEL = PartyPanel.bounds(WIDTH, HEIGHT);
    private static final CanvasRect ROWS = PartyPanel.rosterBounds(PANEL);
    private static final CanvasRect TOAST = PartyPanel.invitationBounds(WIDTH);
    private static final int PARTY = 17;
    private static final UUID LEADER = new UUID(0, 1);
    private static final UUID MEMBER = new UUID(0, 2);
    private static final UUID ADMIN = new UUID(0, 3);
    private static final String KEY = "betterquesting.gui.party.";

    @Test
    void drawsEachMemberWithLeaderFirstAndShowsOnlineAndRewardStates() throws Exception {
        var ui = new Fixture(MEMBER);
        ui.party.setStatus(ADMIN, EnumPartyStatus.ADMIN);
        ui.party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        ui.party.getProperties().setProperty(PartyInstance.SHARE_REWARDS, true);
        ui.snapshot(1);
        ui.render();

        assertEquals(List.of("Zulu", "Alpha", "Bravo"), ui.rowNames());
        assertEquals(0xFFFFFFFF, ui.raster.pixel(ROWS.x(), ROWS.y() + 4));
        assertEquals(0xFFFFFFFF, ui.raster.pixel(ROWS.x(), ROWS.y() + 22));
        assertEquals(0xFFFFFFFF, ui.raster.pixel(ROWS.x(), ROWS.y() + 40));
        assertEquals(List.of("Leader", "Member", "Member"), ui.rowTexts("Leader", "Member"));
        assertEquals(List.of("Online", "Online", "Offline"), ui.rowTexts("Online", "Offline"));
        assertTrue(ui.has("Reward sharing on"));
        assertTrue(ui.has("Progress sharing unavailable"));
    }

    @Test
    void nonLeaderKeepsKickAndTransferPixelsAsPanelBackground() throws Exception {
        var owner = new Fixture(LEADER);
        owner.party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        owner.snapshot(1);
        owner.render();

        int kickX = ROWS.x() + ROWS.width() - 107;
        int transferX = kickX + 42;
        int y = ROWS.y() + 20;
        assertEquals(BQTheme.DEFAULT.disabledColor(), owner.raster.pixel(kickX, y));
        assertEquals(BQTheme.DEFAULT.disabledColor(), owner.raster.pixel(transferX, y));

        var member = new Fixture(MEMBER);
        member.party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        member.snapshot(1);
        member.render();
        int background = BQTheme.DEFAULT.contentBackground();
        assertEquals(background, member.raster.pixel(ROWS.x(), y));
        assertEquals(background, member.raster.pixel(kickX, y));
        assertEquals(background, member.raster.pixel(transferX, y));
        assertFalse(member.has("Kick"));
        assertFalse(member.has("Transfer"));
    }

    @Test
    void acceptedInviteRefreshesRosterOnlyAfterOperationResultAndSnapshot() throws Exception {
        var ui = new Fixture(MEMBER);
        InviteSyncMessage inbox = ui.postInvite(60_000);
        ui.snapshot(1);
        ui.render();
        assertTrue(ui.has("You are not in a party."));
        assertTrue(ui.has("Create party"));
        assertEquals(List.of(), ui.rowNames());
        assertEquals(0, ui.raster.pixel(TOAST.x(), TOAST.y()));

        ui.push(1, Status.INBOX, inbox);
        ui.render();
        assertEquals(BQTheme.DEFAULT.accentColor(), ui.raster.pixel(TOAST.x(), TOAST.y()));
        assertTrue(ui.has("Invitation from party #17"));
        assertTrue(ui.has("Accept") && ui.has("Decline") && ui.has("Ignore"));
        assertEquals(InvitationAction.ACCEPT, PartyPanel.invitationAction(TOAST, TOAST.x() + 6, TOAST.y() + 21));
        assertTrue(ui.invites.answer(ui.invites.notification(), true));
        assertEquals(List.of(Request.ack(1), Request.accept(1, PARTY)), ui.decodedInviteRequests());
        assertEquals(KEY + "invite.waiting", ui.invites.answerStatus());
        assertEquals(1, ui.invites.inbox().size());
        assertNull(ui.roster());

        ui.nanos.set(PartySyncClientWiring.REFRESH_INTERVAL_NANOS);
        ui.sync.refreshWhenReady(false);
        assertEquals(1, ui.partyRequests.size());

        int before = ui.party.getMembers().size();
        assertEquals(PartyInvitations.Status.PENDING, ui.parties.invitations().consumeInvite(MEMBER, PARTY));
        ui.party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        ui.push(2, Status.ACCEPTED, InviteSyncMessage.revoked(PARTY));
        ui.sync.refreshWhenReady(false);
        assertEquals(1, ui.partyRequests.size(), "a delivery ID does not acknowledge the operation");

        ui.result(1, Status.ACCEPTED);
        ui.sync.refreshWhenReady(false);
        assertEquals(2, ui.partyRequests.size());
        assertEquals(PartySyncTransportPackets.CHANNEL, ui.partyRequests.get(1).getChannel());
        assertNull(ui.roster(), "the operation result does not populate the roster");
        ui.snapshot(2);
        ui.render();
        assertEquals(before + 1, ui.roster().members().size());
        assertEquals(List.of("Zulu", "Alpha"), ui.rowNames());
        assertEquals(0, ui.raster.pixel(TOAST.x(), TOAST.y()));
        assertTrue(ui.has("Invitation accepted."));
    }

    @Test
    void declinedInviteDisappearsAndSameDeadlineCannotOpenItAgain() throws Exception {
        var ui = new Fixture(MEMBER);
        InviteSyncMessage inbox = ui.postInvite(60_000);
        ui.snapshot(1);
        ui.push(1, Status.INBOX, inbox);
        ui.render();
        assertEquals(BQTheme.DEFAULT.accentColor(), ui.raster.pixel(TOAST.x(), TOAST.y()));
        assertEquals(InvitationAction.DECLINE, PartyPanel.invitationAction(TOAST, TOAST.x() + 70, TOAST.y() + 21));
        assertTrue(ui.invites.answer(ui.invites.notification(), false));
        ui.push(2, Status.DECLINED, InviteSyncMessage.revoked(PARTY));
        ui.result(1, Status.DECLINED);
        ui.push(3, Status.INBOX, inbox);
        ui.render();

        assertEquals(List.of(Request.ack(1), Request.decline(1, PARTY), Request.ack(2), Request.ack(3)),
            ui.decodedInviteRequests());
        assertNull(ui.invites.notification());
        assertEquals(0, ui.raster.pixel(TOAST.x(), TOAST.y()));
        assertTrue(ui.has("Invitation declined."));
        assertNull(ui.roster());
        ui.nanos.set(PartySyncClientWiring.REFRESH_INTERVAL_NANOS);
        ui.sync.refreshWhenReady(false);
        assertEquals(1, ui.partyRequests.size());
    }

    @Test
    void repeatedPushDoesNotRestartTenSecondTimerAndIgnoreSendsNoResponse() throws Exception {
        var ui = new Fixture(MEMBER);
        var inbox = ui.postInvite(60_000);
        ui.push(1, Status.INBOX, inbox);
        var first = ui.invites.notification();
        long deadline = InviteSyncClientWiring.NOTICE_DURATION_NANOS;
        ui.nanos.set(deadline - 1);
        ui.push(2, Status.INBOX, inbox);
        assertEquals(first, ui.invites.notification());
        ui.nanos.set(deadline);
        assertNull(ui.invites.notification());
        ui.push(3, Status.INBOX, inbox);
        assertNull(ui.invites.notification());
        assertEquals(Map.of(PARTY, first.expiryMillis()), ui.invites.inbox());

        var next = ui.postInvite(61_000);
        ui.push(4, Status.INBOX, next);
        var second = ui.invites.notification();
        assertNotEquals(first, second);
        assertEquals(InvitationAction.IGNORE, PartyPanel.invitationAction(TOAST, TOAST.x() + 136, TOAST.y() + 21));
        ui.invites.dismiss(second);
        ui.push(5, Status.INBOX, next);
        assertNull(ui.invites.notification());
        assertEquals(Map.of(PARTY, second.expiryMillis()), ui.invites.inbox());
        assertEquals(List.of(Request.ack(1), Request.ack(2), Request.ack(3), Request.ack(4), Request.ack(5)),
            ui.decodedInviteRequests());
    }

    @Test
    void evictionSnapshotImmediatelyClearsRosterAndRendersEmptyState() throws Exception {
        var ui = new Fixture(MEMBER);
        ui.party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        ui.snapshot(1);
        ui.render();
        assertEquals(List.of("Zulu", "Alpha"), ui.rowNames());
        assertTrue(ui.has("Reward sharing off"));

        ui.party.kickUser(MEMBER);
        ui.nanos.set(PartySyncClientWiring.REFRESH_INTERVAL_NANOS);
        ui.sync.refreshWhenReady(true);
        assertEquals(2, ui.roster().members().size(), "only a received snapshot changes the client roster");
        ui.snapshot(2);
        ui.render();
        assertNull(ui.roster());
        assertTrue(ui.has("You are not in a party."));
        assertTrue(ui.has("Create party"));
        assertFalse(ui.has("Alpha") || ui.has("Zulu"));
        assertEquals(ui.raster.pixel(ROWS.x() + 30, ROWS.y() + 4), ui.raster.pixel(ROWS.x(), ROWS.y() + 4));
    }

    @Test
    void invitationFailureShowsLocalizedReasonAndDisconnectClearsView() throws Exception {
        var ui = new Fixture(MEMBER);
        ui.push(1, Status.INBOX, ui.postInvite(60_000));
        var invitation = ui.invites.notification();
        assertTrue(ui.invites.answer(invitation, true));
        ui.result(1, Status.ALREADY_IN_PARTY);
        ui.render();
        assertTrue(ui.has("Leave your current party before joining another."));

        ui.invites.close(ui.connection);
        ui.sync.close(ui.connection);
        ui.push(2, Status.INBOX, ui.postInvite(61_000));
        assertNull(ui.invites.notification());
        assertNull(ui.invites.answerStatus());
        assertFalse(ui.invites.answer(invitation, true));
        assertNull(ui.roster());
    }

    private static final class Fixture {
        private final Object connection = new Object();
        private final AtomicLong nanos = new AtomicLong();
        private final List<Packet> partyRequests = new ArrayList<>();
        private final List<Packet> inviteRequests = new ArrayList<>();
        private final PartySyncClientWiring sync = new PartySyncClientWiring(nanos::get, partyRequests::add);
        private final InviteSyncClientWiring invites =
            new InviteSyncClientWiring(inviteRequests::add, nanos::get, owner -> {
                assertEquals(connection, owner);
                sync.scheduleRefresh();
            });
        private final PartyManager parties = new PartyManager(() -> 20L);
        private final SoftwareCanvasDrawTarget raster = new SoftwareCanvasDrawTarget(WIDTH, HEIGHT);
        private final Properties lang = new Properties();
        private final PartyPanel panel = new PartyPanel(raster, key -> lang.getProperty(key, key));
        private final UUID viewer;
        private final IParty party;

        Fixture(UUID viewer) throws Exception {
            this.viewer = viewer;
            try (var stream = getClass().getResourceAsStream("/assets/betterquesting/lang/en_US.lang");
                 var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                lang.load(reader);
            }
            party = parties.createNew(PARTY);
            party.setStatus(LEADER, EnumPartyStatus.OWNER);
            party.getProperties().setProperty(NativeProps.NAME, "Miners");
            invites.login(connection);
            sync.login(connection, false);
        }

        Roster roster() {
            return sync.roster(viewer, Map.of(LEADER, "Zulu", MEMBER, "Alpha"), id -> ADMIN.equals(id) ? "Bravo" : null);
        }

        void snapshot(long id) {
            sync.accept(connection, new PartySyncTransportPackets.Reply(id,
                PartySyncSnapshot.capture(parties, null, viewer, PartySyncRequest.everything())));
        }

        InviteSyncMessage postInvite(long duration) {
            assertTrue(parties.invitations().postInvite(viewer, PARTY, duration,
                (id, player) -> PartyInvitations.Membership.of(party.getStatus(player))));
            return InviteSyncMessage.inbox(parties.invitations().writeActiveInbox(viewer));
        }

        void push(long id, Status status, InviteSyncMessage update) {
            invites.receive(connection, viewer, new InviteSyncTransportPackets.Reply(id, status, update));
        }

        void result(long id, Status status) {
            invites.receive(connection, viewer, new InviteSyncTransportPackets.Reply(id, status, null));
        }

        List<Request> decodedInviteRequests() {
            var requests = new ArrayList<Request>();
            String channel = InviteSyncTransportPackets.CHANNEL.toString();
            var saved = PacketReader.serverReaders.get(channel);
            try {
                InviteSyncTransportPackets.registerServer((player, request) -> requests.add(request),
                    player -> { throw new AssertionError("Malformed invitation command"); });
                for (Packet packet : inviteRequests) {
                    var vanilla = packet.toVanilla();
                    assertEquals(channel, vanilla.channel);
                    PacketReader.serverReaders.get(channel)
                        .readPacket(PacketByteBuf.in(new DataInputStream(new ByteArrayInputStream(vanilla.data))))
                        .apply(null);
                }
            } finally {
                if (saved == null) PacketReader.serverReaders.remove(channel);
                else PacketReader.serverReaders.put(channel, saved);
            }
            return requests;
        }

        void render() {
            raster.clear();
            var invitation = invites.notification();
            panel.draw(PANEL, roster(), 0, sync.panelStatus(), invites.answerStatus());
            if (invitation != null) {
                panel.drawInvitation(TOAST, lang.getProperty(KEY + "invite.for_id").formatted(invitation.partyId()),
                    null, -1, -1);
            }
        }

        List<String> rowNames() {
            return raster.textCommands().stream()
                .filter(text -> text.x() == ROWS.x() && ROWS.contains(text.x(), text.y()))
                .map(CanvasTextCommand::text).toList();
        }

        List<String> rowTexts(String... texts) {
            var expected = List.of(texts);
            return raster.textCommands().stream().filter(text -> ROWS.contains(text.x(), text.y()))
                .map(CanvasTextCommand::text).filter(expected::contains).toList();
        }

        boolean has(String label) {
            return raster.textCommands().stream().anyMatch(text -> text.text().equals(label));
        }
    }
}
