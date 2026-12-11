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

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link ParseUtils#isTextNumber(String)} against {@code lookup_sval} in {@code obj-util.c}.
 * C reads the sval with {@code strtoul} in base 10. If any digits were read, the text is a number
 * only when the rest is spaces and tabs and the value is below {@code INT_MAX}; otherwise it is
 * refused with no name lookup. {@code strtoul} skips all of {@code isspace} in front of the digits.
 * With no digits it is a name. {@code strtoul} wraps a minus past
 * {@code INT_MAX}, so only {@code -0} survives a minus. Expected values come from that rule, not
 * from the Java: the answer is the number, or -1 where C does not read a number.
 */
class ParseUtilsTextNumberTest {

    private static final int NOT_A_NUMBER = -1;

    /** The figure is returned as written, whatever surrounds it. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "0|0", "1|1", "99|99", "007|7", "2147483646|2147483646",
            "+99|99", "+0|0", "-0|0",
            "\" 99\"|99", "\"99 \"|99", "\"99\t\"|99", "\"\t99\"|99", "\" -0 \"|0", "\"  +7\t \"|7"})
    void aWholeNumberBelowIntMaxIsReadAsItself(String text, int expected) {
        assertEquals(expected, ParseUtils.isTextNumber(text));
    }

    /**
     * strtoul skips all of C's isspace before the digits, not only space and tab: newline,
     * vertical tab, form feed and carriage return too. Only space and tab are allowed after them,
     * because the check there is contains_only_spaces, so "99\n" stays refused (below).
     */
    @Test
    void anyCWhitespaceBeforeTheDigitsIsSkipped() {
        assertEquals(99, ParseUtils.isTextNumber("\n99"));
        assertEquals(99, ParseUtils.isTextNumber("\f99"));
        assertEquals(99, ParseUtils.isTextNumber("\u000b99"));
        assertEquals(99, ParseUtils.isTextNumber("\r99"));
        assertEquals(7, ParseUtils.isTextNumber(" \t\n\r\f\u000b+7"));
        assertEquals(0, ParseUtils.isTextNumber("\n-0"));
    }

    /** Whitespace skipped in front does not make a missing figure a number. */
    @Test
    void textOfOnlyCWhitespaceIsNotANumber() {
        assertEquals(NOT_A_NUMBER, ParseUtils.isTextNumber("\n"));
        assertEquals(NOT_A_NUMBER, ParseUtils.isTextNumber("\f"));
        assertEquals(NOT_A_NUMBER, ParseUtils.isTextNumber(" \t\n\r\f\u000b"));
    }

    /** A minus on an ordinary magnitude wraps past INT_MAX in strtoul, so it is refused. */
    @ParameterizedTest
    @ValueSource(strings = {"-1", "-5", "-9", "-2147483646", "--5", "- 5"})
    void aNegativeNumberIsNotANumber(String text) {
        assertEquals(NOT_A_NUMBER, ParseUtils.isTextNumber(text));
    }

    /**
     * strtoul negates in unsigned 64-bit arithmetic, so a minus on a magnitude near 2^64 wraps
     * back below INT_MAX and lookup_sval accepts it. Expected values from glibc strtoul.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "-18446744073709551615 | 1",
            "-18446744073709551614 | 2",
            "-18446744071562067970 | 2147483646"})
    void aMinusThatWrapsBelowIntMaxIsANumber(String text, int expected) {
        assertEquals(expected, ParseUtils.isTextNumber(text));
    }

    /** A wrap that lands on INT_MAX, or an overflow past 2^64 (ULONG_MAX), is refused. */
    @ParameterizedTest
    @ValueSource(strings = {"-18446744071562067969", "-18446744073709551616", "-99999999999999999999999"})
    void aMinusThatWrapsToIntMaxOrOverflowsIsNotANumber(String text) {
        assertEquals(NOT_A_NUMBER, ParseUtils.isTextNumber(text));
    }

    /** INT_MAX itself is refused, and so is anything larger, including past a long. */
    @ParameterizedTest
    @ValueSource(strings = {"2147483647", "2147483648", "99999999999", "9999999999999999999999",
            "+2147483647"})
    void aNumberAtOrAboveIntMaxIsNotANumber(String text) {
        assertEquals(NOT_A_NUMBER, ParseUtils.isTextNumber(text));
    }

    /** Anything but a space or a tab after the digits, or a second sign, ends the number. */
    @ParameterizedTest
    @ValueSource(strings = {"12abc", "0x10", "99 x", "99x", "9 9", "1.5", "99\n", "+-5", "-+5", "++5"})
    void textAfterTheDigitsOrASecondSignIsNotANumber(String text) {
        assertEquals(NOT_A_NUMBER, ParseUtils.isTextNumber(text));
    }

    /** No digits at all: a name, a bare sign, or nothing. */
    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t", "+", "-", "Redo", "Phial", "-x", "abc12"})
    void textWithNoLeadingDigitsIsNotANumber(String text) {
        assertEquals(NOT_A_NUMBER, ParseUtils.isTextNumber(text));
    }
}
