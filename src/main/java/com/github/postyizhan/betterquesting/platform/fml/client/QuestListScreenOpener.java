package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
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
 * <p>The bounds handed to the content and the {@code width}/{@code height} the screen later sees in
 * {@code GuiScreen.initGui} come from the same source: both derive from {@link ScaledResolution}
 * over the client's {@code displayWidth}/{@code displayHeight}. That is what keeps the content
 * transform and the controller's projection clip in agreement.</p>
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
        /** Creates a screen for the given canvas and interaction controller. */
        GuiScreen create(CanvasModel model, PanelInteractionController controller);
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
        QuestListScreenContent content = QuestListScreenContent.tryOf(snapshot.get(), bounds.current())
            .orElse(null);
        if (content == null) {
            return false;
        }
        PanelInteractionController controller = new PanelInteractionController(content.state());
        GuiScreen screen = screens.create(content.canvas(), controller);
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
        int width = resolution.getScaledWidth();
        int height = resolution.getScaledHeight();
        if (width <= 0 || height <= 0) {
            return null;
        }
        return new CanvasRect(0, 0, width, height);
    }
}
