package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One normalized query value for the read-only quest list, plus the predicate it defines.
 *
 * <p>An instance is an immutable, already-normalized string: control characters flattened to
 * spaces, surrounding whitespace stripped, lowercased under {@link Locale#ROOT}, and finally
 * bounded to {@link #MAX_QUERY_LENGTH} UTF-16 code units without splitting a surrogate pair. The
 * length bound is applied after the case mapping, so {@link #query()} never exceeds
 * {@link #MAX_QUERY_LENGTH} even when lowercasing expands a character into several code units.
 * Matching is a plain case-insensitive substring test against a quest's name and description. It is
 * not a fuzzy, tokenized, or transliteration search.</p>
 *
 * <p>This type performs no visibility filtering: a quest the snapshot marks
 * {@code SECRET}/{@code HIDDEN} is matched like any other, because the client does not hold the
 * per-player progress needed to interpret those flags. There are no font metrics here either, so no
 * match is ever highlighted; the model only decides which quests are drawn. Case-insensitivity holds
 * only for {@link Locale#ROOT}'s lowercasing map, so locale-specific special cases such as the
 * Turkish dotted/dotless i are out of scope.</p>
 */
public final class QuestListSearch {
    /** Maximum UTF-16 code units kept for one query, applied after stripping and lowercasing. */
    public static final int MAX_QUERY_LENGTH = 64;

    private static final QuestListSearch EMPTY = new QuestListSearch("");

    private final String query;

    private QuestListSearch(String query) {
        this.query = query;
    }

    /** Returns the shared empty query, which matches every quest. */
    public static QuestListSearch empty() {
        return EMPTY;
    }

    /**
     * Normalizes a raw query. {@code null}, blank, and control-only input all yield the empty
     * query. The length bound is applied after the {@link Locale#ROOT} case mapping.
     */
    public static QuestListSearch of(String rawQuery) {
        if (rawQuery == null) {
            return EMPTY;
        }
        StringBuilder flattened = new StringBuilder(rawQuery.length());
        for (int index = 0; index < rawQuery.length(); index++) {
            char current = rawQuery.charAt(index);
            flattened.append(Character.isISOControl(current) ? ' ' : current);
        }
        String normalized = truncated(flattened.toString().strip().toLowerCase(Locale.ROOT));
        return normalized.isEmpty() ? EMPTY : new QuestListSearch(normalized);
    }

    /** Returns whether this query is blank, in which case every quest matches. */
    public boolean isEmpty() {
        return query.isEmpty();
    }

    /** Returns the normalized query: stripped, lowercased, and bounded. */
    public String query() {
        return query;
    }

    /** Returns the UTF-16 code unit count of the normalized query. */
    public int length() {
        return query.length();
    }

    /**
     * Returns this query with one typed character appended.
     *
     * <p>ISO control characters (the Enter or Tab pressed while typing) and lone surrogates are
     * ignored and yield {@code this}: a single {@code char} can never form a valid surrogate pair,
     * so accepting one would produce ill-formed UTF-16. This also means a supplementary-plane
     * character cannot be typed through this method, because both of its halves arrive alone.</p>
     *
     * <p>Any other character is lowercased and appended to the already-normalized query. Only the
     * new character is case-mapped, with the single-code-unit {@link Character#toLowerCase(char)}
     * mapping, so one append grows the query by at most one code unit. The result is not stripped
     * again because an inner space is a legitimate part of the query, and it is bounded to
     * {@link #MAX_QUERY_LENGTH} exactly like {@link #of(String)}, without splitting a surrogate
     * pair. When nothing changes, {@code this} is returned instead of an equal new value.</p>
     *
     * <p>A result consisting solely of whitespace is equivalent to the empty query and yields the
     * shared {@link #empty()} value, matching {@link #of(String)}; a trailing space after other
     * characters is kept, only the whitespace-only case is special.</p>
     */
    public QuestListSearch appended(char character) {
        if (Character.isISOControl(character) || Character.isSurrogate(character)) {
            return this;
        }
        String appended = truncated(query + Character.toLowerCase(character));
        if (appended.equals(query)) {
            return this;
        }
        return appended.strip().isEmpty() ? EMPTY : new QuestListSearch(appended);
    }

    /**
     * Returns this query with its last Unicode code point removed.
     *
     * <p>The empty query yields {@code this}. A trailing surrogate pair is removed as a whole, so
     * the remainder never keeps a lone surrogate; any other trailing code unit is removed alone.
     * Nothing is stripped or truncated afterwards: removal can only shorten an already-normalized
     * query, and stripping would make a typed space impossible to remove one step at a time. An
     * emptied query yields the shared {@link #empty()} value.</p>
     */
    public QuestListSearch withoutLastCharacter() {
        if (query.isEmpty()) {
            return this;
        }
        int end = query.length() - 1;
        if (end > 0 && Character.isLowSurrogate(query.charAt(end))
            && Character.isHighSurrogate(query.charAt(end - 1))) {
            end--;
        }
        return end == 0 ? EMPTY : new QuestListSearch(query.substring(0, end));
    }

    /**
     * Returns whether {@code quest} matches this query. The empty query matches everything; a
     * {@code null} quest, or a quest whose name and description are both {@code null}, never matches
     * a non-empty query. Matching runs against the text as it is rendered: ISO control characters
     * in a field are treated as spaces, exactly like {@link QuestListCanvasModel} does when drawing
     * the line, so a query containing a space finds a name that contains a line break or tab.
     */
    public boolean matches(LoginQuestSnapshot.Quest quest) {
        if (isEmpty()) {
            return true;
        }
        if (quest == null) {
            return false;
        }
        return contains(quest.name()) || contains(quest.description());
    }

    /**
     * Returns the quests of {@code snapshot} that match this query, in the snapshot's own order.
     * A {@code null} snapshot yields an empty list.
     */
    public List<LoginQuestSnapshot.Quest> filter(LoginQuestSnapshot snapshot) {
        if (snapshot == null) {
            return List.of();
        }
        List<LoginQuestSnapshot.Quest> quests = snapshot.quests();
        List<LoginQuestSnapshot.Quest> matched = new ArrayList<>(quests.size());
        for (LoginQuestSnapshot.Quest quest : quests) {
            if (matches(quest)) {
                matched.add(quest);
            }
        }
        return List.copyOf(matched);
    }

    private boolean contains(String value) {
        return value != null && flatten(value).toLowerCase(Locale.ROOT).contains(query);
    }

    /**
     * Replaces every ISO control character with a space, matching the flattening
     * {@link QuestListCanvasModel#line(String)} applies before drawing. Unlike the rendering path
     * this does not strip, truncate, or substitute blank fields: matching only needs the control
     * characters to count as spaces.
     */
    private static String flatten(String value) {
        StringBuilder flattened = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            flattened.append(Character.isISOControl(current) ? ' ' : current);
        }
        return flattened.toString();
    }

    private static String truncated(String value) {
        if (value.length() <= MAX_QUERY_LENGTH) {
            return value;
        }
        int end = MAX_QUERY_LENGTH;
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof QuestListSearch search && query.equals(search.query);
    }

    @Override
    public int hashCode() {
        return query.hashCode();
    }

    @Override
    public String toString() {
        return "QuestListSearch[" + query + "]";
    }
}
