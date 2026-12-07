package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.client.gui.PartyPanel.Member;
import com.github.postyizhan.betterquesting.client.gui.PartyPanel.Roster;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PartyPanelProgressTest {
    @Test
    void roundsAnExactHalfUpAndIncludesOnlineZeroButExcludesOfflineHistory() {
        var roster = new Roster("Miners", false, false, List.of(
            new Member("Zulu", EnumPartyStatus.OWNER, true, 0, false),
            new Member("Alpha", EnumPartyStatus.MEMBER, true, 1, true),
            new Member("Bravo", EnumPartyStatus.MEMBER, true, 0, false),
            new Member("Charlie", EnumPartyStatus.MEMBER, true, 0, false),
            new Member("Delta", EnumPartyStatus.MEMBER, false, 12, false)));

        assertEquals(1, roster.viewerCompletion());
        assertEquals(new BigDecimal("0.3"), roster.onlineAverage().orElseThrow());
    }

    @Test
    void emptyRosterHasNoAverage() {
        var roster = new Roster("Miners", false, false, List.of());

        assertNull(roster.viewerCompletion());
        assertTrue(roster.onlineAverage().isEmpty());
    }

    @Test
    void offlineOnlyRosterHasNoAverage() {
        var roster = new Roster("Miners", false, false, List.of(
            new Member("Zulu", EnumPartyStatus.OWNER, false, 16, false)));

        assertTrue(roster.onlineAverage().isEmpty());
    }

    @Test
    void oneMissingOnlineCountMakesTheTeamAverageUnknown() {
        var roster = new Roster("Miners", true, false, List.of(
            new Member("Zulu", EnumPartyStatus.OWNER, true, 5, true),
            new Member("Alpha", EnumPartyStatus.MEMBER, true, null, false)));

        assertEquals(5, roster.viewerCompletion());
        assertTrue(roster.onlineAverage().isEmpty());
    }

    @Test
    void summingLargeCountsKeepsOneDecimalPlace() {
        var roster = new Roster("Miners", false, false, List.of(
            new Member("Zulu", EnumPartyStatus.OWNER, true, Integer.MAX_VALUE, false),
            new Member("Alpha", EnumPartyStatus.MEMBER, true, Integer.MAX_VALUE, true)));

        assertEquals(new BigDecimal("2147483647.0"), roster.onlineAverage().orElseThrow());
    }
}
