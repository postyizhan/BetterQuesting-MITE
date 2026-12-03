package com.github.postyizhan.betterquesting.questing.party;

import com.github.postyizhan.betterquesting.api.questing.party.IParty;
import java.util.UUID;

/**
 * Pure decision and state-change half of upstream
 * {@code betterquesting.network.handlers.NetPartyAction.kickUser(int, EntityPlayerMP, IParty, String, int)}
 * (NetPartyAction.java:223-272), which serves both "kick a member" and "leave the party" (a self kick).
 * <p>
 * This class only decides whether the removal is allowed, mutates the party through
 * {@link IParty#kickUser(UUID)} when it is, and reports what the caller has to do afterwards. It performs no
 * network I/O, does not delete the party from any database and does not purge invitations; all of that is the
 * caller's job, see {@link Result#partyDeleted()}.
 * <p>
 * <b>Inputs are pre-resolved.</b> {@code senderLevel} and {@code targetLevel} must be computed by the caller with
 * {@link PartyAccess#levelOf(EnumPartyStatus, boolean)} and the operator rule applied there. Upstream
 * {@code getPermission} (NetPartyAction.java:274-299) returns {@code 4} for a server operator before consulting
 * the party at all, and only when that player is online, otherwise it returns {@code 0} for a non-member and
 * MEMBER = 1, ADMIN = 2, OWNER = 3. This class does not guess any of that: it never looks at statuses or operator
 * flags itself, it only compares the two numbers it is given.
 * <p>
 * <b>Order of checks is part of the semantics</b> and mirrors upstream exactly:
 * <ol>
 * <li>{@code party == null} → {@link Outcome#NO_PARTY}, nothing is touched.</li>
 * <li>{@code targetId == null} → {@link Outcome#UNKNOWN_TARGET}, nothing is touched (upstream resolves the
 * player first and returns before any state change).</li>
 * <li>{@code leave = targetId.equals(senderId)}; the removal is allowed when {@code leave} is {@code true} or
 * {@code targetLevel < senderLevel} (<em>strictly</em> less). Otherwise
 * {@link Outcome#INSUFFICIENT_PERMISSION} is returned and the party is left completely untouched: upstream
 * does not sync before the permission gate.</li>
 * <li>When allowed: the target is kicked only if {@code party.getStatus(targetId) != null}. A target that is
 * not a member is a no-op, but the flow still continues.</li>
 * <li>If the party is now empty the party has to be deleted by the caller, otherwise the party is synced.</li>
 * </ol>
 * <p>
 * The upstream comment "Even if the kick isn't confirmed we still need to tell the clients in case of desync"
 * (NetPartyAction.java:248) describes the {@link Outcome#NOT_A_MEMBER} branch: the permission was sufficient,
 * the target simply is not in the party, and the clients are still told the real state. This class expresses that
 * with {@code syncParty = true}.
 * <p>
 * Note the consequence locked by that rule: a MEMBER (level 1) may "kick" a non-member (level 0). Nothing is
 * removed and the only effect is a sync, which is exactly what upstream does.
 * <p>
 * <b>No thread safety.</b> Call on the server main thread, as upstream does.
 */
public final class PartyRemoval {
    private PartyRemoval() {
    }

    /**
     * How a removal request ended.
     */
    public enum Outcome {
        /** {@code party == null}. */
        NO_PARTY,
        /** {@code targetId == null}; upstream logs "Unable to identify" and returns. */
        UNKNOWN_TARGET,
        /** Not a self removal and {@code targetLevel >= senderLevel}; the party is untouched. */
        INSUFFICIENT_PERMISSION,
        /**
         * The removal was allowed but the target was not a member, so nothing changed. The party still has to be
         * synced, or deleted when it is empty.
         */
        NOT_A_MEMBER,
        /** The sender removed themselves from a party that still has members. */
        LEFT,
        /** Someone else was removed from a party that still has members. */
        REMOVED,
        /** The party has no members left: the caller must delete it instead of syncing. */
        PARTY_DELETED
    }

    /**
     * Outcome of a removal request plus the follow-up actions the caller has to perform.
     *
     * @param outcome       how the request ended
     * @param syncParty     the caller must send a party sync to the members (upstream
     *                      {@code NetPartySync.quickSync}); {@code false} when nothing may be synced
     * @param notifyTarget  the caller must send the kick notification to the target player (upstream
     *                      {@code ACTION_KICK} packet); only {@code true} when the party still exists and the
     *                      target is online
     * @param partyDeleted  the party became or turned out to be empty; the caller must run
     *                      {@code PartyManager.removeID}, {@code PartyInvitations.purgeInvites} and broadcast
     *                      the {@code ACTION_DELETE} packet to every client instead of syncing
     */
    public record Result(Outcome outcome, boolean syncParty, boolean notifyTarget, boolean partyDeleted) {
    }

    private static Result of(Outcome outcome) {
        return new Result(outcome, false, false, false);
    }

    /**
     * Kicks {@code targetId} from {@code party}, or lets the sender leave, following upstream
     * {@code NetPartyAction.kickUser}.
     * <p>
     * When the result is {@link Outcome#NO_PARTY}, {@link Outcome#UNKNOWN_TARGET} or
     * {@link Outcome#INSUFFICIENT_PERMISSION} the party is not modified and every flag of the result is
     * {@code false}: no sync, no notification.
     * <p>
     * When the result is {@link Outcome#PARTY_DELETED} ({@code partyDeleted = true}), the caller has to do three
     * things: {@code PartyManager.removeID(partyId)}, {@code PartyInvitations.purgeInvites(partyId)} and a
     * {@code ACTION_DELETE} broadcast to all clients, because invitations to the party have to be purged from
     * everyone. It must <em>not</em> send a party sync in that case; {@code syncParty} and {@code notifyTarget}
     * are {@code false} because the upstream branch sends the delete broadcast instead of a quickSync.
     * <p>
     * {@code notifyTarget} is {@code true} only when the party still has members and {@code targetOnline} is
     * {@code true}. An offline target whose UUID could still be resolved is removed just the same (upstream falls
     * back to {@code NameCache.INSTANCE.getUUID}); it simply receives no packet, so {@code targetOnline} never
     * influences the state change.
     * <p>
     * {@code senderId} is only used for the identity comparison with {@code targetId}; a {@code null}
     * {@code senderId} makes every removal a kick rather than a leave.
     *
     * @param party         the party the target is removed from; may be {@code null}
     * @param senderId      UUID of the requesting player
     * @param senderLevel   permission level of the sender, see {@link PartyAccess#levelOf(EnumPartyStatus, boolean)}
     * @param targetId      UUID of the player to remove; may be {@code null}
     * @param targetLevel   permission level of the target, see {@link PartyAccess#levelOf(EnumPartyStatus, boolean)};
     *                      the caller has to apply the operator rule itself, upstream yields {@code 4} for an
     *                      online operator
     * @param targetOnline  whether the target player is currently online; only affects {@code notifyTarget}
     * @return the outcome and the follow-up actions, never {@code null}
     */
    public static Result remove(IParty party, UUID senderId, int senderLevel, UUID targetId, int targetLevel,
                                boolean targetOnline) {
        if (party == null) {
            return of(Outcome.NO_PARTY);
        }

        if (targetId == null) {
            return of(Outcome.UNKNOWN_TARGET);
        }

        boolean leave = targetId.equals(senderId);
        if (!PartyAccess.canKick(senderLevel, targetLevel, leave)) {
            return of(Outcome.INSUFFICIENT_PERMISSION);
        }

        boolean wasMember = party.getStatus(targetId) != null;
        if (wasMember) {
            party.kickUser(targetId);
        }

        if (party.getMembers().isEmpty()) {
            return new Result(Outcome.PARTY_DELETED, false, false, true);
        }

        Outcome outcome;
        if (!wasMember) {
            outcome = Outcome.NOT_A_MEMBER;
        } else if (leave) {
            outcome = Outcome.LEFT;
        } else {
            outcome = Outcome.REMOVED;
        }
        return new Result(outcome, true, targetOnline, false);
    }
}
