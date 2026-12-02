package com.github.postyizhan.betterquesting.platform.fml.client;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.SimpleConfigs;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.IHotkeyCallback;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Hotkey that opens the read-only quest list.
 *
 * <p>This is the minimal implementation of the "quest book open hotkey" item in plan.md stage 5.
 * It does not add a second way to open the quest list: the only thing the key does is call
 * {@link QuestListScreenOpener#openQuestList()}, the single production entry point. When that
 * call returns {@code false} (no snapshot, unusable viewport, or no screen) the key is left
 * uncancelled so the platform keeps processing it normally.</p>
 *
 * <p>The callback is invoked by ManyLib's key dispatch on the client main thread. The hotkey uses
 * ManyLib's default {@code KeybindSettings}: the {@code INGAME} context, so it only fires while no
 * other screen is open, and {@code PRESS} activation. The default key is {@code B}. Because the
 * config is registered with {@link ConfigManager}, the hotkey appears on ManyLib's config screen
 * where the key can be rebound.</p>
 *
 * <p>Evidence level: JVM tests cover the callback decision and the one-time registration only.
 * Whether the key actually opens the screen in a live client has not been verified.</p>
 */
public final class QuestListHotkeys {
    /** Name of the config page shown on ManyLib's config screen. */
    public static final String CONFIG_NAME = "betterquesting";

    /** Name of the open-quests hotkey inside the config page. */
    public static final String OPEN_QUESTS_NAME = "betterquesting.openQuests";

    /** Default key bound to the open-quests hotkey. */
    public static final String OPEN_QUESTS_DEFAULT_KEYS = "B";

    private static final ConfigHotkey OPEN_QUESTS = new ConfigHotkey(
        OPEN_QUESTS_NAME, OPEN_QUESTS_DEFAULT_KEYS, "打开任务列表");

    private static final Configs CONFIGS = new Configs();

    private static boolean registered;

    private QuestListHotkeys() {
    }

    /**
     * Registers the config page and the hotkey callback exactly once; later calls do nothing.
     *
     * <p>Must be called from ManyLib's initialization handler phase, which is where
     * {@code registerModHandlers()} runs before ManyLib refreshes its used-key set. Registering
     * earlier or later would leave the keybind outside that refresh.</p>
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ConfigManager.getInstance().registerConfig(CONFIGS);
        OPEN_QUESTS.getKeybind().setCallback(callback(QuestListScreenOpener::openQuestList));
    }

    /**
     * Builds the hotkey callback around the given open action.
     *
     * @param openQuestList the action that tries to open the quest list; {@code true} means it opened
     * @return a callback that only reacts to {@link KeyAction#PRESS} and cancels the key exactly when
     *     the action reports that it opened the screen
     */
    static IHotkeyCallback callback(BooleanSupplier openQuestList) {
        Objects.requireNonNull(openQuestList, "openQuestList");
        return (action, key) -> action == KeyAction.PRESS && openQuestList.getAsBoolean();
    }

    /** Returns the config page that {@link #register()} hands to ManyLib. */
    static Configs configs() {
        return CONFIGS;
    }

    /** Returns the open-quests hotkey instance that {@link #register()} binds the callback to. */
    static ConfigHotkey openQuests() {
        return OPEN_QUESTS;
    }

    /** The ManyLib config page holding the BetterQuesting hotkeys. */
    public static final class Configs extends SimpleConfigs {
        private Configs() {
            super(CONFIG_NAME, List.of(OPEN_QUESTS), List.of(), "BetterQuesting 只读任务列表");
        }
    }
}
