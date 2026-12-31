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

/**
 * Shows the cursor in a terminal window. This is the port of two function pointers in C's
 * {@code struct term} ({@code [C] src/ui-term.h}): {@code curs_hook}, for a cursor one grid in size,
 * and {@code bigcurs_hook}, for a cursor as large as a big tile. C gives both the same parameters, so
 * one interface serves for both, and {@link uk.co.jackoftradesltd.frontend.screen.Term} holds one
 * object for each.
 *
 * <p>The two differ only in what they draw. In {@code [C] src/main-win.c} {@code Term_curs_win}
 * frames one grid, while {@code Term_bigcurs_win} frames a block of {@code tile_width} by
 * {@code tile_height} grids, or a single grid in a window that is showing the map. A front end need
 * not supply both: before using them, {@code Term_fresh} ({@code [C] src/ui-term.c}) gives an unset
 * {@code curs_hook} a stand-in that draws nothing, and an unset {@code bigcurs_hook} whatever
 * {@code curs_hook} then holds.
 *
 * <p>Interface TermCursorHook coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public interface TermCursorHook {
    /**
     * Draw the cursor at ({@code x}, {@code y}), or move it there. In C, {@code Term_fresh}
     * ({@code [C] src/ui-term.c}) calls {@code curs_hook} to draw the cursor when the terminal's
     * {@code soft_cursor} flag is on, and to move it when the flag is off. It calls
     * {@code bigcurs_hook} only when the flag is on.
     *
     * <p>C's hooks return an error code, which {@code Term_fresh} ignores, so this returns nothing.
     *
     * <p>Function drawCursor coded before 261231, commented in full on 261231.
     *
     * @param x the column of the cursor
     * @param y the row of the cursor
     */
    void drawCursor(int x, int y);
}
