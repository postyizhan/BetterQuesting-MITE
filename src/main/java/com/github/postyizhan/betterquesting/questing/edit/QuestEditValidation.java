package com.github.postyizhan.betterquesting.questing.edit;

import com.github.postyizhan.betterquesting.api.placeholders.rewards.FactoryRewardPlaceholder;
import com.github.postyizhan.betterquesting.api.placeholders.tasks.FactoryTaskPlaceholder;
import com.github.postyizhan.betterquesting.api.properties.IPropertyType;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.registry.IRegistry;
import com.github.postyizhan.betterquesting.api.storage.IDatabase;
import com.github.postyizhan.betterquesting.api.storage.INBTSaveLoad;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.questing.rewards.RewardStorage;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.questing.tasks.TaskStorage;
import com.github.postyizhan.betterquesting.standard.tasks.base.TaskBase;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;

final class QuestEditValidation {
    private static final Set<String> CONFIG_FIELDS = Set.of("properties", "preRequisites", "tasks", "rewards");
    private static final Map<String, IPropertyType<?>> QUEST_PROPERTIES = Stream.<IPropertyType<?>>of(
        NativeProps.NAME, NativeProps.DESC, NativeProps.MAIN, NativeProps.GLOBAL, NativeProps.GLOBAL_SHARE,
        NativeProps.SILENT, NativeProps.AUTO_CLAIM, NativeProps.LOCKED_PROGRESS, NativeProps.SIMULTANEOUS,
        NativeProps.COUNT_AS_QUEST, NativeProps.VISIBILITY, NativeProps.LOGIC_TASK, NativeProps.LOGIC_QUEST,
        NativeProps.REPEAT_TIME, NativeProps.REPEAT_REL, NativeProps.SOUND_UNLOCK, NativeProps.SOUND_UPDATE,
        NativeProps.SOUND_COMPLETE, NativeProps.COMPLETION_PARTICLE, NativeProps.COMPLETION_ANIMATION,
        NativeProps.PARTICLE_COUNT, NativeProps.NOTIFICATION_STYLE, NativeProps.NOTIFICATION_SHOW_ICON,
        NativeProps.NOTIFICATION_TITLE, NativeProps.NOTIFICATION_SUBTITLE, NativeProps.NOTIFICATION_DURATION,
        NativeProps.NOTIFICATION_FADE_IN, NativeProps.NOTIFICATION_FADE_OUT, NativeProps.NOTIFICATION_TITLE_SCALE,
        NativeProps.NOTIFICATION_SUBTITLE_SCALE, NativeProps.NOTIFICATION_ICON_SCALE,
        NativeProps.NOTIFICATION_ICON_OFFSET_Y, NativeProps.NOTIFICATION_POS_X, NativeProps.NOTIFICATION_POS_Y,
        NativeProps.NOTIFICATION_EFFECT
    ).collect(Collectors.toUnmodifiableMap(property -> property.getKey().getResourcePath(), Function.identity()));

    private QuestEditValidation() {}

    static QuestInstance applyConfig(QuestInstance original, NBTTagCompound config,
        List<EntryUpdate> entryUpdates, Set<UUID> affectedPlayers) throws QuestEditTransaction.Rejected {
        for (String field : NbtCompat.sortedKeys(config)) {
            if (!CONFIG_FIELDS.contains(field)) throw invalidField();
        }
        TaskStorage tasks = null;
        if (config.hasKey("tasks")) {
            tasks = new TaskStorage();
            replaceTable(original.getTasks(), tasks, table(config, "tasks"), "taskID", TaskRegistry.INSTANCE,
                ITask::getFactoryID, FactoryTaskPlaceholder.INSTANCE.getRegistryName(), entryUpdates);
            for (var old : original.getTasks().getEntries()) {
                if (old.getValue() instanceof TaskBase task && tasks.getValue(old.getID()) != task) {
                    task.getUsersWithProgressData(affectedPlayers);
                }
            }
        }
        RewardStorage rewards = null;
        if (config.hasKey("rewards")) {
            rewards = new RewardStorage();
            replaceTable(original.getRewards(), rewards, table(config, "rewards"), "rewardID", RewardRegistry.INSTANCE,
                IReward::getFactoryID, FactoryRewardPlaceholder.INSTANCE.getRegistryName(), entryUpdates);
        }
        QuestInstance quest = original.copyForDefinitionEdit(tasks, rewards);
        if (config.hasKey("properties")) {
            if (NbtCompat.getTagId(config, "properties") != 10) throw invalidField();
            applyProperties(quest, config.getCompoundTag("properties"));
        }
        if (config.hasKey("preRequisites")) {
            if (NbtCompat.getTagId(config, "preRequisites") != 9) throw invalidField();
            replaceRequirements(quest, config.getTagList("preRequisites"));
        }
        return quest;
    }

    private static NBTTagList table(NBTTagCompound config, String field) throws QuestEditTransaction.Rejected {
        if (NbtCompat.getTagId(config, field) != 9) throw invalidField();
        NBTTagList table = config.getTagList(field);
        if (table.tagCount() > EditFieldLimits.MAX_ENTRIES_PER_TABLE) throw invalidField();
        return table;
    }

    private static <T extends INBTSaveLoad<NBTTagCompound>> void replaceTable(IDatabase<T> stored,
        IDatabase<T> replacement, NBTTagList received, String typeField, IRegistry<?, T> registry,
        Function<T, ResourceKey> typeOf, ResourceKey placeholderId, List<EntryUpdate> entryUpdates)
        throws QuestEditTransaction.Rejected {
        Set<Integer> sources = new HashSet<>();
        for (int row = 0; row < received.tagCount(); row++) {
            NBTTagCompound entry = NbtCompat.getCompoundAt(received, row);
            if (entry == null || NbtCompat.getTagId(entry, typeField) != 8
                || NbtCompat.getTagId(entry, "index") != 3) throw invalidField();
            int index = entry.getInteger("index");
            if (index < 0 || index >= received.tagCount() || replacement.getValue(index) != null) throw invalidField();
            boolean hasSource = entry.hasKey(QuestEditEntry.SOURCE_INDEX);
            if (hasSource && NbtCompat.getTagId(entry, QuestEditEntry.SOURCE_INDEX) != 3) throw invalidField();
            int source = hasSource ? entry.getInteger(QuestEditEntry.SOURCE_INDEX) : QuestEditEntry.NEW_ENTRY;
            if (source < QuestEditEntry.NEW_ENTRY) throw invalidField();

            ResourceKey type = ResourceKey.parse(entry.getString(typeField));
            boolean placeholder = placeholderId.equals(type);
            if (!placeholder && registry.getFactory(type) == null) throw invalidField();
            NBTTagCompound definition = NbtCompat.copyWithNormalizedLists(entry);
            definition.removeTag(QuestEditEntry.SOURCE_INDEX);
            definition.removeTag("index");
            definition.removeTag(typeField);
            T value;
            if (source == QuestEditEntry.NEW_ENTRY) {
                // Opaque imported definitions can be kept or removed. They have no editable factory fields.
                if (placeholder) throw invalidField();
                value = registry.createNew(type);
                if (value == null || !type.equals(typeOf.apply(value))) throw invalidField();
                readDefinition(value, definition);
            } else {
                value = stored.getValue(source);
                if (value == null || !sources.add(source) || !type.equals(typeOf.apply(value))) throw invalidField();
                NBTTagCompound previous = value.writeToNBT(new NBTTagCompound());
                if (!definition.equals(NbtCompat.copyWithNormalizedLists(previous))) {
                    if (placeholder) throw invalidField();
                    entryUpdates.add(new EntryUpdate(value, (NBTTagCompound) previous.copy(), definition));
                }
            }
            replacement.add(index, value);
        }
    }

    private static void readDefinition(INBTSaveLoad<NBTTagCompound> entry, NBTTagCompound definition)
        throws QuestEditTransaction.Rejected {
        try {
            entry.readFromNBT(definition);
        } catch (RuntimeException invalidDefinition) {
            var rejection = invalidField();
            rejection.initCause(invalidDefinition);
            throw rejection;
        }
    }

    record EntryUpdate(INBTSaveLoad<NBTTagCompound> entry, NBTTagCompound before, NBTTagCompound after) {
        void apply() throws QuestEditTransaction.Rejected {
            readDefinition(entry, after);
        }

        void restore() {
            entry.readFromNBT(before);
        }
    }

    private static void applyProperties(QuestInstance quest, NBTTagCompound properties)
        throws QuestEditTransaction.Rejected {
        NBTTagCompound existing = quest.writeProperties();
        for (String domain : NbtCompat.sortedKeys(properties)) {
            if (NbtCompat.getTagId(properties, domain) != 10) throw invalidField();
            NBTTagCompound patch = properties.getCompoundTag(domain);
            for (String key : NbtCompat.sortedKeys(patch)) {
                IPropertyType<?> property = "betterquesting".equals(domain) ? QUEST_PROPERTIES.get(key) : null;
                NBTBase tag = patch.getTag(key);
                if (property == null) {
                    // A full config may echo an opaque migrated property, while edits preserve its stored value.
                    if (NbtCompat.getTagId(existing, domain) != 10
                        || !tag.equals(existing.getCompoundTag(domain).getTag(key))) throw invalidField();
                    continue;
                }
                applyProperty(quest, property, tag);
            }
        }
    }

    private static <T> void applyProperty(QuestInstance quest, IPropertyType<T> property, NBTBase tag)
        throws QuestEditTransaction.Rejected {
        T value = property.readValue(tag);
        if (tag.getId() != property.writeValue(value).getId() || !validProperty(property, value, tag)) {
            throw invalidField();
        }
        quest.setProperty(property, value);
    }

    private static boolean validProperty(IPropertyType<?> property, Object value, NBTBase tag) {
        if (value instanceof String text) {
            if (text.isEmpty()) return property != NativeProps.NAME;
            EditFieldLimits.Limits limits = property == NativeProps.NAME ? EditFieldLimits.QUEST_TITLE
                : property == NativeProps.DESC ? EditFieldLimits.QUEST_DESCRIPTION
                : new EditFieldLimits.Limits(256, property == NativeProps.NOTIFICATION_SUBTITLE);
            return EditFieldLimits.check(text, limits) == EditFieldLimits.Violation.OK;
        }
        if (value instanceof Enum<?> option) {
            return option.name().equals(((NBTTagString) tag).data);
        }
        if (value instanceof Boolean) {
            int raw = NbtNumbers.readAsByte(tag);
            return raw == 0 || raw == 1;
        }
        if (value instanceof Float raw) return raw == -1F || (raw >= 0F && raw <= 1200F);
        if (value instanceof Integer raw) {
            if (property == NativeProps.PARTICLE_COUNT) return raw >= -1 && raw <= 1024;
            if (property == NativeProps.REPEAT_TIME) return raw >= -1;
            if (property == NativeProps.NOTIFICATION_EFFECT) return raw >= -1 && raw <= 6;
            return raw == Integer.MIN_VALUE || (raw >= -16_384 && raw <= 16_384);
        }
        return false;
    }

    private static void replaceRequirements(QuestInstance quest, NBTTagList requirements)
        throws QuestEditTransaction.Rejected {
        Map<UUID, RequirementType> types = new HashMap<>();
        for (int index = 0; index < requirements.tagCount(); index++) {
            NBTTagCompound entry = NbtCompat.getCompoundAt(requirements, index);
            UUID id = UuidValueType.QUEST.tryReadLongId(entry).orElseThrow(QuestEditValidation::invalidField);
            RequirementType type = RequirementType.NORMAL;
            if (entry.hasKey("type")) {
                if (NbtCompat.getTagId(entry, "type") != 1) throw invalidField();
                byte raw = entry.getByte("type");
                type = RequirementType.from(raw);
                if (type.id() != raw) throw invalidField();
            }
            if (types.putIfAbsent(id, type) != null) throw invalidField();
        }
        quest.setRequirements(types.keySet());
        types.forEach(quest::setRequirementType);
    }

    private static QuestEditTransaction.Rejected invalidField() {
        return new QuestEditTransaction.Rejected(QuestEditTransaction.Reason.INVALID_FIELD);
    }
}
