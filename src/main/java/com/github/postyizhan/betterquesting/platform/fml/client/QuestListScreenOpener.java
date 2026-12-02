package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import com.github.postyizhan.betterquesting.client.gui.QuestListQueryState;
import com.github.postyizhan.betterquesting.client.gui.QuestListScreenContent;
import com.github.postyizhan.betterquesting.client.state.ClientQuestState;
import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.ScaledResolution;

/**
 * Opens the read-only quest-list screen.
 *
 * <p>This is the minimal wiring that connects two pieces that already existed but were never
 * joined: {@link QuestListScreenContent} (pure content) and {@link MiteCanvasScreen} (the
 * production {@code GuiScreen}), handed to {@code Minecraft.displayGuiScreen}. Nothing else is
 * introduced here: no hotkey, no theme or resources, nothing is drawn, no network packet is sent,
 * and quest completion, editing, and rewards are untouched.</p>
 *
 * <p>Every public entry point must be called on the client main thread, because
 * {@code displayGuiScreen} is a client-thread contract of the platform.</p>
 *
 * <p>The bounds handed to the content are a panel rectangle centred inside the scaled screen with
 * an equal margin on every side; the {@code width}/{@code height} the screen later sees in
 * {@code GuiScreen.initGui} are the full scaled size. Both derive from {@link ScaledResolution}
 * over the client's {@code displayWidth}/{@code displayHeight}, so the panel is always inside the
 * screen the platform initialises. The content transform and the controller's projection clip
 * both refer to this same panel rectangle, so text is drawn relative to the panel origin and
 * clipped to it, never to the screen origin.</p>
 *
 * <p>The screen also receives a {@link QuestListQueryState} for the same snapshot and panel, so
 * that keyboard input can be turned into a re-filtered canvas without reopening the screen. A
 * {@code null} session leaves the screen read-only: it then accepts no text input at all. Only
 * this wiring can be checked in a JVM; whether a real key press reaches the screen is a
 * {@code runClient} observation and is not claimed here.</p>
 *
 * <p>Evidence level: JVM tests can only cover the decisions — which snapshot is chosen, whether a
 * screen is opened, and which screen instance that is. The actual {@code displayGuiScreen} transition
 * can only be observed in a {@code runClient} session with a graphics context; this class does not
 * claim that has been verified.</p>
 */
public final class QuestListScreenOpener {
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
    private final ScreenFactory screens;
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
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.bounds = Objects.requireNonNull(bounds, "bounds");
        this.screens = Objects.requireNonNull(screens, "screens");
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
        CanvasRect panelBounds = bounds.current();
        QuestListScreenContent content = QuestListScreenContent.tryOf(snapshot.get(), panelBounds)
            .orElse(null);
        if (content == null) {
            return false;
        }
        PanelInteractionController controller = new PanelInteractionController(content.state());
        QuestListQueryState query = QuestListQueryState.tryOf(snapshot.get(), panelBounds).orElse(null);
        GuiScreen screen = screens.create(content.canvas(), controller, panelBounds, query);
        if (screen == null) {
            return false;
        }
        sink.open(screen);
        return true;
    }

    /**
     * Production entry point: opens the quest list from the live client state.
     *
     * <p>Must be called on the client main thread.</p>
     *
     * @return true when a screen was handed to the client for display
     */
    public static boolean openQuestList() {
        Minecraft client = Minecraft.getMinecraft();
        if (client == null) {
            return false;
        }
        return new QuestListScreenOpener(
            ClientQuestState.INSTANCE::current,
            () -> scaledBounds(client),
            MiteCanvasScreen::new,
            client::displayGuiScreen
        ).open();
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
