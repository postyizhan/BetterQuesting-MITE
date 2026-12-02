package com.github.postyizhan.betterquesting.standard.tasks;

/**
 * Pure functions for the <b>vanilla</b> Minecraft experience curve: the bar capacity of a level,
 * the cumulative XP needed to reach a level, and the inverse lookup.
 *
 * <p>This is the level-count to raw-XP conversion upstream performs in {@code TaskXP.detect}
 * ({@code rawXP = levels ? XPHelper.getLevelXP(amount) : amount}, TaskXP.java:94 and :137). The
 * formulas mirror upstream {@code XPHelper.xpBarCap} (lines 45-53) and {@code XPHelper.getLevelXP}
 * (lines 69-79) value for value; the inverse {@link #levelForXp} replaces upstream's
 * {@code getXPLevel} (lines 55-67), which leans on a pre-computed 2147-entry table.
 *
 * <p><b>Scope:</b> only the formulas are guaranteed to match upstream {@code XPHelper}. Whether
 * MITE changed its own experience curve has <em>not</em> been verified here and must be checked
 * against runtime data before the platform layer reads real player XP.
 *
 * <p>No Minecraft types, no pre-computed tables, no floating point: every value is exact integer
 * arithmetic in {@code long}.
 */
public final class XpCurve {

    private XpCurve() {}

    /** The highest level whose {@link #levelXp} value is exact; see the javadoc there. */
    static final int MAX_EXACT_LEVEL = 1431655783;

    /**
     * Returns the XP needed to advance from {@code level} to {@code level + 1}, following upstream
     * {@code XPHelper.xpBarCap}:
     * <pre>
     * level &lt; 16  : 2 * level + 7
     * level &lt; 31  : 5 * level - 38
     * otherwise     : 9 * level - 158
     * </pre>
     * A negative {@code level} is treated as {@code 0} and yields {@code 7}. Upstream never passes
     * a negative level (it reads {@code EntityPlayer.experienceLevel}, which it only ever sets
     * through the non-negative result of {@code getXPLevel}); the clamp is a fail-soft guard for
     * untrusted task configuration, not a reproduced upstream behaviour.
     */
    public static long barCap(int level) {
        if (level < 0) {
            level = 0;
        }
        if (level < 16) {
            return 2L * level + 7L;
        }
        if (level < 31) {
            return 5L * level - 38L;
        }
        return 9L * level - 158L;
    }

    /**
     * Returns the cumulative XP needed to go from level {@code 0} to level {@code level}, i.e.
     * {@code sum(barCap(0) .. barCap(level - 1))}, following upstream
     * {@code XPHelper.getLevelXP}. {@code level <= 0} yields {@code 0}.
     *
     * <p>Upstream evaluates a closed form with {@code Math.pow} and truncates to {@code long},
     * which is inexact for large levels; this method is the exact integer closed form of
     * {@code sum(barCap(0) .. barCap(level - 1))}, obtained by summing each {@link #barCap}
     * segment as an arithmetic series. It agrees with upstream wherever upstream itself is exact
     * and stays exact beyond that. Complexity is {@code O(1)} with no allocation.
     *
     * <pre>
     * level &lt;= 0 : 0
     * level &lt;= 16: level^2 + 6 * level
     * level &lt;= 31: 352 + 5 * (sum(16 .. level-1)) - 38 * (level - 16)
     * otherwise   : 1507 + 9 * (sum(31 .. level-1)) - 158 * (level - 31)
     * </pre>
     * where {@code sum(a .. b) = b*(b+1)/2 - a*(a-1)/2} and {@code 352} / {@code 1507} are the
     * cumulative totals of levels 16 and 31. The last segment is evaluated in the algebraically
     * identical form {@code 2062 + n*(9n - 307)/2} with {@code n = level - 1}, halving before
     * multiplying (one factor is always even), because {@code 9 * sum(31 .. n)} overflows a
     * {@code long} before the final result does.
     *
     * <p><b>Overflow boundary:</b> the result grows as {@code 4.5 * level^2} and stops fitting
     * in a {@code long} well inside the {@code int} level range. The last level whose value is
     * exact is {@code 1_431_655_783} ({@code 9223372031843981383}); from level
     * {@code 1_431_655_784} on the value wraps around {@link Long#MAX_VALUE}. This is far
     * beyond any reachable level (level {@code 21864} already needs more XP than
     * {@code Integer.MAX_VALUE} can hold), but callers must not treat this method as total over all
     * {@code int} levels.
     */
    public static long levelXp(int level) {
        if (level <= 0) {
            return 0L;
        }
        if (level <= 16) {
            return (long) level * level + 6L * level;
        }
        if (level <= 31) {
            long n = level - 1L;
            return 352L + 5L * (n * (n + 1L) / 2L - 16L * 15L / 2L) - 38L * (level - 16L);
        }
        long n = level - 1L;
        long twiceSum = (n & 1L) == 0L ? (n / 2L) * (9L * n - 307L) : n * ((9L * n - 307L) / 2L);
        return 2062L + twiceSum;
    }

    /**
     * Returns the highest level reachable with {@code xp} cumulative XP, i.e. the largest
     * {@code level} with {@code levelXp(level) <= xp}. {@code xp <= 0} yields {@code 0}. This is
     * the inverse of {@link #levelXp} on its exact range.
     *
     * <p>The search is a binary search over {@code [0, 1_431_655_783]}, the exact range of
     * {@link #levelXp}, so it costs {@code O(log level)} {@code O(1)} calls to
     * {@link #levelXp} (at most 31) with no allocation and no pre-computed table, unlike upstream
     * {@code getXPLevel}.
     *
     * <p>An {@code xp} of {@code 9223372031843981384} or more exceeds every exact level value and
     * saturates at {@code 1_431_655_783}; no real player holds that much XP.
     */
    public static int levelForXp(long xp) {
        if (xp <= 0L) {
            return 0;
        }
        int low = 0;
        int high = MAX_EXACT_LEVEL;
        while (low < high) {
            int mid = low + (high - low + 1) / 2;
            if (levelXp(mid) <= xp) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }
}
