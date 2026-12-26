package com.github.postyizhan.betterquesting.api2.client.gui;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestHoverRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.ComparatorGuiDepth;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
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
import net.minecraft.Container;
import net.minecraft.EnumChatFormatting;
import net.minecraft.FontRenderer;
import net.minecraft.GuiButton;
import net.minecraft.GuiContainer;
import net.minecraft.GuiScreen;
import net.minecraft.ItemStack;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/**
 * Container-backed root canvas screen ported from upstream
 * {@code betterquesting.api2.client.gui.GuiContainerCanvas} for MITE 1.6.4.
 */
public class GuiContainerCanvas extends GuiContainer implements IScene {
    private final List<IGuiPanel> guiPanels = new CopyOnWriteArrayList<>();
    private final GuiRectangle rootTransform = new GuiRectangle(0, 0, 0, 0, 0);
    private final GuiTransform transform = new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 16, 16, 16), 0);
    private final boolean[] mBtnState = new boolean[3];
    private final boolean[] mBtnConsumed = new boolean[3];
    private boolean enabled = true;
    private boolean useMargins = true;
    private boolean useDefaultBG = false;
    private boolean isVolatile = false;

    public final GuiScreen parent;

    private IGuiPanel popup = null;

    public GuiContainerCanvas(GuiScreen parent, Container container) {
        super(container);
        this.parent = parent;
    }

    @Override
    public void openPopup(@Nonnull IGuiPanel panel) {
        panel.getTransform().setParent(rootTransform);
        this.popup = panel;
        panel.initPanel();
    }

    @Override
    public void closePopup() {
        this.popup = null;
    }

    @Override
    public IGuiRect getTransform() {
        return transform;
    }

    @Nonnull
    @Override
    public List<IGuiPanel> getChildren() {
        return this.guiPanels;
    }

    public GuiContainerCanvas useMargins(boolean enable) {
        this.useMargins = enable;
        return this;
    }

    public GuiContainerCanvas useDefaultBG(boolean enable) {
        this.useDefaultBG = enable;
        return this;
    }

    public GuiContainerCanvas setVolatile(boolean state) {
        this.isVolatile = state;
        return this;
    }

    @Override
    public final void initGui() {
        super.initGui();

        int marginX = 16;
        int marginY = 16;
        if (BQ_Settings.guiWidth > 0) marginX = Math.max(16, (this.width - BQ_Settings.guiWidth) / 2);
        if (BQ_Settings.guiHeight > 0) marginY = Math.max(16, (this.height - BQ_Settings.guiHeight) / 2);

        this.guiLeft = marginX;
        this.guiTop = marginY;
        this.xSize = width - marginX * 2;
        this.ySize = height - marginY * 2;

        initPanel();
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        QuestHoverRegistry.clearCurrentTarget();
        Keyboard.enableRepeatEvents(false);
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
        Arrays.fill(mBtnConsumed, false);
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
    public void drawScreen(int mx, int my, float partialTick) {
        boolean modalOpen = popup != null && popup.isEnabled();
        QuestHoverRegistry.beginFrame();
        try {
            int nativeMx = modalOpen ? Integer.MIN_VALUE : mx;
            int nativeMy = modalOpen ? Integer.MIN_VALUE : my;
            super.drawScreen(nativeMx, nativeMy, partialTick);

            GL11.glPushMatrix();
            GL11.glColor4f(1F, 1F, 1F, 1F);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            try {
                if (modalOpen) {
                    popup.drawPanel(mx, my, partialTick);
                }
                List<String> tt = this.getTooltip(mx, my);
                if (tt != null && !tt.isEmpty()) {
                    this.drawHoveringText(tt, mx, my, fontRenderer);
                }
            } finally {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glPopMatrix();
            }
        } finally {
            QuestHoverRegistry.endFrame();
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTick, int mx, int my) {
        if (useDefaultBG) this.drawDefaultBackground();

        GL11.glPushMatrix();
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        try {
            drawBasePanels(mx, my, partialTick);
        } finally {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glPopMatrix();
        }
    }

    private void drawBasePanels(int mx, int my, float partialTick) {
        for (IGuiPanel entry : guiPanels) {
            if (entry.isEnabled()) {
                entry.drawPanel(mx, my, partialTick);
            }
        }
    }

    @Override
    @Deprecated
    public void actionPerformed(GuiButton button) {
    }

    @Override
    public void handleMouseInput() {
        int i = Mouse.getEventX() * width / mc.displayWidth;
        int j = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int k = Mouse.getEventButton();
        int scroll = (int) -Math.signum(Mouse.getEventDWheel());
        boolean pressed = Mouse.getEventButtonState();
        boolean modalOpen = popup != null && popup.isEnabled();
        boolean consumed = modalOpen;

        if (k >= 0 && k < 3 && mBtnState[k] != pressed) {
            if (pressed) {
                consumed = this.onMouseClick(i, j, k) || modalOpen;
                mBtnConsumed[k] = consumed;
            } else {
                boolean wasConsumed = mBtnConsumed[k];
                mBtnConsumed[k] = false;
                consumed = this.onMouseRelease(i, j, k) || wasConsumed || modalOpen;
            }
            mBtnState[k] = pressed;
        } else if (k >= 0 && k < 3 && mBtnConsumed[k]) {
            consumed = true;
        } else if (k < 0) {
            for (boolean btnConsumed : mBtnConsumed) {
                if (btnConsumed) {
                    consumed = true;
                    break;
                }
            }
        }

        if (scroll != 0 && this.onMouseScroll(i, j, scroll)) {
            consumed = true;
        }

        if (!consumed) {
            super.handleMouseInput();
        }
    }

    @Override
    public void keyTyped(char c, int keyCode) {
        if (keyCode == 1) {
            requestClose();
            return;
        }
        this.onKeyTyped(c, keyCode);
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

        return used;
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
        if (this.isVolatile || this instanceof IVolatileScreen) {
            openPopup(new PopChoice(
                QuestTranslation.translate("betterquesting.gui.closing_warning") + "\n\n"
                    + QuestTranslation.translate("betterquesting.gui.closing_confirm"),
                PresetIcon.ICON_NOTICE.getTexture(),
                this::confirmClose,
                QuestTranslation.translate("gui.yes"),
                QuestTranslation.translate("gui.no")));
        } else {
            closeContainerScreen();
        }
    }

    private void closeContainerScreen() {
        if (this.mc.thePlayer != null) {
            this.mc.thePlayer.closeScreen();
        } else {
            this.mc.displayGuiScreen(null);
            if (this.mc.currentScreen == null) this.mc.setIngameFocus();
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
            if (tt != null && !tt.isEmpty()) return tt;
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
            getItemToolTip(stack),
            x,
            y,
            width,
            height,
            -1,
            fontRenderer);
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

    protected void drawHoveringText(List<String> textLines, int x, int y, FontRenderer font) {
        RenderUtils.drawHoveringText(textLines, x, y, width, height, -1, font);
    }

    public void confirmClose(int id) {
        if (id == 0) {
            closeContainerScreen();
        }
    }
}
