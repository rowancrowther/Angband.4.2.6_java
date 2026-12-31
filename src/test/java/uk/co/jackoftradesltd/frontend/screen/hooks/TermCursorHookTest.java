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
 * Tests {@link TermCursorHook} against the {@code curs_hook} and {@code bigcurs_hook} members of C's
 * {@code struct term} ({@code [C] src/ui-term.h}): both take a column and then a row, and
 * {@code Term_fresh} ignores what they return.
 */
class TermCursorHookTest {

    @Test
    void theHookHasCsOneOperationWithColumnThenRowAndNoResult() {
        List<Method> operations = Arrays.stream(TermCursorHook.class.getDeclaredMethods())
                .filter(method -> Modifier.isAbstract(method.getModifiers()))
                .toList();

        assertEquals(1, operations.size(), "one hook, one operation");
        assertArrayEquals(new Class<?>[]{int.class, int.class}, operations.getFirst().getParameterTypes());
        assertEquals(void.class, operations.getFirst().getReturnType(), "Term_fresh ignores C's errr");
    }

    @Test
    void theCoordinatesArriveAsGivenIncludingTheTopLeftGrid() {
        List<String> drawn = new ArrayList<>();
        TermCursorHook hook = (x, y) -> drawn.add(x + "," + y);

        hook.drawCursor(0, 0);
        hook.drawCursor(79, 23); // the last grid of an 80 by 24 terminal, column first
        hook.drawCursor(79, 23); // C may ask for the same grid again

        assertEquals(List.of("0,0", "79,23", "79,23"), drawn);
    }
}
