package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.QuestEditInput.Clipboard;
import com.github.postyizhan.betterquesting.client.gui.QuestEditText.Line;
import com.github.postyizhan.betterquesting.network.loot.LootSyncCodec.Group;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditEntry;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditEntry.Field;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditEntry.Kind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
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
    private final Supplier<List<Group>> lootCatalog;
    private final QuestEditText title;
    private final QuestEditText description;
    private final EntryTables originalEntries;
    private final QuestEditHistory<DraftState> history = new QuestEditHistory<>();
    private final QuestEditHistory<DraftState> entryHistory = new QuestEditHistory<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private List<Group> lootGroups = List.of();
    private EntryTables entries;
    private EntryForm entry;
    private Boolean addingReward;
    private EntryView entryView = EntryView.FIELDS;
    private boolean typeUnavailable;
    private boolean clipboardUnavailable;
    private boolean historyNotice;
    private boolean pendingLimitNotice;
    private boolean limitNotified;
    private boolean valid;
    private int focused;
    private int scroll;
    private int questFocus;
    private int questScroll;

    QuestEditor(Snapshot base, QuestDetail detail, BQTheme theme, CanvasRect viewport, CanvasDrawTarget target,
                UnaryOperator<String> translate, Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist,
                Supplier<List<Group>> lootCatalog) {
        this.base = base;
        this.detail = detail;
        this.theme = theme;
        this.viewport = viewport;
        this.target = target;
        this.translate = translate;
        this.itemIds = itemIds;
        this.commandAllowlist = commandAllowlist;
        this.lootCatalog = lootCatalog;
        title = new QuestEditText(EditFieldLimits.QUEST_TITLE, base.title());
        description = new QuestEditText(EditFieldLimits.QUEST_DESCRIPTION, base.description());
        originalEntries = new EntryTables(originals(detail.objectiveEntries()), originals(detail.rewardEntries()));
        entries = originalEntries;
        rebuild();
    }

    private static List<EntrySlot> originals(List<QuestEditEntry> entries) {
        return entries.stream().map(value -> new EntrySlot(value, value)).toList();
    }

    long revision() { return base.revision(); }

    QuestEditPayload payload(UUID id) {
        return QuestEditPayload.editEntries(id, changed(title, base.title()), changed(description, base.description()),
            replacementTable(false), replacementTable(true));
    }

    private List<QuestEditEntry> replacementTable(boolean reward) {
        var table = entries.table(reward);
        return table.equals(originalEntries.table(reward)) ? null : table.stream().map(EntrySlot::value).toList();
    }

    boolean hasEntryChanges() { return !entries.equals(originalEntries); }

    private boolean requiresEntryDiscard() {
        return entries.table(false).stream().anyMatch(slot -> !slot.canSubmit(slot.value()))
            || entries.table(true).stream().anyMatch(slot -> !slot.canSubmit(slot.value()));
    }

    private boolean missingLootGroup() {
        return entries.table(true).stream().filter(EntrySlot::changed)
            .flatMap(slot -> slot.value().fields().stream()).anyMatch(field ->
                field.kind() == Kind.LOOT_GROUP && findLootGroup(field.value()) == null);
    }

    boolean editingEntry() { return entry != null || addingReward != null; }

    boolean changed() {
        return editingEntry() || hasEntryChanges()
            || changed(title, base.title()) != null || changed(description, base.description()) != null;
    }

    boolean canSave() {
        refreshLootGroups();
        return editingEntry() ? entry != null && entryView == EntryView.FIELDS && valid
            : valid && !requiresEntryDiscard() && !missingLootGroup();
    }

    private void refreshLootGroups() {
        List<Group> current = lootCatalog.get();
        boolean changed = !current.equals(lootGroups);
        lootGroups = current;
        if (changed && entry != null) rebuild();
    }

    String noticeKey(String serverNotice) {
        if (clipboardUnavailable) return LANG + "clipboard_unavailable";
        if (pendingLimitNotice) {
            pendingLimitNotice = false;
            limitNotified = true;
            historyNotice = true;
        }
        if (historyNotice) return QuestEditHistory.LANG + "limit";
        if (typeUnavailable) return LANG + "entry_type_unavailable";
        if (editingEntry()) return LANG + "entry_local";
        if (requiresEntryDiscard()) return LANG + "entry_unsaved";
        if (missingLootGroup()) return LANG + "entry_group_unavailable";
        return serverNotice == null ? QuestEditHistory.LANG + "save_clears" : LANG + serverNotice;
    }

    void rollbackEntries() {
        entries = originalEntries;
        history.clear();
        historyNotice = false;
        pendingLimitNotice = false;
        limitNotified = false;
        rebuild();
    }

    void applyEntry() {
        finishField();
        DraftState before = questState(null);
        QuestEditEntry next = entry.snapshot();
        QuestEditEntry original = entry.slot.original();
        if (entry.slot.canSubmit(next)) {
            if (original != null && next.fields().equals(original.fields())) next = original;
            else if (entry.slot.added() || !next.equals(entry.slot.value())) next = next.configure(entry.reward);
        }
        var table = new ArrayList<>(entries.table(entry.reward));
        var slot = new EntrySlot(original, next);
        if (entry.index < 0) table.add(slot);
        else table.set(entry.index, slot);
        replaceTable(table, before);
    }

    private void deleteEntry() {
        DraftState before = questState(null);
        var table = new ArrayList<>(entries.table(entry.reward));
        table.remove(entry.index);
        replaceTable(table, before);
    }

    private void replaceTable(List<EntrySlot> table, DraftState before) {
        entries = entries.withTable(entry.reward, List.copyOf(table));
        closeEntry();
        if (!entries.equals(before.entries())) record(before);
    }

    boolean cancelEntry(boolean escape) {
        if (!editingEntry()) return false;
        resetFocusedInput();
        if (entry != null && (entryView == EntryView.DELETE || escape && entryView != EntryView.FIELDS)) {
            showEntryView(EntryView.FIELDS);
        } else closeEntry();
        return true;
    }

    private void rememberQuestView() {
        questScroll = scroll;
        questFocus = focused;
    }

    private void openEntry(boolean reward, int index, EntrySlot slot) {
        rememberQuestView();
        entry = new EntryForm(reward, index, slot);
        showEntryView(EntryView.FIELDS);
    }

    private void openTypePicker(boolean reward) {
        rememberQuestView();
        addingReward = reward;
        showEntryView(EntryView.TYPES);
    }

    private void chooseNewType(ResourceKey type) {
        boolean reward = addingReward;
        var definition = QuestEditEntry.newEntry(type, reward, true);
        if (definition == null) {
            typeUnavailable = true;
            return;
        }
        entry = new EntryForm(reward, -1, new EntrySlot(null, definition));
        addingReward = null;
        showEntryView(EntryView.FIELDS);
    }

    private void closeEntry() {
        entryHistory.clear();
        historyNotice = false;
        entry = null;
        addingReward = null;
        entryView = EntryView.FIELDS;
        typeUnavailable = false;
        clipboardUnavailable = false;
        focused = questFocus;
        scroll = questScroll;
        rebuild();
    }

    private void showEntryView(EntryView view) {
        finishField();
        entryView = view;
        typeUnavailable = false;
        focused = 0;
        scroll = 0;
        rebuild();
    }

    private void chooseType(ResourceKey type) {
        DraftState before = snapshot();
        if (entry.choose(type)) record(before);
        showEntryView(EntryView.FIELDS);
    }

    private void chooseLootGroup(EntryValue field, Group group) {
        String id = Integer.toString(group.id());
        if (!id.equals(field.value())) {
            record(snapshot());
            field.literal = id;
        }
        showEntryView(EntryView.FIELDS);
    }

    private Group findLootGroup(String id) {
        for (Group group : lootGroups) {
            if (id.equals(Integer.toString(group.id()))) return group;
        }
        return null;
    }

    void finishField() {
        var active = activeHistory();
        if (active.finishField()) updateHistoryNotice(active);
        resetFocusedInput();
    }

    void blur() {
        finishField();
        focused = -1;
    }

    private QuestEditHistory<DraftState> activeHistory() {
        return editingEntry() ? entryHistory : history;
    }

    boolean canUndo() {
        return activeHistory().canUndo();
    }

    boolean canRedo() {
        return activeHistory().canRedo();
    }

    private void record(DraftState before) {
        var active = activeHistory();
        active.record(before);
        updateHistoryNotice(active);
    }

    private void updateHistoryNotice(QuestEditHistory<DraftState> active) {
        pendingLimitNotice |= active.takeLimitNotice() && !limitNotified;
        historyNotice = false;
    }

    void restoreHistory(boolean undo) {
        if (!(undo ? canUndo() : canRedo())) return;
        historyNotice = false;
        clipboardUnavailable = false;
        finishField();
        var active = activeHistory();
        DraftState current = snapshot();
        DraftState previous = undo ? active.undo(current) : active.redo(current);
        title.restore(previous.title());
        description.restore(previous.description());
        entries = previous.entries();
        if (entry != null) {
            entry.restore(previous.entry());
            entryView = EntryView.FIELDS;
        }
        rebuild();
        revealFocus();
    }

    private DraftState questState(EntryState entryState) {
        return new DraftState(title.value(), description.value(), entries, entryState);
    }

    private DraftState snapshot() {
        return questState(entry == null ? null : entry.state());
    }

    /** Returns true when Enter should submit the current form. */
    boolean keyTyped(QuestEditInput input, Optional<Clipboard> clipboard) {
        clipboardUnavailable = false;
        if (input.key() == QuestEditInput.Key.UNDO || input.key() == QuestEditInput.Key.REDO) {
            restoreHistory(input.key() == QuestEditInput.Key.UNDO);
            return false;
        }
        if (input.key() == QuestEditInput.Key.TAB) {
            if (controls.isEmpty()) return false;
            finishField();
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

        activeHistory().beginField(field, this::snapshot);
        String before = field.value();
        switch (input.key()) {
            case UP, DOWN -> {
                field.resetInput();
                moveCaretLine(field, input.key() == QuestEditInput.Key.UP ? -1 : 1, input.shift());
            }
            case ENTER -> {
                field.resetInput();
                if (!field.multiline()) return true;
                field.insert("\n");
            }
            default -> clipboardUnavailable = field.keyTyped(input, clipboard);
        }
        if (!before.equals(field.value())) rebuild();
        revealFocus();
        return false;
    }

    private void resetFocusedInput() {
        if (focused >= 0 && controls.get(focused).input() != null) controls.get(focused).input().resetInput();
    }

    boolean press(int x, int y) {
        if (!viewport.contains(x, y)) return false;
        clipboardUnavailable = false;
        resetFocusedInput();
        int index = (y - viewport.y() + scroll) / LINE_HEIGHT;
        int next = index < rows.size() ? rows.get(index).control() : -1;
        if (next != focused) finishField();
        focused = next;
        if (focused < 0) return true;
        Row row = rows.get(index);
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
        if (addingReward != null) buildTypeChoices(addingReward, this::chooseNewType);
        else if (entry != null) buildEntry();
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
        boolean canAddObjectives = addEntries(false, detail.objectives());
        boolean canAddRewards = addEntries(true, detail.rewards().stream().map(QuestDetail.Reward::name).toList());
        if (!entries.equals(originalEntries)) addAction(text("discard_entries"), () -> {
            record(snapshot());
            entries = originalEntries;
            rebuild();
        });
        if (canAddObjectives) addAction(text("add_objective"), () -> openTypePicker(false));
        if (canAddRewards) addAction(text("add_reward"), () -> openTypePicker(true));
    }

    private boolean addEntries(boolean reward, List<String> names) {
        addText(translate.apply("betterquesting.gui.quest_detail." + (reward ? "rewards" : "objectives")));
        if (originalEntries.table(reward).isEmpty() && !names.isEmpty()) {
            names.forEach(name -> addText(translate.apply(name)));
            return false;
        }
        var table = entries.table(reward);
        if (table.isEmpty()) addText(text("none"));
        for (int index = 0; index < table.size(); index++) {
            int position = index;
            EntrySlot slot = table.get(index);
            String name = translate.apply(slot.value().name());
            if (slot.changed()) name += " *";
            addAction(name, () -> openEntry(reward, position, slot));
        }
        return table.size() < EditFieldLimits.MAX_ENTRIES_PER_TABLE;
    }

    private void buildEntry() {
        if (entryView == EntryView.DELETE) {
            addText(text("confirm_delete_entry"));
            addText(translate.apply(entry.slot.value().name()));
            addAction(text("cancel"), () -> showEntryView(EntryView.FIELDS));
            addAction(text("delete_entry"), this::deleteEntry);
            return;
        }
        if (entryView == EntryView.LOOT_GROUPS) {
            for (EntryValue field : entry.values) {
                if (field.kind != Kind.LOOT_GROUP) continue;
                addText(text("loot_group"));
                if (lootGroups.isEmpty()) addText(text("no_loot_groups"));
                lootGroups.forEach(group -> addAction(lootLabel(group), () -> chooseLootGroup(field, group)));
            }
            return;
        }
        boolean typesOpen = entryView == EntryView.TYPES;
        addText(text("type"));
        addAction(translate.apply(entry.definition.name()) + (typesOpen ? " [-]" : " [+]"),
            () -> showEntryView(typesOpen ? EntryView.FIELDS : EntryView.TYPES));
        if (typesOpen) {
            buildTypeChoices(entry.reward, this::chooseType);
            return;
        }
        for (EntryValue value : entry.values) {
            var kind = value.kind;
            if (value.input != null) {
                addInput(kind.label(), value.input, kind.error(value.value(), itemIds, commandAllowlist));
            } else if (kind == Kind.LOOT_GROUP) {
                addLootGroup(value);
            } else {
                addText(text(kind.label()));
                if (kind.isToggle()) {
                    String label = text(kind.toggleLabel(value.toggle));
                    if (entry.slot.added() && kind == Kind.REQUIREMENT) addText(label);
                    else addAction(label, () -> {
                        record(snapshot());
                        value.toggle = !value.toggle;
                        rebuild();
                    });
                } else {
                    addText(value.literal.isEmpty() ? text("none") : value.literal);
                }
            }
        }
        if (entry.index >= 0) addAction(text("delete_entry"), () -> showEntryView(EntryView.DELETE));
    }

    private void buildTypeChoices(boolean reward, Consumer<ResourceKey> choose) {
        for (ResourceKey type : QuestEditEntry.types(reward)) {
            String key = type.getDomain() + (reward ? ".reward." : ".task.") + type.getPath();
            String label = translate.apply(key);
            addAction(label.equals(key) ? type.toString() : label, () -> choose.accept(type));
        }
        if (controls.isEmpty()) addText(text("no_entry_types"));
    }

    private void addLootGroup(EntryValue value) {
        addText(text(value.kind.label()));
        Group current = findLootGroup(value.value());
        addAction(current == null ? text("choose_loot_group") : lootLabel(current),
            () -> showEntryView(EntryView.LOOT_GROUPS));
        if (current == null) {
            addText(text("error_loot_group"), ERROR_COLOR, -1, false);
            valid = false;
        }
    }

    private String lootLabel(Group group) {
        return text("loot_group_option").formatted(group.id(), QuestListCanvasModel.line(group.name()));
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
    private enum EntryView { FIELDS, TYPES, LOOT_GROUPS, DELETE }

    private record EntrySlot(QuestEditEntry original, QuestEditEntry value) {
        boolean added() { return original == null; }
        boolean changed() { return !value.equals(original); }

        boolean canSubmit(QuestEditEntry next) {
            if (added()) return true;
            if (!original.type().equals(next.type())) return false;
            // Optional retrieval is a distinct task type. The requirement preview does not change the definition.
            return next.fields().stream().filter(field -> field.kind() == Kind.REQUIREMENT).allMatch(original.fields()::contains);
        }
    }

    private record EntryTables(List<EntrySlot> objectives, List<EntrySlot> rewards) {
        List<EntrySlot> table(boolean reward) { return reward ? rewards : objectives; }

        EntryTables withTable(boolean reward, List<EntrySlot> table) {
            return reward ? new EntryTables(objectives, table) : new EntryTables(table, rewards);
        }
    }

    private record DraftState(String title, String description, EntryTables entries, EntryState entry) {}
    private record EntryState(QuestEditEntry value, Map<ResourceKey, QuestEditEntry> variants) {}

    private static final class EntryValue {
        private final QuestEditEntry.Kind kind;
        private final QuestEditText input;
        private String literal;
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
        private final boolean reward;
        private final int index;
        private final EntrySlot slot;
        private final Map<ResourceKey, QuestEditEntry> variants = new HashMap<>();
        private QuestEditEntry definition;
        private List<EntryValue> values;

        EntryForm(boolean reward, int index, EntrySlot slot) {
            this.reward = reward;
            this.index = index;
            this.slot = slot;
            if (!slot.added()) variants.put(slot.original().type(), slot.original());
            set(slot.value());
        }

        boolean choose(ResourceKey type) {
            if (type.equals(definition.type())) return false;
            var next = variants.computeIfAbsent(type, key -> QuestEditEntry.newEntry(key, reward, slot.added()));
            if (next != null) {
                variants.put(definition.type(), snapshot());
                set(next);
                return true;
            }
            return false;
        }

        private void set(QuestEditEntry next) {
            definition = next;
            values = next.fields().stream().map(EntryValue::new).toList();
        }

        QuestEditEntry snapshot() {
            return definition.withFields(values.stream().map(value -> new Field(value.kind, value.value())).toList());
        }

        EntryState state() {
            return new EntryState(snapshot(), Map.copyOf(variants));
        }

        void restore(EntryState state) {
            variants.clear();
            variants.putAll(state.variants());
            set(state.value());
        }
    }
}
