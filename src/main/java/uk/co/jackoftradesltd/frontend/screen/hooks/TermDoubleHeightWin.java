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
 * The main front end's double-height hook, for C's {@code is_dh_tile} ({@code [C] src/grafmode.c}),
 * which tests whether an attribute and character pair is a tile that also covers the row above it.
 * It is a stub: {@link #isDoubleHeight} answers no to every pair.
 *
 * <p>{@link uk.co.jackoftradesltd.frontend.screen.TermData#termDataLink} leaves the double-height hook
 * {@code null}, as C's {@code term_data_link} ({@code [C] src/main-win.c}) does. C installs
 * {@code is_dh_tile} later, when it switches to a tile set that has double-height rows.
 *
 * <p>Class TermDoubleHeightWin coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class TermDoubleHeightWin implements TermDoubleHeightHook {
    /**
     * Whether this pair is a double-height tile. This is a stub and always answers no, which is also
     * C's answer to every pair while no graphics mode is in use.
     *
     * <p>C's {@code is_dh_tile} ({@code [C] src/grafmode.c}) answers yes only if the attribute has its
     * high bit ({@code 0x80}) set, the graphics mode in use has double-height rows, and the tile's row
     * (the rest of the attribute) lies between the first and last of them, both included. It ignores
     * the character.
     *
     * <p>Function isDoubleHeight coded before 261231, commented in full on 261231.
     *
     * @param attr      the attribute: a colour for text, or for a tile a number with the high bit set
     *                  and the tile's row in the tile set below it
     * @param character the character, which C does not look at
     * @return {@code false}, until the tiles are ported
     */
    @Override
    public boolean isDoubleHeight(int attr, int character) {
        // TODO: port is_dh_tile (grafmode.c) with the tiles, in the addendum at the end of docs/ROADMAP.md
        return false;
    }
}
