package com.github.postyizhan.betterquesting.questing.edit;

import com.github.postyizhan.betterquesting.api.properties.IPropertyType;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import com.github.postyizhan.betterquesting.api.util.NbtUuid.UuidValueType;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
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

    static void applyConfig(QuestInstance quest, NBTTagCompound config) throws QuestEditTransaction.Rejected {
        for (String field : NbtCompat.sortedKeys(config)) {
            if (!CONFIG_FIELDS.contains(field)) throw invalidField();
        }
        checkUnchangedTable(config, "tasks", () -> quest.getTasks().writeToNBT(new NBTTagList(), null));
        checkUnchangedTable(config, "rewards", () -> quest.getRewards().writeToNBT(new NBTTagList(), null));
        if (config.hasKey("properties")) {
            if (NbtCompat.getTagId(config, "properties") != 10) throw invalidField();
            applyProperties(quest, config.getCompoundTag("properties"));
        }
        if (config.hasKey("preRequisites")) {
            if (NbtCompat.getTagId(config, "preRequisites") != 9) throw invalidField();
            replaceRequirements(quest, config.getTagList("preRequisites"));
        }
    }

    private static void checkUnchangedTable(NBTTagCompound config, String field,
        Supplier<NBTTagList> currentTable) throws QuestEditTransaction.Rejected {
        if (!config.hasKey(field)) return;
        if (NbtCompat.getTagId(config, field) != 9) throw invalidField();
        NBTTagList received = config.getTagList(field);
        NBTTagList stored = currentTable.get();
        if (received.tagCount() != stored.tagCount()) throw invalidField();
        for (int index = 0; index < received.tagCount(); index++) {
            if (!received.tagAt(index).equals(stored.tagAt(index))) throw invalidField();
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
