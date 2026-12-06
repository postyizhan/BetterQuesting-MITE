package com.github.postyizhan.betterquesting.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.Chapter;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.Definition;
import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.SearchData;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

class QuestSearchTest {
    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID SECOND = new UUID(0, 2);
    private static final UUID CHAPTER = new UUID(1, 1);

    @Test
    void matchesWholeSubstringsInIndividualFieldsAndUsesUnicodeCodePoints() {
        var data = new SearchData(Map.of(FIRST, definition("ABC 𐐀 Σ", "xyz 中文"),
            SECOND, definition("xy", "yz 中文")), List.of(), Set.of());
        var search = new QuestSearch(source(new AtomicReference<>(data)), UnaryOperator.identity());
        search.refresh();

        search.setQuery("xyz");
        assertEquals(List.of(FIRST), ids(search));
        search.setQuery("xyyz");
        assertTrue(ids(search).isEmpty(), "Title and description have independent substring boundaries");
        search.setQuery("𐐨 ς");
        assertEquals(List.of(FIRST), ids(search));
        search.setQuery("文");
        assertEquals(List.of(FIRST, SECOND), ids(search));
    }

    @Test
    void progressAndRepeatedRefreshesReuseTheIndexedTextUntilDefinitionsChange() {
        var defs = Map.of(FIRST, definition("Iron", "Smelt ore"));
        var chapters = List.of(new Chapter(CHAPTER, "Forge", Set.of(FIRST)));
        var dataset = new AtomicReference<>(new SearchData(defs, chapters, Set.of()));
        AtomicInteger translations = new AtomicInteger();
        var search = new QuestSearch(source(dataset), value -> {
            translations.incrementAndGet();
            return value;
        });
        search.refresh();
        search.setQuery("IRON");
        var initial = search.view();
        assertEquals(List.of(FIRST), ids(search));
        assertFalse(initial.rows().get(0).completed());
        assertTrue(initial.active());
        int indexedValues = translations.get();

        search.refresh();
        assertSame(initial, search.view());
        dataset.set(new SearchData(defs, chapters, Set.of(FIRST)));
        search.refresh();
        assertNotSame(initial, search.view());
        assertTrue(search.view().rows().get(0).completed());
        assertEquals(indexedValues, translations.get());

        dataset.set(new SearchData(Map.of(FIRST, definition("Gold", "Smelt ore")), chapters, Set.of(FIRST)));
        search.refresh();
        assertTrue(ids(search).isEmpty());
        assertTrue(translations.get() > indexedValues);
    }

    @Test
    void remoteCatalogAndSyncedDefinitionsRefreshExistingQueriesAndTheirDestinations() {
        var definitions = new AtomicReference<>(Map.of(FIRST, definition("Start", "Before")));
        var catalog = new AtomicReference<>(new QuestLineCatalog(1,
            List.of(new QuestLineCatalog.Chapter(CHAPTER, "Origin", List.of(FIRST)))));
        var source = new SnapshotQuestLineSource(Optional::empty, Optional::empty, () -> Set.of(SECOND),
            id -> Optional.empty(), () -> Optional.of(catalog.get()), Optional::empty,
            () -> Optional.of(definitions.get()));
        var search = new QuestSearch(source, UnaryOperator.identity());
        search.refresh();
        search.setQuery("ahead");
        assertTrue(ids(search).isEmpty());

        definitions.set(Map.of(SECOND, definition("New quest", "Read ahead")));
        catalog.set(new QuestLineCatalog(2,
            List.of(new QuestLineCatalog.Chapter(CHAPTER, "Route ahead", List.of(SECOND)))));
        search.refresh();

        assertEquals(List.of(new QuestSearch.Result(SECOND, CHAPTER, "New quest", "Route ahead", true)),
            search.view().rows());
        assertEquals(Set.of(SECOND), source.load(CHAPTER).orElseThrow().requirements().keySet());
        search.setQuery("origin");
        assertTrue(ids(search).isEmpty());
    }

    private static List<UUID> ids(QuestSearch search) {
        return search.view().rows().stream().map(QuestSearch.Result::questId).toList();
    }

    private static Definition definition(String title, String description) {
        return new Definition(title, description, List.of());
    }

    private static QuestLineSource source(AtomicReference<SearchData> data) {
        return new QuestLineSource() {
            @Override
            public Optional<Line> load() { return Optional.empty(); }

            @Override
            public SearchData searchData() { return data.get(); }
        };
    }
}
