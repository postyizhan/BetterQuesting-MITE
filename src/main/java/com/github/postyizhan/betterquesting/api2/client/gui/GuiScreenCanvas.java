package com.github.postyizhan.betterquesting.api2.client.gui;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestHoverRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.ComparatorGuiDepth;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopChoice;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestListHotkeys;
import java.util.Arrays;
import java.util.List;
import java.util.ListIterator;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nonnull;
import net.minecraft.EnumChatFormatting;
import net.minecraft.FontRenderer;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.ItemStack;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/**
 * Root canvas screen ported from upstream {@code betterquesting.api2.client.gui.GuiScreenCanvas}
 * for MITE 1.6.4 (no DuraDisplay, {@code fontRenderer}, 3-arg {@code ItemStack.getTooltip},
 * hex {@code EnumRarity.rarityColor}, decoupled close hook and {@link #canNavigateBack()}).
 */
public class GuiScreenCanvas extends GuiScreen implements IScene {
    /** LWJGL index of the thumb button that browsers bind to "back". */
    private static final int MOUSE_BUTTON_BACK = 3;

    private static Runnable closeHook;

    private final List<IGuiPanel> guiPanels = new CopyOnWriteArrayList<>();
    private final GuiRectangle rootTransform = new GuiRectangle(0, 0, 0, 0, 0);
    private final GuiTransform transform = new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 16, 16, 16), 0);
    private final boolean[] mBtnState = new boolean[3];
    private boolean enabled = true;
    private boolean useMargins = true;
    private boolean useDefaultBG = false;
    private boolean isVolatile = false;

    /** GUI shown on "back" button click. */
    public final GuiScreen parent;

    /** External GUI shown on close. */
    private GuiScreen previousScreen;

    private IGuiPanel popup = null;
    private boolean noEscape;

    public GuiScreenCanvas(GuiScreen parent) {
        this.parent = parent;
    }

    /** Optional hook (e.g., releasing {@code CanvasQuestLine} caches in Batch 3) run on close. */
    public static void setCloseHook(Runnable hook) {
        closeHook = hook;
    }

    public boolean isNoEscape() {
        return noEscape;
    }

    public void setNoEscape(boolean noEscape) {
        this.noEscape = noEscape;
    }

    @Override
    public void openPopup(@Nonnull IGuiPanel panel) {
        panel.getTransform().setParent(rootTransform);
        popup = panel;
        panel.initPanel();
    }

    @Override
    public void closePopup() {
        popup = null;
    }

    protected boolean hasActivePopup() {
        return popup != null && popup.isEnabled();
    }

    @Override
    public IGuiRect getTransform() {
        return this.transform;
    }

    @Nonnull
    @Override
    public List<IGuiPanel> getChildren() {
        return this.guiPanels;
    }

    public GuiScreen getPreviousScreen() {
        if (this.previousScreen != null) {
            return this.previousScreen;
        }
        if (this.parent instanceof GuiScreenCanvas canvas) {
            return canvas.getPreviousScreen();
        }
        return null;
    }

    public void setPreviousScreen(GuiScreen previousScreen) {
        this.previousScreen = previousScreen;
        if (this.parent instanceof GuiScreenCanvas canvas) {
            canvas.setPreviousScreen(previousScreen);
        }
    }

    /** Sets only this screen's Esc destination without mutating parent/bookmark chains. */
    public void setDirectPreviousScreen(GuiScreen previousScreen) {
        this.previousScreen = previousScreen;
    }

    public boolean isVolatileScreen() {
        return this.isVolatile || this instanceof IVolatileScreen;
    }

    public boolean hasFocusedTextField() {
        if (popup != null && popup.isEnabled() && containsFocusedTextField(popup)) {
            return true;
        }
        for (IGuiPanel panel : guiPanels) {
            if (panel.isEnabled() && containsFocusedTextField(panel)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsFocusedTextField(IGuiPanel panel) {
        if (panel instanceof PanelTextField<?> field) {
            return field.isFocused();
        }
        if (panel instanceof IGuiCanvas canvas) {
            for (IGuiPanel child : canvas.getChildren()) {
                if (child.isEnabled() && containsFocusedTextField(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    public GuiScreenCanvas useMargins(boolean enable) {
        this.useMargins = enable;
        return this;
    }

    public GuiScreenCanvas useDefaultBG(boolean enable) {
        this.useDefaultBG = enable;
        return this;
    }

    public GuiScreenCanvas setVolatile(boolean state) {
        this.isVolatile = state;
        return this;
    }

    @Override
    public final void initGui() {
        super.initGui();
        initPanel();
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        QuestHoverRegistry.clearCurrentTarget();
        Keyboard.enableRepeatEvents(false);
        Runnable hook = closeHook;
        if (hook != null) {
            hook.run();
        }
    }

    @Override
    public void initPanel() {
        rootTransform.w = this.width;
        rootTransform.h = this.height;
        transform.setParent(rootTransform);

        if (useMargins) {
            int marginX = BQ_Settings.guiWidth <= 0 ? 16 : Math.max(16, (this.width - BQ_Settings.guiWidth) / 2);
            int marginY = BQ_Settings.guiHeight <= 0 ? 16 : Math.max(16, (this.height - BQ_Settings.guiHeight) / 2);
            transform.getPadding().setPadding(marginX, marginY, marginX, marginY);
        } else {
            transform.getPadding().setPadding(0, 0, 0, 0);
        }

        this.guiPanels.clear();
        Arrays.fill(mBtnState, false);
        popup = null;
    }

    @Override
    public void setEnabled(boolean state) {
        this.enabled = state;
    }

    @Override
    public boolean isEnabled() {
        return this.enabled;
    }

    @Override
    public final void drawScreen(int mx, int my, float partialTick) {
        super.drawScreen(mx, my, partialTick);

        if (useDefaultBG) this.drawDefaultBackground();

        GL11.glPushMatrix();
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glDisable(GL11.GL_DEPTH_TEST);

        QuestHoverRegistry.beginFrame();
        try {
            this.drawPanel(mx, my, partialTick);

            List<String> tt = this.getTooltip(mx, my);
            if (tt != null && !tt.isEmpty()) {
                this.drawHoveringText(tt, mx, my, mc.fontRenderer);
            }
        } finally {
            QuestHoverRegistry.endFrame();
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glPopMatrix();
        }
    }

    @Override
    @Deprecated
    public void actionPerformed(GuiButton button) {
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();

        int i = Mouse.getEventX() * width / mc.displayWidth;
        int j = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int k = Mouse.getEventButton();
        int scroll = (int) -Math.signum(Mouse.getEventDWheel());
        boolean pressed = Mouse.getEventButtonState();

        if (k == MOUSE_BUTTON_BACK && pressed && BQ_Settings.mouseBackButton && mc.currentScreen == this) {
            if (popup == null || !popup.isEnabled()) navigateBack();
            return;
        }

        if (k >= 0 && k < 3 && mBtnState[k] != pressed) {
            if (pressed) {
                this.onMouseClick(i, j, k);
            } else {
                this.onMouseRelease(i, j, k);
            }
            mBtnState[k] = pressed;
        }

        if (scroll != 0) {
            this.onMouseScroll(i, j, scroll);
        }
    }

    @Override
    public void keyTyped(char c, int keyCode) {
        if (keyCode == 1 && !this.noEscape) {
            requestClose();
            return;
        }
        if (this.onKeyTyped(c, keyCode)) return;
        if (keyCode == 14 && (popup == null || !popup.isEnabled()) && this.mc.currentScreen == this
            && canNavigateBack() && this.parent != null) {
            openScreen(this.parent);
        }
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        for (IGuiPanel entry : guiPanels) {
            if (entry.isEnabled()) {
                entry.drawPanel(mx, my, partialTick);
            }
        }
        if (popup != null && popup.isEnabled()) {
            popup.drawPanel(mx, my, partialTick);
        }
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        boolean used = false;

        if (popup != null && popup.isEnabled()) {
            popup.onMouseClick(mx, my, click);
            return true;
        }

        ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (entry.isEnabled() && entry.onMouseClick(mx, my, click)) {
                used = true;
                break;
            }
        }

        if (!used && click == 1 && navigateBack()) return false;
        return used;
    }

    protected boolean canNavigateBack() {
        return !isVolatileScreen();
    }

    protected boolean navigateBack() {
        if (!(parent instanceof GuiScreenCanvas) || !canNavigateBack()) {
            return false;
        }
        openScreen(parent);
        return true;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int click) {
        boolean used = false;

        if (popup != null && popup.isEnabled()) {
            popup.onMouseRelease(mx, my, click);
            return true;
        }

        ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (entry.isEnabled() && entry.onMouseRelease(mx, my, click)) {
                used = true;
                break;
            }
        }

        return used;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        boolean used = false;

        if (popup != null && popup.isEnabled()) {
            popup.onMouseScroll(mx, my, scroll);
            return true;
        }

        ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (entry.isEnabled() && entry.onMouseScroll(mx, my, scroll)) {
                used = true;
                break;
            }
        }

        return used;
    }

    @Override
    public boolean onKeyTyped(char c, int keycode) {
        boolean used = false;

        if (popup != null && popup.isEnabled()) {
            popup.onKeyTyped(c, keycode);
            return true;
        }

        ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (entry.isEnabled() && entry.onKeyTyped(c, keycode)) {
                used = true;
                break;
            }
        }

        if (!used && (QuestListHotkeys.matchesOpenQuestsKey(keycode)
            || mc.gameSettings.keyBindInventory.keyCode == keycode)) {
            requestClose();
            used = true;
        }

        return used;
    }

    private void requestClose() {
        if (isVolatileScreen()) {
            openPopup(new PopChoice(
                QuestTranslation.translate("betterquesting.gui.closing_warning") + "\n\n"
                    + QuestTranslation.translate("betterquesting.gui.closing_confirm"),
                PresetIcon.ICON_NOTICE.getTexture(),
                this::confirmClose,
                QuestTranslation.translate("gui.yes"),
                QuestTranslation.translate("gui.no")));
        } else {
            doClose();
        }
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        if (popup != null && popup.isEnabled() && popup.getTransform().contains(mx, my)) {
            return popup.getTooltip(mx, my);
        }

        ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (!entry.isEnabled()) continue;
            List<String> tt = entry.getTooltip(mx, my);
            if (tt != null) return tt;
        }

        return null;
    }

    @Override
    public void addPanel(IGuiPanel panel) {
        if (panel == null || guiPanels.contains(panel)) {
            return;
        }
        guiPanels.add(panel);
        guiPanels.sort(ComparatorGuiDepth.INSTANCE);
        panel.getTransform().setParent(getTransform());
        panel.initPanel();
    }

    @Override
    public boolean removePanel(IGuiPanel panel) {
        return guiPanels.remove(panel);
    }

    @Override
    public void resetCanvas() {
        guiPanels.clear();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    protected void renderToolTip(ItemStack stack, int x, int y) {
        RenderUtils.drawHoveringText(
            stack,
            this.getItemToolTip(stack),
            x,
            y,
            width,
            height,
            -1,
            this.fontRenderer);
    }

    @SuppressWarnings("unchecked")
    private List<String> getItemToolTip(ItemStack stack) {
        List<String> list = stack.getTooltip(this.mc.thePlayer, this.mc.gameSettings.advancedItemTooltips, null);
        for (int i = 0; i < list.size(); ++i) {
            if (i == 0) {
                list.set(i, "\u00a7" + Integer.toHexString(stack.getRarity().rarityColor) + list.get(i));
            } else {
                list.set(i, EnumChatFormatting.GRAY + list.get(i));
            }
        }
        return list;
    }

    protected void drawHoveringText(List<String> textLines, int x, int y, @Nonnull FontRenderer font) {
        RenderUtils.drawHoveringText(textLines, x, y, width, height, -1, font);
    }

    public void displayParent() {
        GuiScreen toDisplay = this.parent != null ? this.parent : getPreviousScreen();
        if (this.parent == null) {
            setPreviousScreen(null);
        } else {
            this.previousScreen = null;
        }
        this.mc.displayGuiScreen(toDisplay);
        if (this.mc.currentScreen == null) {
            this.mc.setIngameFocus();
        }
    }

    protected void onConfirmedDiscard() {
    }

    private void confirmClose(int id) {
        if (id == 0) {
            onConfirmedDiscard();
            doClose();
        }
    }

    public static void openScreen(GuiScreen screen) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(screen);
            if (screen == null && mc.currentScreen == null) {
                mc.setIngameFocus();
            }
        }
    }

    public void doClose() {
        GuiScreen toDisplay = getPreviousScreen();
        setPreviousScreen(null);
        this.mc.displayGuiScreen(toDisplay);
        if (this.mc.currentScreen == null) {
            this.mc.setIngameFocus();
        }
    }
}
