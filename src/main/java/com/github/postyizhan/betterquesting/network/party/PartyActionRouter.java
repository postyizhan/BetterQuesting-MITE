package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.questing.party.PartyAccess;

/**
 * Pure, side-effect-free dispatch decision for inbound {@link PartyActionMessage}s.
 *
 * <p>This class re-implements the branching logic of the upstream
 * {@code betterquesting.network.handlers.NetPartyAction.onServer} handler as a
 * deterministic function of the incoming message and a small {@link Context}
 * describing the sender's relationship to the party. It performs <em>no</em>
 * I/O, mutation, or notification; it only answers the question
 * "which action, if any, should the caller execute?"</p>
 *
 * <h2>Rules</h2>
 * <ol>
 *   <li><strong>Null inputs are rejected, not thrown on.</strong>
 *       {@code decide(null, context)} and {@code decide(message, null)} both
 *       return {@link Route#IGNORED}. This is a deliberate fail-closed
 *       tightening over the upstream handler for untrusted network input: a
 *       malformed or hostile packet must never crash the network thread, and
 *       it must equally never be promoted to an executable route.</li>
 *   <li><strong>Effective permission.</strong> The effective permission level
 *       used for all gated routes is
 *       {@code context.partyExists() ? context.senderLevel() : 0}. Upstream,
 *       when the party lookup returns {@code null}, the sender permission is
 *       set to {@code 0} outright — operators included; the permission lookup
 *       is never reached. This class therefore does not resolve member
 *       statuses or operator flags itself; the caller computes
 *       {@code senderLevel} (for example via
 *       {@link PartyAccess#levelOf}) and reports whether the party exists.</li>
 *   <li><strong>Per-action dispatch.</strong>
 *     <ul>
 *       <li>{@code CREATE} is always routed as {@link Route#CREATE}. Upstream
 *           does not gate creation on permission; whether the player already
 *           belongs to a party is decided later by {@code PartyJoin.create},
 *           not here.</li>
 *       <li>{@code DELETE} is routed as {@link Route#DELETE} only if
 *           {@link PartyAccess#canDeleteParty} accepts the effective level,
 *           otherwise {@link Route#IGNORED}.</li>
 *       <li>{@code EDIT} is routed as {@link Route#EDIT} only if
 *           {@link PartyAccess#canEditParty} accepts the effective level,
 *           otherwise {@link Route#IGNORED}.</li>
 *       <li>{@code INVITE} is routed as {@link Route#INVITE} only if
 *           {@link PartyAccess#canInvite} accepts the effective level,
 *           otherwise {@link Route#IGNORED}.</li>
 *       <li>{@code ACCEPT_INVITE} is always routed as
 *           {@link Route#ACCEPT_INVITE}; upstream this is the only party
 *           action an operator cannot force on behalf of someone else, so no
 *           permission check applies.</li>
 *       <li>{@code KICK} is always routed as {@link Route#KICK}; the
 *           permission gate lives in {@code PartyRemoval.remove}, because a
 *           self-kick (leaving the party) is always allowed and the full
 *           check needs the <em>target's</em> level, which this context does
 *           not carry.</li>
 *     </ul>
 *   </li>
 *   <li><strong>Exhaustiveness.</strong> {@code PartyAction} is a closed
 *       enum, so no other state can reach the switch; the {@code default}
 *       branch returning {@link Route#IGNORED} is unreachable today and
 *       exists purely so that a future enum constant fails closed instead of
 *       compiling into a crash.</li>
 *   <li><strong>Semantics of the result.</strong> {@link Route#IGNORED} means
 *       the caller must do nothing and send nothing — upstream only logs the
 *       rejection. Non-ignored {@link Route} values name the action to
 *       execute, not a plan: the caller still runs
 *       {@code PartyJoin}/{@code PartyRemoval}/{@code PartyInvitations}
 *       itself, and those utilities may still apply further checks.</li>
 *   <li><strong>No duplicated thresholds.</strong> The numeric permission
 *       thresholds are never re-stated here; all gating delegates to
 *       {@link PartyAccess#canDeleteParty}, {@link PartyAccess#canEditParty}
 *       and {@link PartyAccess#canInvite}.</li>
 * </ol>
 *
 * <p>This class is stateless and side-effect free; it is thread-safe by
 * construction.</p>
 */
public final class PartyActionRouter {

    /**
     * The caller-supplied snapshot of the sender's relationship to the party
     * referenced by the message.
     *
     * @param partyExists         whether a party with the message's
     *                            {@code partyId} exists server-side; when
     *                            {@code false}, the effective permission
     *                            collapses to {@code 0}
     * @param senderLevel         the sender's resolved permission level within
     *                            that party (computed by the caller, e.g. via
     *                            {@link PartyAccess#levelOf}); ignored when
     *                            {@code partyExists} is {@code false}
     * @param playerAlreadyInParty whether the sender is already a member of
     *                            some party; informational only — the router
     *                            never gates on it, that decision belongs to
     *                            {@code PartyJoin.create}
     */
    public record Context(boolean partyExists, int senderLevel, boolean playerAlreadyInParty) {}

    /**
     * The outcome of a dispatch decision. Values other than {@link #IGNORED}
     * name the action the caller should execute; {@link #IGNORED} instructs
     * the caller to do nothing and send nothing.
     */
    public enum Route {
        /** Execute party creation (always allowed; {@code PartyJoin.create} decides membership conflicts). */
        CREATE,
        /** Execute party deletion (gated by {@link PartyAccess#canDeleteParty}). */
        DELETE,
        /** Execute party editing (gated by {@link PartyAccess#canEditParty}). */
        EDIT,
        /** Execute an invitation (gated by {@link PartyAccess#canInvite}). */
        INVITE,
        /** Execute invite acceptance (always allowed; the one action an operator cannot force). */
        ACCEPT_INVITE,
        /** Execute a kick/leave (permission is checked inside {@code PartyRemoval.remove}). */
        KICK,
        /** Do nothing and send nothing; upstream merely logs the rejection. */
        IGNORED
    }

    private PartyActionRouter() {
        // Static utility; never instantiated.
    }

    /**
     * Decides which route the caller should execute for the given message.
     *
     * @param message the inbound party action message; may be {@code null},
     *                in which case the decision fails closed
     * @param context the sender/party snapshot; may be {@code null}, in which
     *                case the decision fails closed
     * @return the route to execute, never {@code null}
     */
    public static Route decide(PartyActionMessage message, Context context) {
        if (message == null || context == null) {
            return Route.IGNORED;
        }

        int effectiveLevel = context.partyExists() ? context.senderLevel() : 0;

        PartyAction action = message.action();
        if (action == null) {
            return Route.IGNORED;
        }

        switch (action) {
            case CREATE:
                return Route.CREATE;
            case DELETE:
                return PartyAccess.canDeleteParty(effectiveLevel) ? Route.DELETE : Route.IGNORED;
            case EDIT:
                return PartyAccess.canEditParty(effectiveLevel) ? Route.EDIT : Route.IGNORED;
            case INVITE:
                return PartyAccess.canInvite(effectiveLevel) ? Route.INVITE : Route.IGNORED;
            case ACCEPT_INVITE:
                return PartyAccess.canAcceptInvite() ? Route.ACCEPT_INVITE : Route.IGNORED;
            case KICK:
                return Route.KICK;
            default:
                // Unreachable: PartyAction is a closed enum. Present so that a
                // future constant fails closed instead of crashing the
                // network thread.
                return Route.IGNORED;
        }
    }
}
