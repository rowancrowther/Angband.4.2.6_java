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
import uk.co.jackoftradesltd.frontend.screen.Term;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link TermNukeHook} against the {@code nuke_hook} member of C's {@code struct term}
 * ({@code [C] src/ui-term.h}), {@code void (*nuke_hook)(term *t)}: it takes the terminal being shut
 * down and returns nothing.
 *
 * <p>Class TermNukeHookTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class TermNukeHookTest {

    /**
     * One operation, which takes a {@link Term} and returns nothing.
     *
     * <p>Function theHookHasCsOneOperationWithATermAndNoResult coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void theHookHasCsOneOperationWithATermAndNoResult() {
        List<Method> operations = Arrays.stream(TermNukeHook.class.getDeclaredMethods())
                .filter(method -> Modifier.isAbstract(method.getModifiers()))
                .toList();

        assertEquals(1, operations.size(), "one hook, one operation");
        assertArrayEquals(new Class<?>[]{Term.class}, operations.getFirst().getParameterTypes());
        assertEquals(void.class, operations.getFirst().getReturnType(), "C's nuke_hook is void");
    }

    /**
     * One hook can serve several terminals, as C's {@code Term_nuke_gcu} ({@code [C] src/main-gcu.c})
     * does, and is told which one is being shut down each time.
     *
     * <p>Function theTerminalArrivesAsGiven coded on 261231, commented in full on 261231.
     */
    @Test
    void theTerminalArrivesAsGiven() {
        List<Term> nuked = new ArrayList<>();
        TermNukeHook hook = nuked::add;
        Term first = new Term();
        Term second = new Term();

        hook.termNuke(first);
        hook.termNuke(second);

        assertEquals(2, nuked.size());
        assertSame(first, nuked.get(0));
        assertSame(second, nuked.get(1));
    }
}
