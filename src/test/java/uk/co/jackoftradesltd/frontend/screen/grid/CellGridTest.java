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

package uk.co.jackoftradesltd.frontend.screen.grid;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link CellGrid} against the decisions recorded in {@code docs/UIPanelArchitecture.md},
 * which is the spec: this is new architecture, not a port. Where C does a comparable job the
 * expected values follow it too. {@code Term_what} ({@code ui-term.c}) gives the bounds for a read,
 * {@code Term_queue_char} what a write stores, and {@code term_win_copy} what a copy carries over.
 * C has nothing like {@code set}'s refusal of a bad coordinate, {@code copy}'s independence from
 * later writes to a new grid, or {@code getCells}.
 *
 * <p>Class CellGridTest coded on 260909, commented in full on 260909, updated on 261231 with the
 * zero-row cases and the check on what {@code set}'s exception says, and again on 261231 with the
 * cases taken from {@code Term_what} and {@code Term_queue_char}.
 *
 * @author Rowan Crowther
 */
class CellGridTest {

    private static final int ROWS = 6;
    private static final int COLS = 9;

    private static final AngbandDisplayCharacter A =
            new AngbandDisplayCharacter('A', ColourEnum.COLOUR_GREEN);
    private static final AngbandDisplayCharacter B =
            new AngbandDisplayCharacter('B', ColourEnum.COLOUR_RED);

    @Nested
    @DisplayName("construction")
    class Construction {

        @Test
        @DisplayName("rows() and cols() report the constructed size")
        void reportsConstructedSize() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            assertEquals(ROWS, grid.rows());
            assertEquals(COLS, grid.cols());
        }

        /**
         * Deliberately different from {@code JPanelArea}'s constructor, which fills every cell
         * with a blank space ({@code SwingUI.java}). {@link CellGrid} allocates and nothing more,
         * as C's {@code term_win_init} ({@code ui-term.c}) zeroes its cells rather than filling them
         * with spaces. It makes no difference on screen: {@code JPanelAreaPaintTest} pins that a
         * {@code null} cell is painted black, like a blank one.
         *
         * <p>Function everyCellStartsNull coded on 260909, comment updated on 261231.
         */
        @Test
        @DisplayName("every cell starts null - construction does not pre-fill blanks")
        void everyCellStartsNull() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            for (int row = 0; row < ROWS; row++) {
                for (int col = 0; col < COLS; col++) {
                    assertNull(grid.get(row, col), "cell (" + row + ", " + col + ")");
                }
            }
        }

        /**
         * {@code cols()} reads {@code cells[0].length} with no guard, per the design doc: a
         * zero-row grid is not a case the class defends against, so it surfaces as the ordinary
         * Java exception rather than a swallowed {@code 0}.
         */
        @Test
        @DisplayName("cols() on a zero-row grid throws, rather than returning 0")
        void colsOnZeroRowGridThrows() {
            CellGrid grid = new CellGrid(0, COLS);

            assertThrows(ArrayIndexOutOfBoundsException.class, grid::cols);
        }
    }

    @Nested
    @DisplayName("get(row, col)")
    class Get {

        @Test
        @DisplayName("returns what set(row, col, ...) last wrote")
        void returnsWhatWasSet() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(2, 3, A);

            assertEquals(A, grid.get(2, 3));
        }

        @Test
        @DisplayName("the last valid row and column are readable")
        void lastValidCellIsReadable() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(ROWS - 1, COLS - 1, A);

            assertEquals(A, grid.get(ROWS - 1, COLS - 1));
        }

        @Test
        @DisplayName("a negative row returns null, not an exception")
        void negativeRowReturnsNull() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            assertNull(grid.get(-1, 0));
        }

        @Test
        @DisplayName("a row at the grid's height returns null")
        void rowAtGridHeightReturnsNull() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            assertNull(grid.get(ROWS, 0));
        }

        @Test
        @DisplayName("a negative column returns null")
        void negativeColumnReturnsNull() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            assertNull(grid.get(0, -1));
        }

        @Test
        @DisplayName("a column at the grid's width returns null")
        void columnAtGridWidthReturnsNull() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            assertNull(grid.get(0, COLS));
        }

        /**
         * Every row is out of range on a zero-row grid, so the row check answers before the column
         * check can read the first row, which is not there.
         *
         * <p>Function zeroRowGridReturnsNull coded on 261231, commented in full on 261231.
         */
        @Test
        @DisplayName("a zero-row grid returns null, not an exception")
        void zeroRowGridReturnsNull() {
            CellGrid grid = new CellGrid(0, COLS);

            assertNull(grid.get(0, 0));
        }

        /**
         * C's {@code Term_what} ({@code ui-term.c}) refuses any column or row below zero or not below
         * the size, however far out, so the ends of the {@code int} range are answered like any
         * other miss.
         *
         * <p>Function farOutOfRangeReturnsNull coded on 261231, commented in full on 261231.
         */
        @Test
        @DisplayName("coordinates at the ends of the int range return null")
        void farOutOfRangeReturnsNull() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            assertNull(grid.get(Integer.MIN_VALUE, 0));
            assertNull(grid.get(Integer.MAX_VALUE, 0));
            assertNull(grid.get(0, Integer.MIN_VALUE));
            assertNull(grid.get(0, Integer.MAX_VALUE));
        }
    }

    @Nested
    @DisplayName("set(row, col, character)")
    class Set {

        /**
         * Checks that {@code set} refuses the coordinate and says what was wrong: the row and column
         * asked for, and the size of the grid. Checking the type alone would not pin the guard, since
         * Java's own {@link ArrayIndexOutOfBoundsException} is an {@link IndexOutOfBoundsException}
         * too. The rest of the wording is left free.
         *
         * <p>Function assertRefused coded on 261231, commented in full on 261231.
         *
         * @param row the row to write to
         * @param col the column to write to
         */
        private void assertRefused(int row, int col) {
            CellGrid grid = new CellGrid(ROWS, COLS);

            String message = assertThrows(IndexOutOfBoundsException.class,
                    () -> grid.set(row, col, A)).getMessage();

            assertTrue(message.contains(row + "/" + col), message);
            assertTrue(message.contains(ROWS + "/" + COLS), message);
        }

        @Test
        @DisplayName("a later set(...) overwrites an earlier one at the same cell")
        void laterSetOverwritesEarlierOne() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(1, 1, A);
            grid.set(1, 1, B);

            assertEquals(B, grid.get(1, 1));
        }

        /**
         * C's {@code Term_queue_char} ({@code ui-term.c}) ignores a write only when the colour and
         * the character both match what is there, so a change to either one alone is stored.
         *
         * <p>Function changeOfColourOrGlyphAloneIsStored coded on 261231, commented in full on
         * 261231.
         */
        @Test
        @DisplayName("a change of colour alone, or of glyph alone, is stored")
        void changeOfColourOrGlyphAloneIsStored() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            AngbandDisplayCharacter recoloured =
                    new AngbandDisplayCharacter('A', ColourEnum.COLOUR_RED);
            AngbandDisplayCharacter reglyphed =
                    new AngbandDisplayCharacter('B', ColourEnum.COLOUR_GREEN);

            grid.set(1, 1, A);
            grid.set(1, 1, recoloured);
            assertEquals(recoloured, grid.get(1, 1));

            grid.set(1, 1, A);
            grid.set(1, 1, reglyphed);
            assertEquals(reglyphed, grid.get(1, 1));
        }

        /**
         * C's {@code Term_queue_char} ({@code ui-term.c}) stores into column {@code x} of row
         * {@code y} and nowhere else.
         *
         * <p>Function writesOnlyTheOneCell coded on 261231, commented in full on 261231.
         */
        @Test
        @DisplayName("writes the one cell and leaves every other alone")
        void writesOnlyTheOneCell() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            grid.set(2, 3, A);

            for (int row = 0; row < ROWS; row++) {
                for (int col = 0; col < COLS; col++) {
                    if (row == 2 && col == 3) {
                        assertEquals(A, grid.get(row, col));
                    } else {
                        assertNull(grid.get(row, col), "cell (" + row + ", " + col + ")");
                    }
                }
            }
        }

        /**
         * Building the message reads the first row, which a zero-row grid does not have, so the
         * exception is Java's own array one. It is still an {@link IndexOutOfBoundsException}, as
         * {@code set} promises.
         *
         * <p>Function setOnZeroRowGridThrows coded on 261231, commented in full on 261231.
         */
        @Test
        @DisplayName("writing to a zero-row grid throws, as cols() does")
        void setOnZeroRowGridThrows() {
            CellGrid grid = new CellGrid(0, COLS);

            assertThrows(ArrayIndexOutOfBoundsException.class, () -> grid.set(0, 0, A));
        }

        @Test
        @DisplayName("the last valid row and column are writable")
        void lastValidCellIsWritable() {
            CellGrid grid = new CellGrid(ROWS, COLS);

            grid.set(ROWS - 1, COLS - 1, A);

            assertEquals(A, grid.get(ROWS - 1, COLS - 1));
        }

        @Test
        @DisplayName("a negative row throws, rather than clipping")
        void negativeRowThrows() {
            assertRefused(-1, 0);
        }

        @Test
        @DisplayName("a row at the grid's height throws")
        void rowAtGridHeightThrows() {
            assertRefused(ROWS, 0);
        }

        @Test
        @DisplayName("a negative column throws")
        void negativeColumnThrows() {
            assertRefused(0, -1);
        }

        @Test
        @DisplayName("a column at the grid's width throws")
        void columnAtGridWidthThrows() {
            assertRefused(0, COLS);
        }
    }

    @Nested
    @DisplayName("copy()")
    class Copy {

        @Test
        @DisplayName("the copy starts out equal to the original, cell for cell")
        void copyStartsEqualToOriginal() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(0, 0, A);
            grid.set(ROWS - 1, COLS - 1, B);

            CellGrid copy = grid.copy();

            assertEquals(grid.rows(), copy.rows());
            assertEquals(grid.cols(), copy.cols());
            for (int row = 0; row < ROWS; row++) {
                for (int col = 0; col < COLS; col++) {
                    assertEquals(grid.get(row, col), copy.get(row, col), "cell (" + row + ", " + col + ")");
                }
            }
        }

        /**
         * The structural-copy guarantee {@code Screen.frame()} rests on: the copy's row arrays
         * must be independent of the original's, not aliased. A shallow {@code cells.clone()}
         * would pass every other test here but fail this one, since the row arrays - and so the
         * cells reachable through them - would still be shared.
         */
        @Test
        @DisplayName("writing to the original after copying does not change the copy")
        void writingToOriginalAfterCopyingDoesNotChangeCopy() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(3, 4, A);

            CellGrid copy = grid.copy();
            grid.set(3, 4, B);

            assertEquals(A, copy.get(3, 4));
            assertEquals(B, grid.get(3, 4));
        }

        @Test
        @DisplayName("writing to the copy does not change the original")
        void writingToCopyDoesNotChangeOriginal() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(3, 4, A);

            CellGrid copy = grid.copy();
            copy.set(3, 4, B);

            assertEquals(A, grid.get(3, 4));
            assertEquals(B, copy.get(3, 4));
        }

        /**
         * A zero-row grid is a bug, so {@code copy()} throws for one just as {@code cols()} does,
         * rather than handing on an empty grid.
         *
         * <p>Function copyOfZeroRowGridThrows coded on 261231, commented in full on 261231.
         */
        @Test
        @DisplayName("copying a zero-row grid throws, as cols() does")
        void copyOfZeroRowGridThrows() {
            CellGrid grid = new CellGrid(0, COLS);

            assertThrows(ArrayIndexOutOfBoundsException.class, grid::copy);
        }
    }

    @Nested
    @DisplayName("getCells()")
    class GetCells {

        @Test
        @DisplayName("returns every cell, matching get(row, col)")
        void returnsEveryCell() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(0, 0, A);
            grid.set(ROWS - 1, COLS - 1, B);

            AngbandDisplayCharacter[][] cells = grid.getCells();

            assertEquals(ROWS, cells.length);
            assertEquals(COLS, cells[0].length);
            for (int row = 0; row < ROWS; row++) {
                for (int col = 0; col < COLS; col++) {
                    assertEquals(grid.get(row, col), cells[row][col], "cell (" + row + ", " + col + ")");
                }
            }
        }

        /**
         * The outer array is a fresh {@code clone()}, so replacing an entry in it is invisible to
         * the grid - unlike the row-sharing case below, this level is independent.
         */
        @Test
        @DisplayName("replacing a row in the returned array does not change the grid")
        void replacingReturnedRowDoesNotChangeGrid() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(0, 0, A);

            AngbandDisplayCharacter[][] cells = grid.getCells();
            cells[0] = new AngbandDisplayCharacter[COLS];

            assertEquals(A, grid.get(0, 0));
        }

        /**
         * Pins down the shallow-clone caveat recorded on {@link CellGrid#getCells()}: unlike
         * {@link CellGrid#copy()}, the rows in the returned array are the same row-array
         * instances the grid holds internally, so a {@code set(...)} on the grid after
         * {@code getCells()} was called is visible through the array already handed out. A
         * caller that called {@link CellGrid#copy()} instead of {@link CellGrid#getCells()}
         * would not see this - see {@code Copy.writingToOriginalAfterCopyingDoesNotChangeCopy}.
         */
        @Test
        @DisplayName("a later set(...) on the grid is visible through the already-returned array")
        void laterSetIsVisibleThroughReturnedArray() {
            CellGrid grid = new CellGrid(ROWS, COLS);
            grid.set(2, 3, A);

            AngbandDisplayCharacter[][] cells = grid.getCells();
            grid.set(2, 3, B);

            assertEquals(B, cells[2][3]);
        }
    }
}
