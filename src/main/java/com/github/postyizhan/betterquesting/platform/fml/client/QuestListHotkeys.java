package com.github.postyizhan.betterquesting.platform.fml.client;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.SimpleConfigs;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.IHotkeyCallback;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import org.lwjgl.input.Keyboard;

/**
 * Hotkeys that open the quest book and party screen.
 *
 * <p>The callback is invoked by ManyLib's key dispatch on the client main thread. The hotkey uses
 * ManyLib's default {@code KeybindSettings}: the {@code INGAME} context, so it only fires while no
 * other screen is open, and {@code PRESS} activation. The default keys are {@code B} for the
 * quest book and {@code P} for the party screen. Both can be rebound in ManyLib's config screen.</p>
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
    private static final ConfigHotkey OPEN_PARTY = new ConfigHotkey("betterquesting.openParty", "P", "");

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
        OPEN_PARTY.getKeybind().setCallback(callback(PartyScreenOpener::open));
    }

    /**
     * Builds the hotkey callback around the given open action.
     *
     * @param openScreen the action that tries to open the screen, returning true on success
     * @return a callback that only reacts to {@link KeyAction#PRESS} and cancels the key exactly when
     *     the action reports that it opened the screen
     */
    static IHotkeyCallback callback(BooleanSupplier openScreen) {
        Objects.requireNonNull(openScreen, "openScreen");
        return (action, key) -> action == KeyAction.PRESS && openScreen.getAsBoolean();
    }

    /** Returns the config page that {@link #register()} hands to ManyLib. */
    static Configs configs() {
        return CONFIGS;
    }

    /** Returns the open-quests hotkey instance that {@link #register()} binds the callback to. */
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

    /** The ManyLib config page holding the BetterQuesting hotkeys. */
    public static final class Configs extends SimpleConfigs {
        private Configs() {
            super(CONFIG_NAME, List.of(OPEN_QUESTS, OPEN_PARTY), List.of(), "BetterQuesting 只读任务列表");
        }
    }
}
