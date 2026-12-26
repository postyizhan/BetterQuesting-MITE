package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.questing.QuestTickDriver;
import com.github.postyizhan.betterquesting.questing.QuestTickDriver.TaskRef;
import com.github.postyizhan.betterquesting.questing.TickThrottle;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/** Connection-scoped polling state. All observations and mutations run on the server thread. */
final class QuestPollingBridge {
    private static final int INTERVAL = 20;
    private final QuestEventBridge events;
    private final Map<Object, PlayerPoll> players = new IdentityHashMap<>();

    QuestPollingBridge(QuestEventBridge events) {
        this.events = events;
    }

    static boolean shouldPoll(int tick) {
        return TickThrottle.shouldRun(Integer.toUnsignedLong(tick), INTERVAL);
    }

    void connected(Object connection, XpReading xp, Map<String, ScoreReading> scores) {
        players.put(connection, new PlayerPoll(xp, scores));
    }

    void disconnected(Object connection) {
        players.remove(connection);
    }

    void reset() {
        players.clear();
    }

    void poll(int tick, List<TaskRef> tasks, PlayerView view) {
        if (!view.actor().canProgress()) {
            disconnected(view.connection());
            return;
        }
        if (!shouldPoll(tick)) return;
        PlayerPoll state = players.computeIfAbsent(view.connection(), ignored ->
            new PlayerPoll(view.xp().read().get(), view.initialScores().get()));
        if (state.lastTick == tick) return;
        state.lastTick = tick;
        state.experience.observe(view.xp().read().get());
        UUID source = view.actor().id();
        var batch = events.new Batch(tick, source);
        state.cursor = QuestTickDriver.visitTasks(tasks, state.cursor, QuestEventBridge.TASKS_PER_PLAYER_TICK, ref -> {
            if (!events.reserve(tick, source)) return false;
            apply(ref, view, state, batch, false);
            return true;
        });
        batch.finish();
    }

    /**
     * Immediate manual poll triggered by {@code DETECT} without requiring {@code tick % 20 == 0}
     * and without clobbering {@code state.lastTick} used by the scheduled tick poller.
     */
    boolean pollNow(int tick, List<TaskRef> tasks, PlayerView view) {
        return pollNow(tick, tasks, view, false);
    }

    boolean pollNow(int tick, List<TaskRef> tasks, PlayerView view, boolean ignoreLock) {
        if (!view.actor().canProgress()) {
            disconnected(view.connection());
            return false;
        }
        PlayerPoll state = players.computeIfAbsent(view.connection(), ignored ->
            new PlayerPoll(view.xp().read().get(), view.initialScores().get()));
        state.experience.observe(view.xp().read().get());
        UUID source = view.actor().id();
        var batch = events.new Batch(tick, source, ignoreLock);
        QuestTickDriver.visitTasks(tasks, 0, Math.min(tasks.size(), QuestEventBridge.TASKS_PER_PLAYER_TICK), ref -> {
            if (!events.reserve(tick, source)) return false;
            apply(ref, view, state, batch, ignoreLock);
            return true;
        });
        return batch.finish();
    }

    private void apply(TaskRef ref, PlayerView view, PlayerPoll state, QuestEventBridge.Batch batch,
                       boolean ignoreLock) {
        if (ref.task() instanceof TaskXP xp) {
            long gain = state.experience.gainFor(xp);
            if (gain <= 0 || !batch.hasEligibleRecipient(ref)) return;
            if (xp.consume) {
                UUID source = view.actor().id();
                if (!events.eligible(ref, source, ignoreLock)) return;
                long remaining = xp.remainingGain(source);
                if (remaining == 0) {
                    batch.share(ref, player -> xp.remainingGain(player) == 0 && xp.applyEarnedXp(player, 1), true);
                    return;
                }
                gain = state.experience.spend(view.xp(), xp.levels, Math.min(gain, remaining));
            }
            if (gain > 0) {
                long earned = gain;
                batch.share(ref, player -> xp.applyEarnedXp(player, earned), true);
            }
        } else if (ref.task() instanceof TaskScoreboard score) {
            if (score.scoreName == null || score.scoreName.isEmpty()) return;
            ScoreReading reading = view.score().apply(score.scoreName);
            if (state.changed(score, reading)) batch.share(ref, player -> score.applyScore(player, reading.points()), true);
        } else if (batch.hasEligibleRecipient(ref)) {
            if (ref.task() instanceof TaskLocation location && (location.structure == null || location.structure.isEmpty())) {
                boolean matched = location.isWithinRange(view.dimension(), view.x(), view.y(), view.z())
                    && view.locationFilters().test(location);
                if (matched != location.invert) batch.share(ref, player -> location.applyPosition(player, matched), true);
            } else if (ref.task() instanceof TaskMeeting meeting) {
                int count = view.meeting().applyAsInt(meeting);
                if (meeting.reachedBy(count)) batch.share(ref, player -> meeting.applyMeeting(player, count), true);
            }
        }
    }

    record PlayerView(Actor actor, Object connection, int dimension, double x, double y, double z,
                      ExperienceAccess xp, Supplier<Map<String, ScoreReading>> initialScores,
                      Function<String, ScoreReading> score, Predicate<TaskLocation> locationFilters,
                      ToIntFunction<TaskMeeting> meeting) {}

    record ScoreReading(Object objective, Integer points) {}
    record ExperienceAccess(Supplier<XpReading> read, IntUnaryOperator levelAt, IntUnaryOperator requiredPoints,
                            IntConsumer spend) {}
    record XpReading(int points, int level) {
        XpReading {
            points = Math.max(0, points);
            level = Math.max(0, level);
        }
    }

    private static final class PlayerPoll {
        private final Experience experience;
        private final Map<String, ScoreReading> initialScores;
        private final Map<TaskScoreboard, ScoreBaseline> scores = new WeakHashMap<>();
        private long lastTick = Long.MIN_VALUE;
        private int cursor;

        private PlayerPoll(XpReading xp, Map<String, ScoreReading> scores) {
            this.experience = new Experience(xp);
            this.initialScores = Map.copyOf(scores);
        }

        private boolean changed(TaskScoreboard task, ScoreReading now) {
            String name = task.scoreName;
            ScoreBaseline last = scores.put(task, new ScoreBaseline(name, now));
            if (now == null || now.points() == null) return false;
            if (last != null && !name.equals(last.name())) return false;
            ScoreReading old = last == null ? initialScores.get(name) : last.reading();
            if (old != null && old.objective() != now.objective()) return false;
            int previous = old == null || old.points() == null ? 0 : old.points();
            return now.points() != previous;
        }
    }

    private record ScoreBaseline(String name, ScoreReading reading) {}

    private static final class Experience {
        private final Map<TaskXP, Long> seen = new WeakHashMap<>();
        private XpReading last;
        private long earnedPoints;
        private long earnedLevels;
        private int availablePoints;
        private int availableLevels;

        private Experience(XpReading initial) {
            last = initial;
        }

        private void observe(XpReading current) {
            int points = current.points() - last.points();
            int levels = current.level() - last.level();
            earnedPoints += Math.max(0, points);
            earnedLevels += Math.max(0, levels);
            updateBalance(current, points, levels);
        }

        private long gainFor(TaskXP task) {
            long total = task.levels ? earnedLevels : earnedPoints;
            Long previous = seen.put(task, total);
            return total - (previous == null ? 0L : previous);
        }

        private long spend(ExperienceAccess xp, boolean levels, long requested) {
            if (requested <= 0 || availablePoints == 0) return 0;
            int cost = (int) Math.min(requested, availablePoints);
            if (levels) {
                int minLevel = Math.max(0, xp.levelAt().applyAsInt(last.points() - availablePoints));
                int units = (int) Math.min(requested, Math.min(availableLevels, last.level() - minLevel));
                if (units <= 0) return 0;
                // Lose exactly the requested number of native levels, retaining as many points as possible.
                int threshold = xp.requiredPoints().applyAsInt(last.level() - units + 1);
                cost = last.points() - threshold + 1;
            }
            if (cost <= 0 || cost > availablePoints) return 0;
            XpReading before = last;
            xp.spend().accept(cost);
            XpReading after = xp.read().get();
            int points = after.points() - before.points();
            int levelChange = after.level() - before.level();
            // A deduction changes the wallet without changing any task's earned XP baseline.
            updateBalance(after, points, levelChange);
            return Math.max(0, levels ? -levelChange : -points);
        }

        private void updateBalance(XpReading current, int points, int levels) {
            availablePoints = (int) Math.max(0, Math.min((long) availablePoints + points, current.points()));
            availableLevels = (int) Math.max(0, Math.min((long) availableLevels + levels, current.level()));
            last = current;
        }
    }
}
