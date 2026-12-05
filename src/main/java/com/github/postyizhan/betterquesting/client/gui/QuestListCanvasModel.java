package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.network.sync.LoginQuestSnapshot;
import java.util.List;

/**
 * Pure factory for the minimal read-only quest-list canvas.
 *
 * <p>It turns one already-synchronized {@link LoginQuestSnapshot} into a bounded, deterministic,
 * immutable {@link CanvasModel} in the panel's own content space: a title line, then one name, quest
 * UUID, and description line per quest, in the snapshot's canonical UUID order. Equal snapshot data
 * always yields an equal command list, because every coordinate, colour, and string is derived from
 * the snapshot and the constants below and from nothing else.</p>
 *
 * <h2>Fail-closed behaviour</h2>
 * <ul>
 *   <li>A {@code null} snapshot and a snapshot with no quests both render the title plus
 *       {@link #EMPTY_LABEL}; neither throws.</li>
 *   <li>A field that is blank, or blank once its control characters are flattened, renders as
 *       {@link #BLANK_FIELD} rather than as an empty text command, which the draw seam forbids.</li>
 *   <li>Control characters become spaces, so one snapshot field can never become several drawn lines
 *       or a stray carriage return.</li>
 *   <li>Text longer than {@link #MAX_LINE_LENGTH} is truncated with {@link #ELLIPSIS}, backing off a
 *       UTF-16 surrogate pair rather than splitting it.</li>
 *   <li>More quests than {@link #MAX_VISIBLE_QUESTS} keeps the leading window and reports the
 *       remainder in one notice line, so the {@link CanvasModel#MAX_COMMANDS} bound is respected
 *       without dropping quests silently.</li>
 * </ul>
 *
 * <h2>Deliberately not done here</h2>
 * <p>No font metrics exist in this package, so {@link #MAX_LINE_LENGTH} is a UTF-16 code-unit bound
 * rather than a pixel one, and no wrapping or measurement is attempted; a glyph run that overflows
 * its panel is bounded by the clip scope {@link CanvasDrawTarget#beginClip} opens. Section-sign
 * formatting codes are passed through unchanged, as upstream quest text authors them intentionally.
 * This class also performs no visibility filtering: interpreting
 * {@code EnumQuestVisibility.SECRET}/{@code HIDDEN} needs per-player progress that the client does
 * not hold yet, so a half-correct filter is worse than none, and no player-facing screen consumes
 * this factory yet. Completion state, editing, rewards, resources, and platform calls are all out of
 * scope.</p>
 *
 * <h2>Search</h2>
 * <p>A {@link QuestListSearch} only changes <em>which</em> quests are drawn; it never changes the
 * three-line-per-quest layout or any coordinate contract, and the visible count after filtering is
 * still bounded by {@link #MAX_VISIBLE_QUESTS} for the same {@link CanvasModel#MAX_COMMANDS}
 * reason. The title then carries the query in brackets followed by the total match count, and a
 * query that matches nothing renders {@link #NO_MATCH_LABEL} where the empty list renders
 * {@link #EMPTY_LABEL}.</p>
 *
 * <h2>Theme</h2>
 * <p>A {@link QuestListTheme} supplies <em>only</em> the five text colours. It never changes a
 * coordinate, a string, the command order, or the command count, and the geometry helpers
 * {@link #contentHeight}, {@link #visibleQuestCount} and {@link #hiddenQuestCount} take no theme
 * for that reason. The overloads without a theme use {@link QuestListTheme#DEFAULT}, whose values
 * are the legacy constants below, and a {@code null} theme is treated the same way.</p>
 */
public final class QuestListCanvasModel {
    /** Panel identifier this content is rooted at; also the initial history entry. */
    public static final String PANEL_ID = "betterquesting:quest_list";
    /** Literal title. Lang files are not migrated yet, so this is not a translation key. */
    public static final String DEFAULT_TITLE = "Quest Lines";
    public static final String EMPTY_LABEL = "No quests";
    /** Replaces {@link #EMPTY_LABEL} when a non-empty search matches no quest. */
    public static final String NO_MATCH_LABEL = "No matching quests";
    public static final String BLANK_FIELD = "-";
    /** Three dots rather than U+2026, which the platform font sheet need not carry. */
    public static final String ELLIPSIS = "...";
    /** Maximum UTF-16 code units drawn for one line, including {@link #ELLIPSIS}. */
    public static final int MAX_LINE_LENGTH = 96;
    public static final int COMMANDS_PER_QUEST = 3;
    /** Quests that fit once the title and the overflow notice are reserved a command each. */
    public static final int MAX_VISIBLE_QUESTS =
        (CanvasModel.MAX_COMMANDS - 2) / COMMANDS_PER_QUEST;
    public static final int PADDING = 6;
    public static final int LINE_HEIGHT = 10;
    public static final int QUEST_SPACING = 4;
    public static final int DETAIL_INDENT = 8;
    /** Legacy title colour; same value as {@link QuestListTheme#DEFAULT}. */
    public static final int TITLE_COLOR = 0xFFFFFFFF;
    /** Legacy quest name colour; same value as {@link QuestListTheme#DEFAULT}. */
    public static final int NAME_COLOR = 0xFFFFFFFF;
    /** Legacy quest UUID colour; same value as {@link QuestListTheme#DEFAULT}. */
    public static final int ID_COLOR = 0xFF808080;
    /** Legacy description colour; same value as {@link QuestListTheme#DEFAULT}. */
    public static final int DESCRIPTION_COLOR = 0xFFC0C0C0;
    /** Legacy notice colour; same value as {@link QuestListTheme#DEFAULT}. */
    public static final int NOTICE_COLOR = 0xFF808080;

    private QuestListCanvasModel() {
    }

    /** Renders the snapshot into content-space draw commands; a null snapshot renders empty. */
    public static CanvasModel of(LoginQuestSnapshot snapshot) {
        return of(snapshot, QuestListSearch.empty());
    }

    /**
     * Renders the quests of {@code snapshot} that match {@code search}; a null snapshot or a null
     * search is treated as empty. Uses the {@link QuestListTheme#DEFAULT} colours.
     */
    public static CanvasModel of(LoginQuestSnapshot snapshot, QuestListSearch search) {
        return of(snapshot, search, QuestListTheme.DEFAULT);
    }

    /**
     * Renders the quests of {@code snapshot} that match {@code search} in the colours of
     * {@code theme}; a null snapshot or a null search is treated as empty, and a null theme is
     * treated as {@link QuestListTheme#DEFAULT}. The theme changes colours only: coordinates,
     * texts, and the command sequence are identical to the theme-less overloads.
     */
    public static CanvasModel of(
        LoginQuestSnapshot snapshot, QuestListSearch search, QuestListTheme theme
    ) {
        QuestListTheme resolved = theme == null ? QuestListTheme.DEFAULT : theme;
        QuestListSearch query = search == null ? QuestListSearch.empty() : search;
        return build(snapshot, query, resolved, PADDING, true);
    }

    /** Renders the scrollable region when the title is painted separately in the panel chrome. */
    static CanvasModel body(LoginQuestSnapshot snapshot, int padding, String emptyLabel) {
        return build(snapshot, QuestListSearch.empty(), QuestListTheme.DEFAULT, padding, false, emptyLabel);
    }

    private static CanvasModel build(
        LoginQuestSnapshot snapshot, QuestListSearch query, QuestListTheme theme,
        int padding, boolean includeTitle
    ) {
        return build(snapshot, query, theme, padding, includeTitle, EMPTY_LABEL);
    }

    private static CanvasModel build(
        LoginQuestSnapshot snapshot, QuestListSearch query, QuestListTheme theme,
        int padding, boolean includeTitle, String emptyLabel
    ) {
        List<LoginQuestSnapshot.Quest> quests = query.filter(snapshot);
        int visible = Math.min(quests.size(), MAX_VISIBLE_QUESTS);
        CanvasModel.Builder builder = CanvasModel.builder();
        int firstLineY = padding;
        if (includeTitle) {
            builder.addText(padding, padding, title(query, quests.size()), theme.title());
            firstLineY += LINE_HEIGHT + QUEST_SPACING;
        }
        if (visible == 0) {
            return builder.addText(padding, firstLineY,
                query.isEmpty() ? line(emptyLabel) : NO_MATCH_LABEL, theme.notice()).build();
        }
        // visible is bounded by MAX_VISIBLE_QUESTS, so the builder's command bound cannot be hit.
        for (int index = 0; index < visible; index++) {
            LoginQuestSnapshot.Quest quest = quests.get(index);
            int y = questY(index, firstLineY);
            builder.addText(padding, y, line(quest.name()), theme.name());
            builder.addText(
                padding + DETAIL_INDENT, y + LINE_HEIGHT, quest.questId().toString(), theme.id());
            builder.addText(
                padding + DETAIL_INDENT, y + 2 * LINE_HEIGHT,
                line(quest.description()), theme.description());
        }
        int hidden = quests.size() - visible;
        if (hidden > 0) {
            builder.addText(padding, questY(visible, firstLineY), overflowNotice(hidden), theme.notice());
        }
        return builder.build();
    }

    /** Returns the content height the rendered commands occupy, padding included. */
    public static int contentHeight(LoginQuestSnapshot snapshot) {
        return contentHeight(snapshot, QuestListSearch.empty());
    }

    /** Returns the content height of the filtered rendering, padding included. */
    public static int contentHeight(LoginQuestSnapshot snapshot, QuestListSearch search) {
        return contentHeight(filtered(snapshot, search).size(), PADDING, PADDING + LINE_HEIGHT + QUEST_SPACING);
    }

    static int bodyHeight(LoginQuestSnapshot snapshot, int padding) {
        return contentHeight(QuestListSearch.empty().filter(snapshot).size(), padding, padding);
    }

    private static int contentHeight(int questCount, int padding, int firstLineY) {
        int visible = Math.min(questCount, MAX_VISIBLE_QUESTS);
        return lastLineY(visible, questCount - visible, firstLineY) + LINE_HEIGHT + padding;
    }

    /** Returns how many quests this model draws, at most {@link #MAX_VISIBLE_QUESTS}. */
    public static int visibleQuestCount(LoginQuestSnapshot snapshot) {
        return visibleQuestCount(snapshot, QuestListSearch.empty());
    }

    /** Returns how many matching quests are drawn, at most {@link #MAX_VISIBLE_QUESTS}. */
    public static int visibleQuestCount(LoginQuestSnapshot snapshot, QuestListSearch search) {
        return Math.min(filtered(snapshot, search).size(), MAX_VISIBLE_QUESTS);
    }

    /** Returns how many quests the command bound left out of the drawn window. */
    public static int hiddenQuestCount(LoginQuestSnapshot snapshot) {
        return hiddenQuestCount(snapshot, QuestListSearch.empty());
    }

    /** Returns how many matching quests the command bound left out of the drawn window. */
    public static int hiddenQuestCount(LoginQuestSnapshot snapshot, QuestListSearch search) {
        return filtered(snapshot, search).size() - visibleQuestCount(snapshot, search);
    }

    private static List<LoginQuestSnapshot.Quest> filtered(
        LoginQuestSnapshot snapshot, QuestListSearch search
    ) {
        return (search == null ? QuestListSearch.empty() : search).filter(snapshot);
    }

    /** Content-space title: the default, or the default plus the bracketed query and match count. */
    private static String title(QuestListSearch search, int matchCount) {
        if (search.isEmpty()) {
            return DEFAULT_TITLE;
        }
        return line(DEFAULT_TITLE + " [" + search.query() + "] " + matchCount);
    }

    /** Content y of a quest block's first line; index {@code 0} also carries the empty label. */
    private static int questY(int index, int firstLineY) {
        return firstLineY + index * (COMMANDS_PER_QUEST * LINE_HEIGHT + QUEST_SPACING);
    }

    private static int lastLineY(int visibleQuests, int hiddenQuests, int firstLineY) {
        if (visibleQuests == 0) {
            return firstLineY;
        }
        return hiddenQuests > 0
            ? questY(visibleQuests, firstLineY)
            : questY(visibleQuests - 1, firstLineY) + 2 * LINE_HEIGHT;
    }

    /** Flattens one snapshot field into a single bounded, non-empty drawable line. */
    static String line(String value) {
        return line(value, MAX_LINE_LENGTH);
    }

    static String line(String value, int maxLength) {
        if (value == null) {
            return BLANK_FIELD;
        }
        StringBuilder flattened = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            flattened.append(Character.isISOControl(current) ? ' ' : current);
        }
        String stripped = flattened.toString().strip();
        return stripped.isEmpty() ? BLANK_FIELD : truncated(stripped, maxLength);
    }

    private static String truncated(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        int end = maxLength - ELLIPSIS.length();
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        String head = value.substring(0, end).stripTrailing();
        return head.isEmpty() ? BLANK_FIELD : head + ELLIPSIS;
    }

    private static String overflowNotice(int hiddenQuests) {
        return ELLIPSIS + " " + hiddenQuests
            + (hiddenQuests == 1 ? " more quest" : " more quests") + " not shown";
    }
}
