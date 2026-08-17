package com.github.postyizhan.betterquesting.network.sync;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Immutable server-authored quest definitions captured for one login transfer. */
public record LoginQuestSnapshot(List<LoginQuestSnapshot.Quest> quests) {
    public static final String FORMAT_ID = "betterquesting:login_quest";
    public static final int FORMAT_VERSION = 1;
    public static final int MAX_QUESTS = 65_536;
    public static final int MAX_REQUIREMENTS_PER_QUEST = 16_384;
    public static final int MAX_TOTAL_REQUIREMENTS = 65_536;
    public static final int MAX_NAME_UTF16 = 256;
    public static final int MAX_DESCRIPTION_UTF16 = 16_384;

    public LoginQuestSnapshot {
        Objects.requireNonNull(quests, "quests");
        if (quests.size() > MAX_QUESTS) {
            throw new IllegalArgumentException("quest count exceeds the login bound");
        }
        List<Quest> detached = new ArrayList<>(quests.size());
        Set<UUID> questIds = new HashSet<>();
        int totalRequirements = 0;
        for (Quest quest : quests) {
            Quest value = Objects.requireNonNull(quest, "quest");
            if (!questIds.add(value.questId())) {
                throw new IllegalArgumentException("duplicate quest UUID");
            }
            totalRequirements = Math.addExact(totalRequirements, value.requirements().size());
            if (totalRequirements > MAX_TOTAL_REQUIREMENTS) {
                throw new IllegalArgumentException("total requirement count exceeds the login bound");
            }
            detached.add(value);
        }
        detached.sort(Comparator.comparing(Quest::questId));
        quests = List.copyOf(detached);
    }

    public static LoginQuestSnapshot capture(QuestDatabase database) {
        Objects.requireNonNull(database, "database");
        if (database.size() > MAX_QUESTS) {
            throw new IllegalArgumentException("quest count exceeds the login bound");
        }
        List<Quest> captured = new ArrayList<>(Math.min(database.size(), MAX_QUESTS));
        Set<UUID> questIds = new HashSet<>();
        int totalRequirements = 0;
        // orderedEntries() sorts a stateful stream and can materialize an unbounded source first.
        // Capture incrementally; the detached snapshot constructor restores canonical UUID order.
        Iterator<Map.Entry<UUID, IQuest>> iterator = database.entrySet().iterator();
        while (iterator.hasNext()) {
            if (captured.size() >= MAX_QUESTS) {
                throw new IllegalArgumentException("quest count exceeds the login bound");
            }
            Map.Entry<UUID, IQuest> entry = iterator.next();
            UUID questId = entry.getKey();
            IQuest quest = entry.getValue();
            if (questId == null || quest == null) {
                throw new IllegalArgumentException("active quest database contains a null quest");
            }
            if (!questIds.add(questId)) {
                throw new IllegalArgumentException("duplicate quest UUID");
            }

            Set<UUID> sourceRequirements = quest.getRequirements();
            if (sourceRequirements == null) {
                throw new IllegalArgumentException("active quest contains null requirements");
            }
            int declaredRequirements = sourceRequirements.size();
            if (declaredRequirements > MAX_REQUIREMENTS_PER_QUEST
                || declaredRequirements > MAX_TOTAL_REQUIREMENTS - totalRequirements) {
                throw new IllegalArgumentException("active quest requirement count exceeds the login bound");
            }
            List<Requirement> requirements = new ArrayList<>(declaredRequirements);
            Set<UUID> seen = new HashSet<>();
            Iterator<UUID> requirementIterator = sourceRequirements.iterator();
            while (requirementIterator.hasNext()) {
                if (requirements.size() >= MAX_REQUIREMENTS_PER_QUEST
                    || totalRequirements + requirements.size() >= MAX_TOTAL_REQUIREMENTS) {
                    throw new IllegalArgumentException("active quest requirement count exceeds the login bound");
                }
                UUID requirementId = requirementIterator.next();
                if (requirementId == null || !seen.add(requirementId)) {
                    throw new IllegalArgumentException("active quest contains a duplicate/null requirement");
                }
                requirements.add(new Requirement(
                    requirementId, quest.getRequirementType(requirementId)));
            }
            if (requirements.size() != declaredRequirements) {
                throw new IllegalArgumentException("active quest requirement count is inconsistent");
            }
            totalRequirements += requirements.size();
            captured.add(new Quest(
                questId,
                quest.getProperty(NativeProps.NAME, "New Quest"),
                quest.getProperty(NativeProps.DESC, "No Description"),
                quest.getProperty(NativeProps.VISIBILITY, EnumQuestVisibility.NORMAL),
                quest.getProperty(NativeProps.LOGIC_QUEST, EnumLogic.AND),
                quest.getProperty(NativeProps.LOGIC_TASK, EnumLogic.AND),
                quest.getProperty(NativeProps.REPEAT_TIME, -1),
                quest.getProperty(NativeProps.REPEAT_REL, true),
                quest.getProperty(NativeProps.LOCKED_PROGRESS, false),
                quest.getProperty(NativeProps.AUTO_CLAIM, false),
                quest.getProperty(NativeProps.SILENT, false),
                quest.getProperty(NativeProps.MAIN, false),
                quest.getProperty(NativeProps.GLOBAL, false),
                quest.getProperty(NativeProps.GLOBAL_SHARE, false),
                quest.getProperty(NativeProps.SIMULTANEOUS, false),
                quest.getProperty(NativeProps.COUNT_AS_QUEST, true),
                requirements));
        }
        return new LoginQuestSnapshot(captured);
    }

    public String formatId() {
        return FORMAT_ID;
    }

    public int formatVersion() {
        return FORMAT_VERSION;
    }

    public record Quest(
        UUID questId,
        String name,
        String description,
        EnumQuestVisibility visibility,
        EnumLogic questLogic,
        EnumLogic taskLogic,
        int repeatTime,
        boolean repeatRelative,
        boolean lockedProgress,
        boolean autoClaim,
        boolean silent,
        boolean main,
        boolean global,
        boolean globalShare,
        boolean simultaneous,
        boolean countAsQuest,
        List<Requirement> requirements
    ) {
        public Quest {
            Objects.requireNonNull(questId, "questId");
            validateText(name, MAX_NAME_UTF16, "name");
            validateText(description, MAX_DESCRIPTION_UTF16, "description");
            Objects.requireNonNull(visibility, "visibility");
            Objects.requireNonNull(questLogic, "questLogic");
            Objects.requireNonNull(taskLogic, "taskLogic");
            Objects.requireNonNull(requirements, "requirements");
            if (requirements.size() > MAX_REQUIREMENTS_PER_QUEST) {
                throw new IllegalArgumentException("quest requirement count exceeds the login bound");
            }
            List<Requirement> canonical = new ArrayList<>(requirements.size());
            Set<UUID> requirementIds = new HashSet<>();
            for (Requirement requirement : requirements) {
                Requirement value = Objects.requireNonNull(requirement, "requirement");
                if (!requirementIds.add(value.questId())) {
                    throw new IllegalArgumentException("duplicate requirement UUID");
                }
                canonical.add(value);
            }
            canonical.sort(Comparator.comparing(Requirement::questId));
            requirements = List.copyOf(canonical);
        }
    }

    public record Requirement(UUID questId, IQuest.RequirementType requirementType) {
        public Requirement {
            Objects.requireNonNull(questId, "questId");
            Objects.requireNonNull(requirementType, "requirementType");
        }
    }

    private static void validateText(String value, int maximum, String field) {
        Objects.requireNonNull(value, field);
        if (value.length() > maximum) {
            throw new IllegalArgumentException(field + " exceeds the UTF-16 bound");
        }
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (Character.isHighSurrogate(current)) {
                if (index + 1 >= value.length()
                    || !Character.isLowSurrogate(value.charAt(index + 1))) {
                    throw new IllegalArgumentException(field + " contains an unpaired surrogate");
                }
                index++;
            } else if (Character.isLowSurrogate(current)) {
                throw new IllegalArgumentException(field + " contains an unpaired surrogate");
            }
        }
    }
}
