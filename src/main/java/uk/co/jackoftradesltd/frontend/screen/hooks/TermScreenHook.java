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

package uk.co.jackoftradesltd.frontend.screen.hooks;

import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.frontend.screen.grid.GridRegion;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;

/**
 * The only {@link TermTextHook}: it draws text and blanks cells directly on a {@link Screen}'s
 * root {@link GridRegion}. It stands in for the functions a C front end installs as
 * {@code text_hook} and {@code wipe_hook}, such as {@code Term_text_gcu} and
 * {@code Term_wipe_gcu} ({@code [C] src/main-gcu.c}). Those are two of the ten hooks in
 * {@code struct term} ({@code [C] src/ui-term.h}); the other eight are not this class's concern.
 *
 * <p>It also does the cell writing that C does before any hook runs. In C,
 * {@code Term_queue_chars} and the loop in {@code Term_erase} ({@code [C] src/ui-term.c}) only
 * change {@code Term->scr}, and {@code Term_fresh} calls the hooks later for the cells that
 * changed. Here {@link uk.co.jackoftradesltd.frontend.screen.Term} calls this hook at once, on
 * every write, and the {@link Screen}'s grid is the record of what is on the screen.
 *
 * <p>{@link uk.co.jackoftradesltd.frontend.screen.Term} never touches the grid itself. It reaches
 * this class through its {@code outputHook} field, which
 * {@link uk.co.jackoftradesltd.frontend.screen.Term#termInit} fills with a new instance.
 *
 * <p>Class TermScreenHook coded on 260910, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class TermScreenHook implements TermTextHook {
    /**
     * The screen this hook draws and blanks on, through its {@link Screen#root()} region, which
     * covers the whole grid. Supplied at construction and never reassigned. The nearest thing in C
     * is the {@code data} member of {@code struct term} ({@code [C] src/ui-term.h}), through which a
     * front end's hook finds the window it draws in.
     *
     * <p>Field screen coded on 260910, commented in full on 261231.
     */
    private final Screen screen;

    /**
     * Wraps a {@link Screen} as the destination for every {@link #putStr} and {@link #erase} call
     * this hook receives. The screen is not copied, and is not checked for {@code null}: this hook
     * trusts whoever constructs it (in the running game,
     * {@link uk.co.jackoftradesltd.frontend.screen.Term#termInit}) to hand over the right one, which
     * is the {@link Screen} built and held by the
     * {@link uk.co.jackoftradesltd.frontend.screen.TermData} the terminal is linked to. The terminal
     * itself keeps no reference to it.
     *
     * <p>A C front end does the equivalent by assigning its own functions to {@code text_hook} and
     * {@code wipe_hook} when it sets the terminal up.
     *
     * <p>Constructor TermScreenHook coded on 260910, commented in full on 261231.
     *
     * @param screen the screen this hook draws and blanks on
     */
    public TermScreenHook(Screen screen) {
        this.screen = screen;
    }

    /**
     * Draw up to {@code n} characters of {@code string}, starting at column {@code x} of row
     * {@code y}, all in one colour.
     *
     * <p>{@link uk.co.jackoftradesltd.frontend.screen.Term#addstr} is the caller, and this call
     * stands in for the {@code Term_queue_chars} call inside C's {@code Term_addstr}
     * ({@code [C] src/ui-term.c}). Like {@code Term_queue_chars}, this does not move the cursor or
     * stop at the screen's edge on the cursor's behalf; {@code addstr} has done both. Two things C
     * does there have no counterpart: it records the range of columns that changed, for
     * {@code Term_fresh}, and it empties the cell's tile layer. A cell that already holds the same
     * character and colour is skipped in C and written again here, with the same result.
     *
     * <p>A character here is a whole code point, as C counts {@code wchar_t}s. A glyph above
     * {@code 0xFFFF} is two {@code char}s in a Java string, but it counts as one towards {@code n}
     * and is never cut in half.
     *
     * <p>{@code n >= 0} keeps the first {@code n} characters, or the whole string if it is shorter,
     * so an {@code n} of {@code 0} draws nothing. A negative {@code n} means "no limit", which
     * {@code Term_queue_chars} has no equivalent of; {@code addstr} never passes one. Whatever falls
     * outside the grid is clipped by {@link GridRegion#put}, where {@code Term_queue_chars} assumes
     * that every location it is given is on the screen.
     *
     * <p>The background is {@link ColourEnum#COLOUR_DARK}, so writing over a cell that had another
     * background puts it back to the ordinary one. The drawing itself is done by
     * {@link #putStr(int, int, int, ColourEnum, ColourEnum, String)}.
     *
     * <p>Function putStr(int, int, int, ColourEnum, String) coded on 260910, commented in full on
     * 261231, updated on 261231 when it began handing over to the other {@code putStr}.
     *
     * @param x      the column to draw at
     * @param y      the row to draw at
     * @param n      the maximum number of characters to draw, in code points; negative means no
     *               limit
     * @param colour the colour to draw the string in
     * @param string the string to draw
     */
    @Override
    public void putStr(int x, int y, int n, ColourEnum colour, String string) {
        putStr(x, y, n, colour, ColourEnum.COLOUR_DARK, string);
    }

    /**
     * Draw up to {@code n} characters of {@code string}, starting at column {@code x} of row
     * {@code y}, in one colour and on one background. {@code n} is counted, and the string clipped,
     * as {@link #putStr(int, int, int, ColourEnum, String)} describes.
     *
     * <p>C's {@code Term_queue_chars} ({@code [C] src/ui-term.c}) stores the background as part of
     * the cell's colour number, and the front end takes the two apart when it draws. Here
     * the cell holds them as two colours, and {@code SwingUI.JPanelArea} paints them.
     *
     * <p>Nothing but the shorter {@code putStr} calls this yet. It is for the port of C's map
     * drawing, which gives walls a background.
     *
     * <p>Function putStr(int, int, int, ColourEnum, ColourEnum, String) coded on 261231, commented in
     * full on 261231.
     *
     * @param x                the column to draw at
     * @param y                the row to draw at
     * @param n                the maximum number of characters to draw, in code points; negative
     *                         means no limit
     * @param colour           the colour to draw the string in
     * @param backgroundColour the colour to fill each character's cell with, behind it
     * @param string           the string to draw
     */
    @Override
    public void putStr(int x, int y, int n, ColourEnum colour, ColourEnum backgroundColour, String string) {
        // Counted in code points, as C counts wchar_ts. Both tests are needed: offsetByCodePoints
        // throws for a negative n, and for an n longer than the string
        if (n >= 0 && string.codePointCount(0, string.length()) > n)
            string = string.substring(0, string.offsetByCodePoints(0, n));

        screen.root().put(y, x, string, colour, backgroundColour);
    }

    /**
     * Blank {@code n} columns of a row, starting at column {@code col}, by writing white spaces.
     *
     * <p>{@link uk.co.jackoftradesltd.frontend.screen.Term#termErase} is the caller, and this
     * stands in for the loop in C's {@code Term_erase} ({@code [C] src/ui-term.c}). Moving the
     * cursor and refusing a position off the screen are {@code termErase}'s job, as they are
     * {@code Term_gotoxy}'s in C. A count that passes the right edge is cut there by
     * {@link GridRegion#erase}, where C cuts it with {@code if (x + n > w) n = w - x;}, so the
     * {@code 255} that {@link uk.co.jackoftradesltd.frontend.screen.Term#cPrt} and
     * {@link uk.co.jackoftradesltd.frontend.screen.Term#clearFrom} ask for blanks to the end of the
     * row. A zero or negative {@code n} blanks nothing.
     *
     * <p>This method covers more than C's {@code wipe_hook} does: the white spaces
     * {@code Term_erase} queues reach the display in C through {@code text_hook}.
     *
     * <p>The parameters are {@code (col, row, n)}, as in {@link TermTextHook}, but
     * {@link GridRegion#erase} takes {@code (row, col, n)}, so the call below swaps the first two.
     *
     * <p>Function erase coded on 260910, commented in full on 261231.
     *
     * @param col the column the blanked run starts at
     * @param row the row to blank
     * @param n   how many columns to blank
     */
    @Override
    public void erase(int col, int row, int n) {
        screen.root().erase(row, col, n);
    }
}
