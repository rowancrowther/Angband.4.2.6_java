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

package uk.co.jackoftradesltd.channel.strings;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link AngbandDisplayCharacter}, the glyph-plus-colour pair the terminal
 * draws - the port of the C source's {@code attr}/{@code char} couple.
 *
 * <p>C holds the glyph in one {@code wchar_t} ({@code d_char} in {@code object.h}), and the port
 * holds it in one {@code int}. The expected values here are what a single number gives: the same
 * number is the same glyph however it was written, and different numbers are different glyphs. The
 * one place the port is stricter than C is the range: a number that is not a code point is refused.
 *
 * <p>Turning a data-file colour into a {@link ColourEnum} is not this class's job, so it is tested
 * in {@code ColourEnumTest}.
 *
 * <p>Class AngbandDisplayCharacterTest coded before 261228, commented in full on 261228, updated on
 * 261228 when the glyph became one {@code int}, and on 261231 for the background colour.
 *
 * @author Rowan Crowther
 */
class AngbandDisplayCharacterTest {

    private static final ColourEnum RED = ColourEnum.COLOUR_RED;

    /**
     * Code points at the edges of the ranges Java treats differently: NUL, a letter, a lone
     * surrogate, the last value a {@code char} holds, the first it does not, and the last there is.
     */
    private static final int[] CODE_POINTS =
            {0, ' ', 'a', 0x2591, 0xD800, 0xFFFF, 0x10000, 0x1F600, 0x10FFFF};

    /**
     * What the constructor stores and what it refuses.
     */
    @Nested
    class Construction {

        @Test
        void theGlyphAndTheColourAreStoredAsGiven() {
            AngbandDisplayCharacter glyph =
                    new AngbandDisplayCharacter('@', ColourEnum.COLOUR_WHITE);

            assertEquals('@', glyph.getCharacter());
            assertSame(ColourEnum.COLOUR_WHITE, glyph.getAttributeColour());
        }

        @Test
        void everyCodePointIsStoredWhole() {
            for (int cp : CODE_POINTS) {
                assertEquals(cp, new AngbandDisplayCharacter(cp, RED).getCharacter());
            }
        }

        @Test
        void aValueOutsideTheCodePointRangeIsRefused() {
            for (int cp : new int[]{-1, Integer.MIN_VALUE, 0x110000, Integer.MAX_VALUE}) {
                assertThrows(IllegalArgumentException.class,
                        () -> new AngbandDisplayCharacter(cp, RED), "code point " + cp);
            }
        }

        @Test
        void theBlankCellIsASpaceInDark() {
            assertEquals(new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_DARK),
                    AngbandDisplayCharacter.blank);
        }
    }

    /**
     * {@code toString()} is what the screen and the text blocks draw from, so it has to give the
     * character and never its number.
     */
    @Nested
    class Text {

        @Test
        void theTextIsTheCharacterAndNotItsNumber() {
            assertEquals("H", new AngbandDisplayCharacter('H', RED).toString());
            assertEquals("H", new AngbandDisplayCharacter(72, RED).toString());
            assertEquals(" ", AngbandDisplayCharacter.blank.toString());
        }

        @Test
        void everyGlyphReadsBackAsOneCodePoint() {
            for (int cp : CODE_POINTS) {
                String text = new AngbandDisplayCharacter(cp, RED).toString();

                assertEquals(cp, text.codePointAt(0), "code point " + cp);
                assertEquals(1, text.codePointCount(0, text.length()), "length for " + cp);
            }
        }

        @Test
        void aNulGlyphIsOneCharacterAndNotEmptyText() {
            assertEquals("\0", new AngbandDisplayCharacter('\0', RED).toString());
        }
    }

    /**
     * Value semantics - both halves of the pair take part in equality.
     */
    @Nested
    class Equality {

        @Test
        void theSameNumberIsTheSameGlyphHoweverItIsWritten() {
            // C: 'a' and 97 are one wchar_t value, so the cells must be one value too.
            AngbandDisplayCharacter fromChar = new AngbandDisplayCharacter('a', RED);
            AngbandDisplayCharacter fromInt = new AngbandDisplayCharacter(97, RED);

            assertEquals(fromChar, fromInt);
            assertEquals(fromChar.hashCode(), fromInt.hashCode());
        }

        @Test
        void equalGlyphsHashAlikeAcrossTheWholeRange() {
            for (int cp : CODE_POINTS) {
                AngbandDisplayCharacter one = new AngbandDisplayCharacter(cp, RED);
                AngbandDisplayCharacter two = new AngbandDisplayCharacter(cp, RED);

                assertEquals(one, two, "code point " + cp);
                assertEquals(one.hashCode(), two.hashCode(), "hash for " + cp);
            }
        }

        @Test
        void differentGlyphsInTheSameColourAreDifferentValues() {
            Set<AngbandDisplayCharacter> glyphs = new HashSet<>();
            for (int cp : CODE_POINTS) {
                glyphs.add(new AngbandDisplayCharacter(cp, RED));
            }

            assertEquals(CODE_POINTS.length, glyphs.size());
        }

        @Test
        void aGlyphIsNotEqualToTheOneItsLowSixteenBitsWouldGive() {
            // 0x1F600 cut to a char is 0xF600, the mistake a (char) cast would make.
            assertNotEquals(new AngbandDisplayCharacter(0x1F600, RED),
                    new AngbandDisplayCharacter(0xF600, RED));
        }

        @Test
        void everyColourOfOneGlyphIsADistinctValue() {
            // The character sheet and monster list distinguish creatures by colour alone, so
            // colour has to be a full participant in identity, not a decoration.
            Set<AngbandDisplayCharacter> glyphs = new HashSet<>();
            for (ColourEnum colour : ColourEnum.values()) {
                glyphs.add(new AngbandDisplayCharacter('k', colour));
            }

            assertEquals(ColourEnum.values().length, glyphs.size());
        }

        /**
         * A cell built without a background is on Dark, C's {@code BG_BLACK}, and is the same value as
         * one that asks for Dark.
         *
         * <p>Function theDefaultBackgroundIsDark coded on 261231, commented in full on 261231.
         */
        @Test
        void theDefaultBackgroundIsDark() {
            AngbandDisplayCharacter plain = new AngbandDisplayCharacter('#', RED);
            AngbandDisplayCharacter onDark = new AngbandDisplayCharacter('#', RED, ColourEnum.COLOUR_DARK);

            assertEquals(ColourEnum.COLOUR_DARK, plain.getBackgroundColour());
            assertEquals(plain, onDark);
            assertEquals(plain.hashCode(), onDark.hashCode());
        }

        /**
         * In C the background is part of the colour number, so white on black (1), white on white (257)
         * and white on shade (513) are three different values.
         *
         * <p>Function everyBackgroundOfOneGlyphIsADistinctValue coded on 261231, commented in full on
         * 261231.
         */
        @Test
        void everyBackgroundOfOneGlyphIsADistinctValue() {
            Set<AngbandDisplayCharacter> glyphs = new HashSet<>();
            for (ColourEnum background : ColourEnum.values()) {
                AngbandDisplayCharacter glyph = new AngbandDisplayCharacter('#', RED, background);
                assertSame(background, glyph.getBackgroundColour());
                assertSame(RED, glyph.getAttributeColour());
                glyphs.add(glyph);
            }

            assertEquals(ColourEnum.values().length, glyphs.size());
        }

        /**
         * A cell with no colour breaks the constructor's contract, but {@code hashCode} allows for
         * it, so it has to agree with {@code equals}. The field is cleared by reflection, because an
         * IDE build refuses a {@code null} argument at the constructor.
         *
         * <p>Function cellsWithNoColourStillAgreeOnEqualityAndHash coded on 261228, commented in
         * full on 261228.
         */
        @Test
        void cellsWithNoColourStillAgreeOnEqualityAndHash() throws ReflectiveOperationException {
            AngbandDisplayCharacter one = new AngbandDisplayCharacter('k', RED);
            AngbandDisplayCharacter two = new AngbandDisplayCharacter('k', RED);
            Field colour = AngbandDisplayCharacter.class.getDeclaredField("attributeColour");
            colour.setAccessible(true);
            colour.set(one, null);

            assertNotEquals(one, two);

            colour.set(two, null);

            assertEquals(one, two);
            assertEquals(one.hashCode(), two.hashCode());
        }

        @Test
        void nullAndForeignTypesAreNotEqual() {
            AngbandDisplayCharacter glyph =
                    new AngbandDisplayCharacter('@', ColourEnum.COLOUR_WHITE);

            assertNotEquals(null, glyph);
            assertFalse(glyph.equals("@"));
        }

        @Test
        void glyphsWorkAsSetMembers() {
            Set<AngbandDisplayCharacter> seen = new HashSet<>();
            seen.add(new AngbandDisplayCharacter('@', ColourEnum.COLOUR_WHITE));
            seen.add(new AngbandDisplayCharacter(0x1F600, RED));

            assertTrue(seen.contains(new AngbandDisplayCharacter('@', ColourEnum.COLOUR_WHITE)));
            assertTrue(seen.contains(new AngbandDisplayCharacter(0x1F600, RED)));
            assertFalse(seen.contains(new AngbandDisplayCharacter('@', RED)));
            assertFalse(seen.contains(new AngbandDisplayCharacter(0x1F601, RED)));
        }
    }
}
