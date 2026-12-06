package com.github.postyizhan.betterquesting.network.claim;

import java.util.UUID;

/** Claim authority follows the authenticated player's own progress and payout target. */
final class RewardClaimPermissionPolicy {
    private RewardClaimPermissionPolicy() {}

    static boolean allowsSelf(UUID senderId, UUID targetId) {
        return senderId != null && senderId.equals(targetId);
    }

    static boolean allowsProxy(UUID senderId, UUID targetId, boolean administrator, boolean enabled) {
        return enabled && administrator && senderId != null && targetId != null;
    }
}
