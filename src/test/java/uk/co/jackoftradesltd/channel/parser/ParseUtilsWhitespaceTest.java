/*
 * Copyright (c) 1987-2022 Angband contributors.
 *
 * This work is free software; you can redistribute it and/or modify it
 * under the terms of either:
 *
 * a) the GNU General Public License as published by the Free Software
 *    Foundation, version 2, or
 *
 * b) the Angband licence:
 *    This software may be copied and distributed for educational, research,
 *    and not for profit purposes provided that this copyright and statement
 *    are included in all such copies.  Other copyrights may also apply.
 *
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2026
 */

package uk.co.jackoftradesltd.channel.parser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the whitespace side of {@link ParseUtils}: {@code cTrimFront}, and the
 * leading-whitespace skip of the fixed-base and base 0 forms of {@code parseIntString}.
 *
 * <p>The whitespace set is C's {@code isspace} in the C locale: space, {@code \t}, {@code \n},
 * vertical tab ({@code \u000B}), {@code \f} and {@code \r}. {@code strtol} skips exactly that set
 * before the sign, so the number rows below are the results of {@code strtol(text, &end, 10)}
 * compiled and run from C on 2026-10-28 (a leading run of whitespace is skipped; text of nothing
 * but whitespace, or whitespace between the sign and the digits, reads no digit and is refused).
 * The trimmer rows come from the definition of the set, as C has no function that returns a trimmed
 * copy.
 *
 * <p>Class ParseUtilsWhitespaceTest coded before 261228 (tests of the removed trimmers and
 * {@code onlyCSpace} dropped, and their whitespace rows moved to {@code cTrimFront}, 261228).
 *
 * @author Rowan Crowther
 */
class ParseUtilsWhitespaceTest {

    private static int base10(String text) {
        return ParseUtils.parseIntString("Artifact", text, 7, "artifact.txt", "Min", ParseUtils.Radix.DECIMAL);
    }

    private static int base0(String text) {
        return ParseUtils.parseIntString("Artifact", text, 7, "artifact.txt", "level");
    }

    @ParameterizedTest(name = "[{index}] whitespace {0} is skipped")
    @ValueSource(strings = {"", " ", "\t", "\n", "\u000B", "\f", "\r", " \t\n\u000B\f\r", "\r\n", "          "})
    void cTrimFrontSkipsEveryCWhitespaceCharacter(String space) {
        assertEquals("", ParseUtils.cTrimFront(space));
        assertEquals("x", ParseUtils.cTrimFront(space + "x"));
    }

    @ParameterizedTest(name = "[{index}] \"{0}\" has nothing to skip")
    @ValueSource(strings = {"a", "0", "-", "a ", "a\n", "a b", "\u0000"})
    void cTrimFrontLeavesTextWithNoLeadingWhitespaceAlone(String text) {
        assertEquals(text, ParseUtils.cTrimFront(text));
    }

    @Test
    void cTrimFrontLeavesTheRear() {
        assertEquals("x \t", ParseUtils.cTrimFront(" \t\n x \t"));
    }

    @Test
    void cTrimFrontOfNullIsNull() {
        assertNull(ParseUtils.cTrimFront(null));
    }

    @ParameterizedTest(name = "[{index}] a character beyond ASCII {0} is not trimmed")
    @ValueSource(strings = {" x ", " x ", "　x　"})
    void cTrimFrontLeavesNonAsciiSpacesAlone(String text) {
        assertEquals(text, ParseUtils.cTrimFront(text));
    }

    @ParameterizedTest(name = "[{index}] fixed base 10 reads \"{0}\" as {1}")
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "`\t 5`|5",
            "` \n7`|7",
            "`\u000B\f\r9`|9",
            "`  -5`|-5",
            "`  +5`|5",
            "`\t 010`|10",
            "`5 `|5"
    })
    void fixedBaseSkipsLeadingCWhitespaceAsStrtolDoes(String text, int expected) {
        assertEquals(expected, base10(text));
    }

    @ParameterizedTest(name = "[{index}] fixed base 10 refuses \"{0}\"")
    @ValueSource(strings = {"   ", "\t\n", "- 5", "abc", "+-5", "--5", "x10"})
    void fixedBaseRefusesWhitespaceOnlyAndNoDigits(String text) {
        assertThrows(DataFileParseException.class, () -> base10(text));
    }

    @Test
    void fixedBaseNamesTheDirectiveForWhitespaceOnlyText() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> base10("  \t"));
        assertTrue(e.getMessage().contains("Min value"), e.getMessage());
    }

    @ParameterizedTest(name = "[{index}] base 0 reads \"{0}\" as {1}")
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "`\t 5`|5",
            "` \n7`|7",
            "`\u000B\f\r 010`|8",
            "`  -0x10`|-16"
    })
    void baseZeroSkipsLeadingCWhitespaceAsStrtolDoes(String text, int expected) {
        assertEquals(expected, base0(text));
    }

    @ParameterizedTest(name = "[{index}] base 0 refuses \"{0}\"")
    @ValueSource(strings = {"   ", "\t\n", "- 5"})
    void baseZeroRefusesWhitespaceOnlyAndWhitespaceAfterTheSign(String text) {
        assertThrows(DataFileParseException.class, () -> base0(text));
    }
}
