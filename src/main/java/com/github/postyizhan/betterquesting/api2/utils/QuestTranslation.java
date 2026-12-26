package com.github.postyizhan.betterquesting.api2.utils;

import com.github.postyizhan.betterquesting.api.properties.IPropertyContainer;
import com.github.postyizhan.betterquesting.api.properties.IPropertyType;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import java.util.Map;
import java.util.UUID;
import net.minecraft.I18n;
import net.minecraft.StatCollector;

/**
 * Port of upstream {@code betterquesting.api2.utils.QuestTranslation} adapted to MITE 1.6.4
 * ({@code I18n.getString}/{@code I18n.getStringParams} and {@code StatCollector.func_94522_b}).
 * Falls back cleanly to the key when Minecraft's client locale table is not initialized (headless
 * unit tests).
 */
public final class QuestTranslation {
    private static final String QUEST_NAME_KEY = "betterquesting.quest.%s.name";
    private static final String QUEST_DESCRIPTION_KEY = "betterquesting.quest.%s.desc";
    private static final String QUEST_LINE_NAME_KEY = "betterquesting.questline.%s.name";
    private static final String QUEST_LINE_DESCRIPTION_KEY = "betterquesting.questline.%s.desc";

    private QuestTranslation() {
    }

    public static String translate(String text, Object... args) {
        if (text == null) return "";
        try {
            String out = (args == null || args.length == 0)
                ? I18n.getString(text)
                : I18n.getStringParams(text, args);
            if (out == null || out.startsWith("Format error: ")) {
                return text;
            }
            return out;
        } catch (RuntimeException unavailableLocale) {
            return text;
        }
    }

    public static String translateTrimmed(String text, Object... args) {
        return translate(text, args).replace("\r", "");
    }

    public static String buildQuestNameKey(UUID questId) {
        return String.format(QUEST_NAME_KEY, UuidConverter.encodeUuidStripPadding(questId));
    }

    public static String translateQuestName(UUID questId, IQuest quest) {
        return translateProperty(buildQuestNameKey(questId), quest, NativeProps.NAME);
    }

    public static String getQuestNameKeyOrPropertyName(UUID questId, IQuest quest) {
        return getKeyOrProperty(buildQuestNameKey(questId), quest, NativeProps.NAME);
    }

    public static String translateQuestName(Map.Entry<UUID, IQuest> entry) {
        return translateQuestName(entry.getKey(), entry.getValue());
    }

    public static String buildQuestDescriptionKey(UUID questId) {
        return String.format(QUEST_DESCRIPTION_KEY, UuidConverter.encodeUuidStripPadding(questId));
    }

    public static String translateQuestDescription(UUID questId, IQuest quest) {
        return translateProperty(buildQuestDescriptionKey(questId), quest, NativeProps.DESC);
    }

    public static String translateQuestDescription(Map.Entry<UUID, IQuest> entry) {
        return translateQuestDescription(entry.getKey(), entry.getValue());
    }

    public static String buildQuestLineNameKey(UUID questLineId) {
        return String.format(QUEST_LINE_NAME_KEY, UuidConverter.encodeUuidStripPadding(questLineId));
    }

    public static String translateQuestLineName(UUID questLineId, IQuestLine questLine) {
        return translateProperty(buildQuestLineNameKey(questLineId), questLine, NativeProps.NAME);
    }

    public static String translateQuestLineName(Map.Entry<UUID, IQuestLine> entry) {
        return translateQuestLineName(entry.getKey(), entry.getValue());
    }

    public static String buildQuestLineDescriptionKey(UUID questLineId) {
        return String.format(QUEST_LINE_DESCRIPTION_KEY, UuidConverter.encodeUuidStripPadding(questLineId));
    }

    public static String translateQuestLineDescription(UUID questLineId, IQuestLine questLine) {
        return translateProperty(buildQuestLineDescriptionKey(questLineId), questLine, NativeProps.DESC);
    }

    public static String translateQuestLineDescription(Map.Entry<UUID, IQuestLine> entry) {
        return translateQuestLineDescription(entry.getKey(), entry.getValue());
    }

    private static String translateProperty(String key, IPropertyContainer container, IPropertyType<String> property) {
        if (canTranslate(key)) {
            return StatCollector.translateToLocalFormatted(key);
        }
        return container.getProperty(property);
    }

    private static String getKeyOrProperty(String key, IPropertyContainer container, IPropertyType<String> property) {
        if (canTranslate(key)) {
            return key;
        }
        return container.getProperty(property);
    }

    private static boolean canTranslate(String key) {
        try {
            return StatCollector.func_94522_b(key);
        } catch (RuntimeException unavailableLocale) {
            return false;
        }
    }
}
