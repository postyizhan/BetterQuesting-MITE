package com.github.postyizhan.betterquesting.client.gui;

import java.util.Optional;

/** Keyboard and clipboard operations offered by the client platform. */
public record QuestEditInput(Key key, char character, boolean shift) {
    public enum Key {
        TYPE, BACKSPACE, DELETE, LEFT, RIGHT, UP, DOWN, HOME, END, TAB, ENTER, ESCAPE, SELECT_ALL, COPY, PASTE, UNDO, REDO
    }

    public interface Clipboard {
        /** An empty optional means the clipboard could not be read. */
        Optional<String> read();

        boolean write(String text);
    }
}
