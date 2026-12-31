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
 * The main front end's cursor hook, for C's {@code Term_curs_win} ({@code [C] src/main-win.c}),
 * which draws the cursor as a yellow box around one grid. It is a stub: {@link #drawCursor} draws
 * nothing yet.
 *
 * <p>{@link uk.co.jackoftradesltd.frontend.screen.TermData#termDataLink} installs one of these as the
 * cursor hook and another as the big-cursor hook. C uses a second function for the big cursor,
 * {@code Term_bigcurs_win}, whose box covers {@code tile_width} by {@code tile_height} grids, or one
 * grid while the window is showing the map. Nothing here tells the two apart yet.
 *
 * <p>Class TermCursorWin coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class TermCursorWin implements TermCursorHook {
    /**
     * Draw the cursor at ({@code x}, {@code y}). This is a stub and draws nothing.
     *
     * <p>C's {@code Term_curs_win} ({@code [C] src/main-win.c}) finds the grid's place in the window
     * by multiplying the column and row by the size of a grid in pixels and adding the window's left
     * and top borders. It then draws a yellow outline just inside the grid's edges. The size is
     * {@code map_tile_wid} by {@code map_tile_hgt} while the window is showing the map, and
     * {@code tile_wid} by {@code tile_hgt} otherwise.
     *
     * <p>Function drawCursor coded before 261231, commented in full on 261231.
     *
     * @param x the column of the cursor
     * @param y the row of the cursor
     */
    @Override
    public void drawCursor(int x, int y) {
        // Stub class
        // TODO: Write this as part of Chapter 4/5
    }
}
