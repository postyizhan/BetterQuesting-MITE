package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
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
    private final IconField icon;
    private final Supplier<String> notice;
    private BqControls controls;
    private QuestLineIconPicker picker;
    private int focus;
    private char highSurrogate;

    QuestLineDialog(CanvasRect area, BQTheme theme, CanvasDrawTarget target, UnaryOperator<String> translate,
                    String message, List<Field> fields, String confirmKey, BooleanSupplier enabled,
                    Runnable confirm, Runnable cancel) {
        this(area, theme, target, translate, message, fields, confirmKey, enabled, confirm, cancel, null, () -> null);
    }

    QuestLineDialog(CanvasRect area, BQTheme theme, CanvasDrawTarget target, UnaryOperator<String> translate,
                    String message, List<Field> fields, String confirmKey, BooleanSupplier enabled,
                    Runnable confirm, Runnable cancel, IconField icon, Supplier<String> notice) {
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        this.message = message;
        this.fields = List.copyOf(fields);
        this.confirmKey = confirmKey;
        this.enabled = enabled;
        this.confirm = confirm;
        this.cancel = cancel;
        this.icon = icon;
        this.notice = notice;
        int width = Math.min(area.width(), 260);
        int bodyHeight = icon == null ? 2 * ROW * (1 + fields.size()) : (ROW + 2) * (fields.size() + 3);
        int height = Math.min(area.height(), 2 * theme.padding() + ACTION_HEIGHT + bodyHeight);
        bounds = new CanvasRect(area.x() + (area.width() - width) / 2, area.y() + (area.height() - height) / 2,
            width, height);
        controls = buttons();
    }

    boolean changed() {
        return (icon != null && icon.changed()) || fields.stream().anyMatch(field -> !field.initial().equals(field.value()));
    }

    boolean pickingIcon() {
        return picker != null;
    }

    boolean hasIconField() {
        return icon != null;
    }

    void draw(CanvasRenderAdapter renderer, int x, int y) {
        if (bounds.width() == 0 || bounds.height() == 0) return;
        if (picker != null) {
            picker.draw(renderer, x, y);
            return;
        }
        var model = CanvasModel.builder().addRectangle(bounds, theme.titleBackground());
        int inset = inset();
        int left = bounds.x() + inset;
        int top = bounds.y() + (icon == null ? inset : formPadding());
        int width = bounds.width() - 2 * inset;
        var lines = QuestEditText.wrap(translate.apply(message), target, width);
        for (int i = 0; i < Math.min(icon == null ? 2 : 1, lines.size()); i++) {
            model.addText(left, top + i * ROW, lines.get(i).text(), theme.titleText());
        }
        for (int i = 0; i < fields.size(); i++) {
            Field field = fields.get(i);
            CanvasRect box = fieldBounds(i);
            int labelX = icon == null ? box.x() : left;
            int labelY = icon == null ? box.y() - ROW : box.y();
            model.addText(labelX, labelY, translate.apply(field.label()), theme.titleText());
            if (box.width() == 0 || box.height() == 0) continue;
            model.addRectangle(box, theme.contentBackground());
            drawField(model, box, field.text(), focus == i);
        }
        if (icon != null) {
            CanvasRect preview = iconPreview();
            if (icon.value().isEmpty()) {
                model.addText(preview.x(), preview.y(), translate.apply(QuestLineManagement.LANG + "no_icon"), theme.titleText());
            }
            String key = notice.get();
            if (key != null && formRow() > 0) {
                // Keep local validation and save results visible within the modal.
                model.addText(left, formY(fields.size() + 2), QuestListCanvasModel.line(translate.apply(key)), theme.titleText());
            }
        }
        renderer.draw(model.build(), bounds);
        if (icon != null && !icon.value().isEmpty()) {
            QuestLineIcons.drawPreview(target, theme, iconPreview(), icon.texture(icon.value()));
        }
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
        int start = caret;
        while (start > 0) {
            int previous = text.offsetByCodePoints(start, -1);
            if (caret - previous > CanvasTextCommand.MAX_TEXT_LENGTH
                || target.textWidth(text.substring(previous, caret)) > width) break;
            start = previous;
        }
        int end = caret;
        while (end < text.length()) {
            int next = text.offsetByCodePoints(end, 1);
            if (next - start > CanvasTextCommand.MAX_TEXT_LENGTH
                || target.textWidth(text.substring(start, next)) > width) break;
            end = next;
        }
        return new QuestEditText.Line(start, text.substring(start, end));
    }

    void press(int x, int y) {
        if (picker != null) {
            picker.press(x, y);
            return;
        }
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
        if (picker != null) {
            picker.release(x, y);
            return;
        }
        controls.release(x, y).ifPresent(action -> {
            switch (action) {
                case "cancel" -> cancel.run();
                case "icon" -> openIconPicker();
                case "confirm" -> {
                    if (enabled.getAsBoolean()) confirm.run();
                }
                default -> throw new IllegalStateException(action);
            }
        });
    }

    private void openIconPicker() {
        highSurrogate = 0;
        picker = new QuestLineIconPicker(bounds, theme, target, translate, icon, selected -> {
            icon.value = selected;
            picker = null;
        }, () -> picker = null);
    }

    void scroll(int x, int y, int delta) {
        if (picker != null) picker.scroll(x, y, delta);
    }

    void resetPointer() {
        controls.resetPointer();
        if (picker != null) picker.resetPointer();
    }

    void keyTyped(QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        if (picker != null) {
            picker.keyTyped(input);
            return;
        }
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
        if (icon != null) {
            int width = bounds.width() - 2 * pad;
            int labelWidth = width / 2;
            return new CanvasRect(bounds.x() + pad + labelWidth, formY(index + 1), width - labelWidth,
                Math.min(ROW, formRow()));
        }
        int actionTop = bounds.y() + bounds.height() - Math.min(ACTION_HEIGHT, bounds.height());
        int y = Math.min(actionTop, bounds.y() + pad + (3 + 2 * index) * ROW);
        return new CanvasRect(bounds.x() + pad, y, bounds.width() - 2 * pad, Math.min(ROW, actionTop - y));
    }

    private int formPadding() {
        int spare = Math.max(0, bounds.height() - ACTION_HEIGHT - (fields.size() + 3) * (ROW + 2));
        return Math.min(theme.padding(), spare / 2);
    }

    private int formRow() {
        return Math.min(ROW + 2, Math.max(0, bounds.height() - ACTION_HEIGHT - 2 * formPadding()) / (fields.size() + 3));
    }

    private int formY(int row) {
        return bounds.y() + formPadding() + row * formRow();
    }

    private CanvasRect iconPreview() {
        int pad = inset();
        int width = bounds.width() - 2 * pad;
        int gap = Math.min(2, width - width / 2);
        int size = Math.min(Math.min(ROW, formRow()), width - width / 2 - gap);
        return new CanvasRect(bounds.x() + pad + width / 2 + gap, formY(fields.size() + 1), size, size);
    }

    private void updateButtons() {
        if (controls.inPaintOrder().get(0).enabled() != enabled.getAsBoolean()) controls = buttons();
    }

    private BqControls buttons() {
        int half = bounds.width() / 2;
        int height = Math.min(ACTION_HEIGHT, bounds.height());
        int y = bounds.y() + bounds.height() - height;
        var save = new BqButton("confirm", new CanvasRect(bounds.x(), y, half, height), confirmKey, enabled.getAsBoolean());
        var back = new BqButton("cancel", new CanvasRect(bounds.x() + half, y, bounds.width() - half, height),
            "betterquesting.gui.quest_edit.cancel", true);
        if (icon == null) return new BqControls(List.of(save, back));
        int pad = inset();
        CanvasRect choose = new CanvasRect(bounds.x() + pad, formY(fields.size() + 1),
            (bounds.width() - 2 * pad) / 2, Math.min(ROW, formRow()));
        return new BqControls(List.of(save, back, new BqButton("icon", choose, QuestLineManagement.LANG + "choose_icon", true)));
    }

    static final class IconField {
        private final List<ResourceKey> choices;
        private final String initial;
        private final Function<String, ResourceKey> resolve;
        private String value;

        IconField(List<ResourceKey> choices, String initial, Function<String, ResourceKey> resolve) {
            this.choices = choices;
            this.initial = initial;
            this.value = initial;
            this.resolve = resolve;
        }

        List<ResourceKey> choices() { return choices; }
        String value() { return value; }
        ResourceKey texture(String id) { return resolve.apply(id); }
        boolean changed() { return !initial.equals(value); }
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
