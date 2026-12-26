package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.client.ClientSettingsStorage;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.ConfigTab;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.SimpleConfigs;
import fi.dy.masa.malilib.util.JsonUtils;
import java.io.File;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigEnum;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.hotkeys.IHotkeyCallback;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import net.minecraft.Minecraft;
import org.lwjgl.input.Keyboard;

/**
 * Unified ManyLib {@link SimpleConfigs} page exposing BetterQuesting's client hotkeys,
 * general UI settings, and notification preferences across three {@link ConfigTab}s.
 *
 * <p>Because ManyLib 2.3.1's {@code ConfigString}, {@code ConfigBoolean}, and {@code ConfigEnum}
 * do not invoke {@code onValueChanged} from {@code setValueFromString}/{@code setValueFromJsonElement},
 * {@link Configs#load()} and {@link Configs#save()} explicitly synchronize all option values
 * back into {@link BQ_Settings} and {@link ClientSettingsStorage}.</p>
 */
public final class QuestListHotkeys {
    /** Name of the config page shown on ManyLib's config screen. */
    public static final String CONFIG_NAME = "betterquesting";

    /** Name of the open-quests hotkey inside the config page. */
    public static final String OPEN_QUESTS_NAME = "betterquesting.openQuests";

    /** Default key bound to the open-quests hotkey. */
    public static final String OPEN_QUESTS_DEFAULT_KEYS = "B";

    public enum NotificationStyle {
        TITLE,
        CLASSIC,
        OFF;

        public static NotificationStyle fromSetting(String raw) {
            if (raw == null) return TITLE;
            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "classic" -> CLASSIC;
                case "off" -> OFF;
                default -> TITLE;
            };
        }

        public String toSetting() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final ConfigHotkey OPEN_QUESTS = new ConfigHotkey(
        OPEN_QUESTS_NAME, OPEN_QUESTS_DEFAULT_KEYS, "Open quest book");
    private static final ConfigHotkey OPEN_PARTY = new ConfigHotkey(
        "betterquesting.openParty", "P", "Open party screen");
    private static final ConfigHotkey OPEN_CONFIG = new ConfigHotkey(
        "betterquesting.openConfig", "", "Open BetterQuesting config screen");

    // General settings
    private static final ConfigString CUR_THEME = new ConfigString(
        "betterquesting.curTheme", "betterquesting:light", "Current questing theme ID");
    private static final ConfigBoolean USE_BOOKMARK = new ConfigBoolean(
        "betterquesting.useBookmark", true, "Reopen last viewed quest screen");
    private static final ConfigBoolean MOUSE_BACK_BUTTON = new ConfigBoolean(
        "betterquesting.mouseBackButton", true, "Use mouse back button to navigate back");
    private static final ConfigBoolean LOCK_TRAY = new ConfigBoolean(
        "betterquesting.lockTray", true, "Keep chapter list expanded on open");
    private static final ConfigBoolean HIDE_LOCKED_LINES = new ConfigBoolean(
        "betterquesting.hideLockedQuestLines", false, "Hide chapters with no visible quests");
    private static final ConfigBoolean VIEW_MODE = new ConfigBoolean(
        "betterquesting.viewMode", false, "Preview locked non-hidden quests");
    private static final ConfigBoolean VIEW_MODE_BTN = new ConfigBoolean(
        "betterquesting.viewModeBtn", false, "Show view mode button");
    private static final ConfigBoolean VIEW_MODE_ALL_LINES = new ConfigBoolean(
        "betterquesting.viewModeAllQuestLine", false, "Show locked chapters in view mode");
    private static final ConfigBoolean ALWAYS_DRAW_IMPLICIT = new ConfigBoolean(
        "betterquesting.alwaysDrawImplicit", false, "Always draw implicit dependency lines");
    private static final ConfigBoolean SHOW_DEP_ARROWS = new ConfigBoolean(
        "betterquesting.showDependencyArrows", true, "Render directional dependency arrows");
    private static final ConfigBoolean ANIMATE_DEP_ARROWS = new ConfigBoolean(
        "betterquesting.animateDependencyArrows", true, "Animate arrows on quest hover");
    private static final ConfigBoolean FORCE_MONOCHROME = new ConfigBoolean(
        "betterquesting.forceMonochromeText", false, "Strip color formatting from quest text");
    private static final ConfigBoolean CLAIM_ALL_CONFIRM = new ConfigBoolean(
        "betterquesting.claimAllConfirmation", true, "Confirm before Claim All");
    private static final ConfigBoolean CLAIM_ALL_RANDOM = new ConfigBoolean(
        "betterquesting.claimAllRandomChoice", false, "Randomly select choice rewards on Claim All");
    private static final ConfigBoolean ZOOM_IN_CURSOR = new ConfigBoolean(
        "betterquesting.zoomInToCursor", true, "Zoom in towards cursor");
    private static final ConfigBoolean ZOOM_OUT_CURSOR = new ConfigBoolean(
        "betterquesting.zoomOutToCursor", false, "Zoom out towards cursor");
    private static final ConfigDouble ZOOM_SPEED = new ConfigDouble(
        "betterquesting.zoomSpeed", 1.25, 1.05, 3.0, true, "Canvas zoom speed");
    private static final ConfigDouble SCROLL_MULTIPLIER = new ConfigDouble(
        "betterquesting.scrollMultiplier", 1.0, 0.1, 10.0, true, "Scroll speed multiplier");
    private static final ConfigInteger GUI_WIDTH = new ConfigInteger(
        "betterquesting.guiWidth", -1, -1, 4096, false, "Max GUI width (-1 to disable)");
    private static final ConfigInteger GUI_HEIGHT = new ConfigInteger(
        "betterquesting.guiHeight", -1, -1, 4096, false, "Max GUI height (-1 to disable)");
    private static final ConfigDouble TEXT_WIDTH_CORRECTION = new ConfigDouble(
        "betterquesting.textWidthCorrection", 1.0, 0.01, 10.0, true, "Text wrapping width multiplier");

    // Notification settings
    private static final ConfigBoolean QUEST_NOTICES = new ConfigBoolean(
        "betterquesting.questNotices", true, "Enable quest completion notices");
    private static final ConfigEnum<NotificationStyle> NOTIFICATION_STYLE = new ConfigEnum<>(
        "betterquesting.notificationStyle", NotificationStyle.TITLE, "Notification display style");
    private static final ConfigBoolean SHOW_NOTIFICATION_ICON = new ConfigBoolean(
        "betterquesting.showNotificationIcon", true, "Show quest icon in notices");
    private static final ConfigDouble NOTIFICATION_DURATION = new ConfigDouble(
        "betterquesting.notificationDuration", 4.5, 1.0, 15.0, true, "Notice duration (seconds)");
    private static final ConfigDouble NOTIFICATION_FADE_IN = new ConfigDouble(
        "betterquesting.notificationFadeIn", 0.5, 0.0, 5.0, true, "Notice fade-in duration (seconds)");
    private static final ConfigDouble NOTIFICATION_FADE_OUT = new ConfigDouble(
        "betterquesting.notificationFadeOut", 1.0, 0.0, 5.0, true, "Notice fade-out duration (seconds)");
    private static final ConfigDouble NOTIFICATION_ICON_SCALE = new ConfigDouble(
        "betterquesting.notificationIconScale", 4.0, 0.5, 8.0, true, "Notice icon scale");
    private static final ConfigInteger NOTIFICATION_ICON_OFFSET_Y = new ConfigInteger(
        "betterquesting.notificationIconOffsetY", -25, -100, 100, false, "Notice icon Y offset");

    private static final List<ConfigBase<?>> GENERAL_VALUES = List.of(
        CUR_THEME, USE_BOOKMARK, MOUSE_BACK_BUTTON, LOCK_TRAY, HIDE_LOCKED_LINES,
        VIEW_MODE, VIEW_MODE_BTN, VIEW_MODE_ALL_LINES, ALWAYS_DRAW_IMPLICIT,
        SHOW_DEP_ARROWS, ANIMATE_DEP_ARROWS, FORCE_MONOCHROME,
        CLAIM_ALL_CONFIRM, CLAIM_ALL_RANDOM, ZOOM_IN_CURSOR, ZOOM_OUT_CURSOR,
        ZOOM_SPEED, SCROLL_MULTIPLIER, GUI_WIDTH, GUI_HEIGHT, TEXT_WIDTH_CORRECTION);

    private static final List<ConfigBase<?>> NOTIFICATION_VALUES = List.of(
        QUEST_NOTICES, NOTIFICATION_STYLE, SHOW_NOTIFICATION_ICON,
        NOTIFICATION_DURATION, NOTIFICATION_FADE_IN, NOTIFICATION_FADE_OUT,
        NOTIFICATION_ICON_SCALE, NOTIFICATION_ICON_OFFSET_Y);

    private static final List<ConfigBase<?>> ALL_VALUES = buildAllValues();
    private static final List<ConfigHotkey> ALL_HOTKEYS = List.of(OPEN_QUESTS, OPEN_PARTY, OPEN_CONFIG);

    private static final Configs CONFIGS = new Configs();

    private static boolean registered;
    private static boolean syncing;

    private QuestListHotkeys() {
    }

    private static List<ConfigBase<?>> buildAllValues() {
        List<ConfigBase<?>> list = new ArrayList<>(GENERAL_VALUES.size() + NOTIFICATION_VALUES.size());
        list.addAll(GENERAL_VALUES);
        list.addAll(NOTIFICATION_VALUES);
        return List.copyOf(list);
    }

    /**
     * Registers the config page and hotkey callbacks exactly once; later calls do nothing.
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ConfigManager.getInstance().registerConfig(CONFIGS);
        OPEN_QUESTS.getKeybind().setCallback(callback(QuestListScreenOpener::openQuestList));
        OPEN_PARTY.getKeybind().setCallback(callback(PartyScreenOpener::open));
        OPEN_CONFIG.getKeybind().setCallback(callback(() -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null) return false;
            GuiScreenCanvas.openScreen(CONFIGS.getConfigScreen(mc.currentScreen));
            return true;
        }));
    }

    static IHotkeyCallback callback(BooleanSupplier openScreen) {
        Objects.requireNonNull(openScreen, "openScreen");
        return (action, key) -> action == KeyAction.PRESS && openScreen.getAsBoolean();
    }

    static Configs configs() {
        return CONFIGS;
    }

    static ConfigHotkey openQuests() {
        return OPEN_QUESTS;
    }

    public static boolean matchesOpenQuestsKey(int keyCode) {
        return matchesKeyChord(OPEN_QUESTS.getKeybind().getKeys(), keyCode, Keyboard::isKeyDown);
    }

    public static boolean matchesKeyChord(List<Integer> keys, int triggerKey, IntPredicate isDown) {
        if (keys == null || keys.isEmpty() || !keys.contains(triggerKey)) {
            return false;
        }
        for (int key : keys) {
            if (key != triggerKey && !isDown.test(key)) {
                return false;
            }
        }
        return true;
    }

    static String partyKeys() {
        var keybind = OPEN_PARTY.getKeybind();
        return keybind.getKeys().isEmpty() ? "" : keybind.getKeysDisplayString();
    }

    public static void syncFromSettings() {
        if (syncing) return;
        syncing = true;
        try {
            CUR_THEME.setValueFromString(BQ_Settings.curTheme == null ? "betterquesting:light" : BQ_Settings.curTheme);
            USE_BOOKMARK.setBooleanValue(BQ_Settings.useBookmark);
            MOUSE_BACK_BUTTON.setBooleanValue(BQ_Settings.mouseBackButton);
            LOCK_TRAY.setBooleanValue(BQ_Settings.lockTray);
            HIDE_LOCKED_LINES.setBooleanValue(BQ_Settings.hideLockedQuestLines);
            VIEW_MODE.setBooleanValue(BQ_Settings.viewMode);
            VIEW_MODE_BTN.setBooleanValue(BQ_Settings.viewModeBtn);
            VIEW_MODE_ALL_LINES.setBooleanValue(BQ_Settings.viewModeAllQuestLine);
            ALWAYS_DRAW_IMPLICIT.setBooleanValue(BQ_Settings.alwaysDrawImplicit);
            SHOW_DEP_ARROWS.setBooleanValue(BQ_Settings.showDependencyArrows);
            ANIMATE_DEP_ARROWS.setBooleanValue(BQ_Settings.animateDependencyArrows);
            FORCE_MONOCHROME.setBooleanValue(BQ_Settings.forceMonochromeText);
            CLAIM_ALL_CONFIRM.setBooleanValue(BQ_Settings.claimAllConfirmation);
            CLAIM_ALL_RANDOM.setBooleanValue(BQ_Settings.claimAllRandomChoice);
            ZOOM_IN_CURSOR.setBooleanValue(BQ_Settings.zoomInToCursor);
            ZOOM_OUT_CURSOR.setBooleanValue(BQ_Settings.zoomOutToCursor);
            ZOOM_SPEED.setDoubleValue(BQ_Settings.zoomSpeed);
            SCROLL_MULTIPLIER.setDoubleValue(BQ_Settings.scrollMultiplier);
            GUI_WIDTH.setIntegerValue(BQ_Settings.guiWidth);
            GUI_HEIGHT.setIntegerValue(BQ_Settings.guiHeight);
            TEXT_WIDTH_CORRECTION.setDoubleValue(BQ_Settings.textWidthCorrection);
            QUEST_NOTICES.setBooleanValue(BQ_Settings.questNotices);
            NOTIFICATION_STYLE.setEnumValue(NotificationStyle.fromSetting(BQ_Settings.notificationStyle));
            SHOW_NOTIFICATION_ICON.setBooleanValue(BQ_Settings.showNotificationIcon);
            NOTIFICATION_DURATION.setDoubleValue(BQ_Settings.notificationDuration);
            NOTIFICATION_FADE_IN.setDoubleValue(BQ_Settings.notificationFadeIn);
            NOTIFICATION_FADE_OUT.setDoubleValue(BQ_Settings.notificationFadeOut);
            NOTIFICATION_ICON_SCALE.setDoubleValue(BQ_Settings.notificationIconScale);
            NOTIFICATION_ICON_OFFSET_Y.setIntegerValue(BQ_Settings.notificationIconOffsetY);
        } finally {
            syncing = false;
        }
    }

    public static void applyToSettings() {
        if (syncing) return;
        syncing = true;
        try {
            String prevTheme = BQ_Settings.curTheme;
            String nextTheme = CUR_THEME.getStringValue();
            if (nextTheme != null && !nextTheme.isBlank()) {
                BQ_Settings.curTheme = nextTheme.trim();
            }
            BQ_Settings.useBookmark = USE_BOOKMARK.getBooleanValue();
            BQ_Settings.mouseBackButton = MOUSE_BACK_BUTTON.getBooleanValue();
            BQ_Settings.lockTray = LOCK_TRAY.getBooleanValue();
            BQ_Settings.hideLockedQuestLines = HIDE_LOCKED_LINES.getBooleanValue();
            BQ_Settings.viewMode = VIEW_MODE.getBooleanValue();
            BQ_Settings.viewModeBtn = VIEW_MODE_BTN.getBooleanValue();
            BQ_Settings.viewModeAllQuestLine = VIEW_MODE_ALL_LINES.getBooleanValue();
            BQ_Settings.alwaysDrawImplicit = ALWAYS_DRAW_IMPLICIT.getBooleanValue();
            BQ_Settings.showDependencyArrows = SHOW_DEP_ARROWS.getBooleanValue();
            BQ_Settings.animateDependencyArrows = ANIMATE_DEP_ARROWS.getBooleanValue();
            BQ_Settings.forceMonochromeText = FORCE_MONOCHROME.getBooleanValue();
            BQ_Settings.claimAllConfirmation = CLAIM_ALL_CONFIRM.getBooleanValue();
            BQ_Settings.claimAllRandomChoice = CLAIM_ALL_RANDOM.getBooleanValue();
            BQ_Settings.zoomInToCursor = ZOOM_IN_CURSOR.getBooleanValue();
            BQ_Settings.zoomOutToCursor = ZOOM_OUT_CURSOR.getBooleanValue();
            BQ_Settings.zoomSpeed = (float) ZOOM_SPEED.getDoubleValue();
            BQ_Settings.scrollMultiplier = (float) SCROLL_MULTIPLIER.getDoubleValue();
            BQ_Settings.guiWidth = GUI_WIDTH.getIntegerValue();
            BQ_Settings.guiHeight = GUI_HEIGHT.getIntegerValue();
            BQ_Settings.textWidthCorrection = (float) TEXT_WIDTH_CORRECTION.getDoubleValue();
            BQ_Settings.questNotices = QUEST_NOTICES.getBooleanValue();
            BQ_Settings.notificationStyle = NOTIFICATION_STYLE.getEnumValue().toSetting();
            BQ_Settings.showNotificationIcon = SHOW_NOTIFICATION_ICON.getBooleanValue();
            BQ_Settings.notificationDuration = (float) NOTIFICATION_DURATION.getDoubleValue();
            BQ_Settings.notificationFadeIn = (float) NOTIFICATION_FADE_IN.getDoubleValue();
            BQ_Settings.notificationFadeOut = (float) NOTIFICATION_FADE_OUT.getDoubleValue();
            BQ_Settings.notificationIconScale = (float) NOTIFICATION_ICON_SCALE.getDoubleValue();
            BQ_Settings.notificationIconOffsetY = NOTIFICATION_ICON_OFFSET_Y.getIntegerValue();

            if (!Objects.equals(prevTheme, BQ_Settings.curTheme)) {
                ResourceKey key = ResourceKey.parse(BQ_Settings.curTheme);
                if (key != null && ThemeRegistry.INSTANCE.getTheme(key) != null) {
                    ThemeRegistry.INSTANCE.setTheme(key);
                }
            }
            ClientSettingsStorage.save();
        } finally {
            syncing = false;
        }
    }

    /** The ManyLib config page holding BetterQuesting's hotkeys, general settings, and notification settings. */
    public static final class Configs extends SimpleConfigs {
        private static final List<ConfigTab> TABS = List.of(
            new ConfigTab("general", GENERAL_VALUES),
            new ConfigTab("notifications", NOTIFICATION_VALUES),
            new ConfigTab("hotkey", ALL_HOTKEYS));

        private Configs() {
            super(CONFIG_NAME, ALL_HOTKEYS, ALL_VALUES, "BetterQuesting");
        }

        @Override
        public List<ConfigTab> getConfigTabs() {
            return TABS;
        }

        /**
         * Startup loader where {@link ClientSettingsStorage} is authoritative for values and
         * ManyLib's JSON file is authoritative for hotkeys. Prevents stale values in
         * {@code config/betterquesting.json} from reverting changes made in BetterQuesting's own
         * theme/notification/questline UIs.
         */
        public void loadStartup() {
            loadStartup(this.optionsFile);
        }

        void loadStartup(File targetFile) {
            if (targetFile != null && targetFile.exists()) {
                JsonElement el = JsonUtils.parseJsonFile(targetFile);
                if (el != null && el.isJsonObject()) {
                    ConfigUtils.readConfigBase(el.getAsJsonObject(), "HotKeys", this.hotkeys);
                }
            }
            syncFromSettings();
            writeOptionsFile(targetFile);
        }

        private void writeOptionsFile(File targetFile) {
            if (targetFile == null) return;
            File previous = this.optionsFile;
            this.optionsFile = targetFile;
            try {
                super.save();
            } finally {
                this.optionsFile = previous;
            }
        }

        @Override
        public void load() {
            if (!this.optionsFile.exists()) {
                writeOptionsFile(this.optionsFile);
                return;
            }
            JsonElement el = JsonUtils.parseJsonFile(this.optionsFile);
            if (el != null && el.isJsonObject()) {
                JsonObject obj = el.getAsJsonObject();
                ConfigUtils.readConfigBase(obj, "HotKeys", this.hotkeys);
                ConfigUtils.readConfigBase(obj, "Values", this.values);
                writeOptionsFile(this.optionsFile);
                applyToSettings();
            }
        }

        @Override
        public void save() {
            writeOptionsFile(this.optionsFile);
            applyToSettings();
        }
    }
}
