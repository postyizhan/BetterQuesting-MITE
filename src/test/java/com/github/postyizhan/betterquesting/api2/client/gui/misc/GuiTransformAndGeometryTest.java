package com.github.postyizhan.betterquesting.api2.client.gui.misc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GuiTransformAndGeometryTest {
    @Test
    void transformAnchorsAndPaddingComputeNestedBounds() {
        GuiRectangle root = new GuiRectangle(10, 20, 200, 100);
        GuiTransform halfRight = new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(4, 6, 8, 10), 2);
        halfRight.setParent(root);

        assertEquals(114, halfRight.getX());
        assertEquals(26, halfRight.getY());
        assertEquals(88, halfRight.getWidth());
        assertEquals(84, halfRight.getHeight());
        assertTrue(halfRight.contains(114, 26));
        assertFalse(halfRight.contains(202, 26));
        assertFalse(halfRight.contains(114, 110));
    }

    @Test
    void transformFixedOffsetConstructorNormalizesAndPositions() {
        GuiRectangle root = new GuiRectangle(0, 0, 100, 80);
        GuiTransform centered = new GuiTransform(GuiAlign.MID_CENTER, -20, -10, 40, 20, 5);
        centered.setParent(root);

        assertEquals(30, centered.getX());
        assertEquals(30, centered.getY());
        assertEquals(40, centered.getWidth());
        assertEquals(20, centered.getHeight());
        assertEquals(5, centered.getDepth());

        // Odd-sized parent: edge-derived extent must stay strictly within [0, 101).
        GuiRectangle oddRoot = new GuiRectangle(0, 0, 101, 101);
        GuiTransform oddRight = new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(0, 0, 0, 0), 0);
        oddRight.setParent(oddRoot);
        assertEquals(51, oddRight.getX());
        assertEquals(50, oddRight.getWidth());
        assertEquals(101, oddRight.getX() + oddRight.getWidth());
        assertFalse(oddRight.contains(101, 10));
    }

    @Test
    void guiAlignQuickAnchorMergesRegions() {
        GuiAnchor merged = GuiAlign.quickAnchor(GuiAlign.TOP_RIGHT, GuiAlign.BOTTOM_CENTER);
        assertEquals(0.5F, merged.getX());
        assertEquals(0F, merged.getY());
        assertEquals(1F, merged.getZ());
        assertEquals(1F, merged.getW());
    }

    @Test
    void proxyRectFollowsHotSwappedTarget() {
        GuiRectangle first = new GuiRectangle(5, 6, 10, 12, 1);
        GuiRectangle second = new GuiRectangle(20, 30, 40, 50, 3);
        ProxyRect proxy = new ProxyRect(first);

        assertEquals(5, proxy.getX());
        assertEquals(10, proxy.getWidth());
        proxy.changeReference(second);
        assertEquals(20, proxy.getX());
        assertEquals(50, proxy.getHeight());
        assertEquals(3, proxy.getDepth());
    }

    @Test
    void guiRectLerpSnapAndDurationBehavior() {
        GuiRectangle start = new GuiRectangle(0, 0, 10, 10);
        GuiRectangle target = new GuiRectangle(100, 50, 30, 20);
        GuiRectLerp lerp = new GuiRectLerp(start);

        assertTrue(lerp.isIdle());
        lerp.lerpTo(target, 0);
        assertSame(target, lerp.getProxyRect().getParent() == null ? target : null);
        assertEquals(0, lerp.getX());

        lerp.snapTo(target);
        assertTrue(lerp.isIdle());
        assertEquals(100, lerp.getX());
        assertEquals(50, lerp.getY());
        assertEquals(30, lerp.getWidth());
        assertEquals(20, lerp.getHeight());
    }

    @Test
    void comparatorGuiDepthSortsDescendingDepth() {
        List<IGuiPanel> panels = new ArrayList<>();
        panels.add(stubPanel(new GuiRectangle(0, 0, 1, 1, 1)));
        panels.add(stubPanel(new GuiRectangle(0, 0, 1, 1, 10)));
        panels.add(stubPanel(new GuiRectangle(0, 0, 1, 1, -2)));

        panels.sort(ComparatorGuiDepth.INSTANCE);

        assertEquals(10, panels.get(0).getTransform().getDepth());
        assertEquals(1, panels.get(1).getTransform().getDepth());
        assertEquals(-2, panels.get(2).getTransform().getDepth());
    }

    private static IGuiPanel stubPanel(IGuiRect rect) {
        return new IGuiPanel() {
            @Override
            public IGuiRect getTransform() {
                return rect;
            }

            @Override
            public void initPanel() {
            }

            @Override
            public void setEnabled(boolean state) {
            }

            @Override
            public boolean isEnabled() {
                return true;
            }

            @Override
            public void drawPanel(int mx, int my, float partialTick) {
            }

            @Override
            public boolean onMouseClick(int mx, int my, int button) {
                return false;
            }

            @Override
            public boolean onMouseRelease(int mx, int my, int button) {
                return false;
            }

            @Override
            public boolean onMouseScroll(int mx, int my, int scroll) {
                return false;
            }

            @Override
            public boolean onKeyTyped(char c, int keycode) {
                return false;
            }

            @Override
            public List<String> getTooltip(int mx, int my) {
                return List.of();
            }
        };
    }
}
