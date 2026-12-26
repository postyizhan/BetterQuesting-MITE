package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.ComparatorGuiDepth;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public class CanvasCullingManager {
    private final List<IGuiPanel> dynamicPanels = new ArrayList<>();
    private final Map<String, RegionInfo> panelRegions = new HashMap<>();
    private final List<IGuiPanel> cachedPanels = new CopyOnWriteArrayList<>();
    private final Map<IGuiPanel, Integer> panelOrder = new IdentityHashMap<>();
    private int nextPanelOrder;

    private final int gridSize;

    public CanvasCullingManager() {
        this(128);
    }

    public CanvasCullingManager(int gridSize) {
        this.gridSize = gridSize;
    }

    public void reset() {
        dynamicPanels.clear();
        panelRegions.clear();
        cachedPanels.clear();
        panelOrder.clear();
        nextPanelOrder = 0;
    }

    public void addPanel(IGuiPanel panel, boolean useBlocks) {
        if (!panelOrder.containsKey(panel)) panelOrder.put(panel, nextPanelOrder++);
        if (!useBlocks) {
            if (!dynamicPanels.contains(panel)) {
                dynamicPanels.add(panel);
                cachedPanels.add(panel);
                sortCachedPanels();
            }
            return;
        }

        int x = panel.getTransform().getX();
        int y = panel.getTransform().getY();
        int gx = (x - ((x % gridSize) + gridSize) % gridSize) / gridSize;
        int gy = (y - ((y % gridSize) + gridSize) % gridSize) / gridSize;
        String key = gx + "," + gy;

        RegionInfo cbl = panelRegions.get(key);
        if (cbl != null) {
            if (!cbl.panels.contains(panel)) {
                cbl.panels.add(panel);
                cbl.expandTo(panel.getTransform());
                if (cbl.enabled) {
                    cachedPanels.add(panel);
                    sortCachedPanels();
                }
            }
        } else {
            cbl = new RegionInfo(gx, gy, gridSize);
            cbl.expandTo(panel.getTransform());
            cbl.panels.add(panel);
            panelRegions.put(key, cbl);
        }
    }

    public void removePanel(IGuiPanel panel) {
        if (!dynamicPanels.remove(panel)) {
            for (RegionInfo cbl : panelRegions.values()) {
                if (cbl.panels.remove(panel)) {
                    cbl.refreshBounds();
                    cachedPanels.remove(panel);
                    break;
                }
            }
        } else {
            cachedPanels.remove(panel);
        }
        panelOrder.remove(panel);
    }

    public List<IGuiPanel> getVisiblePanels() {
        return cachedPanels;
    }

    public void updateVisiblePanels(IGuiRect region) {
        boolean changed = false;
        for (RegionInfo cb : panelRegions.values()) {
            boolean prevState = cb.enabled;
            cb.enabled = overlapCheck(cb.rect, region);
            if (prevState != cb.enabled) {
                if (cb.enabled) {
                    cachedPanels.addAll(cb.panels);
                } else {
                    cachedPanels.removeAll(cb.panels);
                }
                changed = true;
            }
        }
        if (changed) {
            sortCachedPanels();
        }
    }

    private void sortCachedPanels() {
        cachedPanels.sort((first, second) -> {
            int depth = ComparatorGuiDepth.INSTANCE.compare(first, second);
            return depth != 0 ? depth : Integer.compare(panelOrder.get(first), panelOrder.get(second));
        });
    }

    private static boolean overlapCheck(IGuiRect rect1, IGuiRect rect2) {
        if (rect1.getX() + rect1.getWidth() < rect2.getX() || rect1.getX() > rect2.getX() + rect2.getWidth()) {
            return false;
        }
        return rect1.getY() + rect1.getHeight() >= rect2.getY() && rect1.getY() <= rect2.getY() + rect2.getHeight();
    }

    private static class RegionInfo {
        private final List<IGuiPanel> panels = new ArrayList<>();
        private boolean enabled = false;
        private final GuiRectangle rect;

        private RegionInfo(int blockX, int blockY, int gridSize) {
            this.rect = new GuiRectangle(blockX * gridSize, blockY * gridSize, gridSize, gridSize);
        }

        private void expandTo(IGuiRect transform) {
            int minX = Math.min(rect.x, transform.getX());
            int minY = Math.min(rect.y, transform.getY());
            int maxX = Math.max(rect.x + rect.w, transform.getX() + transform.getWidth());
            int maxY = Math.max(rect.y + rect.h, transform.getY() + transform.getHeight());
            rect.x = minX;
            rect.y = minY;
            rect.w = maxX - minX;
            rect.h = maxY - minY;
        }

        private void refreshBounds() {
            boolean set = false;
            int minX = 0;
            int minY = 0;
            int maxX = 0;
            int maxY = 0;

            for (IGuiPanel pan : panels) {
                IGuiRect t = pan.getTransform();
                if (!set) {
                    set = true;
                    minX = t.getX();
                    minY = t.getY();
                    maxX = minX + t.getWidth();
                    maxY = minY + t.getHeight();
                } else {
                    minX = Math.min(minX, t.getX());
                    minY = Math.min(minY, t.getY());
                    maxX = Math.max(maxX, t.getX() + t.getWidth());
                    maxY = Math.max(maxY, t.getY() + t.getHeight());
                }
            }

            rect.x = minX;
            rect.y = minY;
            rect.w = maxX - minX;
            rect.h = maxY - minY;
        }
    }
}
