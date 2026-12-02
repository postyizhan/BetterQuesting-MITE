package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasPanelChrome;
import com.github.postyizhan.betterquesting.client.gui.CanvasRect;
import com.github.postyizhan.betterquesting.client.gui.CanvasRectCommand;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.GuiScreenCanvasAdapter;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import com.github.postyizhan.betterquesting.client.gui.QuestListCanvasModel;
import com.github.postyizhan.betterquesting.client.gui.QuestListKeyInput;
import com.github.postyizhan.betterquesting.client.gui.QuestListQueryState;
import java.util.Objects;
import java.util.Optional;
import org.lwjgl.input.Mouse;

/**
 * Production MITE bridge for a controller-driven canvas screen.
 *
 * <p>The platform target is created once per screen and is handed to a renderer that reads the
 * controller's published projection from the inherited draw callback. The superclass remains the
 * owner of lifecycle ordering and input fallback.</p>
 */
public final class MiteCanvasScreen extends GuiScreenCanvasAdapter {
    /**
     * Content units moved per wheel notch: three list lines (30 content units), slightly less than
     * one quest block ({@code 3 * LINE_HEIGHT + QUEST_SPACING = 34}). The wheel delta is not
     * normalized by the absolute value of the event.
     */
    public static final double CONTENT_UNITS_PER_WHEEL_NOTCH = 3 * QuestListCanvasModel.LINE_HEIGHT;

    private final CanvasDrawTarget target;
    /** The panel rectangle the chrome is painted into; {@code null} when the caller supplied none. */
    private final CanvasRect panelBounds;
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
        super(model, Objects.requireNonNull(controller, "controller"), renderer(target, controller));
        this.target = Objects.requireNonNull(target, "target");
        this.panelBounds = panelBounds;
        this.queryState = queryState;
    }

    /** Returns the target owned by this screen for package-local wiring assertions. */
    CanvasDrawTarget target() {
        return target;
    }

    /** Returns the current search session, or {@code null} when this screen takes no text input. */
    QuestListQueryState queryState() {
        return queryState;
    }

    /**
     * Offers a key to the search session before the platform sees it. A key that edits the query
     * rebuilds the canvas and installs it through
     * {@link PanelInteractionController#replaceContent(CanvasModel, int)}, which also resets the
     * scroll offset to the top; only when that installation really succeeded is the key consumed
     * and the new session kept.
     *
     * <p>The key is <em>not</em> swallowed when the installation fails — a controller that is
     * detached (before {@code initGui} or after {@code onGuiClosed}) or a replacement equal to the
     * published state both report {@code false}. In those cases the session is left untouched and
     * the key falls through to {@code super}, so a screen that cannot display the edit never eats
     * the event. Escape, a backspace on an empty query, control characters and a {@code null}
     * session are not search edits either ({@link QuestListKeyInput}) and also fall through, which
     * is what lets Escape close the screen through the inherited 1.6.4 handling.</p>
     *
     * <p><strong>Real key dispatch has not been verified in a client.</strong> The mapping from a
     * physical key to this callback rests on the javap contract of {@code GuiScreen.keyTyped}; a
     * JVM test can only call this method directly.</p>
     */
    @Override
    protected void keyTyped(char character, int keyCode) {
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

    /**
     * Paints the panel background and border into the panel rectangle the opener handed in, then
     * hands the frame to the superclass, whose renderer draws the projection on top of it. The
     * rectangle is used instead of the controller's clip on purpose: that clip is the whole screen,
     * so painting against it would darken the entire frame and put the border on the screen edges.
     * The chrome is issued directly to this screen's target rather than through the renderer, so the
     * renderer's selection and clipping contract stays untouched. A screen built without a panel
     * rectangle paints no chrome and only delegates.
     */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (panelBounds != null) {
            for (CanvasRectCommand command : CanvasPanelChrome.frame(panelBounds)) {
                CanvasRect rectangle = command.rectangle();
                target.fillRectangle(
                    rectangle.x(), rectangle.y(), rectangle.width(), rectangle.height(), command.color());
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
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
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            handleScroll(wheel > 0 ? -CONTENT_UNITS_PER_WHEEL_NOTCH : CONTENT_UNITS_PER_WHEEL_NOTCH);
        }
    }

    private static CanvasRenderAdapter renderer(
        CanvasDrawTarget target,
        PanelInteractionController controller
    ) {
        return new CanvasRenderAdapter(
            Objects.requireNonNull(target, "target"),
            Objects.requireNonNull(controller, "controller"));
    }
}
