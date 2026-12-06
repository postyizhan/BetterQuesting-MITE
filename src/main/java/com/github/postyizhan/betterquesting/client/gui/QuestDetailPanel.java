package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.apache.logging.log4j.LogManager;

/** Scrollable quest fields and reward preview, with a detached draft for editing. */
final class QuestDetailPanel {
    private static final String LANG = "betterquesting.gui.quest_detail.";
    private static final String EDIT_LANG = "betterquesting.gui.quest_edit.";
    private static final int LINE_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;
    private static final int BUTTON_HEIGHT = LINE_HEIGHT + 4;

    private final BQTheme theme;
    private final QuestLineSource source;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final QuestClaimSession claims;
    private final QuestEditAccess edits;
    private final CanvasRect titleBounds;
    private final CanvasRect bodyBounds;
    private final CanvasRect primaryBounds;
    private final CanvasRect secondaryBounds;
    private final List<Row> rows = new ArrayList<>();
    private final List<FieldSpan> fields = new ArrayList<>();
    private final Map<Integer, Integer> selections = new HashMap<>();
    private final Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance;

    private UUID selected;
    private QuestDetail detail;
    private boolean detailFailed;
    private ItemSlotRenderer slots;
    private int contentHeight;
    private int scroll;
    private List<ActionButton> buttons = List.of();
    private BqControls controls = new BqControls(List.of());
    private ChoiceOption pressedChoice;
    private int requiredChoices;
    private Object inspection;
    private Draft draft;
    private int focused;
    private boolean saving;
    private String editNotice;

    QuestDetailPanel(CanvasRect bounds, BQTheme theme, QuestLineSource source, CanvasDrawTarget target,
                     UnaryOperator<String> translate, QuestClaimSession claims,
                     Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits) {
        this.theme = theme;
        this.source = source;
        this.target = target;
        this.translate = translate;
        this.claims = claims;
        this.edits = edits;
        this.itemAppearance = itemAppearance;
        int inset = Math.min(theme.padding(), bounds.width() / 4);
        int width = bounds.width() - 2 * inset;
        int x = bounds.x() + inset;
        int buttonHeight = Math.min(BUTTON_HEIGHT, bounds.height());
        int aboveButton = bounds.height() - buttonHeight;
        int titleHeight = Math.min(LINE_HEIGHT, Math.max(0, aboveButton - 1));
        titleBounds = new CanvasRect(x, bounds.y(), width, titleHeight);
        bodyBounds = new CanvasRect(x, bounds.y() + titleHeight, width, aboveButton - titleHeight);
        int gap = edits == null ? 0 : Math.min(2, width / 4);
        int primaryWidth = edits == null ? width : (width - gap) * 2 / 3;
        primaryBounds = new CanvasRect(x, bounds.y() + aboveButton, primaryWidth, buttonHeight);
        secondaryBounds = new CanvasRect(x + primaryWidth + gap, primaryBounds.y(), width - primaryWidth - gap,
            buttonHeight);
    }

    void select(UUID id) {
        selected = id;
        detail = null;
        detailFailed = false;
        slots = null;
        rows.clear();
        fields.clear();
        selections.clear();
        requiredChoices = 0;
        contentHeight = 0;
        scroll = 0;
        clearEdit();
        resetPointer();
        update();
    }

    void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        QuestClaimSession.State state = claimState();
        updateButtons(state);
        controls.move(mouseX, mouseY);
        if (selected != null) {
            String title = detail == null ? translate.apply(LANG + "unavailable")
                : QuestListCanvasModel.line(localized(detail.title()), CanvasTextCommand.MAX_TEXT_LENGTH);
            renderer.draw(CanvasModel.builder()
                .addRectangle(titleBounds, theme.titleBackground())
                .addText(titleBounds.x(), titleBounds.y(), title, theme.titleText()).build(), titleBounds);
            drawBody(mouseX, mouseY, state);
        }
        if (editNotice != null) {
            int height = noticeHeight();
            CanvasRect notice = new CanvasRect(bodyBounds.x(), bodyBounds.y() + bodyBounds.height() - height,
                bodyBounds.width(), height);
            renderer.draw(CanvasModel.builder().addRectangle(notice, theme.titleBackground())
                .addText(notice.x(), notice.y(), translate.apply(EDIT_LANG + editNotice), theme.titleText()).build(), notice);
        }
        for (BqButton button : controls.inPaintOrder()) {
            renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), button.bounds());
        }
    }

    boolean press(int x, int y) {
        var state = claimState();
        updateButtons(state);
        if (draft != null && viewport().contains(x, y)) {
            int fieldY = y - bodyBounds.y() + scroll;
            for (int i = 0; i < fields.size(); i++) {
                FieldSpan field = fields.get(i);
                if (fieldY >= field.start() && fieldY < field.end()) {
                    focused = i;
                    return true;
                }
            }
        }
        pressedChoice = !modal() && choosing(state) ? choiceAt(x, y) : null;
        return pressedChoice != null || controls.press(x, y);
    }

    boolean release(int x, int y) {
        QuestClaimSession.State state = claimState();
        if (pressedChoice != null) {
            if (choosing(state) && pressedChoice.equals(choiceAt(x, y))) {
                selections.put(pressedChoice.slot(), pressedChoice.index());
            }
            pressedChoice = null;
            return true;
        }
        updateButtons(state);
        String action = controls.release(x, y).orElse("");
        switch (action) {
            case "edit" -> beginEdit();
            case "save" -> save();
            case "cancel" -> cancelEdit();
            case "claim" -> {
                if (state.canCheck()) claims.refresh(selected);
                else if (choosing(state)) claims.choose(selected, selections);
                else claims.claim(selected);
            }
            default -> { return false; }
        }
        return true;
    }

    void move(int x, int y) {
        controls.move(x, y);
    }

    void resetPointer() {
        pressedChoice = null;
        controls.resetPointer();
    }

    boolean scroll(int x, int y, int delta) {
        CanvasRect viewport = viewport();
        if (!viewport.contains(x, y) || contentHeight <= viewport.height()) {
            return false;
        }
        scroll = clampScroll((long) scroll + delta);
        return true;
    }

    boolean modal() {
        return inspection != null || draft != null;
    }

    boolean moveEditFocus() {
        if (draft == null || fields.isEmpty()) return false;
        focused = (focused + 1) % fields.size();
        FieldSpan field = fields.get(focused);
        if (field.start() < scroll || field.end() > scroll + viewport().height()) {
            scroll = clampScroll(field.start());
        }
        return true;
    }

    boolean cancelEdit() {
        if (!modal()) return false;
        if (!saving) {
            clearEdit();
            buildRows();
        }
        return true;
    }

    private void clearEdit() {
        draft = null;
        inspection = null;
        saving = false;
        focused = 0;
        editNotice = null;
    }

    private void beginEdit() {
        if (detail == null || edits == null || !edits.allowed() || modal()) return;
        Object request = new Object();
        inspection = request;
        editNotice = "loading";
        edits.inspect(selected, result -> {
            if (inspection != request) return;
            inspection = null;
            if (result.status() == Status.READY && edits.allowed()) {
                Snapshot snapshot = result.snapshot();
                detail = detail.withText(snapshot.title(), snapshot.description());
                draft = new Draft(snapshot, snapshot.title(), snapshot.description());
                scroll = 0;
                editNotice = null;
                buildRows();
            } else {
                editNotice = "open_failed";
            }
        });
    }

    /** Draft injection seam for headless tests. The screen forwards focus keys only. */
    void replaceDraftText(String title, String description) {
        if (draft == null || saving) return;
        draft = new Draft(draft.base(), title, description);
        buildRows();
    }

    private void save() {
        if (draft == null || saving || !edits.allowed()) return;
        Draft submitted = draft;
        saving = true;
        editNotice = "saving";
        edits.save(submitted.base().revision(), submitted.payload(selected), result -> {
            if (draft != submitted) return;
            saving = false;
            switch (result.status()) {
                case SAVED -> {
                    Snapshot snapshot = result.snapshot();
                    detail = detail.withText(snapshot.title(), snapshot.description());
                    clearEdit();
                    buildRows();
                }
                case REFRESH_FAILED -> {
                    clearEdit();
                    editNotice = "refresh_failed";
                    buildRows();
                }
                case STALE -> editNotice = "stale";
                case DENIED -> editNotice = "denied";
                default -> editNotice = "save_failed";
            }
        });
    }

    private int noticeHeight() {
        return draft == null && editNotice == null ? 0 : Math.min(LINE_HEIGHT, bodyBounds.height() / 2);
    }

    private CanvasRect viewport() {
        return new CanvasRect(bodyBounds.x(), bodyBounds.y(), bodyBounds.width(), bodyBounds.height() - noticeHeight());
    }

    private int clampScroll(long offset) {
        return (int) Math.max(0, Math.min((long) contentHeight - viewport().height(), offset));
    }

    private QuestClaimSession.State claimState() {
        return detail == null || detail.rewards().isEmpty() ? QuestClaimSession.State.UNKNOWN
            : claims == null ? QuestClaimSession.State.DISCONNECTED : claims.state(selected);
    }

    private ActionButton claimButton(QuestClaimSession.State state) {
        String label = switch (state) {
            case UNKNOWN -> detail != null ? "no_rewards" : "claim";
            case READY -> "claim";
            case CHOICE_REQUIRED -> requiredChoices > 0 && selections.size() == requiredChoices
                ? "confirm_choices" : "choice_required";
            default -> state.name().toLowerCase(Locale.ROOT);
        };
        String key = LANG + label;
        boolean enabled = choosing(state) ? requiredChoices > 0 && selections.size() == requiredChoices
            : state.canClaim() || state.canCheck();
        int color = state.claimed() ? theme.accentColor() : selected == null ? theme.borderColor() : theme.disabledColor();
        return new ActionButton("claim", primaryBounds, key, enabled && !modal(), color);
    }

    private void updateButtons(QuestClaimSession.State state) {
        List<ActionButton> next;
        if (draft != null) {
            next = List.of(editButton("save", primaryBounds, !saving && edits.allowed()),
                editButton("cancel", secondaryBounds, !saving));
        } else if (detail != null && edits != null && edits.allowed()) {
            next = List.of(claimButton(state), editButton("edit", secondaryBounds, inspection == null));
        } else {
            next = List.of(claimButton(state));
        }
        if (!buttons.equals(next)) {
            buttons = next;
            controls = new BqControls(next.stream().map(ActionButton::create).toList());
        }
    }

    private ActionButton editButton(String id, CanvasRect bounds, boolean enabled) {
        return new ActionButton(id, bounds, EDIT_LANG + id, enabled, theme.disabledColor());
    }

    void update() {
        if (selected == null || detail != null || detailFailed) {
            return;
        }
        try {
            detail = source.detail(selected).orElse(null);
        } catch (RuntimeException failure) {
            detailFailed = true;
            LogManager.getLogger(QuestDetailPanel.class).warn("Could not load quest detail {}", selected, failure);
        }
        if (detail != null) {
            buildRows();
            slots = new ItemSlotRenderer(target, bodyBounds, theme, itemAppearance);
            if (!detail.rewards().isEmpty() && claims != null) {
                claims.refresh(selected);
            }
        }
    }

    private void buildRows() {
        rows.clear();
        fields.clear();
        contentHeight = 0;
        requiredChoices = 0;
        if (detail == null || bodyBounds.width() == 0 || bodyBounds.height() == 0) return;

        addField(EDIT_LANG + "title", () -> addValue(draft == null ? localized(detail.title()) : draft.title()));
        addField(EDIT_LANG + "description", () -> addValue(draft == null ? localized(detail.description()) : draft.description()));
        addField(EDIT_LANG + "prerequisites", () -> {
            if (detail.prerequisites().isEmpty()) addValue("");
            detail.prerequisites().forEach(id -> addText(id.toString()));
        });
        addField(LANG + "objectives", () -> {
            if (detail.objectives().isEmpty()) addValue("");
            detail.objectives().forEach(name -> addText(translate.apply(name)));
        });
        addField(LANG + "rewards", () -> {
            if (detail.rewards().isEmpty()) addValue("");
            for (QuestDetail.Reward reward : detail.rewards()) {
                addText(translate.apply(reward.name()));
                if (reward.choiceSlot() >= 0) requiredChoices++;
                addSlots(reward);
            }
        });
        scroll = clampScroll(scroll);
    }

    private void addField(String label, Runnable values) {
        int start = contentHeight;
        addText(translate.apply(label));
        values.run();
        fields.add(new FieldSpan(start, contentHeight));
    }

    private void addValue(String value) {
        addText(value.isBlank() ? translate.apply(EDIT_LANG + "none") : value);
    }

    private String localized(String value) {
        return value == null || value.isEmpty() ? "" : translate.apply(value);
    }

    private void addText(String text) {
        BreakIterator breaks = BreakIterator.getLineInstance(Locale.ROOT);
        for (String paragraph : text.split("\\R", -1)) {
            breaks.setText(paragraph);
            int start = 0;
            do {
                int end = fittingEnd(paragraph, start);
                if (end < paragraph.length()) {
                    int boundary = breaks.preceding(end + 1);
                    if (boundary > start) {
                        end = boundary;
                    }
                }
                addRow(LINE_HEIGHT, paragraph.substring(start, end).stripTrailing(), List.of(), -1);
                start = end;
                while (start < paragraph.length() && Character.isWhitespace(paragraph.codePointAt(start))) {
                    start += Character.charCount(paragraph.codePointAt(start));
                }
            } while (start < paragraph.length());
        }
    }

    private int fittingEnd(String text, int start) {
        int end = start;
        while (end < text.length()) {
            int next = end + Character.charCount(text.codePointAt(end));
            if (next - start > CanvasTextCommand.MAX_TEXT_LENGTH) {
                break;
            }
            if (target.textWidth(text.substring(start, next)) > bodyBounds.width()) {
                return end == start ? next : end;
            }
            end = next;
        }
        return end;
    }

    private void addSlots(QuestDetail.Reward reward) {
        var items = reward.items();
        int step = theme.slotSize() + theme.slotGap();
        int columns = (bodyBounds.width() + theme.slotGap()) / step;
        if (columns == 0) {
            return;
        }
        for (int start = 0; start < items.size(); start += columns) {
            List<ItemSlotView.Entry> row = new ArrayList<>();
            for (int index = start; index < Math.min(start + columns, items.size()); index++) {
                int slot = reward.choiceSlot();
                String id = slot < 0 ? Integer.toString(index) : choiceId(slot, reward.optionIndices().get(index));
                row.add(new ItemSlotView.Entry(id, items.get(index), slot >= 0));
            }
            addRow(step, "", row, reward.choiceSlot());
        }
    }

    private void addRow(int height, String text, List<ItemSlotView.Entry> items, int choiceSlot) {
        rows.add(new Row(contentHeight, height, text, items, choiceSlot));
        contentHeight += height;
    }

    private boolean choosing(QuestClaimSession.State state) {
        return state == QuestClaimSession.State.CHOICE_REQUIRED || (!selections.isEmpty()
            && (state == QuestClaimSession.State.REJECTED || state == QuestClaimSession.State.SEND_FAILED));
    }

    private ChoiceOption choiceAt(int x, int y) {
        if (!viewport().contains(x, y)) return null;
        int rowY = y - bodyBounds.y() + scroll;
        for (Row row : rows) {
            if (row.choiceSlot() < 0 || rowY < row.start() || rowY >= row.start() + row.height()) continue;
            for (ItemSlotView slot : slotsIn(row, bodyBounds.y() + row.start() - scroll, true)) {
                if (slot.bounds().contains(x, y)) {
                    return new ChoiceOption(row.choiceSlot(), Integer.parseInt(slot.id().substring(slot.id().indexOf(':') + 1)));
                }
            }
        }
        return null;
    }

    private List<ItemSlotView> slotsIn(Row row, int y, boolean allowChoice) {
        CanvasRect area = new CanvasRect(bodyBounds.x(), y, bodyBounds.width(), theme.slotSize());
        var grid = ItemSlotView.grid(area, theme, row.items());
        return row.choiceSlot() < 0 || allowChoice ? grid : grid.stream()
            .map(slot -> new ItemSlotView(slot.id(), slot.bounds(), slot.stack(), false)).toList();
    }

    private void drawBody(int mouseX, int mouseY, QuestClaimSession.State state) {
        CanvasRect viewport = viewport();
        if (rows.isEmpty() || viewport.height() == 0) {
            return;
        }
        target.beginClip(viewport.x(), viewport.y(), viewport.width(), viewport.height());
        try {
            if (draft != null) {
                FieldSpan field = fields.get(focused);
                int top = Math.max(0, field.start() - scroll);
                int bottom = Math.min(viewport.height(), field.end() - scroll);
                if (bottom > top) {
                    target.fillRectangle(viewport.x(), viewport.y() + top, viewport.width(), bottom - top,
                        theme.selectionColor());
                }
            }
            List<ItemSlotView> visibleSlots = new ArrayList<>();
            for (Row row : rows) {
                int top = row.start() - scroll;
                if (top >= viewport.height()) {
                    break;
                }
                if (top + row.height() <= 0) {
                    continue;
                }
                int y = bodyBounds.y() + top;
                if (y < -CanvasRect.MAX_COORDINATE) {
                    continue;
                }
                if (!row.text().isEmpty()) {
                    target.drawText(bodyBounds.x(), y, row.text(), theme.titleText());
                }
                if (!row.items().isEmpty() && y <= CanvasRect.MAX_COORDINATE - theme.slotSize()) {
                    visibleSlots.addAll(slotsIn(row, y, !modal() && choosing(state)));
                }
            }
            Set<String> selectedIds = selections.entrySet().stream()
                .map(entry -> choiceId(entry.getKey(), entry.getValue())).collect(java.util.stream.Collectors.toSet());
            slots.draw(visibleSlots, null, mouseX, mouseY, state.claimed(), slot -> selectedIds.contains(slot.id()));
        } finally {
            target.endClip();
        }
    }

    private static String choiceId(int slot, int index) {
        return slot + ":" + index;
    }

    private record ChoiceOption(int slot, int index) {}

    private record Row(int start, int height, String text, List<ItemSlotView.Entry> items, int choiceSlot) {}

    private record FieldSpan(int start, int end) {}

    private record ActionButton(String id, CanvasRect bounds, String key, boolean enabled, int disabledColor) {
        BqButton create() {
            return new BqButton(id, bounds, key, enabled, disabledColor);
        }
    }

    private record Draft(Snapshot base, String title, String description) {
        QuestEditPayload payload(UUID id) {
            return QuestEditPayload.editText(id, title.equals(base.title()) ? null : title,
                description.equals(base.description()) ? null : description);
        }
    }
}
