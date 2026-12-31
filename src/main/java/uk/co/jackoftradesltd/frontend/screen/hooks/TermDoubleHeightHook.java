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
 * Tests whether an attribute and character pair is a double-height tile, one whose picture also
 * covers the row of tiles above it. This is the port of the {@code dblh_hook} function pointer in C's
 * {@code struct term} ({@code [C] src/ui-term.h}). It draws nothing itself: C uses the answer to work
 * out which neighbouring rows must be redrawn when a grid changes.
 *
 * <p>The hook is optional. {@code null} in {@link uk.co.jackoftradesltd.frontend.screen.Term} means
 * that no pair is double-height. The C front ends that support these tiles install
 * {@code is_dh_tile} ({@code [C] src/grafmode.c}) when the tile set has them, and {@code NULL} when it
 * does not. {@code is_dh_tile} ignores the character: it answers yes only if the attribute has its
 * high bit set, the graphics mode in use has double-height rows, and the tile's row (the rest of the
 * attribute) lies between the first and last of them, both included.
 *
 * <p>Interface TermDoubleHeightHook coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public interface TermDoubleHeightHook {
    /**
     * Whether this pair is a double-height tile. C asks about the main pair and the terrain pair of a
     * grid separately, and one yes is enough.
     *
     * <p>In {@code [C] src/ui-term.c}, {@code Term_queue_char} asks whenever the hook is set, while
     * {@code Term_fresh} uses it only if the terminal's {@code always_pict} or {@code higher_pict}
     * flag is on. The pair can therefore be ordinary text, or an empty cell, as well as a tile.
     *
     * <p>C's hook returns an {@code int}, which its callers test only for being non-zero.
     *
     * <p>Function isDoubleHeight coded before 261231, commented in full on 261231, updated on 261231
     * when {@code character} became an {@code int}.
     *
     * @param attr      the attribute: a colour for text, or for a tile a number with the high bit
     *                  ({@code 0x80}) set and the tile's row in the tile set below it
     * @param character the character, as a code point for text; C's {@code wchar_t}
     * @return {@code true} if the pair is a double-height tile
     */
    boolean isDoubleHeight(int attr, int character);
}
