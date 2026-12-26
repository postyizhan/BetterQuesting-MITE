package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/**
 * Incremental search canvas ported from upstream {@code CanvasSearch}, using
 * {@link System#nanoTime()} instead of Guava 15+'s {@code Stopwatch.createStarted()} (absent in
 * Guava 14.0 on MITE's runtime classpath).
 */
public abstract class CanvasSearch<T, E> extends CanvasScrolling {
    private static final long SEARCH_BUDGET_NANOS = 10_000_000L;

    private String searchTerm = "";
    private Iterator<E> searching = null;
    private int resultWidth = 256;
    private int searchIdx = 0;
    private ArrayDeque<T> pendingResults = new ArrayDeque<>();
    private final Set<T> seenResults = new LinkedHashSet<>();
    private final boolean deduplicate;
    private final List<IGuiPanel> batch = new LinkedList<>();

    public CanvasSearch(IGuiRect rect, boolean deduplicate) {
        super(rect);
        this.deduplicate = deduplicate;
    }

    public CanvasSearch(IGuiRect rect) {
        this(rect, false);
    }

    public void setSearchFilter(String text) {
        this.searchTerm = text == null ? "" : text.toLowerCase();
        refreshSearch();
    }

    @Override
    public void initPanel() {
        super.initPanel();
        refreshSearch();
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        updateSearch();
        updateResults();
        super.drawPanel(mx, my, partialTick);
    }

    public void refreshSearch() {
        this.resetCanvas();
        this.searchIdx = 0;
        this.searching = getIterator();
        this.resultWidth = this.getTransform().getWidth();
        this.pendingResults.clear();
        this.seenResults.clear();
    }

    /** Advances one incremental search batch without invoking OpenGL rendering. */
    public void stepSearch() {
        updateSearch();
        updateResults();
    }

    private void updateSearch() {
        if (searching == null) {
            return;
        }
        if (!searching.hasNext()) {
            searching = null;
            return;
        }

        long startNs = System.nanoTime();
        ArrayDeque<T> slice = new ArrayDeque<>();
        while (searching.hasNext() && (System.nanoTime() - startNs) < SEARCH_BUDGET_NANOS) {
            E entry = searching.next();
            if (entry != null) {
                queryMatches(entry, searchTerm, slice);
            }
        }

        if (deduplicate) {
            for (T candidate : slice) {
                if (seenResults.add(candidate)) {
                    pendingResults.add(candidate);
                }
            }
        } else {
            pendingResults.addAll(slice);
        }
    }

    private void updateResults() {
        if (pendingResults.isEmpty()) {
            return;
        }

        long startNs = System.nanoTime();
        batch.clear();
        while (!pendingResults.isEmpty() && (System.nanoTime() - startNs) < SEARCH_BUDGET_NANOS) {
            if (addResult(pendingResults.poll(), searchIdx, resultWidth)) {
                searchIdx++;
            }
        }

        int currentScrollY = this.getScrollY();
        addCulledPanels(batch, true);
        if (this.getScrollY() > currentScrollY) {
            this.setScrollY(currentScrollY);
            updatePanelScroll();
        }
        batch.clear();
    }

    protected void addBatchPanel(IGuiPanel panel) {
        if (panel != null) {
            batch.add(panel);
        }
    }

    protected abstract Iterator<E> getIterator();

    protected abstract void queryMatches(E value, String query, final ArrayDeque<T> results);

    protected abstract boolean addResult(T entry, int index, int cachedWidth);
}
