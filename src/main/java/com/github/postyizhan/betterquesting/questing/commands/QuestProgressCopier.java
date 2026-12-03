package com.github.postyizhan.betterquesting.questing.commands;

import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pure progress-copy logic of the {@code /bq_copyquests} administrator command, following upstream
 * {@code betterquesting.commands.BQ_CopyProgress#processCommand(ICommandSender, String[])}
 * (BQ_CopyProgress.java:82-89) without the Minecraft types, the network sync and the chat message:
 * every quest complete for {@code from} but not for {@code to} is marked complete for {@code to}.
 * <p>
 * Behaviour of the copied state:
 * <ul>
 *     <li>{@link QuestInstance#setComplete(UUID, long)} resets the {@code claimed} flag of the target's
 *     completion entry to {@code false}, so every copied completion has to be claimed again.</li>
 *     <li>For a {@code GLOBAL} quest {@code isComplete} is "any completion entry exists", so once the quest
 *     is complete for {@code from} it is also complete for {@code to}: nothing is ever copied for a
 *     {@code GLOBAL} quest. Upstream behaves the same way.</li>
 *     <li>When {@code from.equals(to)} nothing is copied: a quest complete for the source is also complete
 *     for the target, so the second condition is always {@code false}.</li>
 * </ul>
 */
public final class QuestProgressCopier {

    private QuestProgressCopier() {
    }

    /**
     * Result of one copy run.
     *
     * @param copiedQuestIds quest ids that were marked complete for the target, in the iteration order of
     *     the input map; immutable
     * @param count number of copied quests; {@code 0} when nothing was copied
     */
    public record Result(List<UUID> copiedQuestIds, int count) {
    }

    /**
     * Marks every quest complete for {@code to} that is complete for {@code from} but not yet for
     * {@code to}.
     * <p>
     * {@code null} arguments ({@code quests}, {@code from} or {@code to}) return an empty result without
     * touching any quest. Entries with a {@code null} key or a {@code null} value are skipped. The
     * {@code timestamp} is written as-is, without range validation. No task progress is copied.
     *
     * @param quests quests by id, in the order the ids are reported; may be {@code null}
     * @param from the player whose completion is copied; may be {@code null}
     * @param to the player receiving the completion; may be {@code null}
     * @param timestamp completion time written to every copied entry
     * @return the copied quest ids in input iteration order and their count; never {@code null}
     */
    public static Result copy(Map<UUID, QuestInstance> quests, UUID from, UUID to, long timestamp) {
        if (quests == null || from == null || to == null) return new Result(List.of(), 0);

        List<UUID> copied = new ArrayList<>();
        for (Map.Entry<UUID, QuestInstance> entry : quests.entrySet()) {
            UUID id = entry.getKey();
            QuestInstance quest = entry.getValue();
            if (id == null || quest == null) continue;
            if (quest.isComplete(from) && !quest.isComplete(to)) {
                quest.setComplete(to, timestamp);
                copied.add(id);
            }
        }
        return new Result(List.copyOf(copied), copied.size());
    }
}
