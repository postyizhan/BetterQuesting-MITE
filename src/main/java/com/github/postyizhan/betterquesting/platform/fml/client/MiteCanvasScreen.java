package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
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

    /** Creates a screen backed by the real MITE draw target. */
    public MiteCanvasScreen(CanvasModel model, PanelInteractionController controller) {
        this(model, controller, new MiteCanvasDrawTarget());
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
        super(model, Objects.requireNonNull(controller, "controller"), renderer(target, controller));
        this.target = Objects.requireNonNull(target, "target");
    }

    /** Returns the target owned by this screen for package-local wiring assertions. */
    CanvasDrawTarget target() {
        return target;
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
