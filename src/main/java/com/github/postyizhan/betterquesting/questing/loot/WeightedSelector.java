package com.github.postyizhan.betterquesting.questing.loot;

import java.util.List;

/**
 * A pure, generic port of the weighted-selection algorithm used by the upstream
 * {@code bq_standard.rewards.loot.LootGroup#getRandomReward(Random)} and
 * {@code bq_standard.rewards.loot.LootGroup#getTotalWeight()}.
 *
 * <p>This utility exists so that the later loot-group port does not introduce a
 * second, subtly different implementation of the same rolling logic. It operates
 * on an ordered list of {@link Candidate} values and reproduces the upstream
 * behaviour exactly, including its quirks:</p>
 *
 * <ul>
 *   <li>Weights are summed with plain {@code int} arithmetic in list order.
 *       A sum that exceeds {@link Integer#MAX_VALUE} (or underflows
 *       {@link Integer#MIN_VALUE}) wraps around, exactly as the upstream code
 *       does; callers keeping weights sane are expected.</li>
 *   <li>Weights are not validated: zero and negative weights are accepted and
 *       processed as-is. With negative weights the running sum can decrease.</li>
 *   <li>The mapping from a roll to an index is defined solely by the algorithm
 *       documented on {@link #selectIndex(List, float)}. Do not model it as
 *       exact half-open intervals: the running sum is widened to {@code float}
 *       at the comparison (so sums above {@code 2^24} can lose integer
 *       precision) and the {@code int} total can wrap.</li>
 *   <li>{@link Float#NaN} never satisfies the comparison, therefore a NaN
 *       threshold yields {@code -1}.</li>
 * </ul>
 *
 * <p>This class is stateless: it holds no mutable data, performs no I/O and has
 * no side effects. All methods are static and thread-safe by construction. The
 * lists passed in are never modified.</p>
 */
public final class WeightedSelector {

    /**
     * A single weighted entry considered during selection.
     *
     * @param value  the arbitrary payload; may be {@code null} if the caller does
     *               not need a payload (selection works on indices alone)
     * @param weight the relative selection weight; not validated, may be zero
     *               or negative, matching upstream behaviour
     */
    public record Candidate<T>(T value, int weight) {}

    private WeightedSelector() {
        // utility class; never instantiated
    }

    /**
     * Computes the total weight of the given candidates using plain {@code int}
     * addition in list order, exactly like the upstream {@code getTotalWeight()}.
     *
     * <p>This is the upstream {@code int} arithmetic: a sum that exceeds
     * {@link Integer#MAX_VALUE} wraps around to negative values (and vice versa).
     * The upstream code has the same exposure, and callers keeping weights sane
     * are expected. No clamping or widening is performed on purpose so that this
     * port stays behaviourally identical to upstream.</p>
     *
     * <p>A {@code null} list or an empty list yields {@code 0}. A {@code null}
     * element is a caller bug: this method throws
     * {@link NullPointerException} rather than skipping it, because skipping
     * would shift the indices later returned by {@link #selectIndex(List, float)}.</p>
     *
     * @param candidates the ordered list of candidates; may be {@code null}; not
     *                   modified by this method
     * @param <T>        the candidate payload type
     * @return the summed weight in list order, or {@code 0} for a
     *         {@code null}/empty list
     * @throws NullPointerException if the list contains a {@code null} element
     */
    public static <T> int totalWeight(List<Candidate<T>> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return 0;
        }

        int total = 0;
        for (Candidate<T> candidate : candidates) {
            total += candidate.weight();
        }
        return total;
    }

    /**
     * Selects the index of a candidate using the upstream running-sum rule.
     *
     * <p>The algorithm is exactly:</p>
     *
     * <pre>{@code
     * if (candidates == null || candidates.isEmpty()) {
     *     return -1;
     * }
     * int total = totalWeight(candidates);
     * float r = roll * total;
     * int cnt = 0;
     * for (int i = 0; i < candidates.size(); i++) {
     *     cnt += candidates.get(i).weight();
     *     if (cnt >= r) {
     *         return i;
     *     }
     * }
     * return -1;
     * }</pre>
     *
     * <p>Notes on inputs the algorithm itself accepts (the algorithm above is the
     * specification; these are examples, not a complete characterisation):</p>
     * <ul>
     *   <li>{@code roll == 0f} makes the threshold {@code 0f}. Index {@code 0}
     *       wins when its weight is not negative; a leading negative weight fails
     *       ({@code cnt < 0}) and a later candidate can win instead, while
     *       {@code [-1, -2]} returns {@code -1}.</li>
     *   <li>Negative weights are not rejected (upstream performs no validation),
     *       so the running sum can decrease.</li>
     *   <li>{@code [0, 0]} and {@code [0, -5]} both return index {@code 0} at
     *       {@code roll = 0.5f}; {@code [-1, 1]} returns index {@code 1}.</li>
     *   <li>{@link Float#NaN} never satisfies {@code cnt >= r}, so a NaN roll —
     *       or a roll that multiplies a zero total into NaN — returns
     *       {@code -1}. A finite roll in {@code [0, 1)} with a positive total always
     *       selects an index; a larger finite roll can return {@code -1}.</li>
     *   <li>A {@code null} or empty list returns {@code -1}; a list whose
     *       running sums never reach the threshold also returns {@code -1}.</li>
     * </ul>
     *
     * <p>{@code roll} is intentionally not clamped. The caller is expected to
     * pass {@code random.nextFloat()}-style values in {@code [0, 1)}. Values
     * outside that range — or rolls combined with a zero/negative/wrapped
     * total — have unspecified but deterministic behaviour: the same inputs
     * always produce the same output.</p>
     *
     * <p>A {@code null} element is a caller bug and throws
     * {@link NullPointerException} (same rule as {@link #totalWeight(List)}:
     * skipping would shift indices). The list is not modified.</p>
     *
     * @param candidates the ordered list of candidates; may be {@code null}; not
     *                   modified by this method
     * @param roll       the roll value, conventionally in {@code [0, 1)}; not
     *                   clamped
     * @param <T>        the candidate payload type
     * @return the index of the chosen candidate, or {@code -1} when the list is
     *         {@code null}/empty or no candidate wins
     * @throws NullPointerException if the list contains a {@code null} element
     */
    public static <T> int selectIndex(List<Candidate<T>> candidates, float roll) {
        if (candidates == null || candidates.isEmpty()) {
            return -1;
        }

        int total = totalWeight(candidates);
        float r = roll * total;
        int cnt = 0;
        for (int i = 0; i < candidates.size(); i++) {
            cnt += candidates.get(i).weight();
            if (cnt >= r) {
                return i;
            }
        }
        return -1;
    }
}
