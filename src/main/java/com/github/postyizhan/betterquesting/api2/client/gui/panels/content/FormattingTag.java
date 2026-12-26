package com.github.postyizhan.betterquesting.api2.client.gui.panels.content;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.IGuiTheme;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Formatting tags for {@link PanelTextBox}, ported from upstream
 * {@code betterquesting.api2.client.gui.panels.content.FormattingTag} using pure JDK collections.
 */
public enum FormattingTag {
    NOTE("note"),
    WARNING("warn"),
    QUEST("quest"),

    BOLD("bold"),
    ITALIC("italic"),
    UNDERLINE("underline"),
    STRIKETHROUGH("strikethrough"),
    OBFUSCATED("obfuscated"),

    URL("url"),
    QUESTLINK("questlink");

    public static final Map<String, FormattingTag> NAME_TO_VALUE_MAP;

    private static final Pattern OPENING_TAG_PATTERN = Pattern.compile("\\[([0-9a-zA-Z]+)((?: [0-9a-zA-Z]+=[^ ]+)*)]");
    private static final Pattern OPENING_TAG_PARAMS_PATTERN = Pattern.compile(" ([0-9a-zA-Z]+)=([^ ]+)");
    private static final Pattern CLOSING_TAG_PATTERN = Pattern.compile("\\[/([0-9a-zA-Z]+)]");

    private static final String BQ_DARK_THEME = "betterquesting:dark";
    private static final String BQ_ENDER_THEME = "betterquesting:ender";
    private static final String BQ_OVERWORLD_THEME = "betterquesting:overworld";
    private static final String BQ_STRONGHOLD_THEME = "betterquesting:stronghold";

    private static final Map<FormattingTag, String> DEFAULT_FORMATTING_STRING_MAP;
    private static final Map<FormattingTag, Map<String, String>> THEME_FORMATTING_STRING_MAP;
    private static final Map<FormattingTag, String> TEXT_FORMATTING_STRING_MAP;

    static {
        Map<String, FormattingTag> byName = new LinkedHashMap<>();
        for (FormattingTag tag : values()) {
            byName.put(tag.getName(), tag);
        }
        NAME_TO_VALUE_MAP = Collections.unmodifiableMap(byName);

        EnumMap<FormattingTag, String> defaults = new EnumMap<>(FormattingTag.class);
        defaults.put(NOTE, "§3");
        defaults.put(WARNING, "§4");
        defaults.put(QUEST, "§2");
        defaults.put(URL, "§1");
        defaults.put(QUESTLINK, "§1");
        DEFAULT_FORMATTING_STRING_MAP = Collections.unmodifiableMap(defaults);

        EnumMap<FormattingTag, Map<String, String>> byTheme = new EnumMap<>(FormattingTag.class);
        putTheme(byTheme, NOTE, BQ_ENDER_THEME, "§b");
        putTheme(byTheme, NOTE, BQ_OVERWORLD_THEME, "§b");
        putTheme(byTheme, NOTE, BQ_STRONGHOLD_THEME, "§b");
        putTheme(byTheme, WARNING, BQ_DARK_THEME, "§c");
        putTheme(byTheme, WARNING, BQ_OVERWORLD_THEME, "§c");
        putTheme(byTheme, WARNING, BQ_STRONGHOLD_THEME, "§c");
        putTheme(byTheme, QUEST, BQ_DARK_THEME, "§a");
        putTheme(byTheme, QUEST, BQ_OVERWORLD_THEME, "§a");
        putTheme(byTheme, QUEST, BQ_STRONGHOLD_THEME, "§a");
        putTheme(byTheme, URL, BQ_DARK_THEME, "§9");
        putTheme(byTheme, URL, BQ_OVERWORLD_THEME, "§9");
        putTheme(byTheme, URL, BQ_STRONGHOLD_THEME, "§9");
        putTheme(byTheme, QUESTLINK, BQ_DARK_THEME, "§9");
        putTheme(byTheme, QUESTLINK, BQ_OVERWORLD_THEME, "§9");
        putTheme(byTheme, QUESTLINK, BQ_STRONGHOLD_THEME, "§9");
        THEME_FORMATTING_STRING_MAP = Collections.unmodifiableMap(byTheme);

        EnumMap<FormattingTag, String> styles = new EnumMap<>(FormattingTag.class);
        styles.put(BOLD, "§l");
        styles.put(ITALIC, "§o");
        styles.put(UNDERLINE, "§n");
        styles.put(STRIKETHROUGH, "§m");
        styles.put(OBFUSCATED, "§k");
        styles.put(QUEST, "§n");
        styles.put(URL, "§n");
        styles.put(QUESTLINK, "§n");
        TEXT_FORMATTING_STRING_MAP = Collections.unmodifiableMap(styles);
    }

    private static void putTheme(EnumMap<FormattingTag, Map<String, String>> table, FormattingTag tag,
        String themeId, String code) {
        table.computeIfAbsent(tag, ignored -> new HashMap<>()).put(themeId, code);
    }

    private final String name;

    FormattingTag(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public String getColourFormattingString() {
        if (BQ_Settings.forceMonochromeText && (this == URL || this == QUESTLINK)) {
            return "";
        }
        String themeId = resolveCurrentThemeId();
        Map<String, String> overrides = THEME_FORMATTING_STRING_MAP.get(this);
        String themeCode = overrides == null ? null : overrides.get(themeId);
        return Objects.requireNonNullElse(themeCode, DEFAULT_FORMATTING_STRING_MAP.getOrDefault(this, ""));
    }

    private static String resolveCurrentThemeId() {
        IGuiTheme theme = ThemeRegistry.INSTANCE.getCurrentTheme();
        if (theme != null && theme.getID() != null) {
            return theme.getID().toString();
        }
        return BQ_Settings.curTheme;
    }

    public String getTextFormattingString() {
        return TEXT_FORMATTING_STRING_MAP.getOrDefault(this, "");
    }

    public static Optional<TagInstance> parseOpeningTag(String text) {
        Matcher matcher = OPENING_TAG_PATTERN.matcher(text);
        if (!matcher.matches()) {
            return Optional.empty();
        }

        FormattingTag tag = NAME_TO_VALUE_MAP.get(matcher.group(1));
        if (tag == null) {
            return Optional.empty();
        }

        Map<String, String> paramsMap = new LinkedHashMap<>();
        String params = matcher.group(2);
        if (!params.isEmpty()) {
            Matcher paramMatcher = OPENING_TAG_PARAMS_PATTERN.matcher(params);
            while (paramMatcher.find()) {
                paramsMap.put(paramMatcher.group(1), paramMatcher.group(2));
            }
        }

        return Optional.of(new TagInstance(tag, Collections.unmodifiableMap(paramsMap)));
    }

    public static Optional<FormattingTag> parseClosingTag(String text) {
        Matcher matcher = CLOSING_TAG_PATTERN.matcher(text);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.ofNullable(NAME_TO_VALUE_MAP.get(matcher.group(1)));
    }

    public static class TagInstance {
        private final FormattingTag tag;
        private final Map<String, String> params;

        private TagInstance(FormattingTag tag, Map<String, String> params) {
            this.tag = tag;
            this.params = params;
        }

        public FormattingTag getTag() {
            return tag;
        }

        public Map<String, String> getParams() {
            return params;
        }
    }
}
