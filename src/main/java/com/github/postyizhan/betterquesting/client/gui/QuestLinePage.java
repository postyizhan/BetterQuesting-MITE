package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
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
    private final Map<UUID, QuestLineLayout.ScreenRect> nodes;
    private final QuestLineCanvasModel graph;
    private final QuestDetailPanel detail;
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
        graphBounds = panes.graph();
        theme = layout.theme();
        QuestLineLayout questLayout = new QuestLineLayout(line.requirements(), theme);
        nodes = questLayout.project(graphBounds, 1, 0, 0);
        graph = QuestLineCanvasModel.of(questLayout, graphBounds, 1, nodes, line.completed());
        detail = new QuestDetailPanel(panes.detail(), theme, source, target, translate, claims, itemAppearance, edits,
            itemIds, commandAllowlist);
    }

    public void update() {
        detail.update();
    }

    public void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        renderer.drawQuestLine(graph);
        if (selected != null) {
            renderer.draw(QuestLineCanvasModel.selectionOutline(nodes.get(selected), graphBounds, theme));
        }
        detail.draw(renderer, mouseX, mouseY);
    }

    public boolean press(int x, int y) {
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
        return detail.modal();
    }

    public void keyTyped(QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        detail.keyTyped(input, clipboard);
    }

    public boolean release(int x, int y) {
        return detail.release(x, y);
    }

    public void move(int x, int y) {
        detail.move(x, y);
    }

    public void resetPointer() {
        detail.resetPointer();
    }

    public boolean scroll(int x, int y, int delta) {
        return detail.scroll(x, y, delta);
    }
}
