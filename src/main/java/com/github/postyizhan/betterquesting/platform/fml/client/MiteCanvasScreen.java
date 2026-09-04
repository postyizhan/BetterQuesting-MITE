package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.client.gui.CanvasDrawTarget;
import com.github.postyizhan.betterquesting.client.gui.CanvasModel;
import com.github.postyizhan.betterquesting.client.gui.CanvasRenderAdapter;
import com.github.postyizhan.betterquesting.client.gui.GuiScreenCanvasAdapter;
import com.github.postyizhan.betterquesting.client.gui.PanelInteractionController;
import java.util.Objects;

/**
 * Production MITE bridge for a controller-driven canvas screen.
 *
 * <p>The platform target is created once per screen and is handed to a renderer that reads the
 * controller's published projection from the inherited draw callback. The superclass remains the
 * owner of lifecycle ordering and input fallback.</p>
 */
public final class MiteCanvasScreen extends GuiScreenCanvasAdapter {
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

    private static CanvasRenderAdapter renderer(
        CanvasDrawTarget target,
        PanelInteractionController controller
    ) {
        return new CanvasRenderAdapter(
            Objects.requireNonNull(target, "target"),
            Objects.requireNonNull(controller, "controller"));
    }
}
