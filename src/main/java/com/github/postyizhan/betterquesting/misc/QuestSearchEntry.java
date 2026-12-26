package com.github.postyizhan.betterquesting.misc;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Pairs a quest entry with its containing quest line for search and bookmark lists.
 * Ported from upstream {@code betterquesting.misc.QuestSearchEntry}.
 */
public class QuestSearchEntry {
    private final Map.Entry<UUID, IQuest> quest;
    private final Map.Entry<UUID, IQuestLine> questLine;

    public QuestSearchEntry(Map.Entry<UUID, IQuest> quest, Map.Entry<UUID, IQuestLine> questLine) {
        this.quest = quest;
        this.questLine = questLine;
    }

    public Map.Entry<UUID, IQuest> getQuest() {
        return quest;
    }

    public Map.Entry<UUID, IQuestLine> getQuestLine() {
        return questLine;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof QuestSearchEntry that)) return false;
        return Objects.equals(quest == null ? null : quest.getKey(), that.quest == null ? null : that.quest.getKey())
            && Objects.equals(
                questLine == null ? null : questLine.getKey(),
                that.questLine == null ? null : that.questLine.getKey());
    }

    @Override
    public int hashCode() {
        return Objects.hash(
            quest == null ? null : quest.getKey(),
            questLine == null ? null : questLine.getKey());
    }
}
