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
 */
public final class QuestListCanvasModel {
    /** Panel identifier this content is rooted at; also the initial history entry. */
    public static final String PANEL_ID = "betterquesting:quest_list";
    /** Literal title. Lang files are not migrated yet, so this is not a translation key. */
    public static final String DEFAULT_TITLE = "Quest Lines";
    public static final String EMPTY_LABEL = "No quests";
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
    public static final int TITLE_COLOR = 0xFFFFFFFF;
    public static final int NAME_COLOR = 0xFFFFFFFF;
    public static final int ID_COLOR = 0xFF808080;
    public static final int DESCRIPTION_COLOR = 0xFFC0C0C0;
    public static final int NOTICE_COLOR = 0xFF808080;

    private QuestListCanvasModel() {
    }

    /** Renders the snapshot into content-space draw commands; a null snapshot renders empty. */
    public static CanvasModel of(LoginQuestSnapshot snapshot) {
        List<LoginQuestSnapshot.Quest> quests = quests(snapshot);
        int visible = visibleQuestCount(snapshot);
        CanvasModel.Builder builder = CanvasModel.builder()
            .addText(PADDING, PADDING, DEFAULT_TITLE, TITLE_COLOR);
        if (visible == 0) {
            return builder.addText(PADDING, questY(0), EMPTY_LABEL, NOTICE_COLOR).build();
        }
        // visible is bounded by MAX_VISIBLE_QUESTS, so the builder's command bound cannot be hit.
        for (int index = 0; index < visible; index++) {
            LoginQuestSnapshot.Quest quest = quests.get(index);
            int y = questY(index);
            builder.addText(PADDING, y, line(quest.name()), NAME_COLOR);
            builder.addText(
                PADDING + DETAIL_INDENT, y + LINE_HEIGHT, quest.questId().toString(), ID_COLOR);
            builder.addText(
                PADDING + DETAIL_INDENT, y + 2 * LINE_HEIGHT,
                line(quest.description()), DESCRIPTION_COLOR);
        }
        int hidden = hiddenQuestCount(snapshot);
        if (hidden > 0) {
            builder.addText(PADDING, questY(visible), overflowNotice(hidden), NOTICE_COLOR);
        }
        return builder.build();
    }

    /** Returns the content height the rendered commands occupy, padding included. */
    public static int contentHeight(LoginQuestSnapshot snapshot) {
        return lastLineY(visibleQuestCount(snapshot), hiddenQuestCount(snapshot))
            + LINE_HEIGHT + PADDING;
    }

    /** Returns how many quests this model draws, at most {@link #MAX_VISIBLE_QUESTS}. */
    public static int visibleQuestCount(LoginQuestSnapshot snapshot) {
        return Math.min(quests(snapshot).size(), MAX_VISIBLE_QUESTS);
    }

    /** Returns how many quests the command bound left out of the drawn window. */
    public static int hiddenQuestCount(LoginQuestSnapshot snapshot) {
        return quests(snapshot).size() - visibleQuestCount(snapshot);
    }

    private static List<LoginQuestSnapshot.Quest> quests(LoginQuestSnapshot snapshot) {
        return snapshot == null ? List.of() : snapshot.quests();
    }

    /** Content y of a quest block's first line; index {@code 0} also carries the empty label. */
    private static int questY(int index) {
        return PADDING + LINE_HEIGHT + QUEST_SPACING
            + index * (COMMANDS_PER_QUEST * LINE_HEIGHT + QUEST_SPACING);
    }

    private static int lastLineY(int visibleQuests, int hiddenQuests) {
        if (visibleQuests == 0) {
            return questY(0);
        }
        return hiddenQuests > 0
            ? questY(visibleQuests)
            : questY(visibleQuests - 1) + 2 * LINE_HEIGHT;
    }

    /** Flattens one snapshot field into a single bounded, non-empty drawable line. */
    private static String line(String value) {
        if (value == null) {
            return BLANK_FIELD;
        }
        StringBuilder flattened = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            flattened.append(Character.isISOControl(current) ? ' ' : current);
        }
        String stripped = flattened.toString().strip();
        return stripped.isEmpty() ? BLANK_FIELD : truncated(stripped);
    }

    private static String truncated(String value) {
        if (value.length() <= MAX_LINE_LENGTH) {
            return value;
        }
        int end = MAX_LINE_LENGTH - ELLIPSIS.length();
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
