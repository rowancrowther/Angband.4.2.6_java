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
 * {@link Term#cPrt} and {@link Term#prt}, checked against C's {@code c_prt} and {@code prt}
 * ({@code [C] src/ui-output.c}): both clear the rest of the line with {@code Term_erase}, then dump
 * the string with {@code Term_addstr}. {@code Term_erase} moves the cursor with
 * {@code Term_gotoxy}, which refuses an out-of-range {@code row}/{@code col} and leaves the cursor
 * where it was. {@code c_prt} does not check for that, so {@code Term_addstr} then writes the string
 * at the old cursor position. {@code c_prt} is {@code void}, so these tests check what gets drawn
 * rather than a returned status code the way {@code TermPutStrTest} does for {@code cPutStr}.
 *
 * <p>Class TermPrtTest coded before 261230, comment updated on 261230.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermPrtTest {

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

    private AngbandDisplayCharacter cell(int row, int col) {
        return grid.get(row, col);
    }

    /**
     * An ordinary in-range write: the string lands in the given colour starting at
     * {@code (row, col)}, and the rest of the line to its right is blanked in white by the
     * {@code Term_erase(col, row, 255)} step that runs first.
     */
    @Test
    void anOrdinaryWriteErasesToEndOfLineThenPlacesTheString() {
        term.cPrt(ColourEnum.COLOUR_RED, "Hi", 5, 10);

        assertEquals('H', cell(5, 10).getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell(5, 10).getAttributeColour());
        assertEquals('i', cell(5, 11).getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell(5, 11).getAttributeColour());

        assertEquals(' ', cell(5, 12).getCharacter());
        assertEquals(ColourEnum.COLOUR_WHITE, cell(5, 12).getAttributeColour());
        assertEquals(' ', cell(5, WIDTH - 1).getCharacter());
        assertEquals(ColourEnum.COLOUR_WHITE, cell(5, WIDTH - 1).getAttributeColour());
    }

    /**
     * A cell to the left of the write is untouched - only {@code col} onward is erased.
     */
    @Test
    void aCellBeforeTheWriteIsUntouched() {
        term.cPrt(ColourEnum.COLOUR_RED, "Hi", 5, 10);

        assertNull(cell(5, 9));
    }

    /**
     * {@code prt} is {@code c_prt} fixed to white - the same write, with no colour argument.
     */
    @Test
    void prtWritesInWhite() {
        term.prt("Hi", 5, 10);

        assertEquals('H', cell(5, 10).getCharacter());
        assertEquals(ColourEnum.COLOUR_WHITE, cell(5, 10).getAttributeColour());
    }

    /**
     * The top-left corner, {@code (0, 0)}, is in range.
     */
    @Test
    void theFirstCellIsInRange() {
        term.cPrt(ColourEnum.COLOUR_WHITE, "A", 0, 0);

        assertEquals('A', cell(0, 0).getCharacter());
    }

    /**
     * The bottom-right corner, {@code (width - 1, height - 1)}, is in range.
     */
    @Test
    void theLastCellIsInRange() {
        term.cPrt(ColourEnum.COLOUR_WHITE, "A", HEIGHT - 1, WIDTH - 1);

        assertEquals('A', cell(HEIGHT - 1, WIDTH - 1).getCharacter());
    }

    /**
     * Puts the cursor at column 2 of row 1, calls {@code cPrt} with a position off the screen, and
     * checks that "Hi" is at the old cursor position and that no other cell was touched.
     *
     * <p>Function assertWritesAtTheOldCursor coded on 261230, commented in full on 261230.
     *
     * @param row the out-of-range row, or a good row if {@code col} is the bad one
     * @param col the out-of-range column, or a good column if {@code row} is the bad one
     */
    private void assertWritesAtTheOldCursor(int row, int col) {
        term.gotoXY(2, 1);

        term.cPrt(ColourEnum.COLOUR_RED, "Hi", row, col);

        for (int r = 0; r < HEIGHT; r++) {
            for (int c = 0; c < WIDTH; c++) {
                if (r == 1 && c == 2) {
                    assertEquals(new AngbandDisplayCharacter('H', ColourEnum.COLOUR_RED), cell(r, c));
                } else if (r == 1 && c == 3) {
                    assertEquals(new AngbandDisplayCharacter('i', ColourEnum.COLOUR_RED), cell(r, c));
                } else {
                    assertNull(cell(r, c), "row " + r + ", column " + c);
                }
            }
        }
    }

    /**
     * A negative row is refused by {@code Term_gotoxy}, so nothing is erased and the string goes to
     * the old cursor position.
     *
     * <p>Function aNegativeRowWritesAtTheOldCursorPosition coded on 261230, commented in full on 261230.
     */
    @Test
    void aNegativeRowWritesAtTheOldCursorPosition() {
        assertWritesAtTheOldCursor(-1, 10);
    }

    /**
     * A row equal to the height is one past the last valid row, and is refused the same way.
     *
     * <p>Function aRowEqualToTheHeightWritesAtTheOldCursorPosition coded on 261230, commented in full on 261230.
     */
    @Test
    void aRowEqualToTheHeightWritesAtTheOldCursorPosition() {
        assertWritesAtTheOldCursor(HEIGHT, 10);
    }

    /**
     * A column equal to the width is one past the last valid column, and is refused the same way.
     *
     * <p>Function aColumnEqualToTheWidthWritesAtTheOldCursorPosition coded on 261230, commented in full on 261230.
     */
    @Test
    void aColumnEqualToTheWidthWritesAtTheOldCursorPosition() {
        assertWritesAtTheOldCursor(5, WIDTH);
    }

    /**
     * A negative column does not get clipped into range - it is C's {@code c_prt}
     * ({@code [C] src/ui-output.c}) that sets the actual contract here. {@code Term_erase}
     * ({@code [C] src/ui-term.c}) opens with {@code if (Term_gotoxy(x, y)) return (-1);}, and
     * {@code Term_gotoxy} itself never moves the cursor on an illegal request - so an
     * out-of-range column makes {@code Term_erase} fail immediately, before it blanks anything
     * or repositions the cursor. {@code c_prt} is {@code void} and never checks that failure,
     * so it calls {@code Term_addstr} unconditionally next - which writes at whatever cursor
     * position was already current, ignoring the requested {@code row}/{@code col} entirely.
     * On a freshly initialised term that stale position is {@code (0, 0)}, so the string lands
     * there instead of anywhere near row 5.
     */
    @Test
    void aNegativeColumnWritesAtTheStaleCursorPositionInstead() {
        term.cPrt(ColourEnum.COLOUR_RED, "Hi", 5, -1);

        assertEquals('H', cell(0, 0).getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell(0, 0).getAttributeColour());
        assertEquals('i', cell(0, 1).getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell(0, 1).getAttributeColour());

        assertNull(cell(5, 0));
    }

    /**
     * A string too long for the row is cut at the right edge by {@code Term_addstr}, which then marks
     * the cursor unusable.
     *
     * <p>Function aStringTooLongForTheRowIsCut coded on 261231, commented in full on 261231.
     */
    @Test
    void aStringTooLongForTheRowIsCut() {
        term.cPrt(ColourEnum.COLOUR_RED, "Hello", 5, WIDTH - 2);

        assertEquals('H', cell(5, WIDTH - 2).getCharacter());
        assertEquals('e', cell(5, WIDTH - 1).getCharacter());
        assertNull(cell(6, 0), "nothing wraps to the next row");
        assertEquals(-1, term.addstr(-1, ColourEnum.COLOUR_RED, "X"));
    }

    /**
     * With the position off the screen, {@code Term_erase} leaves an unusable cursor as it was, so
     * {@code Term_addstr} then refuses too and nothing is drawn.
     *
     * <p>Function anOffScreenPrtWithAnUnusableCursorDrawsNothing coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void anOffScreenPrtWithAnUnusableCursorDrawsNothing() {
        term.cPrt(ColourEnum.COLOUR_RED, "Hello", 5, WIDTH - 2);

        term.cPrt(ColourEnum.COLOUR_BLUE, "Z", HEIGHT, 0);

        for (int r = 0; r < HEIGHT; r++) {
            for (int c = 0; c < WIDTH; c++) {
                if (cell(r, c) != null) {
                    assertEquals(ColourEnum.COLOUR_RED, cell(r, c).getAttributeColour());
                }
            }
        }
    }
}
