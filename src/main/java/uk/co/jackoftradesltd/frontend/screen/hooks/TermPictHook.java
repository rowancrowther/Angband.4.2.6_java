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
 * Draws a run of grids from attribute and character pairs, chiefly the tiles of a graphical tile set.
 * This is the port of the {@code pict_hook} function pointer in C's {@code struct term}
 * ({@code [C] src/ui-term.h}).
 *
 * <p>C needs the hook only when the terminal's {@code always_pict} or {@code higher_pict} flag is on.
 * With {@code always_pict}, everything on the terminal is drawn through it, ordinary text included.
 * With {@code higher_pict}, only the grids whose attribute has its high bit ({@code 0x80}) set are,
 * and the rest go to the text and wipe hooks. The one exception is attribute 255, which marks the
 * padding of a big tile: its high bit is set, but it is never sent. If the hook is unset,
 * {@code Term_fresh} ({@code [C] src/ui-term.c}) puts in a stand-in that draws nothing.
 *
 * <p>Outside {@code ui-term.c}, the Windows front end also calls its own hook directly, one tile at a
 * time, to draw the whole-map view ({@code windows_map_aux}, {@code [C] src/main-win.c}).
 *
 * <p>Interface TermPictHook coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public interface TermPictHook {
    /**
     * Draw {@code n} grids of row {@code y}, starting at column {@code x} and going right. Each grid has
     * a main pair, and a terrain pair for what lies beneath it, which a front end can draw first as a
     * background.
     *
     * <p>Index 0 of every array is the grid at column {@code x}, not column 0. C passes pointers into
     * the middle of a row, so a caller here has to copy out the part of the row it wants drawn.
     *
     * <p>In {@code [C] src/ui-term.c}, {@code n} can be more than 1 only when {@code always_pict} is on.
     * With {@code higher_pict}, tiles are sent one at a time. Only the main attribute is tested for the
     * high bit, so the terrain pair of a tile can be ordinary text.
     *
     * <p>C's hooks return an error code, which every caller ignores, so this returns nothing. Nothing in
     * Java calls this yet.
     *
     * <p>Function drawTiles coded before 261231, commented in full on 261231, updated on 261231 when the
     * characters became {@code int}s.
     *
     * @param x            the column of the first grid
     * @param y            the row of the grids
     * @param n            how many grids to draw, at least 1
     * @param attrs        the main attributes: a colour for text, or for a tile a number with the high
     *                     bit set and the tile's row in the tile set below it
     * @param chars        the main characters: a code point for text, or for a tile its column in the
     *                     tile set, with the high bit ({@code 0x80}) set; C's {@code wchar_t}
     * @param terrainAttrs the terrain attributes, in the same form as {@code attrs}
     * @param terrainChars the terrain characters, in the same form as {@code chars}
     */
    void drawTiles(int x, int y, int n,
                   int[] attrs, int[] chars,
                   int[] terrainAttrs, int[] terrainChars);
}
