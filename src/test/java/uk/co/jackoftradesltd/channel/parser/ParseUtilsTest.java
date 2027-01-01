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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.channel.parser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.co.jackoftradesltd.channel.utils.StringUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for the two forms of {@link ParseUtils#parseIntString}: the base 0 reading, and the
 * fixed base 10 reading that {@link ParseUtils.Radix#DECIMAL} gives (the other bases are in
 * {@code ParseUtilsRadixTest}), and for
 * {@link ParseUtils#minusFound}, the leading-{@code -} test that {@code parser_parse} in
 * {@code parser.c} applies to a {@code uint} token, and for the leading-{@code +} reading and the
 * {@code signFound}, {@code nonDigitFound} and {@code onlyDigits} tests, and for the label cut
 * {@link StringUtils#cutToSize}.
 * {@code nonDigitFound} is checked against {@code find_value_arg()} in {@code datafile.c}, whose
 * {@code *tc != ']'} test refuses trailing text after the figure of an ego-item
 * {@code values:} or {@code min-values:} entry.
 *
 * <p>The expected values are worked out from C, not from the Java. {@code parse_act_aim},
 * {@code parse_act_level} and {@code parse_act_power} in {@code obj-init.c} take their numbers from
 * {@code parser_getint} and {@code parser_getuint}, which in {@code parser.c} call {@code strtol} or
 * {@code strtoul} with base 0: a leading {@code 0} means octal, anything else decimal, reading
 * stops at the first character that is not a digit of the chosen base, and the only refusal is a
 * token with no digits ({@code PARSE_ERROR_NOT_NUMBER}).
 *
 * <p>Where C wraps a value that is too big for 32 bits, the Java clamps instead; that is the accepted
 * deviation recorded in {@code docs/Accepted_Deviations.md}, so the out-of-range rows expect
 * {@link Integer#MAX_VALUE} and {@link Integer#MIN_VALUE}, not C's wrapped value.
 *
 * <p>The fixed-base form is the reading {@code grab_int_range} in {@code datafile.c} gives the two
 * numbers of an {@code alloc:} range: {@code strtol} in base 10. Its rows were worked out with
 * {@code strtol(text, &end, 10)}.
 *
 * <p>The rows test the reader itself, whatever a data file's lexer lets through: the octal
 * digit-limit rows ({@code 08}, {@code 019}) are plain digits that any integer token passes on,
 * while rows such as {@code 12abc} and {@code abc} are handed to the reader directly.
 *
 * <p>Class ParseUtilsTest coded before 261211 (opening and lexer note corrected 261211;
 * tests of {@code signOnly}, the other bases of {@code nonDigitFound}, the base 8 switch and the
 * default-value form removed with the code they tested 261228; tests of {@code cutToSize} added
 * 270101).
 */
class ParseUtilsTest {

    private static int parse(String text) {
        return ParseUtils.parseIntString("", text, 7, "activation.txt", "level");
    }

    private static int parseDecimal(String text) {
        return ParseUtils.parseIntString("Artifact", text, 7, "artifact.txt", "Min", ParseUtils.Radix.DECIMAL);
    }

    @Test
    void emptyTextIsAnAbsentDirectiveAndGivesZero() {
        assertEquals(0, parse(""));
    }

    @ParameterizedTest(name = "decimal {0} -> {1}")
    @CsvSource({
            "0, 0",
            "1, 1",
            "5, 5",
            "10, 10",
            "60, 60",
            "-3, -3",
            "-60, -60",
            "2147483647, 2147483647",
            "-2147483648, -2147483648"
    })
    void decimalValuesAreReadAsWritten(String text, int expected) {
        assertEquals(expected, parse(text));
    }

    @ParameterizedTest(name = "octal {0} -> {1}")
    @CsvSource({
            "00, 0",
            "-0, 0",
            "01, 1",
            "07, 7",
            "010, 8",
            "017, 15",
            "-010, -8",
            "0000000000000000000012, 10"
    })
    void aLeadingZeroMeansOctal(String text, int expected) {
        assertEquals(expected, parse(text));
    }

    @ParameterizedTest(name = "octal digit limit {0} -> {1}")
    @CsvSource({
            "08, 0",
            "09, 0",
            "-08, 0",
            "019, 1",
            "0178, 15",
            "0709, 56"
    })
    void octalReadingStopsAtAnEightOrNine(String text, int expected) {
        assertEquals(expected, parse(text));
    }

    @ParameterizedTest(name = "decimal trailing text {0} -> {1}")
    @CsvSource({
            "12abc, 12",
            "9z, 9",
            "-4x, -4"
    })
    void decimalReadingStopsAtTheFirstNonDigit(String text, int expected) {
        assertEquals(expected, parse(text));
    }

    @ParameterizedTest(name = "clamp {0} -> {1}")
    @CsvSource({
            "2147483648, 2147483647",
            "3000000000, 2147483647",
            "4294967296, 2147483647",
            "99999999999999999999999, 2147483647",
            "-2147483649, -2147483648",
            "-3000000000, -2147483648",
            "-99999999999999999999999, -2147483648",
            "020000000000, 2147483647",
            "037777777777, 2147483647",
            "-020000000001, -2147483648"
    })
    void aValueTooBigForAnIntClampsWhereCWraps(String text, int expected) {
        assertEquals(expected, parse(text));
    }

    @Test
    void anOctalValueInsideTheRangeIsNotClamped() {
        // 03000000000 octal = 3 * 8^9 = 402653184, below Integer.MAX_VALUE.
        assertEquals(402653184, parse("03000000000"));
        // 017777777777 octal = 2^31 - 1 exactly.
        assertEquals(Integer.MAX_VALUE, parse("017777777777"));
        // -020000000000 octal = -2^31 exactly.
        assertEquals(Integer.MIN_VALUE, parse("-020000000000"));
    }

    @ParameterizedTest(name = "no digits {0}")
    @CsvSource({
            "abc",
            "-abc",
            "x1"
    })
    void textWithNoLeadingDigitsStopsTheLoad(String text) {
        assertThrows(DataFileParseException.class, () -> parse(text));
    }

    @Test
    void theMessageNamesTheLineFileAndDirective() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("abc"));
        String message = e.getMessage();
        assertEquals(true, message.contains("line: 7"), message);
        assertEquals(true, message.contains("activation.txt"), message);
        assertEquals(true, message.contains("level"), message);
    }

    // ---- the fixed-base form --------------------------------------------

    @Test
    void theFixedBaseFormGivesZeroForEmptyTextAndRefusesALoneMinus() {
        assertEquals(0, parseDecimal(""));
        // C's strtol finds no digits in "-" and refuses it as PARSE_ERROR_NOT_NUMBER.
        assertThrows(DataFileParseException.class, () -> parseDecimal("-"));
    }

    @ParameterizedTest(name = "base 10 {0} -> {1}")
    @CsvSource({
            "0, 0",
            "00, 0",
            "-0, 0",
            "7, 7",
            "08, 8",
            "09, 9",
            "010, 10",
            "017, 17",
            "019, 19",
            "0178, 178",
            "-08, -8",
            "-010, -10",
            "255, 255",
            "12abc, 12",
            "-4x, -4"
    })
    void aLeadingZeroIsStillDecimalInTheFixedBaseForm(String text, int expected) {
        assertEquals(expected, parseDecimal(text));
    }

    @ParameterizedTest(name = "base 10 clamp {0} -> {1}")
    @CsvSource({
            "2147483647, 2147483647",
            "2147483648, 2147483647",
            "99999999999999999999999, 2147483647",
            "-2147483648, -2147483648",
            "-2147483649, -2147483648"
    })
    void theFixedBaseFormClampsAValueTooBigForAnInt(String text, int expected) {
        assertEquals(expected, parseDecimal(text));
    }

    @Test
    void textWithNoDigitStopsTheLoadInTheFixedBaseForm() {
        // strtol("abc", &end, 10) consumes nothing, which grab_int_range refuses.
        assertThrows(DataFileParseException.class, () -> parseDecimal("abc"));
    }

    @Test
    void theMessageOpensWithTheRecordKindItWasGiven() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parseDecimal("abc"));
        assertEquals(true, e.getMessage().startsWith("Artifact beginning at line: 7 of file: artifact.txt"),
                e.getMessage());
        assertEquals(true, e.getMessage().contains("Min"), e.getMessage());
    }

    // minusFound mirrors the "*tok == '-'" half of the PARSE_T_UINT test in parser.c's
    // parser_parse(): only the first byte of the raw token is looked at, never the value.
    @ParameterizedTest(name = "minusFound \"{0}\" -> {1}")
    @CsvSource({
            "-5, true",
            "-0, true",
            "-, true",
            "--5, true",
            "-abc, true",
            "5, false",
            "0, false",
            "010, false",
            "5-, false",
            "+5, false",
            "'−5', false"
    })
    void minusFoundLooksOnlyAtTheFirstCharacter(String text, boolean expected) {
        assertEquals(expected, ParseUtils.minusFound(text));
    }

    @Test
    void minusFoundIsFalseForEmptyText() {
        // An absent optional field: C's *tok would be '\0', never '-'.
        assertEquals(false, ParseUtils.minusFound(""));
    }

    @Test
    void minusFoundDoesNotLookPastALeadingSpace() {
        // strtoul skips the space, but parser.c's *tok == '-' sees ' ' and lets " -5" through.
        assertEquals(false, ParseUtils.minusFound(" -5"));
        assertEquals(false, ParseUtils.minusFound("\t-5"));
    }

    // ---- a leading '+' ------------------------------------------------------------

    // strtol and strtoul both take one optional '+' before the digits, and the PARSE_T_UINT test in
    // parser_parse() only refuses '-', so "+5" is 5 for an int field and for a uint field alike.
    @ParameterizedTest(name = "base 0, leading plus {0} -> {1}")
    @CsvSource({
            "+5, 5",
            "+0, 0",
            "+010, 8",
            "+08, 0",
            "+12abc, 12",
            "+200, 200"
    })
    void aLeadingPlusIsReadAsStrtolReadsIt(String text, int expected) {
        assertEquals(expected, parse(text));
    }

    // strtol(text, &end, 10) for find_value_arg() and grab_int_range().
    @ParameterizedTest(name = "fixed base, leading plus {0} -> {1}")
    @CsvSource({
            "+5, 5",
            "+010, 10",
            "+017, 17",
            "+08, 8"
    })
    void aLeadingPlusIsReadInTheFixedBaseForm(String text, int decimal) {
        assertEquals(decimal, parseDecimal(text));
    }

    // strtol finds no digit after the first sign, so the second sign (or anything else) is refused.
    @ParameterizedTest(name = "two signs or sign then letter {0}")
    @CsvSource({"+-5", "-+5", "++5", "--5", "+abc", "+x1"})
    void aSecondSignOrNoDigitsAfterAPlusStopsTheLoad(String text) {
        assertThrows(DataFileParseException.class, () -> parse(text));
        assertThrows(DataFileParseException.class, () -> parseDecimal(text));
    }

    @Test
    void aLonePlusStopsTheLoadAsALoneMinusDoes() {
        // C's strtol finds no digits in "+" and refuses it as PARSE_ERROR_NOT_NUMBER; every form here
        // refuses it too.
        assertThrows(DataFileParseException.class, () -> parse("+"));
        assertThrows(DataFileParseException.class, () -> parseDecimal("+"));
    }

    // ---- signFound ------------------------------------------------------------------

    // The first character only, as parser.c's *tok == '-' looks: -1 for '-', 1 for '+', else 0.
    @ParameterizedTest(name = "signFound \"{0}\" -> {1}")
    @CsvSource({
            "-5, -1",
            "-, -1",
            "--5, -1",
            "+5, 1",
            "+, 1",
            "+-5, 1",
            "5, 0",
            "0, 0",
            "5-, 0",
            "5+, 0",
            "abc, 0"
    })
    void signFoundLooksOnlyAtTheFirstCharacter(String text, int expected) {
        assertEquals(expected, ParseUtils.signFound(text));
    }

    @Test
    void signFoundIsZeroForEmptyTextAndDoesNotLookPastASpace() {
        assertEquals(0, ParseUtils.signFound(""));
        assertEquals(0, ParseUtils.signFound(" -5"));
    }

    // ---- nonDigitFound --------------------------------------------------------------

    // find_value_arg() in datafile.c: strtol(to + 1, &tc, 10), then "*tc != ']'" refuses the entry. So
    // the text between the brackets is refused when the digits (after one optional sign) are not
    // followed by the closing bracket, and when strtol read nothing but the next character is not ']'.
    @ParameterizedTest(name = "nonDigitFound \"{0}\" -> {1}")
    @CsvSource({
            "5, false",
            "0, false",
            "010, false",
            "-5, false",
            "+5, false",
            "-0, false",
            "15x, true",
            "'5 ', true",
            "x5, true",
            "abc, true",
            "-, true",
            "+, true",
            "+-5, true",
            "--5, true",
            "5-, true",
            "-5-, true",
            "5.5, true"
    })
    void nonDigitFoundIsFindValueArgsTrailingTextTest(String text, boolean expected) {
        assertEquals(expected, ParseUtils.nonDigitFound(text));
    }

    @Test
    void nonDigitFoundAcceptsEmptyTextAsFindValueArgDoes() {
        // "[]": strtol reads nothing and stops on the ']' itself, so *tc == ']' and the figure is 0.
        assertEquals(false, ParseUtils.nonDigitFound(""));
        assertEquals(0, ParseUtils.parseIntString("EgoItem", "", 7, "ego_item.txt", "minimum modifier value", ParseUtils.Radix.DECIMAL));
    }

    @Test
    void nonDigitFoundRefusesLeadingWhitespaceThoughStrtolWouldSkipIt() {
        // strtol skips leading whitespace, so C reads "[ 5]" as 5. The ego lexer never produces it,
        // and the stricter Java answer is the one the assembler wants.
        assertEquals(true, ParseUtils.nonDigitFound(" 5"));
    }

    // ---- onlyDigits -----------------------------------------------------------------

    @ParameterizedTest(name = "onlyDigits \"{0}\" -> {1}")
    @CsvSource({
            "5, true",
            "0, true",
            "007, true",
            "1234567890, true",
            "-5, false",
            "+5, false",
            "5a, false",
            "a5, false",
            "5.5, false",
            "-, false"
    })
    void onlyDigitsIsTrueForDigitsAndNothingElse(String text, boolean expected) {
        assertEquals(expected, ParseUtils.onlyDigits(text));
    }

    @Test
    void onlyDigitsIsFalseForEmptyTextAndForUnicodeDigits() {
        assertEquals(false, ParseUtils.onlyDigits(""));
        // strtol reads ASCII 0-9 only; Arabic-Indic five is not a digit to it.
        assertEquals(false, ParseUtils.onlyDigits("٥"));
    }

    // ---- cutToSize: the limit C passes to text_mbstowcs in ui-entry.c ----------------------------

    /**
     * A character above {@code U+FFFF}: one {@code wchar_t} to C on Linux, two {@code char}s to Java.
     *
     * <p>Field WIDE coded on 270101, commented in full on 270101.
     */
    private static final String WIDE = "\uD83D\uDE00";

    /**
     * {@code text_mbstowcs(dest, src, n)} stops at the end of the text or after n characters, whichever
     * comes first, so text at or under the limit is whole and longer text keeps its first n.
     *
     * <p>Function cutToSizeKeepsAtMostTheLimit coded on 270101, commented in full on 270101.
     */
    @Test
    void cutToSizeKeepsAtMostTheLimit() {
        assertEquals("STR", StringUtils.cutToSize("STR", 80));
        assertEquals("Resis", StringUtils.cutToSize("Resis", 5));
        assertEquals("Resis", StringUtils.cutToSize("Resist", 5));
        assertEquals("a".repeat(80), StringUtils.cutToSize("a".repeat(80), 80));
        assertEquals("a".repeat(80), StringUtils.cutToSize("a".repeat(81), 80));
    }

    /**
     * Empty text has nothing to convert, and a limit of 0 keeps nothing.
     *
     * <p>Function cutToSizeOfEmptyTextOrToZeroIsEmpty coded on 270101, commented in full on 270101.
     */
    @Test
    void cutToSizeOfEmptyTextOrToZeroIsEmpty() {
        assertEquals("", StringUtils.cutToSize("", 5));
        assertEquals("", StringUtils.cutToSize("", 0));
        assertEquals("", StringUtils.cutToSize("ab", 0));
    }

    /**
     * The limit counts whole characters, so one above {@code U+FFFF} takes one place and is never split,
     * and an accented letter takes one place although UTF-8 gives it two bytes.
     *
     * <p>Function cutToSizeCountsWholeCharacters coded on 270101, commented in full on 270101.
     */
    @Test
    void cutToSizeCountsWholeCharacters() {
        assertEquals(WIDE, StringUtils.cutToSize(WIDE + "ab", 1));
        assertEquals(WIDE + "a", StringUtils.cutToSize(WIDE + "ab", 2));
        assertEquals("abcd" + WIDE, StringUtils.cutToSize("abcd" + WIDE, 5));
        assertEquals("abcd", StringUtils.cutToSize("abcd" + WIDE, 4));
        assertEquals("\u00e9".repeat(80), StringUtils.cutToSize("\u00e9".repeat(81), 80));
    }
}
