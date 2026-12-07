package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.BQTheme;
import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.DatabaseQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.ItemSlotRenderer;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import com.github.postyizhan.betterquesting.client.gui.QuestBookmarks;
import com.github.postyizhan.betterquesting.client.gui.QuestClaimSession;
import com.github.postyizhan.betterquesting.client.gui.QuestEditAccess;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.QuestListPanelLayout;
import com.github.postyizhan.betterquesting.client.gui.QuestListQueryState;
import com.github.postyizhan.betterquesting.client.gui.QuestListScreenContent;
import com.github.postyizhan.betterquesting.client.gui.QuestSearch;
import com.github.postyizhan.betterquesting.client.gui.SnapshotQuestLineSource;
import com.github.postyizhan.betterquesting.client.gui.ThemeRegistry;
import com.github.postyizhan.betterquesting.client.state.ClientChapterState;
import com.github.postyizhan.betterquesting.client.state.ClientQuestState;
import com.github.postyizhan.betterquesting.core.identity.DeterministicPlayerIdentityService;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestLineDatabase;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.net.InetSocketAddress;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;
import net.minecraft.ScaledResolution;

/** Opens the quest book on the client main thread. */
public final class QuestListScreenOpener {
    private static final DeterministicPlayerIdentityService IDENTITIES = new DeterministicPlayerIdentityService();
    private static QuestThemePreferences themePreferences;
    private static QuestBookmarks questBookmarks;

    /** Supplies the quest snapshot the screen would show. */
    @FunctionalInterface
    public interface SnapshotSource {
        /** The current snapshot; {@code null} or empty means nothing is available to show. */
        Optional<LoginQuestSnapshot> current();
    }

    /** Supplies the current screen-space bounds the content should be laid out in. */
    @FunctionalInterface
    public interface BoundsSource {
        /** The usable scaled screen rectangle, or {@code null} when no usable size is available. */
        CanvasRect current();
    }

    /** Builds the platform screen that will be displayed. */
    @FunctionalInterface
    public interface ScreenFactory {
        /**
         * Creates a screen for the given canvas, interaction controller and panel rectangle. A
         * factory that does not care about the panel (tests, detached screens) may return a screen
         * built without it; such a screen simply paints no chrome.
         */
        GuiScreen create(CanvasModel model, PanelInteractionController controller, CanvasRect panelBounds);

        /**
         * Creates a screen that also receives the query session {@code query}, which lets typed
         * keys re-filter the canvas. A factory that does not support text input may ignore it;
         * {@code query} is {@code null} when no usable session exists, and such a screen stays
         * read-only.
         */
        default GuiScreen create(
            CanvasModel model,
            PanelInteractionController controller,
            CanvasRect panelBounds,
            QuestListQueryState query
        ) {
            return create(model, controller, panelBounds);
        }

        /** Creates a screen that ignores the panel rectangle; delegates with {@code null}. */
        default GuiScreen create(CanvasModel model, PanelInteractionController controller) {
            return create(model, controller, null);
        }
    }

    /** Receives the screen to display. */
    @FunctionalInterface
    public interface ScreenSink {
        /** Displays the given screen. */
        void open(GuiScreen screen);
    }

    private final SnapshotSource snapshots;
    private final BoundsSource bounds;
    private final BiFunction<LoginQuestSnapshot, CanvasRect, GuiScreen> createScreen;
    private final ScreenSink sink;

    /**
     * Wires the four seams the open decision depends on. Every seam is required: there is no
     * meaningful default for where the data, the size, the screen, or the display call come from.
     */
    public QuestListScreenOpener(
        SnapshotSource snapshots,
        BoundsSource bounds,
        ScreenFactory screens,
        ScreenSink sink
    ) {
        this(snapshots, bounds, withQuery(screens), sink);
    }

    private QuestListScreenOpener(
        SnapshotSource snapshots,
        BoundsSource bounds,
        BiFunction<LoginQuestSnapshot, CanvasRect, GuiScreen> createScreen,
        ScreenSink sink
    ) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.bounds = Objects.requireNonNull(bounds, "bounds");
        this.createScreen = createScreen;
        this.sink = Objects.requireNonNull(sink, "sink");
    }

    /**
     * Opens the screen once when there is a snapshot and a usable viewport, otherwise does nothing.
     *
     * <p>Fails closed: without a snapshot the bounds source, screen factory, and sink are never
     * touched, and without usable bounds the factory and sink are never touched. A factory that
     * returns {@code null} is treated the same way: nothing is handed to the sink and {@code false}
     * is returned rather than assuming a displayable screen exists. The current screen is neither
     * queried nor closed — displaying the new screen is the platform's own replacement.
     *
     * @return true when a screen was handed to the sink
     */
    public boolean open() {
        Optional<LoginQuestSnapshot> snapshot = snapshots.current();
        if (snapshot == null || snapshot.isEmpty()) {
            return false;
        }
        GuiScreen screen = createScreen.apply(snapshot.get(), bounds.current());
        if (screen == null) {
            return false;
        }
        sink.open(screen);
        return true;
    }

    /**
     * Production entry point: opens the quest line from the live client state.
     *
     * <p>Must be called on the client main thread.</p>
     *
     * @return true when a screen was handed to the client for display
     */
    public static boolean openQuestList() {
        return openQuestList(null);
    }

    /** Opens the quest book with the given theme ID from the active resource packs. */
    public static boolean openQuestList(String themeId) {
        Minecraft client = Minecraft.getMinecraft();
        if (client == null) {
            return false;
        }
        ThemeRegistry themes = new ThemeRegistry(key -> MiteCanvasResources.open(client.getResourceManager(), key));
        if (themePreferences == null) {
            themePreferences = new QuestThemePreferences(
                client.mcDataDir.toPath().resolve("config").resolve(QuestThemePreferences.FILE_NAME));
        }
        var appearance = new QuestThemePicker.Options(themePreferences,
            themes.availableThemes(MiteCanvasResources.themes(client)));
        NetClientHandler handler = client.getNetHandler();
        boolean connected = client.theWorld != null && handler != null;
        boolean integratedHost = connected && client.isIntegratedServerRunning();
        UUID viewer = viewerId(client);
        QuestEditClientWiring edits = QuestEditClientWiring.current(handler);
        QuestLineSource snapshot = new SnapshotQuestLineSource(
            ClientQuestState.INSTANCE::current, ClientChapterState.INSTANCE::current,
            () -> QuestSyncClientWiring.currentCompletion(handler, viewer),
            id -> QuestSyncClientWiring.currentDetail(handler, id),
            edits == null ? Optional::empty : edits::lastLineCatalog,
            edits == null ? Optional::empty : edits::latestTree,
            () -> QuestSyncClientWiring.currentSearchDefinitions(handler),
            id -> QuestSyncClientWiring.currentObjectives(handler, id, viewer));
        QuestLineSource database = new DatabaseQuestLineSource(QuestDatabase.INSTANCE, QuestLineDatabase.INSTANCE, viewer);
        QuestLineSource line = connected ? QuestLineSource.forConnection(integratedHost, snapshot, database) : Optional::empty;
        QuestBookmarks.Profile bookmarks = connected ? bookmarks(client, handler, integratedHost) : null;
        if (edits != null) edits.requestAccess();
        return new QuestBook(
            () -> scaledBounds(client), themes, themeId, new MiteCanvasDrawTarget(), I18n::getString, line,
            RewardClaimClientWiring.current(handler), MiteCanvasResources::itemAppearance, edits, appearance, bookmarks,
            client::displayGuiScreen
        ).open(QuestListPanelLayout.QUEST_LINES_TAB);
    }

    private static QuestBookmarks.Profile bookmarks(Minecraft client, NetClientHandler handler, boolean integratedHost) {
        String player = client.getSession().getUsername();
        if (player == null || player.isBlank()) return null;
        String location;
        if (integratedHost) {
            var server = client.getIntegratedServer();
            if (server == null || server.getFolderName() == null) return null;
            location = "world:" + server.getFolderName();
        } else {
            var network = handler.getNetManager();
            if (network == null || !(network.getSocketAddress() instanceof InetSocketAddress address)) return null;
            location = "server:" + address.getHostString().toLowerCase(Locale.ROOT) + ":" + address.getPort();
        }
        if (questBookmarks == null) {
            questBookmarks = new QuestBookmarks(client.mcDataDir.toPath().resolve("config").resolve(QuestBookmarks.FILE_NAME));
        }
        return questBookmarks.profile(player, location);
    }

    private static UUID viewerId(Minecraft client) {
        String name = client.thePlayer == null ? null : client.thePlayer.getEntityName();
        return name == null ? null : IDENTITIES.resolveUsername(name).identity().map(identity -> identity.id()).orElse(null);
    }

    record QuestBook(
        BoundsSource bounds, ThemeRegistry themes, String themeId, CanvasDrawTarget target,
        UnaryOperator<String> translate, QuestLineSource line,
        QuestClaimSession claims, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance,
        QuestEditAccess edits, QuestThemePicker.Options appearance, QuestBookmarks.Profile bookmarks, ScreenSink sink,
        QuestSearch search
    ) {
        QuestBook(BoundsSource bounds, ThemeRegistry themes, String themeId, CanvasDrawTarget target,
                  UnaryOperator<String> translate, QuestLineSource line, ScreenSink sink) {
            this(bounds, themes, themeId, target, translate, line, null, MiteCanvasResources::itemAppearance, sink);
        }

        QuestBook(BoundsSource bounds, ThemeRegistry themes, String themeId, CanvasDrawTarget target,
                  UnaryOperator<String> translate, QuestLineSource line,
                  QuestClaimSession claims, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance, ScreenSink sink) {
            this(bounds, themes, themeId, target, translate, line, claims, itemAppearance, null, null, null, sink);
        }

        QuestBook(BoundsSource bounds, ThemeRegistry themes, String themeId, CanvasDrawTarget target,
                  UnaryOperator<String> translate, QuestLineSource line,
                  QuestClaimSession claims, Function<ItemTypeSpec, ItemSlotRenderer.Appearance> itemAppearance,
                  QuestEditAccess edits, QuestThemePicker.Options appearance, QuestBookmarks.Profile bookmarks, ScreenSink sink) {
            this(bounds, themes, themeId, target, translate, line, claims, itemAppearance, edits, appearance, bookmarks, sink,
                new QuestSearch(line, translate));
        }

        boolean open(String tab) {
            return open(tab, themeId == null && appearance != null ? appearance.selectedTheme() : themeId);
        }

        boolean open(String tab, String activeTheme) {
            return open(tab, activeTheme, null, null, false);
        }

        private boolean open(String tab, String activeTheme, UUID lineId, UUID questId, boolean overview) {
            CanvasRect panelBounds = bounds.current();
            if (panelBounds == null || panelBounds.width() == 0 || panelBounds.height() == 0) {
                return false;
            }
            BQTheme theme = appearance == null || activeTheme == null ? null : appearance.themes().get(activeTheme);
            if (theme == null) theme = themes.resolve(activeTheme);
            String selected = QuestListPanelLayout.QUEST_LINES_TAB.equals(tab) || QuestListPanelLayout.BOOKMARKS_TAB.equals(tab)
                ? tab : QuestListPanelLayout.QUESTS_TAB;
            Consumer<String> action = id -> {
                if (appearance != null && QuestListPanelLayout.APPEARANCE_TAB.equals(id)) {
                    new QuestThemePicker(this, selected, activeTheme).open();
                } else if (!selected.equals(id)) {
                    open(id, activeTheme);
                }
            };
            MiteCanvasScreen screen = switch (selected) {
                case QuestListPanelLayout.QUEST_LINES_TAB ->
                    MiteCanvasScreen.forQuestLine(panelBounds, line, theme, target, translate, action,
                        claims, itemAppearance, edits, bookmarks, lineId, questId, search);
                case QuestListPanelLayout.BOOKMARKS_TAB ->
                    MiteCanvasScreen.forBookmarks(panelBounds, theme, target, translate, action, line, bookmarks,
                        quest -> open(QuestListPanelLayout.QUEST_LINES_TAB, activeTheme, quest.lineId(), quest.questId(), false));
                default -> {
                    QuestListPanelLayout layout = QuestListPanelLayout.of(panelBounds, theme,
                        translate.apply("betterquesting.gui.tab.quests"));
                    yield MiteCanvasScreen.forQuestSearch(layout, target, translate, action, search,
                        quest -> open(QuestListPanelLayout.QUEST_LINES_TAB, activeTheme, quest.lineId(), quest.questId(), false),
                        () -> open(QuestListPanelLayout.QUEST_LINES_TAB, activeTheme, null, null, true));
                }
            };
            if (screen == null) return false;
            if (overview) screen.showQuestLineOverview();
            if (appearance != null) screen.enableAppearanceTab(selected);
            sink.open(screen);
            return true;
        }
    }

    private static BiFunction<LoginQuestSnapshot, CanvasRect, GuiScreen> withQuery(ScreenFactory screens) {
        Objects.requireNonNull(screens, "screens");
        return (snapshot, panelBounds) -> QuestListScreenContent.tryOf(snapshot, panelBounds)
            .map(content -> screens.create(content.canvas(), new PanelInteractionController(content.state()),
                panelBounds, QuestListQueryState.tryOf(snapshot, panelBounds).orElse(null)))
            .orElse(null);
    }

    /**
     * Returns the scaled GUI rectangle the platform will hand to {@code GuiScreen.initGui}, or
     * {@code null} when the client has no settings or reports a non-positive size.
     */
    private static CanvasRect scaledBounds(Minecraft client) {
        if (client.gameSettings == null) {
            return null;
        }
        ScaledResolution resolution =
            new ScaledResolution(client.gameSettings, client.displayWidth, client.displayHeight);
        return panelBounds(resolution.getScaledWidth(), resolution.getScaledHeight());
    }

    /**
     * Centres a panel of equal margin {@code max(6, min(width, height) / 8)} inside a scaled
     * screen of the given size. Returns {@code null} when the size is not positive or the margin
     * leaves no positive area, so the caller fails closed instead of opening an empty screen.
     */
    static CanvasRect panelBounds(int width, int height) {
        if (width <= 0 || height <= 0) {
            return null;
        }
        int margin = Math.max(6, Math.min(width, height) / 8);
        int panelWidth = width - 2 * margin;
        int panelHeight = height - 2 * margin;
        if (panelWidth <= 0 || panelHeight <= 0) {
            return null;
        }
        return new CanvasRect(margin, margin, panelWidth, panelHeight);
    }
}
