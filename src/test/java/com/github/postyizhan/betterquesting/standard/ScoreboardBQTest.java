package com.github.postyizhan.betterquesting.standard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.network.standard.ScoreSyncPayload;
import com.github.postyizhan.betterquesting.network.standard.ScoreSyncPayload.ScoreSyncEntry;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.Test;

class ScoreboardBQTest {
    private static final UUID VIEWER = new UUID(1, 2);
    private static final UUID OTHER = new UUID(1, 3);
    private final ScoreboardBQ scoreboard = new ScoreboardBQ();

    @Test
    void replacementClearsMissingObjectivesAndMergeUpdatesTheView() {
        assertTrue(scoreboard.apply(ScoreSyncPayload.of(List.of(
            ScoreboardBQ.entry(VIEWER, "reputation", -7), ScoreboardBQ.entry(VIEWER, "played", 17)), false)));
        Map<String, Integer> initial = scoreboard.view();
        assertThrows(UnsupportedOperationException.class, () -> initial.put("reputation", 555));
        assertTrue(scoreboard.apply(ScoreSyncPayload.of(List.of(ScoreboardBQ.entry(VIEWER, "reputation", 0)), true)));
        assertEquals(Map.of("reputation", 0, "played", 17), scoreboard.view());
        assertEquals(-7, initial.get("reputation"));

        assertTrue(scoreboard.apply(ScoreSyncPayload.of(List.of(ScoreboardBQ.entry(VIEWER, "played", 2)), false)));
        assertEquals(Map.of("played", 2), scoreboard.view());
        assertTrue(scoreboard.apply(ScoreSyncPayload.of(List.of(), false)));
        assertEquals(Map.of(), scoreboard.view());
    }

    @Test
    void invalidEntryInEitherModeLeavesTheEntireViewIntact() {
        ScoreSyncEntry points = ScoreboardBQ.entry(VIEWER, "points", 3);
        scoreboard.apply(ScoreSyncPayload.of(List.of(points), false));
        NBTTagCompound objective = new NBTTagCompound();
        objective.setString("name", "foreign");
        NBTTagList rows = new NBTTagList();
        rows.appendTag(new NBTTagString("", "not a score"));
        objective.setTag("scores", rows);

        assertFalse(scoreboard.apply(ScoreSyncPayload.of(List.of(points, new ScoreSyncEntry(objective)), false)));
        assertFalse(scoreboard.apply(ScoreSyncPayload.of(List.of(points, points), false)));
        assertFalse(scoreboard.apply(ScoreSyncPayload.of(List.of(ScoreboardBQ.entry(OTHER, "points", 99)), true)));
        assertFalse(scoreboard.apply(ScoreSyncPayload.of(List.of(points, ScoreboardBQ.entry(OTHER, "other", 99)), false)));
        assertEquals(Map.of("points", 3), scoreboard.view());
    }
}
