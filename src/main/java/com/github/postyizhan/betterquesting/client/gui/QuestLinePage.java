package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.Tab;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** One interactive view of a quest graph and its selected quest. */
public final class QuestLinePage {
    private static final int LINE_CONTROL_HEIGHT = 14;
    static final String OVERVIEW_LABEL = "betterquesting.gui.quest_line.overview";
    static final int OVERVIEW_BUTTON_WIDTH = 64;
    private static final String RETURN_TO_CANVAS = "betterquesting.gui.quest_line.return_to_canvas";
    private final CanvasRect graphBounds;
    private final CanvasRect detailBounds;
    private final CanvasRect dialogBounds;
    private final BQTheme theme;
    private final QuestDetailPanel detail;
    private final QuestLineSource source;
    private final QuestEditAccess edits;
    private final QuestLineTabs tabs;
    private final QuestLineManagement management;
    private final QuestListPanelLayout layout;
    private final CanvasDrawTarget target;
    private final UnaryOperator<String> translate;
    private final QuestSearch search;
    private final BqControls overviewControls;
    private final BqButton overviewToggle;
    private QuestTreeEditor editor;
    private QuestLineOverview overview;
    private QuestLineDialog switchDialog;
    private QuestLineSource.Line line;
    private QuestLineLayout graphLayout;
    private QuestLineViewport view;
    private Map<UUID, QuestLineLayout.ScreenRect> nodes;
    private QuestLineCanvasModel graph;
    private QuestSearch.View displayedSearch;
    private QuestTreeSnapshot confirmedTree;
    private UUID selected;
    private boolean catalogRefresh;

    public QuestLinePage(QuestListPanelLayout layout, QuestLineSource source, QuestLineSource.Line line,
                         CanvasDrawTarget target, UnaryOperator<String> translate, QuestClaimSession claims,
                         Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance) {
        this(layout, source, line, target, translate, claims, itemAppearance, null, id -> false, Optional.empty());
    }

    public QuestLinePage(QuestListPanelLayout layout, QuestLineSource source, QuestLineSource.Line line,
                         CanvasDrawTarget target, UnaryOperator<String> translate, QuestClaimSession claims,
                         Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits,
                         Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist) {
        this(layout, source, line, source.tabs(), target, translate, claims, itemAppearance, edits, itemIds, commandAllowlist);
    }

    public QuestLinePage(QuestListPanelLayout layout, QuestLineSource source, QuestLineSource.Line line,
                         Optional<List<Tab>> chapterTabs, CanvasDrawTarget target, UnaryOperator<String> translate,
                         QuestClaimSession claims, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance,
                         QuestEditAccess edits, Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist) {
        this(layout, source, line, chapterTabs, target, translate, claims, itemAppearance, edits, itemIds,
            commandAllowlist, List::of);
    }

    public QuestLinePage(QuestListPanelLayout layout, QuestLineSource source, QuestLineSource.Line line,
                         Optional<List<Tab>> chapterTabs, CanvasDrawTarget target, UnaryOperator<String> translate,
                         QuestClaimSession claims, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance,
                         QuestEditAccess edits, Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist,
                         Supplier<List<ResourceKey>> lineIcons) {
        this(layout, source, line, chapterTabs, target, translate, claims, itemAppearance, edits, itemIds,
            commandAllowlist, lineIcons, null, null);
    }

    public QuestLinePage(QuestListPanelLayout layout, QuestLineSource source, QuestLineSource.Line line,
                         Optional<List<Tab>> chapterTabs, CanvasDrawTarget target, UnaryOperator<String> translate,
                         QuestClaimSession claims, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance,
                         QuestEditAccess edits, Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist,
                         Supplier<List<ResourceKey>> lineIcons, QuestBookmarks.Profile bookmarks, QuestSearch search) {
        this.source = source;
        this.edits = edits;
        this.layout = layout;
        this.target = target;
        this.translate = translate;
        this.search = search;
        theme = layout.theme();
        CanvasRect content = layout.contentBounds();
        int height = Math.min(LINE_CONTROL_HEIGHT, content.height() / 4);
        int tabHeight = chapterTabs.isPresent() ? height : 0;
        int toolbarHeight = tabHeight > 0 && edits != null ? height : 0;
        int header = tabHeight + toolbarHeight;
        var panes = layout.questLinePanes(header);
        graphBounds = panes.graph();
        detailBounds = panes.detail();
        dialogBounds = new CanvasRect(content.x(), content.y() + header, content.width(), content.height() - header);
        CanvasRect titleBar = layout.titleBounds();
        int editWidth = edits == null ? 0 : Math.min(QuestTreeEditor.OPEN_BUTTON_WIDTH, titleBar.width() / 2);
        overviewToggle = new BqButton("overview",
            QuestListPanelLayout.titleButtonBounds(titleBar, editWidth, OVERVIEW_BUTTON_WIDTH), OVERVIEW_LABEL, true);
        overviewControls = new BqControls(List.of(overviewToggle));
        tabs = chapterTabs.map(available -> {
            var row = new QuestLineTabs(new CanvasRect(content.x(), content.y(), content.width(), tabHeight),
                theme, target, translate, itemAppearance);
            row.replace(available, line.id());
            return row;
        }).orElse(null);
        management = toolbarHeight == 0 ? null : new QuestLineManagement(
            new CanvasRect(content.x(), content.y() + tabHeight, content.width(), toolbarHeight),
            dialogBounds, theme, target, translate, edits, this::catalogPublished, itemAppearance, lineIcons);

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

            @Override
            public Optional<List<QuestObjective>> objectives(UUID id) {
                return source.objectives(id);
            }

            @Override
            public Optional<Map<UUID, BookmarkTarget>> bookmarkTargets(List<QuestBookmarks.Entry> entries) {
                return source.bookmarkTargets(entries);
            }
        };
        detail = new QuestDetailPanel(detailBounds, content, theme, details, target, translate, claims, itemAppearance,
            edits, itemIds, commandAllowlist, bookmarks);
        displayLine(line);
    }

    public void update() {
        if (search != null && search.view().active()) {
            search.tick();
            if (displayedSearch != search.view()) rebuildGraph();
        }
        if (editor != null) editor.update();
        detail.update();
        if (overview != null && !canShowOverview()) leaveOverview(null);
        if (catalogRefresh && management != null && !editing() && !management.busy()) {
            catalogRefresh = false;
            management.refreshAfterTree();
        }
    }

    public CanvasModel title() {
        return layout.title(translate.apply(line.name()));
    }

    public void draw(CanvasRenderAdapter renderer, int mouseX, int mouseY) {
        RewardChoiceDialog choices = choiceDialog();
        if (overview != null) {
            overview.draw(renderer, treeEditing() ? line.completed() : completed());
        } else if (treeEditing()) {
            editor.draw(renderer, mouseX, mouseY);
        } else {
            renderer.drawQuestLine(graph);
            boolean onlyEmptyNotice = nodes.isEmpty() && tabs == null && edits == null;
            if (onlyEmptyNotice) {
                renderer.draw(layout.contentMessage(translate.apply(QuestLineOverview.EMPTY)), dialogBounds);
            } else if (nodes.isEmpty() && graphBounds.width() > theme.padding() && graphBounds.height() > theme.padding()) {
                var message = CanvasModel.builder().addText(graphBounds.x() + theme.padding(),
                    graphBounds.y() + theme.padding(), QuestListCanvasModel.line(translate.apply(QuestLineOverview.EMPTY)),
                    theme.titleText()).build();
                renderer.draw(message, graphBounds);
            }
            if (selected != null) {
                renderer.draw(QuestLineCanvasModel.selectionOutline(nodes.get(selected), graphBounds, theme));
            }
            if (!onlyEmptyNotice) detail.draw(renderer, mouseX, mouseY);
            if (editor != null && choices == null && !detail.modal() && !managing()) editor.drawOpen(renderer, mouseX, mouseY);
        }
        if (tabs != null) tabs.draw(renderer, mouseX, mouseY, managing() && management.canMove(),
            treeEditing() && editor.movingSelection() && tabs.destinationAt(mouseX, mouseY) != null);
        if (management != null && overview == null) {
            management.draw(renderer, mouseX, mouseY, line.id(), !treeEditing() && !detail.modal());
        }
        if (canShowOverview() && choices == null) {
            overviewControls.move(mouseX, mouseY);
            String key = overview == null ? OVERVIEW_LABEL : RETURN_TO_CANVAS;
            renderer.draw(overviewToggle.canvas(theme, translate.apply(key)), overviewToggle.bounds());
        }
        if (switchDialog != null) switchDialog.draw(renderer, mouseX, mouseY, true);
        if (choices != null) choices.draw(renderer, mouseX, mouseY);
    }

    public boolean press(int x, int y) {
        return press(x, y, false, false);
    }

    public boolean press(int x, int y, boolean control, boolean shift) {
        RewardChoiceDialog choices = choiceDialog();
        if (choices != null) {
            choices.press(x, y);
            return true;
        }
        if (switchDialog != null) {
            switchDialog.press(x, y);
            return true;
        }
        if (treeEditing() && editor.modal()) {
            editor.press(x, y, control, shift);
            return true;
        }
        if (tabs != null && (management == null || !management.pickingIcon()) && tabs.press(x, y)) {
            detail.blurEditInput();
            if (management != null) management.blurFields();
            return true;
        }
        if (canShowOverview() && overviewControls.press(x, y)) return true;
        if (overview != null) return overview.press(x, y);
        if (management != null && (management.press(x, y, line.id(), !treeEditing() && !detail.modal()) || managing())) {
            return true;
        }
        if (treeEditing()) {
            editor.press(x, y, control, shift);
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
                select(id.equals(selected) ? null : id);
                return true;
            }
        }
        return false;
    }

    /** Selects a node and brings it into the same viewport used for pointer selection. */
    public boolean focus(UUID id) {
        var node = nodes.get(id);
        if (node == null) return false;
        if (node.x() < graphBounds.x() || node.y() < graphBounds.y()
            || node.right() > graphBounds.x() + graphBounds.width() || node.bottom() > graphBounds.y() + graphBounds.height()) {
            view = view.centerOn(graphLayout.contentNodes().get(id));
            project();
        }
        select(id);
        return true;
    }

    public void showOverview() {
        if (overview != null || !canShowOverview()) return;
        resetPointer();
        overview = treeEditing() ? editor.overview(dialogBounds)
            : new QuestLineOverview(graphLayout, dialogBounds, view, selected == null ? Set.of() : Set.of(selected),
                detail.selectedTitle(), translate.apply(QuestLineOverview.EMPTY));
    }

    private boolean canShowOverview() {
        return switchDialog == null && !managing() && !detail.modal() && (!treeEditing() || editor.canShowOverview());
    }

    private void leaveOverview(UUID id) {
        var next = overview.viewFor(id);
        overview = null;
        if (!canShowOverview()) return;
        if (treeEditing()) {
            editor.leaveOverview(next, id);
        } else {
            view = next;
            project();
            if (id != null) select(id);
        }
    }

    private void select(UUID id) {
        selected = id;
        detail.select(id, line);
    }

    public boolean editing() {
        return choiceDialog() != null || switchDialog != null || managing() || treeEditing() || detail.modal();
    }

    public void keyTyped(QuestEditInput input, Optional<QuestEditInput.Clipboard> clipboard) {
        RewardChoiceDialog choices = choiceDialog();
        if (choices != null) {
            choices.keyTyped(input);
        } else if (switchDialog != null) {
            switchDialog.keyTyped(input, clipboard);
        } else if (managing()) {
            management.keyTyped(input, clipboard);
        } else if (overview != null) {
            if (input.key() == QuestEditInput.Key.ESCAPE) leaveOverview(null);
        } else if (treeEditing()) {
            editor.keyTyped(input);
        } else {
            detail.keyTyped(input, clipboard);
        }
    }

    public boolean release(int x, int y) {
        RewardChoiceDialog choices = choiceDialog();
        if (choices != null) {
            choices.release(x, y);
            return true;
        }
        if (switchDialog != null) {
            switchDialog.release(x, y);
            return true;
        }
        if (treeEditing() && editor.modal()) {
            editor.release(x, y, null);
            return true;
        }
        if (tabs != null && tabs.captured()) {
            var action = tabs.release(x, y, managing() && management.canMove());
            if (action != null) {
                if (action.index() >= 0) management.move(action.id(), action.index());
                else requestSwitch(action.id());
            }
            return true;
        }
        if (overviewControls.release(x, y).isPresent() && canShowOverview()) {
            if (overview == null) showOverview();
            else leaveOverview(null);
            return true;
        }
        if (overview != null) {
            if (!overview.captured()) return false;
            UUID id = overview.release(x, y);
            if (id != null) leaveOverview(id);
            return true;
        }
        if (management != null && (management.release(x, y, line.id()) || managing())) return true;
        if (treeEditing()) {
            editor.release(x, y, tabs == null ? null : tabs.destinationAt(x, y));
            return true;
        }
        if (!detail.modal() && editor != null && editor.releaseOpen(x, y)) return true;
        return detail.release(x, y);
    }

    public void move(int x, int y) {
        if (switchDialog != null || choiceDialog() != null) return;
        if (tabs != null) tabs.move(x, y);
        if (managing() || (tabs != null && tabs.captured())) return;
        if (overview != null) {
            overview.move(x, y);
            return;
        }
        if (editor != null) editor.move(x, y);
        detail.move(x, y);
    }

    public void resetPointer() {
        overviewControls.resetPointer();
        if (overview != null) overview.resetPointer();
        if (switchDialog != null) switchDialog.resetPointer();
        if (tabs != null) tabs.resetPointer();
        if (management != null) management.resetPointer();
        if (editor != null) editor.resetPointer();
        detail.resetPointer();
    }

    public boolean scroll(int x, int y, int delta) {
        RewardChoiceDialog choices = choiceDialog();
        if (choices != null) {
            choices.scroll(x, y, delta);
            return true;
        }
        if (switchDialog != null) return true;
        if (treeEditing() && editor.modal()) {
            editor.scroll(x, y, delta);
            return true;
        }
        if (management != null && management.pickingIcon()) {
            management.scroll(x, y, delta);
            return true;
        }
        if ((tabs != null && tabs.scroll(x, y, delta)) || managing()) return true;
        if (overview != null) return overview.scroll(x, y, delta);
        return treeEditing() ? editor.scroll(x, y, delta) : detail.scroll(x, y, delta);
    }

    private RewardChoiceDialog choiceDialog() {
        return detail.choiceDialog(overview == null && switchDialog == null && !managing() && !treeEditing());
    }

    public boolean treeEditing() {
        return editor != null && editor.active();
    }

    private boolean managing() {
        return management != null && (management.open() || management.busy());
    }

    private void requestSwitch(UUID id) {
        if (id.equals(line.id()) || (editor != null && editor.saving()) || detail.saving()
            || (management != null && management.busy())) return;
        if ((editor != null && editor.hasDraft()) || detail.hasDraft() || (management != null && management.hasDraft())) {
            switchDialog = new QuestLineDialog(dialogBounds, theme, target, translate,
                QuestLineManagement.LANG + "discard_confirm", List.of(), QuestLineManagement.LANG + "discard",
                () -> true, () -> {
                    switchDialog = null;
                    switchTo(id);
                }, () -> switchDialog = null);
        } else {
            switchTo(id);
        }
    }

    private void switchTo(UUID id) {
        source.load(id).ifPresent(next -> {
            if (management != null) management.discardForm();
            displayLine(next);
            tabs.select(id);
        });
    }

    private void catalogPublished(QuestLineCatalog catalog, UUID preferred) {
        UUID id = preferred != null ? preferred : line.id();
        QuestLineSource.Line next = source.load(id).or(source::load)
            .orElseGet(() -> new QuestLineSource.Line(QuestLineSource.ALL_QUESTS_TITLE, Map.of(), Set.of()));
        boolean sameLine = Objects.equals(line.id(), next.id());
        UUID keep = sameLine && !management.open() ? selected : null;
        displayLine(next);
        if (keep != null) focus(keep);
        tabs.replace(catalog.chapters().stream().map(chapter ->
                new Tab(chapter.id(), chapter.name(), chapter.members().size(), chapter.iconId()))
            .toList(), next.id());
    }

    private void displayLine(QuestLineSource.Line next) {
        if (editor != null) editor.discard();
        line = next;
        confirmedTree = null;
        setLine(next);
        select(null);
        if (edits == null) return;
        editor = new QuestTreeEditor(graphBounds, detailBounds, layout.titleBounds(), theme, target, translate,
            edits, next, this::treePublished, this::movePublished, counts -> {
                if (tabs != null) tabs.previewCounts(counts);
            });
        edits.lastTree(next.id()).filter(tree -> edits.lastLineCatalog()
            .map(catalog -> tree.revision() >= catalog.revision()).orElse(true))
            .ifPresent(tree -> showConfirmed(next, tree));
    }

    private void treePublished(QuestTreeSnapshot tree) {
        edits.rememberTree(tree);
        if (tabs != null && confirmedTree != null && confirmedTree.revision() < tree.revision()) {
            tabs.changeCount(line.id(), tree.order().size() - confirmedTree.order().size());
            catalogRefresh = true;
        }
        showConfirmed(line, tree);
    }

    private void movePublished(QuestLineCatalog catalog) {
        edits.rememberLineCatalog(catalog);
        catalogRefresh = false;
        tabs.replace(catalog.chapters().stream().map(chapter ->
            new Tab(chapter.id(), chapter.name(), chapter.members().size(), chapter.iconId())).toList(), line.id());
    }

    private void setLine(QuestLineSource.Line line) {
        overview = null;
        overviewControls.resetPointer();
        graphLayout = new QuestLineLayout(line.requirements(), theme, line.order());
        view = new QuestLineViewport(graphBounds);
        project();
    }

    private void project() {
        nodes = view.project(graphLayout);
        rebuildGraph();
    }

    private Set<UUID> completed() {
        return displayedSearch != null && displayedSearch.active() ? displayedSearch.completed() : line.completed();
    }

    private void rebuildGraph() {
        displayedSearch = search == null ? null : search.view();
        Set<UUID> matches = displayedSearch != null && displayedSearch.active() ? displayedSearch.matches() : null;
        graph = QuestLineCanvasModel.of(graphLayout, graphBounds, view.zoom(), nodes, completed(), matches);
    }

    private void showConfirmed(QuestLineSource.Line line, QuestTreeSnapshot tree) {
        confirmedTree = tree;
        Map<UUID, List<UUID>> requirements = new LinkedHashMap<>();
        for (UUID id : tree.order()) requirements.put(id, List.copyOf(tree.quests().get(id).parents().keySet()));
        setLine(new QuestLineSource.Line(line.name(), requirements, line.completed(), line.id(), tree.order()));
        if (selected != null && !focus(selected)) select(null);
    }
}
