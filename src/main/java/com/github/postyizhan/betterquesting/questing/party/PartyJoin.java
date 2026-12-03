package com.github.postyizhan.betterquesting.questing.party;

import java.util.function.BooleanSupplier;

/**
 * Pure planner for the upstream party create / accept-invite orchestration
 * found in {@code NetPartyAction} and {@code PartyInvitations.acceptInvite}.
 *
 * <p>This class performs no side effects of its own. It translates the
 * preconditions of the upstream handlers into a {@link Result} value that
 * tells the caller exactly which effects to apply. All interaction with
 * {@code PartyManager}, {@code PartyInvitations}, network synchronisation
 * and quest-state mutation remains the responsibility of the caller.</p>
 */
public final class PartyJoin {

    private PartyJoin() {
        // static utility; never instantiated
    }

    /** The high-level outcome of a create or accept request. */
    public enum Outcome {
        /** A new party was planned for creation and the creator becomes its owner. */
        CREATED,
        /** The acting player is already in a party; upstream treats this as a no-op. */
        ALREADY_IN_PARTY,
        /** A pending invite was accepted and the player joins as a member. */
        JOINED,
        /** The injected invite check rejected the acceptance. */
        INVITE_REJECTED
    }

    /**
     * The planned effects for one create or accept request.
     *
     * @param outcome        the high-level outcome
     * @param inviteConsumed whether a valid invite was consumed by acceptance
     *                        (true only for {@link Outcome#JOINED})
     * @param resetProgress  whether all quest progress of the joining player must
     *                        be reset before anything else; upstream resets
     *                        every quest in the database for the player first
     * @param syncPlayerQuests whether the reset quest snapshot must be pushed to
     *                        the joining player ({@code NetQuestSync.sendSync})
     * @param setMemberRole   whether the joining player must be given the
     *                        {@code MEMBER} role in the party
     * @param syncPartyQuests whether {@code PartyManager.SyncPartyQuests}
     *                        must be run for the party
     * @param syncPartyState whether the party state must be pushed to clients
     *                        ({@code NetPartySync.sendSync} on create,
     *                        {@code NetPartySync.quickSync} on accept)
     * @param syncNames      whether name data must be pushed to the joining
     *                        player ({@code NetNameSync.quickSync})
     * @param syncInviteInbox whether the acting player's invite inbox must be
     *                        re-sent ({@code NetInviteSync.sendSync}); upstream
     *                        always does this at the end of accept-invite
     */
    public record Result(Outcome outcome, boolean inviteConsumed, boolean resetProgress,
                         boolean syncPlayerQuests, boolean setMemberRole, boolean syncPartyQuests,
                         boolean syncPartyState, boolean syncNames, boolean syncInviteInbox) {
    }

    /**
     * Plans the creation of a new party.
     *
     * <p>If the player is already in a party, the plan is
     * {@link Outcome#ALREADY_IN_PARTY} with every flag false — nothing may be
     * created; upstream returns silently.</p>
     *
     * <p>Otherwise the plan is {@link Outcome#CREATED} with only
     * {@code syncPartyState == true}, corresponding to the upstream
     * {@code NetPartySync.sendSync} to the creator. This class deliberately
     * does <em>not</em> allocate the party id, create the party, set its name
     * property or grant the owner role; those steps remain with the caller and
     * must happen before the party-state sync.</p>
     *
     * @param playerAlreadyInParty whether the acting player currently belongs to any party
     * @return the planned effect set, never {@code null}
     */
    public static Result create(boolean playerAlreadyInParty) {
        if (playerAlreadyInParty) {
            return new Result(Outcome.ALREADY_IN_PARTY,
                    false, false, false, false, false, false, false, false);
        }
        return new Result(Outcome.CREATED, false, false, false, false, false, true, false, false);
    }

    /**
     * Plans the acceptance of a pending party invite.
     *
     * <p>{@code inviteConsumption} must be non-null; a {@code null} value raises
     * {@link NullPointerException} before any other consideration, even when
     * {@code playerAlreadyInParty} is {@code true}.</p>
     *
     * <p>If the player is already in a party, the plan is
     * {@link Outcome#ALREADY_IN_PARTY} with only {@code syncInviteInbox == true}
     * (upstream always ends accept-invite with {@code NetInviteSync.sendSync}).
     * In this case {@code inviteConsumption} is never invoked, mirroring the
     * upstream early return which does not consume the invite.</p>
     *
     * <p><b>Contract of the injected function.</b> It must only consume the
     * invitation entry (the repository's pure {@code PartyInvitations.acceptInvite}
     * does exactly that) and must <em>not</em> reset quest progress, change the
     * player's role, sync party quests or send packets. Upstream bundled those
     * joined-side effects inside {@code PartyInvitations.acceptInvite}; this
     * planner keeps them with the caller so consumption stays a single, testable
     * step. Passing a function that already performs the join would apply the
     * reset / role / sync steps twice.</p>
     *
     * <p><b>Caller must confirm the party still exists.</b> Upstream
     * {@code PartyInvitations.acceptInvite} guards the joined-side effects with
     * {@code party != null} but still consumes the invite entry. The pure seam
     * used here has no {@code PartyManager} dependency, so an invite pointing at
     * a deleted party can be consumed and reported as valid. Before applying the
     * {@code JOINED} effects the caller must check that the target party exists;
     * if it does not, the plan must be treated as {@link Outcome#INVITE_REJECTED}
     * for effect purposes (nothing is reset, no role is granted).</p>
     *
     * <p>Otherwise {@code inviteConsumption.getAsBoolean()} is invoked exactly
     * once. A {@code false} result yields {@link Outcome#INVITE_REJECTED} with
     * only {@code syncInviteInbox == true}; {@code inviteConsumed} is
     * {@code false} because nothing was joined. Note that the injected
     * function owns the actual consumption: upstream removes the invite entry
     * regardless of validity, so the caller's function may consume it even
     * when it returns {@code false}.</p>
     *
     * <p>A {@code true} result yields {@link Outcome#JOINED} with every flag
     * {@code true}. The caller must apply the effects in the upstream order,
     * which the flag names encode in declaration order:</p>
     * <ol>
     *   <li>{@code resetProgress} — reset all quest progress for the joining player;</li>
     *   <li>{@code syncPlayerQuests} — push the reset quest snapshot to that player
     *       ({@code NetQuestSync.sendSync});</li>
     *   <li>{@code setMemberRole} — set the player's party status to {@code MEMBER};</li>
     *   <li>{@code syncPartyQuests} — run {@code PartyManager.SyncPartyQuests} for the party;</li>
     *   <li>{@code syncPartyState} — quick-sync the party state;</li>
     *   <li>{@code syncNames} — quick-sync names to the joining player;</li>
     *   <li>{@code syncInviteInbox} — send the invite inbox to the player.</li>
     * </ol>
     * <p>This mirrors the upstream sequence: reset → quest sync → setStatus →
     * SyncPartyQuests → quickSync → name sync → invite sync.</p>
     *
     * <p>Any {@link RuntimeException} thrown by {@code inviteConsumption}
     * propagates unchanged: a defect in the injected check must not be
     * swallowed, and no {@code Result} is produced because the method does
     * not return.</p>
     *
     * @param playerAlreadyInParty whether the acting player currently belongs to any party
     * @param inviteConsumption    the consumption attempt, invoked at most once; it must
     *                             consume the invitation entry and nothing else, see the contract in the description
     * @return the planned effect set, never {@code null}
     * @throws NullPointerException if {@code inviteConsumption} is {@code null}
     */
    public static Result accept(boolean playerAlreadyInParty, BooleanSupplier inviteConsumption) {
        if (inviteConsumption == null) {
            throw new NullPointerException("inviteConsumption");
        }
        if (playerAlreadyInParty) {
            return new Result(Outcome.ALREADY_IN_PARTY,
                    false, false, false, false, false, false, false, true);
        }
        if (!inviteConsumption.getAsBoolean()) {
            return new Result(Outcome.INVITE_REJECTED,
                    false, false, false, false, false, false, false, true);
        }
        return new Result(Outcome.JOINED, true, true, true, true, true, true, true, true);
    }
}
