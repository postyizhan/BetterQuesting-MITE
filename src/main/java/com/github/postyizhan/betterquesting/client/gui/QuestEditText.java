package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import java.util.ArrayList;
import java.util.List;

/** A text field with UTF-16 offsets that stay on code point boundaries. */
final class QuestEditText {
    private final Limits limits;
    private String value;
    private int caret;
    private int anchor;

    QuestEditText(Limits limits, String value) {
        this.limits = limits;
        this.value = value;
        moveTo(value.length(), false);
    }

    String value() { return value; }

    int caret() { return caret; }

    boolean multiline() { return limits.allowLineBreaks(); }

    int selectionStart() { return Math.min(caret, anchor); }

    int selectionEnd() { return Math.max(caret, anchor); }

    String selectedText() { return value.substring(selectionStart(), selectionEnd()); }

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
