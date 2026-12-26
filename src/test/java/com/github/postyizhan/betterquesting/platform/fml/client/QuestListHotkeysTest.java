package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.IHotkeyCallback;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindMulti;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * JVM-level coverage for {@link QuestListHotkeys}. These tests exercise the callback decision and
 * the one-time registration against the real ManyLib classes. They do not claim the hotkey has
 * been pressed in a live client or that the screen was observed opening.
 */
class QuestListHotkeysTest {
    @Test
    void configExposesQuestAndPartyHotkeysWithTheirDefaultKeys() {
        QuestListHotkeys.Configs configs = QuestListHotkeys.configs();

        assertEquals("betterquesting", configs.getName());
        List<ConfigHotkey> hotkeys = configs.getHotkeys();
        assertEquals(3, hotkeys.size());
        assertEquals("betterquesting.openQuests", hotkeys.get(0).getName());
        assertEquals("B", hotkeys.get(0).getKeybind().getStringValue());
        assertSame(QuestListHotkeys.openQuests(), hotkeys.get(0));
        assertEquals("betterquesting.openParty", hotkeys.get(1).getName());
        assertEquals("P", hotkeys.get(1).getKeybind().getStringValue());
        assertEquals("betterquesting.openConfig", hotkeys.get(2).getName());
        assertEquals("P", QuestListHotkeys.partyKeys());
    }

    @Test
    void pressOpensOnce() {
        AtomicInteger calls = new AtomicInteger();
        IHotkeyCallback callback = QuestListHotkeys.callback(() -> {
            calls.incrementAndGet();
            return true;
        });

        boolean cancel = callback.onKeyAction(KeyAction.PRESS, null);

        assertTrue(cancel);
        assertEquals(1, calls.get());
    }

    @Test
    void releaseDoesNotOpen() {
        AtomicInteger calls = new AtomicInteger();
        IHotkeyCallback callback = QuestListHotkeys.callback(() -> {
            calls.incrementAndGet();
            return true;
        });

        boolean cancel = callback.onKeyAction(KeyAction.RELEASE, null);

        assertFalse(cancel);
        assertEquals(0, calls.get());
    }

    @Test
    void nothingToShowDoesNotCancelTheKey() {
        AtomicInteger calls = new AtomicInteger();
        IHotkeyCallback callback = QuestListHotkeys.callback(() -> {
            calls.incrementAndGet();
            return false;
        });

        boolean cancel = callback.onKeyAction(KeyAction.PRESS, null);

        assertFalse(cancel);
        assertEquals(1, calls.get());
    }

    @Test
    void registerAddsTheConfigToManyLibOnce() {
        QuestListHotkeys.register();
        QuestListHotkeys.register();

        assertSame(QuestListHotkeys.configs(), ConfigManager.getInstance().getConfigMap().get("betterquesting"));
    }

    @Test
    void registerBindsAReplacingCallbackToTheHotkey() {
        KeybindMulti keybind = assertInstanceOf(KeybindMulti.class, QuestListHotkeys.openQuests().getKeybind());
        KeybindMulti party = assertInstanceOf(KeybindMulti.class, QuestListHotkeys.configs().getHotkeys().get(1).getKeybind());

        QuestListHotkeys.register();
        IHotkeyCallback first = keybind.getCallback();

        assertNotNull(first, "register() must install a callback on the openQuests keybind");
        assertNotNull(party.getCallback(), "register() must install a callback on the openParty keybind");
        assertNotSame(QuestListHotkeys.callback(() -> true), first);

        QuestListHotkeys.register();
        assertSame(first, keybind.getCallback(), "register() must not rebind the callback on repeated calls");
    }
}
