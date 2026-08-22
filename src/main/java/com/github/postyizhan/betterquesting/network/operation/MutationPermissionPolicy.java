package com.github.postyizhan.betterquesting.network.operation;

import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;

/**
 * Decides whether an identity may perform an operation type.
 *
 * <p>Takes only the <em>server-resolved</em> identity and the operation type. It deliberately cannot
 * see the request payload or any client-supplied claim, so a client cannot assert its own permission
 * result.</p>
 *
 * <p>{@link #DENY_ALL} is the production default and the only implementation shipped. The real
 * policy needs {@code IQuestSettings.canUserEdit}, which does not exist yet — the operator/edit
 * permission layer is deferred, and no code may assume it is in place. Until then the server refuses
 * every mutation, so the C2S surface is fail-closed rather than accidentally permissive.</p>
 */
@FunctionalInterface
public interface MutationPermissionPolicy {
    /** Refuses everything. Production default until the permission layer lands. */
    MutationPermissionPolicy DENY_ALL = (identity, operationType) -> false;

    boolean isAllowed(PlayerIdentity identity, String operationType);
}
