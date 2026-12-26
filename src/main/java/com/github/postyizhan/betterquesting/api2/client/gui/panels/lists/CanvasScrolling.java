package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.FloatSimpleIO;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.ComparatorGuiDepth;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import java.util.Collection;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nonnull;
import net.minecraft.MathHelper;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

public class CanvasScrolling implements IGuiCanvas {
    private final List<IGuiPanel> guiPanels = new CopyOnWriteArrayList<>();
    private final IGuiRect transform;
    private boolean enabled = true;

    protected final GuiRectangle scrollBounds = new GuiRectangle(0, 0, 0, 0);
    protected final GuiRectangle scrollWindow = new GuiRectangle(0, 0, 0, 0);
    protected boolean extendedScroll = false;
    protected boolean zoomMode = false;
    protected int margin = 0;

    protected IValueIO<Float> scrollX;
    protected IValueIO<Float> scrollY;
    protected IValueIO<Float> zoomScale;

    private boolean isDragging = false;
    private boolean hasDragged = false;
    protected int scrollSpeed = (int) (12 * BQ_Settings.scrollMultiplier);

    private float dragSX = 0;
    private float dragSY = 0;
    private int dragMX = 0;
    private int dragMY = 0;
    protected float lsz = 1F;
    protected int lsx = 0;
    protected int lsy = 0;

    private boolean useBlocking = true;
    private final CanvasCullingManager cullingManager = new CanvasCullingManager();
    private boolean requiresSorting;

    public CanvasScrolling(IGuiRect rect) {
        this.transform = rect;
        this.scrollX = new FloatSimpleIO().setLerp(false, 0.02F);
        this.scrollY = new FloatSimpleIO().setLerp(false, 0.02F);
        this.zoomScale = new FloatSimpleIO(1F, 0.2F, 2F)
            .setLerp(BQ_Settings.zoomTimeInMs > 0, BQ_Settings.zoomTimeInMs > 0 ? 1.0F / BQ_Settings.zoomTimeInMs : 0);
    }

    public CanvasScrolling setScrollDriverX(IValueIO<Float> driver) {
        this.scrollX = driver;
        return this;
    }

    public CanvasScrolling setScrollDriverY(IValueIO<Float> driver) {
        this.scrollY = driver;
        return this;
    }

    public CanvasScrolling setZoomDriver(IValueIO<Float> driver) {
        this.zoomScale = driver;
        return this;
    }

    public CanvasScrolling setScrollSpeed(int dx) {
        this.scrollSpeed = dx;
        return this;
    }

    public CanvasScrolling setupAdvanceScroll(boolean scrollToZoom, boolean extendedScroll, int scrollMargin) {
        this.zoomMode = scrollToZoom;
        this.extendedScroll = extendedScroll;
        this.margin = scrollMargin;
        return this;
    }

    public CanvasScrolling enableBlocking(boolean state) {
        this.useBlocking = state;
        return this;
    }

    public IGuiRect getScrollBounds() {
        return this.scrollBounds;
    }

    public int getScrollX() {
        return Math.round(scrollBounds.getX() + scrollBounds.getWidth() * scrollX.readValue());
    }

    public int getScrollY() {
        return Math.round(scrollBounds.getY() + scrollBounds.getHeight() * scrollY.readValue());
    }

    public float getZoom() {
        return zoomScale.readValue();
    }

    public void setScrollX(int sx) {
        if (scrollBounds.getWidth() <= 0) return;
        float norm = MathHelper.clamp_float((sx - scrollBounds.getX()) / (float) scrollBounds.getWidth(), 0F, 1F);
        scrollX.writeValueRaw(norm);
        updatePanelScroll();
    }

    public void setScrollY(int sy) {
        if (scrollBounds.getHeight() <= 0) return;
        float norm = MathHelper.clamp_float((sy - scrollBounds.getY()) / (float) scrollBounds.getHeight(), 0F, 1F);
        scrollY.writeValueRaw(norm);
        updatePanelScroll();
    }

    public void setZoom(float z) {
        zoomScale.writeValueRaw(z);
        lsz = zoomScale.readValue();
        this.refreshScrollBounds();
    }

    @Override
    public void initPanel() {
        this.guiPanels.clear();
        this.cullingManager.reset();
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
    public IGuiRect getTransform() {
        return transform;
    }

    @Nonnull
    @Override
    public List<IGuiPanel> getChildren() {
        return this.guiPanels;
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        float zs = zoomScale.readValue();
        int viewportWidth = (int) Math.ceil(transform.getWidth() / zs);
        int viewportHeight = (int) Math.ceil(transform.getHeight() / zs);

        int tx = transform.getX();
        int ty = transform.getY();

        if (isDragging && (Mouse.isButtonDown(0) || Mouse.isButtonDown(2))) {
            int dx = (int) ((dragMX - mx) / zs);
            int dy = (int) ((dragMY - my) / zs);

            if (scrollBounds.getWidth() > 0) {
                float dsx = dx / (float) scrollBounds.getWidth() + dragSX;
                scrollX.writeValue(dsx);
                if (!hasDragged && Math.abs(dragSX - scrollX.readValue()) > 0.05F) {
                    hasDragged = true;
                }
            }
            if (scrollBounds.getHeight() > 0) {
                float dsy = dy / (float) scrollBounds.getHeight() + dragSY;
                scrollY.writeValue(dsy);
                if (!hasDragged && Math.abs(dragSY - scrollY.readValue()) > 0.05F) {
                    hasDragged = true;
                }
            }
        } else if (isDragging || hasDragged) {
            isDragging = false;
            hasDragged = false;
        }

        if (lsz != zs) {
            boolean zoomIn = lsz < zs;
            if ((zoomIn && !BQ_Settings.zoomInToCursor) || (!zoomIn && !BQ_Settings.zoomOutToCursor)) {
                float change = zs / lsz;
                int csx = getScrollX();
                int csy = getScrollY();
                float swcx = scrollWindow.w / 2F;
                float swcy = scrollWindow.h / 2F;
                swcx -= swcx / change;
                swcy -= swcy / change;

                this.refreshScrollBounds();
                if (scrollBounds.getWidth() > 0) {
                    scrollX.writeValue(((csx + swcx) - scrollBounds.getX()) / (float) scrollBounds.getWidth());
                }
                if (scrollBounds.getHeight() > 0) {
                    scrollY.writeValue(((csy + swcy) - scrollBounds.getY()) / (float) scrollBounds.getHeight());
                }
            } else {
                int csx = getScrollX();
                int csy = getScrollY();
                float swcx = transform.getWidth() > 0 ? (mx - tx) / (float) transform.getWidth() : 0F;
                float swcy = transform.getHeight() > 0 ? (my - ty) / (float) transform.getHeight() : 0F;
                float dw = scrollWindow.getWidth();
                float dh = scrollWindow.getHeight();

                this.refreshScrollBounds();
                dw -= scrollWindow.getWidth();
                dh -= scrollWindow.getHeight();

                if (scrollBounds.getWidth() > 0) {
                    scrollX.writeValue(((csx + swcx * dw) - scrollBounds.getX()) / (float) scrollBounds.getWidth());
                }
                if (scrollBounds.getHeight() > 0) {
                    scrollY.writeValue(((csy + swcy * dh) - scrollBounds.getY()) / (float) scrollBounds.getHeight());
                }
            }
            this.updatePanelScroll();
            lsz = zs;
        } else if (lsx != getScrollX() || lsy != getScrollY()
            || scrollWindow.w != viewportWidth || scrollWindow.h != viewportHeight) {
            this.updatePanelScroll();
        }

        GL11.glPushMatrix();
        RenderUtils.startScissor(transform);
        try {
            GL11.glTranslatef(tx - lsx * zs, ty - lsy * zs, 0F);
            GL11.glScalef(zs, zs, 1F);

            int smx = (int) ((mx - tx) / zs) + lsx;
            int smy = (int) ((my - ty) / zs) + lsy;
            if (!transform.contains(mx, my)) {
                smx = Integer.MIN_VALUE;
                smy = Integer.MIN_VALUE;
            }

            for (IGuiPanel panel : getVisiblePanels()) {
                if (panel.isEnabled() && shouldDrawPanel(panel)) {
                    panel.drawPanel(smx, smy, partialTick);
                }
            }
        } finally {
            RenderUtils.endScissor();
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean onMouseClick(int mx, int my, int click) {
        if (!transform.contains(mx, my)) {
            return false;
        }
        float zs = zoomScale.readValue();
        int smx = (int) ((mx - transform.getX()) / zs) + lsx;
        int smy = (int) ((my - transform.getY()) / zs) + lsy;

        boolean used = false;
        ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (entry.isEnabled() && entry.onMouseClick(smx, smy, click)) {
                used = true;
                break;
            }
        }

        if (!used && (click == 0 || click == 2)) {
            dragSX = scrollX.readValue();
            dragSY = scrollY.readValue();
            dragMX = mx;
            dragMY = my;
            isDragging = true;
            return true;
        }
        return used;
    }

    @Override
    public boolean onMouseRelease(int mx, int my, int click) {
        boolean used = false;
        if (!hasDragged) {
            if (!transform.contains(mx, my)) return false;
            float zs = zoomScale.readValue();
            int smx = (int) ((mx - transform.getX()) / zs) + lsx;
            int smy = (int) ((my - transform.getY()) / zs) + lsy;

            ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
            while (pnIter.hasPrevious()) {
                if (pnIter.previous().onMouseRelease(smx, smy, click)) {
                    used = true;
                    break;
                }
            }
        }

        if (isDragging) {
            if (!Mouse.isButtonDown(0) && !Mouse.isButtonDown(2)) isDragging = false;
            return true;
        }
        return used;
    }

    @Override
    public boolean onMouseScroll(int mx, int my, int scroll) {
        if (scroll == 0 || !transform.contains(mx, my)) return false;

        float zs = zoomScale.readValue();
        int smx = (int) ((mx - transform.getX()) / zs) + lsx;
        int smy = (int) ((my - transform.getY()) / zs) + lsy;

        boolean used = false;
        ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (entry.isEnabled() && entry.onMouseScroll(smx, smy, scroll)) {
                used = true;
                break;
            }
        }

        if (!used) {
            if (zoomMode) {
                float prevZoom = zoomScale.readValueRaw();
                float zoomSpeed = BQ_Settings.zoomSpeed;
                float nextZoom = scroll > 0 ? prevZoom / zoomSpeed : prevZoom * zoomSpeed;
                zoomScale.writeValue(nextZoom);
                used = Float.compare(prevZoom, zoomScale.readValueRaw()) != 0;
            } else if (scrollBounds.getHeight() > 0) {
                float dy = (scroll * scrollSpeed) / (float) scrollBounds.getHeight();
                float cs = scrollY.readValue();
                if (!((dy < 0F && cs <= 0F) || (dy > 0F && cs >= 1F))) {
                    scrollY.writeValue(cs + dy);
                    this.updatePanelScroll();
                    used = true;
                }
            }
        }
        return used;
    }

    @Override
    public boolean onKeyTyped(char c, int keycode) {
        boolean used = false;
        ListIterator<IGuiPanel> pnIter = guiPanels.listIterator(guiPanels.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (entry.isEnabled() && entry.onKeyTyped(c, keycode)) {
                used = true;
                break;
            }
        }
        if (!used && c == 'c') {
            setScrollX(0);
            setScrollY(0);
        }
        return used;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        if (!transform.contains(mx, my) || isDragging) return null;

        float zs = zoomScale.readValue();
        int smx = (int) ((mx - transform.getX()) / zs) + lsx;
        int smy = (int) ((my - transform.getY()) / zs) + lsy;

        List<IGuiPanel> tmpList = getVisiblePanels();
        ListIterator<IGuiPanel> pnIter = tmpList.listIterator(tmpList.size());
        while (pnIter.hasPrevious()) {
            IGuiPanel entry = pnIter.previous();
            if (!entry.isEnabled()) continue;
            List<String> tt = entry.getTooltip(smx, smy);
            if (tt != null && !tt.isEmpty()) return tt;
        }
        return null;
    }

    @Override
    public void addPanel(IGuiPanel panel) {
        addCulledPanel(panel, true);
    }

    public void addCulledPanels(Collection<IGuiPanel> panels, boolean useCulling) {
        if (panels == null) return;
        List<IGuiPanel> filtered = panels.stream().filter(Objects::nonNull).toList();
        if (filtered.isEmpty()) return;
        guiPanels.addAll(filtered);

        int baseDepth = guiPanels.get(0).getTransform().getDepth();
        for (IGuiPanel panel : filtered) {
            if (!requiresSorting && panel.getTransform().getDepth() != baseDepth) {
                requiresSorting = true;
            }
            cullingManager.addPanel(panel, useCulling);
            panel.initPanel();
        }
        if (requiresSorting) {
            guiPanels.sort(ComparatorGuiDepth.INSTANCE);
        }
        this.refreshScrollBounds();
    }

    public void addCulledPanel(IGuiPanel panel, boolean useCulling) {
        if (panel == null || guiPanels.contains(panel)) return;

        guiPanels.add(panel);
        if (!requiresSorting && panel.getTransform().getDepth() != guiPanels.get(0).getTransform().getDepth()) {
            requiresSorting = true;
        }
        if (requiresSorting) {
            guiPanels.sort(ComparatorGuiDepth.INSTANCE);
        }
        cullingManager.addPanel(panel, useCulling);
        panel.initPanel();
        this.refreshScrollBounds();
    }

    @Override
    public boolean removePanel(IGuiPanel panel) {
        boolean b = guiPanels.remove(panel);
        if (b) {
            cullingManager.removePanel(panel);
            this.refreshScrollBounds();
        }
        return b;
    }

    public void refreshScrollBounds() {
        boolean first = true;
        int left = 0;
        int right = 0;
        int top = 0;
        int bottom = 0;

        float zs = zoomScale.readValue();
        for (IGuiPanel panel : guiPanels) {
            IGuiRect t = panel.getTransform();
            if (first) {
                left = t.getX();
                top = t.getY();
                right = left + t.getWidth();
                bottom = top + t.getHeight();
                first = false;
            } else {
                left = Math.min(left, t.getX());
                top = Math.min(top, t.getY());
                right = Math.max(right, t.getX() + t.getWidth());
                bottom = Math.max(bottom, t.getY() + t.getHeight());
            }
        }

        left -= margin;
        right += margin;
        top -= margin;
        bottom += margin;

        right -= (int) Math.ceil(this.getTransform().getWidth() / zs);
        bottom -= (int) Math.ceil(this.getTransform().getHeight() / zs);

        if (extendedScroll) {
            scrollBounds.x = Math.min(left, right);
            scrollBounds.y = Math.min(top, bottom);
            scrollBounds.w = Math.max(left, right) - scrollBounds.x;
            scrollBounds.h = Math.max(top, bottom) - scrollBounds.y;
        } else {
            scrollBounds.x = left;
            scrollBounds.y = top;
            scrollBounds.w = Math.max(0, right - left);
            scrollBounds.h = Math.max(0, bottom - top);
        }

        updatePanelScroll();
    }

    public void updatePanelScroll() {
        lsx = this.getScrollX();
        lsy = this.getScrollY();

        float zs = zoomScale.readValue();
        scrollWindow.x = lsx;
        scrollWindow.y = lsy;
        scrollWindow.w = (int) Math.ceil(transform.getWidth() / zs);
        scrollWindow.h = (int) Math.ceil(transform.getHeight() / zs);

        cullingManager.updateVisiblePanels(scrollWindow);
    }

    @Override
    public void resetCanvas() {
        guiPanels.clear();
        cullingManager.reset();
        requiresSorting = false;
        refreshScrollBounds();
    }

    protected boolean shouldDrawPanel(IGuiPanel panel) {
        return true;
    }

    protected boolean isBlockingEnabled() {
        return useBlocking;
    }

    protected List<IGuiPanel> getVisiblePanels() {
        return useBlocking ? cullingManager.getVisiblePanels() : guiPanels;
    }
}
