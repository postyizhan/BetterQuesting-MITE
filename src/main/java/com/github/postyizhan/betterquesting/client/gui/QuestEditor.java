package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.QuestEditInput.Clipboard;
import com.github.postyizhan.betterquesting.client.gui.QuestEditText.Line;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditEntry;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditEntry.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** The detached quest draft and its scrollable entry forms. */
final class QuestEditor {
    private static final String LANG = "betterquesting.gui.quest_edit.";
    private static final int LINE_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;
    private static final int ERROR_COLOR = 0xFFFF9090;
    private static final int INPUT_INSET = 2;

    private final Snapshot base;
    private final QuestDetail detail;
    private final BQTheme theme;
    private final CanvasRect viewport;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final Predicate<String> itemIds;
    private final Optional<Predicate<String>> commandAllowlist;
    private final QuestEditText title;
    private final QuestEditText description;
    private final Map<EntryRow, QuestEditEntry> entryDrafts = new HashMap<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private EntryForm entry;
    private boolean typesOpen;
    private boolean clipboardUnavailable;
    private boolean valid;
    private char pendingSurrogate;
    private int focused;
    private int scroll;
    private int questFocus;
    private int questScroll;

    QuestEditor(Snapshot base, QuestDetail detail, BQTheme theme, CanvasRect viewport, CanvasDrawTarget target,
                UnaryOperator<String> translate, Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist) {
        this.base = base;
        this.detail = detail;
        this.theme = theme;
        this.viewport = viewport;
        this.target = target;
        this.translate = translate;
        this.itemIds = itemIds;
        this.commandAllowlist = commandAllowlist;
        title = new QuestEditText(EditFieldLimits.QUEST_TITLE, base.title());
        description = new QuestEditText(EditFieldLimits.QUEST_DESCRIPTION, base.description());
        rebuild();
    }

    long revision() { return base.revision(); }

    QuestEditPayload payload(UUID id) {
        return QuestEditPayload.editText(id, changed(title, base.title()), changed(description, base.description()));
    }

    boolean editingEntry() { return entry != null; }

    boolean changed() {
        return editingEntry() || !entryDrafts.isEmpty()
            || changed(title, base.title()) != null || changed(description, base.description()) != null;
    }

    boolean canSave() {
        return editingEntry() ? !typesOpen && valid : valid && entryDrafts.isEmpty();
    }

    String notice(String serverNotice) {
        if (clipboardUnavailable) return "clipboard_unavailable";
        if (editingEntry()) return "entry_local";
        if (!entryDrafts.isEmpty()) return "entry_unsaved";
        return serverNotice;
    }

    void applyEntry() {
        QuestEditEntry next = entry.snapshot();
        if (next.equals(entry.row.original())) entryDrafts.remove(entry.row);
        else entryDrafts.put(entry.row, next);
        closeEntry();
    }

    boolean cancelEntry(boolean escape) {
        if (!editingEntry()) return false;
        pendingSurrogate = 0;
        if (escape && typesOpen) toggleTypes();
        else closeEntry();
        return true;
    }

    private void openEntry(EntryRow row) {
        questScroll = scroll;
        questFocus = focused;
        entry = new EntryForm(row, entryDrafts.getOrDefault(row, row.original()));
        focused = 0;
        scroll = 0;
        rebuild();
    }

    private void closeEntry() {
        entry = null;
        typesOpen = false;
        clipboardUnavailable = false;
        focused = questFocus;
        scroll = questScroll;
        rebuild();
    }

    private void toggleTypes() {
        typesOpen = !typesOpen;
        focused = 0;
        scroll = 0;
        rebuild();
    }

    private void chooseType(ResourceKey type) {
        entry.choose(type);
        toggleTypes();
    }

    /** Returns true when Enter should submit the current form. */
    boolean keyTyped(QuestEditInput input, Optional<Clipboard> clipboard) {
        clipboardUnavailable = false;
        if (input.key() != QuestEditInput.Key.TYPE) pendingSurrogate = 0;
        if (input.key() == QuestEditInput.Key.TAB) {
            int direction = input.shift() ? -1 : 1;
            focused = focused < 0 ? (input.shift() ? controls.size() - 1 : 0)
                : Math.floorMod(focused + direction, controls.size());
            revealFocus();
            return false;
        }
        if (focused < 0) return false;
        Control control = controls.get(focused);
        QuestEditText field = control.input();
        if (field == null) {
            if (input.key() == QuestEditInput.Key.ENTER) control.activate().run();
            return false;
        }

        String before = field.value();
        switch (input.key()) {
            case TYPE -> type(field, input.character());
            case BACKSPACE -> field.erase(-1);
            case DELETE -> field.erase(1);
            case LEFT -> field.move(-1, input.shift());
            case RIGHT -> field.move(1, input.shift());
            case HOME -> field.moveTo(0, input.shift());
            case END -> field.moveTo(field.value().length(), input.shift());
            case UP -> moveCaretLine(field, -1, input.shift());
            case DOWN -> moveCaretLine(field, 1, input.shift());
            case SELECT_ALL, COPY, PASTE -> clipboard(input.key(), field, clipboard);
            case ENTER -> {
                if (!field.multiline()) return true;
                field.insert("\n");
            }
            default -> { return false; }
        }
        if (!before.equals(field.value())) rebuild();
        revealFocus();
        return false;
    }

    private void type(QuestEditText field, char character) {
        if (Character.isHighSurrogate(character)) {
            pendingSurrogate = character;
            return;
        }
        if (pendingSurrogate != 0 && Character.isLowSurrogate(character)) {
            field.insert(new String(new char[] {pendingSurrogate, character}));
        } else {
            field.insert(String.valueOf(character));
        }
        pendingSurrogate = 0;
    }

    private void clipboard(QuestEditInput.Key key, QuestEditText field, Optional<Clipboard> clipboard) {
        clipboardUnavailable = clipboard.isEmpty();
        if (clipboardUnavailable) return;
        switch (key) {
            case SELECT_ALL -> field.selectAll();
            case COPY -> {
                String selected = field.selectedText();
                if (!selected.isEmpty()) clipboardUnavailable = !clipboard.get().write(selected);
            }
            case PASTE -> {
                var pasted = clipboard.get().read();
                clipboardUnavailable = pasted.isEmpty();
                pasted.ifPresent(field::insert);
            }
            default -> throw new IllegalArgumentException("Not a clipboard key: " + key);
        }
    }

    boolean press(int x, int y) {
        if (!viewport.contains(x, y)) return false;
        clipboardUnavailable = false;
        pendingSurrogate = 0;
        int index = (y - viewport.y() + scroll) / LINE_HEIGHT;
        if (index >= rows.size()) {
            focused = -1;
            return true;
        }
        Row row = rows.get(index);
        focused = row.control();
        if (focused < 0) return true;
        Control control = controls.get(focused);
        if (control.activate() != null) control.activate().run();
        else if (row.line() != null) control.input().moveTo(row.line().offsetAt(target, x - viewport.x() - INPUT_INSET), false);
        return true;
    }

    boolean scroll(int x, int y, int delta) {
        if (!viewport.contains(x, y)) return false;
        scroll = clampScroll((long) scroll + delta);
        return true;
    }

    void draw() {
        if (viewport.width() == 0 || viewport.height() == 0) return;
        int caretRow = caretRow();
        target.beginClip(viewport.x(), viewport.y(), viewport.width(), viewport.height());
        try {
            for (int index = scroll / LINE_HEIGHT; index < rows.size(); index++) {
                int top = index * LINE_HEIGHT - scroll;
                if (top >= viewport.height()) break;
                int y = viewport.y() + top;
                Row row = rows.get(index);
                if (row.line() != null) drawInput(row, y, index == caretRow);
                else {
                    if (row.button()) {
                        int color = focused == row.control() ? theme.controlHover() : theme.controlNormal();
                        target.fillRectangle(viewport.x(), y, viewport.width(), LINE_HEIGHT, color);
                    }
                    if (!row.text().isEmpty()) target.drawText(viewport.x(), y, row.text(), row.color());
                }
            }
        } finally {
            target.endClip();
        }
    }

    private void drawInput(Row row, int y, boolean showCaret) {
        int x = viewport.x() + INPUT_INSET;
        target.fillRectangle(viewport.x(), y, viewport.width(), LINE_HEIGHT, theme.titleBackground());
        Line line = row.line();
        QuestEditText field = controls.get(row.control()).input();
        if (row.control() == focused) {
            int from = line.xAt(target, field.selectionStart());
            int to = line.xAt(target, field.selectionEnd());
            if (line.end() >= field.selectionStart() && line.end() < field.selectionEnd()) to++;
            if (to > from) target.fillRectangle(x + from, y, to - from, LINE_HEIGHT, theme.controlHover());
        }
        if (!line.text().isEmpty()) target.drawText(x, y, line.text(), row.color());
        if (showCaret) {
            int column = Math.min(Math.max(0, viewport.width() - INPUT_INSET - 1), line.xAt(target, field.caret()));
            target.fillRectangle(x + column, y, 1, LINE_HEIGHT, theme.selectionColor());
        }
    }

    private int caretRow() {
        if (focused < 0) return -1;
        Control control = controls.get(focused);
        if (control.input() == null) return -1;
        for (int index = control.end() - 1; index >= control.start(); index--) {
            Line line = rows.get(index).line();
            if (line != null && line.start() <= control.input().caret()) return index;
        }
        return -1;
    }

    private void moveCaretLine(QuestEditText field, int direction, boolean shift) {
        int current = caretRow();
        int next = current + direction;
        Control control = controls.get(focused);
        if (next < control.start() || next >= control.end() || rows.get(next).line() == null) return;
        int x = rows.get(current).line().xAt(target, field.caret());
        field.moveTo(rows.get(next).line().offsetAt(target, x), shift);
    }

    private void revealFocus() {
        if (focused < 0) return;
        Control control = controls.get(focused);
        int first = control.start() * LINE_HEIGHT;
        int last = control.end() * LINE_HEIGHT;
        int caretRow = caretRow();
        if (last - first > viewport.height() && caretRow >= 0) {
            first = caretRow * LINE_HEIGHT;
            last = first + LINE_HEIGHT;
        }
        if (first < scroll) scroll = clampScroll(first);
        else if (last > scroll + viewport.height()) scroll = clampScroll(last - viewport.height());
    }

    private int clampScroll(long value) {
        return (int) Math.max(0, Math.min((long) rows.size() * LINE_HEIGHT - viewport.height(), value));
    }

    private void rebuild() {
        rows.clear();
        controls.clear();
        valid = true;
        if (editingEntry()) buildEntry();
        else buildQuest();
        focused = Math.min(focused, controls.size() - 1);
        scroll = clampScroll(scroll);
    }

    private void buildQuest() {
        addInput("title", title, textError(title, base.title(), EditFieldLimits.QUEST_TITLE, false));
        addInput("description", description, textError(description, base.description(), EditFieldLimits.QUEST_DESCRIPTION, true));
        addText(text("prerequisites"));
        if (detail.prerequisites().isEmpty()) addText(text("none"));
        else detail.prerequisites().forEach(id -> addText(id.toString()));
        addEntries(false, detail.objectiveEntries(), detail.objectives());
        addEntries(true, detail.rewardEntries(), detail.rewards().stream().map(QuestDetail.Reward::name).toList());
        if (!entryDrafts.isEmpty()) addAction(text("discard_entries"), () -> {
            entryDrafts.clear();
            rebuild();
        });
    }

    private void addEntries(boolean reward, List<QuestEditEntry> entries, List<String> names) {
        addText(translate.apply("betterquesting.gui.quest_detail." + (reward ? "rewards" : "objectives")));
        if (entries.isEmpty()) {
            if (names.isEmpty()) addText(text("none"));
            else names.forEach(name -> addText(translate.apply(name)));
        }
        for (int index = 0; index < entries.size(); index++) {
            EntryRow row = new EntryRow(reward, index, entries.get(index));
            String name = translate.apply(entryDrafts.getOrDefault(row, row.original()).name());
            if (entryDrafts.containsKey(row)) name += " *";
            addAction(name, () -> openEntry(row));
        }
    }

    private void buildEntry() {
        addText(text("type"));
        addAction(translate.apply(entry.definition.name()) + (typesOpen ? " [-]" : " [+]"), this::toggleTypes);
        if (typesOpen) {
            for (ResourceKey type : QuestEditEntry.types(entry.row.reward())) {
                String key = type.getDomain() + (entry.row.reward() ? ".reward." : ".task.") + type.getPath();
                String label = translate.apply(key);
                addAction(label.equals(key) ? type.toString() : label, () -> chooseType(type));
            }
            return;
        }
        for (EntryValue value : entry.values) {
            var kind = value.kind;
            if (value.input != null) {
                addInput(kind.label(), value.input, kind.error(value.value(), itemIds, commandAllowlist));
            } else {
                addText(text(kind.label()));
                if (kind.isToggle()) {
                    addAction(text(kind.toggleLabel(value.toggle)), () -> {
                        value.toggle = !value.toggle;
                        rebuild();
                    });
                } else {
                    addText(value.literal.isEmpty() ? text("none") : value.literal);
                }
            }
        }
    }

    private static String changed(QuestEditText input, String original) {
        return input.value().equals(original) ? null : input.value();
    }

    private static String textError(QuestEditText input, String original, Limits limits, boolean allowEmpty) {
        String value = changed(input, original);
        if (value == null || allowEmpty && value.isEmpty()) return null;
        return switch (EditFieldLimits.check(value, limits)) {
            case OK -> null;
            case NULL_VALUE, BLANK -> "error_blank";
            case TOO_LONG -> "error_length";
            case CONTROL_CHARACTER -> "error_character";
        };
    }

    private void addInput(String label, QuestEditText input, String error) {
        int start = rows.size();
        int control = controls.size();
        addText(text(label), theme.titleText(), control, false);
        for (Line line : QuestEditText.wrap(input.value(), target, viewport.width() - 2 * INPUT_INSET)) {
            rows.add(new Row(line.text(), line, control, theme.titleText(), false));
        }
        if (error != null) {
            addText(text(error), ERROR_COLOR, -1, false);
            valid = false;
        }
        controls.add(new Control(start, rows.size(), input, null));
    }

    private void addAction(String label, Runnable action) {
        int start = rows.size();
        addText(label, theme.titleText(), controls.size(), true);
        controls.add(new Control(start, rows.size(), null, action));
    }

    private void addText(String text) { addText(text, theme.titleText(), -1, false); }

    private void addText(String text, int color, int control, boolean button) {
        for (Line line : QuestEditText.wrap(text, target, viewport.width())) {
            rows.add(new Row(line.text(), null, control, color, button));
        }
    }

    private String text(String key) { return translate.apply(LANG + key); }

    private record Row(String text, Line line, int control, int color, boolean button) {}
    private record Control(int start, int end, QuestEditText input, Runnable activate) {}
    private record EntryRow(boolean reward, int index, QuestEditEntry original) {}

    private static final class EntryValue {
        private final QuestEditEntry.Kind kind;
        private final QuestEditText input;
        private final String literal;
        private boolean toggle;

        EntryValue(Field field) {
            kind = field.kind();
            literal = field.value();
            input = kind.limits() == null ? null : new QuestEditText(kind.limits(), literal);
            toggle = Boolean.parseBoolean(literal);
        }

        String value() {
            return input != null ? input.value() : kind.isToggle() ? Boolean.toString(toggle) : literal;
        }
    }

    private static final class EntryForm {
        private final EntryRow row;
        private final Map<ResourceKey, QuestEditEntry> variants = new HashMap<>();
        private QuestEditEntry definition;
        private List<EntryValue> values;

        EntryForm(EntryRow row, QuestEditEntry draft) {
            this.row = row;
            variants.put(row.original().type(), row.original());
            set(draft);
        }

        void choose(ResourceKey type) {
            if (type.equals(definition.type())) return;
            var next = variants.computeIfAbsent(type, key -> QuestEditEntry.newEntry(key, row.reward()));
            if (next != null) {
                variants.put(definition.type(), snapshot());
                set(next);
            }
        }

        private void set(QuestEditEntry next) {
            definition = next;
            values = next.fields().stream().map(EntryValue::new).toList();
        }

        QuestEditEntry snapshot() {
            return new QuestEditEntry(definition.type(), definition.name(),
                values.stream().map(value -> new Field(value.kind, value.value())).toList());
        }
    }
}
