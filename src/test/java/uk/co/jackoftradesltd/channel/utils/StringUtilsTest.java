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

package uk.co.jackoftradesltd.channel.utils;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Locale;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link StringUtils}, the port of the C source's string helpers
 * ({@code src/z-util.c} and {@code src/z-form.c}).
 *
 * <p>Most of these methods exist only because C has no {@link String} type: the original
 * works over {@code char *} buffers and needs explicit length-bounded copies, concatenation
 * and comparison. The Java ports keep the original names and shapes so ported call sites
 * read the same, which means several of them carry over C conventions that are surprising
 * in isolation - most notably the bounded formatters and copies, which return at most
 * {@code size - 1} characters because in C the last byte of the buffer holds the
 * terminating NUL. That off-by-one is deliberate and is pinned here so a future
 * "tidy-up" cannot quietly change the length every ported call site depends on.
 *
 * <p>The size of a result from {@link StringUtils#strICmp} or {@link StringUtils#strNICmp}
 * can differ from C's, so the tests assert on its <em>sign</em>, which is the only part that
 * has a meaning.
 *
 * <p>Expected values come from the C functions, not from what the Java returns.
 *
 * <p>Class StringUtilsTest coded before 261228, commented in full on 261228.
 *
 * @author Rowan Crowther
 */
class StringUtilsTest {

    /**
     * Formatting and concatenation.
     */
    @Nested
    class Formatting {

        @Test
        void strnfcatAppendsTheFormattedTailToTheHead() {
            assertEquals("head: 3 of orc", StringUtils.strnfcat("head: ", "%d of %s", 3, "orc"));
        }

        @Test
        void strnfcatWithNoPlaceholdersIsAPlainConcatenation() {
            assertEquals("ab", StringUtils.strnfcat("a", "b"));
        }

        @Test
        void formatFillsInItsArguments() {
            assertEquals("2 rings", StringUtils.format("%d %s", 2, "rings"));
        }

        @Test
        void formatWithNoArgumentsStillReadsTheFormat() {
            // "%%" is one percent sign in C whether or not there are arguments.
            assertEquals("50%", StringUtils.format("50%%"));
        }

        @Test
        void aNullStringPrintsAsNothing() {
            // C's vstrnfmt() turns a NULL "%s" into an empty string, not the word "null".
            String none = null;
            assertEquals("a  b", StringUtils.format("a %s b", none));
            assertEquals("a  b", StringUtils.strnfcat("a ", "%s b", none));
            assertEquals("a  b", StringUtils.vstrnfmt("a %s b", 99, none));
            assertEquals("a  b", StringUtils.strnfmt("a %s b", 99, none));
        }

        @Test
        void aNullArgumentArrayCountsAsOneNullArgument() {
            // A bare null for the varargs arrives as a null array rather than a null element.
            Object[] none = null;
            assertEquals("a  b", StringUtils.format("a %s b", none));
            assertEquals("a  b", StringUtils.strnfcat("a ", "%s b", none));
            assertEquals("a  b", StringUtils.vstrnfmt("a %s b", 99, none));
            assertEquals("a  b", StringUtils.strnfmt("a %s b", 99, none));
        }

        @Test
        void theBoundedFormattersKeepMaxMinusOneCharacters() {
            // The C original reserves the final byte of the buffer for the NUL terminator,
            // so "max" characters of buffer holds max - 1 characters of text.
            assertEquals("hell", StringUtils.vstrnfmt("hello world", 5));
            assertEquals("hell", StringUtils.strnfmt("hello world", 5));
        }

        @Test
        void theBoundedFormattersSubstituteBeforeTheyTruncate() {
            assertEquals("orcs", StringUtils.vstrnfmt("%s and gnomes", 5, "orcs"));
            assertEquals("orcs", StringUtils.strnfmt("%s and gnomes", 5, "orcs"));
        }

        @ParameterizedTest
        @CsvSource({"99, hello", "6, hello", "5, hell", "2, h", "1, ''"})
        void theBoundedFormattersReturnShorterTextWhole(int max, String expected) {
            // Six places hold "hello" and its NUL exactly; one place holds only the NUL.
            assertEquals(expected, StringUtils.vstrnfmt("hello", max));
            assertEquals(expected, StringUtils.strnfmt("hello", max));
        }

        @Test
        void aValueOver1023CharactersIsKeptWholeHereWhereCCutsIt() {
            // C's vstrnfmt() builds each value in a 1024-byte buffer, so it gives 1023 characters
            // for the first four and 1027 for the last. Accepted 2026-12-29.
            String text = "x".repeat(2000);
            assertEquals(text, StringUtils.format("%s", text));
            assertEquals(text, StringUtils.strnfcat("", "%s", text));
            assertEquals(text, StringUtils.vstrnfmt("%s", 8192, text));
            assertEquals(text, StringUtils.strnfmt("%s", 8192, text));
            assertEquals("ab" + text + "cd", StringUtils.format("ab%scd", text));
        }

        @Test
        void aBoundOf1024GivesCsLengthForALongValue() {
            // The bound on the whole result does what C's limit on one value would do.
            String text = "x".repeat(2000);
            assertEquals(1023, StringUtils.vstrnfmt("%s", 1024, text).length());
            assertEquals(1023, StringUtils.strnfmt("%s", 1024, text).length());
        }

        @Test
        void aBoundOfZeroThrowsHereWhereCCrashes() {
            // C's vstrnfmt() asserts that max is not 0, and strnfmt() calls it.
            assertThrows(StringIndexOutOfBoundsException.class, () -> StringUtils.vstrnfmt("hi", 0));
            assertThrows(StringIndexOutOfBoundsException.class, () -> StringUtils.strnfmt("hi", 0));
        }
    }

    /**
     * Pluralization and agreement.
     */
    @Nested
    class Agreement {

        @Test
        void oneItemTakesNoPluralSuffix() {
            assertEquals("", StringUtils.plural(1));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 2, 17, -1})
        void anythingOtherThanOneTakesAnS(int number) {
            // Zero and negatives pluralize too - "0 potions", not "0 potion".
            assertEquals("s", StringUtils.plural(number));
        }

        @Test
        void verbAgreementPicksTheSingularOnlyForOne() {
            assertEquals("is", StringUtils.verbAgreement(1, "is", "are"));
            assertEquals("are", StringUtils.verbAgreement(0, "is", "are"));
            assertEquals("are", StringUtils.verbAgreement(2, "is", "are"));
        }
    }

    /**
     * Copying, clipping and concatenating with a length bound.
     */
    @Nested
    class BoundedCopies {

        @Test
        void clipToTakesTheFirstNCharacters() {
            assertEquals("hel", StringUtils.clipTo("hello", 3));
            assertEquals("", StringUtils.clipTo("hello", 0));
            assertEquals("hello", StringUtils.clipTo("hello", 5));
        }

        @Test
        void clipToReturnsShorterTextWhole() {
            assertEquals("hello", StringUtils.clipTo("hello", 99));
            assertEquals("", StringUtils.clipTo("", 3));
        }

        @ParameterizedTest
        @CsvSource({"6, hello", "5, hell", "3, he", "1, ''", "0, ''"})
        void strCpyKeepsOnePlaceForTheTerminatingNul(int size, String expected) {
            assertEquals(expected, StringUtils.strCpy("hello", size));
        }

        @Test
        void strCpyStopsAtTheEndOfAShortSource() {
            // The bound is the size of C's buffer, so a bigger one just leaves room to spare.
            assertEquals("hello", StringUtils.strCpy("hello", 99));
        }

        @Test
        void strCpyOfANegativeLengthIsEmpty() {
            assertEquals("", StringUtils.strCpy("hello", -1));
        }

        @Test
        void clipToOfANegativeNumberThrows() {
            assertThrows(StringIndexOutOfBoundsException.class, () -> StringUtils.clipTo("hello", -1));
        }

        @ParameterizedTest
        @CsvSource({
                "of L\u00FAthien, 12, of L\u00FAthien",    // 11 bytes and the NUL, though 10 characters
                "of L\u00FAthien, 11, of L\u00FAthie",
                "of L\u00FAthien, 7, of L\u00FA",
                "\u20ACuro, 4, \u20AC",                  // the euro sign is three bytes
                "a\uD83D\uDE00b, 6, a\uD83D\uDE00",      // the emoji is four, and two Java chars
        })
        void theBoundsCountBytesNotCharacters(String text, int size, String expected) {
            // Each expected value is what the compiled C functions gave.
            assertEquals(expected, StringUtils.strCpy(text, size));
            assertEquals(expected, StringUtils.strCat("", text, size));
            assertEquals(expected, StringUtils.vstrnfmt("%s", size, text));
            assertEquals(expected, StringUtils.strnfmt("%s", size, text));
        }

        @ParameterizedTest
        @CsvSource({
                "of L\u00FAthien, 6, of L",             // C leaves one byte of the letter
                "\u20ACuro, 2, ''",                    // one of three bytes
                "\u20ACuro, 3, ''",                    // two of three
                "a\uD83D\uDE00b, 3, a",                // one, two and three of the emoji's four
                "a\uD83D\uDE00b, 4, a",
                "a\uD83D\uDE00b, 5, a",
        })
        void aCharacterThatDoesNotFitIsDroppedHereWhereCKeepsHalf(String text, int size, String expected) {
            // C cuts at the byte, so it keeps the first bytes of the character. Accepted 2026-12-29.
            assertEquals(expected, StringUtils.strCpy(text, size));
            assertEquals(expected, StringUtils.strCat("", text, size));
            assertEquals(expected, StringUtils.vstrnfmt("%s", size, text));
            assertEquals(expected, StringUtils.strnfmt("%s", size, text));
        }

        @Test
        void strCatCountsTheBytesOfBothStrings() {
            // "Bow \u00E9" is six bytes, so seven places are full before the second string starts.
            assertEquals("Bow \u00E9", StringUtils.strCat("Bow \u00E9", "of L\u00FAthien", 7));
            assertEquals("Bow \u00E9of L\u00FA", StringUtils.strCat("Bow \u00E9", "of L\u00FAthien", 13));
        }

        @Test
        void strCatJoinsThenTruncates() {
            // The size counts the NUL: five places hold "abcd", four "abc" and three "ab".
            assertEquals("abcd", StringUtils.strCat("ab", "cd", 5));
            assertEquals("abc", StringUtils.strCat("ab", "cd", 4));
            assertEquals("ab", StringUtils.strCat("ab", "cd", 3));
        }

        @Test
        void strCatReturnsEverythingWhenTheBoundIsGenerous() {
            assertEquals("abcd", StringUtils.strCat("ab", "cd", 99));
        }

        @Test
        void strCatOfANegativeSizeIsEmpty() {
            assertEquals("", StringUtils.strCat("ab", "cd", -1));
        }

        @Test
        void strCatOfSizeZeroIsEmpty() {
            assertEquals("", StringUtils.strCat("ab", "cd", 0));
        }

        @Test
        void strCatWithEmptyOperands() {
            assertEquals("cd", StringUtils.strCat("", "cd", 99));
            assertEquals("ab", StringUtils.strCat("ab", "", 99));
        }
    }

    /**
     * Comparison and search.
     */
    @Nested
    class Comparison {

        @Test
        void streqIsPlainCaseSensitiveEquality() {
            assertTrue(StringUtils.streq("orc", "orc"));
            assertFalse(StringUtils.streq("orc", "Orc"));
            assertTrue(StringUtils.streq("", ""));
        }

        @Test
        void strICmpIgnoresCaseAndOrdersAlphabetically() {
            assertEquals(0, StringUtils.strICmp("Orc", "orc"));
            assertTrue(StringUtils.strICmp("apple", "Banana") < 0);
            assertTrue(StringUtils.strICmp("Banana", "apple") > 0);
        }

        @Test
        void strICmpOrdersAPrefixBeforeTheLongerString() {
            assertTrue(StringUtils.strICmp("orc", "orcish") < 0);
            assertTrue(StringUtils.strICmp("orcish", "orc") > 0);
        }

        @ParameterizedTest
        @ValueSource(chars = {'[', '\\', ']', '^', '_', '`'})
        void thePunctuationBetweenTheTwoCasesSortsAfterEveryLetter(char ch) {
            // C upper-cases both sides, which leaves these above 'Z'. Lower-casing would put
            // them below 'a' and turn the answer round.
            assertTrue(StringUtils.strICmp("a" + ch, "az") > 0);
            assertTrue(StringUtils.strNICmp("a" + ch, "az", 2) > 0);
        }

        @Test
        void anAccentedLetterSortsAfterAsciiHereWhereCSortsItBefore() {
            // C keeps each byte in a signed char, so my_stricmp() gives a negative number here and
            // my_strnicmp() gives -1. Accepted 2026-12-29.
            assertTrue(StringUtils.strICmp("\u00E9", "a") > 0);
            assertTrue(StringUtils.strNICmp("\u00E9", "a", 1) > 0);
        }

        @Test
        void strNICmpComparesOnlyTheFirstNCharacters() {
            // The strings differ from the third character on, but the first two match.
            assertEquals(0, StringUtils.strNICmp("apples", "APRICOT", 2));
            assertTrue(StringUtils.strNICmp("apples", "apricot", 3) < 0);
            assertTrue(StringUtils.strNICmp("apricot", "apples", 3) > 0);
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1})
        void strNICmpOfNoCharactersFindsNoDifference(int n) {
            // C's loop runs only while n is above 0.
            assertEquals(0, StringUtils.strNICmp("apple", "banana", n));
        }

        @Test
        void strNICmpNeverReadsPastTheShorterString() {
            // n exceeds both lengths. C stops at the first NUL, which sorts before any letter.
            assertEquals(0, StringUtils.strNICmp("or", "OR", 99));
            assertTrue(StringUtils.strNICmp("or", "orcish", 99) < 0);
            assertTrue(StringUtils.strNICmp("orcish", "or", 99) > 0);
        }

        @Test
        void strIStrReturnsTheTailFromTheFirstCaseInsensitiveMatch() {
            assertEquals("World", StringUtils.strIStr("Hello World", "world"));
            assertEquals("Hello World", StringUtils.strIStr("Hello World", "hello"));
        }

        @Test
        void strIStrReturnsNullWhenThereIsNoMatch() {
            assertNull(StringUtils.strIStr("Hello World", "dwarf"));
            assertNull(StringUtils.strIStr("", "dwarf"));
        }

        @Test
        void strIStrNeverFindsAnEmptyString() {
            // C looks for the pattern's first byte, and an empty pattern's is its NUL.
            assertNull(StringUtils.strIStr("Hello", ""));
            assertNull(StringUtils.strIStr("", ""));
        }

        @ParameterizedTest
        @CsvSource({"aab, AB, ab", "aaab, AAB, aab", "ababac, ABAC, abac"})
        void strIStrStartsAgainAfterAPartialMatch(String string, String pattern, String expected) {
            // The first place that fits the start of the pattern fails, and the match begins
            // inside the part already compared. C steps on one place and starts the pattern again.
            assertEquals(expected, StringUtils.strIStr(string, pattern));
        }

        @ParameterizedTest
        @CsvSource({"\u0130x, x", "\u0130\u0130x, x"})
        void strIStrFindsTheRightPlaceAfterALetterThatGrowsInLowerCase(String string, String expected) {
            // Capital I with a dot becomes two chars in lower case, which moves every later place.
            assertEquals(expected, StringUtils.strIStr(string, "x"));
        }

        @Test
        void strIStrStopsAtTheEndOfTheStringPartWayThroughAMatch() {
            // C's NUL matches nothing in the pattern, so a match cut short is no match.
            assertNull(StringUtils.strIStr("or", "orc"));
        }

        @Test
        void textSchrFindsACharacterAnywhereInTheString() {
            assertTrue(StringUtils.textSchr("hello", 'h'));
            assertTrue(StringUtils.textSchr("hello", 'o'));
            assertFalse(StringUtils.textSchr("hello", 'z'));
            assertFalse(StringUtils.textSchr("", 'a'));
        }
    }

    /**
     * Prefix and suffix tests.
     */
    @Nested
    class Affixes {

        @Test
        void suffixMatchesTheEndOfTheString() {
            assertTrue(StringUtils.suffix("longsword", "sword"));
            assertFalse(StringUtils.suffix("longsword", "long"));
        }

        @Test
        void suffixIsCaseSensitiveButSuffixIIsNot() {
            assertFalse(StringUtils.suffix("longsword", "SWORD"));
            assertTrue(StringUtils.suffixI("longsword", "SWORD"));
            assertTrue(StringUtils.suffixI("LONGSWORD", "sword"));
        }

        @Test
        void aWholeStringIsASuffixOfItself() {
            assertTrue(StringUtils.suffix("sword", "sword"));
        }

        @Test
        void anEmptySuffixAlwaysMatches() {
            assertTrue(StringUtils.suffix("sword", ""));
            assertTrue(StringUtils.suffixI("sword", ""));
        }

        @Test
        void anEmptyStringEndsOnlyWithTheEmptySuffix() {
            assertTrue(StringUtils.suffix("", ""));
            assertTrue(StringUtils.suffixI("", ""));
            assertFalse(StringUtils.suffix("", "a"));
            assertFalse(StringUtils.suffixI("", "a"));
        }

        @Test
        void aSuffixLongerThanTheStringCannotMatch() {
            assertFalse(StringUtils.suffix("axe", "battleaxe"));
            assertFalse(StringUtils.suffixI("axe", "battleaxe"));
        }

        @Test
        void aPrefixLongerThanTheStringCannotMatch() {
            assertFalse(StringUtils.prefix("axe", "axes"));
            assertFalse(StringUtils.prefixI("axe", "AXES"));
        }

        @Test
        void prefixMatchesTheStartOfTheString() {
            assertTrue(StringUtils.prefix("longsword", "long"));
            assertFalse(StringUtils.prefix("longsword", "sword"));
        }

        @Test
        void prefixIsCaseSensitiveButPrefixIIsNot() {
            assertFalse(StringUtils.prefix("longsword", "LONG"));
            assertTrue(StringUtils.prefixI("longsword", "LONG"));
            assertTrue(StringUtils.prefixI("LONGSWORD", "long"));
        }

        @Test
        void anEmptyPrefixAlwaysMatchesAndAWholeStringIsItsOwnPrefix() {
            assertTrue(StringUtils.prefix("sword", ""));
            assertTrue(StringUtils.prefix("", ""));
            assertTrue(StringUtils.prefix("sword", "sword"));
        }
    }

    /**
     * Character classification and hexadecimal conversion.
     */
    @Nested
    class CharactersAndNumbers {

        @ParameterizedTest
        @ValueSource(ints = {'A', ' ', '~', 0xE9, 0x03B1, 0x4E00, 0x1F409})
        void isPrintAcceptsCharactersOfAnyScript(int codePoint) {
            // Past ASCII: e-acute, Greek alpha, a Chinese character, and a dragon, which is too
            // big for a char.
            assertTrue(StringUtils.isPrint(codePoint));
        }

        @ParameterizedTest
        @CsvSource({
                "0x00, 0x1F",         // C0 controls, tab and line ends among them
                "0x7F, 0x9F",         // DEL and the C1 controls
                "0xD800, 0xDFFF",     // UTF-16 surrogates
                "0xFDD0, 0xFDEF",     // guaranteed never to be characters
                "0xFE00, 0xFE0F",     // variation selectors
                "0xFEFF, 0xFEFF",     // byte-order mark
                "0xFFF9, 0xFFFB",     // interlinear annotation marks
                "0xFFFE, 0xFFFF",     // the last two of a plane are never characters
                "0x1FFFE, 0x1FFFF",
                "0x2FFFE, 0x2FFFF",
                "0x3FFFE, 0xEFFFF",   // the end of plane 3, then planes 4 to 14
                "0xFFFFE, 0xFFFFF",
        })
        void isPrintRefusesEachRangeAndNothingEitherSide(String firstHex, String lastHex) {
            // The ranges are those of utf32_isprint() in z-util.c.
            int first = Integer.decode(firstHex);
            int last = Integer.decode(lastHex);

            for (int codePoint = first; codePoint <= last; codePoint++) {
                assertFalse(StringUtils.isPrint(codePoint), Integer.toHexString(codePoint));
            }
            if (first > 0) {
                assertTrue(StringUtils.isPrint(first - 1), Integer.toHexString(first - 1));
            }
            assertTrue(StringUtils.isPrint(last + 1), Integer.toHexString(last + 1));
        }

        @Test
        void isPrintRefusesWhatIsNotUnicode() {
            assertTrue(StringUtils.isPrint(0x10FFFD));
            assertFalse(StringUtils.isPrint(0x10FFFE));
            assertFalse(StringUtils.isPrint(0x10FFFF));
            assertFalse(StringUtils.isPrint(0x110000));
            assertFalse(StringUtils.isPrint(-1));
        }

        @Test
        void isPrintRefusesANumberAboveUnicodeHereWhereCIgnoresItsTopByte() {
            // utf32_isprint() masks the top byte off when it picks the plane, so it reads this as
            // plane 0 and accepts it. Accepted 2026-12-29.
            assertFalse(StringUtils.isPrint(0x1000041));
        }

        @Test
        void isPrintLeavesTheEscapeKeyToItsCaller() {
            // ESCAPE is 0xE000 in ui-event.h, and it is keycode_isprint() that refuses it.
            assertTrue(StringUtils.isPrint(0xE000));
        }

        @ParameterizedTest
        @ValueSource(chars = {'a', 'e', 'i', 'o', 'u', 'A', 'E', 'I', 'O', 'U'})
        void vowelsAreRecognizedInEitherCase(char vowel) {
            assertTrue(StringUtils.isVowel(vowel));
        }

        @ParameterizedTest
        @ValueSource(chars = {'b', 'z', 'Y', '1', ' '})
        void nonVowelsAreRejected(char notAVowel) {
            assertFalse(StringUtils.isVowel(notAVowel));
        }

        @Test
        void hexDigitsConvertInEitherCase() {
            assertEquals(0, StringUtils.hexCharToInt('0'));
            assertEquals(9, StringUtils.hexCharToInt('9'));
            assertEquals(10, StringUtils.hexCharToInt('A'));
            assertEquals(15, StringUtils.hexCharToInt('F'));
            assertEquals(10, StringUtils.hexCharToInt('a'));
            assertEquals(15, StringUtils.hexCharToInt('f'));
        }

        @Test
        void nonHexCharactersConvertToMinusOne() {
            assertEquals(-1, StringUtils.hexCharToInt('g'));
            assertEquals(-1, StringUtils.hexCharToInt('G'));
            assertEquals(-1, StringUtils.hexCharToInt(' '));
        }

        @Test
        void hexStringsConvertInEitherCase() {
            assertEquals(255, StringUtils.hexStrToInt("ff"));
            assertEquals(255, StringUtils.hexStrToInt("FF"));
            assertEquals(0, StringUtils.hexStrToInt("0"));
            assertEquals(4095, StringUtils.hexStrToInt("fff"));
        }

        @Test
        void aMalformedHexStringConvertsToMinusOne() {
            assertEquals(-1, StringUtils.hexStrToInt("zz"));
            assertEquals(-1, StringUtils.hexStrToInt("0x10"));
        }

        @Test
        void anEmptyHexStringConvertsToZero() {
            // C's loop never runs, so its starting value of 0 comes back.
            assertEquals(0, StringUtils.hexStrToInt(""));
        }

        @ParameterizedTest
        @ValueSource(strings = {"-1", "+a", "-2", "-", "+"})
        void aSignIsNotAHexDigit(String signed) {
            assertEquals(-1, StringUtils.hexStrToInt(signed));
        }

        @ParameterizedTest
        @ValueSource(strings = {"\uFF11", "\uFF21", "\uFF46", "\u0661", "1\uFF11"})
        void aDigitFromOutsideAsciiIsNotAHexDigit(String digits) {
            // Full-width 1, A and f, and Arabic-Indic 1. Integer.parseInt would read them all.
            assertEquals(-1, StringUtils.hexStrToInt(digits));
        }

        @Test
        void aHexStringTooBigForAnIntWraps() {
            // C has no size check. Its signed overflow is undefined, but normally wraps like this.
            assertEquals(Integer.MAX_VALUE, StringUtils.hexStrToInt("7fffffff"));
            assertEquals(Integer.MIN_VALUE, StringUtils.hexStrToInt("80000000"));
            assertEquals(0, StringUtils.hexStrToInt("100000000"));
        }

        @Test
        void containsOnlySpacesAcceptsSpacesAndTabs() {
            assertTrue(StringUtils.containsOnlySpaces(""));
            assertTrue(StringUtils.containsOnlySpaces("   "));
            assertTrue(StringUtils.containsOnlySpaces(" \t "));
            assertFalse(StringUtils.containsOnlySpaces(" a "));
        }

        @ParameterizedTest
        @ValueSource(strings = {" \n", " \r", " \f"})
        void containsOnlySpacesRefusesOtherWhitespace(String other) {
            // C's set is " \t" and nothing more.
            assertFalse(StringUtils.containsOnlySpaces(other));
        }
    }

    /**
     * Capitalization and escape-aware character removal.
     */
    @Nested
    class Rewriting {

        @Test
        void strCapUppercasesTheFirstCharacterOnly() {
            assertEquals("Hello world", StringUtils.strCap("hello world"));
            assertEquals("Hello", StringUtils.strCap("Hello"));
        }

        @Test
        void strCapLeavesNonLettersAndTheEmptyStringAlone() {
            assertEquals("", StringUtils.strCap(""));
            assertEquals("1st", StringUtils.strCap("1st"));
        }

        @Test
        void strCapCapitalizesAnAccentedLetterHereWhereCLeavesIt() {
            // my_strcap() changes the first byte only, and toupper() leaves a byte of an accented
            // letter as it is. Accepted 2026-12-29.
            assertEquals("\u00C9a", StringUtils.strCap("\u00E9a"));
        }

        @Test
        void strSkipRemovesRunsOfTheTargetCharacter() {
            assertEquals("abc", StringUtils.strSkip("axxbxc", 'x', 'q'));
        }

        @Test
        void strSkipSparesTheOccurrenceThatFollowsTheEscapeCharacter() {
            // The 'x' after 'q' is escaped and survives; the unescaped one later does not.
            // The 'q' has done its work and is dropped.
            assertEquals("axbc", StringUtils.strSkip("aqxbxc", 'x', 'q'));
        }

        @Test
        void strSkipKeepsAnEscapeCharacterThatEscapesNothing() {
            assertEquals("aqbc", StringUtils.strSkip("aqbc", 'x', 'q'));
            assertEquals("aqqb", StringUtils.strSkip("aqqb", 'x', 'q'));
        }

        @Test
        void strSkipDropsAnEscapeCharacterAtTheVeryEnd() {
            // C notes the escape and waits for the next character, which never comes.
            assertEquals("abc", StringUtils.strSkip("abcq", 'x', 'q'));
        }

        @Test
        void strSkipEscapesOnlyTheNextCharacter() {
            assertEquals("axb", StringUtils.strSkip("aqxxb", 'x', 'q'));
        }

        @Test
        void strSkipGivesNoCharacterASpecialMeaning() {
            // All of these mean something in a regular expression.
            assertEquals("ab", StringUtils.strSkip("a.b", '.', 'q'));
            assertEquals("ab[c", StringUtils.strSkip("a]b[c", ']', '\\'));
            assertEquals("a]b", StringUtils.strSkip("a\\]b", ']', '\\'));
            assertEquals("a^b", StringUtils.strSkip("a^b", 'x', '^'));
        }

        @Test
        void strSkipLeavesAStringWithNoOccurrencesUntouched() {
            assertEquals("abc", StringUtils.strSkip("abc", 'x', 'q'));
        }
    }

    /**
     * The user's own locale must not change any answer. Turkish pairs {@code i} with a dotted
     * capital and {@code I} with a dotless small letter; Arabic (Egypt) has its own digits.
     */
    @Nested
    class OtherLocales {

        /**
         * Run something with a different default locale, and put the old one back after.
         *
         * @param tag The language tag of the locale to use
         * @param action What to run
         * @return What the action returned
         */
        private <T> T in(String tag, Supplier<T> action) {
            Locale before = Locale.getDefault();
            Locale.setDefault(Locale.forLanguageTag(tag));
            try {
                return action.get();
            } finally {
                Locale.setDefault(before);
            }
        }

        @Test
        void turkishDoesNotChangeWhichLettersMatch() {
            assertEquals(0, in("tr-TR", () -> StringUtils.strICmp("fire", "FIRE")));
            assertEquals(0, in("tr-TR", () -> StringUtils.strNICmp("fire", "FIRST", 3)));
            assertEquals("FIRE", in("tr-TR", () -> StringUtils.strIStr("FIRE", "fi")));
            assertTrue(in("tr-TR", () -> StringUtils.prefixI("fire", "FI")));
            assertTrue(in("tr-TR", () -> StringUtils.suffixI("armi", "MI")));
        }

        @Test
        void arabicDoesNotChangeTheDigits() {
            assertEquals("42", in("ar-EG", () -> StringUtils.format("%d", 42)));
            assertEquals("a42", in("ar-EG", () -> StringUtils.strnfcat("a", "%d", 42)));
            assertEquals("42", in("ar-EG", () -> StringUtils.vstrnfmt("%d", 9, 42)));
            assertEquals("42", in("ar-EG", () -> StringUtils.strnfmt("%d", 9, 42)));
        }
    }
}
