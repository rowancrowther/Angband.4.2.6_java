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
import uk.co.jackoftradesltd.frontend.screen.enums.TermXtraEventEnum;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests {@link TermEventHook} against the {@code xtra_hook} member of C's {@code struct term}
 * ({@code [C] src/ui-term.h}), {@code errr (*xtra_hook)(int n, int v)}: the action comes first and its
 * value second, and no caller of {@code Term_xtra} uses the error code.
 *
 * <p>Class TermEventHookTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class TermEventHookTest {

    /**
     * One operation, which takes the action and an {@code int} and returns nothing.
     *
     * <p>Function theHookHasCsOneOperationWithActionThenValueAndNoResult coded on 261231, commented in
     * full on 261231.
     */
    @Test
    void theHookHasCsOneOperationWithActionThenValueAndNoResult() {
        List<Method> operations = Arrays.stream(TermEventHook.class.getDeclaredMethods())
                .filter(method -> Modifier.isAbstract(method.getModifiers()))
                .toList();

        assertEquals(1, operations.size(), "one hook, one operation");
        assertArrayEquals(new Class<?>[]{TermXtraEventEnum.class, int.class},
                operations.getFirst().getParameterTypes());
        assertEquals(void.class, operations.getFirst().getReturnType(), "Term_xtra's callers ignore C's errr");
    }

    /**
     * The action and its value reach the hook unchanged, for calls that C makes.
     *
     * <p>Function theActionAndValueArriveAsGiven coded on 261231, commented in full on 261231.
     */
    @Test
    void theActionAndValueArriveAsGiven() {
        List<String> asked = new ArrayList<>();
        TermEventHook hook = (event, value) -> asked.add(event + " " + value);

        hook.termXtra(TermXtraEventEnum.TERM_XTRA_CLEAR, 0); // Term_fresh, on a total erase
        hook.termXtra(TermXtraEventEnum.TERM_XTRA_SHAPE, 1); // Term_fresh, showing the cursor
        hook.termXtra(TermXtraEventEnum.TERM_XTRA_DELAY, 150); // textui_target_closest, highlighting the target

        assertEquals(List.of("TERM_XTRA_CLEAR 0", "TERM_XTRA_SHAPE 1", "TERM_XTRA_DELAY 150"), asked);
    }
}
