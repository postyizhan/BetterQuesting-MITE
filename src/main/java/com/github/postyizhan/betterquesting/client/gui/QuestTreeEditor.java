package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.Tab;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** The quest-line page's structural editing mode. */
final class QuestTreeEditor {
    private static final String LANG = "betterquesting.gui.quest_tree.";
    private static final int BUTTON_HEIGHT = 14;
    private static final int GRIP_WIDTH = 5;
    static final int OPEN_BUTTON_WIDTH = 80;

    private final CanvasRect viewport;
    private final CanvasRect sidebar;
    private final BQTheme theme;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final QuestEditAccess access;
    private final QuestLineSource.Line line;
    private final Consumer<QuestTreeSnapshot> publish;
    private final Consumer<QuestLineCatalog> publishCatalog;
    private final Consumer<Map<UUID, Integer>> previewChapters;
    private final BqControls openControls;
    private final QuestEditHistory<UndoState> history = new QuestEditHistory<>();
    private BqControls actions = new BqControls(List.of());
    private QuestTreeDraft draft;
    private QuestLineLayout layout;
    private QuestLineCanvasModel canvas;
    private Map<UUID, QuestLineLayout.ScreenRect> nodes = Map.of();
    private final Set<UUID> selected = new LinkedHashSet<>();
    private List<UUID> deleteImpact;
    private Confirmation confirmation;
    private PrerequisiteAction prerequisite;
    private List<UUID> removableParents = List.of();
    private int firstParent;
    private Object moveInspection;
    private ViewState rollbackView;
    private Pointer pointer;
    private boolean dragged;
    private QuestLineViewport view;
    private Object inspection;
    private ArrayDeque<QuestTreeDraft.Step> saving;
    private boolean sent;
    private boolean draining;
    private boolean savingMove;
    private boolean active;
    private boolean needsRefresh;
    private boolean allowed;
    private boolean historyNotice;
    private String notice;

    QuestTreeEditor(CanvasRect viewport, CanvasRect sidebar, CanvasRect titleBar, BQTheme theme, CanvasDrawTarget target,
                    UnaryOperator<String> translate, QuestEditAccess access, QuestLineSource.Line line,
                    Consumer<QuestTreeSnapshot> publish, Consumer<QuestLineCatalog> publishCatalog,
                    Consumer<Map<UUID, Integer>> previewChapters) {
        this.viewport = viewport;
        this.sidebar = sidebar;
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        this.access = access;
        this.line = line;
        this.publish = publish;
        this.publishCatalog = publishCatalog;
        this.previewChapters = previewChapters;
        view = new QuestLineViewport(viewport);
        CanvasRect open = QuestListPanelLayout.titleButtonBounds(titleBar, 0, OPEN_BUTTON_WIDTH);
        openControls = new BqControls(List.of(new BqButton("open", open, LANG + "open", true)));
    }

    boolean active() {
        return active;
    }

    boolean saving() {
        return saving != null;
    }

    boolean hasDraft() {
        return draft != null && draft.changed();
    }

    boolean modal() {
        return deleteImpact != null || confirmation != null || prerequisite != null || moveInspection != null;
    }

    boolean canShowOverview() {
        return editable() && !modal();
    }

    QuestLineOverview overview(CanvasRect bounds) {
        String title = selected.isEmpty() ? "" : translate.apply(draft.title(singleSelection()));
        return new QuestLineOverview(layout, bounds, view, selected, title, translate.apply(QuestLineOverview.EMPTY));
    }

    void leaveOverview(QuestLineViewport next, UUID id) {
        pan(next);
        if (id != null) {
            selectOne(id);
            updateActions();
        }
    }

    boolean movingSelection() {
        return pointer != null && pointer.mode() == Gesture.NODE && dragged && selected.size() > 1
            && line.id() != null && access.questMoveAllowed();
    }

    void update() {
        updateAccess();
    }

    private void sendNext() {
        if (draining) return;
        draining = true;
        try {
            while (saving != null && !sent) {
                QuestTreeDraft.Step step = saving.getFirst();
                long revision = draft.revision();
                sent = true;
                access.saveTree(revision, step.payload(), result -> {
                    sent = false;
                    if (result.status() == Status.TREE_SAVED && result.revision() == revision + 1) {
                        draft.acknowledge(saving.removeFirst(), result.revision());
                        if (saving.isEmpty()) finishSave(null);
                        else sendNext();
                    } else {
                        finishSave(result);
                    }
                });
            }
        } finally {
            draining = false;
        }
    }

    void drawOpen(CanvasRenderAdapter renderer, int x, int y) {
        if (access.treeAllowed()) drawButtons(renderer, openControls, x, y);
    }

    void draw(CanvasRenderAdapter renderer, int x, int y) {
        updateAccess();
        if (canvas != null) {
            renderer.drawQuestLine(canvas);
            nodes.values().forEach(node -> {
                CanvasRect handle = grip(node);
                if (handle != null) target.fillRectangle(handle.x(), handle.y(), handle.width(), handle.height(),
                    theme.controlNormal());
            });
            for (UUID id : selected) {
                renderer.draw(QuestLineCanvasModel.selectionOutline(nodes.get(id), viewport, theme));
            }
            drawDrag(renderer, x, y);
        }
        drawSidebar(renderer);
        drawButtons(renderer, actions, x, y);
    }

    private void drawDrag(CanvasRenderAdapter renderer, int x, int y) {
        if (pointer == null || !dragged) return;
        if (pointer.mode() == Gesture.MARQUEE) {
            CanvasRect box = marquee(pointer, x, y);
            if (box != null) renderer.draw(QuestLineCanvasModel.selectionOutline(
                new QuestLineLayout.ScreenRect(box.x(), box.y(), box.width(), box.height()), viewport, theme));
            return;
        }
        if (pointer.id() == null || !viewport.contains(x, y)) return;
        var from = nodes.get(pointer.id());
        if (pointer.mode() == Gesture.LINK) {
            renderer.draw(QuestLineCanvasModel.connectionPreview(from, x, y, viewport, theme));
        } else if (pointer.mode() == Gesture.NODE && selected.size() == 1) {
            UUID hover = hitNode(x, y);
            if (draft.canSort() && hover != null && nodes.get(hover).x() == from.x()) {
                renderer.draw(QuestLineCanvasModel.selectionOutline(nodes.get(hover), viewport, theme));
            }
        }
    }

    private void drawSidebar(CanvasRenderAdapter renderer) {
        if (sidebar.width() == 0 || sidebar.height() == 0) return;
        int height = Math.max(0, sidebar.height() - actionRows() * BUTTON_HEIGHT);
        CanvasRect body = new CanvasRect(sidebar.x(), sidebar.y(), sidebar.width(), height);
        List<String> lines = new ArrayList<>();
        if (deleteImpact != null) {
            lines.add(format("delete_count", deleteImpact.size()));
        } else if (confirmation != null) {
            lines.addAll(confirmation.messages());
        } else if (prerequisite != null) {
            lines.add(text(prerequisite == PrerequisiteAction.ADD ? "pick_parent" : "pick_parent_to_clear"));
        } else if (saving != null) {
            lines.add(text("saving"));
        } else if (notice != null) {
            lines.add(text(notice));
        } else if (historyNotice || history.takeLimitNotice()) {
            historyNotice = true;
            lines.add(historyText("limit"));
        } else if (inspection != null || moveInspection != null) {
            lines.add(text("loading"));
        }
        if (draft != null) lines.add(format("selected_count", selected.size()));
        if (!modal() && draft != null && saving == null) {
            if (selected.size() == 1) lines.add(translate.apply(draft.title(singleSelection())));
            if (selected.size() > 1 && line.id() != null && access.questMoveAllowed()) lines.add(text("drag_to_chapter"));
            lines.add(historyText("save_clears"));
            lines.add(text("drag_help"));
        }
        var content = CanvasModel.builder();
        int top = body.y();
        for (String line : lines) {
            for (QuestEditText.Line wrapped : QuestEditText.wrap(line, target, body.width())) {
                if (top + QuestListCanvasModel.LINE_HEIGHT > body.y() + body.height()) break;
                if (!wrapped.text().isEmpty()) content.addText(body.x(), top, wrapped.text(), theme.titleText());
                top += QuestListCanvasModel.LINE_HEIGHT;
            }
        }
        renderer.draw(content.build(), body);
    }

    private int actionRows() {
        if (prerequisite == PrerequisiteAction.CLEAR) return 1 + visibleParentRows();
        if (modal()) return 1;
        return selected.isEmpty() ? 3 : 4;
    }

    private int visibleParentRows() {
        return Math.min(removableParents.size(), Math.max(0, sidebar.height() / BUTTON_HEIGHT - 4));
    }

    private UUID singleSelection() {
        return selected.iterator().next();
    }

    boolean pressOpen(int x, int y) {
        return access.treeAllowed() && openControls.press(x, y);
    }

    boolean releaseOpen(int x, int y) {
        if (openControls.release(x, y).isEmpty() || !access.treeAllowed()) return false;
        active = true;
        notice = null;
        inspect();
        return true;
    }

    private void inspect() {
        inspect(false);
    }

    private void inspect(boolean refreshCatalog) {
        Object request = new Object();
        inspection = request;
        updateActions();
        access.inspectTree(line.id(), result -> {
            if (inspection != request) return;
            inspection = null;
            if (result.status() == Status.TREE_READY && Objects.equals(line.id(), result.tree().lineId())) {
                needsRefresh = false;
                draft = new QuestTreeDraft(result.tree());
                clearHistory();
                publish.accept(result.tree());
                rebuild();
                if (refreshCatalog && access.questMoveAllowed()) inspectMoveCatalog(publishCatalog);
            } else if (notice == null) {
                notice = failure(result, "open_failed");
            }
            updateActions();
        });
    }

    void press(int x, int y, boolean control, boolean shift) {
        updateAccess();
        if (actions.press(x, y) || !editable() || !viewport.contains(x, y) || (modal() && prerequisite == null)) return;
        UUID id = hitNode(x, y);
        if (prerequisite == null && control && id != null) {
            if (!selected.remove(id)) selected.add(id);
            updateActions();
            return;
        }
        CanvasRect grip = id == null ? null : grip(nodes.get(id));
        Gesture mode;
        if (id == null) mode = shift || prerequisite != null ? Gesture.PAN : Gesture.MARQUEE;
        else if (prerequisite != null) mode = Gesture.PICK;
        else if (grip != null && grip.contains(x, y) && (selected.size() <= 1 || !selected.contains(id))) mode = Gesture.LINK;
        else mode = Gesture.NODE;
        if (mode == Gesture.LINK || (mode == Gesture.NODE && !selected.contains(id))) {
            selectOne(id);
            updateActions();
        }
        pointer = new Pointer(id, mode, control, x, y, view);
        dragged = false;
    }

    void release(int x, int y, Tab destination) {
        updateAccess();
        String action = actions.release(x, y).orElse("");
        if (!action.isEmpty()) {
            switch (action) {
                case "cancel" -> cancel();
                case "save" -> save();
                case "new" -> create(null);
                case "copy" -> create(singleSelection());
                case "delete" -> confirmDelete();
                case "confirm" -> delete();
                case "apply_batch" -> applyBatch();
                case "add_parent" -> pickPrerequisite(PrerequisiteAction.ADD);
                case "clear_parent" -> pickPrerequisite(PrerequisiteAction.CLEAR);
                case "undo" -> restoreHistory(true);
                case "redo" -> restoreHistory(false);
                default -> choosePrerequisite(UUID.fromString(action));
            }
            return;
        }
        Pointer released = pointer;
        if (released == null) return;
        move(x, y);
        boolean moving = movingSelection();
        pointer = null;
        if (!editable()) return;
        UUID targetId = hitNode(x, y);
        if (released.mode() == Gesture.MARQUEE) {
            selectMarquee(released, dragged ? marquee(released, x, y) : null);
        } else if (released.mode() == Gesture.PICK && !dragged && released.id().equals(targetId)) {
            choosePrerequisite(targetId);
        } else if (released.mode() == Gesture.NODE && !dragged && released.id().equals(targetId)) {
            selectOne(targetId);
            updateActions();
        } else if (moving && destination != null && !destination.id().equals(line.id())) {
            beginMove(destination.id());
        } else if (dragged && targetId != null && (released.mode() == Gesture.LINK || released.mode() == Gesture.NODE)) {
            dropOnNode(released, targetId);
        }
    }

    private void dropOnNode(Pointer released, UUID targetId) {
        UndoState before = checkpoint();
        if (released.mode() == Gesture.LINK) {
            notice = switch (draft.link(released.id(), targetId)) {
                case ADDED -> null;
                case ALREADY_PRESENT -> "duplicate";
                case SELF -> "self_link";
                case CYCLE -> "cycle";
            };
            if (notice == null) record(before);
        } else if (selected.size() == 1 && !released.id().equals(targetId)
            && nodes.get(released.id()).x() == nodes.get(targetId).x()) {
            if (draft.canSort()) {
                draft.reorder(released.id(), targetId);
                notice = null;
                record(before);
            } else {
                notice = "sort_needs_line";
            }
        } else {
            return;
        }
        rebuild();
        updateActions();
    }

    private void selectOne(UUID id) {
        selected.clear();
        selected.add(id);
    }

    private CanvasRect marquee(Pointer start, int x, int y) {
        return CanvasRect.clip(viewport, Math.min(start.x(), x), Math.min(start.y(), y),
            Math.max(start.x(), x) + 1.0, Math.max(start.y(), y) + 1.0);
    }

    private void selectMarquee(Pointer released, CanvasRect box) {
        if (!released.additive()) selected.clear();
        if (box != null) nodes.forEach((id, node) -> {
            if (CanvasRect.clip(box, node.x(), node.y(), node.right(), node.bottom()) != null) selected.add(id);
        });
        updateActions();
    }

    void move(int x, int y) {
        if (!active) {
            openControls.move(x, y);
            return;
        }
        actions.move(x, y);
        if (pointer != null) {
            dragged |= x != pointer.x() || y != pointer.y();
            if (dragged && pointer.mode() == Gesture.PAN) {
                pan(pointer.view().pan(x - pointer.x(), y - pointer.y()));
            }
        }
    }

    boolean scroll(int x, int y, int delta) {
        if (!active) return false;
        if (prerequisite == PrerequisiteAction.CLEAR && sidebar.contains(x, y)) {
            firstParent = Math.max(0, Math.min(removableParents.size() - visibleParentRows(),
                firstParent - Integer.signum(delta)));
            updateActions();
            return true;
        }
        if (confirmation != null || deleteImpact != null || moveInspection != null) return true;
        if (!viewport.contains(x, y)) return false;
        if (layout != null && pointer == null) pan(view.pan(0, -delta));
        return true;
    }

    void resetPointer() {
        pointer = null;
        openControls.resetPointer();
        actions.resetPointer();
    }

    void keyTyped(QuestEditInput input) {
        updateAccess();
        switch (input.key()) {
            case ESCAPE -> cancel();
            case UNDO -> restoreHistory(true);
            case REDO -> restoreHistory(false);
            default -> { }
        }
    }

    private UndoState checkpoint() {
        return new UndoState(draft.checkpoint(), new ViewState(List.copyOf(selected), view));
    }

    private void record(UndoState before) {
        history.record(before);
        historyNotice = false;
        updateRollbackView(before.view());
    }

    private void restoreHistory(boolean undo) {
        if (!editable() || modal() || !(undo ? history.canUndo() : history.canRedo())) return;
        UndoState current = checkpoint();
        UndoState previous = undo ? history.undo(current) : history.redo(current);
        draft.restore(previous.draft());
        restoreView(previous.view());
        updateRollbackView(current.view());
        notice = null;
        historyNotice = false;
        resetPointer();
        rebuild();
        updateActions();
    }

    private void updateRollbackView(ViewState before) {
        if (!draft.changed()) rollbackView = null;
        else if (rollbackView == null) rollbackView = before;
    }

    private void restoreView(ViewState state) {
        selected.clear();
        selected.addAll(state.selection());
        view = state.viewport();
    }

    private void clearHistory() {
        history.clear();
        historyNotice = false;
        rollbackView = null;
    }

    void cancel() {
        if (saving != null) return;
        if (modal()) {
            deleteImpact = null;
            confirmation = null;
            prerequisite = null;
            moveInspection = null;
            resetPointer();
            updateActions();
            return;
        }
        discard();
    }

    void discard() {
        active = false;
        inspection = null;
        draft = null;
        layout = null;
        canvas = null;
        nodes = Map.of();
        selected.clear();
        deleteImpact = null;
        confirmation = null;
        prerequisite = null;
        moveInspection = null;
        needsRefresh = false;
        view = new QuestLineViewport(viewport);
        clearHistory();
        previewChapters.accept(Map.of());
        resetPointer();
    }

    private void create(UUID source) {
        UndoState before = checkpoint();
        UUID added = draft.create(source);
        record(before);
        selectOne(added);
        notice = null;
        rebuild();
        var node = nodes.get(added);
        if (node.y() < viewport.y()) pan(view.pan(0, viewport.y() - node.y()));
        else if (node.bottom() > viewport.y() + viewport.height()) {
            pan(view.pan(0, viewport.y() + viewport.height() - node.bottom()));
        }
        updateActions();
    }

    private void delete() {
        UndoState before = checkpoint();
        draft.delete(singleSelection());
        record(before);
        selected.clear();
        deleteImpact = null;
        notice = null;
        rebuild();
        updateActions();
    }

    private void confirmDelete() {
        if (selected.size() == 1) {
            deleteImpact = draft.affectedByDelete(singleSelection());
        } else if (batchReady()) {
            var impact = draft.deleteImpact(selected);
            offerBatch(draft.batchDelete(selected), List.of(format("delete_batch", selected.size()),
                format("delete_inside", impact.insideQuests(), impact.insideLinks()),
                format("delete_outside", impact.outsideQuests(), impact.outsideLinks())));
        }
        updateActions();
    }

    private boolean batchReady() {
        if (!editable()) return false;
        if (draft.revision() == Long.MAX_VALUE) {
            notice = "rejected.database_unavailable";
            return false;
        }
        return true;
    }

    private void pickPrerequisite(PrerequisiteAction action) {
        if (!batchReady()) return;
        if (action == PrerequisiteAction.CLEAR) {
            removableParents = draft.existingParents(selected);
            firstParent = 0;
            if (removableParents.isEmpty()) {
                notice = "no_parents";
                return;
            }
        }
        notice = null;
        prerequisite = action;
        updateActions();
    }

    private void choosePrerequisite(UUID parent) {
        if (prerequisite == null || !editable()) return;
        boolean add = prerequisite == PrerequisiteAction.ADD;
        prerequisite = null;
        if (add) {
            var check = draft.checkBatchLink(parent, selected);
            if (check != QuestTreeDraft.LinkResult.ADDED) {
                notice = check == QuestTreeDraft.LinkResult.SELF ? "self_link" : "cycle";
                updateActions();
                return;
            }
        }
        var step = draft.batchPrerequisite(parent, selected, add);
        int changed = step.payload().entries().size();
        if (changed == 0) {
            notice = add ? "duplicate" : "no_parents";
            updateActions();
            return;
        }
        offerBatch(step, List.of(format(add ? "add_batch" : "clear_batch", changed),
            QuestListCanvasModel.line(translate.apply(draft.title(parent)), 128)));
    }

    private void beginMove(UUID destination) {
        if (!batchReady()) return;
        var cached = access.lastLineCatalog().filter(catalog -> catalog.revision() == draft.revision());
        if (cached.isPresent()) {
            prepareMove(destination, cached.get());
            return;
        }
        notice = null;
        inspectMoveCatalog(catalog -> prepareMove(destination, catalog));
    }

    private void inspectMoveCatalog(Consumer<QuestLineCatalog> receive) {
        Object request = new Object();
        moveInspection = request;
        updateActions();
        access.inspectLines(result -> {
            if (moveInspection != request) return;
            moveInspection = null;
            if (result.status() == Status.LINE_READY && access.questMoveAllowed()) receive.accept(result.lines());
            else if (notice == null) {
                notice = failure(result, "move_load_failed");
            }
            updateActions();
        });
    }

    private void prepareMove(UUID destinationId, QuestLineCatalog catalog) {
        if (catalog.revision() != draft.revision()) {
            notice = "rejected.stale_revision";
            if (!hasDraft() && !history.canUndo() && !history.canRedo()) {
                needsRefresh = true;
                inspect();
            }
            return;
        }
        var destination = catalog.chapters().stream().filter(chapter -> chapter.id().equals(destinationId)).findFirst();
        if (destination.isEmpty() || catalog.chapters().stream().noneMatch(chapter -> chapter.id().equals(line.id()))) {
            notice = "rejected.unknown_line";
            updateActions();
            return;
        }
        var target = destination.get();
        draft.useCatalog(catalog);
        var membership = draft.membership();
        var members = Set.copyOf(membership.get(destinationId));
        long adding = selected.stream().filter(id -> !members.contains(id)).count();
        if (members.size() + adding > LoginChapterSnapshot.MAX_NODES_PER_CHAPTER) {
            notice = "move_line_full";
            updateActions();
            return;
        }
        var move = draft.batchMove(destinationId, selected, membership);
        offerBatch(move.step(), List.of(format("move_batch", selected.size()),
            QuestListCanvasModel.line(translate.apply(target.name()), 128),
            format("move_cuts", move.cutCount()), text("move_policy")));
    }

    private void offerBatch(QuestTreeDraft.Step step, List<String> messages) {
        if (QuestEditRequest.fitsTreePayload(step.payload())) {
            confirmation = new Confirmation(step, messages);
            notice = null;
        } else {
            notice = "too_large";
        }
        updateActions();
    }

    private void applyBatch() {
        if (confirmation == null || !editable()) return;
        UndoState before = checkpoint();
        draft.stageBatch(confirmation.step());
        confirmation = null;
        record(before);
        rebuild();
        updateActions();
    }

    private void save() {
        List<QuestTreeDraft.Step> steps = draft.plan();
        if (steps.isEmpty()) return;
        if (steps.size() > Long.MAX_VALUE - draft.revision()) {
            notice = "rejected.database_unavailable";
            return;
        }
        if (steps.stream().anyMatch(step -> !QuestEditRequest.fitsTreePayload(step.payload()))) {
            notice = "too_large";
            return;
        }
        startSave(steps);
    }

    private void startSave(List<QuestTreeDraft.Step> steps) {
        saving = new ArrayDeque<>(steps);
        savingMove = steps.stream().anyMatch(step -> step.payload().action() == Action.MOVE);
        resetPointer();
        updateActions();
        sendNext();
    }

    private void finishSave(Result rejection) {
        saving = null;
        boolean moving = savingMove;
        savingMove = false;
        draft.restoreConfirmed();
        if (rejection != null && rollbackView != null) restoreView(rollbackView);
        clearHistory();
        notice = rejection == null ? "saved" : failure(rejection, "save_failed");
        publish.accept(draft.confirmed());
        QuestLineCatalog catalog = draft.confirmedCatalog();
        if (catalog != null) publishCatalog.accept(catalog);
        rebuild();
        if (rejection != null && (rejection.reason() == Reason.STALE_REVISION || rejection.status() == Status.FAILED
            || rejection.status() == Status.TREE_SAVED) && access.treeAllowed()) {
            needsRefresh = true;
            inspect(moving);
        }
        updateActions();
    }

    private String failure(Result result, String fallback) {
        if (result.reason() != null) return "rejected." + result.reason().name().toLowerCase(Locale.ROOT);
        return result.status() == Status.DENIED ? "denied" : fallback;
    }

    private void rebuild() {
        layout = new QuestLineLayout(draft.requirements(), theme, draft.order());
        view = view.clampTo(layout);
        project();
        selected.retainAll(nodes.keySet());
        previewChapters.accept(draft.chapterPreview());
    }

    private void pan(QuestLineViewport next) {
        next = next.clampTo(layout);
        if (!view.equals(next)) {
            view = next;
            project();
        }
    }

    private void project() {
        nodes = view.project(layout);
        canvas = QuestLineCanvasModel.of(layout, viewport, view.zoom(), nodes, line.completed());
    }

    private UUID hitNode(int x, int y) {
        if (!viewport.contains(x, y)) return null;
        for (var entry : nodes.entrySet()) {
            var node = entry.getValue();
            CanvasRect hit = CanvasRect.clip(viewport, node.x(), node.y(), node.right(), node.bottom());
            if (hit != null && hit.contains(x, y)) return entry.getKey();
        }
        return null;
    }

    private CanvasRect grip(QuestLineLayout.ScreenRect node) {
        return CanvasRect.clip(viewport, Math.max(node.x(), node.right() - GRIP_WIDTH), node.y(), node.right(), node.bottom());
    }

    private boolean editable() {
        return draft != null && inspection == null && moveInspection == null && saving == null && !needsRefresh
            && access.treeAllowed();
    }

    private void updateAccess() {
        boolean next = access.treeAllowed();
        if (next != allowed) {
            allowed = next;
            resetPointer();
            if (!allowed) {
                deleteImpact = null;
                confirmation = null;
                prerequisite = null;
                moveInspection = null;
            }
            updateActions();
        }
    }

    private void updateActions() {
        List<BqButton> buttons = new ArrayList<>();
        boolean editing = editable();
        if (deleteImpact != null) {
            addButtons(buttons, 0, List.of("confirm", "cancel"), List.of(editing, true));
        } else if (confirmation != null) {
            addButtons(buttons, 0, List.of("apply_batch", "cancel"), List.of(editing, true));
        } else if (prerequisite != null || moveInspection != null) {
            addButtons(buttons, 0, List.of("cancel"), List.of(true));
            if (prerequisite == PrerequisiteAction.CLEAR) {
                for (int i = 0; i < visibleParentRows(); i++) {
                    UUID parent = removableParents.get(firstParent + i);
                    CanvasRect row = buttonRow(visibleParentRows() - i);
                    buttons.add(new BqButton(parent.toString(), row, draft.title(parent), editing));
                }
            }
        } else {
            addButtons(buttons, 1, List.of("new", "copy", "delete"),
                List.of(editing, editing && selected.size() == 1, editing && !selected.isEmpty()));
            addButtons(buttons, 0, List.of("save", "cancel"), List.of(editing && draft.changed(), saving == null));
            addButtons(buttons, 2, List.of("undo", "redo"), List.of(editing && history.canUndo(),
                editing && history.canRedo()));
            if (!selected.isEmpty()) addButtons(buttons, 3, List.of("add_parent", "clear_parent"), List.of(editing, editing));
        }
        actions = new BqControls(buttons);
    }

    private void addButtons(List<BqButton> buttons, int row, List<String> ids, List<Boolean> enabled) {
        CanvasRect bounds = buttonRow(row);
        if (bounds.height() == 0 || bounds.width() == 0) return;
        for (int i = 0; i < ids.size(); i++) {
            int left = sidebar.x() + sidebar.width() * i / ids.size();
            int right = sidebar.x() + sidebar.width() * (i + 1) / ids.size();
            String id = ids.get(i);
            String prefix = id.equals("undo") || id.equals("redo") ? QuestEditHistory.LANG : LANG;
            buttons.add(new BqButton(id, new CanvasRect(left, bounds.y(), right - left, bounds.height()),
                prefix + id, enabled.get(i)));
        }
    }

    private CanvasRect buttonRow(int row) {
        int bottom = sidebar.y() + Math.max(0, sidebar.height() - row * BUTTON_HEIGHT);
        int top = Math.max(sidebar.y(), bottom - BUTTON_HEIGHT);
        return new CanvasRect(sidebar.x(), top, sidebar.width(), bottom - top);
    }

    private void drawButtons(CanvasRenderAdapter renderer, BqControls controls, int x, int y) {
        controls.move(x, y);
        for (BqButton button : controls.inPaintOrder()) {
            renderer.draw(button.canvas(theme, translate.apply(button.labelKey())), button.bounds());
        }
    }

    private String text(String key) {
        return translate.apply(LANG + key);
    }

    private String historyText(String key) {
        return translate.apply(QuestEditHistory.LANG + key);
    }

    private String format(String key, Object... arguments) {
        return String.format(Locale.ROOT, text(key), arguments);
    }

    private enum Gesture { NODE, LINK, PAN, MARQUEE, PICK }

    private enum PrerequisiteAction { ADD, CLEAR }

    private record Pointer(UUID id, Gesture mode, boolean additive, int x, int y, QuestLineViewport view) {}

    private record Confirmation(QuestTreeDraft.Step step, List<String> messages) {}

    private record ViewState(List<UUID> selection, QuestLineViewport viewport) {}

    private record UndoState(QuestTreeDraft.Checkpoint draft, ViewState view) {}
}
