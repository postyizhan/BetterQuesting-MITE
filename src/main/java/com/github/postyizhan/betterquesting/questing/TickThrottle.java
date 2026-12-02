package com.github.postyizhan.betterquesting.questing;

/**
 * Pure rate limiting for the platform tick hook: decides on which game ticks a poll-driven action
 * runs. Nothing here depends on a game object, a world or a player; the caller supplies the tick
 * counter and the interval. The interval is also given by the caller, e.g. {@code 20} for once per
 * second, and is not stored anywhere on this class.
 * <p>
 * A non-positive interval disables the throttle: {@link #shouldRun(long, int)} then never fires
 * and {@link #ticksUntilNext(long, int)} reports {@code -1} ("no next trigger") instead of a tick
 * count.
 * <p>
 * Negative tick counters are rejected: {@link #shouldRun(long, int)} returns {@code false} for them
 * and {@link #ticksUntilNext(long, int)} treats them as {@code 0}. Callers that may observe a
 * negative counter must not rely on a trigger happening for it.
 */
public final class TickThrottle {
    private TickThrottle() {
    }

    /**
     * Whether the poll-driven action runs on the given tick.
     * <p>
     * The action runs when {@code tick} is a multiple of {@code intervalTicks}, including
     * {@code tick == 0}.
     *
     * @param tick the current tick counter; negative values never run
     * @param intervalTicks the interval in ticks; {@code <= 0} disables the throttle
     * @return {@code true} when the action should run on this tick, otherwise {@code false}
     */
    public static boolean shouldRun(long tick, int intervalTicks) {
        if (intervalTicks <= 0 || tick < 0) return false;
        return tick % intervalTicks == 0;
    }

    /**
     * Returns the number of ticks until the next tick for which {@link #shouldRun(long, int)}
     * would return {@code true}. A negative {@code tick} is clamped to {@code 0} first, so
     * {@code ticksUntilNext(-3, 20)} returns {@code 0}.
     * The result is never larger than {@code intervalTicks} and is {@code 0} only for a tick on a
     * trigger point (including a clamped negative tick).
     *
     * @param tick the current tick counter; negative values are treated as {@code 0}
     * @param intervalTicks the interval in ticks; {@code <= 0} reports {@code -1}
     * @return the distance in ticks to the next trigger point, or {@code -1} when the throttle is
     *         disabled
     */
    public static long ticksUntilNext(long tick, int intervalTicks) {
        if (intervalTicks <= 0) return -1;
        if (tick < 0) tick = 0;
        long offset = tick % intervalTicks;
        return offset == 0 ? 0 : intervalTicks - offset;
    }
}
