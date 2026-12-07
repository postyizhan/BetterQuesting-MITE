package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.QuestDetailText.Run;
import com.github.postyizhan.betterquesting.client.gui.QuestEditInput.Clipboard;
import com.github.postyizhan.betterquesting.client.gui.QuestObjective.Progress;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Snapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.apache.logging.log4j.LogManager;

/** Scrollable quest fields and reward preview, with a detached draft for editing. */
final class QuestDetailPanel {
    private static final String LANG = "betterquesting.gui.quest_detail.";
    private static final String EDIT_LANG = "betterquesting.gui.quest_edit.";
    private static final int LINE_HEIGHT = QuestListCanvasModel.LINE_HEIGHT;
    private static final int BUTTON_HEIGHT = LINE_HEIGHT + 4;
    private static final int PROGRESS_GAP = 3;
    private static final int CHECK_WIDTH = 7;
    private static final String BOOKMARK_LANG = QuestBookmarksPage.LANG;
    private static final QuestDetailText.DescriptionCache DESCRIPTIONS = new QuestDetailText.DescriptionCache();
    private static final String[] STAR = {
        "....#....",
        "...#+#...",
        "...#+#...",
        "###+++###",
        ".#+++++#.",
        "..#+++#..",
        "..#+#+#..",
        ".#+#.#+#.",
        ".##...##."
    };

    private final BQTheme theme;
    private final QuestLineSource source;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final QuestClaimSession claims;
    private final QuestEditAccess edits;
    private final QuestBookmarks.Profile bookmarks;
    private final CanvasRect titleBounds;
    private final CanvasRect editTitleBounds;
    private final CanvasRect undoBounds;
    private final CanvasRect redoBounds;
    private final CanvasRect bookmarkBounds;
    private final CanvasRect bodyBounds;
    private final CanvasRect primaryBounds;
    private final CanvasRect secondaryBounds;
    private final CanvasRect dialogBounds;
    private final List<Row> rows = new ArrayList<>();
    private final Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance;
    private final Predicate<String> itemIds;
    private final Optional<Predicate<String>> commandAllowlist;

    private UUID selected;
    private QuestLineSource.Line line;
    private QuestDetail detail;
    private List<QuestObjective> objectives;
    private boolean detailFailed;
    private boolean awaitingObjectiveSync;
    private boolean bookmarkSaveFailed;
    private ItemSlotRenderer slots;
    private int contentHeight;
    private int scroll;
    private List<ActionButton> buttons = List.of();
    private BqControls controls = new BqControls(List.of());
    private List<QuestDetail.Reward> choiceGroups = List.of();
    private RewardChoiceDialog choiceDialog;
    private boolean choiceDismissed;
    private Object inspection;
    private QuestEditor draft;
    private boolean saving;
    private String editNotice;

    QuestDetailPanel(CanvasRect bounds, CanvasRect dialogBounds, BQTheme theme, QuestLineSource source, CanvasDrawTarget target,
                     UnaryOperator<String> translate, QuestClaimSession claims,
                     Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits,
                     Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist, QuestBookmarks.Profile bookmarks) {
        this.theme = theme;
        this.source = source;
        this.target = target;
        this.translate = translate;
        this.claims = claims;
        this.edits = edits;
        this.bookmarks = bookmarks;
        this.dialogBounds = dialogBounds;
        this.itemAppearance = itemAppearance;
        this.itemIds = itemIds;
        this.commandAllowlist = commandAllowlist;
        int inset = Math.min(theme.padding(), bounds.width() / 4);
        int width = bounds.width() - 2 * inset;
        int x = bounds.x() + inset;
        int buttonHeight = Math.min(BUTTON_HEIGHT, bounds.height());
        int aboveButton = bounds.height() - buttonHeight;
        int titleHeight = Math.min(LINE_HEIGHT, Math.max(0, aboveButton - 1));
        int starWidth = bookmarks == null ? 0 : Math.min(BUTTON_HEIGHT, width / 3);
        titleBounds = new CanvasRect(x, bounds.y(), width - starWidth, titleHeight);
        int historyWidth = Math.min(80, titleBounds.width() / 2);
        editTitleBounds = new CanvasRect(x, titleBounds.y(), titleBounds.width() - historyWidth, titleHeight);
        undoBounds = new CanvasRect(editTitleBounds.x() + editTitleBounds.width(), titleBounds.y(),
            historyWidth / 2, titleHeight);
        redoBounds = new CanvasRect(undoBounds.x() + undoBounds.width(), titleBounds.y(),
            historyWidth - undoBounds.width(), titleHeight);
        bookmarkBounds = new CanvasRect(x + width - starWidth, bounds.y(), starWidth, titleHeight);
        bodyBounds = new CanvasRect(x, bounds.y() + titleHeight, width, aboveButton - titleHeight);
        int gap = edits == null ? 0 : Math.min(2, width / 4);
        int primaryWidth = edits == null ? width : (width - gap) * 2 / 3;
        primaryBounds = new CanvasRect(x, bounds.y() + aboveButton, primaryWidth, buttonHeight);
        secondaryBounds = new CanvasRect(x + primaryWidth + gap, primaryBounds.y(), width - primaryWidth - gap,
            buttonHeight);
    }

    void select(UUID id, QuestLineSource.Line line) {
        selected = id;
        this.line = line;
        detail = null;
        objectives = null;
        detailFailed = false;
        awaitingObjectiveSync = false;
        bookmarkSaveFailed = false;
        slots = null;
        rows.clear();
        choiceGroups = List.of();
        choiceDialog = null;
        choiceDismissed = false;
        contentHeight = 0;
        scroll = 0;
        clearEdit();
        resetPointer();
        update();
    }

    void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        if (detail == null) update();
        else if (draft == null) refreshObjectives();
        QuestClaimSession.State state = claimState();
        updateButtons(state);
        controls.move(mouseX, mouseY);
        if (selected != null) {
            String title = detail == null ? translate.apply(LANG + "unavailable")
                : QuestListCanvasModel.line(localized(detail.title()), CanvasTextCommand.MAX_TEXT_LENGTH);
            CanvasRect header = draft == null ? titleBounds : editTitleBounds;
            renderer.draw(CanvasModel.builder()
                .addRectangle(header, theme.titleBackground())
                .addText(header.x(), header.y(), title, theme.titleText()).build(), header);
            if (draft == null) drawBody(mouseX, mouseY, state);
            else draft.draw();
        }
        String feedback = draft == null || saving ? (editNotice == null ? null : EDIT_LANG + editNotice)
            : draft.noticeKey(editNotice);
        if (feedback != null && bodyBounds.width() > 0) {
            int height = noticeHeight();
            CanvasRect notice = new CanvasRect(bodyBounds.x(), bodyBounds.y() + bodyBounds.height() - height,
                bodyBounds.width(), height);
            var background = CanvasModel.builder().addRectangle(notice, theme.titleBackground());
            var lines = QuestEditText.wrap(translate.apply(feedback), target, notice.width());
            for (int i = 0; i < lines.size() && i * LINE_HEIGHT < height; i++) {
                String line = lines.get(i).text();
                if (!line.isEmpty()) background.addText(notice.x(), notice.y() + i * LINE_HEIGHT, line, theme.titleText());
            }
            renderer.draw(background.build(), notice);
        }
        for (BqButton button : controls.inPaintOrder()) {
            if (button.id().equals("bookmark")) drawBookmark(renderer, button);
            else renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), button.bounds());
        }
    }

    private void drawBookmark(CanvasRenderAdapter renderer, BqButton button) {
        renderer.draw(button.canvas(theme, ""), bookmarkBounds);
        boolean marked = bookmarks.contains(selected);
        int color = marked ? theme.selectionColor() : theme.titleText();
        int x = bookmarkBounds.x() + (bookmarkBounds.width() - STAR[0].length()) / 2;
        int y = bookmarkBounds.y() + (bookmarkBounds.height() - STAR.length) / 2;
        var icon = CanvasModel.builder();
        for (int row = 0; row < STAR.length; row++) {
            for (int col = 0; col < STAR[row].length(); col++) {
                char pixel = STAR[row].charAt(col);
                if (pixel != '#' && !(marked && pixel == '+')) continue;
                if (bookmarkBounds.contains(x + col, y + row)) {
                    icon.addRectangle(new CanvasRect(x + col, y + row, 1, 1), color);
                }
            }
        }
        renderer.draw(icon.build(), bookmarkBounds);
        if (button.hovered()) {
            String key = bookmarkSaveFailed ? BOOKMARK_LANG + "save_error" : button.labelKey();
            String label = QuestListCanvasModel.line(translate.apply(key));
            int inset = Math.min(2, bodyBounds.width() / 2);
            int width = Math.min(bodyBounds.width(), target.textWidth(label) + 2 * inset);
            int height = Math.min(bodyBounds.height(), LINE_HEIGHT + 2);
            if (width == 0 || height == 0) return;
            var tip = new CanvasRect(bodyBounds.x() + bodyBounds.width() - width, bodyBounds.y(), width, height);
            renderer.draw(CanvasModel.builder().addRectangle(tip, theme.controlHover())
                .addText(tip.x() + inset, tip.y() + 1, label, theme.titleText()).build(), tip);
        }
    }

    boolean press(int x, int y) {
        updateButtons(claimState());
        if (draft != null && !saving && edits.allowed()) {
            if (draft.press(x, y)) return true;
            if (buttons.stream().noneMatch(button -> !button.enabled() && button.bounds().contains(x, y))) {
                draft.blur();
            }
        }
        return controls.press(x, y);
    }

    void blurEditInput() {
        if (draft != null && !saving) draft.blur();
    }

    boolean release(int x, int y) {
        QuestClaimSession.State state = claimState();
        updateButtons(state);
        String action = controls.release(x, y).orElse("");
        switch (action) {
            case "bookmark" -> {
                String title = detail == null ? selected.toString() : detail.title();
                if (detail == null && !bookmarks.contains(selected)) {
                    var entry = new QuestBookmarks.Entry(selected, line.id(), line.name(), title);
                    title = source.bookmarkTargets(List.of(entry)).map(targets -> targets.get(selected))
                        .map(QuestLineSource.BookmarkTarget::title).orElse(title);
                }
                bookmarkSaveFailed = !bookmarks.toggle(new QuestBookmarks.Entry(selected, line.id(), line.name(), title));
            }
            case "edit" -> beginEdit();
            case "save" -> save();
            case "cancel" -> cancelEdit(false);
            case "undo" -> draft.restoreHistory(true);
            case "redo" -> draft.restoreHistory(false);
            case "claim" -> {
                if (canOpenChoices(state)) openChoices();
                else if (state.canCheck()) claims.refresh(selected);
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
        controls.resetPointer();
        if (choiceDialog != null) choiceDialog.resetPointer();
    }

    boolean scroll(int x, int y, int delta) {
        if (draft != null) return draft.scroll(x, y, delta);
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

    String selectedTitle() {
        return detail == null ? "" : localized(detail.title());
    }

    RewardChoiceDialog choiceDialog(boolean canOpen) {
        QuestClaimSession.State state = claimState();
        if (state.claimed()) {
            choiceDialog = null;
        } else if (canOpen && !modal() && !choiceDismissed && choiceDialog == null && needsChoices(state)) {
            openChoices();
        }
        return choiceDismissed ? null : choiceDialog;
    }

    private boolean needsChoices(QuestClaimSession.State state) {
        return state == QuestClaimSession.State.CHOICE_REQUIRED || (state == QuestClaimSession.State.NOT_CLAIMABLE
            && !choiceGroups.isEmpty() && RewardChoiceDialog.configurationError(choiceGroups) != null);
    }

    private boolean canOpenChoices(QuestClaimSession.State state) {
        return needsChoices(state) || (choiceDialog != null && (state.canCheck() || state.canClaim()));
    }

    private void openChoices() {
        if (choiceDialog == null) {
            choiceDialog = new RewardChoiceDialog(dialogBounds, theme, target, translate, selected, claims,
                choiceGroups, itemAppearance, this::dismissChoices);
        }
        choiceDismissed = false;
        resetPointer();
    }

    private void dismissChoices() {
        resetPointer();
        choiceDismissed = true;
        if (claimState() == QuestClaimSession.State.CHOICE_REQUIRED) choiceDialog = null;
    }

    boolean saving() {
        return saving;
    }

    boolean hasDraft() {
        return draft != null && draft.changed();
    }

    void keyTyped(QuestEditInput input, Optional<Clipboard> clipboard) {
        if (input.key() == QuestEditInput.Key.ESCAPE) {
            cancelEdit(true);
        } else if (draft != null && !saving && edits.allowed() && draft.keyTyped(input, clipboard)) {
            save();
        }
    }

    private void cancelEdit(boolean escape) {
        if (modal() && !saving && (draft == null || !draft.cancelEntry(escape))) {
            clearEdit();
            buildRows();
        }
    }

    private void clearEdit() {
        draft = null;
        inspection = null;
        saving = false;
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
                applySnapshot(snapshot);
                scroll = 0;
                editNotice = null;
                draft = new QuestEditor(snapshot, detail, theme, viewport(editorNoticeHeight()), target, translate,
                    itemIds, commandAllowlist, edits::lootGroups);
            } else {
                editNotice = "open_failed";
            }
        });
    }

    private void save() {
        if (!canSave()) return;
        if (draft.editingEntry()) {
            draft.applyEntry();
            return;
        }
        QuestEditor submitted = draft;
        submitted.finishField();
        boolean entryChanges = submitted.hasEntryChanges();
        saving = true;
        editNotice = "saving";
        edits.save(submitted.revision(), submitted.payload(selected), result -> {
            if (draft != submitted) return;
            saving = false;
            switch (result.status()) {
                case SAVED -> {
                    Snapshot snapshot = result.snapshot();
                    applySnapshot(snapshot);
                    clearEdit();
                    editNotice = "saved";
                    buildRows();
                }
                case REFRESH_FAILED -> {
                    clearEdit();
                    editNotice = "refresh_failed";
                    buildRows();
                }
                default -> {
                    if (entryChanges) submitted.rollbackEntries();
                    editNotice = switch (result.status()) {
                        case STALE -> "stale";
                        case DENIED -> "denied";
                        default -> entryChanges ? "entries_rejected" : "save_failed";
                    };
                }
            }
        });
    }

    private boolean canSave() {
        return draft != null && !saving && edits.allowed() && draft.canSave();
    }

    private int editorNoticeHeight() {
        return Math.min(2 * LINE_HEIGHT, bodyBounds.height() / 2);
    }

    private int noticeHeight() {
        return draft == null && editNotice == null ? 0 : editorNoticeHeight();
    }

    private CanvasRect viewport() {
        return viewport(noticeHeight());
    }

    private CanvasRect viewport(int noticeHeight) {
        return new CanvasRect(bodyBounds.x(), bodyBounds.y(), bodyBounds.width(), bodyBounds.height() - noticeHeight);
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
            case CHOICE_REQUIRED -> "choose_rewards";
            default -> state.name().toLowerCase(Locale.ROOT);
        };
        String key = LANG + label;
        boolean enabled = state == QuestClaimSession.State.CHOICE_REQUIRED || state.canClaim() || state.canCheck();
        int color = state.claimed() ? theme.accentColor() : selected == null ? theme.borderColor() : theme.disabledColor();
        return new ActionButton("claim", primaryBounds, key, enabled && !modal(), color);
    }

    private void updateButtons(QuestClaimSession.State state) {
        List<ActionButton> next;
        if (draft != null) {
            String key = EDIT_LANG + (draft.editingEntry() ? "save_draft" : "save");
            boolean editing = !saving && edits.allowed();
            next = List.of(new ActionButton("save", primaryBounds, key, canSave(), theme.disabledColor()),
                editButton("cancel", secondaryBounds, !saving),
                historyButton("undo", undoBounds, editing && draft.canUndo()),
                historyButton("redo", redoBounds, editing && draft.canRedo()));
        } else if (detail != null && edits != null && edits.allowed()) {
            next = List.of(claimButton(state), editButton("edit", secondaryBounds, inspection == null));
        } else {
            next = List.of(claimButton(state));
        }
        if (bookmarks != null && selected != null && !modal() && bookmarkBounds.width() > 0 && bookmarkBounds.height() > 0) {
            String key = BOOKMARK_LANG + (bookmarks.contains(selected) ? "remove" : "add");
            var withBookmark = new ArrayList<>(next);
            withBookmark.add(new ActionButton("bookmark", bookmarkBounds, key, true, theme.disabledColor()));
            next = withBookmark;
        }
        if (!buttons.equals(next)) {
            buttons = next;
            controls = new BqControls(next.stream().map(ActionButton::create).toList());
        }
    }

    private ActionButton editButton(String id, CanvasRect bounds, boolean enabled) {
        return new ActionButton(id, bounds, EDIT_LANG + id, enabled, theme.disabledColor());
    }

    private ActionButton historyButton(String id, CanvasRect bounds, boolean enabled) {
        return new ActionButton(id, bounds, QuestEditHistory.LANG + id, enabled, theme.disabledColor());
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
            choiceGroups = detail.rewards().stream().filter(reward -> reward.choiceSlot() >= 0).toList();
            objectives = source.objectives(selected).orElse(null);
            buildRows();
            slots = new ItemSlotRenderer(target, bodyBounds, theme, itemAppearance);
            if (!detail.rewards().isEmpty() && claims != null) {
                claims.refresh(selected);
            }
        }
    }

    private void refreshObjectives() {
        if (awaitingObjectiveSync) {
            // The normal quest sync can arrive after the edit reply. Wait for its matching task definition.
            if (source.detail(selected).filter(synced -> synced.objectiveEntries().equals(detail.objectiveEntries()))
                .isEmpty()) return;
            awaitingObjectiveSync = false;
        }
        List<QuestObjective> next = source.objectives(selected).orElse(null);
        if (!Objects.equals(objectives, next)) {
            objectives = next;
            buildRows();
        }
    }

    private void applySnapshot(Snapshot snapshot) {
        QuestDetail updated = detail.withSnapshot(snapshot);
        if (!detail.objectiveEntries().equals(updated.objectiveEntries())) {
            awaitingObjectiveSync = true;
            objectives = null;
        }
        boolean rewardsChanged = !detail.rewardEntries().equals(updated.rewardEntries());
        detail = updated;
        if (rewardsChanged) {
            choiceGroups = detail.rewards().stream().filter(reward -> reward.choiceSlot() >= 0).toList();
            if (!detail.rewards().isEmpty() && claims != null) claims.refresh(selected);
        }
    }

    private void buildRows() {
        rows.clear();
        contentHeight = 0;
        if (detail == null || bodyBounds.width() == 0 || bodyBounds.height() == 0) return;

        addField(EDIT_LANG + "title", () -> addValue(localized(detail.title())));
        addField(EDIT_LANG + "description", () -> addDescription(localized(detail.description())));
        addField(EDIT_LANG + "prerequisites", () -> {
            if (detail.prerequisites().isEmpty()) addValue("");
            detail.prerequisites().forEach(id -> addText(id.toString()));
        });
        addField(LANG + "objectives", () -> {
            if (objectives == null) {
                if (detail.objectives().isEmpty()) addValue("");
                detail.objectives().forEach(name -> addObjective(name, false, null));
            } else {
                if (objectives.isEmpty()) addValue("");
                objectives.forEach(row -> addObjective(row.name(), row.optional(), row.progress()));
            }
        });
        addField(LANG + "rewards", () -> {
            if (detail.rewards().isEmpty()) addValue("");
            for (QuestDetail.Reward reward : detail.rewards()) {
                addText(translate.apply(reward.name()));
                addSlots(reward);
            }
        });
        scroll = clampScroll(scroll);
    }

    private void addObjective(String nameKey, boolean optional, Progress progress) {
        String name = translate.apply(nameKey);
        if (optional) name += " (" + translate.apply(EDIT_LANG + "optional") + ")";
        String value = progress == null ? translate.apply(LANG + "progress_unknown")
            : progress.submitted() ? translate.apply(LANG + "progress_submitted")
            : progress.current() + "/" + progress.required();
        boolean complete = progress != null && progress.complete();
        int width = bodyBounds.width();
        int valueX = width - target.textWidth(value);
        int checkX = complete ? valueX - PROGRESS_GAP - CHECK_WIDTH : -1;
        int nameWidth = (complete ? checkX : valueX) - PROGRESS_GAP;
        if (nameWidth > 0) {
            var lines = QuestDetailText.wrapPlain(name, target, nameWidth, theme.titleText());
            var first = lines.get(0);
            if (first.isEmpty() || target.textWidth(first.get(0).text()) <= nameWidth) {
                var row = new ArrayList<>(first);
                row.add(new Run(valueX, value, theme.titleText(), CanvasDrawTarget.TextStyle.PLAIN));
                addRow(LINE_HEIGHT, row, List.of(), checkX);
                lines.subList(1, lines.size()).forEach(line -> addRow(LINE_HEIGHT, line, List.of()));
                return;
            }
        }
        addText(name);
        if (complete && checkX < 0) {
            addRow(LINE_HEIGHT, List.of(), List.of(), Math.max(0, width - CHECK_WIDTH));
        }
        for (var line : QuestDetailText.wrapPlain(value, target, width, theme.titleText())) {
            if (line.isEmpty()) continue;
            var run = line.get(0);
            int x = Math.max(0, width - target.textWidth(run.text()));
            addRow(LINE_HEIGHT, List.of(new Run(x, run.text(), run.argb(), run.style())), List.of(), checkX);
        }
    }

    private void addField(String label, Runnable values) {
        addText(translate.apply(label));
        values.run();
    }

    private void addValue(String value) {
        addText(value.isBlank() ? translate.apply(EDIT_LANG + "none") : value);
    }

    private String localized(String value) {
        return value == null || value.isEmpty() ? "" : translate.apply(value);
    }

    private void addText(String text) {
        for (var line : QuestDetailText.wrapPlain(text, target, bodyBounds.width(), theme.titleText())) {
            addRow(LINE_HEIGHT, line, List.of());
        }
    }

    private void addDescription(String text) {
        var description = DESCRIPTIONS.get(text);
        if (description.text().isBlank()) {
            addValue("");
            return;
        }
        for (var line : description.wrap(target, bodyBounds.width(), theme.titleText())) {
            addRow(LINE_HEIGHT, line, List.of());
        }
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
                row.add(new ItemSlotView.Entry(Integer.toString(index), items.get(index), false));
            }
            addRow(step, List.of(), row);
        }
    }

    private void addRow(int height, List<Run> runs, List<ItemSlotView.Entry> items) {
        addRow(height, runs, items, -1);
    }

    private void addRow(int height, List<Run> runs, List<ItemSlotView.Entry> items, int checkX) {
        rows.add(new Row(contentHeight, height, runs, items, checkX));
        contentHeight += height;
    }

    private void drawBody(int mouseX, int mouseY, QuestClaimSession.State state) {
        CanvasRect viewport = viewport();
        if (rows.isEmpty() || viewport.height() == 0) {
            return;
        }
        target.beginClip(viewport.x(), viewport.y(), viewport.width(), viewport.height());
        try {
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
                for (Run run : row.runs()) {
                    target.drawText(bodyBounds.x() + run.offset(), y, run.text(), run.argb(), run.style());
                }
                if (row.checkX() >= 0) drawCheck(bodyBounds.x() + row.checkX(), y);
                if (!row.items().isEmpty() && y <= CanvasRect.MAX_COORDINATE - theme.slotSize()) {
                    var area = new CanvasRect(bodyBounds.x(), y, bodyBounds.width(), theme.slotSize());
                    visibleSlots.addAll(ItemSlotView.grid(area, theme, row.items()));
                }
            }
            int pointerX = choiceDialog != null && !choiceDismissed ? viewport.x() - 1 : mouseX;
            slots.draw(visibleSlots, null, pointerX, mouseY, state.claimed());
        } finally {
            target.endClip();
        }
    }

    private void drawCheck(int x, int y) {
        int color = theme.accentColor();
        target.fillRectangle(x, y + 4, 1, 1, color);
        target.fillRectangle(x + 1, y + 5, 1, 1, color);
        for (int i = 0; i < CHECK_WIDTH - 2; i++) {
            target.fillRectangle(x + 2 + i, y + 6 - i, 1, 1, color);
        }
    }

    private record Row(int start, int height, List<Run> runs, List<ItemSlotView.Entry> items, int checkX) {}

    private record ActionButton(String id, CanvasRect bounds, String key, boolean enabled, int disabledColor) {
        BqButton create() {
            return new BqButton(id, bounds, key, enabled, disabledColor);
        }
    }

}
