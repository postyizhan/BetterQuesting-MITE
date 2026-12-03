package com.github.postyizhan.betterquesting.questing.edit;

import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Violation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Locks {@link EditFieldLimits} to its documented order: null, blank, too long, control character,
 * then OK. The caps are supplied by the caller, so the tests do not assert any product policy.
 */
class EditFieldLimitsTest {

    private static final Limits SINGLE_LINE = new Limits(10, false);
    private static final Limits MULTI_LINE = new Limits(10, true);

    @Test
    void nullIsReportedBeforeAnythingElse() {
        assertEquals(Violation.NULL_VALUE, EditFieldLimits.check(null, SINGLE_LINE));
    }

    @Test
    void emptyAndWhitespaceOnlyValuesAreBlank() {
        assertEquals(Violation.BLANK, EditFieldLimits.check("", SINGLE_LINE));
        assertEquals(Violation.BLANK, EditFieldLimits.check("   ", SINGLE_LINE));
        assertEquals(Violation.BLANK, EditFieldLimits.check("\t\n", MULTI_LINE));
    }

    @Test
    void blankIsReportedBeforeTooLong() {
        String blankAndLong = " ".repeat(20);
        assertEquals(Violation.BLANK, EditFieldLimits.check(blankAndLong, SINGLE_LINE));
    }

    @Test
    void lengthIsCountedInCharsAndTheLimitIsInclusive() {
        assertEquals(Violation.OK, EditFieldLimits.check("a".repeat(10), SINGLE_LINE));
        assertEquals(Violation.TOO_LONG, EditFieldLimits.check("a".repeat(11), SINGLE_LINE));
        // Two chars per code point: ten emoji are 20 Java chars and must exceed a cap of 10.
        assertEquals(Violation.TOO_LONG, EditFieldLimits.check("\uD83D\uDE42".repeat(6), SINGLE_LINE),
                "length is counted in char units, not code points");
    }

    @Test
    void controlCharactersAreRejectedInSingleLineFields() {
        assertEquals(Violation.CONTROL_CHARACTER, EditFieldLimits.check("line\nbreak", SINGLE_LINE));
        assertEquals(Violation.CONTROL_CHARACTER, EditFieldLimits.check("tab\there", SINGLE_LINE));
        assertEquals(Violation.CONTROL_CHARACTER, EditFieldLimits.check("a\rb", SINGLE_LINE));
        assertEquals(Violation.CONTROL_CHARACTER, EditFieldLimits.check("nul\u0000here", SINGLE_LINE));
        assertEquals(Violation.CONTROL_CHARACTER, EditFieldLimits.check("esc\u001b", SINGLE_LINE));
    }

    @Test
    void lineBreaksAreAllowedOnlyWhenConfigured() {
        assertEquals(Violation.OK, EditFieldLimits.check("a\nb", MULTI_LINE));
        assertEquals(Violation.OK, EditFieldLimits.check("a\r\nb", MULTI_LINE));
        assertEquals(Violation.OK, EditFieldLimits.check("a\tb", MULTI_LINE));
        assertEquals(Violation.CONTROL_CHARACTER, EditFieldLimits.check("a\u0000b", MULTI_LINE));
    }

    @Test
    void printableUnicodeIsAccepted() {
        assertEquals(Violation.OK, EditFieldLimits.check("任务线 §1 — ok", new Limits(32, false)));
        assertEquals(Violation.OK, EditFieldLimits.check("émoji 🙂", new Limits(32, true)));
    }

    @Test
    void nonPositiveCapsAreRejectedWhenBuildingLimits() {
        assertThrows(IllegalArgumentException.class, () -> new Limits(0, false));
        assertThrows(IllegalArgumentException.class, () -> new Limits(-1, true));
    }

    @Test
    void nullLimitsAreACallerBug() {
        assertThrows(NullPointerException.class, () -> EditFieldLimits.check("x", null));
    }

    @Test
    void orderIsNullThenBlankThenLengthThenControl() {
        assertEquals(Violation.NULL_VALUE, EditFieldLimits.check(null, MULTI_LINE));
        assertEquals(Violation.BLANK, EditFieldLimits.check("  ", MULTI_LINE));
        assertEquals(Violation.TOO_LONG, EditFieldLimits.check("a".repeat(11) + "\u0000", SINGLE_LINE));
        assertEquals(Violation.CONTROL_CHARACTER, EditFieldLimits.check("a\u0000", SINGLE_LINE));
    }
}
