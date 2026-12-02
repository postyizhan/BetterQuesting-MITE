package com.github.postyizhan.betterquesting.client.gui;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.GuiScreen;

/**
 * Screen adapter that turns the platform's {@link GuiScreen} callbacks into
 * {@link CanvasAdapterListener} calls, optionally driving a {@link PanelInteractionController}.
 *
 * <p>Two roles are kept separate. The optional <em>controller</em> owns interaction: the lifecycle
 * and input callbacks drive it, and it publishes the projection to draw. The <em>renderer</em>
 * listener is whatever actually paints; this class never draws, so the renderer is the only place a
 * platform draw hook can live. When one object fills both roles it is driven exactly once per
 * callback, as the controller.</p>
 *
 * <p>Order is fixed and unchanged from the listener-only contract. Lifecycle and draw callbacks run
 * {@code super} first, then the controller, then the renderer. Input callbacks offer the event to
 * the controller first and to the renderer second; only an event neither consumed falls through to
 * the superclass, so unmapped keys and clicks keep their inherited behaviour.</p>
 *
 * <p>The controller's own {@code onDraw} stays an inherited no-op and is deliberately not called
 * here: drawing must not be able to change interaction state. The draw path only <em>reads</em>
 * {@link PanelInteractionController#canvasModel()}, which is the projection derived from the state
 * and screen clip the controller already published. A detached controller — before {@code initGui}
 * or after {@code onGuiClosed} — publishes {@link CanvasModel#empty()}, so an unusable screen size,
 * a stale event, or a closed screen draws nothing instead of drawing the wrong thing.</p>
 *
 * <p>{@link #setModel(CanvasModel)} replaces only the <em>input</em> model handed to the callbacks.
 * While a controller is wired it stays authoritative for what is drawn, so a model swap cannot
 * desynchronize the drawn commands from the interaction state that produced them.</p>
 */
public class GuiScreenCanvasAdapter extends GuiScreen {
    private volatile CanvasModel model;
    /** Null when this screen has no controller; then the input model is what gets drawn. */
    private final PanelInteractionController controller;
    private final CanvasAdapterListener listener;

    public GuiScreenCanvasAdapter(CanvasModel model) {
        this(model, CanvasAdapterListener.NO_OP);
    }

    /**
     * Installs one listener. A {@link PanelInteractionController} supplied here is recognized as
     * the controller rather than treated as a renderer, so a caller holding one through the
     * interface type cannot end up with a half-wired screen that draws its input model instead of
     * the published projection.
     */
    public GuiScreenCanvasAdapter(CanvasModel model, CanvasAdapterListener listener) {
        this.model = Objects.requireNonNull(model, "model");
        Objects.requireNonNull(listener, "listener");
        this.controller = listener instanceof PanelInteractionController interactionController
            ? interactionController
            : null;
        this.listener = this.controller == null ? listener : CanvasAdapterListener.NO_OP;
    }

    /** Installs an interaction controller and the renderer that paints its projection. */
    public GuiScreenCanvasAdapter(
        CanvasModel model,
        PanelInteractionController controller,
        CanvasAdapterListener renderer
    ) {
        this.model = Objects.requireNonNull(model, "model");
        this.controller = Objects.requireNonNull(controller, "controller");
        Objects.requireNonNull(renderer, "renderer");
        // One object in both roles is still driven once: as the controller.
        this.listener = renderer == controller ? CanvasAdapterListener.NO_OP : renderer;
    }

    /** Returns the interaction controller this screen drives, empty when it has none. */
    public final Optional<PanelInteractionController> controller() {
        return Optional.ofNullable(controller);
    }

    /**
     * Returns the immutable model the renderer is handed: the controller's published projection
     * when one is wired, otherwise this screen's own input model.
     */
    public final CanvasModel drawModel() {
        PanelInteractionController current = controller;
        return current == null ? model : current.canvasModel();
    }

    public final CanvasModel model() {
        return model;
    }

    public final void setModel(CanvasModel model) {
        this.model = Objects.requireNonNull(model, "model");
    }

    /** First open and every resize: the controller turns the screen size into its projection clip. */
    @Override
    public void initGui() {
        super.initGui();
        CanvasModel current = model;
        PanelInteractionController interactionController = controller;
        if (interactionController != null) {
            interactionController.onInit(current, width, height);
        }
        listener.onInit(current, width, height);
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        CanvasModel current = model;
        PanelInteractionController interactionController = controller;
        if (interactionController != null) {
            interactionController.onClose(current);
        }
        listener.onClose(current);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        CanvasModel current = model;
        PanelInteractionController interactionController = controller;
        if (interactionController != null) {
            interactionController.onUpdate(current);
        }
        listener.onUpdate(current);
    }

    /**
     * Reads the already published projection and hands it to the renderer. The controller is not
     * driven here, so a draw can never change interaction state, and a detached controller yields
     * {@link CanvasModel#empty()} rather than a stale or unclipped model.
     */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        listener.onDraw(drawModel(), mouseX, mouseY, partialTicks);
    }

    @Override
    protected void keyTyped(char character, int keyCode) {
        CanvasModel current = model;
        PanelInteractionController interactionController = controller;
        if (interactionController != null
            && interactionController.onKeyTyped(current, character, keyCode)) {
            return;
        }
        if (!listener.onKeyTyped(current, character, keyCode)) {
            super.keyTyped(character, keyCode);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        CanvasModel current = model;
        PanelInteractionController interactionController = controller;
        if (interactionController != null
            && interactionController.onMouseClicked(current, mouseX, mouseY, button)) {
            return;
        }
        if (!listener.onMouseClicked(current, mouseX, mouseY, button)) {
            super.mouseClicked(mouseX, mouseY, button);
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        CanvasModel current = model;
        PanelInteractionController interactionController = controller;
        if (interactionController != null
            && interactionController.onMouseReleased(current, mouseX, mouseY, button)) {
            return;
        }
        if (!listener.onMouseReleased(current, mouseX, mouseY, button)) {
            super.mouseMovedOrUp(mouseX, mouseY, button);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
        CanvasModel current = model;
        PanelInteractionController interactionController = controller;
        if (interactionController != null && interactionController.onMouseDragged(
            current, mouseX, mouseY, button, timeSinceLastClick)) {
            return;
        }
        if (!listener.onMouseDragged(current, mouseX, mouseY, button, timeSinceLastClick)) {
            super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
        }
    }

    /**
     * Routes one scroll step, already converted into content units, into the screen: the
     * controller is offered it first and the renderer listener second; only a step neither
     * consumes returns {@code false}. This method reads no platform input — reading the wheel
     * event is the platform shell's job — and it must not be called from {@code drawScreen},
     * because drawing must never change interaction state.
     */
    public boolean handleScroll(double contentDeltaY) {
        CanvasModel current = model;
        PanelInteractionController interactionController = controller;
        if (interactionController != null
            && interactionController.onScroll(current, contentDeltaY)) {
            return true;
        }
        return listener.onScroll(current, contentDeltaY);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
