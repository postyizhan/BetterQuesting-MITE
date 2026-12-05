package com.github.postyizhan.betterquesting.network.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply.Status;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations.Membership;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.junit.jupiter.api.Test;

class PartySyncSnapshotTest {
    private static final UUID VIEWER = new UUID(1, 1);
    private static final UUID TEAMMATE = new UUID(1, 2);
    private static final UUID OUTSIDER = new UUID(1, 3);
    private static final UUID INVITING_OWNER = new UUID(1, 4);

    @Test
    void snapshotFiltersMembersInvitesAndProgressByViewer() {
        PartyManager parties = new PartyManager();
        var own = parties.createNew(1);
        own.setStatus(VIEWER, EnumPartyStatus.OWNER);
        own.setStatus(TEAMMATE, EnumPartyStatus.MEMBER);
        parties.createNew(2).setStatus(OUTSIDER, EnumPartyStatus.OWNER);
        var inviting = parties.createNew(3);
        inviting.setStatus(INVITING_OWNER, EnumPartyStatus.OWNER);
        inviting.getProperties().setProperty(NativeProps.NAME, "Inviting party");
        assertTrue(parties.invitations().postInvite(VIEWER, 3, Long.MAX_VALUE,
            (party, player) -> Membership.of(null)));
        assertTrue(parties.invitations().postInvite(OUTSIDER, 1, Long.MAX_VALUE,
            (party, player) -> Membership.of(null)));

        QuestDatabase quests = new QuestDatabase();
        var shared = quests.createNew(new UUID(2, 1));
        shared.setComplete(TEAMMATE, 20);
        shared.setComplete(VIEWER, 21);
        var unrelated = quests.createNew(new UUID(2, 2));
        unrelated.setProperty(NativeProps.GLOBAL, true);
        unrelated.setComplete(OUTSIDER, 22);

        var reply = PartySyncSnapshot.capture(parties, quests, VIEWER, PartySyncRequest.everything());

        assertEquals(Status.SNAPSHOT, reply.status());
        assertFalse(reply.payload().merge());
        assertEquals(List.of(1, 3), ids(reply));
        var ownConfig = reply.payload().entries().get(0).config();
        Set<String> members = new HashSet<>();
        NBTTagList list = ownConfig.getTagList("members");
        for (int i = 0; i < list.tagCount(); i++) {
            members.add(NbtCompat.getCompoundAt(list, i).getString("uuid"));
        }
        assertEquals(Set.of(VIEWER.toString(), TEAMMATE.toString()), members);
        assertEquals(1, ownConfig.getInteger(PartySyncSnapshot.COMPLETED_QUESTS));
        assertFalse(ownConfig.hasKey(PartySyncSnapshot.INVITE_EXPIRY));
        var preview = reply.payload().entries().get(1).config();
        assertEquals("Inviting party", preview.getString("name"));
        assertEquals(Long.MAX_VALUE, preview.getLong(PartySyncSnapshot.INVITE_EXPIRY));
        assertFalse(preview.hasKey("members"));
        assertFalse(preview.hasKey(PartySyncSnapshot.COMPLETED_QUESTS));
        assertEquals(1, parties.invitations().invitesFor(VIEWER).size());
    }

    @Test
    void emptySelectionAndNoVisiblePartyHaveDifferentOutcomes() {
        PartyManager parties = new PartyManager();
        parties.createNew(4);
        var noParty = PartySyncSnapshot.capture(parties, null, VIEWER, PartySyncRequest.everything());
        assertEquals(Status.NO_PARTY, noParty.status());
        assertFalse(noParty.payload().merge());
        assertTrue(noParty.payload().entries().isEmpty());

        var empty = PartySyncSnapshot.capture(parties, null, VIEWER, PartySyncRequest.restrictedTo());
        assertEquals(Status.EMPTY_SELECTION, empty.status());
        assertTrue(empty.payload().merge());
        assertTrue(empty.payload().entries().isEmpty());
    }

    @Test
    void ungroupedPlayerCanSeeTheirLiveInvites() {
        PartyManager parties = new PartyManager();
        parties.createNew(4).setStatus(OUTSIDER, EnumPartyStatus.OWNER);
        assertTrue(parties.invitations().postInvite(VIEWER, 4, Long.MAX_VALUE,
            (party, player) -> Membership.of(null)));

        var reply = PartySyncSnapshot.capture(parties, null, VIEWER, PartySyncRequest.everything());
        assertEquals(Status.NO_PARTY, reply.status());
        assertEquals(List.of(4), ids(reply));
        assertFalse(reply.payload().entries().get(0).config().hasKey("members"));
        parties.reset();
        assertTrue(parties.invitations().invitesFor(VIEWER).isEmpty());
    }

    @Test
    void expiredEmptyMissingAndPrivateSelectionsHaveTheSameStaleReply() {
        PartyManager parties = new PartyManager();
        parties.createNew(1).setStatus(VIEWER, EnumPartyStatus.OWNER);
        parties.createNew(2).setStatus(OUTSIDER, EnumPartyStatus.OWNER);
        parties.createNew(3);
        parties.createNew(4).setStatus(INVITING_OWNER, EnumPartyStatus.OWNER);
        NBTTagCompound player = new NBTTagCompound();
        player.setString("uuid", VIEWER.toString());
        NBTTagCompound invite = new NBTTagCompound();
        invite.setInteger("partyID", 4);
        invite.setLong("expiry", 0L);
        NBTTagList inbox = new NBTTagList();
        inbox.appendTag(invite);
        player.setTag("invites", inbox);
        NBTTagList book = new NBTTagList();
        book.appendTag(player);
        parties.invitations().readFromNBT(book, false);

        var reply = PartySyncSnapshot.capture(parties, null, VIEWER,
            PartySyncRequest.restrictedTo(2, 3, 4, 99, 1, 1));

        assertEquals(Status.STALE_SELECTION, reply.status());
        assertTrue(reply.payload().merge());
        assertEquals(List.of(1), ids(reply));
        assertFalse(reply.payload().entries().get(0).config().hasKey(PartySyncSnapshot.COMPLETED_QUESTS));
        assertEquals(1, parties.invitations().invitesFor(VIEWER).size());
    }

    private static List<Integer> ids(PartySyncReply reply) {
        return reply.payload().entries().stream().map(PartySyncEntry::partyId).toList();
    }
}
