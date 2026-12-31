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
import uk.co.jackoftradesltd.channel.colour.ColourEnum;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests {@link TextOutHook} against C's {@code text_out_hook} ({@code [C] src/z-textblock.c}),
 * {@code void (*text_out_hook)(uint8_t a, const char *str)}: it takes a colour and a finished string,
 * and returns nothing.
 *
 * <p>{@code TextOutTest} and {@code TextOutETest} cover what is sent to the hook.
 *
 * <p>Class TextOutHookTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class TextOutHookTest {

    /**
     * One operation, which takes a colour and then a string. C formats the text before it calls the
     * hook, so there is no operation that takes a format string and its arguments.
     *
     * <p>Function theHookHasCsOneOperationWithAColourAndAString coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void theHookHasCsOneOperationWithAColourAndAString() {
        List<Method> operations = Arrays.stream(TextOutHook.class.getDeclaredMethods())
                .filter(method -> Modifier.isAbstract(method.getModifiers()))
                .toList();

        assertEquals(1, operations.size(), "one hook, one operation");
        assertArrayEquals(new Class<?>[]{ColourEnum.class, String.class},
                operations.getFirst().getParameterTypes());
        assertEquals(void.class, operations.getFirst().getReturnType(), "C's text_out_hook is void");
    }
}
