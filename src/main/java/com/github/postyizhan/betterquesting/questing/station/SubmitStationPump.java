package com.github.postyizhan.betterquesting.questing.station;

/**
 * Platform-independent decision half of the upstream
 * {@code TileSubmitStation.updateEntity()} (BetterQuesting-master,
 * blocks/TileSubmitStation.java lines 248-314).
 * <p>
 * This class answers four questions and nothing else:
 * <ol>
 * <li>When does a tick act at all ({@link #plan}).</li>
 * <li>Which step does an acting tick perform (also {@link #plan}).</li>
 * <li>What flags does the caller raise after a submission
 * ({@link #afterSubmit}).</li>
 * <li>What does the tail of the tick do once the step is over
 * ({@link #postTick}).</li>
 * </ol>
 * The actual work is the caller's responsibility and already exists
 * elsewhere: {@code canAcceptItem} / {@code submitItem} / {@code isComplete}
 * live in {@code TaskRetrieval.submitItem} and the quest/task lookup
 * ({@code getQuest} / {@code getItemTask}) is performed by the caller against
 * the quest database. This class deliberately holds no platform types.
 * <p>
 * Upstream keeps a {@code qCached} quest lookup result. That cache only
 * affects lookup performance and never the branch decisions, so this class
 * exposes it as a single boolean ({@link TickPlan#refreshQuestCache}) telling
 * the caller whether to drop its cached lookup before resolving the quest.
 * <p>
 * Three upstream quirks are preserved on purpose:
 * <ul>
 * <li>The cache reset (line 253, {@code wtt % 20 == 0}) happens only after the
 * owner check on line 252, so a station without an owner never refreshes its
 * cache even on a multiple of 20.</li>
 * <li>{@code reset()} (lines 271 and 301) clears the station metadata but does
 * <b>not</b> touch the item slots. This matches
 * {@link SubmitStationState#reset()}, which documents the same quirk. Any
 * stack left in the input slot therefore survives the completion of a
 * task.</li>
 * <li>On the SUBMIT path that completes the task, the station is reset and
 * the description packet broadcast twice within the same tick: once by the
 * submission branch (lines 271-281, see {@link #afterSubmit}) and once by the
 * tick tail (lines 300-312, see {@link #postTick}), because the task is
 * still complete when the tail evaluates it. The duplication is genuine
 * upstream behavior and is deliberately not optimized away.</li>
 * </ul>
 * Time is taken modulo with the plain Java {@code %} operator, exactly like
 * upstream. Negative values are therefore <b>not</b> corrected to
 * {@link Math#floorMod}: {@code -10 % 10 == 0} is still treated as a due tick
 * and {@code -30 % 20 == -10} is not a cache refresh, which is identical to
 * how upstream would behave given the same world time.
 */
public final class SubmitStationPump {

    /** Tick interval in world ticks, mirroring upstream {@code wtt % 10 == 0} (line 252). */
    public static final long TICK_INTERVAL = 10L;
    /** Quest cache refresh interval in world ticks, mirroring upstream {@code wtt % 20 == 0} (line 253). */
    public static final long CACHE_REFRESH_INTERVAL = 20L;

    private SubmitStationPump() {}

    /**
     * Immutable result of {@link SubmitStationPump#plan}: whether the caller
     * should drop its cached quest lookup, and which step to run this tick.
     */
    public static final class TickPlan {

        /** What the caller should do for this tick. */
        public enum Step {
            /** Do nothing at all; the tick did not pass the entry gates. */
            SKIP,
            /** The tick acted (and may have refreshed the quest cache) but the slots or task did not allow work. */
            IDLE,
            /** The task accepts the input stack; run {@code submitItem} and feed the result into {@link #afterSubmit}. */
            SUBMIT,
            /** The task rejects the input stack; move it to the (empty) output slot (lines 287-288). */
            MOVE_TO_OUTPUT
        }

        private final boolean refreshQuestCache;
        private final Step step;

        TickPlan(boolean refreshQuestCache, Step step) {
            this.refreshQuestCache = refreshQuestCache;
            this.step = step;
        }

        /**
         * Whether the caller must clear its cached quest lookup result before
         * resolving the quest this tick (upstream {@code qCached = null},
         * line 253). Always false when {@link #step()} is {@link Step#SKIP}.
         *
         * @return true when {@code totalWorldTime % 20 == 0} and the tick passed the owner gate
         */
        public boolean refreshQuestCache() {
            return refreshQuestCache;
        }

        /**
         * @return the step to execute this tick
         */
        public Step step() {
            return step;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof TickPlan)) return false;
            TickPlan other = (TickPlan) obj;
            return refreshQuestCache == other.refreshQuestCache && step == other.step;
        }

        @Override
        public int hashCode() {
            return 31 * (refreshQuestCache ? 1231 : 1237) + (step == null ? 0 : step.hashCode());
        }

        @Override
        public String toString() {
            return "TickPlan[refreshQuestCache=" + refreshQuestCache + ", step=" + step + "]";
        }
    }

    /**
     * Immutable result of {@link SubmitStationPump#afterSubmit}: the three
     * side effects upstream raises after a submission.
     */
    public static final class SubmitOutcome {

        private final boolean resetStation;
        private final boolean broadcast;
        private final boolean needsUpdate;

        SubmitOutcome(boolean resetStation, boolean broadcast, boolean needsUpdate) {
            this.resetStation = resetStation;
            this.broadcast = broadcast;
            this.needsUpdate = needsUpdate;
        }

        /**
         * Whether the caller must run {@code reset()} on the station
         * (upstream line 271). Note that {@link SubmitStationState#reset()}
         * leaves the item slots untouched.
         *
         * @return true only when the task is complete
         */
        public boolean resetStation() {
            return resetStation;
        }

        /**
         * Whether the caller must broadcast the station description packet
         * to nearby players (upstream {@code sendToAllNearExcept(..., getDescriptionPacket())},
         * lines 273-281).
         *
         * @return true only when the task is complete
         */
        public boolean broadcast() {
            return broadcast;
        }

        /**
         * Whether the caller must mark the station as needing a sync
         * (upstream {@code needsUpdate = true}, lines 272 and 284).
         *
         * @return true when the task is complete, or when the input stack changed
         */
        public boolean needsUpdate() {
            return needsUpdate;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof SubmitOutcome)) return false;
            SubmitOutcome other = (SubmitOutcome) obj;
            return resetStation == other.resetStation && broadcast == other.broadcast
                && needsUpdate == other.needsUpdate;
        }

        @Override
        public int hashCode() {
            int result = (resetStation ? 1231 : 1237);
            result = 31 * result + (broadcast ? 1231 : 1237);
            result = 31 * result + (needsUpdate ? 1231 : 1237);
            return result;
        }

        @Override
        public String toString() {
            return "SubmitOutcome[resetStation=" + resetStation + ", broadcast=" + broadcast + ", needsUpdate="
                + needsUpdate + "]";
        }
    }

    /**
     * Decides what an {@code updateEntity()} call must do.
     * <p>
     * Branch order follows upstream lines 249-289 exactly:
     * <ol>
     * <li>Line 249: client side, not set up, or edit mode → {@link Step#SKIP}.</li>
     * <li>Line 252: {@code totalWorldTime % 10 != 0} → {@link Step#SKIP}.</li>
     * <li>Line 252: no owner → {@link Step#SKIP}. The cache reset on line 253
     * sits inside the owner check, so it does not happen.</li>
     * <li>Line 253: {@code refreshQuestCache = totalWorldTime % 20 == 0},
     * regardless of the step that follows.</li>
     * <li>Line 261: quest, task and input stack present and output slot
     * empty, otherwise {@link Step#IDLE}.</li>
     * <li>Line 265: {@code canAccept} → {@link Step#SUBMIT}, else
     * {@link Step#MOVE_TO_OUTPUT} (lines 287-288).</li>
     * </ol>
     * {@code canAccept} is only consulted on the last branch; it is ignored
     * whenever the step is {@link Step#IDLE} or {@link Step#SKIP}.
     * <p>
     * Modulo uses Java's {@code %} operator (possibly negative remainder), as
     * upstream does. For non-negative world times the behavior is the usual
     * every-10-ticks cadence; for negative values the result matches whatever
     * the upstream expression would yield, e.g. {@code -10 % 10 == 0} is a due
     * tick while {@code -30 % 20 == -10} is not a cache refresh.
     *
     * @param clientSide       {@code worldObj.isRemote}
     * @param setup            {@code isSetup()}
     * @param editMode         {@code QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE)}
     * @param totalWorldTime   {@code worldObj.getTotalWorldTime()}
     * @param ownerPresent     {@code owner != null}
     * @param questPresent     {@code getQuest() != null}
     * @param taskPresent      {@code getItemTask() != null}
     * @param inputPresent     {@code itemStack[SLOT_INPUT] != null}
     * @param outputPresent    {@code itemStack[SLOT_OUTPUT] != null}
     * @param canAccept        {@code t.canAcceptItem(owner, getQuest(), inStack)}
     * @return the plan for this tick; never null
     */
    public static TickPlan plan(boolean clientSide, boolean setup, boolean editMode, long totalWorldTime,
                                boolean ownerPresent, boolean questPresent, boolean taskPresent,
                                boolean inputPresent, boolean outputPresent, boolean canAccept) {
        if (!shouldTick(clientSide, setup, editMode, totalWorldTime, ownerPresent)) {
            return new TickPlan(false, TickPlan.Step.SKIP);
        }
        // Line 253: evaluated before the quest is looked up, independent of the step below.
        boolean refresh = totalWorldTime % CACHE_REFRESH_INTERVAL == 0;
        // Line 261: all four slot/task conditions must hold.
        if (!(questPresent && taskPresent && inputPresent && !outputPresent)) {
            return new TickPlan(refresh, TickPlan.Step.IDLE);
        }
        // Line 265: accepted stacks are submitted, rejected ones move to the output slot.
        return new TickPlan(refresh, canAccept ? TickPlan.Step.SUBMIT : TickPlan.Step.MOVE_TO_OUTPUT);
    }

    /** Lets a station apply the tick gates before looking up the task or matching a stack. */
    public static boolean shouldTick(boolean clientSide, boolean setup, boolean editMode,
                                     long totalWorldTime, boolean ownerPresent) {
        return !clientSide && setup && !editMode && totalWorldTime % TICK_INTERVAL == 0 && ownerPresent;
    }

    /**
     * Immutable result of {@link SubmitStationPump#postTick}: the three side
     * effects of the tail of {@code updateEntity()}.
     */
    public static final class PostTick {

        private final boolean markQuestDirty;
        private final boolean resetStation;
        private final boolean broadcast;

        PostTick(boolean markQuestDirty, boolean resetStation, boolean broadcast) {
            this.markQuestDirty = markQuestDirty;
            this.resetStation = resetStation;
            this.broadcast = broadcast;
        }

        /**
         * Whether the caller must flag the quest as dirty on the owner's quest
         * cache (upstream {@code qc.markQuestDirty(questID)}, line 296). The
         * caller is responsible for clearing its {@code needsUpdate} flag: the
         * upstream code clears it before this check regardless of the result.
         *
         * @return {@code needsUpdate && questPresent && questCachePresent}
         */
        public boolean markQuestDirty() {
            return markQuestDirty;
        }

        /**
         * Whether the caller must run {@code reset()} on the station
         * (upstream line 301). As everywhere else, {@code reset()} does not
         * touch the item slots.
         *
         * @return {@code taskPresent && taskComplete}
         */
        public boolean resetStation() {
            return resetStation;
        }

        /**
         * Whether the caller must broadcast the station description packet to
         * nearby players (upstream
         * {@code sendToAllNearExcept(..., getDescriptionPacket())}, lines
         * 302-311). Always equal to {@link #resetStation()}: both sit in the
         * same branch, reset first, then broadcast.
         *
         * @return the same value as {@link #resetStation()}
         */
        public boolean broadcast() {
            return broadcast;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof PostTick)) return false;
            PostTick other = (PostTick) obj;
            return markQuestDirty == other.markQuestDirty && resetStation == other.resetStation
                && broadcast == other.broadcast;
        }

        @Override
        public int hashCode() {
            int result = (markQuestDirty ? 1231 : 1237);
            result = 31 * result + (resetStation ? 1231 : 1237);
            result = 31 * result + (broadcast ? 1231 : 1237);
            return result;
        }

        @Override
        public String toString() {
            return "PostTick[markQuestDirty=" + markQuestDirty + ", resetStation=" + resetStation + ", broadcast="
                + broadcast + "]";
        }
    }

    /**
     * Decides the tail of an acting tick (upstream lines 292-312), which runs
     * after the step decided by {@link #plan} has been executed. It must be
     * called for every tick whose step is not {@link Step#SKIP}.
     * <p>
     * Three upstream facts shape this method:
     * <ol>
     * <li>The tail runs at the <b>end</b> of the tick and is independent of
     * the step that preceded it. {@code t} is the local task fetched at the
     * top of the tick (line 255), so the tail also runs when the step was
     * {@link Step#IDLE} (e.g. the output slot is occupied) or
     * {@link Step#MOVE_TO_OUTPUT}; it is skipped only when the whole tick was
     * skipped.</li>
     * <li>On the SUBMIT path that completes the task, {@link #afterSubmit}
     * has already requested one reset and one broadcast. The task is still
     * complete at this point of the same tick, so upstream resets and
     * broadcasts a second time here. That duplication is genuine upstream
     * behavior and must not be optimized away by the caller.</li>
     * <li>{@code reset()} does not clear the item slots, consistent with
     * {@link SubmitStationState#reset()}.</li>
     * </ol>
     * <b>Wiring caveat:</b> on the SUBMIT path that completes the task, the
     * caller resets the station before this method runs (line 271), which
     * clears {@code questID}. Upstream then passes that already-cleared field to
     * {@code qc.markQuestDirty(questID)} on line 296, so the dirty mark is lost
     * for that tick. If the platform layer wants the completion to mark the
     * quest dirty, it must keep a {@code questID} snapshot from before the reset
     * and pass it instead; this class only reports whether the mark should
     * happen, not which id to use.
     * The two decisions are independent: a pending {@code needsUpdate} and a
     * completed task can both hold, in which case all of
     * {@link PostTick#markQuestDirty()}, {@link PostTick#resetStation()} and
     * {@link PostTick#broadcast()} are true.
     *
     * @param needsUpdate       the station's pending {@code needsUpdate} flag
     *                          (line 292); the caller clears it afterwards
     * @param questPresent      {@code q != null}, the quest entry resolved at the top of the tick
     * @param questCachePresent {@code qc != null}, whether the owning player is online and carries a QuestCache
     * @param taskPresent       {@code t != null}, the item task resolved at the top of the tick
     * @param taskComplete      {@code t.isComplete(owner)} evaluated at the tail
     * @return the tail plan; never null
     */
    public static PostTick postTick(boolean needsUpdate, boolean questPresent, boolean questCachePresent,
                                    boolean taskPresent, boolean taskComplete) {
        // Line 292: a pending update is drained and, when both quest and cache exist, marks the quest dirty.
        boolean markDirty = needsUpdate && questPresent && questCachePresent;
        // Line 300: a present task that is complete resets the station and re-broadcasts its description.
        boolean reset = taskPresent && taskComplete;
        return new PostTick(markDirty, reset, reset);
    }

    /**
     * Decides the side effects of a completed submission.
     * <p>
     * Mirrors upstream lines 270-285: when the task is complete the station is
     * reset, flagged for update, and a description packet is broadcast - all
     * three in the same branch. Otherwise only the input-change check on line
     * 283 applies, producing {@code needsUpdate} alone.
     * <p>
     * The caller computes {@code inputChanged} per line 283:
     * {@code itemStack[SLOT_INPUT] == null || !itemStack[SLOT_INPUT].equals(beforeStack)}.
     *
     * @param taskComplete  {@code t.isComplete(owner)} after the submission
     * @param inputChanged   whether the input stack is now null or differs from the pre-submission copy
     * @return the outcome; never null
     */
    public static SubmitOutcome afterSubmit(boolean taskComplete, boolean inputChanged) {
        if (taskComplete) {
            return new SubmitOutcome(true, true, true);
        }
        return new SubmitOutcome(false, false, inputChanged);
    }
}
