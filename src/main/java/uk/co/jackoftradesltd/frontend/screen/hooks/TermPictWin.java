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
 * The main front end's tile-drawing hook, for C's {@code Term_pict_win} ({@code [C] src/main-win.c}),
 * which copies tiles from the tile set's bitmap to the window. It is a stub: {@link #drawTiles} draws
 * nothing yet.
 *
 * <p>{@link uk.co.jackoftradesltd.frontend.screen.TermData#termDataLink} installs one of these as the
 * picture hook, as C's {@code term_data_link} ({@code [C] src/main-win.c}) does. When C changes
 * graphics mode it chooses again: a tile set that uses alpha blending or overdraw gets
 * {@code Term_pict_win_alpha}, and any other gets {@code Term_pict_win}. The alpha version has no class
 * here.
 *
 * <p>Class TermPictWin coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class TermPictWin implements TermPictHook {
    /**
     * Draw {@code n} grids of row {@code y}, starting at column {@code x}. This is a stub and draws
     * nothing.
     *
     * <p>C's {@code Term_pict_win} ({@code [C] src/main-win.c}) first blanks the grids to black. The low
     * seven bits of an attribute give the tile's row in the bitmap, and those of a character its column.
     * If the tile set has a mask, C draws the terrain tile and then the main tile over it, unless the
     * two are the same. Without a mask it draws only the main tile. A tile is stretched if its size in
     * the bitmap is not its size in the window.
     *
     * <p>C's loop is wrong for a run of more than one grid. It draws the last grid of the run at column
     * {@code x} and works left from there, although the run starts at {@code x} and goes right. This
     * never shows, because the Windows front end turns on {@code higher_pict} and not
     * {@code always_pict}, so its tiles are sent one at a time. A port should draw grid {@code i} of the
     * run to the right of {@code x}, not copy the loop.
     *
     * <p>Function drawTiles coded before 261231, commented in full on 261231.
     *
     * @param x            the column of the first grid
     * @param y            the row of the grids
     * @param n            how many grids to draw, at least 1
     * @param attrs        the main attributes, one for each grid
     * @param chars        the main characters, one for each grid
     * @param terrainAttrs the attributes of the terrain beneath, one for each grid
     * @param terrainChars the characters of the terrain beneath, one for each grid
     */
    @Override
    public void drawTiles(int x, int y, int n, int[] attrs, int[] chars, int[] terrainAttrs, int[] terrainChars) {
        // TODO: port Term_pict_win (main-win.c) with the tiles, in the addendum at the end of docs/ROADMAP.md
    }
}
