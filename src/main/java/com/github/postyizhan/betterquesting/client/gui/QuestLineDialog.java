package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import java.util.ArrayList;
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
    private final QuestEditHistory<DraftState> history = new QuestEditHistory<>();
    private BqControls controls;
    private ButtonState buttonState;
    private QuestLineIconPicker picker;
    private int focus;
    private boolean historyNotice;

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
        updateButtons(true);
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

    void draw(CanvasRenderAdapter renderer, int x, int y, boolean editing) {
        if (bounds.width() == 0 || bounds.height() == 0) return;
        if (picker != null) {
            picker.draw(renderer, x, y);
            return;
        }
        var model = CanvasModel.builder().addRectangle(bounds, theme.titleBackground());
        int inset = inset();
        int left = bounds.x() + inset;
        int top = headerY();
        int width = bounds.width() - 2 * inset;
        var lines = QuestEditText.wrap(translate.apply(message), target, width - historyWidth());
        for (int i = 0; i < Math.min(fields.isEmpty() && icon == null ? 2 : 1, lines.size()); i++) {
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
            field.text().drawSingleLine(model, box, target, theme, focus == i);
        }
        if (icon != null) {
            CanvasRect preview = iconPreview();
            if (icon.value().isEmpty()) {
                model.addText(preview.x(), preview.y(), translate.apply(QuestLineManagement.LANG + "no_icon"), theme.titleText());
            }
        }
        if (hasHistory()) {
            if (editing && history.takeLimitNotice()) historyNotice = true;
            String key = editing && historyNotice ? QuestEditHistory.LANG + "limit" : notice.get();
            if (key == null) key = QuestEditHistory.LANG + "save_clears";
            int yNotice = icon == null ? top + ROW : formY(fields.size() + 2);
            if (yNotice + QuestListCanvasModel.LINE_HEIGHT <= actionTop()) {
                model.addText(left, yNotice, QuestListCanvasModel.line(translate.apply(key)), theme.titleText());
            }
        }
        renderer.draw(model.build(), bounds);
        if (icon != null && !icon.value().isEmpty()) {
            QuestLineIcons.drawPreview(target, theme, iconPreview(), icon.texture(icon.value()));
        }
        updateButtons(editing);
        controls.move(x, y);
        for (BqButton button : controls.inPaintOrder()) {
            renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), button.bounds());
        }
    }

    void press(int x, int y) {
        if (picker != null) {
            picker.press(x, y);
            return;
        }
        updateButtons(true);
        if (controls.press(x, y)) {
            blurFields();
            return;
        }
        for (int i = 0; i < fields.size(); i++) {
            CanvasRect box = fieldBounds(i);
            if (box.contains(x, y)) {
                if (focus != i) finishField();
                focus = i;
                var text = fields.get(i).text();
                text.resetInput();
                text.moveTo(text.visibleLine(target, box).offsetAt(target, x - box.x() - 1), false);
                return;
            }
        }
        if (controls.inPaintOrder().stream().noneMatch(button -> button.bounds().contains(x, y))) blurFields();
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
                case "undo" -> restoreHistory(true);
                case "redo" -> restoreHistory(false);
                case "confirm" -> {
                    if (enabled.getAsBoolean()) confirm.run();
                }
                default -> throw new IllegalStateException(action);
            }
        });
    }

    private void openIconPicker() {
        picker = new QuestLineIconPicker(bounds, theme, target, translate, icon, selected -> {
            if (!icon.value().equals(selected)) {
                history.record(snapshot());
                historyNotice = false;
                icon.value = selected;
            }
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
        switch (input.key()) {
            case ESCAPE -> cancel.run();
            case ENTER -> {
                if (enabled.getAsBoolean()) {
                    finishField();
                    confirm.run();
                }
            }
            case TAB -> {
                finishField();
                if (!fields.isEmpty()) focus = focus < 0 ? (input.shift() ? fields.size() - 1 : 0)
                    : Math.floorMod(focus + (input.shift() ? -1 : 1), fields.size());
            }
            case UNDO -> restoreHistory(true);
            case REDO -> restoreHistory(false);
            default -> {
                if (focus >= 0 && !fields.isEmpty()) edit(fields.get(focus).text(), input, clipboard);
            }
        }
    }

    private void edit(QuestEditText field, QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        history.beginField(field, this::snapshot);
        switch (input.key()) {
            case SELECT_ALL -> {
                field.resetInput();
                field.selectAll();
            }
            case COPY -> {
                field.resetInput();
                clipboard.ifPresent(value -> value.write(field.selectedText()));
            }
            default -> field.keyTyped(input, clipboard);
        }
    }

    void blurFields() {
        finishField();
        focus = -1;
    }

    private void finishField() {
        if (history.finishField()) historyNotice = false;
        if (focus >= 0 && !fields.isEmpty()) fields.get(focus).text().resetInput();
    }

    private DraftState snapshot() {
        return new DraftState(fields.stream().map(Field::value).toList(), icon == null ? "" : icon.value());
    }

    private void restoreHistory(boolean undo) {
        if (!(undo ? history.canUndo() : history.canRedo())) return;
        historyNotice = false;
        finishField();
        DraftState current = snapshot();
        DraftState previous = undo ? history.undo(current) : history.redo(current);
        for (int i = 0; i < fields.size(); i++) fields.get(i).text().restore(previous.fields().get(i));
        if (icon != null) icon.value = previous.icon();
        controls.resetPointer();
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
        int actionTop = actionTop();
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

    private int headerY() {
        return bounds.y() + (icon == null ? inset() : formPadding());
    }

    private int actionTop() {
        return bounds.y() + Math.max(0, bounds.height() - ACTION_HEIGHT);
    }

    private boolean hasHistory() {
        return !fields.isEmpty() || icon != null;
    }

    private int historyWidth() {
        return hasHistory() ? Math.min(80, (bounds.width() - 2 * inset()) / 2) : 0;
    }

    private CanvasRect iconPreview() {
        int pad = inset();
        int width = bounds.width() - 2 * pad;
        int gap = Math.min(2, width - width / 2);
        int size = Math.min(Math.min(ROW, formRow()), width - width / 2 - gap);
        return new CanvasRect(bounds.x() + pad + width / 2 + gap, formY(fields.size() + 1), size, size);
    }

    private void updateButtons(boolean editing) {
        ButtonState next = new ButtonState(enabled.getAsBoolean(), editing && history.canUndo(),
            editing && history.canRedo());
        if (!next.equals(buttonState)) {
            buttonState = next;
            controls = buttons(next);
        }
    }

    private BqControls buttons(ButtonState state) {
        int half = bounds.width() / 2;
        int height = Math.min(ACTION_HEIGHT, bounds.height());
        int y = bounds.y() + bounds.height() - height;
        var save = new BqButton("confirm", new CanvasRect(bounds.x(), y, half, height), confirmKey, state.confirm());
        var back = new BqButton("cancel", new CanvasRect(bounds.x() + half, y, bounds.width() - half, height),
            "betterquesting.gui.quest_edit.cancel", true);
        if (!hasHistory()) return new BqControls(List.of(save, back));
        var buttons = new ArrayList<>(List.of(save, back));
        int pad = inset();
        if (icon != null) {
            CanvasRect choose = new CanvasRect(bounds.x() + pad, formY(fields.size() + 1),
                (bounds.width() - 2 * pad) / 2, Math.min(ROW, formRow()));
            buttons.add(new BqButton("icon", choose, QuestLineManagement.LANG + "choose_icon", true));
        }
        int width = historyWidth();
        int left = bounds.x() + bounds.width() - pad - width;
        int top = headerY();
        int row = Math.min(ROW, Math.max(0, y - top));
        buttons.add(new BqButton("undo", new CanvasRect(left, top, width / 2, row),
            QuestEditHistory.LANG + "undo", state.undo()));
        buttons.add(new BqButton("redo", new CanvasRect(left + width / 2, top, width - width / 2, row),
            QuestEditHistory.LANG + "redo", state.redo()));
        return new BqControls(buttons);
    }

    private record ButtonState(boolean confirm, boolean undo, boolean redo) {}

    private record DraftState(List<String> fields, String icon) {}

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
