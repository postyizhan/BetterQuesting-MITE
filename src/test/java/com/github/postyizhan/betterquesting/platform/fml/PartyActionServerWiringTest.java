package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import com.github.postyizhan.betterquesting.network.party.PartyAction;
import com.github.postyizhan.betterquesting.network.party.PartyActionMessage;
import com.github.postyizhan.betterquesting.platform.fml.PartyActionServerWiring.ServerEffects;
import com.github.postyizhan.betterquesting.platform.fml.PartyActionServerWiring.TargetInfo;
import com.github.postyizhan.betterquesting.questing.party.PartyInstance;
import com.github.postyizhan.betterquesting.questing.party.PartyInvitations;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.storage.PropertyContainer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

class PartyActionServerWiringTest {
    private static final UUID OWNER = new UUID(1, 1);
    private static final UUID ADMIN = new UUID(1, 2);
    private static final UUID MEMBER = new UUID(1, 3);
    private static final UUID OUTSIDER = new UUID(1, 4);

    @Test
    void createAndDuplicateCreateBehaveCorrectly() {
        PartyManager parties = new PartyManager();
        RecordingEffects effects = new RecordingEffects();

        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.create("  My Squad  "), OWNER, false, parties,
            u -> null, u -> false, effects));
        var created = parties.getParty(OWNER);
        assertNotNull(created);
        assertEquals("My Squad", created.getValue().getProperties().getProperty(NativeProps.NAME));
        assertEquals(EnumPartyStatus.OWNER, created.getValue().getStatus(OWNER));
        assertEquals(List.of(OWNER), effects.syncTargets);

        effects.clear();
        assertFalse(PartyActionServerWiring.handleMessage(
            PartyActionMessage.create("Second"), OWNER, false, parties,
            u -> null, u -> false, effects));
        assertEquals(1, parties.size());
        assertEquals(List.of(OWNER), effects.syncTargets);
    }

    @Test
    void editWhitelistsPropertiesAndSeparatesOwnerRenameFromAdminShareRewards() {
        PartyManager parties = new PartyManager();
        int id = parties.nextID();
        IParty party = parties.createNew(id);
        party.getProperties().setProperty(NativeProps.NAME, "Orig");
        party.setStatus(OWNER, EnumPartyStatus.OWNER);
        party.setStatus(ADMIN, EnumPartyStatus.ADMIN);
        party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        RecordingEffects effects = new RecordingEffects();

        // Hostile extra key and rename attempted by ADMIN
        PropertyContainer adminEdit = new PropertyContainer();
        adminEdit.setProperty(NativeProps.NAME, "Hacked");
        adminEdit.setProperty(PartyInstance.SHARE_REWARDS, true);
        adminEdit.setProperty(NativeProps.HARDCORE, true);
        NBTTagCompound adminData = adminEdit.writeToNBT(new NBTTagCompound());
        adminData.setString("evilRoot", "bad");

        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.edit(id, adminData), ADMIN, false, parties,
            u -> null, u -> false, effects));
        assertEquals("Orig", party.getProperties().getProperty(NativeProps.NAME));
        assertTrue(party.getProperties().getProperty(PartyInstance.SHARE_REWARDS));
        assertFalse(party.getProperties().hasProperty(NativeProps.HARDCORE));
        assertEquals(3, effects.syncTargets.size());

        // MEMBER cannot edit anything
        effects.clear();
        PropertyContainer memberEdit = new PropertyContainer();
        memberEdit.setProperty(PartyInstance.SHARE_REWARDS, false);
        assertFalse(PartyActionServerWiring.handleMessage(
            PartyActionMessage.edit(id, memberEdit.writeToNBT(new NBTTagCompound())), MEMBER, false, parties,
            u -> null, u -> false, effects));
        assertTrue(party.getProperties().getProperty(PartyInstance.SHARE_REWARDS));
        assertTrue(effects.syncTargets.isEmpty());

        // OWNER can rename
        effects.clear();
        PropertyContainer ownerEdit = new PropertyContainer();
        ownerEdit.setProperty(NativeProps.NAME, "Renamed");
        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.edit(id, ownerEdit.writeToNBT(new NBTTagCompound())), OWNER, false, parties,
            u -> null, u -> false, effects));
        assertEquals("Renamed", party.getProperties().getProperty(NativeProps.NAME));
    }

    @Test
    void deleteRequiresOwnerOrOpAndPurgesInvites() {
        PartyManager parties = new PartyManager();
        int id = parties.nextID();
        IParty party = parties.createNew(id);
        party.setStatus(OWNER, EnumPartyStatus.OWNER);
        party.setStatus(ADMIN, EnumPartyStatus.ADMIN);
        parties.invitations().postInvite(OUTSIDER, id, 60_000L, (p, u) -> null);
        RecordingEffects effects = new RecordingEffects();

        assertFalse(PartyActionServerWiring.handleMessage(
            PartyActionMessage.delete(id), ADMIN, false, parties, u -> null, u -> false, effects));
        assertNotNull(parties.getValue(id));

        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.delete(id), OWNER, false, parties, u -> null, u -> false, effects));
        assertNull(parties.getValue(id));
        assertTrue(parties.invitations().activeInvitesFor(OUTSIDER).isEmpty());
        assertEquals(1, effects.broadcasts.size());
        assertEquals(PartyAction.DELETE, effects.broadcasts.get(0).action());
    }

    @Test
    void inviteAndAcceptRunJoinSequenceAndRespectBans() {
        PartyManager parties = new PartyManager();
        int id = parties.nextID();
        IParty party = parties.createNew(id);
        party.setStatus(OWNER, EnumPartyStatus.OWNER);
        Map<String, TargetInfo> users = new HashMap<>();
        users.put("Outsider", new TargetInfo(OUTSIDER, true, false));
        users.put("BannedUser", new TargetInfo(new UUID(9, 9), true, false));
        users.put("OfflineGuy", new TargetInfo(new UUID(9, 8), false, false));
        RecordingEffects effects = new RecordingEffects();

        assertFalse(PartyActionServerWiring.handleMessage(
            PartyActionMessage.invite(id, "BannedUser", 300_000L), OWNER, false, parties,
            users::get, "BannedUser"::equals, effects));
        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.invite(id, "OfflineGuy", 300_000L), OWNER, false, parties,
            users::get, u -> false, effects));
        assertTrue(effects.inboxPushes.isEmpty());

        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.invite(id, "Outsider", 300_000L), OWNER, false, parties,
            users::get, u -> false, effects));
        assertEquals(List.of(OUTSIDER), effects.inboxPushes);
        assertEquals(List.of(OUTSIDER), effects.syncTargets);

        effects.clear();
        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.acceptInvite(id), OUTSIDER, false, parties,
            users::get, u -> false, effects));
        assertEquals(List.of(OUTSIDER), effects.joinSyncs);
        assertEquals(List.of(OUTSIDER), effects.inboxPushes);
        assertTrue(effects.syncTargets.contains(OWNER));
    }

    @Test
    void memberCannotSpamKickOrSyncNonMembersAndAcceptRefusesWhenDbUnavailable() {
        PartyManager parties = new PartyManager();
        int id = parties.nextID();
        IParty party = parties.createNew(id);
        party.setStatus(OWNER, EnumPartyStatus.OWNER);
        party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        parties.invitations().postInvite(OUTSIDER, id, 60_000L, (p, u) -> null);
        Map<String, TargetInfo> users = Map.of(
            "Outsider", new TargetInfo(OUTSIDER, true, false));
        RecordingEffects effects = new RecordingEffects();

        // MEMBER targeting online non-member must NOT send kick notice or sync push.
        assertFalse(PartyActionServerWiring.handleMessage(
            PartyActionMessage.kick(id, "Outsider"), MEMBER, false, parties,
            users::get, u -> false, effects));
        assertTrue(effects.directedActions.isEmpty());
        assertTrue(effects.syncTargets.isEmpty());

        // Invite duration > MAX is clamped and accept refuses when quest DB is unavailable.
        parties.invitations().purgeParty(id);
        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.invite(id, "Outsider", 999_999_999L), OWNER, false, parties,
            users::get, u -> false, effects));
        assertFalse(parties.invitations().activeInvitesFor(OUTSIDER).isEmpty());

        effects.clear();
        effects.allowJoin = false;
        assertFalse(PartyActionServerWiring.handleMessage(
            PartyActionMessage.acceptInvite(id), OUTSIDER, false, parties,
            users::get, u -> false, effects));
        assertNull(party.getStatus(OUTSIDER));
        assertTrue(effects.joinSyncs.isEmpty());
        assertEquals(PartyInvitations.Status.PENDING, parties.invitations().statusOf(OUTSIDER, id));
    }

    @Test
    void kickAndLastMemberLeaveDeleteParty() {
        PartyManager parties = new PartyManager();
        int id = parties.nextID();
        IParty party = parties.createNew(id);
        party.setStatus(OWNER, EnumPartyStatus.OWNER);
        party.setStatus(MEMBER, EnumPartyStatus.MEMBER);
        Map<String, TargetInfo> users = Map.of(
            "Owner", new TargetInfo(OWNER, true, false),
            "Member", new TargetInfo(MEMBER, true, false));
        RecordingEffects effects = new RecordingEffects();

        // Member cannot kick Owner
        assertFalse(PartyActionServerWiring.handleMessage(
            PartyActionMessage.kick(id, "Owner"), MEMBER, false, parties,
            users::get, u -> false, effects));
        assertNotNull(party.getStatus(OWNER));

        // Owner kicks Member
        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.kick(id, "Member"), OWNER, false, parties,
            users::get, u -> false, effects));
        assertNull(party.getStatus(MEMBER));
        assertEquals(1, effects.directedActions.size());
        assertEquals(PartyAction.KICK, effects.directedActions.get(0).action());

        // Last member leaving deletes party
        effects.clear();
        assertTrue(PartyActionServerWiring.handleMessage(
            PartyActionMessage.kick(id, "Owner"), OWNER, false, parties,
            users::get, u -> false, effects));
        assertNull(parties.getValue(id));
        assertEquals(1, effects.broadcasts.size());
        assertEquals(PartyAction.DELETE, effects.broadcasts.get(0).action());
    }

    private static final class RecordingEffects implements ServerEffects {
        boolean allowJoin = true;
        final List<UUID> syncTargets = new ArrayList<>();
        final List<PartyActionMessage> broadcasts = new ArrayList<>();
        final List<PartyActionMessage> directedActions = new ArrayList<>();
        final List<UUID> inboxPushes = new ArrayList<>();
        final List<UUID> joinSyncs = new ArrayList<>();

        @Override
        public boolean canAcceptJoin() {
            return allowJoin;
        }

        void clear() {
            syncTargets.clear();
            broadcasts.clear();
            directedActions.clear();
            inboxPushes.clear();
            joinSyncs.clear();
        }

        @Override
        public void pushSyncTo(UUID playerId) {
            syncTargets.add(playerId);
        }

        @Override
        public void broadcastAction(PartyActionMessage notice) {
            broadcasts.add(notice);
        }

        @Override
        public void sendActionTo(UUID playerId, PartyActionMessage notice) {
            directedActions.add(notice);
        }

        @Override
        public void pushInviteInbox(UUID playerId) {
            inboxPushes.add(playerId);
        }

        @Override
        public void resetAndSyncJoiner(UUID playerId, IParty party) {
            party.setStatus(playerId, EnumPartyStatus.MEMBER);
            joinSyncs.add(playerId);
        }
    }
}
