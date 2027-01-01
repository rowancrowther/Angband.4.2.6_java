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

package uk.co.jackoftradesltd.frontend.screen.hooks;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.GridRegion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests {@link ScreenTextOutHook} against C's {@code text_out_to_screen()}
 * ({@code [C] src/ui-output.c}). The expected rows are the ones the C function gives for the same text
 * on an 80 by 24 terminal, except in the test named for an accepted deviation.
 *
 * <p>Nothing here needs a display: the hook draws on a {@link CellGrid}, not on a window.
 *
 * <p>Class ScreenTextOutHookTest coded on 270101, commented in full on 270101.
 *
 * @author Rowan Crowther
 */
class ScreenTextOutHookTest {

    private final CellGrid grid = new CellGrid(24, 80);
    private final TextOutHook hook = new ScreenTextOutHook(new GridRegion(grid, 0, 0, 24, 80));

    /**
     * One row of the grid as text, without the blanks on the right. A cell never written reads as a
     * space.
     *
     * <p>Function row coded on 270101, commented in full on 270101.
     */
    private String row(int row) {
        StringBuilder text = new StringBuilder();
        for (int col = 0; col < grid.cols(); col++) {
            AngbandDisplayCharacter cell = grid.get(row, col);
            text.appendCodePoint(cell == null ? ' ' : cell.getCharacter());
        }
        return text.toString().stripTrailing();
    }

    private void white(String text) {
        hook.output(ColourEnum.COLOUR_WHITE, text);
    }

    /**
     * Each call starts where the last one stopped, in its own colour.
     *
     * <p>Function aSecondCallCarriesOnFromTheFirst coded on 270101, commented in full on 270101.
     */
    @Test
    void aSecondCallCarriesOnFromTheFirst() {
        hook.output(ColourEnum.COLOUR_RED, "Hi");
        white(" there");

        assertEquals("Hi there", row(0));
        assertEquals(ColourEnum.COLOUR_RED, grid.get(0, 1).getAttributeColour());
        assertEquals(ColourEnum.COLOUR_WHITE, grid.get(0, 3).getAttributeColour());
    }

    /**
     * A newline goes to the start of the next row, on its own or inside a longer string, and two in a
     * row leave a row empty.
     *
     * <p>Function aNewlineStartsTheNextRow coded on 270101, commented in full on 270101.
     */
    @Test
    void aNewlineStartsTheNextRow() {
        white("one");
        white("\n");
        white("two\n\nfour");

        assertEquals("one", row(0));
        assertEquals("two", row(1));
        assertEquals("", row(2));
        assertEquals("four", row(3));
    }

    /**
     * An empty string draws nothing and does not move the position.
     *
     * <p>Function anEmptyStringChangesNothing coded on 270101, commented in full on 270101.
     */
    @Test
    void anEmptyStringChangesNothing() {
        white("");
        assertNull(grid.get(0, 0));

        white("a");
        white("");
        white("b");
        assertEquals("ab", row(0));
    }

    /**
     * 79 letters fill a row without wrapping, so the newline after them moves down only once.
     *
     * <p>Function aRowHoldsSeventyNineLetters coded on 270101, commented in full on 270101.
     */
    @Test
    void aRowHoldsSeventyNineLetters() {
        white("x".repeat(79) + "\nnext");

        assertEquals("x".repeat(79), row(0));
        assertEquals("next", row(1));
    }

    /**
     * No visible character goes in the last column, so the 80th letter starts the next row.
     *
     * <p>Function theLastColumnStaysEmpty coded on 270101, commented in full on 270101.
     */
    @Test
    void theLastColumnStaysEmpty() {
        white("x".repeat(80) + "\nnext");

        assertEquals("x".repeat(79), row(0));
        assertEquals("x", row(1));
        assertEquals("next", row(2));
    }

    /**
     * A long run of letters wraps as often as it needs to, at the same column each time.
     *
     * <p>Function aVeryLongRunWrapsMoreThanOnce coded on 270101, commented in full on 270101.
     */
    @Test
    void aVeryLongRunWrapsMoreThanOnce() {
        white("x".repeat(200));

        assertEquals("x".repeat(79), row(0));
        assertEquals("x".repeat(79), row(1));
        assertEquals("x".repeat(42), row(2));
    }

    /**
     * Spaces that run up to the edge or past it do not wrap, so no empty row is left below the line.
     *
     * <p>Function spacesAtTheEdgeDoNotWrap coded on 270101, commented in full on 270101.
     */
    @Test
    void spacesAtTheEdgeDoNotWrap() {
        white("x".repeat(70) + " ".repeat(10) + "\n");
        white("y".repeat(70) + " ".repeat(15) + "\n");
        white("next");

        assertEquals("x".repeat(70), row(0));
        assertEquals("y".repeat(70), row(1));
        assertEquals("next", row(2));
    }

    /**
     * A character above {@code 0xFFFF} takes one cell. It is two {@code char}s in a Java string, but C
     * turns the text into one {@code wchar_t} for each character before it draws.
     *
     * <p>Function aCharacterAboveSixteenBitsTakesOneCell coded on 270101, commented in full on 270101.
     */
    @Test
    void aCharacterAboveSixteenBitsTakesOneCell() {
        white("a\uD83D\uDE00b");

        assertEquals(0x1F600, grid.get(0, 1).getCharacter());
        assertEquals('b', grid.get(0, 2).getCharacter());
    }

    /**
     * The text stays inside the region, and wraps at the region's own width. C has no regions, so this
     * is the port's own rule: a region 10 columns wide behaves like a terminal 10 columns wide.
     *
     * <p>Function aSmallerRegionWrapsAtItsOwnWidth coded on 270101, commented in full on 270101.
     */
    @Test
    void aSmallerRegionWrapsAtItsOwnWidth() {
        new ScreenTextOutHook(new GridRegion(grid, 5, 20, 3, 10))
                .output(ColourEnum.COLOUR_WHITE, "x".repeat(12));

        assertEquals(" ".repeat(20) + "x".repeat(9), row(5));
        assertEquals(" ".repeat(20) + "xxx", row(6));
    }

    /**
     * A word that reaches the edge is split there. C looks back along the row for a space and moves the
     * whole word down, so it gives 15 words on the first row and {@code longword} on the second.
     * Accepted deviation ({@code docs/Accepted_Deviations.md}).
     *
     * <p>Function aWordAtTheEdgeIsSplitHereWhereCMovesIt coded on 270101, commented in full on 270101.
     */
    @Test
    void aWordAtTheEdgeIsSplitHereWhereCMovesIt() {
        white("word ".repeat(15) + "longword");

        assertEquals("word ".repeat(15) + "long", row(0));
        assertEquals("word", row(1));
    }
}
