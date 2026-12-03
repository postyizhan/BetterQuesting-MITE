package com.github.postyizhan.betterquesting.questing.party;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;

/**
 * Pure permission matrix for party actions, mirroring upstream
 * {@code betterquesting.network.handlers.NetPartyAction} without any platform dependency.
 *
 * <p>The caller is responsible for resolving a player into the inputs of {@link #levelOf}: whether the
 * server operator check applies and which {@link EnumPartyStatus} the party reports for that player.
 */
public final class PartyAccess {

    private PartyAccess() {
    }

    /**
     * Numeric permission level of a player.
     *
     * <p>Upstream {@code NetPartyAction.getPermission} returns 4 for server operators before consulting the
     * party at all, 0 when the party reports no status, otherwise MEMBER = 1, ADMIN = 2, OWNER = 3.
     * {@code operator} therefore takes precedence over {@code status}.
     *
     * <p><b>Caution:</b> upstream {@code NetPartyAction.onServer} sets {@code senderPermission} to 0 outright when
     * the party lookup returns {@code null} (operators included, {@code getPermission} is never reached), so this
     * method does <em>not</em> model that case. Callers must confirm the party exists before calling it; otherwise
     * an operator would be treated as level 4 where upstream would have treated them as 0.
     */
    public static int levelOf(EnumPartyStatus status, boolean operator) {
        if (operator) {
            return 4;
        }
        if (status == null) {
            return 0;
        }
        switch (status) {
            case MEMBER:
                return 1;
            case ADMIN:
                return 2;
            case OWNER:
                return 3;
            default:
                return 0;
        }
    }

    /**
     * Upstream {@code NetPartyAction.ACTION_DELETE} requires {@code senderPermission >= 3} (OWNER or operator).
     */
    public static boolean canDeleteParty(int level) {
        return level >= 3;
    }

    /**
     * Upstream {@code NetPartyAction.ACTION_EDIT} requires {@code senderPermission >= 2} (ADMIN, OWNER or operator).
     */
    public static boolean canEditParty(int level) {
        return level >= 2;
    }

    /**
     * Upstream {@code NetPartyAction.ACTION_INVITE} requires {@code senderPermission >= 2} (ADMIN, OWNER or operator).
     */
    public static boolean canInvite(int level) {
        return level >= 2;
    }

    /**
     * Upstream {@code NetPartyAction.ACTION_KICK} always allows a player to target themselves (leaving the party),
     * otherwise requires the sender level to be strictly greater than the target level.
     *
     * @param self whether the sender is targeting themselves
     */
    public static boolean canKick(int senderLevel, int targetLevel, boolean self) {
        if (self) {
            return true;
        }
        return targetLevel < senderLevel;
    }

    /**
     * Upstream {@code NetPartyAction.ACTION_ACCEPT_INVITE} has no permission gate (not even operators can force it).
     */
    public static boolean canAcceptInvite() {
        return true;
    }
}
