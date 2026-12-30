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

package uk.co.jackoftradesltd.frontend.screen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link Term#termErase}, checked against C's {@code Term_erase} ({@code [C] src/ui-term.c}):
 * {@code Term_gotoxy(x, y)} runs first, then the blanking loop
 * {@code for (i = 0; i < n; i++, x++)}, which never starts when {@code n} is negative.
 *
 * <p>Class TermEraseTest coded on 261230, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermEraseTest {

    private static final int WIDTH = 80;
    private static final int HEIGHT = 24;

    private Term term;
    private CellGrid grid;

    @BeforeEach
    void buildAnEightyByTwentyFourTerm() {
        term = new Term();
        grid = new CellGrid(HEIGHT, WIDTH);
        term.termInit(WIDTH, HEIGHT, 1024, new Screen(grid, new ArrayList<>()));
    }

    /**
     * A negative count moves the cursor to the column given, not back from it, and blanks nothing.
     * The letter written afterwards shows where the cursor is.
     *
     * <p>Function aNegativeCountMovesTheCursorAndBlanksNothing coded on 261230, commented in full
     * on 261230.
     */
    @Test
    void aNegativeCountMovesTheCursorAndBlanksNothing() {
        term.termErase(10, 5, -3);

        for (int col = 0; col < WIDTH; col++) {
            assertNull(grid.get(5, col), "column " + col);
        }

        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_RED, "A"));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_RED), grid.get(5, 10));
    }

    /**
     * {@code Term_gotoxy} refuses a column past the right edge whatever the count, so the cursor
     * stays where it was.
     *
     * <p>Function aNegativeCountDoesNotBringAColumnBackIntoRange coded on 261230, commented in full
     * on 261230.
     */
    @Test
    void aNegativeCountDoesNotBringAColumnBackIntoRange() {
        term.gotoXY(2, 1);

        term.termErase(WIDTH + 5, 5, -10);

        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_RED, "A"));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_RED), grid.get(1, 2));
    }

    /**
     * A count that stops short of the right edge blanks exactly that many cells, in white, and leaves
     * the cells on either side alone. The cursor ends at the start of the run, where
     * {@code Term_gotoxy} put it, not after it.
     *
     * <p>Function aPartialWidthBlanksOnlyThatManyCells coded on 261230, commented in full on 261230.
     */
    @Test
    void aPartialWidthBlanksOnlyThatManyCells() {
        term.termPutstr(0, 5, -1, ColourEnum.COLOUR_RED, "X".repeat(WIDTH));

        term.termErase(10, 5, 3);

        for (int col = 0; col < WIDTH; col++) {
            AngbandDisplayCharacter expected = (col >= 10 && col < 13)
                    ? new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE)
                    : new AngbandDisplayCharacter('X', ColourEnum.COLOUR_RED);
            assertEquals(expected, grid.get(5, col), "column " + col);
        }

        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_BLUE, "A"));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_BLUE), grid.get(5, 10));
    }

    /**
     * {@code Term_erase} cuts the count to what is left of the row ({@code n = w - x}), so the run
     * never carries on into the next one.
     *
     * <p>Function aCountPastTheRightEdgeStopsThere coded on 261230, commented in full on 261230.
     */
    @Test
    void aCountPastTheRightEdgeStopsThere() {
        term.termPutstr(0, 5, -1, ColourEnum.COLOUR_RED, "X".repeat(WIDTH));
        term.termPutstr(0, 6, -1, ColourEnum.COLOUR_RED, "X".repeat(WIDTH));

        term.termErase(75, 5, 255);

        for (int col = 0; col < WIDTH; col++) {
            AngbandDisplayCharacter expected = col >= 75
                    ? new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE)
                    : new AngbandDisplayCharacter('X', ColourEnum.COLOUR_RED);
            assertEquals(expected, grid.get(5, col), "column " + col);
            assertEquals(new AngbandDisplayCharacter('X', ColourEnum.COLOUR_RED), grid.get(6, col),
                    "row below, column " + col);
        }
    }

    /**
     * The blanking loop does not run for a count of zero, but {@code Term_gotoxy} has already
     * moved the cursor.
     *
     * <p>Function aZeroCountMovesTheCursorAndBlanksNothing coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void aZeroCountMovesTheCursorAndBlanksNothing() {
        term.termErase(10, 5, 0);

        for (int col = 0; col < WIDTH; col++) {
            assertNull(grid.get(5, col), "column " + col);
        }

        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_RED, "A"));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_RED), grid.get(5, 10));
    }

    /**
     * A write that reaches the right edge leaves the cursor unusable. {@code Term_erase} goes
     * through {@code Term_gotoxy}, which makes it usable again.
     *
     * <p>Function anEraseMakesAnUnusableCursorUsableAgain coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void anEraseMakesAnUnusableCursorUsableAgain() {
        term.termPutstr(0, 5, -1, ColourEnum.COLOUR_RED, "X".repeat(WIDTH));
        assertEquals(-1, term.addstr(-1, ColourEnum.COLOUR_RED, "A"));

        term.termErase(10, 6, 3);

        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_BLUE, "A"));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_BLUE), grid.get(6, 10));
    }

    /**
     * When {@code Term_gotoxy} refuses the position, {@code Term_erase} returns at once, so an
     * unusable cursor stays unusable.
     *
     * <p>Function aRefusedEraseLeavesAnUnusableCursorAsItWas coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void aRefusedEraseLeavesAnUnusableCursorAsItWas() {
        term.termPutstr(0, 5, -1, ColourEnum.COLOUR_RED, "X".repeat(WIDTH));

        term.termErase(-1, 6, 3);

        assertEquals(-1, term.addstr(-1, ColourEnum.COLOUR_BLUE, "A"));
    }
}
