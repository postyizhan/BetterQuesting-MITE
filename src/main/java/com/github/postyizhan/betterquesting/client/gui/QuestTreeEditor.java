package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Result;
import com.github.postyizhan.betterquesting.network.quest.QuestEditReply.Status;
import com.github.postyizhan.betterquesting.network.quest.QuestEditRequest;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.questing.edit.QuestEditTransaction.Reason;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** The quest-line page's structural editing mode. */
final class QuestTreeEditor {
    private static final String LANG = "betterquesting.gui.quest_tree.";
    private static final int BUTTON_HEIGHT = 14;
    private static final int GRIP_WIDTH = 5;

    private final CanvasRect viewport;
    private final CanvasRect sidebar;
    private final BQTheme theme;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final QuestEditAccess access;
    private final QuestLineSource.Line line;
    private final Consumer<QuestTreeSnapshot> publish;
    private final BqControls openControls;
    private BqControls actions = new BqControls(List.of());
    private BqControls nodeControls = new BqControls(List.of());
    private QuestTreeDraft draft;
    private QuestLineLayout layout;
    private QuestLineCanvasModel canvas;
    private Map<UUID, QuestLineLayout.ScreenRect> nodes = Map.of();
    private UUID selected;
    private List<UUID> deleteImpact;
    private Pointer pointer;
    private boolean dragged;
    private int panX;
    private int panY;
    private int maxPanX;
    private int maxPanY;
    private Object inspection;
    private ArrayDeque<QuestTreeDraft.Step> saving;
    private boolean sent;
    private boolean draining;
    private boolean active;
    private boolean needsRefresh;
    private boolean allowed;
    private String notice;

    QuestTreeEditor(CanvasRect viewport, CanvasRect sidebar, CanvasRect titleBar, BQTheme theme, CanvasDrawTarget target,
                    UnaryOperator<String> translate, QuestEditAccess access, QuestLineSource.Line line,
                    Consumer<QuestTreeSnapshot> publish) {
        this.viewport = viewport;
        this.sidebar = sidebar;
        this.theme = theme;
        this.target = target;
        this.translate = translate;
        this.access = access;
        this.line = line;
        this.publish = publish;
        int width = Math.min(80, titleBar.width() / 2);
        CanvasRect open = new CanvasRect(titleBar.x() + titleBar.width() - width, titleBar.y(), width, titleBar.height());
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
            if (selected != null) {
                renderer.draw(QuestLineCanvasModel.selectionOutline(nodes.get(selected), viewport, theme));
            }
            drawDrag(renderer, x, y);
        }
        drawSidebar(renderer);
        drawButtons(renderer, actions, x, y);
    }

    private void drawDrag(CanvasRenderAdapter renderer, int x, int y) {
        if (pointer == null || pointer.id() == null || !dragged || !viewport.contains(x, y)) return;
        var from = nodes.get(pointer.id());
        if (pointer.link()) {
            renderer.draw(QuestLineCanvasModel.connectionPreview(from, x, y, viewport, theme));
        } else {
            UUID hover = hitNode(x, y);
            if (draft.canSort() && hover != null && nodes.get(hover).x() == from.x()) {
                renderer.draw(QuestLineCanvasModel.selectionOutline(nodes.get(hover), viewport, theme));
            }
        }
    }

    private void drawSidebar(CanvasRenderAdapter renderer) {
        if (sidebar.width() == 0 || sidebar.height() == 0) return;
        int height = Math.max(0, sidebar.height() - Math.min(sidebar.height(),
            deleteImpact == null ? 2 * BUTTON_HEIGHT : BUTTON_HEIGHT));
        CanvasRect body = new CanvasRect(sidebar.x(), sidebar.y(), sidebar.width(), height);
        List<String> lines = new ArrayList<>();
        if (deleteImpact != null) {
            lines.add(String.format(Locale.ROOT, text("delete_count"), deleteImpact.size()));
        } else if (saving != null) {
            lines.add(text("saving"));
        } else if (notice != null) {
            lines.add(text(notice));
        } else if (inspection != null) {
            lines.add(text("loading"));
        }
        if (selected != null) lines.add(translate.apply(draft.title(selected)));
        if (deleteImpact == null && draft != null && saving == null) lines.add(text("drag_help"));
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
        Object request = new Object();
        inspection = request;
        updateActions();
        access.inspectTree(line.id(), result -> {
            if (inspection != request) return;
            inspection = null;
            if (result.status() == Status.TREE_READY && Objects.equals(line.id(), result.tree().lineId())) {
                needsRefresh = false;
                draft = new QuestTreeDraft(result.tree());
                publish.accept(result.tree());
                rebuild();
            } else if (notice == null) {
                notice = failure(result, "open_failed");
            }
            updateActions();
        });
    }

    void press(int x, int y) {
        updateAccess();
        if (actions.press(x, y) || !editable() || deleteImpact != null || !viewport.contains(x, y)) return;
        UUID id = nodeControls.press(x, y) ? hitNode(x, y) : null;
        CanvasRect grip = id == null ? null : grip(nodes.get(id));
        pointer = new Pointer(id, grip != null && grip.contains(x, y), x, y, panX, panY);
        dragged = false;
        if (id != null) {
            selected = id;
            updateActions();
        }
    }

    void release(int x, int y) {
        updateAccess();
        String action = actions.release(x, y).orElse("");
        if (!action.isEmpty()) {
            switch (action) {
                case "cancel" -> cancel();
                case "save" -> save();
                case "new" -> create(null);
                case "copy" -> create(selected);
                case "delete" -> {
                    deleteImpact = draft.affectedByDelete(selected);
                    updateActions();
                }
                case "confirm" -> delete();
                default -> throw new IllegalStateException("Unknown quest tree button " + action);
            }
            return;
        }
        Pointer released = pointer;
        if (released == null) return;
        move(x, y);
        pointer = null;
        UUID targetId = hitNode(x, y);
        nodeControls.release(x, y);
        if (!editable() || !dragged || released.id() == null || targetId == null) return;
        if (released.link()) {
            notice = switch (draft.link(released.id(), targetId)) {
                case ADDED -> null;
                case ALREADY_PRESENT -> "duplicate";
                case SELF -> "self_link";
                case CYCLE -> "cycle";
            };
        } else if (!released.id().equals(targetId) && nodes.get(released.id()).x() == nodes.get(targetId).x()) {
            if (draft.canSort()) {
                draft.reorder(released.id(), targetId);
                notice = null;
            } else {
                notice = "sort_needs_line";
            }
        } else {
            return;
        }
        rebuild();
        updateActions();
    }

    void move(int x, int y) {
        if (!active) {
            openControls.move(x, y);
            return;
        }
        actions.move(x, y);
        nodeControls.move(x, y);
        if (pointer != null) {
            dragged |= x != pointer.x() || y != pointer.y();
            if (dragged && pointer.id() == null) {
                pan(pointer.panX() + x - pointer.x(), pointer.panY() + y - pointer.y());
            }
        }
    }

    boolean scroll(int x, int y, int delta) {
        if (!active || !viewport.contains(x, y)) return false;
        if (layout != null && pointer == null) pan(panX, panY - delta);
        return true;
    }

    void resetPointer() {
        pointer = null;
        openControls.resetPointer();
        actions.resetPointer();
        nodeControls.resetPointer();
    }

    void cancel() {
        if (saving != null) return;
        if (deleteImpact != null) {
            deleteImpact = null;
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
        nodeControls = new BqControls(List.of());
        selected = null;
        needsRefresh = false;
        panX = panY = 0;
        resetPointer();
    }

    private void create(UUID source) {
        selected = draft.create(source);
        notice = null;
        rebuild();
        var node = nodes.get(selected);
        if (node.y() < viewport.y()) pan(panX, panY + (int) (viewport.y() - node.y()));
        else if (node.bottom() > viewport.y() + viewport.height()) {
            pan(panX, panY + (int) (viewport.y() + viewport.height() - node.bottom()));
        }
        updateActions();
    }

    private void delete() {
        draft.delete(selected);
        selected = null;
        deleteImpact = null;
        notice = null;
        rebuild();
        updateActions();
    }

    private void save() {
        List<QuestTreeDraft.Step> steps = draft.plan();
        if (steps.isEmpty()) return;
        if (steps.stream().anyMatch(step -> !QuestEditRequest.fitsTreePayload(step.payload()))) {
            notice = "too_large";
            return;
        }
        saving = new ArrayDeque<>(steps);
        resetPointer();
        updateActions();
        sendNext();
    }

    private void finishSave(Result rejection) {
        saving = null;
        if (rejection != null) {
            draft.restoreConfirmed();
            notice = failure(rejection, "save_failed");
        } else {
            draft.restoreConfirmed();
            notice = "saved";
        }
        publish.accept(draft.confirmed());
        rebuild();
        if (rejection != null && (rejection.reason() == Reason.STALE_REVISION || rejection.status() == Status.FAILED
            || rejection.status() == Status.TREE_SAVED) && access.treeAllowed()) {
            needsRefresh = true;
            inspect();
        }
        updateActions();
    }

    private String failure(Result result, String fallback) {
        if (result.reason() != null) return "rejected." + result.reason().name().toLowerCase(Locale.ROOT);
        return result.status() == Status.DENIED ? "denied" : fallback;
    }

    private void rebuild() {
        layout = new QuestLineLayout(draft.requirements(), theme, draft.order());
        // Compute the pan limits from the unscrolled graph before clipping any node.
        maxPanX = maxPanY = 0;
        for (var node : layout.project(viewport, 1, 0, 0).values()) {
            maxPanX = Math.max(maxPanX, (int) node.right() + theme.padding() - viewport.x() - viewport.width());
            maxPanY = Math.max(maxPanY, (int) node.bottom() + theme.padding() - viewport.y() - viewport.height());
        }
        panX = Math.max(-maxPanX, panX);
        panY = Math.max(-maxPanY, panY);
        project();
        if (selected != null && !nodes.containsKey(selected)) selected = null;
    }

    private void pan(int x, int y) {
        int nextX = Math.max(-maxPanX, Math.min(0, x));
        int nextY = Math.max(-maxPanY, Math.min(0, y));
        if (nextX != panX || nextY != panY) {
            panX = nextX;
            panY = nextY;
            project();
        }
    }

    private void project() {
        nodes = layout.project(viewport, 1, panX, panY);
        canvas = QuestLineCanvasModel.of(layout, viewport, 1, nodes, line.completed());
        List<BqButton> buttons = new ArrayList<>();
        nodes.forEach((id, node) -> {
            CanvasRect hit = CanvasRect.clip(viewport, node.x(), node.y(), node.right(), node.bottom());
            if (hit != null) buttons.add(new BqButton(id.toString(), hit, "", true));
        });
        nodeControls = new BqControls(buttons);
    }

    private UUID hitNode(int x, int y) {
        return nodeControls.hitTest(x, y).map(UUID::fromString).orElse(null);
    }

    private CanvasRect grip(QuestLineLayout.ScreenRect node) {
        return CanvasRect.clip(viewport, Math.max(node.x(), node.right() - GRIP_WIDTH), node.y(), node.right(), node.bottom());
    }

    private boolean editable() {
        return draft != null && inspection == null && saving == null && !needsRefresh && access.treeAllowed();
    }

    private void updateAccess() {
        boolean next = access.treeAllowed();
        if (next != allowed) {
            allowed = next;
            resetPointer();
            if (!allowed) deleteImpact = null;
            updateActions();
        }
    }

    private void updateActions() {
        List<BqButton> buttons = new ArrayList<>();
        boolean editing = editable();
        if (deleteImpact != null) {
            addButtons(buttons, 0, List.of("confirm", "cancel"), List.of(editing, true));
        } else {
            addButtons(buttons, 1, List.of("new", "copy", "delete"),
                List.of(editing, editing && selected != null, editing && selected != null));
            addButtons(buttons, 0, List.of("save", "cancel"), List.of(editing && draft.changed(), saving == null));
        }
        actions = new BqControls(buttons);
    }

    private void addButtons(List<BqButton> buttons, int row, List<String> ids, List<Boolean> enabled) {
        int bottom = sidebar.y() + Math.max(0, sidebar.height() - row * BUTTON_HEIGHT);
        int top = Math.max(sidebar.y(), bottom - BUTTON_HEIGHT);
        if (top == bottom || sidebar.width() == 0) return;
        for (int i = 0; i < ids.size(); i++) {
            int left = sidebar.x() + sidebar.width() * i / ids.size();
            int right = sidebar.x() + sidebar.width() * (i + 1) / ids.size();
            String id = ids.get(i);
            buttons.add(new BqButton(id, new CanvasRect(left, top, right - left, bottom - top),
                LANG + id, enabled.get(i)));
        }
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

    private record Pointer(UUID id, boolean link, int x, int y, int panX, int panY) {}
}
