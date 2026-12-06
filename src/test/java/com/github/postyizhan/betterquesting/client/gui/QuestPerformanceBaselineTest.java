package com.github.postyizhan.betterquesting.client.gui;

import static com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture.LAYOUT_NODES;
import static com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture.LINES;
import static com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture.MATERIALS;
import static com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture.NODES_PER_LAYER;
import static com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture.QUESTS;
import static com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture.lineId;
import static com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture.questId;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.platform.fml.client.TooltipIndexFixture;
import com.github.postyizhan.betterquesting.storage.QuestDatabasePersistence;
import com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture;
import com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture.Loaded;
import java.io.IOException;
import java.lang.ref.Reference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated("Temporarily registers the factories needed for fixture deserialization")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QuestPerformanceBaselineTest {
    private static final int SAMPLES = 3;
    private static final int MEMORY_COPIES = 16;
    // Three times the largest local median across three calibration runs, rounded up.
    // See docs/handoff.md §12.179 for the fixture, measurements and rounding units.
    private static final long LOAD_LIMIT_NANOS = 310_000_000;  // 100.427 ms, round up to 10 ms
    private static final long LAYOUT_LIMIT_NANOS = 7_000_000; // 2.149 ms, round up to 1 ms
    private static final long SEARCH_LIMIT_NANOS = 1_000_000; // 0.267 ms, round up to 1 ms
    private static final long TOOLTIP_LIMIT_NANOS = 2_000;    // 0.600 µs, round up to 1 µs

    private static final String MISSING_QUERY = "missing constellation";
    private static final List<Query> QUERIES = List.of(
        new Query("QUEST 0417", 1), new Query("station 0731", 1), new Query("chapter 010", 5),
        new Query("q", QUESTS), new Query(MISSING_QUERY, 0)
    );

    private QuestPerformanceFixture fixture;
    private Loaded loaded;
    private long suiteStart;

    @BeforeAll
    void writeFixture(@TempDir Path directory) throws IOException {
        suiteStart = System.nanoTime();
        fixture = QuestPerformanceFixture.writeTo(directory);
        System.out.printf(Locale.ROOT, "QuestDatabase.json %,d bytes%n",
            Files.size(directory.resolve(QuestDatabasePersistence.PATH)));
        loaded = fixture.load();
    }

    @AfterAll
    void reportSuiteTime() {
        System.out.printf(Locale.ROOT, "Performance scenarios including fixture setup %.3f ms%n",
            millis(System.nanoTime() - suiteStart));
    }

    @Test
    void loadsAndIndexesOneThousandQuestsInTwoHundredLines() throws IOException {
        loadAndIndex(); // Warm both index builders before collecting samples.
        var samples = new ArrayList<LoadSample>(SAMPLES);
        for (int i = 0; i < SAMPLES; i++) {
            samples.add(loadAndIndex());
        }
        samples.sort(Comparator.comparingLong(LoadSample::total));
        var sample = samples.get(SAMPLES / 2);
        long total = sample.total();
        System.out.printf(Locale.ROOT,
            "Load phases (ms) read/parse=%.6f validation=%.6f apply=%.6f searchIndex=%.6f tooltipIndex=%.6f%n",
            millis(sample.read()), millis(sample.validation()), millis(sample.apply()),
            millis(sample.searchIndex()), millis(sample.tooltipIndex()));
        assertWithinBudget("load and index", total, LOAD_LIMIT_NANOS);
        estimateRetainedIndexMemory();
    }

    @Test
    void laysOutAndProjectsFiveHundredNodes() {
        var line = databaseSource(loaded).load(lineId(0)).orElseThrow();
        var theme = BQTheme.DEFAULT;
        var viewport = new CanvasRect(20, 30, 640, 360);
        int columns = LAYOUT_NODES / NODES_PER_LAYER;
        double lastX = viewport.x() + theme.padding() + (columns - 1) * (theme.nodeWidth() + theme.columnGap());
        int warmups = 5;
        long[] samples = new long[SAMPLES];
        for (int i = 0; i < warmups + SAMPLES; i++) {
            long start = System.nanoTime();
            var layout = new QuestLineLayout(line.requirements(), theme, line.order());
            var nodes = layout.project(viewport, 1, 0, 0);
            long elapsed = System.nanoTime() - start;
            assertEquals(LAYOUT_NODES, nodes.size());
            assertEquals(lastX, nodes.get(questId(LAYOUT_NODES - 1)).x());
            if (i >= warmups) samples[i - warmups] = elapsed;
        }
        assertWithinBudget("500-node layout and projection", median(samples), LAYOUT_LIMIT_NANOS);
    }

    @Test
    void queriesOneThousandQuestsWithoutRebuildingTheIndex() {
        var translations = new AtomicInteger();
        var search = new QuestSearch(databaseSource(loaded), text -> {
            translations.incrementAndGet();
            return text;
        });
        search.refresh();
        assertEquals(QUESTS, search.view().rows().size());
        int indexedTranslations = translations.get();
        assertTrue(indexedTranslations > 0, "Initial index build must exercise the translation counter");
        int warmupRounds = 12;
        long[][] samples = new long[QUERIES.size()][SAMPLES];
        for (int round = 0; round < warmupRounds + SAMPLES; round++) {
            for (int i = 0; i < QUERIES.size(); i++) {
                Query query = QUERIES.get(i);
                long start = System.nanoTime();
                search.setQuery(query.text());
                long elapsed = System.nanoTime() - start;
                assertEquals(query.matches(), search.view().rows().size(), query.text());
                if (round >= warmupRounds) samples[i][round - warmupRounds] = elapsed;
            }
        }

        assertAll(
            () -> {
                for (int i = 0; i < QUERIES.size(); i++) {
                    assertWithinBudget("query " + QUERIES.get(i).text(), median(samples[i]), SEARCH_LIMIT_NANOS);
                }
            },
            () -> assertEquals(indexedTranslations, translations.get(),
                "Queries translated definition text again and rebuilt the index")
        );
    }

    @Test
    void looksUpTooltipMatchesForOneItemAtATime() {
        var index = new TooltipIndexFixture(loaded.quests());
        assertLookup("tooltip exact", index.lookup(0, 0), 8);
        assertLookup("tooltip wildcard", index.lookup(1, 3), 8);
        assertLookup("tooltip miss", index.lookup(MATERIALS, 0), 0);
    }

    private LoadSample loadAndIndex() throws IOException {
        var fresh = fixture.load();
        long start = System.nanoTime();
        var search = new QuestSearch(databaseSource(fresh), UnaryOperator.identity());
        search.refresh();
        long searchEnd = System.nanoTime();
        var tooltip = new TooltipIndexFixture(fresh.quests());
        long tooltipEnd = System.nanoTime();

        assertEquals(QUESTS, fresh.quests().size());
        assertEquals(LINES, fresh.lines().size());
        assertEquals(LAYOUT_NODES, fresh.lines().get(lineId(0)).size());
        assertEquals(QUESTS, search.view().rows().size());
        assertEquals(8, tooltip.lookup(0, 0).getAsInt());
        return new LoadSample(fresh.readNanos(), fresh.validationNanos(), fresh.applyNanos(),
            searchEnd - start, tooltipEnd - searchEnd);
    }

    private void estimateRetainedIndexMemory() {
        // Share loaded definitions and their snapshot across copies. Drop the initial unfiltered results.
        var data = databaseSource(loaded).searchData();
        QuestLineSource source = new QuestLineSource() {
            @Override public Optional<Line> load() { return Optional.empty(); }
            @Override public SearchData searchData() { return data; }
        };
        long[] searchBytes = new long[SAMPLES];
        long[] tooltipBytes = new long[SAMPLES];
        for (int sample = 0; sample < SAMPLES; sample++) {
            var searches = new ArrayList<QuestSearch>(MEMORY_COPIES);
            var tooltips = new ArrayList<TooltipIndexFixture>(MEMORY_COPIES);
            long before = usedHeapAfterGc();
            for (int i = 0; i < MEMORY_COPIES; i++) {
                var search = new QuestSearch(source, UnaryOperator.identity());
                search.refresh();
                search.setQuery(MISSING_QUERY);
                searches.add(search);
            }
            long withSearch = usedHeapAfterGc();
            for (int i = 0; i < MEMORY_COPIES; i++) {
                tooltips.add(new TooltipIndexFixture(loaded.quests()));
            }
            long withBoth = usedHeapAfterGc();
            Reference.reachabilityFence(searches);
            Reference.reachabilityFence(tooltips);
            searchBytes[sample] = (withSearch - before) / MEMORY_COPIES;
            tooltipBytes[sample] = (withBoth - withSearch) / MEMORY_COPIES;
        }
        System.out.printf(Locale.ROOT, "Retained heap estimate (KiB/index) search=%.2f tooltip=%.2f%n",
            median(searchBytes) / 1024.0, median(tooltipBytes) / 1024.0);
    }

    private static long usedHeapAfterGc() {
        System.gc();
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static QuestLineSource databaseSource(Loaded data) {
        return new DatabaseQuestLineSource(data.quests(), data.lines(), null);
    }

    private static void assertLookup(String name, IntSupplier lookup, int expected) {
        for (int i = 0; i < 100; i++) {
            assertEquals(expected, lookup.getAsInt());
        }
        long[] samples = new long[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            long start = System.nanoTime();
            int matches = lookup.getAsInt();
            samples[i] = System.nanoTime() - start;
            assertEquals(expected, matches);
        }
        assertWithinBudget(name, median(samples), TOOLTIP_LIMIT_NANOS);
    }

    private static long median(long[] samples) {
        Arrays.sort(samples);
        return samples[samples.length / 2];
    }

    private static void assertWithinBudget(String scenario, long nanos, long limit) {
        String report = String.format(Locale.ROOT, "%s %.6f ms (limit < %.6f ms)",
            scenario, millis(nanos), millis(limit));
        System.out.println(report);
        assertTrue(nanos < limit, report);
    }

    private static double millis(long nanos) {
        return nanos / 1_000_000.0;
    }

    private record Query(String text, int matches) {}

    private record LoadSample(long read, long validation, long apply, long searchIndex, long tooltipIndex) {
        long total() {
            return read + validation + apply + searchIndex + tooltipIndex;
        }
    }
}
