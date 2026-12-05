package com.github.postyizhan.betterquesting.questing.party;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.LongPredicate;
import java.util.function.LongSupplier;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * In-memory registry of pending party invitations, one entry per (player, party).
 *
 * <p>Upstream keeps this state in {@code betterquesting.questing.party.PartyInvitations} with the
 * same layout and never persists it; the NBT form exists only so the server can sync the inbox to
 * a client. This port keeps that contract: no disk persistence, and no party, quest or network
 * access from inside this class. Joining the party, resetting quest progress and sending packets
 * are the caller's job once {@link #acceptInvite} returns {@code true}.
 *
 * <p>The wall clock and the party-membership check are injected so the class stays testable on a
 * plain JVM. Nothing here is thread-safe; callers confine it to the server thread.
 */
public class PartyInvitations {

    private static final String TAG_PLAYER_ID = "uuid";
    private static final String TAG_PLAYER_INVITES = "invites";
    private static final String TAG_INVITE_PARTY_ID = "partyID";
    private static final String TAG_INVITE_EXPIRY = "expiry";

    private static final Comparator<Invite> ORDER = Comparator.comparingLong(Invite::expiryMillis)
        .thenComparingInt(Invite::partyId);

    /**
     * Whether a party exists, and what role the player has in it.
     *
     * <p>Upstream rejects an invitation on two different branches: {@code party == null} (the
     * party does not exist) and {@code party.getStatus(uuid) != null} (the player already has a
     * role). Collapsing both into {@code null} would let an invitation be recorded for a party
     * that does not exist, so the two states are kept apart.
     *
     * @param partyExists whether the party exists
     * @param status the player's role in the party, or {@code null} when they have none
     */
    public record Membership(boolean partyExists, EnumPartyStatus status) {

        public static Membership absent() {
            return new Membership(false, null);
        }

        public static Membership of(EnumPartyStatus status) {
            return new Membership(true, status);
        }
    }

    /** Resolves a player's standing in a party. */
    @FunctionalInterface
    public interface MembershipLookup {

        /**
         * @return {@link Membership#absent()} when the party does not exist, otherwise the
         *         player's role or {@code null} when they have none
         */
        Membership membershipOf(int partyId, UUID playerId);
    }

    /**
     * One pending invitation.
     *
     * @param playerId the invited player
     * @param partyId the inviting party
     * @param expiryMillis absolute wall-clock deadline in milliseconds; valid while
     *        {@code expiryMillis > now}
     */
    public record Invite(UUID playerId, int partyId, long expiryMillis) {
    }

    public enum Status { MISSING, PENDING, EXPIRED }

    private final LongSupplier clockMillis;
    private final HashMap<UUID, HashMap<Integer, Long>> invites = new HashMap<>();

    public PartyInvitations(LongSupplier clockMillis) {
        if (clockMillis == null) {
            throw new IllegalArgumentException("clockMillis");
        }
        this.clockMillis = clockMillis;
    }

    /**
     * Records (or refreshes) an invitation of {@code playerId} to {@code partyId}.
     *
     * <p>Refused, without recording, when the duration is non-positive, when the party id is
     * negative, when the lookup reports that the party does not exist ({@code party == null}
     * upstream), when it reports any role for the player ({@code party.getStatus(uuid) != null}
     * upstream), or when the lookup throws or returns {@code null}. Refusing on a thrown lookup
     * keeps the registry fail-closed. A negative party id is refused because
     * {@link #readFromNBT} skips them, so the in-memory state and its NBT form agree.
     *
     * <p>Unlike upstream's bare {@code currentTimeMillis() + duration}, the deadline is computed
     * with saturating addition: the duration arrives over the network, and a wrapped negative
     * deadline would otherwise look already-expired rather than far-future. Saturation only
     * applies to a non-negative clock: {@code Long.MAX_VALUE - now} overflows when {@code now < 0},
     * and a negative clock cannot overflow when added to a positive duration.
     *
     * @return {@code true} if the invitation was recorded or overwritten
     */
    public boolean postInvite(UUID playerId, int partyId, long expiryDurationMillis, MembershipLookup lookup) {
        if (playerId == null || lookup == null || partyId < 0 || expiryDurationMillis <= 0) {
            return false;
        }

        Membership membership;
        try {
            membership = lookup.membershipOf(partyId, playerId);
        } catch (RuntimeException ignored) {
            return false;
        }
        if (membership == null || !membership.partyExists() || membership.status() != null) {
            return false;
        }

        long now = clockMillis.getAsLong();
        long deadline = now >= 0 && expiryDurationMillis > Long.MAX_VALUE - now
            ? Long.MAX_VALUE
            : now + expiryDurationMillis;
        invites.computeIfAbsent(playerId, key -> new HashMap<>()).put(partyId, deadline);
        return true;
    }

    /**
     * Consumes the invitation and reports whether it was still valid.
     *
     * <p>The entry is removed whether or not it has expired, matching upstream. This method does
     * not join the party or touch quest progress; the caller does that when this returns
     * {@code true}.
     *
     * @return {@code true} only if an invitation existed and {@code expiry > now}
     */
    public boolean acceptInvite(UUID playerId, int partyId) {
        return consumeInvite(playerId, partyId) == Status.PENDING;
    }

    /** Checks a single invitation against the server clock without changing the inbox. */
    public Status statusOf(UUID playerId, int partyId) {
        HashMap<Integer, Long> playerInvites = invites.get(playerId);
        Long expiry = playerInvites == null ? null : playerInvites.get(partyId);
        if (expiry == null) return Status.MISSING;
        return expiry > clockMillis.getAsLong() ? Status.PENDING : Status.EXPIRED;
    }

    /** Removes a pending or expired invitation and returns the status at the time of removal. */
    public Status consumeInvite(UUID playerId, int partyId) {
        Status status = statusOf(playerId, partyId);
        if (status != Status.MISSING) remove(playerId, partyId);
        return status;
    }

    /**
     * Removes the given parties from a player's inbox, ignoring ids that are not present.
     */
    public void revokeInvites(UUID playerId, int... partyIds) {
        if (playerId == null || partyIds == null) {
            return;
        }

        for (int partyId : partyIds) {
            remove(playerId, partyId);
        }
    }

    /**
     * Removes every pending invitation to {@code partyId}, across all players.
     *
     * <p>Used when a party is deleted so stale invitations cannot attach to a later party created
     * under the same id.
     */
    public void purgeParty(int partyId) {
        for (UUID playerId : new ArrayList<>(invites.keySet())) {
            remove(playerId, partyId);
        }
    }

    /**
     * Lists a player's pending invitations.
     *
     * <p>Upstream sorts by expiry only; this port adds {@code partyId} as a tie-break so the order
     * is deterministic and matches {@link #writeToNBT} and {@link #cleanExpired}.
     *
     * @return an immutable list ordered by ascending expiry, then ascending party id
     */
    public List<Invite> invitesFor(UUID playerId) {
        if (playerId == null) {
            return List.of();
        }

        HashMap<Integer, Long> playerInvites = invites.get(playerId);
        if (playerInvites == null || playerInvites.isEmpty()) {
            return List.of();
        }

        List<Invite> sorted = new ArrayList<>(playerInvites.size());
        for (Map.Entry<Integer, Long> entry : playerInvites.entrySet()) {
            sorted.add(new Invite(playerId, entry.getKey(), entry.getValue()));
        }
        sorted.sort(ORDER);
        return Collections.unmodifiableList(sorted);
    }

    /** Reads invitations valid at the current time without consuming or pruning them. */
    public List<Invite> activeInvitesFor(UUID playerId) {
        long now = clockMillis.getAsLong();
        return invitesFor(playerId).stream().filter(invite -> invite.expiryMillis() > now).toList();
    }

    /**
     * Drops every invitation whose deadline has passed.
     *
     * <p>An invitation is expired when {@code expiry <= now}; the validity check in
     * {@link #acceptInvite} is {@code expiry > now}, so both agree on the boundary. Upstream used
     * {@code expiry < now} here, which left an invitation that was neither valid nor cleaned.
     *
     * @return the removed invitations, in the same order as {@link #invitesFor}, so the caller can
     *         notify each affected player
     */
    public List<Invite> cleanExpired() {
        long now = clockMillis.getAsLong();
        List<Invite> revoked = new ArrayList<>();

        for (UUID playerId : new ArrayList<>(invites.keySet())) {
            HashMap<Integer, Long> playerInvites = invites.get(playerId);

            for (Map.Entry<Integer, Long> entry : new ArrayList<>(playerInvites.entrySet())) {
                if (entry.getValue() <= now) {
                    revoked.add(new Invite(playerId, entry.getKey(), entry.getValue()));
                    remove(playerId, entry.getKey());
                }
            }

            if (playerInvites.isEmpty()) {
                invites.remove(playerId);
            }
        }

        revoked.sort(ORDER);
        return Collections.unmodifiableList(revoked);
    }

    public void reset() {
        invites.clear();
    }

    /**
     * Appends the invitation state to {@code nbt}.
     *
     * <p>Output is deterministic: players in ascending {@link UUID#toString()} order, each
     * player's invitations in ascending party id order. Upstream iterated a {@code HashMap}.
     * {@code null} elements of {@code playerSubset} are skipped.
     *
     * @param nbt the list to append player compounds to
     * @param playerSubset players to include, or {@code null} for every player
     * @return {@code nbt}
     * @throws IllegalArgumentException if {@code nbt} is {@code null}
     */
    public NBTTagList writeToNBT(NBTTagList nbt, List<UUID> playerSubset) {
        if (nbt == null) {
            throw new IllegalArgumentException("nbt");
        }

        List<UUID> players = new ArrayList<>();
        if (playerSubset == null) {
            players.addAll(invites.keySet());
        } else {
            for (UUID playerId : playerSubset) {
                if (playerId != null) {
                    players.add(playerId);
                }
            }
        }
        players.sort(Comparator.comparing(UUID::toString));

        for (UUID playerId : players) {
            appendInbox(nbt, playerId, expiry -> true);
        }
        return nbt;
    }

    /** Serializes only the recipient's current invitations without consuming expired entries. */
    public NBTTagList writeActiveInbox(UUID playerId) {
        long now = clockMillis.getAsLong();
        NBTTagList nbt = new NBTTagList();
        appendInbox(nbt, playerId, expiry -> expiry > now);
        return nbt;
    }

    private void appendInbox(NBTTagList nbt, UUID playerId, LongPredicate include) {
        NBTTagCompound playerTag = new NBTTagCompound();
        playerTag.setString(TAG_PLAYER_ID, playerId.toString());

        var playerInvites = invites.get(playerId);
        NBTTagList inviteTags = new NBTTagList();
        if (playerInvites != null) {
            for (var entry : new TreeMap<>(playerInvites).entrySet()) {
                if (!include.test(entry.getValue())) continue;
                NBTTagCompound inviteTag = new NBTTagCompound();
                inviteTag.setInteger(TAG_INVITE_PARTY_ID, entry.getKey());
                inviteTag.setLong(TAG_INVITE_EXPIRY, entry.getValue());
                inviteTags.appendTag(inviteTag);
            }
        }
        playerTag.setTag(TAG_PLAYER_INVITES, inviteTags);
        nbt.appendTag(playerTag);
    }

    /**
     * Loads invitation state from {@code nbt}.
     *
     * <p>Malformed entries (wrong tag types, unparsable UUIDs, negative party ids) are skipped
     * rather than raising, so one bad element cannot block the rest of a sync packet. A bad uuid
     * (missing, empty, {@code null} or unparsable) is always skipped for that player compound. A
     * player compound with an empty or mistyped {@code "invites"} list still yields an entry for that
     * player, as upstream does; {@code writeToNBT(null)} relies on it to round-trip losslessly.
     *
     * <p>A missing or mistyped {@code "expiry"} is stored as {@code -1} so it reads as expired and
     * {@link #cleanExpired} reclaims it, instead of the entry lingering forever.
     *
     * <p>With {@code merge}, each player compound <b>replaces</b> that player's whole inbox
     * (upstream: {@code invites.compute(playerId, (key, old) -> new HashMap<>())}); it is not a
     * per-invitation merge. Players that do not appear in {@code nbt} keep their existing state.
     * When the same player appears in several compounds, the later one wins.
     *
     * @param nbt the list to read; may be {@code null}
     * @param merge {@code false} clears existing state first
     */
    public void readFromNBT(NBTTagList nbt, boolean merge) {
        if (!merge) {
            reset();
        }
        if (nbt == null) {
            return;
        }

        for (NBTBase element : NbtCompat.elements(nbt)) {
            if (element.getId() != 10) {
                continue;
            }
            NBTTagCompound playerTag = (NBTTagCompound) element;
            if (NbtCompat.getTagId(playerTag, TAG_PLAYER_ID) != 8) {
                continue;
            }

            UUID playerId;
            try {
                String idString = playerTag.getString(TAG_PLAYER_ID);
                if (idString == null || idString.isEmpty()) {
                    continue;
                }
                playerId = UUID.fromString(idString);
            } catch (RuntimeException ignored) {
                continue;
            }

            HashMap<Integer, Long> playerInvites = invites.compute(playerId, (key, old) -> new HashMap<>());
            NBTTagList invitesTagList = NbtCompat.getListOrEmpty(playerTag, TAG_PLAYER_INVITES);
            for (NBTBase inviteElement : NbtCompat.elements(invitesTagList)) {
                if (inviteElement.getId() != 10) {
                    continue;
                }
                NBTTagCompound inviteTag = (NBTTagCompound) inviteElement;
                if (!NbtCompat.isNumeric(inviteTag, TAG_INVITE_PARTY_ID)) {
                    continue;
                }
                int partyId = NbtNumbers.readAsInt(inviteTag.getTag(TAG_INVITE_PARTY_ID));
                if (partyId < 0) {
                    continue;
                }

                long expiry = NbtCompat.isNumeric(inviteTag, TAG_INVITE_EXPIRY)
                    ? NbtNumbers.readAsNumber(inviteTag.getTag(TAG_INVITE_EXPIRY)).longValue()
                    : -1L;
                playerInvites.put(partyId, expiry);
            }
        }
    }

    private void remove(UUID playerId, int partyId) {
        HashMap<Integer, Long> playerInvites = invites.get(playerId);
        if (playerInvites == null) {
            return;
        }

        playerInvites.remove(partyId);
        if (playerInvites.isEmpty()) {
            invites.remove(playerId);
        }
    }
}
