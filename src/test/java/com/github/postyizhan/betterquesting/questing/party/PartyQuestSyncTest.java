package com.github.postyizhan.betterquesting.questing.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

/**
 * Locks {@link PartyQuestSync#apply(List, List, List, boolean)} to upstream
 * {@code betterquesting.questing.party.PartyManager.SyncPartyQuests} (PartyManager.java:46-92).
 * <p>
 * The quests under test carry no rewards, so {@code QuestInstance.hasClaimed} is always {@code true} there;
 * the claimed state is therefore asserted through the {@code "claimed"} flag of the target's completion entry.
 */
class PartyQuestSyncTest {
    private static final UUID ALICE = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID BOB = UUID.fromString("20000000-0000-0000-0000-000000000002");
    private static final UUID CAROL = UUID.fromString("30000000-0000-0000-0000-000000000003");
    private static final UUID DAVE = UUID.fromString("40000000-0000-0000-0000-000000000004");

    private static boolean claimedFlag(QuestInstance quest, UUID player) {
        NBTTagCompound entry = quest.getCompletionInfo(player);
        assertNotNull(entry, "no completion entry for " + player);
        return entry.getBoolean("claimed");
    }

    private static long timestampOf(QuestInstance quest, UUID player) {
        NBTTagCompound entry = quest.getCompletionInfo(player);
        assertNotNull(entry, "no completion entry for " + player);
        return entry.getLong("timestamp");
    }

    @Test
    void singleQuestSingleMemberSingleTargetCopiesTimestamp() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 1_000L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), false);

        assertTrue(quest.isComplete(BOB));
        assertEquals(1_000L, timestampOf(quest, BOB));
        assertEquals(1, result.get(BOB));
    }

    @Test
    void severalMembersCompletedUsesFirstMemberTimestamp() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 1_000L);
        quest.setComplete(BOB, 2_000L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE, BOB), List.of(CAROL), false);

        assertEquals(1_000L, timestampOf(quest, CAROL));
        assertEquals(1, result.get(CAROL));
    }

    @Test
    void firstMemberHasNoRecordUsesSecondMember() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(BOB, 2_000L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE, BOB), List.of(CAROL), false);

        assertEquals(2_000L, timestampOf(quest, CAROL));
        assertEquals(1, result.get(CAROL));
    }

    @Test
    void completedTargetKeepsOriginalTimestamp() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 5_000L);
        quest.setComplete(BOB, 111L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), false);

        assertEquals(111L, timestampOf(quest, BOB));
        assertEquals(0, result.get(BOB));
    }

    @Test
    void markClaimedFalseOnlyMarksComplete() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 1_000L);

        PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), false);

        assertTrue(quest.isComplete(BOB));
        assertFalse(claimedFlag(quest, BOB));
    }

    @Test
    void markClaimedTrueMarksClaimedWithSameTimestamp() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 1_000L);

        PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), true);

        assertTrue(quest.isComplete(BOB));
        assertTrue(claimedFlag(quest, BOB));
        assertEquals(1_000L, timestampOf(quest, BOB));
    }

    @Test
    void noMemberCompletedLeavesQuestUntouched() {
        QuestInstance quest = new QuestInstance();

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE, BOB), List.of(CAROL), true);

        assertFalse(quest.isComplete(CAROL));
        assertNull(quest.getCompletionInfo(CAROL));
        assertEquals(0, result.get(CAROL));
    }

    @Test
    void severalQuestsAccumulateAndKeepTargetOrder() {
        QuestInstance first = new QuestInstance();
        first.setComplete(ALICE, 10L);
        QuestInstance second = new QuestInstance();
        second.setComplete(ALICE, 20L);
        second.setComplete(CAROL, 99L);
        QuestInstance third = new QuestInstance();

        Map<UUID, Integer> result = PartyQuestSync.apply(
            List.of(first, second, third), List.of(ALICE), List.of(DAVE, CAROL, BOB), false);

        assertEquals(List.of(DAVE, CAROL, BOB), new ArrayList<>(result.keySet()));
        assertEquals(2, result.get(DAVE));
        assertEquals(1, result.get(CAROL));
        assertEquals(2, result.get(BOB));
        assertEquals(10L, timestampOf(first, DAVE));
        assertEquals(20L, timestampOf(second, DAVE));
        assertEquals(99L, timestampOf(second, CAROL));
        assertFalse(third.isComplete(DAVE));
    }

    @Test
    void emptyTargetsReturnsEmptyMapAndChangesNothing() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 1_000L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(), false);

        assertTrue(result.isEmpty());
        assertNull(quest.getCompletionInfo(BOB));
        assertNull(quest.getCompletionInfo(CAROL));
    }

    @Test
    void emptyPartyMembersLeavesProgressUntouched() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(BOB, 7L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(), List.of(BOB, CAROL), true);

        assertEquals(0, result.get(BOB));
        assertEquals(0, result.get(CAROL));
        assertEquals(7L, timestampOf(quest, BOB));
        assertFalse(claimedFlag(quest, BOB));
        assertFalse(quest.isComplete(CAROL));
    }

    @Test
    void emptyQuestsReturnsZeroForEachTarget() {
        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(), List.of(ALICE), List.of(BOB, CAROL), true);

        assertEquals(2, result.size());
        assertEquals(0, result.get(BOB));
        assertEquals(0, result.get(CAROL));
    }

    @Test
    void nullArgumentsReturnEmptyMap() {
        assertTrue(PartyQuestSync.apply(null, List.of(ALICE), List.of(BOB), false).isEmpty());
        assertTrue(PartyQuestSync.apply(List.of(), null, List.of(BOB), false).isEmpty());
        assertTrue(PartyQuestSync.apply(List.of(), List.of(ALICE), null, false).isEmpty());
    }

    @Test
    void nullQuestMemberAndTargetAreSkipped() {
        QuestInstance valid = new QuestInstance();
        valid.setComplete(ALICE, 1_000L);
        QuestInstance memberOnly = new QuestInstance();
        memberOnly.setComplete(BOB, 2_000L);

        List<QuestInstance> quests = Arrays.asList(null, valid, null, memberOnly, null);
        List<UUID> members = Arrays.asList(null, ALICE, null);
        List<UUID> targets = Arrays.asList(null, CAROL, null, DAVE);

        Map<UUID, Integer> result = PartyQuestSync.apply(quests, members, targets, false);

        assertEquals(List.of(CAROL, DAVE), new ArrayList<>(result.keySet()));
        assertEquals(1, result.get(CAROL));
        assertEquals(1, result.get(DAVE));
        assertEquals(1_000L, timestampOf(valid, CAROL));
        assertEquals(1_000L, timestampOf(valid, DAVE));
        assertFalse(memberOnly.isComplete(CAROL));
        assertNull(memberOnly.getCompletionInfo(CAROL));
    }

    @Test
    void sentinelTimestampOfFirstMemberSkipsQuestInsteadOfUsingNextMember() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, -1L);
        quest.setComplete(BOB, 2_000L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE, BOB), List.of(CAROL, DAVE), true);

        assertEquals(-1L, timestampOf(quest, ALICE));
        assertEquals(2_000L, timestampOf(quest, BOB));
        assertEquals(0, result.get(CAROL));
        assertEquals(0, result.get(DAVE));
        assertFalse(quest.isComplete(CAROL));
        assertFalse(quest.isComplete(DAVE));
        assertNull(quest.getCompletionInfo(CAROL));
        assertNull(quest.getCompletionInfo(DAVE));
    }

    @Test
    void negativeTimestampOtherThanSentinelIsCopiedFromFirstMember() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, -2L);
        quest.setComplete(BOB, 2_000L);

        PartyQuestSync.apply(List.of(quest), List.of(ALICE, BOB), List.of(CAROL), false);

        assertEquals(-2L, timestampOf(quest, CAROL));
    }

    @Test
    void nullMemberBeforeRealMemberIsSkippedWhenLookingUpTimestamp() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(BOB, 2_000L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), Arrays.asList(ALICE, null, BOB, null), List.of(CAROL), false);

        assertEquals(2_000L, timestampOf(quest, CAROL));
        assertEquals(1, result.get(CAROL));
    }

    @Test
    void duplicateTargetIdCountedOnceWithoutOverwrite() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 1_000L);
        quest.setComplete(BOB, 999L);

        List<UUID> targets = Arrays.asList(BOB, BOB, BOB);

        Map<UUID, Integer> result = PartyQuestSync.apply(List.of(quest), List.of(ALICE), targets, true);

        assertEquals(1, result.size());
        assertEquals(0, result.get(BOB));
        assertEquals(999L, timestampOf(quest, BOB));
        assertFalse(claimedFlag(quest, BOB));
    }

    @Test
    void globalQuestIsSkippedForEveryTarget() {
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.GLOBAL, true);
        quest.setComplete(ALICE, 1_000L);
        assertTrue(quest.isComplete(BOB));

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), true);

        assertEquals(0, result.get(BOB));
        assertNull(quest.getCompletionInfo(BOB));
    }

    @Test
    void globalQuestWithoutAnyCompletionIsSkipped() {
        QuestInstance quest = new QuestInstance();
        quest.setProperty(NativeProps.GLOBAL, true);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), false);

        assertEquals(0, result.get(BOB));
        assertNull(quest.getCompletionInfo(BOB));
    }

    @Test
    void missingTimestampIsReadAsZero() {
        QuestInstance quest = new QuestInstance();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setBoolean("claimed", false);
        quest.setCompletionInfo(ALICE, entry);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), false);

        assertEquals(0L, timestampOf(quest, BOB));
        assertEquals(1, result.get(BOB));
    }

    @Test
    void wrongTypeTimestampIsReadAsZero() {
        QuestInstance quest = new QuestInstance();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setBoolean("claimed", false);
        entry.setInteger("timestamp", 42);
        quest.setCompletionInfo(ALICE, entry);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), true);

        assertEquals(0L, timestampOf(quest, BOB));
        assertTrue(claimedFlag(quest, BOB));
        assertEquals(1, result.get(BOB));
    }

    @Test
    void wrongTypeTimestampOfFirstMemberIsNotReplacedBySecondMember() {
        QuestInstance quest = new QuestInstance();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setBoolean("claimed", false);
        entry.setInteger("timestamp", 42);
        quest.setCompletionInfo(ALICE, entry);
        quest.setComplete(BOB, 2_000L);

        PartyQuestSync.apply(List.of(quest), List.of(ALICE, BOB), List.of(CAROL), false);

        assertEquals(0L, timestampOf(quest, CAROL));
    }

    @Test
    void negativeTimestampIsCopiedVerbatim() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, -123_456_789_012L);

        Map<UUID, Integer> result =
            PartyQuestSync.apply(List.of(quest), List.of(ALICE), List.of(BOB), true);

        assertEquals(-123_456_789_012L, timestampOf(quest, BOB));
        assertEquals(1, result.get(BOB));
    }

    @Test
    void targetOutsidePartyIsTreatedLikeAMember() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 1_000L);

        Map<UUID, Integer> result = PartyQuestSync.apply(
            List.of(quest), List.of(ALICE, BOB), List.of(DAVE), true);

        assertTrue(quest.isComplete(DAVE));
        assertTrue(claimedFlag(quest, DAVE));
        assertEquals(1_000L, timestampOf(quest, DAVE));
        assertEquals(1, result.get(DAVE));
    }

    @Test
    void mutableInputListsAreNotModified() {
        QuestInstance quest = new QuestInstance();
        quest.setComplete(ALICE, 1_000L);
        List<UUID> members = new ArrayList<>(List.of(ALICE, BOB));
        List<UUID> targets = new ArrayList<>(List.of(BOB, CAROL));

        PartyQuestSync.apply(Collections.singletonList(quest), members, targets, false);

        assertEquals(List.of(ALICE, BOB), members);
        assertEquals(List.of(BOB, CAROL), targets);
    }
}
