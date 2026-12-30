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

/**
 * {@link Term#clearFrom}, checked against C's {@code clear_from}
 * ({@code [C] src/ui-input.c}): {@code for (y = row; y < Term->hgt; y++) Term_erase(0, y, 255);}
 * - every row from {@code row} up to but not including the terminal's height is blanked in
 * white, and rows above {@code row} are left exactly as they were.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermClearFromTest {

    private static final int WIDTH = 80;
    private static final int HEIGHT = 24;

    private Term term;
    private CellGrid grid;

    @BeforeEach
    void buildAnEightyByTwentyFourTermWithEveryRowFilled() {
        term = new Term();
        grid = new CellGrid(HEIGHT, WIDTH);
        term.termInit(WIDTH, HEIGHT, 1024, new Screen(grid, new ArrayList<>()));

        for (int row = 0; row < HEIGHT; row++) {
            for (int col = 0; col < WIDTH; col++) {
                grid.set(row, col, new AngbandDisplayCharacter('X', ColourEnum.COLOUR_RED));
            }
        }
    }

    private AngbandDisplayCharacter cell(int row, int col) {
        return grid.get(row, col);
    }

    /**
     * Clearing from a middle row blanks that row and every row below it, in white, across
     * the whole width - C's {@code Term_erase(0, y, 255)} clamping {@code n} down to the
     * terminal's actual width.
     */
    @Test
    void clearingFromAMiddleRowBlanksItAndEveryRowBelow() {
        term.clearFrom(10);

        for (int row = 10; row < HEIGHT; row++) {
            assertEquals(' ', cell(row, 0).getCharacter());
            assertEquals(ColourEnum.COLOUR_WHITE, cell(row, 0).getAttributeColour());
            assertEquals(' ', cell(row, WIDTH - 1).getCharacter());
            assertEquals(ColourEnum.COLOUR_WHITE, cell(row, WIDTH - 1).getAttributeColour());
        }
    }

    /**
     * Rows above the requested row are untouched - only {@code row} onward is cleared.
     */
    @Test
    void rowsAboveTheRequestedRowAreUntouched() {
        term.clearFrom(10);

        assertEquals('X', cell(9, 0).getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell(9, 0).getAttributeColour());
        assertEquals('X', cell(0, WIDTH - 1).getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell(0, WIDTH - 1).getAttributeColour());
    }

    /**
     * {@code row} of {@code 0} clears the entire terminal.
     */
    @Test
    void aRowOfZeroClearsTheWholeTerminal() {
        term.clearFrom(0);

        for (int row = 0; row < HEIGHT; row++) {
            assertEquals(' ', cell(row, 0).getCharacter());
            assertEquals(' ', cell(row, WIDTH - 1).getCharacter());
        }
    }

    /**
     * A row equal to the height is one past the last valid row - C's loop bound
     * {@code y < Term->hgt} - and clears nothing.
     */
    @Test
    void aRowEqualToTheHeightClearsNothing() {
        term.clearFrom(HEIGHT);

        for (int row = 0; row < HEIGHT; row++) {
            assertEquals('X', cell(row, 0).getCharacter());
            assertEquals(ColourEnum.COLOUR_RED, cell(row, 0).getAttributeColour());
        }
    }

    /**
     * The last row, {@code HEIGHT - 1}, is in range on its own and is the only row cleared.
     */
    @Test
    void clearingFromTheLastRowClearsOnlyThatRow() {
        term.clearFrom(HEIGHT - 1);

        assertEquals(' ', cell(HEIGHT - 1, 0).getCharacter());
        assertEquals('X', cell(HEIGHT - 2, 0).getCharacter());
    }

    /**
     * A negative row runs the loop from a negative index, but each of those out-of-range
     * calls no-ops the way {@code GridRegion.put} clips a negative row - so the net effect is
     * the same as clearing from {@code 0}, not a crash and not "clear nothing".
     */
    @Test
    void aNegativeRowStillClearsEveryValidRow() {
        term.clearFrom(-5);

        for (int row = 0; row < HEIGHT; row++) {
            assertEquals(' ', cell(row, 0).getCharacter());
            assertEquals(ColourEnum.COLOUR_WHITE, cell(row, 0).getAttributeColour());
        }
    }

    /**
     * The column the cursor is put at before each cursor test, away from the column {@code 0} that
     * {@code Term_erase} moves it to.
     *
     * <p>Field START_COL coded on 261230, commented in full on 261230.
     */
    private static final int START_COL = 5;

    /**
     * The row the cursor is put at before each cursor test. No test expects the cursor to be moved
     * to this row.
     *
     * <p>Field START_ROW coded on 261230, commented in full on 261230.
     */
    private static final int START_ROW = 3;

    /**
     * Puts the cursor at ({@link #START_COL}, {@link #START_ROW}), clears from {@code row}, then
     * writes one letter with {@link Term#addstr}, which draws wherever the cursor was left.
     *
     * <p>Function assertCursorAfterClearing coded on 261230, commented in full on 261230.
     *
     * @param row         the row to clear from
     * @param expectedCol the column C leaves the cursor at
     * @param expectedRow the row C leaves the cursor at
     */
    private void assertCursorAfterClearing(int row, int expectedCol, int expectedRow) {
        term.gotoXY(START_COL, START_ROW);

        term.clearFrom(row);

        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_BLUE, "A"));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_BLUE), cell(expectedRow, expectedCol));
    }

    /**
     * {@code Term_erase} opens with {@code Term_gotoxy(0, y)}, so each pass of {@code clear_from}'s
     * loop moves the cursor, and the last pass leaves it at column {@code 0} of the last row.
     *
     * <p>Function clearingEveryRowLeavesTheCursorOnTheLastRow coded on 261230, commented in full on 261230.
     */
    @Test
    void clearingEveryRowLeavesTheCursorOnTheLastRow() {
        assertCursorAfterClearing(0, 0, HEIGHT - 1);
    }

    /**
     * The final cursor row is the last row of the terminal, not the row cleared from.
     *
     * <p>Function clearingFromAMiddleRowLeavesTheCursorOnTheLastRow coded on 261230, commented in full on 261230.
     */
    @Test
    void clearingFromAMiddleRowLeavesTheCursorOnTheLastRow() {
        assertCursorAfterClearing(10, 0, HEIGHT - 1);
    }

    /**
     * Two rows are cleared, and the second pass of the loop leaves the cursor on the last row.
     *
     * <p>Function clearingFromTheSecondToLastRowLeavesTheCursorOnTheLastRow coded on 261230, commented in full on 261230.
     */
    @Test
    void clearingFromTheSecondToLastRowLeavesTheCursorOnTheLastRow() {
        assertCursorAfterClearing(HEIGHT - 2, 0, HEIGHT - 1);
    }

    /**
     * The loop runs once, for the last row, and leaves the cursor there.
     *
     * <p>Function clearingFromTheLastRowLeavesTheCursorOnIt coded on 261230, commented in full on 261230.
     */
    @Test
    void clearingFromTheLastRowLeavesTheCursorOnIt() {
        assertCursorAfterClearing(HEIGHT - 1, 0, HEIGHT - 1);
    }

    /**
     * With {@code row} equal to the height the loop never runs, so {@code Term_gotoxy} is never
     * called.
     *
     * <p>Function clearingNothingLeavesTheCursorAlone coded on 261230, commented in full on 261230.
     */
    @Test
    void clearingNothingLeavesTheCursorAlone() {
        assertCursorAfterClearing(HEIGHT, START_COL, START_ROW);
    }

    /**
     * {@code Term_gotoxy} refuses the negative rows, but the loop carries on into the valid ones and
     * ends on the last row.
     *
     * <p>Function clearingFromANegativeRowLeavesTheCursorOnTheLastRow coded on 261230, commented in full on 261230.
     */
    @Test
    void clearingFromANegativeRowLeavesTheCursorOnTheLastRow() {
        assertCursorAfterClearing(-5, 0, HEIGHT - 1);
    }

    /**
     * The last row comes from the terminal's own height, as C's loop bound {@code Term->hgt} does,
     * and not from the usual 24 rows. Checked on a shorter and a taller terminal.
     *
     * <p>Function theLastRowComesFromTheTerminalsOwnHeight coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void theLastRowComesFromTheTerminalsOwnHeight() {
        for (int height : new int[]{10, 50}) {
            term = new Term();
            grid = new CellGrid(height, WIDTH);
            term.termInit(WIDTH, height, 1024, new Screen(grid, new ArrayList<>()));

            assertCursorAfterClearing(0, 0, height - 1);
        }
    }
}
