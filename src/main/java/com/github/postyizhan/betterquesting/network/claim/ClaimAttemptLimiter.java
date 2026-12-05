package com.github.postyizhan.betterquesting.network.claim;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Rate limiter and de-duplicator for reward claim attempts, keyed by game tick.
 *
 * <p>This is an in-memory, single-process guard. It is not persisted and is not shared across
 * processes. All state is instance-bound and every accessor synchronizes on one private lock.</p>
 *
 * <table border="1">
 *   <caption>Admission rules for {@link #allow}</caption>
 *   <tr><th>Condition</th><th>Result</th><th>Bookkeeping</th></tr>
 *   <tr><td>Constructor argument {@code <= 0}</td><td>{@code IllegalArgumentException}</td>
 *       <td>instance is not created</td></tr>
 *   <tr><td>{@code playerId == null || questId == null}</td><td>{@code false}</td>
 *       <td>none</td></tr>
 *   <tr><td>{@code tick < 0}</td><td>{@code false}</td><td>none</td></tr>
 *   <tr><td>Same {@code (playerId, questId)} already allowed within
 *       {@code [tick - windowTicks + 1, tick]}</td><td>{@code false}</td>
 *       <td>the recorded window start is left unchanged</td></tr>
 *   <tr><td>Player already allowed {@code >= maxAttemptsPerWindow} times in the current
 *       window</td><td>{@code false}</td><td>none</td></tr>
 *   <tr><td>Player is unknown and {@code trackedPlayers() >= maxPlayers}</td>
 *       <td>{@code false} if players whose window expired have been swept and the table is still
 *       full; otherwise admitted</td>
 *       <td>expired players are removed first; active players are never evicted</td></tr>
 *   <tr><td>Otherwise</td><td>{@code true}</td>
 *       <td>player is added or updated, attempt count incremented, quest tick recorded</td></tr>
 * </table>
 *
 * <p>A player's window is considered expired when {@code tick - lastAllowedTick >= windowTicks};
 * the next admission for that player then starts a fresh window with its history cleared.
 * Rejected attempts never extend a window.</p>
 */
public final class ClaimAttemptLimiter {
    private final Object lock = new Object();
    private final int maxPlayers;
    private final int windowTicks;
    private final int maxAttemptsPerWindow;
    private final Map<UUID, PlayerAttempts> players = new HashMap<UUID, PlayerAttempts>();

    public ClaimAttemptLimiter(int maxPlayers, int windowTicks, int maxAttemptsPerWindow) {
        if (maxPlayers <= 0 || windowTicks <= 0 || maxAttemptsPerWindow <= 0) {
            throw new IllegalArgumentException("claim attempt limits must be positive");
        }
        this.maxPlayers = maxPlayers;
        this.windowTicks = windowTicks;
        this.maxAttemptsPerWindow = maxAttemptsPerWindow;
    }

    public boolean allow(UUID playerId, UUID questId, long tick) {
        if (playerId == null || questId == null || tick < 0L) {
            return false;
        }
        synchronized (lock) {
            PlayerAttempts state = players.get(playerId);
            if (state != null && isExpired(state, tick)) {
                players.remove(playerId);
                state = null;
            }
            if (state == null) {
                if (players.size() >= maxPlayers) {
                    sweepExpired(tick);
                    if (players.size() >= maxPlayers) {
                        return false;
                    }
                }
                state = new PlayerAttempts();
                players.put(playerId, state);
            } else if (state.isDuplicate(questId, tick, windowTicks)) {
                return false;
            }
            if (state.allowedCount >= maxAttemptsPerWindow) {
                return false;
            }
            state.allowedCount++;
            state.quests.put(questId, new Attempt(tick, false));
            state.lastAllowedTick = tick;
            return true;
        }
    }

    public int trackedPlayers() {
        synchronized (lock) {
            return players.size();
        }
    }

    /** Keeps a settled reply for immediate repeats without reopening the claim store. */
    void rememberSettled(UUID playerId, UUID questId) {
        synchronized (lock) {
            PlayerAttempts state = players.get(playerId);
            if (state != null) {
                state.quests.computeIfPresent(questId, (id, attempt) -> new Attempt(attempt.tick(), true));
            }
        }
    }

    boolean wasSettled(UUID playerId, UUID questId, long tick) {
        synchronized (lock) {
            PlayerAttempts state = players.get(playerId);
            Attempt attempt = state == null ? null : state.quests.get(questId);
            return attempt != null && attempt.settled() && tick >= attempt.tick()
                && tick - attempt.tick() < windowTicks;
        }
    }

    private void sweepExpired(long tick) {
        Iterator<Map.Entry<UUID, PlayerAttempts>> entries = players.entrySet().iterator();
        while (entries.hasNext()) {
            if (isExpired(entries.next().getValue(), tick)) {
                entries.remove();
            }
        }
    }

    private boolean isExpired(PlayerAttempts state, long tick) {
        return tick - state.lastAllowedTick >= windowTicks;
    }

    private static final class PlayerAttempts {
        private final Map<UUID, Attempt> quests = new HashMap<>();
        private long lastAllowedTick;
        private int allowedCount;

        private boolean isDuplicate(UUID questId, long tick, int windowTicks) {
            Attempt attempt = quests.get(questId);
            if (attempt == null) {
                return false;
            }
            long elapsed = tick - attempt.tick();
            return elapsed < windowTicks;
        }
    }

    private record Attempt(long tick, boolean settled) {}
}
