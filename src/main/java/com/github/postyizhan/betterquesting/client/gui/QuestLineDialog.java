package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/** Small modal for line fields and confirmations. */
final class QuestLineDialog {
    private static final int ROW = 12;
    private static final int ACTION_HEIGHT = 14;
    private final CanvasRect bounds;
    private final BQTheme theme;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final String message;
    private final List<Field> fields;
    private final String confirmKey;
    private final BooleanSupplier enabled;
    private final Runnable confirm;
    private final Runnable cancel;
    private BqControls controls;
    private int focus;
    private char highSurrogate;

    QuestLineDialog(CanvasRect area, BQTheme theme, CanvasDrawTarget target, UnaryOperator<String> translate,
                    String message, List<Field> fields, String confirmKey, BooleanSupplier enabled,
                    Runnable confirm, Runnable cancel) {
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        this.message = message;
        this.fields = List.copyOf(fields);
        this.confirmKey = confirmKey;
        this.enabled = enabled;
        this.confirm = confirm;
        this.cancel = cancel;
        int width = Math.min(area.width(), 260);
        int height = Math.min(area.height(), 2 * theme.padding() + ACTION_HEIGHT + 2 * ROW * (1 + fields.size()));
        bounds = new CanvasRect(area.x() + (area.width() - width) / 2, area.y() + (area.height() - height) / 2,
            width, height);
        controls = buttons();
    }

    boolean changed() {
        return fields.stream().anyMatch(field -> !field.initial().equals(field.text().value()));
    }

    void draw(CanvasRenderAdapter renderer, int x, int y) {
        if (bounds.width() == 0 || bounds.height() == 0) return;
        var model = CanvasModel.builder().addRectangle(bounds, theme.titleBackground());
        int inset = inset();
        int left = bounds.x() + inset;
        int top = bounds.y() + inset;
        int width = bounds.width() - 2 * inset;
        var lines = QuestEditText.wrap(translate.apply(message), target, width);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            model.addText(left, top + i * ROW, lines.get(i).text(), theme.titleText());
        }
        for (int i = 0; i < fields.size(); i++) {
            Field field = fields.get(i);
            CanvasRect box = fieldBounds(i);
            model.addText(box.x(), box.y() - ROW, translate.apply(field.label()), theme.titleText());
            if (box.width() == 0 || box.height() == 0) continue;
            model.addRectangle(box, theme.contentBackground());
            drawField(model, box, field.text(), focus == i);
        }
        renderer.draw(model.build(), bounds);
        updateButtons();
        controls.move(x, y);
        for (BqButton button : controls.inPaintOrder()) {
            renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), button.bounds());
        }
    }

    private void drawField(CanvasModel.Builder model, CanvasRect box, QuestEditText field, boolean focused) {
        var line = visible(field, box);
        int x = box.x() + 1;
        if (focused && field.selectionStart() != field.selectionEnd()) {
            int start = line.xAt(target, field.selectionStart());
            int end = line.xAt(target, field.selectionEnd());
            if (end > start) model.addRectangle(new CanvasRect(x + start, box.y(), end - start, box.height()),
                theme.selectionColor());
        }
        if (!line.text().isEmpty()) model.addText(x, box.y(), line.text(), theme.titleText());
        if (focused && box.width() > 2) {
            int caret = x + line.xAt(target, field.caret());
            model.addRectangle(new CanvasRect(caret, box.y(), 1, box.height()), theme.titleText());
        }
    }

    private QuestEditText.Line visible(QuestEditText field, CanvasRect box) {
        int caret = field.caret();
        String text = field.value();
        int width = Math.max(0, box.width() - 2);
        int start = 0;
        while (start < caret && target.textWidth(text.substring(start, caret)) > width) {
            start = text.offsetByCodePoints(start, 1);
        }
        int end = caret;
        while (end < text.length()) {
            int next = text.offsetByCodePoints(end, 1);
            if (target.textWidth(text.substring(start, next)) > width) break;
            end = next;
        }
        return new QuestEditText.Line(start, text.substring(start, end));
    }

    void press(int x, int y) {
        updateButtons();
        if (controls.press(x, y)) return;
        for (int i = 0; i < fields.size(); i++) {
            CanvasRect box = fieldBounds(i);
            if (box.contains(x, y)) {
                focus = i;
                highSurrogate = 0;
                var text = fields.get(i).text();
                text.moveTo(visible(text, box).offsetAt(target, x - box.x() - 1), false);
                return;
            }
        }
    }

    void release(int x, int y) {
        controls.release(x, y).ifPresent(action -> {
            if (action.equals("cancel")) cancel.run();
            else if (enabled.getAsBoolean()) confirm.run();
        });
    }

    void resetPointer() {
        controls.resetPointer();
    }

    void keyTyped(QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        if (input.key() != QuestEditInput.Key.TYPE) highSurrogate = 0;
        switch (input.key()) {
            case ESCAPE -> cancel.run();
            case ENTER -> {
                if (enabled.getAsBoolean()) confirm.run();
            }
            case TAB -> {
                if (!fields.isEmpty()) focus = Math.floorMod(focus + (input.shift() ? -1 : 1), fields.size());
            }
            default -> {
                if (!fields.isEmpty()) edit(fields.get(focus).text(), input, clipboard);
            }
        }
    }

    private void edit(QuestEditText field, QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        switch (input.key()) {
            case TYPE -> {
                char c = input.character();
                if (Character.isHighSurrogate(c)) {
                    highSurrogate = c;
                    return;
                }
                if (highSurrogate != 0 && Character.isLowSurrogate(c)) field.insert(new String(new char[] {highSurrogate, c}));
                else field.insert(String.valueOf(c));
                highSurrogate = 0;
            }
            case LEFT -> field.move(-1, input.shift());
            case RIGHT -> field.move(1, input.shift());
            case HOME -> field.moveTo(0, input.shift());
            case END -> field.moveTo(field.value().length(), input.shift());
            case BACKSPACE -> field.erase(-1);
            case DELETE -> field.erase(1);
            case SELECT_ALL -> field.selectAll();
            case COPY -> clipboard.ifPresent(value -> value.write(field.selectedText()));
            case PASTE -> clipboard.flatMap(QuestEditInput.Clipboard::read).ifPresent(field::insert);
            default -> { }
        }
    }

    private int inset() {
        return Math.min(theme.padding(), bounds.width() / 4);
    }

    private CanvasRect fieldBounds(int index) {
        int pad = inset();
        int actionTop = bounds.y() + bounds.height() - Math.min(ACTION_HEIGHT, bounds.height());
        int y = Math.min(actionTop, bounds.y() + pad + (3 + 2 * index) * ROW);
        return new CanvasRect(bounds.x() + pad, y, bounds.width() - 2 * pad, Math.min(ROW, actionTop - y));
    }

    private void updateButtons() {
        if (controls.inPaintOrder().get(0).enabled() != enabled.getAsBoolean()) controls = buttons();
    }

    private BqControls buttons() {
        int half = bounds.width() / 2;
        int height = Math.min(ACTION_HEIGHT, bounds.height());
        int y = bounds.y() + bounds.height() - height;
        return new BqControls(List.of(
            new BqButton("confirm", new CanvasRect(bounds.x(), y, half, height), confirmKey, enabled.getAsBoolean()),
            new BqButton("cancel", new CanvasRect(bounds.x() + half, y, bounds.width() - half, height),
                "betterquesting.gui.quest_edit.cancel", true)));
    }

    record Field(String label, String initial, QuestEditText text) {
        Field(String label, Limits limits, String initial) {
            this(label, initial, new QuestEditText(limits, initial));
        }

        String value() {
            return text.value();
        }
    }
}
