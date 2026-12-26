package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.storage.ILifeDatabase;
import com.github.postyizhan.betterquesting.network.party.PartySyncReply.Status;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.storage.LifeDatabase;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/** Projects the server's party data for a single authenticated viewer. */
public final class PartySyncSnapshot {
    public static final String INVITE_EXPIRY = "inviteExpiry";
    public static final String COMPLETED_QUESTS = "completedQuests";
    public static final String MEMBER_COMPLETED_QUESTS = "memberCompletedQuests";
    public static final String MEMBER_LIVES = "memberLives";

    private PartySyncSnapshot() {}

    public static PartySyncReply capture(PartyManager parties, QuestDatabase quests, UUID viewer,
                                        PartySyncRequest request) {
        return capture(parties, quests, null, viewer, request);
    }

    public static PartySyncReply capture(PartyManager parties, QuestDatabase quests, ILifeDatabase lives,
                                        UUID viewer, PartySyncRequest request) {
        if (viewer == null || parties == null) return PartySyncReply.empty(Status.UNAVAILABLE, request);
        // The rules skip snapshot construction for an explicit empty selector. Acknowledge it on the wire.
        if (PartySyncRules.sendsNothing(request.idsSpecified(), request.partyIdCount() == 0, true, false)) {
            return PartySyncReply.empty(Status.EMPTY_SELECTION, request);
        }

        Set<Integer> selected = new HashSet<>();
        for (int id : request.partyIds()) selected.add(id);
        boolean enabled = QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE);
        DBEntry<IParty> member = enabled ? parties.getParty(viewer) : null;
        List<PartySyncEntry> visible = new ArrayList<>();
        if (member != null && (request.requestsEverything() || selected.contains(member.getID()))) {
            if (quests == null) return PartySyncReply.empty(Status.UNAVAILABLE, request);
            visible.add(memberEntry(member, quests, lives));
        }
        if (enabled) {
            for (var invite : parties.invitations().activeInvitesFor(viewer)) {
                int id = invite.partyId();
                if (request.idsSpecified() && !selected.contains(id)) continue;
                IParty party = parties.getValue(id);
                if (party == null || party.getMembers().isEmpty() || party.getStatus(viewer) != null) continue;
                NBTTagCompound preview = new NBTTagCompound();
                preview.setString("name", party.getProperties().getProperty(NativeProps.NAME));
                preview.setLong(INVITE_EXPIRY, invite.expiryMillis());
                visible.add(new PartySyncEntry(id, preview));
            }
        }

        Status status = request.idsSpecified() && visible.size() < selected.size() ? Status.STALE_SELECTION
            : member == null ? Status.NO_PARTY : Status.SNAPSHOT;
        return new PartySyncReply(status, PartySyncPayload.of(visible, request.idsSpecified()));
    }

    private static PartySyncEntry memberEntry(DBEntry<IParty> member, QuestDatabase quests, ILifeDatabase lives) {
        IParty party = member.getValue();
        NBTTagCompound config = party.writeToNBT(new NBTTagCompound());
        addCompletionCounts(config, party.getMembers(), quests);
        if (lives != null) {
            NBTTagCompound memberLives = new NBTTagCompound();
            for (UUID id : party.getMembers()) {
                int value = lives instanceof LifeDatabase db ? db.peekLives(id) : lives.getLives(id);
                memberLives.setInteger(id.toString(), value);
            }
            config.setTag(MEMBER_LIVES, memberLives);
        }
        return new PartySyncEntry(member.getID(), config);
    }

    private static void addCompletionCounts(NBTTagCompound config, List<UUID> members, QuestDatabase quests) {
        int[] memberCounts = new int[members.size()];
        int partyTotal = 0;
        for (var quest : quests.values()) {
            if (quest == null) continue;
            boolean completedByMember = false;
            for (int i = 0; i < memberCounts.length; i++) {
                // Global completion may be true without a record for this player.
                if (quest.getCompletionInfo(members.get(i)) != null) {
                    memberCounts[i]++;
                    completedByMember = true;
                }
            }
            if (completedByMember) partyTotal++;
        }

        NBTTagCompound counts = new NBTTagCompound();
        for (int i = 0; i < memberCounts.length; i++) {
            counts.setInteger(members.get(i).toString(), memberCounts[i]);
        }
        config.setInteger(COMPLETED_QUESTS, partyTotal);
        config.setTag(MEMBER_COMPLETED_QUESTS, counts);
    }
}
