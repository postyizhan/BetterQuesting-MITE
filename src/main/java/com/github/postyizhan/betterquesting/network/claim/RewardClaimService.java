package com.github.postyizhan.betterquesting.network.claim;

import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.storage.QuestClaimPersistence;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;

/** Applies connection identity and admission limits before dispatching server claims. */
public final class RewardClaimService {
    private final ClaimAttemptLimiter limiter;
    private final RewardClaimDispatcher.QuestLookup lookup;
    private final RewardClaimTarget target;
    private final LongSupplier clock;
    private final QuestClaimPersistence claims;
    private final LootRegistry loot;
    private final boolean durable;

    /**
     * @param limiter admission control keyed by player, quest and tick
     * @param lookup resolves the requested quest id to a loaded quest
     * @param target the player-side capabilities used for the payout
     * @param clock supplies the current game tick; read at most once per non-empty, decodable
     *        frame
     * @throws NullPointerException if any argument is {@code null}
     */
    public RewardClaimService(ClaimAttemptLimiter limiter, RewardClaimDispatcher.QuestLookup lookup,
                              RewardClaimTarget target, LongSupplier clock) {
        this(limiter, lookup, target, clock, null, null, false);
    }

    /**
     * Enables durable payouts. A null store means the world is unavailable for claims.
     */
    public RewardClaimService(ClaimAttemptLimiter limiter, RewardClaimDispatcher.QuestLookup lookup,
                              RewardClaimTarget target, LongSupplier clock, QuestClaimPersistence claims) {
        this(limiter, lookup, target, clock, claims, null);
    }

    public RewardClaimService(ClaimAttemptLimiter limiter, RewardClaimDispatcher.QuestLookup lookup,
                              RewardClaimTarget target, LongSupplier clock, QuestClaimPersistence claims, LootRegistry loot) {
        this(limiter, lookup, target, clock, claims, loot, true);
    }

    private RewardClaimService(ClaimAttemptLimiter limiter, RewardClaimDispatcher.QuestLookup lookup,
                               RewardClaimTarget target, LongSupplier clock,
                               QuestClaimPersistence claims, LootRegistry loot, boolean durable) {
        this.limiter = Objects.requireNonNull(limiter, "limiter");
        this.lookup = Objects.requireNonNull(lookup, "lookup");
        this.target = Objects.requireNonNull(target, "target");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.claims = claims;
        this.loot = loot;
        this.durable = durable;
    }

    /**
     * Processes one received frame.
     *
     * @param playerId the server-resolved identity of the sending player
     * @param frame the raw request bytes
     * @return the encoded result frame to send back, or {@link Optional#empty()} when the frame
     *         is dropped without a reply
     */
    public Optional<byte[]> handle(UUID playerId, byte[] frame) {
        if (frame == null || playerId == null) {
            return Optional.empty();
        }
        Optional<RewardClaimRequest> decoded = RewardClaimCodec.decodeRequest(frame);
        if (!decoded.isPresent()) {
            return Optional.empty();
        }
        RewardClaimRequest request = decoded.get();
        if (durable && (claims == null || !RewardClaimPermissionPolicy.allowsSelf(playerId, target.playerId()))) {
            return encode(new RewardClaimResult(request.questId(), RewardClaimStatus.REJECTED));
        }
        return encode(process(playerId, request));
    }

    /** Runs an opt-in administrator request using the online beneficiary's server-resolved identity. */
    public RewardClaimStatus claimOnBehalfOf(UUID administratorId, boolean administrator, boolean enabled, UUID questId) {
        UUID beneficiary = target.playerId();
        if (claims == null || !RewardClaimPermissionPolicy.allowsProxy(administratorId, beneficiary, administrator, enabled)) {
            return RewardClaimStatus.REJECTED;
        }
        return process(beneficiary, new RewardClaimRequest(questId, RewardClaimRequest.NO_CHOICE)).status();
    }

    private RewardClaimResult process(UUID playerId, RewardClaimRequest request) {
        long tick = clock.getAsLong();
        boolean admitted = limiter.allow(playerId, request.questId(), tick);
        if (!admitted && !durable) {
            return new RewardClaimResult(request.questId(), RewardClaimStatus.REJECTED);
        }
        if (!admitted && limiter.wasSettled(playerId, request.questId(), tick)) {
            return new RewardClaimResult(request.questId(), RewardClaimStatus.ALREADY_CLAIMED);
        }
        RewardClaimResult result = RewardClaimDispatcher.dispatch(request, playerId, lookup, target, admitted, claims, loot);
        if (admitted && durable && switch (result.status()) {
            case CLAIMED, ALREADY_CLAIMED -> true;
            default -> false;
        }) {
            limiter.rememberSettled(playerId, request.questId());
        }
        return result;
    }

    private static Optional<byte[]> encode(RewardClaimResult result) {
        try {
            return Optional.of(RewardClaimCodec.encodeResult(result));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }
}
