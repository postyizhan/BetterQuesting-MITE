package com.github.postyizhan.betterquesting.client.gui2.editors.designer;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.FloatSimpleIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorPulse;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.BoxLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.lines.IGuiLine;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ColorTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;
import javax.annotation.Nonnull;
import net.minecraft.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * Proxy panel that hosts the active {@link IToolboxTool}, manages multi-selection marquee &
 * keyboard shortcuts, and feeds unclamped/clamped scroll drivers into {@link CanvasQuestLine}.
 *
 * <p>Fixes upstream {@code PanelToolController.java:121} infinite recursion bug where
 * {@code getCanvas()} called itself instead of returning the canvas field.</p>
 */
public class PanelToolController implements IGuiPanel {
    public static final List<PanelButtonQuest> selected = new ArrayList<>();
    public static final List<IGuiPanel> highlights = new ArrayList<>();

    private CanvasQuestLine cvQuestLine;
    private final IGuiRect transform;
    private boolean enabled = true;

    private final IValueIO<Float> scDriverX;
    private final IValueIO<Float> scDriverY;

    private IToolboxTool activeTool;
    private GuiRectangle selBounds;

    private IGuiLine selLine = new BoxLine();
    private IGuiColor selCol = new GuiColorPulse(0xFFFFFFFF, 0xFF000000, 2F, 0F);
    private IGuiTexture hTex = new ColorTexture(new GuiColorPulse(0x22FFFFFF, 0x77FFFFFF, 2F, 0F));
    private IntPredicate keyDownChecker = PanelToolController::isLwjglKeyDown;

    public PanelToolController(IGuiRect rect, CanvasQuestLine questLine) {
        this.transform = rect;
        this.cvQuestLine = questLine;

        scDriverX = new FloatSimpleIO() {
            @Override
            public void writeValue(Float value) {
                if (activeTool != null && !activeTool.clampScrolling()) {
                    this.v = value;
                } else {
                    this.v = MathHelper.clamp_float(value, 0F, 1F);
                }
            }
        }.setLerp(false, 0.02F);

        scDriverY = new FloatSimpleIO() {
            @Override
            public void writeValue(Float value) {
                if (activeTool != null && !activeTool.clampScrolling()) {
                    this.v = value;
                } else {
                    this.v = MathHelper.clamp_float(value, 0F, 1F);
                }
            }
        }.setLerp(false, 0.02F);
    }

    public static boolean isLwjglKeyDown(int key) {
        return Keyboard.isCreated() && Keyboard.isKeyDown(key);
    }

    public void setKeyDownChecker(IntPredicate checker) {
        this.keyDownChecker = checker != null ? checker : PanelToolController::isLwjglKeyDown;
    }

    public boolean isKeyDown(int key) {
        return keyDownChecker.test(key);
    }

    public void setActiveTool(IToolboxTool tool) {
        if (this.activeTool != null) {
            this.activeTool.disableTool();
        }
        this.activeTool = tool;
        if (tool != null) {
            tool.initTool(cvQuestLine);
        }
    }

    public IToolboxTool getActiveTool() {
        return this.activeTool;
    }

    public void changeCanvas(@Nonnull CanvasQuestLine canvas) {
        this.cvQuestLine = canvas;
        refreshCanvas();
        setActiveTool(getActiveTool());
    }

    public void refreshCanvas() {
        List<PanelButtonQuest> tmp = new ArrayList<>();
        for (PanelButtonQuest b1 : selected) {
            for (PanelButtonQuest b2 : cvQuestLine.getQuestButtons()) {
                if (b1.getStoredValue().getKey().equals(b2.getStoredValue().getKey())) {
                    tmp.add(b2);
                }
            }
        }

        selected.clear();
        selected.addAll(tmp);

        rebuildHighlights();

        if (this.activeTool != null) {
            activeTool.refresh(this.cvQuestLine);
        }
    }

    public CanvasQuestLine getCanvas() {
        return this.cvQuestLine;
    }

    public IQuestLine getQuestLine() {
        return this.cvQuestLine == null ? null : this.cvQuestLine.getQuestLine();
    }

    public IValueIO<Float> getScrollX() {
        return this.scDriverX;
    }

    public IValueIO<Float> getScrollY() {
        return this.scDriverY;
    }

    @Override
    public IGuiRect getTransform() {
        return transform;
    }

    @Override
    public void initPanel() {
    }

    @Override
    public void setEnabled(boolean state) {
        this.enabled = state;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        if (!enabled) return;

        if (activeTool != null) {
            float zs = cvQuestLine.getZoom();
            int lsx = cvQuestLine.getScrollX();
            int lsy = cvQuestLine.getScrollY();
            IGuiRect canvasTransform = cvQuestLine.getTransform();
            int tx = canvasTransform.getX();
            int ty = canvasTransform.getY();
            int smx = (int) ((mx - tx) / zs) + lsx;
            int smy = (int) ((my - ty) / zs) + lsy;

            GL11.glPushMatrix();
            RenderUtils.startScissor(canvasTransform);
            try {
                GL11.glTranslatef(tx - lsx * zs, ty - lsy * zs, 0F);
                GL11.glScalef(zs, zs, 1F);

                if (selBounds != null) {
                    selBounds.w = smx - selBounds.x;
                    selBounds.h = smy - selBounds.y;
                    selLine.drawLine(selBounds, selBounds, 2, selCol, partialTick);
                }

                for (IGuiPanel pn : highlights) {
                    pn.drawPanel(smx, smy, partialTick);
                }

                activeTool.drawCanvas(smx, smy, partialTick);
            } finally {
                RenderUtils.endScissor();
                GL11.glPopMatrix();
            }

            activeTool.drawOverlay(mx, my, partialTick);
        }
    }

    @Override
    public boolean onMouseClick(int mx, int my, int button) {
        if (activeTool != null && this.getTransform().contains(mx, my)) {
            if (activeTool.onMouseClick(mx, my, button)) return true;
            if (activeTool.useSelection()) {
                if (button == 1) {
                    clearSelection();
                    return true;
                } else if (button == 0) {
                    float zs = cvQuestLine.getZoom();
                    int lsx = cvQuestLine.getScrollX();
                    int lsy = cvQuestLine.getScrollY();
                    int tx = cvQuestLine.getTransform().getX();
                    int ty = cvQuestLine.getTransform().getY();
                    int smx = (int) ((mx - tx) / zs) + lsx;
                    int smy = (int) ((my - ty) / zs) + lsy;

                    selBounds = new GuiRectangle(smx, smy, 0, 0);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int button) {
        if (button == 0 && selBounds != null) {
            float zs = cvQuestLine.getZoom();
            int lsx = cvQuestLine.getScrollX();
            int lsy = cvQuestLine.getScrollY();
            int tx = cvQuestLine.getTransform().getX();
            int ty = cvQuestLine.getTransform().getY();
            int smx = (int) ((mx - tx) / zs) + lsx;
            int smy = (int) ((my - ty) / zs) + lsy;
            selBounds.w = smx - selBounds.x;
            selBounds.h = smy - selBounds.y;

            if (selBounds.w < 0) {
                selBounds.x += selBounds.w;
                selBounds.w *= -1;
            }
            if (selBounds.h < 0) {
                selBounds.y += selBounds.h;
                selBounds.h *= -1;
            }

            boolean append = isKeyDown(Keyboard.KEY_LSHIFT) || isKeyDown(Keyboard.KEY_RSHIFT);
            boolean subtract = isKeyDown(Keyboard.KEY_LCONTROL) || isKeyDown(Keyboard.KEY_RCONTROL);

            if (!append && !subtract) {
                selected.clear();
            }

            for (PanelButtonQuest btn : cvQuestLine.getQuestButtons()) {
                if (selBounds.contains(btn.rect.x + btn.rect.w / 2, btn.rect.y + btn.rect.h / 2)
                    || (btn.rect.contains(selBounds.x, selBounds.y) && Math.max(selBounds.w, selBounds.h) < 4)) {
                    if (subtract) {
                        selected.remove(btn);
                        continue;
                    }
                    if (append && selected.contains(btn)) continue;
                    selected.add(btn);
                }
            }

            rebuildHighlights();

            selBounds = null;
            if (activeTool != null) {
                activeTool.onSelection(selected);
            }
        }

        if (activeTool != null) {
            return activeTool.onMouseRelease(mx, my, button);
        }
        return false;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        if (activeTool != null) {
            return activeTool.onMouseScroll(mx, my, scroll);
        }
        return false;
    }

    @Override
    public boolean onKeyTyped(char c, int keycode) {
        if (activeTool != null) {
            if (activeTool.onKeyPressed(c, keycode)) return true;
            if (activeTool.useSelection() && keycode == Keyboard.KEY_A) {
                boolean ctrl = isKeyDown(Keyboard.KEY_LCONTROL) || isKeyDown(Keyboard.KEY_RCONTROL);
                boolean shift = isKeyDown(Keyboard.KEY_LSHIFT) || isKeyDown(Keyboard.KEY_RSHIFT);

                if (ctrl && shift) {
                    clearSelection();
                    return true;
                } else if (ctrl) {
                    selected.clear();
                    selected.addAll(cvQuestLine.getQuestButtons());
                    rebuildHighlights();
                    selBounds = null;
                    activeTool.onSelection(selected);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        if (selBounds != null) return Collections.emptyList();
        if (activeTool != null) return activeTool.getTooltip(mx, my);
        return null;
    }

    public static void clearSelectionState() {
        selected.clear();
        highlights.clear();
    }

    public static void pruneSelection(Collection<UUID> removedIds) {
        if (removedIds == null || removedIds.isEmpty()) {
            return;
        }
        Set<UUID> toRemove = removedIds instanceof Set<UUID> set ? set : new HashSet<>(removedIds);
        selected.removeIf(btn -> toRemove.contains(btn.getStoredValue().getKey()));
        if (selected.isEmpty()) {
            highlights.clear();
            return;
        }
        highlights.removeIf(panel -> {
            IGuiRect rect = panel.getTransform();
            for (PanelButtonQuest btn : selected) {
                if (btn.rect == rect) {
                    return false;
                }
            }
            return true;
        });
    }

    private void clearSelection() {
        selBounds = null;
        selected.clear();
        highlights.clear();
        if (activeTool != null) {
            activeTool.onSelection(selected);
        }
    }

    private void rebuildHighlights() {
        highlights.clear();
        for (PanelButtonQuest btn : selected) {
            highlights.add(new PanelGeneric(btn.rect, hTex));
        }
    }
}
