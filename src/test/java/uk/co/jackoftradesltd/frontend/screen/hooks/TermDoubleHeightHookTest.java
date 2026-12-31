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
 * Tests {@link TermDoubleHeightHook} against the {@code dblh_hook} member of C's {@code struct term}
 * ({@code [C] src/ui-term.h}), {@code int (*dblh_hook)(int a, wchar_t c)}: the attribute comes first
 * and the character second, and every caller in {@code [C] src/ui-term.c} reads the answer as true or
 * false.
 *
 * <p>Class TermDoubleHeightHookTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class TermDoubleHeightHookTest {

    /**
     * One operation, which takes two {@code int}s and answers a {@code boolean}. The character is an
     * {@code int} because a {@code char} cannot hold every {@code wchar_t}.
     *
     * <p>Function theHookHasCsOneOperationWithTwoIntsAndAYesOrNoAnswer coded on 261231, commented in
     * full on 261231.
     */
    @Test
    void theHookHasCsOneOperationWithTwoIntsAndAYesOrNoAnswer() {
        List<Method> operations = Arrays.stream(TermDoubleHeightHook.class.getDeclaredMethods())
                .filter(method -> Modifier.isAbstract(method.getModifiers()))
                .toList();

        assertEquals(1, operations.size(), "one hook, one operation");
        assertArrayEquals(new Class<?>[]{int.class, int.class}, operations.getFirst().getParameterTypes());
        assertEquals(boolean.class, operations.getFirst().getReturnType(), "C's callers only test for non-zero");
    }

    /**
     * Both numbers reach the hook whole: an attribute with the high bit that marks a tile in C's
     * {@code is_dh_tile} ({@code [C] src/grafmode.c}), and a character above {@code 0xFFFF}.
     *
     * <p>Function theAttributeAndCharacterArriveAsGiven coded on 261231, commented in full on 261231.
     */
    @Test
    void theAttributeAndCharacterArriveAsGiven() {
        List<List<Integer>> asked = new ArrayList<>();
        TermDoubleHeightHook hook = (attr, character) -> asked.add(List.of(attr, character));

        hook.isDoubleHeight(0, 0); // an empty cell
        hook.isDoubleHeight(0x9F, 0x83); // a tile
        hook.isDoubleHeight(1, 0x1F409); // text, with a glyph that needs two chars

        assertEquals(List.of(List.of(0, 0), List.of(0x9F, 0x83), List.of(1, 0x1F409)), asked);
    }
}
