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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Tests {@link TermDoubleHeightWin} against C's {@code is_dh_tile} ({@code [C] src/grafmode.c}), as far
 * as it can be tested before the tiles are ported. {@code is_dh_tile} answers 0 to every pair while
 * {@code current_graphics_mode} is {@code NULL}, and the port has no graphics mode yet.
 *
 * <p>Class TermDoubleHeightWinTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class TermDoubleHeightWinTest {

    /**
     * With no graphics mode nothing is double-height, not even an attribute with the high bit that
     * marks a tile. {@code 0x9B} and {@code 0x9F} are rows 27 and 31, the first and last double-height
     * rows of the tile sets in C's {@code lib/tiles/list.txt} that have them ({@code extra:1:27:31}).
     * Once a graphics mode can be set, those two need a test that answers yes.
     *
     * <p>Function nothingIsDoubleHeightWithoutAGraphicsMode coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void nothingIsDoubleHeightWithoutAGraphicsMode() {
        TermDoubleHeightHook hook = new TermDoubleHeightWin();

        assertFalse(hook.isDoubleHeight(0x9B, 0x83), "a tile in row 27");
        assertFalse(hook.isDoubleHeight(0x9F, 0x83), "a tile in row 31");
        assertFalse(hook.isDoubleHeight(1, '@'), "text");
        assertFalse(hook.isDoubleHeight(0, 0), "an empty cell");
    }
}
