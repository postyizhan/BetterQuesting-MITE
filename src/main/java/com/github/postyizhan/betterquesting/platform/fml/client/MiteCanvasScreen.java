package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.BqButton;
import com.github.postyizhan.betterquesting.client.gui.BqControls;
import com.github.postyizhan.betterquesting.client.gui.CanvasAdapterListener;
import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasPanelChrome;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.GuiScreenCanvasAdapter;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotView;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import com.github.postyizhan.betterquesting.client.gui.QuestBookmarks;
import com.github.postyizhan.betterquesting.client.gui.QuestBookmarksPage;
import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession;
import com.github.postyizhan.betterquesting.client.gui.QuestEditAccess;
import com.github.postyizhan.betterquesting.client.gui.QuestEditInput;
import com.github.postyizhan.betterquesting.client.gui.QuestLineCanvasModel;
import com.github.postyizhan.betterquesting.client.gui.QuestLineLayout;
import com.github.postyizhan.betterquesting.client.gui.QuestLinePage;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListCanvasModel;
import com.github.postyizhan.betterquesting.client.gui.QuestListKeyInput;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.QuestListQueryState;
import com.github.postyizhan.betterquesting.client.gui.QuestSearch;
import com.github.postyizhan.betterquesting.client.gui.QuestSearchPage;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.platform.fml.MiteRewardCommands;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.I18n;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Production MITE bridge for quest canvas screens.
 *
 * <p>The inherited draw callback paints the
 * controller's published list projection or the prepared quest-line fills. Screen-space controls
 * paint over that content and take primary clicks before the inherited input path.</p>
 */
public final class MiteCanvasScreen extends GuiScreenCanvasAdapter {
    /**
     * Content units moved per wheel notch: three list lines (30 content units), slightly less than
     * one quest block ({@code 3 * LINE_HEIGHT + QUEST_SPACING = 34}). The wheel delta is not
     * normalized by the absolute value of the event.
     */
    public static final double CONTENT_UNITS_PER_WHEEL_NOTCH = 3 * QuestListCanvasModel.LINE_HEIGHT;

    private static final int PRIMARY_BUTTON = 0;
    static final String QUEST_LINE_TITLE = "betterquesting.gui.quest_line.title";
    static final String QUEST_LINE_EMPTY = "betterquesting.gui.quest_line.empty";
    static final String QUEST_LINE_ERROR = "betterquesting.gui.quest_line.error";

    private final CanvasRenderAdapter renderer;
    private final CanvasModel chrome;
    private Panel panel;
    private final SlotPanel slotPanel;
    private final QuestLinePage questLine;
    private final QuestBookmarksPage bookmarks;
    private final QuestSearchPage questSearch;

    private record Panel(
        QuestListPanelLayout layout, BqControls controls, UnaryOperator<String> translate, Consumer<String> action
    ) {
    }

    /**
     * The search session typed keys edit, or {@code null} when this screen takes no text input.
     * Only ever read and written on the client main thread, from {@link #keyTyped}; it is not
     * {@code final} because every accepted key installs the next session.
     */
    private QuestListQueryState queryState;

    /** Creates a screen backed by the real MITE draw target. */
    public MiteCanvasScreen(CanvasModel model, PanelInteractionController controller) {
        this(model, controller, new MiteCanvasDrawTarget(), null, null);
    }

    /** Creates a screen that also paints its panel background and border into {@code panelBounds}. */
    public MiteCanvasScreen(
        CanvasModel model, PanelInteractionController controller, CanvasRect panelBounds
    ) {
        this(model, controller, new MiteCanvasDrawTarget(), panelBounds, null);
    }

    /**
     * Creates a screen that also turns typed keys into search edits of {@code queryState}. A
     * {@code null} session keeps the screen read-only: no key is ever treated as text input.
     */
    public MiteCanvasScreen(
        CanvasModel model,
        PanelInteractionController controller,
        CanvasRect panelBounds,
        QuestListQueryState queryState
    ) {
        this(model, controller, new MiteCanvasDrawTarget(), panelBounds, queryState);
    }

    /**
     * Package-private seam for platform wiring tests; production callers use the real-target
     * constructor above.
     */
    MiteCanvasScreen(
        CanvasModel model,
        PanelInteractionController controller,
        CanvasDrawTarget target
    ) {
        this(model, controller, target, null, null);
    }

    MiteCanvasScreen(
        CanvasModel model,
        PanelInteractionController controller,
        CanvasDrawTarget target,
        CanvasRect panelBounds
    ) {
        this(model, controller, target, panelBounds, null);
    }

    MiteCanvasScreen(
        CanvasModel model,
        PanelInteractionController controller,
        CanvasDrawTarget target,
        CanvasRect panelBounds,
        QuestListQueryState queryState
    ) {
        this(model, controller, new CanvasRenderAdapter(target, controller),
            CanvasModel.of(CanvasPanelChrome.frame(panelBounds)), null, queryState);
    }

    MiteCanvasScreen(
        CanvasModel model,
        PanelInteractionController controller,
        QuestListPanelLayout panelLayout,
        CanvasDrawTarget target,
        UnaryOperator<String> translate
    ) {
        this(model, controller, panelLayout, target, panelLayout.createControls(QuestListPanelLayout.QUESTS_TAB),
            translate, MiteCanvasScreen::logControlAction);
    }

    MiteCanvasScreen(
        CanvasModel model,
        PanelInteractionController controller,
        QuestListPanelLayout panelLayout,
        CanvasDrawTarget target,
        BqControls controls,
        UnaryOperator<String> translate,
        Consumer<String> action
    ) {
        this(model, controller, new CanvasRenderAdapter(target, controller, panelLayout.contentBounds()),
            panelLayout.chrome(), new Panel(panelLayout, controls, translate, action), null);
    }

    /** Creates a read-only quest-line screen with the current theme and supplied view transform. */
    public static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineLayout layout, Set<UUID> completed, double zoom, double panX, double panY
    ) {
        return forQuestLine(panelBounds, layout, completed, zoom, panX, panY,
            new MiteCanvasDrawTarget(), I18n::getString);
    }

    static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineLayout layout, Set<UUID> completed, double zoom, double panX, double panY,
        CanvasDrawTarget target, UnaryOperator<String> translate
    ) {
        QuestListPanelLayout panel = QuestListPanelLayout.of(panelBounds, layout.theme());
        return renderQuestLine(panel, layout, completed, zoom, panX, panY, target, translate,
            MiteCanvasScreen::logControlAction);
    }

    /** Creates the quest-line page from the current connection's data. */
    public static MiteCanvasScreen forQuestLine(CanvasRect panelBounds, QuestLineSource source, BQTheme theme) {
        return forQuestLine(panelBounds, source, theme, new MiteCanvasDrawTarget(), I18n::getString,
            MiteCanvasScreen::logControlAction);
    }

    /** The two slots after a completed local move, including a displaced stack after a swap. */
    public record ItemSlotMove(ItemSlotView source, ItemSlotView target) {
    }

    /** Creates the item-slot view with the supplied stacks and a callback for completed local moves. */
    public static MiteCanvasScreen forItemSlots(
        CanvasRect panelBounds, String title, BQTheme theme, List<ItemSlotView.Entry> entries,
        Consumer<ItemSlotMove> onMove
    ) {
        return forItemSlots(panelBounds, title, theme, entries, onMove,
            new MiteCanvasDrawTarget(), MiteCanvasResources::itemAppearance);
    }

    static MiteCanvasScreen forItemSlots(
        CanvasRect panelBounds, String title, BQTheme theme, List<ItemSlotView.Entry> entries,
        Consumer<ItemSlotMove> onMove, CanvasDrawTarget target, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> resolve
    ) {
        QuestListPanelLayout layout = QuestListPanelLayout.withoutTabs(panelBounds, theme, title);
        CanvasRect viewport = layout.contentBounds();
        SlotPanel slots = new SlotPanel(ItemSlotView.grid(viewport, theme, entries),
            new ItemSlotRenderer(target, viewport, theme, resolve), onMove);
        Panel panel = new Panel(layout, new BqControls(List.of()), UnaryOperator.identity(),
            MiteCanvasScreen::logControlAction);
        return new MiteCanvasScreen(panel, new CanvasRenderAdapter(target), CanvasAdapterListener.NO_OP, slots, null, null, null);
    }

    static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineSource source, BQTheme theme, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action
    ) {
        return forQuestLine(panelBounds, source, theme, target, translate, action, null,
            MiteCanvasResources::itemAppearance);
    }

    static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineSource source, BQTheme theme, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, QuestClaimSession claims,
        Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance
    ) {
        return forQuestLine(panelBounds, source, theme, target, translate, action, claims, itemAppearance, null);
    }

    static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineSource source, BQTheme theme, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, QuestClaimSession claims,
        Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits
    ) {
        return forQuestLine(panelBounds, source, theme, target, translate, action, claims, itemAppearance, edits,
            id -> MiteItemLookup.findLegacyItem(id) != null);
    }

    static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineSource source, BQTheme theme, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, QuestClaimSession claims,
        Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits,
        QuestBookmarks.Profile bookmarks, UUID lineId, UUID questId, QuestSearch search
    ) {
        return forQuestLine(panelBounds, source, theme, target, translate, action, claims, itemAppearance, edits,
            id -> MiteItemLookup.findLegacyItem(id) != null, MiteCanvasResources::lineIcons, bookmarks, lineId, questId, search);
    }

    static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineSource source, BQTheme theme, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, QuestClaimSession claims,
        Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits, Predicate<String> itemIds
    ) {
        return forQuestLine(panelBounds, source, theme, target, translate, action, claims, itemAppearance, edits,
            itemIds, MiteCanvasResources::lineIcons);
    }

    static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineSource source, BQTheme theme, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, QuestClaimSession claims,
        Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits, Predicate<String> itemIds,
        Supplier<List<ResourceKey>> lineIcons
    ) {
        return forQuestLine(panelBounds, source, theme, target, translate, action, claims, itemAppearance, edits,
            itemIds, lineIcons, null, null, null, null);
    }

    private static MiteCanvasScreen forQuestLine(
        CanvasRect panelBounds, QuestLineSource source, BQTheme theme, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, QuestClaimSession claims,
        Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, QuestEditAccess edits, Predicate<String> itemIds,
        Supplier<List<ResourceKey>> lineIcons, QuestBookmarks.Profile bookmarks, UUID lineId, UUID questId, QuestSearch search
    ) {
        Optional<QuestLineSource.Line> data;
        Optional<List<QuestLineSource.Tab>> tabs;
        try {
            if (search != null && search.view().active() && questId == null) search.refresh();
            data = questId == null ? source.load()
                : source.load(lineId).filter(line -> line.requirements().containsKey(questId));
            tabs = source.tabs().filter(chapters -> edits != null || !chapters.isEmpty());
        } catch (RuntimeException failure) {
            QuestListPanelLayout panel = QuestListPanelLayout.of(panelBounds, theme, translate.apply(QUEST_LINE_TITLE));
            return forLoadError(panel, QuestListPanelLayout.QUEST_LINES_TAB, target, translate, action, failure);
        }
        if (questId != null && data.isEmpty()) return null;
        QuestListPanelLayout panel = QuestListPanelLayout.of(panelBounds, theme,
            translate.apply(data.map(QuestLineSource.Line::name).orElse(QUEST_LINE_TITLE)));
        if (edits == null && tabs.isEmpty() && data.filter(line -> !line.requirements().isEmpty()).isEmpty()) {
            return forNotice(panel, QuestListPanelLayout.QUEST_LINES_TAB, QUEST_LINE_EMPTY, target, translate, action);
        }
        var line = data.orElseGet(() -> new QuestLineSource.Line(QUEST_LINE_TITLE, java.util.Map.of(), java.util.Set.of()));
        QuestLinePage page = new QuestLinePage(panel, source, line, tabs, target, translate, claims, itemAppearance, edits,
            itemIds, edits == null ? Optional.empty() : MiteRewardCommands.editorAllowlist(), lineIcons, bookmarks, search);
        if (questId != null && !page.focus(questId)) return null;
        Panel controls = new Panel(panel, panel.createControls(QuestListPanelLayout.QUEST_LINES_TAB), translate, action);
        return new MiteCanvasScreen(controls, new CanvasRenderAdapter(target), CanvasAdapterListener.NO_OP, null, page, null, null);
    }

    static MiteCanvasScreen forLoadError(
        QuestListPanelLayout panel, String tab, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, RuntimeException failure
    ) {
        BetterQuestingMod.LOGGER.warn("Could not load quest book data ({})", failure.getClass().getSimpleName());
        return forNotice(panel, tab, QUEST_LINE_ERROR, target, translate, action);
    }

    static MiteCanvasScreen forBookmarks(CanvasRect panelBounds, BQTheme theme, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, QuestLineSource source, QuestBookmarks.Profile profile,
        Consumer<QuestLineSource.BookmarkTarget> openQuest) {
        QuestListPanelLayout panel = QuestListPanelLayout.of(panelBounds, theme,
            translate.apply("betterquesting.gui.tab.bookmarks"));
        Panel controls = new Panel(panel, panel.createControls(QuestListPanelLayout.BOOKMARKS_TAB), translate, action);
        var page = new QuestBookmarksPage(panel, source, profile, translate, openQuest);
        return new MiteCanvasScreen(controls, new CanvasRenderAdapter(target), CanvasAdapterListener.NO_OP, null, null, page, null);
    }

    static MiteCanvasScreen forQuestSearch(QuestListPanelLayout layout, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action, QuestSearch search, Consumer<QuestSearch.Result> openQuest) {
        String tab = QuestListPanelLayout.QUESTS_TAB;
        QuestSearchPage page;
        try {
            page = new QuestSearchPage(layout, target, translate, search, openQuest);
        } catch (RuntimeException failure) {
            return forLoadError(layout, tab, target, translate, action, failure);
        }
        Panel controls = new Panel(layout, layout.createControls(tab), translate, action);
        return new MiteCanvasScreen(controls, new CanvasRenderAdapter(target), CanvasAdapterListener.NO_OP, null, null, null, page);
    }

    static MiteCanvasScreen forAppearance(
        QuestListPanelLayout layout, BqControls controls, CanvasDrawTarget target, UnaryOperator<String> translate,
        Consumer<String> action, CanvasModel message
    ) {
        return new MiteCanvasScreen(layout, controls, new CanvasRenderAdapter(target), translate, action,
            renderer -> renderer.draw(message, layout.contentBounds()));
    }

    void enableAppearanceTab(String selected) {
        panel = new Panel(panel.layout(), panel.layout().createControls(selected, true), panel.translate(), panel.action());
    }

    private static MiteCanvasScreen forNotice(
        QuestListPanelLayout panel, String tab, String messageKey, CanvasDrawTarget target,
        UnaryOperator<String> translate, Consumer<String> action
    ) {
        CanvasModel message = panel.contentMessage(translate.apply(messageKey));
        return new MiteCanvasScreen(panel, tab, new CanvasRenderAdapter(target), translate, action,
            renderer -> renderer.draw(message, panel.contentBounds()));
    }

    private static MiteCanvasScreen renderQuestLine(
        QuestListPanelLayout panel, QuestLineLayout layout, Set<UUID> completed, double zoom, double panX, double panY,
        CanvasDrawTarget target, UnaryOperator<String> translate, Consumer<String> action
    ) {
        QuestLineCanvasModel model = QuestLineCanvasModel.of(layout, panel.contentBounds(), zoom, panX, panY, completed);
        return new MiteCanvasScreen(panel, QuestListPanelLayout.QUEST_LINES_TAB, new CanvasRenderAdapter(target),
            translate, action, renderer -> renderer.drawQuestLine(model));
    }

    private MiteCanvasScreen(
        QuestListPanelLayout layout, String tab, CanvasRenderAdapter renderer, UnaryOperator<String> translate,
        Consumer<String> action, Consumer<CanvasRenderAdapter> drawContent
    ) {
        this(layout, layout.createControls(tab), renderer, translate, action, drawContent);
    }

    private MiteCanvasScreen(
        QuestListPanelLayout layout, BqControls controls, CanvasRenderAdapter renderer, UnaryOperator<String> translate,
        Consumer<String> action, Consumer<CanvasRenderAdapter> drawContent
    ) {
        this(new Panel(layout, controls, translate, action), renderer, new CanvasAdapterListener() {
            @Override
            public void onDraw(CanvasModel ignored, int mouseX, int mouseY, float partialTicks) {
                drawContent.accept(renderer);
            }
        }, null, null, null, null);
    }

    private MiteCanvasScreen(
        Panel panel, CanvasRenderAdapter renderer, CanvasAdapterListener listener, SlotPanel slotPanel,
        QuestLinePage questLine, QuestBookmarksPage bookmarks, QuestSearchPage questSearch
    ) {
        super(CanvasModel.empty(), listener);
        this.renderer = renderer;
        this.chrome = panel.layout().chrome();
        this.panel = panel;
        this.slotPanel = slotPanel;
        this.questLine = questLine;
        this.bookmarks = bookmarks;
        this.questSearch = questSearch;
    }

    private MiteCanvasScreen(
        CanvasModel model,
        PanelInteractionController controller,
        CanvasRenderAdapter renderer,
        CanvasModel chrome,
        Panel panel,
        QuestListQueryState queryState
    ) {
        super(model, Objects.requireNonNull(controller, "controller"), renderer);
        this.renderer = renderer;
        this.chrome = chrome;
        this.panel = panel;
        this.slotPanel = null;
        this.questLine = null;
        this.bookmarks = null;
        this.questSearch = null;
        this.queryState = queryState;
    }

    /** Returns the target owned by this screen for package-local wiring assertions. */
    CanvasDrawTarget target() {
        return renderer.target();
    }

    /** Returns the current search session, or {@code null} when this screen takes no text input. */
    QuestListQueryState queryState() {
        return queryState;
    }

    /** Routes focused quest book input before the standalone list and platform handlers. */
    @Override
    protected void keyTyped(char character, int keyCode) {
        if ((questLine != null && questLine.editing())
            || (questSearch != null && (questSearch.focused() || keyCode == Keyboard.KEY_TAB))) {
            editKeyTyped(character, keyCode, editorControlDown(), Keyboard.isCreated() && isShiftKeyDown(),
                MiteQuestEditInput::clipboard);
            return;
        }
        if (keyCode == QuestListKeyInput.KEY_ESCAPE && slotPanel != null && slotPanel.cancel()) {
            return;
        }
        QuestListQueryState current = queryState;
        if (current != null) {
            Optional<QuestListQueryState> edited = QuestListKeyInput.apply(current, character, keyCode);
            if (edited.isPresent()) {
                QuestListQueryState next = edited.get();
                boolean installed = controller()
                    .map(controller -> controller.replaceContent(next.canvas(), next.contentHeight()))
                    .orElse(false);
                if (installed) {
                    queryState = next;
                    return;
                }
            }
        }
        super.keyTyped(character, keyCode);
    }

    void editKeyTyped(char character, int keyCode, boolean control, boolean shift,
                      Function<QuestEditInput, Optional<QuestEditInput.Clipboard>> clipboard) {
        var input = MiteQuestEditInput.translate(character, keyCode, control, shift);
        if (input == null) return;
        if (questLine != null) questLine.keyTyped(input, clipboard.apply(input));
        if (questSearch != null) questSearch.keyTyped(input, clipboard.apply(input));
    }

    @Override
    public void initGui() {
        if (slotPanel != null) {
            slotPanel.reset(true);
        }
        if (panel != null) {
            panel.controls().resetPointer();
        }
        if (questLine != null) {
            questLine.resetPointer();
        }
        if (bookmarks != null) bookmarks.resetPointer();
        if (questSearch != null) questSearch.resetPointer();
        super.initGui();
    }

    @Override
    public void onGuiClosed() {
        if (slotPanel != null) {
            slotPanel.reset(false);
        }
        if (panel != null) {
            panel.controls().resetPointer();
        }
        if (questLine != null) {
            questLine.resetPointer();
        }
        if (bookmarks != null) bookmarks.resetPointer();
        if (questSearch != null) questSearch.resetPointer();
        super.onGuiClosed();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (questLine != null) {
            questLine.update();
        }
        if (bookmarks != null) bookmarks.update();
        if (questSearch != null) questSearch.update();
    }

    /** Paints controls and the item slot layer over the panel content. */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        renderer.draw(chrome);
        if (panel != null) {
            renderer.draw(questLine == null ? panel.layout().title() : questLine.title(), panel.layout().titleBounds());
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (questLine != null) {
            questLine.draw(renderer, mouseX, mouseY);
        }
        if (bookmarks != null) bookmarks.draw(renderer, mouseX, mouseY);
        if (questSearch != null) questSearch.draw(renderer, mouseX, mouseY);
        if (panel != null) {
            for (BqButton control : panel.controls().inPaintOrder()) {
                String label = panel.translate().apply(control.labelKey());
                renderer.draw(control.canvas(panel.layout().theme(), label), control.bounds());
            }
        }
        if (slotPanel != null) {
            slotPanel.draw(mouseX, mouseY);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (questLine != null && questLine.editing() && (button == PRIMARY_BUTTON || remappedTreeClick(button))) {
            pressQuestLine(mouseX, mouseY, editorControlDown(), Keyboard.isCreated() && isShiftKeyDown());
            return;
        }
        if (button == PRIMARY_BUTTON && slotPanel != null && slotPanel.click(mouseX, mouseY)) {
            return;
        }
        if (panel != null && button == PRIMARY_BUTTON && panel.controls().press(mouseX, mouseY)) {
            return;
        }
        if (button == PRIMARY_BUTTON && questLine != null && questLine.press(mouseX, mouseY)) {
            return;
        }
        if (button == PRIMARY_BUTTON && bookmarks != null && bookmarks.press(mouseX, mouseY)) return;
        if (button == PRIMARY_BUTTON && questSearch != null
            && questSearch.press(mouseX, mouseY, Keyboard.isCreated() && isShiftKeyDown())) return;
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        if (questLine != null && questLine.editing() && (button == PRIMARY_BUTTON || remappedTreeClick(button))) {
            questLine.release(mouseX, mouseY);
            return;
        }
        if (panel != null && button == PRIMARY_BUTTON) {
            Optional<String> action = panel.controls().release(mouseX, mouseY);
            if (action.isPresent()) {
                panel.action().accept(action.get());
                return;
            }
        }
        if (button == PRIMARY_BUTTON && questLine != null && questLine.release(mouseX, mouseY)) {
            return;
        }
        if (button == PRIMARY_BUTTON && bookmarks != null && bookmarks.release(mouseX, mouseY)) return;
        if (button == PRIMARY_BUTTON && questSearch != null && questSearch.release(mouseX, mouseY)) return;
        super.mouseMovedOrUp(mouseX, mouseY, button);
    }

    void pressQuestLine(int x, int y, boolean control, boolean shift) {
        questLine.press(x, y, control, shift);
    }

    private static boolean editorControlDown() {
        return Keyboard.isCreated() && (isCtrlKeyDown()
            || Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL));
    }

    private boolean remappedTreeClick(int button) {
        // GuiScreen treats a physical Ctrl + primary click as secondary on macOS.
        return button == 1 && questLine.treeEditing() && Mouse.isCreated() && Mouse.getEventButton() == PRIMARY_BUTTON;
    }

    private static void logControlAction(String id) {
        BetterQuestingMod.LOGGER.debug("Released quest canvas control {}", id);
    }

    /** Converts a motion event to the same scaled, top-left coordinates as click callbacks. */
    void movePointer(int eventX, int eventY, int displayWidth, int displayHeight) {
        if (panel == null) {
            return;
        }
        int x = eventX * width / displayWidth;
        int y = height - eventY * height / displayHeight - 1;
        panel.controls().move(x, y);
        if (questLine != null) {
            questLine.move(x, y);
        }
    }

    /**
     * The one place the mouse wheel is read, because 1.6.4's {@code GuiScreen.handleMouseInput}
     * does not handle the wheel at all ({@code GuiSlot} reads it in its own draw loop instead).
     * {@code super} runs first and consumes the button and drag state of this event; the same
     * event's {@code getEventDWheel()} is then read, which is {@code 0} for every non-wheel event,
     * so a click or drag can never be mistaken for a scroll. A positive wheel value scrolls toward
     * the top of the list ({@code scrollY} decreases), so a negative content delta is passed in; a
     * negative wheel value does the opposite.
     *
     * <p>This implementation steps exactly one notch per event according to the event's sign; it
     * does not normalize multi-notch events via {@code Math.abs(wheel) / 120}. This is a deliberate
     * trade-off in the minimal path and will be revisited during real-client tuning.</p>
     *
     * <p><strong>This conversion has not been verified in a real client.</strong> It rests on the
     * javap contract of {@code GuiScreen.handleMouseInput()} and the LWJGL wheel sign convention,
     * not on an observed in-game scroll.</p>
     */
    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        if (panel != null && Mouse.getEventButton() == -1) {
            movePointer(Mouse.getEventX(), Mouse.getEventY(), mc.displayWidth, mc.displayHeight);
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int x = Mouse.getEventX() * width / mc.displayWidth;
            int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            scrollAt(x, y, wheel > 0 ? -(int) CONTENT_UNITS_PER_WHEEL_NOTCH : (int) CONTENT_UNITS_PER_WHEEL_NOTCH);
        }
    }

    boolean scrollAt(int x, int y, int delta) {
        return (questLine != null && questLine.scroll(x, y, delta))
            || (bookmarks != null && bookmarks.scroll(x, y, delta))
            || (questSearch != null && questSearch.scroll(x, y, delta)) || handleScroll(delta);
    }

    private static final class SlotPanel {
        private record Pickup(int index, ItemSlotView source) {
        }

        private final List<ItemSlotView> slots;
        private final ItemSlotRenderer painter;
        private final Consumer<ItemSlotMove> onMove;
        private Pickup pickup;
        private boolean active;

        SlotPanel(List<ItemSlotView> slots, ItemSlotRenderer painter, Consumer<ItemSlotMove> onMove) {
            this.slots = new ArrayList<>(slots);
            this.painter = painter;
            this.onMove = Objects.requireNonNull(onMove, "onMove");
        }

        void reset(boolean active) {
            cancel();
            this.active = active;
        }

        boolean cancel() {
            if (pickup == null) {
                return false;
            }
            slots.set(pickup.index(), pickup.source());
            pickup = null;
            return true;
        }

        boolean click(int x, int y) {
            if (!active) {
                return false;
            }
            for (int index = 0; index < slots.size(); index++) {
                ItemSlotView slot = slots.get(index);
                if (slot.bounds().contains(x, y)) {
                    if (slot.interactive()) {
                        takeOrDrop(index, slot);
                    }
                    return true;
                }
            }
            return cancel();
        }

        private void takeOrDrop(int index, ItemSlotView slot) {
            if (pickup == null) {
                if (slot.stack() != null) {
                    pickup = new Pickup(index, slot);
                    slots.set(index, slot.withStack(null));
                }
            } else if (index == pickup.index()) {
                cancel();
            } else {
                ItemSlotView source = pickup.source().withStack(slot.stack());
                ItemSlotView target = slot.withStack(pickup.source().stack());
                slots.set(pickup.index(), source);
                slots.set(index, target);
                pickup = null;
                onMove.accept(new ItemSlotMove(source, target));
            }
        }

        void draw(int mouseX, int mouseY) {
            if (active) {
                painter.draw(slots, pickup == null ? null : pickup.source(), mouseX, mouseY);
            }
        }
    }
}
