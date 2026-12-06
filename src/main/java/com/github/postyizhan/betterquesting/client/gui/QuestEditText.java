package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.QuestEditInput.Clipboard;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A text field with UTF-16 offsets that stay on code point boundaries. */
final class QuestEditText {
    private final Limits limits;
    private String value;
    private int caret;
    private int anchor;
    private char pendingSurrogate;

    QuestEditText(Limits limits, String value) {
        this.limits = limits;
        this.value = value;
        moveTo(value.length(), false);
    }

    String value() { return value; }

    void restore(String text) {
        if (!value.equals(text)) {
            value = text;
            moveTo(text.length(), false);
        }
        resetInput();
    }

    int caret() { return caret; }

    boolean multiline() { return limits.allowLineBreaks(); }

    int selectionStart() { return Math.min(caret, anchor); }

    int selectionEnd() { return Math.max(caret, anchor); }

    String selectedText() { return value.substring(selectionStart(), selectionEnd()); }

    void resetInput() {
        pendingSurrogate = 0;
    }

    /** Returns whether the requested clipboard operation was unavailable. */
    boolean keyTyped(QuestEditInput input, Optional<Clipboard> clipboard) {
        if (input.key() != QuestEditInput.Key.TYPE) resetInput();
        switch (input.key()) {
            case TYPE -> type(input.character());
            case BACKSPACE -> erase(-1);
            case DELETE -> erase(1);
            case LEFT -> move(-1, input.shift());
            case RIGHT -> move(1, input.shift());
            case HOME -> moveTo(0, input.shift());
            case END -> moveTo(value.length(), input.shift());
            case SELECT_ALL, COPY, PASTE -> { return useClipboard(input.key(), clipboard); }
            default -> { }
        }
        return false;
    }

    private void type(char character) {
        if (Character.isHighSurrogate(character)) {
            pendingSurrogate = character;
            return;
        }
        if (pendingSurrogate != 0 && Character.isLowSurrogate(character)) {
            insert(new String(new char[] {pendingSurrogate, character}));
        } else {
            insert(String.valueOf(character));
        }
        resetInput();
    }

    private boolean useClipboard(QuestEditInput.Key key, Optional<Clipboard> clipboard) {
        if (clipboard.isEmpty()) return true;
        switch (key) {
            case SELECT_ALL -> selectAll();
            case COPY -> {
                String selected = selectedText();
                return !selected.isEmpty() && !clipboard.get().write(selected);
            }
            case PASTE -> {
                var pasted = clipboard.get().read();
                pasted.ifPresent(this::insert);
                return pasted.isEmpty();
            }
            default -> throw new IllegalArgumentException("Not a clipboard key: " + key);
        }
        return false;
    }

    void selectAll() {
        anchor = 0;
        caret = value.length();
    }

    void moveTo(int offset, boolean shift) {
        caret = offset;
        if (!shift) anchor = offset;
    }

    void move(int direction, boolean shift) {
        if (!shift && anchor != caret) {
            moveTo(direction < 0 ? selectionStart() : selectionEnd(), false);
        } else {
            moveTo(adjacent(direction), shift);
        }
    }

    void erase(int direction) {
        if (anchor == caret) anchor = adjacent(direction);
        replaceSelection("");
    }

    private int adjacent(int direction) {
        if ((direction < 0 && caret == 0) || (direction > 0 && caret == value.length())) return caret;
        return value.offsetByCodePoints(caret, direction);
    }

    void insert(String input) {
        int remaining = limits.maxChars() - (value.length() - (selectionEnd() - selectionStart()));
        if (remaining <= 0) return;
        StringBuilder accepted = new StringBuilder(Math.min(remaining, input.length()));
        for (int offset = 0; offset < input.length();) {
            int codePoint = input.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (codePoint == '\r' && multiline()) {
                if (offset < input.length() && input.charAt(offset) == '\n') offset++;
                codePoint = '\n';
            }
            if (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE) continue;
            if (Character.isISOControl(codePoint) && !(multiline() && (codePoint == '\n' || codePoint == '\t'))) continue;
            if (accepted.length() + Character.charCount(codePoint) > remaining) break;
            accepted.appendCodePoint(codePoint);
        }
        if (!accepted.isEmpty()) replaceSelection(accepted.toString());
    }

    private void replaceSelection(String replacement) {
        int start = selectionStart();
        value = value.substring(0, start) + replacement + value.substring(selectionEnd());
        moveTo(start + replacement.length(), false);
    }

    void drawSingleLine(CanvasModel.Builder model, CanvasRect box, CanvasDrawTarget target, BQTheme theme,
                        boolean focused) {
        Line line = visibleLine(target, box);
        int x = box.x() + 1;
        if (focused && selectionStart() != selectionEnd()) {
            int start = line.xAt(target, selectionStart());
            int end = line.xAt(target, selectionEnd());
            if (end > start) model.addRectangle(new CanvasRect(x + start, box.y(), end - start, box.height()),
                theme.selectionColor());
        }
        if (!line.text().isEmpty()) model.addText(x, box.y(), line.text(), theme.titleText());
        if (focused && box.width() > 2) {
            int column = line.xAt(target, caret);
            model.addRectangle(new CanvasRect(x + column, box.y(), 1, box.height()), theme.titleText());
        }
    }

    Line visibleLine(CanvasDrawTarget target, CanvasRect box) {
        int width = Math.max(0, box.width() - 2);
        int start = caret;
        while (start > 0) {
            int previous = value.offsetByCodePoints(start, -1);
            if (caret - previous > CanvasTextCommand.MAX_TEXT_LENGTH
                || target.textWidth(value.substring(previous, caret)) > width) break;
            start = previous;
        }
        int end = caret;
        while (end < value.length()) {
            int next = value.offsetByCodePoints(end, 1);
            if (next - start > CanvasTextCommand.MAX_TEXT_LENGTH
                || target.textWidth(value.substring(start, next)) > width) break;
            end = next;
        }
        return new Line(start, value.substring(start, end));
    }

    static List<Line> wrap(String value, CanvasDrawTarget target, int width) {
        List<Line> lines = new ArrayList<>();
        int start = 0;
        int end = 0;
        while (end < value.length()) {
            int codePoint = value.codePointAt(end);
            int next = end + Character.charCount(codePoint);
            if (codePoint == '\n' || codePoint == '\r') {
                lines.add(new Line(start, value.substring(start, end)));
                if (codePoint == '\r' && next < value.length() && value.charAt(next) == '\n') next++;
                start = next;
            } else if (end > start && (next - start > CanvasTextCommand.MAX_TEXT_LENGTH
                || target.textWidth(value.substring(start, next)) > width)) {
                lines.add(new Line(start, value.substring(start, end)));
                start = end;
            }
            end = next;
        }
        lines.add(new Line(start, value.substring(start)));
        return lines;
    }

    record Line(int start, String text) {
        int end() { return start + text.length(); }

        int xAt(CanvasDrawTarget target, int offset) {
            int column = Math.max(0, Math.min(text.length(), offset - start));
            return target.textWidth(text.substring(0, column));
        }

        int offsetAt(CanvasDrawTarget target, int x) {
            int width = 0;
            for (int index = 0; index < text.length();) {
                int next = text.offsetByCodePoints(index, 1);
                int nextWidth = target.textWidth(text.substring(0, next));
                if ((long) x * 2 < (long) width + nextWidth) return start + index;
                index = next;
                width = nextWidth;
            }
            return end();
        }
    }
}
