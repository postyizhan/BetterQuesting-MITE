package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.client.gui.QuestLineSource.SearchData;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Search state shared by the Tasks and Lines tabs of one open quest book. */
public final class QuestSearch {
    static final Limits QUERY_LIMITS = new Limits(QuestListSearch.MAX_QUERY_LENGTH, false);
    private static final int REFRESH_TICKS = 20;

    private final QuestLineSource source;
    private final UnaryOperator<String> translate;
    private String query = "";
    private String foldedQuery = "";
    private Filter filter = Filter.ALL;
    private SearchData data;
    private Index index;
    private View view = new View(List.of(), Set.of(), Set.of(), false);
    private int ticks;

    public QuestSearch(QuestLineSource source, UnaryOperator<String> translate) {
        this.source = source;
        this.translate = translate;
    }

    public void refresh() {
        ticks = 0;
        SearchData current = source.searchData();
        if (current.equals(data)) return;
        if (data == null || !current.quests().equals(data.quests()) || !current.chapters().equals(data.chapters())) {
            index = new Index(current, translate);
        }
        data = current;
        filterResults();
    }

    public void tick() {
        if (++ticks >= REFRESH_TICKS) refresh();
    }

    String query() { return query; }

    void setQuery(String value) {
        query = value;
        String folded = fold(value.strip());
        if (!foldedQuery.equals(folded)) {
            foldedQuery = folded;
            filterResults();
        }
    }

    Filter filter() { return filter; }

    void cycleFilter() {
        filter = switch (filter) {
            case ALL -> Filter.INCOMPLETE;
            case INCOMPLETE -> Filter.COMPLETE;
            case COMPLETE -> Filter.ALL;
        };
        filterResults();
    }

    public View view() { return view; }

    private void filterResults() {
        boolean active = !foldedQuery.isEmpty() || filter != Filter.ALL;
        BitSet candidates = index.candidates(foldedQuery);
        List<Result> rows = new ArrayList<>();
        Set<UUID> matches = new HashSet<>();
        for (int i = candidates.nextSetBit(0); i >= 0; i = candidates.nextSetBit(i + 1)) {
            var quest = index.entries.get(i);
            boolean completed = data.completed().contains(quest.id());
            if ((filter == Filter.COMPLETE && !completed) || (filter == Filter.INCOMPLETE && completed)) continue;
            Chapter chapter = quest.destination(foldedQuery);
            if (chapter != null) {
                rows.add(new Result(quest.id(), chapter.id(), quest.title(), chapter.name(), completed));
                if (active) matches.add(quest.id());
            }
        }
        view = new View(List.copyOf(rows), Set.copyOf(matches), data.completed(), active);
    }

    public record Result(UUID questId, UUID lineId, String title, String lineName, boolean completed) {}

    public record View(List<Result> rows, Set<UUID> matches, Set<UUID> completed, boolean active) {}

    enum Filter {
        ALL("all"), INCOMPLETE("incomplete"), COMPLETE("complete");

        final String key;

        Filter(String key) {
            this.key = "betterquesting.gui.quest_search.filter." + key;
        }
    }

    private static String fold(String value) {
        StringBuilder folded = new StringBuilder(value.length());
        value.codePoints().forEach(codePoint -> folded.appendCodePoint(Character.isISOControl(codePoint) ? ' '
            : Character.toLowerCase(Character.toUpperCase(codePoint))));
        return folded.toString();
    }

    /** Hashed postings for single code points and adjacent pairs. The full strings verify candidates. */
    private static final class Index {
        private static final int BUCKET_BITS = 11;
        private final BitSet[] postings = new BitSet[1 << BUCKET_BITS];
        private final List<Entry> entries = new ArrayList<>();

        Index(SearchData data, UnaryOperator<String> translate) {
            Map<UUID, List<Chapter>> memberships = new HashMap<>();
            for (var chapter : data.chapters()) {
                var entry = Chapter.of(chapter.id(), translate.apply(chapter.name()));
                for (UUID member : chapter.members()) {
                    memberships.computeIfAbsent(member, id -> new ArrayList<>()).add(entry);
                }
            }
            var fallback = List.of(Chapter.of(null, translate.apply(QuestLineSource.ALL_QUESTS_TITLE)));
            for (UUID id : data.quests().keySet().stream().sorted().toList()) {
                var definition = data.quests().get(id);
                String title = translate.apply(definition.title());
                var entry = new Entry(id, title, fold(title), fold(translate.apply(definition.description())),
                    memberships.getOrDefault(id, fallback));
                int ordinal = entries.size();
                addTerms(entry.foldedTitle(), ordinal);
                addTerms(entry.foldedDescription(), ordinal);
                for (var chapter : entry.chapters()) addTerms(chapter.foldedName(), ordinal);
                entries.add(entry);
            }
        }

        private void addTerms(String text, int ordinal) {
            int previous = -1;
            for (int offset = 0; offset < text.length();) {
                int codePoint = text.codePointAt(offset);
                addPosting(bucket(-1, codePoint), ordinal);
                if (previous >= 0) addPosting(bucket(previous, codePoint), ordinal);
                previous = codePoint;
                offset += Character.charCount(codePoint);
            }
        }

        private void addPosting(int bucket, int ordinal) {
            BitSet ids = postings[bucket];
            if (ids == null) postings[bucket] = ids = new BitSet();
            ids.set(ordinal);
        }

        BitSet candidates(String query) {
            if (query.isEmpty()) {
                BitSet all = new BitSet(entries.size());
                all.set(0, entries.size());
                return all;
            }
            int first = query.codePointAt(0);
            int offset = Character.charCount(first);
            BitSet start = postings[bucket(-1, first)];
            if (start == null) return new BitSet();
            BitSet matches = (BitSet) start.clone();
            while (offset < query.length() && !matches.isEmpty()) {
                int second = query.codePointAt(offset);
                BitSet pair = postings[bucket(first, second)];
                if (pair == null) {
                    matches.clear();
                    break;
                }
                matches.and(pair);
                first = second;
                offset += Character.charCount(second);
            }
            return matches;
        }

        private static int bucket(int first, int second) {
            int hash = 0x9E3779B9 * first + second;
            return ((hash ^ (hash >>> 16)) * 0x85EBCA6B) >>> (Integer.SIZE - BUCKET_BITS);
        }
    }

    private record Entry(UUID id, String title, String foldedTitle, String foldedDescription, List<Chapter> chapters) {
        Chapter destination(String query) {
            for (var chapter : chapters) {
                if (chapter.foldedName().contains(query)) return chapter;
            }
            return foldedTitle.contains(query) || foldedDescription.contains(query) ? chapters.get(0) : null;
        }
    }

    private record Chapter(UUID id, String name, String foldedName) {
        static Chapter of(UUID id, String name) {
            return new Chapter(id, name, fold(name));
        }
    }
}
