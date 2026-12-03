package com.github.postyizhan.betterquesting.network.claim;

import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Server-side entry point for one received reward claim frame.
 *
 * <p>Each instance is a pure function of its constructor collaborators plus the mutable state of
 * the {@link ClaimAttemptLimiter}; it holds no per-call state of its own. The limiter and the
 * clock are injected so that the pacing rules can be exercised deterministically in tests, and
 * {@code handle} never touches the network stack: it takes the raw frame bytes in and returns the
 * raw result bytes to send back, or nothing. The packet handler that feeds it stays the only
 * place where custom payloads and player entities appear.</p>
 *
 * <p>{@code handle} runs these steps in order and stops at the first one that applies:</p>
 * <table border="1">
 *   <caption>Steps of {@link #handle}</caption>
 *   <tr><th>#</th><th>Condition</th><th>Result</th><th>Side effects</th></tr>
 *   <tr><td>1</td><td>{@code frame == null || playerId == null}</td>
 *       <td>{@link Optional#empty()}</td><td>none; the frame is dropped without a reply</td></tr>
 *   <tr><td>2</td><td>{@link RewardClaimCodec#decodeRequest} returns empty</td>
 *       <td>{@link Optional#empty()}</td>
 *       <td>none; a malformed frame is neither answered nor counted by the limiter, and the
 *           clock is not read</td></tr>
 *   <tr><td>3</td><td>{@code !limiter.allow(playerId, request.questId(), tick)}, where
 *       {@code tick = clock.getAsLong()}</td>
 *       <td>encoded {@link RewardClaimStatus#REJECTED} for {@code request.questId()}</td>
 *       <td>the limiter records nothing for a refused attempt; the quest lookup and the
 *           {@link RewardClaimTarget} are never touched</td></tr>
 *   <tr><td>4</td><td>otherwise</td>
 *       <td>encoded {@link RewardClaimDispatcher#dispatch} outcome</td>
 *       <td>the limiter has recorded the attempt before the dispatch runs</td></tr>
 *   <tr><td>5</td><td>{@link RewardClaimCodec#encodeResult} throws a
 *       {@link RuntimeException}</td>
 *       <td>{@link Optional#empty()}</td><td>none beyond those of the step that produced the
 *           result</td></tr>
 * </table>
 *
 * <p>Step 3 is the only observable signal of rate limiting: a throttled client receives a
 * {@code REJECTED} result that is indistinguishable on the wire from a {@code REJECTED} handed
 * out by the dispatcher for an unknown quest. Because the limiter refuses a negative tick, a
 * clock that returns a value below zero also leads to {@code REJECTED} here.</p>
 *
 * <p>An attempt that is admitted by the limiter but then refused by the dispatcher still counts
 * against the player's budget: step 3 runs before step 4, so the count is kept even when nothing
 * is handed out.</p>
 *
 * <p>Step 5 fails closed: if a result cannot be turned into bytes, nothing is sent rather than
 * a truncated or partial frame. Only encoding is guarded. A {@link RuntimeException} thrown by
 * the quest lookup is already turned into {@code REJECTED} by the dispatcher, and an exception
 * thrown by a quest or a reward is a bug that must surface, not untrusted input to hide; those
 * are deliberately allowed to propagate out of {@code handle}. The same holds for the clock: an
 * exception from {@code clock.getAsLong()} propagates before the limiter is consulted.</p>
 *
 * <p>{@code playerId} must be the server-resolved identity of the sending player, never a value
 * taken from the frame. Like the dispatcher, this service is not thread-safe by itself; the
 * caller runs on the server main thread.</p>
 */
public final class RewardClaimService {
    private final ClaimAttemptLimiter limiter;
    private final RewardClaimDispatcher.QuestLookup lookup;
    private final RewardClaimTarget target;
    private final LongSupplier clock;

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
        this.limiter = Objects.requireNonNull(limiter, "limiter");
        this.lookup = Objects.requireNonNull(lookup, "lookup");
        this.target = Objects.requireNonNull(target, "target");
        this.clock = Objects.requireNonNull(clock, "clock");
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
        long tick = clock.getAsLong();
        if (!limiter.allow(playerId, request.questId(), tick)) {
            return encode(new RewardClaimResult(request.questId(), RewardClaimStatus.REJECTED));
        }
        return encode(RewardClaimDispatcher.dispatch(request, playerId, lookup, target));
    }

    private static Optional<byte[]> encode(RewardClaimResult result) {
        try {
            return Optional.of(RewardClaimCodec.encodeResult(result));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }
}
