package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** One interactive view of a quest graph and its selected quest. */
public final class QuestLinePage {
    private final CanvasRect graphBounds;
    private final BQTheme theme;
    private final QuestDetailPanel detail;
    private final QuestTreeEditor editor;
    private final QuestListPanelLayout layout;
    private final UnaryOperator<String> translate;
    private Map<UUID, QuestLineLayout.ScreenRect> nodes;
    private QuestLineCanvasModel graph;
    private QuestTreeSnapshot confirmedTree;
    private UUID selected;

    public QuestLinePage(QuestListPanelLayout layout, QuestLineSource source, QuestLineSource.Line line,
                         CanvasDrawTarget target, UnaryOperator<String> translate, QuestClaimSession claims,
                         Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance) {
        this(layout, source, line, target, translate, claims, itemAppearance, null, id -> false, Optional.empty());
    }

    public QuestLinePage(QuestListPanelLayout layout, QuestLineSource source, QuestLineSource.Line line,
                         CanvasDrawTarget target, UnaryOperator<String> translate, QuestClaimSession claims,
                         Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits,
                         Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist) {
        var panes = layout.questLinePanes();
        this.layout = layout;
        this.translate = translate;
        graphBounds = panes.graph();
        theme = layout.theme();
        setLine(line);
        QuestLineSource details = new QuestLineSource() {
            @Override
            public Optional<Line> load() {
                return source.load();
            }

            @Override
            public Optional<QuestDetail> detail(UUID id) {
                var current = source.detail(id);
                var node = confirmedTree == null ? null : confirmedTree.quests().get(id);
                if (node == null) return current;
                var parents = node.parents().keySet().stream().sorted().toList();
                return Optional.of(current.map(value -> value.withPrerequisites(parents))
                    .orElseGet(() -> new QuestDetail(node.title(), "", parents, List.of(), List.of())));
            }
        };
        detail = new QuestDetailPanel(panes.detail(), theme, details, target, translate, claims, itemAppearance,
            edits, itemIds, commandAllowlist);
        editor = edits == null ? null : new QuestTreeEditor(graphBounds, panes.detail(), layout.titleBounds(), theme, target, translate,
            edits, line, tree -> {
                edits.rememberTree(tree);
                showConfirmed(line, tree);
            });
        if (edits != null) edits.lastTree(line.id()).ifPresent(tree -> showConfirmed(line, tree));
    }

    public void update() {
        if (editor != null) editor.update();
        detail.update();
    }

    public void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        if (treeEditing()) {
            editor.draw(renderer, mouseX, mouseY);
            return;
        }
        renderer.drawQuestLine(graph);
        if (nodes.isEmpty()) {
            renderer.draw(layout.contentMessage(translate.apply("betterquesting.gui.quest_line.empty")), graphBounds);
        }
        if (selected != null) {
            renderer.draw(QuestLineCanvasModel.selectionOutline(nodes.get(selected), graphBounds, theme));
        }
        detail.draw(renderer, mouseX, mouseY);
        if (editor != null && !detail.modal()) editor.drawOpen(renderer, mouseX, mouseY);
    }

    public boolean press(int x, int y) {
        if (treeEditing()) {
            editor.press(x, y);
            return true;
        }
        if (!detail.modal() && editor != null && editor.pressOpen(x, y)) return true;
        if (detail.press(x, y) || detail.modal()) {
            return true;
        }
        if (!graphBounds.contains(x, y)) {
            return false;
        }
        for (var entry : nodes.entrySet()) {
            var node = entry.getValue();
            CanvasRect hit = CanvasRect.clip(graphBounds, node.x(), node.y(), node.right(), node.bottom());
            if (hit != null && hit.contains(x, y)) {
                UUID id = entry.getKey();
                selected = id.equals(selected) ? null : id;
                detail.select(selected);
                return true;
            }
        }
        return false;
    }

    public boolean editing() {
        return treeEditing() || detail.modal();
    }

    public void keyTyped(QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        if (treeEditing()) {
            if (input.key() == QuestEditInput.Key.ESCAPE) editor.cancel();
        } else {
            detail.keyTyped(input, clipboard);
        }
    }

    public boolean release(int x, int y) {
        if (treeEditing()) {
            editor.release(x, y);
            return true;
        }
        if (!detail.modal() && editor != null && editor.releaseOpen(x, y)) return true;
        return detail.release(x, y);
    }

    public void move(int x, int y) {
        if (editor != null) editor.move(x, y);
        detail.move(x, y);
    }

    public void resetPointer() {
        if (editor != null) editor.resetPointer();
        detail.resetPointer();
    }

    public boolean scroll(int x, int y, int delta) {
        return treeEditing() ? editor.scroll(x, y, delta) : detail.scroll(x, y, delta);
    }

    private boolean treeEditing() {
        return editor != null && editor.active();
    }

    private void setLine(QuestLineSource.Line line) {
        QuestLineLayout questLayout = new QuestLineLayout(line.requirements(), theme, line.order());
        nodes = questLayout.project(graphBounds, 1, 0, 0);
        graph = QuestLineCanvasModel.of(questLayout, graphBounds, 1, nodes, line.completed());
    }

    private void showConfirmed(QuestLineSource.Line line, QuestTreeSnapshot tree) {
        confirmedTree = tree;
        Map<UUID, List<UUID>> requirements = new LinkedHashMap<>();
        for (UUID id : tree.order()) requirements.put(id, List.copyOf(tree.quests().get(id).parents().keySet()));
        setLine(new QuestLineSource.Line(line.name(), requirements, line.completed(), line.id(), tree.order()));
        if (selected != null) {
            if (!nodes.containsKey(selected)) selected = null;
            detail.select(selected);
        }
    }
}
