package com.github.postyizhan.betterquesting.questing.party;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * Pure computation half of upstream
 * {@code betterquesting.questing.party.PartyManager.SyncPartyQuests(PartyInstance, List<UUID>, boolean)}
 * (PartyManager.java:46-92): copies the party's completion state of every quest onto the given target
 * players.
 * <p>
 * For every quest the timestamp is taken from the <em>first</em> party member (in the order the members are
 * given) that has a completion entry on that quest. A quest no member has completed is skipped entirely.
 * <p>
 * <b>Upstream sentinel:</b> upstream starts {@code completionTime} at {@code -1} and skips the whole quest when
 * it still is {@code -1} after the member scan (PartyManager.java:57, 67-69). Because the scan stops at the
 * first member with a record, a recorded timestamp of exactly {@code -1} is indistinguishable from "no member
 * has completed" and the quest is skipped for every target; the next member is <em>not</em> consulted.
 * Regular timestamps are epoch milliseconds and never take that value.
 * <p>
 * Every target that has not yet completed the quest then receives that timestamp through
 * {@link QuestInstance#setComplete(UUID, long)}, plus {@link QuestInstance#setClaimed(UUID, long)} when
 * {@code markClaimed} is {@code true}. A target that has already completed the quest is left untouched, so
 * its original timestamp is preserved.
 * <p>
 * <b>Hardening against upstream:</b> upstream reads the timestamp with {@code NBTTagCompound.getLong}, which on
 * MITE returns {@code 0} for a missing key but throws a {@code ReportedException} when the key holds a tag that
 * is not an {@code NBTTagLong}. This method treats a missing <em>or wrongly typed</em> {@code "timestamp"} as
 * {@code 0} instead of propagating that exception.
 * <p>
 * <b>GLOBAL quests:</b> {@link QuestInstance#isComplete(UUID)} of a {@code GLOBAL} quest is {@code true}
 * as soon as <em>any</em> completion entry exists, regardless of the UUID. Therefore, whenever some party member
 * has completed a {@code GLOBAL} quest, that quest is skipped for <em>every</em> target and nothing is copied.
 * This is the existing semantics of upstream {@code QuestInstance.isComplete}, not a decision made by this
 * method.
 * <p>
 * Targets are not required to be party members; upstream does not validate that either.
 * <p>
 * Upstream runs this on a background thread and sends network notifications afterwards. Neither is part of
 * this method: it only performs the computation, on the caller's thread, with no dirty marking beyond what
 * {@code setComplete} / {@code setClaimed} do themselves.
 *
 * @param quests       the quests to synchronise; {@code null} applies nothing
 * @param partyMembers the party members in the order their completion entries are consulted; {@code null}
 *                    applies nothing
 * @param targets      the players that receive the party's completion state; {@code null} applies nothing
 * @param markClaimed  whether the copied completion is also marked as claimed
 * @return the number of quests that were newly synchronised to each target, in first-appearance order of
 *         {@code targets}; a target that received nothing is listed with {@code 0}, a duplicated target ID is
 *         listed once. An empty map when any argument is {@code null} or {@code targets} is empty.
 */
public final class PartyQuestSync {
    private PartyQuestSync() {
    }

    public static Map<UUID, Integer> apply(List<QuestInstance> quests,
                                           List<UUID> partyMembers,
                                           List<UUID> targets,
                                           boolean markClaimed) {
        Map<UUID, Integer> counts = new LinkedHashMap<>();
        if (quests == null || partyMembers == null || targets == null) return counts;

        for (UUID target : targets) {
            if (target == null) continue;
            counts.putIfAbsent(target, 0);
        }

        for (QuestInstance quest : quests) {
            if (quest == null) continue;

            long timestamp = 0L;
            boolean found = false;
            for (UUID member : partyMembers) {
                if (member == null) continue;
                NBTTagCompound entry = quest.getCompletionInfo(member);
                if (entry == null) continue;
                timestamp = NbtCompat.getTagId(entry, "timestamp") == 4 ? entry.getLong("timestamp") : 0L;
                found = true;
                break;
            }
            if (!found || timestamp == -1L) continue;

            for (Map.Entry<UUID, Integer> count : counts.entrySet()) {
                UUID target = count.getKey();
                if (quest.isComplete(target)) continue;
                quest.setComplete(target, timestamp);
                if (markClaimed) quest.setClaimed(target, timestamp);
                count.setValue(count.getValue() + 1);
            }
        }

        return counts;
    }
}
