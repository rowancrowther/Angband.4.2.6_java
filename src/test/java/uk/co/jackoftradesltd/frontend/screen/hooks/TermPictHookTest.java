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

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests {@link TermPictHook} against the {@code pict_hook} member of C's {@code struct term}
 * ({@code [C] src/ui-term.h}): the column, the row and the number of grids, then the main attributes
 * and characters, then the terrain attributes and characters. Every caller in C ignores the result.
 *
 * <p>Class TermPictHookTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class TermPictHookTest {

    /**
     * One operation, which takes three {@code int}s and four {@code int} arrays and returns nothing.
     * The characters are {@code int}s because a {@code char} cannot hold every {@code wchar_t}.
     *
     * <p>Function theHookHasCsOneOperationWithFourIntArraysAndNoResult coded on 261231, commented in
     * full on 261231.
     */
    @Test
    void theHookHasCsOneOperationWithFourIntArraysAndNoResult() {
        List<Method> operations = Arrays.stream(TermPictHook.class.getDeclaredMethods())
                .filter(method -> Modifier.isAbstract(method.getModifiers()))
                .toList();

        assertEquals(1, operations.size(), "one hook, one operation");
        assertArrayEquals(new Class<?>[]{int.class, int.class, int.class,
                        int[].class, int[].class, int[].class, int[].class},
                operations.getFirst().getParameterTypes());
        assertEquals(void.class, operations.getFirst().getReturnType(), "C's callers ignore the errr");
    }

    /**
     * Every number reaches the hook whole and in C's order: a tile, whose attribute and character both
     * have the high bit set, over terrain drawn as text with a character above {@code 0xFFFF}. C's
     * {@code Term_fresh_row_both} ({@code [C] src/ui-term.c}) can send this, as it tests only the
     * tile's own attribute.
     *
     * <p>Function aTileOverTextTerrainArrivesAsGiven coded on 261231, commented in full on 261231.
     */
    @Test
    void aTileOverTextTerrainArrivesAsGiven() {
        List<List<Integer>> drawn = new ArrayList<>();
        TermPictHook hook = (x, y, n, attrs, chars, terrainAttrs, terrainChars) ->
                drawn.add(List.of(x, y, n, attrs[0], chars[0], terrainAttrs[0], terrainChars[0]));

        hook.drawTiles(79, 23, 1, new int[]{0x9F}, new int[]{0x83}, new int[]{1}, new int[]{0x1F409});

        assertEquals(List.of(List.of(79, 23, 1, 0x9F, 0x83, 1, 0x1F409)), drawn);
    }
}
