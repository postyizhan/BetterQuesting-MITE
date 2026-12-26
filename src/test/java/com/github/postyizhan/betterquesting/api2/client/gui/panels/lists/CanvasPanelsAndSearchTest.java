package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasMinimum;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.junit.jupiter.api.Test;

class CanvasPanelsAndSearchTest {
    @Test
    void canvasMinimumTracksChildMaxBounds() {
        CanvasMinimum minimum = new CanvasMinimum(new GuiRectangle(10, 20, 0, 0));
        CanvasEmpty childA = new CanvasEmpty(new GuiRectangle(0, 0, 50, 30));
        CanvasEmpty childB = new CanvasEmpty(new GuiRectangle(40, 10, 80, 60));

        minimum.addPanel(childA);
        minimum.addPanel(childB);
        assertEquals(130, minimum.getTransform().getWidth());
        assertEquals(90, minimum.getTransform().getHeight());
        assertTrue(minimum.getTransform().contains(10, 20));
        assertTrue(minimum.getTransform().contains(139, 109));
        assertFalse(minimum.getTransform().contains(140, 109));

        minimum.removePanel(childB);
        assertEquals(60, minimum.getTransform().getWidth());
        assertEquals(50, minimum.getTransform().getHeight());
        assertFalse(minimum.getTransform().contains(100, 50));
    }

    @Test
    void cullingManagerShowsOnlyOverlappingRegionsAndDynamicPanels() {
        CanvasCullingManager manager = new CanvasCullingManager(100);
        IGuiPanel dynamic = new CanvasEmpty(new GuiRectangle(900, 900, 10, 10));
        IGuiPanel near = new CanvasEmpty(new GuiRectangle(10, 10, 20, 20));
        IGuiPanel far = new CanvasEmpty(new GuiRectangle(500, 500, 20, 20));

        manager.addPanel(dynamic, false);
        manager.addPanel(near, true);
        manager.addPanel(far, true);

        manager.updateVisiblePanels(new GuiRectangle(0, 0, 80, 80));
        List<IGuiPanel> visible = manager.getVisiblePanels();
        assertTrue(visible.contains(dynamic));
        assertTrue(visible.contains(near));
        assertFalse(visible.contains(far));

        manager.updateVisiblePanels(new GuiRectangle(450, 450, 100, 100));
        visible = manager.getVisiblePanels();
        assertTrue(visible.contains(dynamic));
        assertFalse(visible.contains(near));
        assertTrue(visible.contains(far));

        IGuiPanel bgDynamic = new CanvasEmpty(new GuiRectangle(0, 0, 10, 10, 10));
        IGuiPanel fgDynamic = new CanvasEmpty(new GuiRectangle(0, 0, 10, 10, -5));
        manager.addPanel(fgDynamic, false);
        manager.addPanel(bgDynamic, false);
        visible = manager.getVisiblePanels();
        assertTrue(visible.indexOf(bgDynamic) < visible.indexOf(fgDynamic));
    }

    @Test
    void canvasSearchFiltersAndDeduplicatesIncrementallyWithoutGuavaStopwatch() {
        List<String> source = List.of("Alpha", "beta", "ALPHA-2", "Gamma", "alpha");
        List<String> added = new ArrayList<>();
        CanvasSearch<String, String> search = new CanvasSearch<>(new GuiRectangle(0, 0, 200, 100), true) {
            @Override
            protected Iterator<String> getIterator() {
                return source.iterator();
            }

            @Override
            protected void queryMatches(String value, String query, ArrayDeque<String> results) {
                if (value.toLowerCase().contains(query)) {
                    results.add(value.toLowerCase());
                }
            }

            @Override
            protected boolean addResult(String entry, int index, int cachedWidth) {
                added.add(entry);
                addBatchPanel(new CanvasEmpty(new GuiRectangle(0, index * 20, cachedWidth, 16)));
                return true;
            }
        };

        search.setSearchFilter("ALP");
        search.stepSearch();
        assertEquals(List.of("alpha", "alpha-2"), added);
        assertEquals(2, search.getChildren().size());
    }

    @Test
    void scrollingLimitPropagatesWheelEvent() {
        CanvasScrolling scrolling = new CanvasScrolling(new GuiRectangle(0, 0, 100, 50));
        scrolling.addPanel(new CanvasEmpty(new GuiRectangle(0, 0, 100, 200)));
        scrolling.setScrollY(0);
        assertFalse(scrolling.onMouseScroll(10, 10, -1));
        assertTrue(scrolling.onMouseScroll(10, 10, 1));
    }

    @Test
    void canvasScrollingComputesScrollBoundsAndClampsScrollOffset() {
        CanvasScrolling scrolling = new CanvasScrolling(new GuiRectangle(0, 0, 100, 50));
        scrolling.addPanel(new CanvasEmpty(new GuiRectangle(0, 0, 100, 200)));

        assertEquals(150, scrolling.getScrollBounds().getHeight());
        scrolling.setScrollY(75);
        assertEquals(75, scrolling.getScrollY());
        scrolling.setScrollY(999);
        assertEquals(150, scrolling.getScrollY());
        assertTrue(scrolling.onMouseScroll(10, 10, -1));
        assertFalse(scrolling.onMouseScroll(10, 10, 1) && scrolling.getScrollY() == 0);
    }

    @Test
    void canvasScrollingClampsEvenWithUnclampedRawDriver() {
        var rawDriver = new com.github.postyizhan.betterquesting.api2.client.gui.controls.IValueIO<Float>() {
            private float value;
            @Override public Float readValue() { return value; }
            @Override public void writeValue(Float v) { value = v; }
            @Override public Float readValueRaw() { return value; }
            @Override public void writeValueRaw(Float v) { value = v; }
        };
        CanvasScrolling scrolling = new CanvasScrolling(new GuiRectangle(0, 0, 100, 50));
        scrolling.setScrollDriverY(rawDriver);
        scrolling.addPanel(new CanvasEmpty(new GuiRectangle(0, 0, 100, 200)));

        scrolling.setScrollY(999);
        assertEquals(150, scrolling.getScrollY());
        scrolling.setScrollY(-999);
        assertEquals(0, scrolling.getScrollY());
    }
}
