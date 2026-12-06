package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.QuestEditInput;
import com.github.postyizhan.betterquesting.client.gui.QuestEditInput.Clipboard;
import com.github.postyizhan.betterquesting.client.gui.QuestEditInput.Key;
import java.awt.AWTError;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import java.util.Optional;
import org.lwjgl.input.Keyboard;

final class MiteQuestEditInput {
    private MiteQuestEditInput() {}

    static QuestEditInput translate(char character, int code, boolean control, boolean shift) {
        Key key = switch (code) {
            case Keyboard.KEY_BACK -> Key.BACKSPACE;
            case Keyboard.KEY_DELETE -> Key.DELETE;
            case Keyboard.KEY_LEFT -> Key.LEFT;
            case Keyboard.KEY_RIGHT -> Key.RIGHT;
            case Keyboard.KEY_UP -> Key.UP;
            case Keyboard.KEY_DOWN -> Key.DOWN;
            case Keyboard.KEY_HOME -> Key.HOME;
            case Keyboard.KEY_END -> Key.END;
            case Keyboard.KEY_TAB -> Key.TAB;
            case Keyboard.KEY_RETURN, Keyboard.KEY_NUMPADENTER -> Key.ENTER;
            case Keyboard.KEY_ESCAPE -> Key.ESCAPE;
            default -> control ? shortcut(code, shift) : Key.TYPE;
        };
        return key == null ? null : new QuestEditInput(key, character, shift);
    }

    private static Key shortcut(int code, boolean shift) {
        return switch (code) {
            case Keyboard.KEY_A -> Key.SELECT_ALL;
            case Keyboard.KEY_C -> Key.COPY;
            case Keyboard.KEY_V -> Key.PASTE;
            case Keyboard.KEY_Z -> shift ? Key.REDO : Key.UNDO;
            case Keyboard.KEY_Y -> Key.REDO;
            default -> null;
        };
    }

    static Optional<Clipboard> clipboard(QuestEditInput input) {
        return switch (input.key()) {
            case SELECT_ALL, COPY, PASTE -> systemClipboard();
            default -> Optional.empty();
        };
    }

    // GuiScreen's clipboard helpers swallow access failures. The editor needs to report them.
    private static Optional<Clipboard> systemClipboard() {
        try {
            return Optional.of(new DesktopClipboard(Toolkit.getDefaultToolkit().getSystemClipboard()));
        } catch (UnsupportedOperationException | IllegalStateException | SecurityException | AWTError unavailable) {
            return Optional.empty();
        }
    }

    private record DesktopClipboard(java.awt.datatransfer.Clipboard nativeClipboard) implements Clipboard {
        @Override
        public Optional<String> read() {
            try {
                var contents = nativeClipboard.getContents(null);
                if (contents == null || !contents.isDataFlavorSupported(DataFlavor.stringFlavor)) return Optional.of("");
                Object data = contents.getTransferData(DataFlavor.stringFlavor);
                return data instanceof String text ? Optional.of(text) : Optional.empty();
            } catch (UnsupportedFlavorException | IOException | IllegalStateException | SecurityException unavailable) {
                return Optional.empty();
            }
        }

        @Override
        public boolean write(String text) {
            try {
                nativeClipboard.setContents(new StringSelection(text), null);
                return true;
            } catch (IllegalStateException | SecurityException unavailable) {
                return false;
            }
        }
    }
}
