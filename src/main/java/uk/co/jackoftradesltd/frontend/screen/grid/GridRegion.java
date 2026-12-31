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

import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;

import java.util.Arrays;

/**
 * A rectangle into a {@link CellGrid} that translates and clips coordinates - the operations
 * layer of the drawing architecture set out in {@code docs/UIPanelArchitecture.md}. No C
 * original: this class is new architecture, not a port. The nearest thing in C is
 * {@code struct region} ({@code ui-output.h}), a rectangle used to erase an area, to test where a
 * mouse click fell and to lay out what is drawn there. It does not translate or clip the drawing
 * calls themselves, which take screen coordinates and are bounded only by the terminal
 * ({@code ui-term.c}).
 *
 * <p>The point of a region is that "draw a portion of the screen" becomes "hand an event a
 * region and let it draw at 0,0" - the event never learns where on screen it sits, and cannot
 * scribble outside its box. Every public method here clips silently rather than throwing on an
 * out-of-range row or column, since the game prints overrunning strings constantly and clipping
 * is the common case, not an error. {@link CellGrid#set} is the layer that throws instead -
 * by the time a coordinate reaches it, the arithmetic is already done, so an out-of-range call
 * there is a defect, not a normal case. The defect is in this class if the region fits its grid,
 * and in whoever built the region if it does not: nothing here checks the fit, and drawing on the
 * part that overhangs throws an {@link IndexOutOfBoundsException}.
 *
 * <p>There is no {@code sub()} method and no nesting: a region is a flat rectangle into the
 * grid.
 *
 * <p>Class GridRegion coded on 260909, commented in full on 261231.
 */
public final class GridRegion {
    /**
     * The grid this region writes into. Coordinates passed to this class are region-local;
     * they are translated by {@link #top}/{@link #left} only at the point of writing here. The
     * grid is shared, not copied, so what one region writes is seen by every other region on the
     * same grid. C has no member for this: its drawing functions work on whichever terminal the
     * {@code Term} global points to ({@code ui-term.c}).
     *
     * <p>Field grid coded on 260909, commented in full on 261231.
     */
    private final CellGrid grid;
    /**
     * The row of {@link #grid} that this region's row 0 sits on.
     *
     * <p>Field top coded on 260909, commented in full on 261231.
     */
    private final int top;
    /**
     * The column of {@link #grid} that this region's column 0 sits on.
     *
     * <p>Field left coded on 260909, commented in full on 261231.
     */
    private final int left;
    /**
     * This region's own height, in rows. Every row check is measured against this, not against
     * the height of {@link #grid}.
     *
     * <p>Field rows coded on 260909, commented in full on 261231.
     */
    private final int rows;
    /**
     * This region's own width, in columns. Every column check is measured against this, not
     * against the width of {@link #grid}.
     *
     * <p>Field cols coded on 260909, commented in full on 261231.
     */
    private final int cols;

    /**
     * Builds a region occupying the rectangle ({@code top}, {@code left}) to
     * ({@code top + rows}, {@code left + cols}) of {@code grid}. Nothing here validates that
     * rectangle against the grid's own size - that is the caller's responsibility, as with
     * {@link Screen#root()}, which sizes a region to exactly match its grid. A rectangle that
     * overhangs the grid is accepted here, and throws an {@link IndexOutOfBoundsException} later,
     * when something is drawn on the part that overhangs.
     *
     * <p>All four numbers are taken literally. C's {@code region_calculate} ({@code ui-output.c})
     * instead reads a negative position, or a size at or below zero, as relative to the far edge
     * of the terminal. Here a height or width at or below zero makes a region that draws nothing.
     * The arguments run row before column, where C's {@code struct region} declares the column
     * first.
     *
     * <p>Constructor GridRegion coded on 260909, commented in full on 261231.
     *
     * @param grid the grid this region writes into
     * @param top  this region's row offset within {@code grid}
     * @param left this region's column offset within {@code grid}
     * @param rows this region's height, in region-local rows
     * @param cols this region's width, in region-local columns
     */
    public GridRegion(CellGrid grid, int top, int left, int rows, int cols) {
        this.grid = grid;
        this.top = top;
        this.left = left;
        this.rows = rows;
        this.cols = cols;
    }

    /**
     * Writes one cell, or nothing if ({@code row}, {@code col}) falls outside this region. Every
     * other write in this class ends up here.
     *
     * <p>Bounds-checks {@code row}/{@code col} in this region's own, untranslated coordinates
     * against {@link #rows}/{@link #cols}, and translates by {@link #top}/{@link #left} only at
     * the {@link CellGrid#set} call - never before, so the check and the write agree on which
     * rectangle they mean.
     *
     * <p>An out-of-range {@code row} or {@code col} draws nothing at all rather than throwing;
     * clipping is this class's whole job, so a caller handing in a coordinate outside this
     * region's rectangle is a normal case, not a bug. C's {@code Term_putch} and {@code Term_draw}
     * ({@code ui-term.c}) likewise write nothing for a location off the terminal, though they
     * report it by returning {@code -1}, and this returns nothing.
     *
     * <p>Function put coded on 260909, commented in full on 261231.
     *
     * @param row       the row to write to, in this region's own coordinates
     * @param col       the column to write to, in this region's own coordinates
     * @param character the character to write
     */
    public void put(int row, int col, AngbandDisplayCharacter character) {
        if (row >= rows || row < 0 || col >= cols || col < 0) return;

        grid.set(row + top, col + left, character);
    }

    /**
     * Writes a single glyph in the given colour - a convenience wrapper that builds the
     * {@link AngbandDisplayCharacter} and delegates to {@link #put(int, int, AngbandDisplayCharacter)}
     * for the actual bounds-checked write.
     *
     * <p>The nearest C function is {@code Term_putch} ({@code ui-term.c}), which takes the column,
     * the row, the colour and then the character. It refuses a NUL character, which this writes.
     * A {@code char} cannot hold a code point above {@code 0xFFFF}; for one of those, build the
     * {@link AngbandDisplayCharacter} and call the other overload.
     *
     * <p>Function put coded on 260909, commented in full on 261231.
     *
     * @param row    the row to write to, in this region's own coordinates
     * @param col    the column to write to, in this region's own coordinates
     * @param glyph  the character to display
     * @param colour the colour to display it in
     */
    public void put(int row, int col, char glyph, ColourEnum colour) {
        AngbandDisplayCharacter character = new AngbandDisplayCharacter(glyph, colour);
        put(row, col, character);
    }

    /**
     * Writes a string starting at ({@code row}, {@code col}), in one colour and on one background,
     * clipping it to this region's rectangle rather than rejecting the call. Every cell it writes gets
     * the background, and a cell it clips keeps the one it had. The clip contract, in full:
     *
     * <ul>
     *     <li>A bad {@code row} - negative, or at or past {@link #rows} - draws nothing at all.
     *     There is no wrapping to the next line.</li>
     *     <li>A string starting at a negative {@code col} drops its first {@code -col}
     *     characters and draws the remainder from column 0; it is not discarded whole. If the
     *     whole string would be dropped, nothing is drawn.</li>
     *     <li>A {@code col} already at or past {@link #cols} draws nothing.</li>
     *     <li>A string overrunning the right edge draws only its first {@code cols - col}
     *     characters.</li>
     *     <li>The negative-{@code col} rule and the right-edge rule can both apply to the same
     *     call, in that order.</li>
     * </ul>
     *
     * <p>A character here is a whole code point, and each one takes one cell. A glyph above
     * {@code 0xFFFF} is two {@code char}s in a Java string, but it is counted, dropped and drawn
     * as one.
     *
     * <p>The nearest C function is {@code Term_putstr} ({@code ui-term.c}), which takes the column
     * before the row. It cuts a string at the right edge as this does, but refuses a starting
     * position that is off the screen on any side, so a negative column draws nothing there. C
     * also takes a maximum length and leaves the cursor after the text; neither exists here. A C
     * string ends at its first NUL, where a NUL in {@code s} is written to a cell like any other
     * character.
     *
     * <p>Function put coded on 260909, commented in full on 261231, updated on 261231 to take the
     * background colour.
     *
     * @param row              the row to write to, in this region's own coordinates
     * @param col              the column the string starts at, in this region's own coordinates
     * @param s                the string to write
     * @param colour           the colour to display it in
     * @param backgroundColour the colour to fill each cell with, behind the character
     */
    public void put(int row, int col, String s, ColourEnum colour, ColourEnum backgroundColour) {
        int [] codePoints = s.codePoints().toArray();

        // Is it out of bounds vertically
        if (row < 0 || row >= rows) return;

        // Is the string starting before the region
        if (col < 0) {
            if (codePoints.length + col < 0) return;
            codePoints = Arrays.stream(codePoints).skip(-col).toArray();
            col = 0;
        }

        // Is the string starting after the end of the region. Without this check, a col past the
        // width would ask copyOf below for a negative length, which throws
        if (col >= cols) return;

        // Is the string too long for the region or dropping off the end
        if (col + codePoints.length > cols) {
            codePoints = Arrays.copyOf(codePoints, cols - col);
        }

        for (int index = 0; index < codePoints.length; index++) {
            AngbandDisplayCharacter character = new AngbandDisplayCharacter(codePoints[index], colour, backgroundColour);
            put(row, col + index, character);
        }
    }

    /**
     * Writes a string on the ordinary {@link ColourEnum#COLOUR_DARK} background. It is clipped as
     * {@link #put(int, int, String, ColourEnum, ColourEnum)} describes, which does the work.
     *
     * <p>Function put coded on 260909, commented in full on 261231, updated on 261231 when it began
     * handing over to the method that takes a background.
     *
     * @param row    the row to write to, in this region's own coordinates
     * @param col    the column the string starts at, in this region's own coordinates
     * @param s      the string to write
     * @param colour the colour to display it in
     */
    public void put(int row, int col, String s, ColourEnum colour) {
        put(row, col, s, colour, ColourEnum.COLOUR_DARK);
    }

    /**
     * Blanks {@code n} cells starting at ({@code row}, {@code col}), by writing a string of
     * {@code n} spaces through {@link #put(int, int, String, ColourEnum)} - so it inherits that
     * method's clip contract for free: a negative {@code col} drops its overhanging cells, and
     * a run overrunning the right edge is clamped to {@code cols - col}.
     *
     * <p>{@code n} at or below zero draws nothing, checked here rather than left to
     * {@code " ".repeat}, which throws on a negative count.
     *
     * <p>The nearest C function is {@code Term_erase} ({@code ui-term.c}), which takes the column
     * before the row. It also writes white spaces, cuts a run that passes the right edge, and
     * changes nothing for a count at or below zero, so a caller's deliberately large count such as
     * {@code 255} works in both. They differ at the left edge: C refuses a negative column and
     * erases nothing, where this erases whatever part of the run reaches the region. C also moves
     * the cursor to the start of the run, and a region has no cursor.
     *
     * <p>Function erase coded on 260909, commented in full on 261231.
     *
     * @param row the row to erase, in this region's own coordinates
     * @param col the column the erased run starts at, in this region's own coordinates
     * @param n   how many cells to blank
     */
    public void erase(int row, int col, int n) {
        // Nothing to blank, and repeat below throws on a negative count
        if (n <= 0) return;

        put(row, col, " ".repeat(n), ColourEnum.COLOUR_WHITE);
    }

    /**
     * Blanks every cell in this region, by writing a space through every ({@code row},
     * {@code col}) pair in its rectangle. Nothing outside the rectangle changes.
     *
     * <p>The nearest C function is {@code region_erase} ({@code ui-output.c}), which calls
     * {@code Term_erase} once for each row of a region. Both leave a white space in every cell.
     * This is not C's {@code Term_clear} ({@code ui-term.c}), which clears the whole terminal,
     * resets the cursor and asks for a total erase.
     *
     * <p>Function clear coded on 260909, commented in full on 261231.
     */
    public void clear() {
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                put(row, col, ' ', ColourEnum.COLOUR_WHITE);
            }
        }
    }

    /**
     * This region's own width, in columns - the extent every clip check in this class is
     * measured against, not {@link #grid}'s. C keeps it as the {@code width} member of
     * {@code struct region} ({@code ui-output.h}), which may be zero or negative to mean a width
     * relative to the right of the screen. Here it is returned exactly as the constructor was
     * given it.
     *
     * <p>Function cols coded on 260909, commented in full on 261231.
     *
     * @return this region's width, in columns
     */
    public int cols() {
        return cols;
    }

    /**
     * This region's own height, in rows - the extent every clip check in this class is
     * measured against, not {@link #grid}'s. C keeps it as the {@code page_rows} member of
     * {@code struct region} ({@code ui-output.h}), which may be zero or negative to mean a height
     * relative to the bottom of the screen. Here it is returned exactly as the constructor was
     * given it.
     *
     * <p>Function rows coded on 260909, commented in full on 261231.
     *
     * @return this region's height, in rows
     */
    public int rows() {
        return rows;
    }
}
