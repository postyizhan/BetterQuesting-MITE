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
import java.util.Objects;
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

    /** Creates a screen backed by the real MITE draw target. */
    public MiteCanvasScreen(CanvasModel model, PanelInteractionController controller) {
        this(model, controller, new MiteCanvasDrawTarget(), null);
    }

    /** Creates a screen that also paints its panel background and border into {@code panelBounds}. */
    public MiteCanvasScreen(
        CanvasModel model, PanelInteractionController controller, CanvasRect panelBounds
    ) {
        this(model, controller, new MiteCanvasDrawTarget(), panelBounds);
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
        this(model, controller, target, null);
    }

    MiteCanvasScreen(
        CanvasModel model,
        PanelInteractionController controller,
        CanvasDrawTarget target,
        CanvasRect panelBounds
    ) {
        super(model, Objects.requireNonNull(controller, "controller"), renderer(target, controller));
        this.target = Objects.requireNonNull(target, "target");
        this.panelBounds = panelBounds;
    }

    /** Returns the target owned by this screen for package-local wiring assertions. */
    CanvasDrawTarget target() {
        return target;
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
