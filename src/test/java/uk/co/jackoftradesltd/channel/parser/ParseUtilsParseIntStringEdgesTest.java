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
import uk.co.jackoftradesltd.channel.parser.ParseUtils.Radix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Edge cases of the two {@link ParseUtils#parseIntString} forms that the other ParseUtils tests
 * leave open, written on 2026-11-07 when the Javadoc of the forms was extended.
 *
 * <p>Expected values for the base 0 and base 10 readings are what {@code strtol} returns in
 * {@code parser_parse()} ({@code parser.c}) and {@code grab_int_range()} ({@code datafile.c}):
 * whitespace is skipped in front of the sign only, a sign followed by a space reads no digit, and
 * a consumed {@code 0} or {@code 0x} prefix is itself the digit. Binary is not a base C
 * reads, so its rows pin the documented Java behaviour.
 *
 * <p>Class ParseUtilsParseIntStringEdgesTest coded on or before 261107, commented in full on
 * 261107 (lone sign after whitespace added 261211, digits of other scripts added 261228;
 * default-value and base 8 rows removed, and the {@link Radix} form now skips whitespace, 261228).
 */
class ParseUtilsParseIntStringEdgesTest {

    private static int base0(String text) {
        return ParseUtils.parseIntString("Test", text, 1, "test.txt", "token");
    }

    private static int radix(String text, Radix radix) {
        return ParseUtils.parseIntString("Test", text, 1, "test.txt", "token", radix);
    }

    @ParameterizedTest
    @CsvSource({"'\t-5',-5", "' +5',5", "'\n\u000B\f\r 7',7", "-0,0", "+0,0", "-0x,0", "-08,0", "' 0x1F',31"})
    void baseZeroSkipsWhitespaceBeforeTheSignAndReadsAConsumedPrefixAsZero(String text, int expected) {
        assertEquals(expected, base0(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"- 5", "+ 5", "-\t5", "- ", "+\n"})
    void baseZeroRefusesWhitespaceAfterTheSign(String text) {
        assertThrows(DataFileParseException.class, () -> base0(text));
    }

    /**
     * {@code strtol} skips the whitespace in front of the sign and takes the sign, then finds no
     * digit, so {@code z == tok} and {@code parser_parse()} ({@code parser.c}) refuses the field
     * as {@code PARSE_ERROR_NOT_NUMBER}. The leading whitespace must not turn a lone sign into a
     * number or into empty text.
     *
     * <p>Function baseZeroRefusesALoneSignAfterWhitespace coded on 261211, commented in full on
     * 261211.
     *
     * @param text a lone sign with whitespace in front of it
     */
    @ParameterizedTest
    @ValueSource(strings = {" -", "\t+", "\n-", " \t+"})
    void baseZeroRefusesALoneSignAfterWhitespace(String text) {
        assertThrows(DataFileParseException.class, () -> base0(text));
    }

    @ParameterizedTest
    @CsvSource({"' 5',5", "'\t-5',-5", "'\n0x10',0"})
    void radixDecimalSkipsWhitespaceBeforeTheSignAsStrtolDoes(String text, int expected) {
        assertEquals(expected, radix(text, Radix.DECIMAL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"- 5", "+ 5", " ", "\t\n", " -"})
    void radixDecimalRefusesWhitespaceAfterTheSignAndTextWithNoDigit(String text) {
        assertThrows(DataFileParseException.class, () -> radix(text, Radix.DECIMAL));
    }

    @ParameterizedTest
    @ValueSource(strings = {" 0x10", "\t0x10"})
    void radixHexSkipsWhitespaceBeforeThePrefix(String text) {
        assertEquals(16, radix(text, Radix.HEX));
    }

    @ParameterizedTest
    @ValueSource(strings = {" 010", "\t010"})
    void radixOctalSkipsWhitespaceBeforeThePrefix(String text) {
        assertEquals(8, radix(text, Radix.OCTAL));
    }

    @ParameterizedTest
    @CsvSource({"101,5", "-101,-5", "+11,3", "12,1", "10abc,2"})
    void radixBinaryReadsLeadingBinaryDigitsAfterTheDecimalCheck(String text, int expected) {
        assertEquals(expected, radix(text, Radix.BINARY));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2", "9", "-2"})
    void radixBinaryGivesZeroForDecimalDigitsThatAreNotBinary(String text) {
        assertEquals(0, radix(text, Radix.BINARY));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "-", "+", "x1"})
    void radixBinaryRefusesWhatTheDecimalCheckRefuses(String text) {
        assertThrows(DataFileParseException.class, () -> radix(text, Radix.BINARY));
    }

    @ParameterizedTest
    @CsvSource({"'\t-010',-10", "' 0x10',0", "'\n08',8", "-0,0"})
    void fixedBaseTenSkipsWhitespaceAndStopsAtThePrefixLetter(String text, int expected) {
        assertEquals(expected, radix(text, Radix.DECIMAL));
    }

    /**
     * {@code strtol} reads ASCII digits only, so it stops at a digit of another script: the
     * Arabic-Indic five ({@code U+0665}), the fullwidth five ({@code U+FF15}) and the fullwidth A
     * ({@code U+FF21}). {@link Character#digit(char, int)} and {@code BigInteger} would take them
     * as digits. The values were checked against a compiled {@code strtol} on the UTF-8 text.
     *
     * <p>Function aDigitOfAnotherScriptEndsTheNumberAsInStrtol coded on 261228, commented in full on
     * 261228.
     */
    @Test
    void aDigitOfAnotherScriptEndsTheNumberAsInStrtol() {
        assertEquals(5, base0("5\u0665"));
        assertEquals(5, base0("5\uFF15"));
        assertEquals(1, base0("01\u0665"));
        assertEquals(1, base0("0x1\uFF21"));
        assertEquals(0, base0("0x\u0665"));
        assertEquals(5, radix("5\u0665", Radix.DECIMAL));
    }

    /**
     * With no ASCII digit in front, {@code strtol} reads nothing ({@code z == tok}), so the text is
     * refused.
     *
     * <p>Function aDigitOfAnotherScriptAloneIsNoNumber coded on 261228, commented in full on 261228.
     */
    @ParameterizedTest
    @ValueSource(strings = {"\u0665", "\uFF15", "-\u0665", "\u06655"})
    void aDigitOfAnotherScriptAloneIsNoNumber(String text) {
        assertThrows(DataFileParseException.class, () -> base0(text));
        assertThrows(DataFileParseException.class, () -> radix(text, Radix.DECIMAL));
    }
}
