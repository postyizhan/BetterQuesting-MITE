package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer.Appearance;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog.Chapter;
import com.github.postyizhan.betterquesting.network.quest.QuestLineEditRequest;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Manages chapter edits using the latest catalog and one in-flight operation at a time. */
final class QuestLineManagement {
    static final String LANG = "betterquesting.gui.line_manage.";
    // Keep enough overflow to detect a name exceeding the UTF-16 limit by one code point.
    private static final EditFieldLimits.Limits NAME_INPUT =
        new EditFieldLimits.Limits(EditFieldLimits.QUEST_TITLE.maxChars() + 2, false);
    private static final EditFieldLimits.Limits DESCRIPTION_INPUT =
        new EditFieldLimits.Limits(EditFieldLimits.QUEST_DESCRIPTION.maxChars(), false);
    private static final EditFieldLimits.Limits POSITION_INPUT = new EditFieldLimits.Limits(10, false);
    private final CanvasRect toolbar;
    private final CanvasRect area;
    private final BQTheme theme;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final QuestEditAccess edits;
    private final BiConsumer<QuestLineCatalog, UUID> publish;
    private final Function<ItemTypeSpec, Appearance> itemAppearance;
    private final Supplier<List<ResourceKey>> lineIcons;
    private List<String> enabledIds = List.of();
    private BqControls controls = new BqControls(List.of());
    private QuestLineCatalog catalog;
    private QuestLineDialog dialog;
    private boolean open;
    private boolean busy;
    private String notice;

    QuestLineManagement(CanvasRect toolbar, CanvasRect area, BQTheme theme, CanvasDrawTarget target,
                        UnaryOperator<String> translate, QuestEditAccess edits, BiConsumer<QuestLineCatalog, UUID> publish,
                        Function<ItemTypeSpec, Appearance> itemAppearance, Supplier<List<ResourceKey>> lineIcons) {
        this.toolbar = toolbar;
        this.area = area;
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        this.edits = edits;
        this.publish = publish;
        this.itemAppearance = itemAppearance;
        this.lineIcons = lineIcons;
    }

    boolean open() { return open; }

    boolean busy() { return busy; }

    boolean hasDraft() { return dialog != null && dialog.changed(); }

    boolean pickingIcon() { return dialog != null && dialog.pickingIcon(); }

    void discardForm() { dialog = null; }

    boolean canMove() {
        return open && canEdit() && dialog == null;
    }

    private boolean canEdit() {
        return catalog != null && !busy && edits.linesAllowed();
    }

    private Optional<Chapter> chapter(UUID id) {
        return catalog == null ? Optional.empty() : catalog.chapters().stream()
            .filter(chapter -> chapter.id().equals(id)).findFirst();
    }

    void refreshAfterTree() {
        if (edits.linesAllowed()) refresh(null, null);
    }

    void draw(CanvasRenderAdapter renderer, int x, int y, UUID selected, boolean canOpen) {
        updateControls(selected, canOpen);
        controls.move(x, y);
        for (BqButton button : controls.inPaintOrder()) {
            renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), button.bounds());
        }
        if (open && notice != null && (dialog == null || !dialog.hasIconField())) {
            int height = Math.min(2 * QuestListCanvasModel.LINE_HEIGHT, area.height());
            CanvasRect bounds = new CanvasRect(area.x(), area.y() + area.height() - height, area.width(), height);
            var model = CanvasModel.builder().addRectangle(bounds, theme.titleBackground());
            var lines = QuestEditText.wrap(translate.apply(LANG + notice), target, bounds.width());
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                model.addText(bounds.x(), bounds.y() + i * QuestListCanvasModel.LINE_HEIGHT, lines.get(i).text(),
                    theme.titleText());
            }
            renderer.draw(model.build(), bounds);
        }
        if (dialog != null) dialog.draw(renderer, x, y, !busy);
    }

    boolean press(int x, int y, UUID selected, boolean canOpen) {
        if (dialog != null) {
            if (!busy) dialog.press(x, y);
            return true;
        }
        updateControls(selected, canOpen);
        return controls.press(x, y);
    }

    boolean release(int x, int y, UUID selected) {
        if (dialog != null) {
            if (!busy) dialog.release(x, y);
            return true;
        }
        var action = controls.release(x, y);
        action.ifPresent(id -> {
            switch (id) {
                case "open" -> {
                    if (!busy && edits.linesAllowed()) {
                        open = true;
                        refresh(null, null);
                    }
                }
                case "done" -> close();
                case "new" -> {
                    if (canEdit()) createForm();
                }
                case "rename", "edit" -> {
                    if (canEdit()) chapter(selected).ifPresent(this::renameForm);
                }
                case "delete" -> {
                    if (canEdit()) chapter(selected).filter(line -> line.members().isEmpty()).ifPresent(this::deleteForm);
                }
                default -> throw new IllegalStateException(id);
            }
        });
        return action.isPresent();
    }

    void keyTyped(QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        if (busy) return;
        if (dialog != null) dialog.keyTyped(input, clipboard);
        else if (input.key() == QuestEditInput.Key.ESCAPE) close();
    }

    void resetPointer() {
        controls.resetPointer();
        if (dialog != null) dialog.resetPointer();
    }

    void blurFields() {
        if (dialog != null && !busy) dialog.blurFields();
    }

    void scroll(int x, int y, int delta) {
        if (!busy && dialog != null) dialog.scroll(x, y, delta);
    }

    void move(UUID id, int index) {
        if (canMove() && index >= 0 && index < catalog.chapters().size() && !catalog.chapters().get(index).id().equals(id)) {
            save(QuestLineEditRequest.move(catalog.revision(), id, index));
        }
    }

    private void createForm() {
        if (edits.lineDetailsAllowed()) {
            createWizard();
            return;
        }
        long revision = catalog.revision();
        var name = new QuestLineDialog.Field(LANG + "name", EditFieldLimits.QUEST_TITLE, "");
        var icon = new QuestLineDialog.Field(LANG + "icon", EditFieldLimits.LINE_ICON, "minecraft:book");
        form("create_title", List.of(name, icon), "save",
            () -> atRevision(revision) && EditFieldLimits.validLineName(name.value()) && EditFieldLimits.validLineIcon(icon.value()),
            () -> save(QuestLineEditRequest.create(revision, name.value(), icon.value(), catalog.chapters().size())));
    }

    private void createWizard() {
        long revision = catalog.revision();
        int positions = catalog.chapters().size() + 1;
        var name = new QuestLineDialog.Field(LANG + "name", NAME_INPUT, "");
        var description = new QuestLineDialog.Field(LANG + "description", DESCRIPTION_INPUT, "");
        var position = new QuestLineDialog.Field(LANG + "position", POSITION_INPUT, Integer.toString(positions));
        var icon = iconField(null);
        detailsForm("create_title", List.of(name, description, position), icon,
            () -> atRevision(revision) && EditFieldLimits.validLineName(name.value())
                && EditFieldLimits.validLineDescription(optionalDescription(description))
                && validPosition(position.value(), positions),
            () -> save(QuestLineEditRequest.create(revision, name.value(), icon.value(),
                Integer.parseInt(position.value()) - 1, optionalDescription(description))));
    }

    private static String optionalDescription(QuestLineDialog.Field field) {
        return field.value().isBlank() ? "" : field.value();
    }

    private static boolean validPosition(String position, int max) {
        try {
            int value = Integer.parseInt(position);
            return value >= 1 && value <= max;
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    private void renameForm(Chapter chapter) {
        long revision = catalog.revision();
        if (edits.lineDetailsAllowed()) {
            var name = new QuestLineDialog.Field(LANG + "name", NAME_INPUT, chapter.name());
            var icon = iconField(chapter.iconId());
            detailsForm("edit_title", List.of(name), icon,
                () -> atRevision(revision) && EditFieldLimits.validLineName(name.value())
                    && (!chapter.name().equals(name.value()) || icon.changed()),
                () -> save(QuestLineEditRequest.rename(revision, chapter.id(), name.value(), icon.value())));
            return;
        }
        var name = new QuestLineDialog.Field(LANG + "name", EditFieldLimits.QUEST_TITLE, chapter.name());
        form("rename_title", List.of(name), "save",
            () -> atRevision(revision) && EditFieldLimits.validLineName(name.value()) && !chapter.name().equals(name.value()),
            () -> save(QuestLineEditRequest.rename(revision, chapter.id(), name.value())));
    }

    private QuestLineDialog.IconField iconField(String initial) {
        List<ResourceKey> choices = lineIcons.get();
        if (choices.isEmpty()) choices = List.of(QuestLineIcons.DEFAULT_TEXTURE);
        return new QuestLineDialog.IconField(choices, initial == null ? choices.get(0).toString() : initial,
            id -> QuestLineIcons.texture(id, itemAppearance));
    }

    private void detailsForm(String message, List<QuestLineDialog.Field> fields, QuestLineDialog.IconField icon,
                             BooleanSupplier enabled, Runnable submit) {
        notice = null;
        dialog = new QuestLineDialog(area, theme, target, translate, LANG + message, fields, LANG + "save",
            enabled, submit, this::discardForm, icon, () -> {
                String name = fields.get(0).value();
                if (notice == null && !name.isBlank() && !EditFieldLimits.validLineName(name)) {
                    return LANG + "invalid_name";
                }
                return notice == null ? null : LANG + notice;
            });
    }

    private void deleteForm(Chapter chapter) {
        long revision = catalog.revision();
        form("delete_confirm", List.of(), "delete", () -> atRevision(revision),
            () -> save(QuestLineEditRequest.delete(revision, chapter.id())));
    }

    private boolean atRevision(long revision) {
        return canEdit() && catalog.revision() == revision;
    }

    private void form(String message, List<QuestLineDialog.Field> fields, String confirm,
                      BooleanSupplier enabled, Runnable submit) {
        notice = null;
        dialog = new QuestLineDialog(area, theme, target, translate, LANG + message, fields,
            LANG + confirm, enabled, submit, this::discardForm);
    }

    private void save(QuestLineEditRequest edit) {
        if (!atRevision(edit.revision())) return;
        busy = true;
        notice = "saving";
        edits.saveLine(edit, result -> {
            busy = false;
            if (result.status() == Status.LINE_SAVED && result.revision() == edit.revision() + 1) {
                discardForm();
                refresh(result.createdLine(), "saved");
            } else if (result.reason() == Reason.STALE_REVISION || result.reason() == Reason.LINE_NOT_EMPTY
                || result.reason() == Reason.UNKNOWN_LINE || result.status() == Status.FAILED) {
                refresh(null, failure(result, "save_failed"));
            } else {
                notice = failure(result, "save_failed");
            }
        });
    }

    private void refresh(UUID preferred, String after) {
        busy = true;
        notice = "loading";
        // A failed refresh disables changes until the catalog is read again.
        catalog = null;
        edits.inspectLines(result -> {
            busy = false;
            if (result.status() == Status.LINE_READY) {
                catalog = result.lines();
                publish.accept(catalog, preferred);
                notice = after;
            } else {
                notice = "saved".equals(after) ? "saved_refresh_failed" : failure(result, "open_failed");
            }
        });
    }

    private static String failure(Result result, String fallback) {
        if (result.reason() != null) return "rejected." + result.reason().name().toLowerCase(Locale.ROOT);
        return result.status() == Status.DENIED ? "denied" : fallback;
    }

    private void close() {
        if (busy) return;
        open = false;
        notice = null;
        discardForm();
    }

    private void updateControls(UUID selected, boolean canOpen) {
        String edit = edits.lineDetailsAllowed() ? "edit" : "rename";
        List<String> ids = open ? List.of("done", "new", edit, "delete")
            : canOpen && edits.linesAllowed() ? List.of("open") : List.of();
        Optional<Chapter> current = chapter(selected);
        List<String> enabled = new ArrayList<>();
        if (ids.contains("done") && !busy) enabled.add("done");
        if (ids.contains("open") && !busy) enabled.add("open");
        if (open && canEdit()) {
            enabled.add("new");
            if (current.isPresent()) {
                enabled.add(edit);
                if (current.get().members().isEmpty()) enabled.add("delete");
            }
        }
        if (enabledIds.equals(enabled) && controls.inPaintOrder().stream().map(BqButton::id).toList().equals(ids)) return;
        enabledIds = enabled;
        List<BqButton> buttons = new ArrayList<>();
        int width = open ? toolbar.width() : Math.min(140, toolbar.width());
        for (int i = 0; i < ids.size(); i++) {
            int start = width * i / ids.size();
            int end = width * (i + 1) / ids.size();
            CanvasRect rect = new CanvasRect(toolbar.x() + start, toolbar.y(), end - start, toolbar.height());
            String id = ids.get(i);
            buttons.add(new BqButton(id, rect, LANG + id, enabled.contains(id)));
        }
        controls = new BqControls(buttons);
    }
}
