package com.github.postyizhan.betterquesting.network.station;

import com.github.postyizhan.betterquesting.network.station.StationEditPayload.Action;

/**
 * Pure, side-effect-free routing decision for inbound station edit packets
 * (channel {@code betterquesting:station_edit}), re-implementing the
 * branching of the upstream {@code NetStationEdit.onServer} handler as a
 * deterministic function of the decoded message and a few facts the caller
 * has already resolved.
 *
 * <p>This class performs <em>no</em> I/O, mutation or logging and never
 * touches a world, a player or the quest database. Everything that needs
 * those lives in the caller, which must resolve and pass in:</p>
 * <ul>
 *   <li>{@code usable}: the block at the message's coordinates exists, is a
 *       {@code TileSubmitStation}, and {@code isUseableByPlayer(sender)}
 *       passed (upstream: unowned or owned by the sender, and within 16
 *       blocks);</li>
 *   <li>{@code questAndTaskResolved}: for {@code SETUP}, the quest with the
 *       message's id and the task at its index both really exist;</li>
 *   <li>{@code unlockedAndComplete}: for {@code SETUP}, the sending player
 *       has unlocked that quest <em>and</em> that task is complete for them;
 *       the caller combines upstream's two checks
 *       ({@code quest.isUnlocked(senderId) && task.isComplete(senderId)})
 *       into this one flag.</li>
 * </ul>
 *
 * <h2>Rules</h2>
 * <ol>
 *   <li><strong>Null and unusable inputs fail closed.</strong> A
 *       {@code null} payload (what {@link StationEditCodec#decode} yields for
 *       malformed input) or {@code usable == false} yields
 *       {@link Route#IGNORE}. Upstream read missing coordinates as
 *       {@code 0}, so a malformed packet targeted the station at
 *       {@code (0,0,0)}; here the codec rejects it and this class never
 *       sees coordinates at all.</li>
 *   <li><strong>{@code RESET} needs nothing else.</strong> Upstream called
 *       {@code oss.reset()} right after the usability check, so the two
 *       resolution flags are not consulted and
 *       {@link Outcome#warnSuspicious()} is always {@code false}.</li>
 *   <li><strong>{@code SETUP} with a missing quest or task is ignored.</strong>
 *       Upstream's {@code quest != null && task != null} guard skipped the
 *       whole branch; no warning was logged.</li>
 *   <li><strong>{@code SETUP} of a locked or incomplete task still sets up,
 *       but warns.</strong> Upstream logged under the
 *       {@code "SuspiciousPackets"} marker and <em>then still</em> called
 *       {@code oss.setupTask(...)}. This class keeps that behaviour:
 *       {@link Route#SETUP} with {@code warnSuspicious == true}.</li>
 * </ol>
 *
 * <p>This class is stateless and side-effect free; it is thread-safe by
 * construction.</p>
 */
public final class StationEditRouter {

    private StationEditRouter() {
        // static utility
    }

    /**
     * The action the caller should execute.
     */
    public enum Route {
        /** Do nothing and log nothing. */
        IGNORE,
        /** Call {@code reset()} on the station. */
        RESET,
        /** Call {@code setupTask(playerId, quest, task)} on the station. */
        SETUP
    }

    /**
     * The result of a routing decision.
     *
     * @param route           the action to execute, never null
     * @param warnSuspicious  whether the caller should log the upstream
     *                        {@code "SuspiciousPackets"} warning before
     *                        executing the route; only ever {@code true} for
     *                        {@link Route#SETUP}
     */
    public record Outcome(Route route, boolean warnSuspicious) {}

    private static final Outcome IGNORE_OUTCOME = new Outcome(Route.IGNORE, false);

    private static final Outcome RESET_OUTCOME = new Outcome(Route.RESET, false);

    /**
     * Decides what the caller should do with an inbound station edit packet.
     *
     * @param payload               the decoded packet, may be {@code null}
     *                              (ignored); its coordinates are the
     *                              caller's concern and are not read here
     * @param usable                the caller has resolved that the block is
     *                              a submit station the sender may use
     * @param questAndTaskResolved  the caller has resolved that the quest
     *                              and task named by the packet both exist;
     *                              ignored for {@code RESET}
     * @param unlockedAndComplete   the caller has resolved that the sender
     *                              has unlocked the quest and completed the
     *                              task; ignored for {@code RESET}
     * @return the outcome, never null
     */
    public static Outcome decide(StationEditPayload payload, boolean usable,
                                 boolean questAndTaskResolved, boolean unlockedAndComplete) {
        if (payload == null || !usable) {
            return IGNORE_OUTCOME;
        }

        switch (payload.action()) {
            case RESET: {
                return RESET_OUTCOME;
            }
            case SETUP: {
                if (!questAndTaskResolved) {
                    return IGNORE_OUTCOME;
                }
                return new Outcome(Route.SETUP, !unlockedAndComplete);
            }
            default: {
                return IGNORE_OUTCOME;
            }
        }
    }
}
