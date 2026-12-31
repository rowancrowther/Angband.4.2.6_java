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

package uk.co.jackoftradesltd.channel.colour;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ColourEnum} and {@link ColourTranslation}, the port of the C
 * source's colour tables ({@code src/z-color.c}, {@code src/z-color.h}).
 *
 * <p>Each colour carries a one-character code - the letter that appears in the game data
 * files - and a nine-entry translation row saying what it becomes under each display mode:
 * on a monochrome terminal, when the player is blind, when the grid is lit or in shadow,
 * and so on. Those rows are a transcription of a table in the C source, and a transcription
 * has exactly one interesting failure mode: a typo. A code that does not name any colour
 * makes {@link ColourEnum#forTranslation} return null, and the null then propagates
 * silently through {@link ColourEnum#translateColour} to whatever tries to draw with it.
 * The structural tests below walk every colour against every translation to catch that. A typo
 * that names a different colour gets past them, so {@code everyRowMatchesCsColorTable} compares
 * all 252 entries with C's own table.
 *
 * <p>{@link ColourEnum#lookup(String)} is doubly overloaded by length: a one-character
 * string is a colour code, anything longer is a display name. Both routes are pinned,
 * including the case where they could disagree.
 *
 * <p>Class ColourEnumTest coded before 261224, updated on 261224 to name the right C files and
 * the right number of table entries, and to pin every row against C's {@code color_table}. Updated on 261224 for whole-name matching,
 * high-bit characters and repeated translation.
 *
 * @author Rowan Crowther
 */
class ColourEnumTest {

    @Test
    void attributeToStringGivesTheHumanReadableName() {
        assertEquals("Light Blue", ColourEnum.attributeToString(ColourEnum.COLOUR_LIGHT_BLUE));
        assertEquals("Dark", ColourEnum.attributeToString(ColourEnum.COLOUR_DARK));
    }

    @Test
    void theColoursAreCsTwentyNineBasicColours() {
        // BASIC_COLORS in z-color.h is 29: rows 0 (Dark) to 27 (Deep Light Blue) of color_table,
        // which have names, and 28 (COLOUR_SHADE), which does not.
        ColourEnum[] all = ColourEnum.values();
        assertEquals(29, all.length);
        assertEquals(ColourEnum.basicColours, all.length);
        assertSame(ColourEnum.COLOUR_DARK, all[0]);
        assertSame(ColourEnum.COLOUR_DEEP_LIGHT_BLUE, all[27]);
        assertSame(ColourEnum.COLOUR_SHADE, all[28]);
    }

    /**
     * Lookup by data-file code and by display name.
     */
    @Nested
    class Lookup {

        @Test
        void aSingleCharacterResolvesToTheColourWithThatCode() {
            assertSame(ColourEnum.COLOUR_DARK, ColourEnum.lookup('d'));
            assertSame(ColourEnum.COLOUR_WHITE, ColourEnum.lookup('w'));
            assertSame(ColourEnum.COLOUR_LIGHT_BLUE, ColourEnum.lookup('B'));
        }

        @Test
        void codesAreCaseSensitiveBecauseCaseIsWhatDistinguishesLightFromDark() {
            // 'b' and 'B' are two different colours in the data files, not one written two
            // ways - a case-insensitive lookup here would merge every light/dark pair.
            assertSame(ColourEnum.COLOUR_BLUE, ColourEnum.lookup('b'));
            assertSame(ColourEnum.COLOUR_LIGHT_BLUE, ColourEnum.lookup('B'));
        }

        @Test
        void aSpaceResolvesToDark() {
            // C's color_char_to_attr() answers COLOUR_DARK for ' ' before it searches the
            // table.
            assertSame(ColourEnum.COLOUR_DARK, ColourEnum.lookup(' '));
        }

        @Test
        void aNulCharacterResolvesToDark() {
            // The other half of the same C early return. In C it also stops '\0' matching
            // color_table's row 28, which is unfilled and is the last row the search reaches.
            assertSame(ColourEnum.COLOUR_DARK, ColourEnum.lookup('\0'));
        }

        @Test
        void aOneCharacterSpaceStringTakesTheSameRouteAsTheCharacter() {
            assertSame(ColourEnum.COLOUR_DARK, ColourEnum.lookup(" "));
        }

        @Test
        void anUnusedCharacterResolvesToNull() {
            assertNull(ColourEnum.lookup('q'));
            assertNull(ColourEnum.lookup('\n'));
        }

        @Test
        void aOneCharacterStringIsTreatedAsACode() {
            assertSame(ColourEnum.COLOUR_DARK, ColourEnum.lookup("d"));
            assertNull(ColourEnum.lookup("q"));
        }

        @Test
        void aLongerStringIsTreatedAsADisplayName() {
            assertSame(ColourEnum.COLOUR_LIGHT_BLUE, ColourEnum.lookup("Light Blue"));
            assertSame(ColourEnum.COLOUR_MAGENTA_PINK, ColourEnum.lookup("Magenta-Pink"));
        }

        @Test
        void displayNamesAreMatchedIgnoringCase() {
            assertSame(ColourEnum.COLOUR_LIGHT_BLUE, ColourEnum.lookup("light blue"));
            assertSame(ColourEnum.COLOUR_LIGHT_BLUE, ColourEnum.lookup("LIGHT BLUE"));
        }

        @Test
        void anUnknownNameResolvesToNull() {
            assertNull(ColourEnum.lookup("Chartreuse"));
        }

        @Test
        void shadeIsNotAColourName() {
            // C's color_table names entries 0 to 27 only; row 28 (COLOUR_SHADE) is left with an
            // empty name, so color_text_to_attr matches nothing and answers white. Here the
            // miss is null and each caller supplies the white.
            assertNull(ColourEnum.lookup("Shade"));
            assertNull(ColourEnum.lookup("shade"));
        }

        @Test
        void theEmptyStringIsAMissAndNotShade() {
            // C's color_text_to_attr("") matches the empty name of row 28 and answers 28
            // (COLOUR_SHADE). Here it is a miss: ObjectBaseAssembler reads the null as "no
            // graphics: line" and gives Dark, as C's zeroed record does. C's
            // data-file handlers never pass it an empty name, because parser_parse() splits fields
            // with strtok(), which never returns an empty one.
            assertNull(ColourEnum.lookup(""));
        }

        @ParameterizedTest
        @CsvSource({"' Red'", "'Red '", "'Light'", "'Light  Blue'", "'LightBlue'", "Icky"})
        void onlyTheWholeNameMatches(String name) {
            // C's my_stricmp (z-util.c) compares every character up to both terminators, so
            // blanks and prefixes are misses. "Icky" is attr_to_text's answer for a number past
            // the table, not a row of it.
            assertNull(ColourEnum.lookup(name));
        }

        @Test
        void aHighBitCharacterResolvesToNull() {
            // A Java char is never negative, so C's early return for one has no counterpart.
            assertNull(ColourEnum.lookup('\u00e9'));
        }

        @ParameterizedTest
        @EnumSource(value = ColourEnum.class, mode = EnumSource.Mode.EXCLUDE, names = "COLOUR_SHADE")
        void everyNamedColourIsFoundByItsOwnDisplayName(ColourEnum colour) {
            assertSame(colour, ColourEnum.lookup(ColourEnum.attributeToString(colour)));
        }
    }

    /**
     * Structural invariants of the transcribed translation tables.
     */
    @Nested
    class TranslationTables {

        /**
         * Compares every named constant with its row of C's {@code color_table} ({@code z-color.c}). The
         * rows below were printed from the compiled C table, with each {@code color_translate}
         * number shown as the {@code index_char} of the row it points at.
         *
         * <p>Function everyRowMatchesCsColorTable coded on 261224, commented in full on 261224.
         *
         * @param row      the C row number, which is the constant's ordinal
         * @param code     C's {@code index_char}
         * @param name     C's {@code name}
         * @param expected the nine translations, in the order of C's {@code ATTR_*} defines
         * @throws Exception if the private code or row field cannot be read
         */
        @ParameterizedTest
        @CsvSource({
                "0, d, Dark, ddddDdDDd",
                "1, w, White, wwwwyWByw",
                "2, s, Slate, swssWDWWs",
                "3, o, Orange, owoWysyyo",
                "4, r, Red, rwrsRsRRr",
                "5, g, Green, gwgsGsGGg",
                "6, b, Blue, bwbsBsBBb",
                "7, u, Umber, uwuDUDUUu",
                "8, D, Light Dark, DwDDsDssD",
                "9, W, Light Slate, WwWWwswws",
                "10, P, Light Purple, PwPsysyyP",
                "11, y, Yellow, ywyWYWwwy",
                "12, R, Light Red, RwRWyryyR",
                "13, G, Light Green, GwGWygyyG",
                "14, B, Light Blue, BwBWybyyB",
                "15, U, Light Umber, UwUWyuyyU",
                "16, p, Purple, pwPsPsPPP",
                "17, v, Violet, vwPsPsPPP",
                "18, t, Teal, twbsTsTTB",
                "19, m, Mud, mwgsMsMMu",
                "20, Y, Light Yellow, YwywwywwY",
                "21, i, Magenta-Pink, iwRsIrIIP",
                "22, T, Light Teal, TwBWytyyB",
                "23, V, Light Violet, VwPWyvyyP",
                "24, I, Light Pink, IwRWyiyyP",
                "25, M, Mustard, Mwysysyyy",
                "26, z, Blue Slate, zwWsZsZZW",
                "27, Z, Deep Light Blue, ZwBWBzBBB"
        })
        void everyRowMatchesCsColorTable(int row, char code, String name, String expected) throws Exception {
            ColourEnum colour = ColourEnum.values()[row];
            Field codeField = ColourEnum.class.getDeclaredField("colourCharacter");
            Field rowField = ColourEnum.class.getDeclaredField("colourTranslate");
            codeField.setAccessible(true);
            rowField.setAccessible(true);

            assertEquals(code, codeField.getChar(colour));
            assertEquals(name, ColourEnum.attributeToString(colour));
            assertEquals(expected, new String((char[]) rowField.get(colour)));
        }

        /**
         * C leaves row 28 of {@code color_table} ({@code z-color.c}) unfilled, so its
         * {@code index_char} is NUL, its name is empty and every translation is 0, Dark. No lookup
         * reaches it: {@code color_char_to_attr} answers Dark for NUL before it searches.
         *
         * <p>Function shadeIsCsUnfilledRow coded on 261231, commented in full on 261231.
         *
         * @throws Exception if the private code field cannot be read
         */
        @Test
        void shadeIsCsUnfilledRow() throws Exception {
            Field code = ColourEnum.class.getDeclaredField("colourCharacter");
            code.setAccessible(true);

            assertEquals('\0', code.getChar(ColourEnum.COLOUR_SHADE));
            assertEquals("", ColourEnum.attributeToString(ColourEnum.COLOUR_SHADE));
            assertSame(ColourEnum.COLOUR_DARK, ColourEnum.lookup('\0'));
            for (ColourTranslation translation : ColourTranslation.values()) {
                ColourEnum expected = translation == ColourTranslation.ATTR_FULL
                        ? ColourEnum.COLOUR_SHADE : ColourEnum.COLOUR_DARK;
                assertSame(expected, ColourEnum.COLOUR_SHADE.forTranslation(translation), "under " + translation);
            }
        }

        @Test
        void everyColourHasADistinctDisplayName() {
            Set<String> names = new HashSet<>();
            for (ColourEnum colour : ColourEnum.values()) {
                names.add(ColourEnum.attributeToString(colour).toLowerCase());
            }

            assertEquals(ColourEnum.values().length, names.size());
        }

        @ParameterizedTest
        @EnumSource(ColourEnum.class)
        void everyEntryInEveryTranslationRowNamesARealColour(ColourEnum colour) {
            // A mistyped code that names no colour resolves to null, which then propagates to
            // whatever tries to draw with it.
            for (ColourTranslation translation : ColourTranslation.values()) {
                assertNotNull(colour.forTranslation(translation),
                        () -> ColourEnum.attributeToString(colour) + " under " + translation);
            }
        }

        @ParameterizedTest
        @EnumSource(ColourEnum.class)
        void theFullColourTranslationIsTheIdentity(ColourEnum colour) {
            // ATTR_FULL is "draw it as it is": C's get_color() returns the colour without
            // reading the table, and forTranslation does the same.
            assertSame(colour, colour.forTranslation(ColourTranslation.ATTR_FULL));
        }

        @ParameterizedTest
        @EnumSource(value = ColourEnum.class, mode = EnumSource.Mode.EXCLUDE, names = "COLOUR_SHADE")
        void everyNamedColourIsFoundByItsOwnCode(ColourEnum colour) throws Exception {
            // lookup returns the first match, so if two colours shared a code the later one
            // could never round-trip back to itself here - this is the uniqueness check on the
            // codes.
            Field code = ColourEnum.class.getDeclaredField("colourCharacter");
            code.setAccessible(true);
            assertSame(colour, ColourEnum.lookup(code.getChar(colour)));
        }

        @ParameterizedTest
        @EnumSource(ColourEnum.class)
        void theFirstColumnOfEveryRowIsTheColoursOwnCode(ColourEnum colour) throws Exception {
            // Column 0 is never read, but it is what the C table's "full" column holds, so a
            // row that disagrees with its own colour is a transcription slip.
            Field code = ColourEnum.class.getDeclaredField("colourCharacter");
            Field row = ColourEnum.class.getDeclaredField("colourTranslate");
            code.setAccessible(true);
            row.setAccessible(true);
            assertEquals(code.getChar(colour), ((char[]) row.get(colour))[0]);
        }

        @Test
        void theTranslationIndicesAreTheNineTableColumnsInOrder() {
            // These index the char[] rows directly, so a reordering here would silently
            // read the wrong column of every colour.
            assertEquals(0, ColourTranslation.ATTR_FULL.getValue());
            assertEquals(1, ColourTranslation.ATTR_MONO.getValue());
            assertEquals(2, ColourTranslation.ATTR_VGA.getValue());
            assertEquals(3, ColourTranslation.ATTR_BLIND.getValue());
            assertEquals(4, ColourTranslation.ATTR_LIGHT.getValue());
            assertEquals(5, ColourTranslation.ATTR_DARK.getValue());
            assertEquals(6, ColourTranslation.ATTR_HIGH.getValue());
            assertEquals(7, ColourTranslation.ATTR_METAL.getValue());
            assertEquals(8, ColourTranslation.ATTR_MISC.getValue());
        }
    }

    /**
     * Applying a translation, once or repeatedly.
     */
    @Nested
    class Translating {

        @Test
        void aMonochromeDisplayCollapsesColoursOntoWhite() {
            assertSame(ColourEnum.COLOUR_WHITE,
                    ColourEnum.COLOUR_RED.forTranslation(ColourTranslation.ATTR_MONO));
            assertSame(ColourEnum.COLOUR_WHITE,
                    ColourEnum.COLOUR_GREEN.forTranslation(ColourTranslation.ATTR_MONO));
        }

        @Test
        void lightingBrightensAndShadowingDarkens() {
            assertSame(ColourEnum.COLOUR_LIGHT_RED,
                    ColourEnum.COLOUR_RED.forTranslation(ColourTranslation.ATTR_LIGHT));
            assertSame(ColourEnum.COLOUR_SLATE,
                    ColourEnum.COLOUR_RED.forTranslation(ColourTranslation.ATTR_DARK));
        }

        @Test
        void translateColourLeavesAColourAloneUnderTheFullTranslationHoweverManyTimes() {
            // C's get_color() returns the colour as it is for ATTR_FULL without reading the
            // table, whatever n is.
            assertSame(ColourEnum.COLOUR_RED, ColourEnum.translateColour(
                    ColourEnum.COLOUR_RED, ColourTranslation.ATTR_FULL, 0));
            assertSame(ColourEnum.COLOUR_RED, ColourEnum.translateColour(
                    ColourEnum.COLOUR_RED, ColourTranslation.ATTR_FULL, 3));
        }

        @Test
        void translateColourAppliesTheStepTheGivenNumberOfTimes() {
            assertSame(ColourEnum.COLOUR_YELLOW, ColourEnum.translateColour(
                    ColourEnum.COLOUR_WHITE, ColourTranslation.ATTR_LIGHT, 1));
            assertSame(ColourEnum.COLOUR_LIGHT_YELLOW, ColourEnum.translateColour(
                    ColourEnum.COLOUR_WHITE, ColourTranslation.ATTR_LIGHT, 2));
        }

        @Test
        void translatingZeroTimesReturnsTheStartingColour() {
            assertSame(ColourEnum.COLOUR_RED, ColourEnum.translateColour(
                    ColourEnum.COLOUR_RED, ColourTranslation.ATTR_LIGHT, 0));
        }

        @Test
        void translatingANegativeNumberOfTimesIsAlsoANoOp() {
            assertSame(ColourEnum.COLOUR_RED, ColourEnum.translateColour(
                    ColourEnum.COLOUR_RED, ColourTranslation.ATTR_MONO, -3));
        }

        @Test
        void repeatedTranslationSettlesOnAFixedPoint() {
            // Monochrome is idempotent after the first step - white maps to itself - so
            // applying it many times must not wander or fall off into null.
            ColourEnum settled = ColourEnum.translateColour(
                    ColourEnum.COLOUR_RED, ColourTranslation.ATTR_MONO, 10);

            assertSame(ColourEnum.COLOUR_WHITE, settled);
        }

        /**
         * Compares repeated translation of every colour with C's {@code get_color()}
         * ({@code z-color.c}). The rows below were printed by compiling that function and
         * {@code color_table}: one index code per starting colour, in colour order.
         * {@code ATTR_DARK} twice is what {@code ui-map.c} does for a dark grid.
         *
         * <p>Function repeatedTranslationMatchesCsGetColor coded on 261224, commented in full on
         * 261224, updated on 261231 with a last column for {@code COLOUR_SHADE}, which C turns into
         * Dark on the first step.
         *
         * @param translation the display mode
         * @param times       C's {@code n}
         * @param expected    the resulting index codes, colour 0 first
         * @throws Exception if the private code field cannot be read
         */
        @ParameterizedTest
        @CsvSource({
                "ATTR_LIGHT, 2, sYwYyyyyWyYwYYYYyyyyyyYYYYByD",
                "ATTR_LIGHT, 3, WwywYYYYwYwywwwwYYYYYYwwwwyYs",
                "ATTR_DARK, 2, dsDDDDDDDDDssssDDDDDWsssrDDsd",
                "ATTR_DARK, 3, dDDDDDDDDDDDDDDDDDDDsDDDsDDDd"
        })
        void repeatedTranslationMatchesCsGetColor(ColourTranslation translation, int times,
                                                  String expected) throws Exception {
            Field code = ColourEnum.class.getDeclaredField("colourCharacter");
            code.setAccessible(true);
            StringBuilder actual = new StringBuilder();
            for (ColourEnum colour : ColourEnum.values()) {
                actual.append(code.getChar(ColourEnum.translateColour(colour, translation, times)));
            }

            assertEquals(expected, actual.toString());
        }

        @ParameterizedTest
        @EnumSource(ColourEnum.class)
        void repeatedTranslationNeverFallsOffIntoNull(ColourEnum colour) {
            for (ColourTranslation translation : ColourTranslation.values()) {
                assertNotNull(ColourEnum.translateColour(colour, translation, 5),
                        () -> ColourEnum.attributeToString(colour) + " under " + translation);
            }
        }
    }
}
