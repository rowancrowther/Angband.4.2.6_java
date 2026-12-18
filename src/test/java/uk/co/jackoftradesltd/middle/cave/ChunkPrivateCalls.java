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

package uk.co.jackoftradesltd.middle.cave;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Calls the {@code private} grid predicates on {@link Chunk}, which a test cannot name.
 *
 * <p>The predicates tables in {@code ChunkTrapPredicatesTest} and its siblings take the method's
 * name as a string and come here, so the production methods stay {@code private} and no
 * {@code src/main} change is needed. A name that does not exist, or a call that throws, fails the
 * test with an {@link AssertionError} that carries the real cause, so a rename in {@code Chunk}
 * shows as a red test naming the old method rather than an obscure reflection error.
 *
 * <p>Test support ChunkPrivateCalls coded on 261126.
 *
 * @author Rowan Crowther
 */
final class ChunkPrivateCalls {

    /**
     * Not instantiated.
     */
    private ChunkPrivateCalls() {
    }

    /**
     * Calls a {@code private boolean method(Loc)} on a chunk.
     *
     * @param chunk  the chunk to call it on
     * @param method the method's name, for example {@code "squareIsSecretTrap"}
     * @param grid   the grid to ask about
     * @return what the predicate answered
     */
    static boolean predicate(Chunk chunk, String method, Loc grid) {
        try {
            Method m = Chunk.class.getDeclaredMethod(method, Loc.class);
            m.setAccessible(true);
            return (boolean) m.invoke(chunk, grid);
        } catch (InvocationTargetException e) {
            throw new AssertionError(method + " threw", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("no private boolean " + method + "(Loc) on Chunk", e);
        }
    }

    /**
     * Calls a {@code private boolean method(Loc, TrapEnum)} on a chunk, which is the shapes of
     * {@code squareTrapFlag}.
     *
     * @param chunk  the chunk to call it on
     * @param method the method's name
     * @param grid   the grid to ask about
     * @param flag   the trap flag to ask for
     * @return what the predicate answered
     */
    static boolean predicate(Chunk chunk, String method, Loc grid,
                             uk.co.jackoftradesltd.middle.enums.TrapEnum flag) {
        try {
            Method m = Chunk.class.getDeclaredMethod(method, Loc.class,
                    uk.co.jackoftradesltd.middle.enums.TrapEnum.class);
            m.setAccessible(true);
            return (boolean) m.invoke(chunk, grid, flag);
        } catch (InvocationTargetException e) {
            throw new AssertionError(method + " threw", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("no private boolean " + method + "(Loc, TrapEnum) on Chunk", e);
        }
    }
}
