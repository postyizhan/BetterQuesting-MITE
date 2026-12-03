package com.github.postyizhan.betterquesting.questing.loot;

import com.github.postyizhan.betterquesting.questing.loot.WeightedSelector.Candidate;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests locking down the exact behaviour of {@link WeightedSelector},
 * including every documented upstream quirk of the running-sum algorithm.
 */
class WeightedSelectorTest {

    private static List<Candidate<String>> weights(int... ws) {
        List<Candidate<String>> out = new ArrayList<>();
        for (int i = 0; i < ws.length; i++) {
            out.add(new Candidate<>("v" + i, ws[i]));
        }
        return out;
    }

    @Test
    void totalWeightOfEmptyListIsZero() {
        assertEquals(0, WeightedSelector.totalWeight(new ArrayList<>()));
    }

    @Test
    void totalWeightOfNullListIsZero() {
        assertEquals(0, WeightedSelector.totalWeight(null));
    }

    @Test
    void totalWeightSumsSingleCandidate() {
        assertEquals(7, WeightedSelector.totalWeight(weights(7)));
    }

    @Test
    void totalWeightSumsMultipleCandidatesInOrder() {
        assertEquals(6, WeightedSelector.totalWeight(weights(1, 2, 3)));
        assertEquals(0, WeightedSelector.totalWeight(weights(-1, 5, -4)));
    }

    @Test
    void totalWeightThrowsOnNullElement() {
        List<Candidate<String>> list = weights(1, 2);
        list.set(1, null);
        assertThrows(NullPointerException.class, () -> WeightedSelector.totalWeight(list));
    }

    @Test
    void selectIndexFollowsRunningSumRuleForWeights123() {
        // total = 6; boundaries are inclusive on the running sum (cnt >= r)
        List<Candidate<String>> list = weights(1, 2, 3);
        // r = 0 -> cnt after i=0 is 1 >= 0
        assertEquals(0, WeightedSelector.selectIndex(list, 0f));
        // r = 0.6 -> cnt after i=0 is 1 >= 0.6
        assertEquals(0, WeightedSelector.selectIndex(list, 0.1f));
        // r = 1.2000000... -> cnt after i=0 is 1 < r; after i=1 is 3 >= r
        assertEquals(1, WeightedSelector.selectIndex(list, 0.2f));
        // r = 3.0 exactly (0.5f is exactly representable) -> cnt after i=1 is 3 >= 3.0
        assertEquals(1, WeightedSelector.selectIndex(list, 0.5f));
        // r = 5.9400000... -> cnt after i=1 is 3 < r; after i=2 is 6 >= r
        assertEquals(2, WeightedSelector.selectIndex(list, 0.99f));
    }

    @Test
    void selectIndexSingleCandidateAlwaysWins() {
        List<Candidate<String>> list = weights(4);
        assertEquals(0, WeightedSelector.selectIndex(list, 0f));
        assertEquals(0, WeightedSelector.selectIndex(list, 0.5f));
        assertEquals(0, WeightedSelector.selectIndex(list, 0.999f));
    }

    @Test
    void selectIndexAllZeroWeightsAlwaysReturnsZero() {
        // total = 0, so every roll produces r == 0 and the first cnt >= 0 wins
        List<Candidate<String>> list = weights(0, 0);
        assertEquals(0, WeightedSelector.selectIndex(list, 0f));
        assertEquals(0, WeightedSelector.selectIndex(list, 0.25f));
        assertEquals(0, WeightedSelector.selectIndex(list, 0.5f));
        assertEquals(0, WeightedSelector.selectIndex(list, 0.999f));
    }

    @Test
    void selectIndexLeadingZeroWeightOnlyWinsOnZeroRoll() {
        // total = 5; with roll=0, r=0 and cnt after i=0 is 0 >= 0
        List<Candidate<String>> list = weights(0, 5);
        assertEquals(0, WeightedSelector.selectIndex(list, 0f));
        // r = 2.5 -> cnt after i=0 is 0 < r; after i=1 is 5 >= r
        assertEquals(1, WeightedSelector.selectIndex(list, 0.5f));
    }

    @Test
    void selectIndexNegativeWeightIsNotRejected() {
        // total = 4; running sum is -1 then 4 (non-monotonic, but processed as-is)
        List<Candidate<String>> list = weights(-1, 5);
        // r = 0 -> cnt after i=0 is -1 < 0; after i=1 is 4 >= 0
        assertEquals(1, WeightedSelector.selectIndex(list, 0f));
        // r = 3.6 -> cnt after i=0 is -1 < r; after i=1 is 4 >= r
        assertEquals(1, WeightedSelector.selectIndex(list, 0.9f));
    }

    @Test
    void selectIndexNaNRollReturnsMinusOne() {
        // cnt >= NaN is never true, so no candidate wins
        assertEquals(-1, WeightedSelector.selectIndex(weights(1, 2, 3), Float.NaN));
    }

    @Test
    void selectIndexNullOrEmptyListReturnsMinusOne() {
        assertEquals(-1, WeightedSelector.selectIndex(null, 0f));
        assertEquals(-1, WeightedSelector.selectIndex(new ArrayList<>(), 0f));
    }

    @Test
    void nullElementThrowsInBothMethods() {
        List<Candidate<String>> forTotal = weights(1, 2);
        forTotal.set(0, null);
        assertThrows(NullPointerException.class,
                () -> WeightedSelector.totalWeight(forTotal));

        List<Candidate<String>> forSelect = weights(1, 2);
        forSelect.set(1, null);
        assertThrows(NullPointerException.class,
                () -> WeightedSelector.selectIndex(forSelect, 0.5f));
    }

    @Test
    void selectIndexDoesNotModifyTheCandidateList() {
        List<Candidate<String>> list = new ArrayList<>(Arrays.asList(
                new Candidate<>("a", 1),
                new Candidate<>("b", 2),
                new Candidate<>("c", 3)));

        WeightedSelector.selectIndex(list, 0.5f);
        WeightedSelector.totalWeight(list);

        assertEquals(3, list.size());
        assertEquals("a", list.get(0).value());
        assertEquals(1, list.get(0).weight());
        assertEquals("b", list.get(1).value());
        assertEquals(2, list.get(1).weight());
        assertEquals("c", list.get(2).value());
        assertEquals(3, list.get(2).weight());
    }
}
