package com.github.postyizhan.betterquesting.network.station;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * An immutable value object representing one submit station edit wire message
 * (the message type handled by upstream {@code NetStationEdit} on channel
 * {@code betterquesting:station_edit}).
 *
 * <p>Field availability depends on the {@link Action}:</p>
 * <ul>
 *   <li>{@code x}/{@code y}/{@code z} locate the {@code TileSubmitStation}
 *       every action targets;</li>
 *   <li>{@code questId} and {@code taskId} are meaningful only for
 *       {@link Action#SETUP}.</li>
 * </ul>
 *
 * <p>Invariants: {@code action} is never {@code null}; {@code questId} is
 * non-{@code null} only for {@link Action#SETUP} (it is {@code null} for
 * {@link Action#RESET}), and {@code taskId} is meaningful only for
 * {@link Action#SETUP}. Coordinates are carried verbatim and are not range
 * checked here; the caller that resolves the tile entity decides what is in
 * range.</p>
 *
 * <p>Note on equality: {@code equals}/{@code hashCode} are deliberately not
 * implemented, consistent with the other network payload types. Identity
 * comparison is the only supported semantics.</p>
 */
public final class StationEditPayload {

    private final Action action;
    private final UUID questId;
    private final int taskId;
    private final int x;
    private final int y;
    private final int z;

    /**
     * Sole constructor; normalizes the action-dependent fields so the
     * documented invariants hold for every instance.
     *
     * <p>Normalization is silent on purpose, matching {@code QuestEditPayload}:
     * a network decoder or platform caller that fills a field the action does
     * not use is a harmless redundancy, not a protocol error. Concretely,
     * for {@link Action#RESET} {@code questId} is replaced with {@code null}
     * and {@code taskId} with {@code 0}, whatever was passed in.
     * {@code encode} would ignore those fields anyway; normalizing keeps
     * {@link #questId()} and {@link #taskId()} honest.</p>
     *
     * @param action  the action, never null
     * @param questId the quest holding the task to set up; required for
     *                 {@link Action#SETUP}, ignored (even when {@code null})
     *                 for {@link Action#RESET}
     * @param taskId  the task id as the quest's task database resolves it;
     *                meaningful only for {@link Action#SETUP}, otherwise
     *                replaced with 0
     * @param x       the station's block x coordinate
     * @param y       the station's block y coordinate
     * @param z       the station's block z coordinate
     * @throws NullPointerException if {@code action} is null, or if
     *                              {@code questId} is null for
     *                              {@link Action#SETUP}
     */
    public StationEditPayload(Action action, UUID questId, int taskId, int x, int y, int z) {
        this.action = Objects.requireNonNull(action, "action");
        boolean isSetup = action == Action.SETUP;
        this.questId = isSetup ? Objects.requireNonNull(questId, "questId") : null;
        this.taskId = isSetup ? taskId : 0;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /**
     * @return the requested action, never null
     */
    public Action action() {
        return action;
    }

    /**
     * @return the quest holding the task to set up; {@code null} for
     *         {@link Action#RESET}
     */
    public UUID questId() {
        return questId;
    }

    /**
     * @return the task id inside {@link #questId()}; {@code 0} for
     *         {@link Action#RESET}
     */
    public int taskId() {
        return taskId;
    }

    /**
     * @return the station's block x coordinate
     */
    public int x() {
        return x;
    }

    /**
     * @return the station's block y coordinate
     */
    public int y() {
        return y;
    }

    /**
     * @return the station's block z coordinate
     */
    public int z() {
        return z;
    }

    /**
     * The two submit station actions carried by the upstream wire protocol.
     */
    public enum Action {
        RESET(0),
        SETUP(1);

        private final int wireCode;

        Action(int wireCode) {
            this.wireCode = wireCode;
        }

        /**
         * @return the integer written to the {@code "action"} tag
         */
        public int wireCode() {
            return wireCode;
        }

        /**
         * @param code the raw {@code "action"} value
         * @return the matching action, or empty for any code outside 0..1
         */
        public static Optional<Action> fromWireCode(int code) {
            for (Action action : values()) {
                if (action.wireCode == code) {
                    return Optional.of(action);
                }
            }
            return Optional.empty();
        }
    }
}
