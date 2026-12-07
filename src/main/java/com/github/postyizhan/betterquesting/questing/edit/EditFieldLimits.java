package com.github.postyizhan.betterquesting.questing.edit;

import java.util.regex.Pattern;

/**
 * Server-side field validation for editor payloads, implementing the plan's
 * "all edit requests pass permission, object-version and field-limit validation" requirement at the
 * field level.
 *
 * <p>The quest book and the transaction share the limits for quest titles and descriptions.
 * Callers validating other fields supply their own {@link Limits}.</p>
 *
 * <p>Checks are applied in this order and the first failure is reported:</p>
 * <ol>
 *   <li>{@link Violation#NULL_VALUE} — {@code value == null};</li>
 *   <li>{@link Violation#BLANK} — {@link String#isBlank()} (empty or only whitespace);</li>
 *   <li>{@link Violation#TOO_LONG} — {@link String#length()} exceeds {@link Limits#maxChars()}
 *       (counted in Java {@code char} units, not code points);</li>
 *   <li>{@link Violation#CONTROL_CHARACTER} — contains a character below {@code U+0020} other than
 *       the line breaks allowed by {@link Limits#allowLineBreaks()} ({@code \n}, {@code \r},
 *       {@code \t});</li>
 *   <li>otherwise {@link Violation#OK}.</li>
 * </ol>
 *
 * <p>Control characters matter for more than display: the same strings travel through the packet
 * layer and are written to NBT, and a stray {@code U+0000} can truncate a C-string on some
 * platforms. Rejecting them at the edit boundary keeps them out of persisted data.</p>
 *
 * <p>This class is stateless and side-effect free.</p>
 */
public final class EditFieldLimits {
    public static final int MAX_ENTRIES_PER_TABLE = 256;
    public static final Limits QUEST_TITLE = new Limits(128, false);
    public static final Limits QUEST_DESCRIPTION = new Limits(4096, true);
    public static final Limits LINE_ICON = new Limits(256, false);
    private static final Pattern ITEM_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private EditFieldLimits() {
    }

    public static boolean validLineName(String name) {
        return check(name, QUEST_TITLE) == Violation.OK && name.codePoints().noneMatch(codePoint ->
            Character.isISOControl(codePoint)
                || (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE));
    }

    public static boolean validLineIcon(String id) {
        return id != null && id.length() <= LINE_ICON.maxChars() && ITEM_ID.matcher(id).matches();
    }

    public static boolean validLineDescription(String description) {
        if (description == null) return false;
        if (description.isEmpty()) return true;
        return check(description, QUEST_DESCRIPTION) == Violation.OK && description.codePoints().noneMatch(codePoint ->
            (Character.isISOControl(codePoint) && codePoint != '\n' && codePoint != '\r' && codePoint != '\t')
                || (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE));
    }

    public static String lineIconOrEmpty(String id) {
        return validLineIcon(id) ? id : "";
    }

    /** Why a field was rejected. */
    public enum Violation {
        /** The value passed validation. */
        OK,
        /** The value was {@code null}. */
        NULL_VALUE,
        /** The value was empty or only whitespace. */
        BLANK,
        /** The value was longer than the configured maximum. */
        TOO_LONG,
        /** The value contained a disallowed control character. */
        CONTROL_CHARACTER
    }

    /**
     * Limits for one field.
     *
     * @param maxChars       maximum accepted length in Java {@code char} units; must be positive
     * @param allowLineBreaks whether {@code \n}, {@code \r} and {@code \t} are accepted (multi-line
     *                        fields such as descriptions) instead of being control characters
     */
    public record Limits(int maxChars, boolean allowLineBreaks) {
        public Limits {
            if (maxChars < 1) {
                throw new IllegalArgumentException("maxChars must be positive: " + maxChars);
            }
        }
    }

    /**
     * Validates one text field.
     *
     * @param value  the field value, possibly {@code null}
     * @param limits the limits to apply
     * @return the first violation, or {@link Violation#OK}
     */
    public static Violation check(String value, Limits limits) {
        if (limits == null) {
            throw new NullPointerException("limits");
        }
        if (value == null) {
            return Violation.NULL_VALUE;
        }
        if (value.isBlank()) {
            return Violation.BLANK;
        }
        if (value.length() > limits.maxChars()) {
            return Violation.TOO_LONG;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= ' ') {
                continue;
            }
            boolean allowed = limits.allowLineBreaks() && (c == '\n' || c == '\r' || c == '\t');
            if (!allowed) {
                return Violation.CONTROL_CHARACTER;
            }
        }
        return Violation.OK;
    }
}
