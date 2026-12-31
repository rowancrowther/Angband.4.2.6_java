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

package uk.co.jackoftradesltd.frontend.screen.handlers;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.GameEventType;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SideHandler} holding exactly what its constructor was given and invoking its hook - the
 * Java stand-in for C's {@code side_handler_t} struct ({@code [C]
 * ui-display.c}), which has no behaviour of its own beyond storing the three values a
 * {@code side_handlers[]} row is initialized with and calling through the function pointer.
 *
 * <p>Class SideHandlerTest coded on 260927, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class SideHandlerTest {

    /**
     * The priority and type given to the constructor are read back unchanged.
     *
     * <p>Function priorityAndTypeRoundTrip coded before 261231.
     */
    @Test
    void priorityAndTypeRoundTrip() {
        SideHandler handler = new SideHandler((x, y) -> {
        }, 19, GameEventType.EVENT_RACE_CLASS);

        assertEquals(19, handler.getPriority());
        assertEquals(GameEventType.EVENT_RACE_CLASS, handler.getType());
    }

    /**
     * {@code draw} passes its row and column to the hook in that order, as C's
     * {@code update_sidebar} ({@code [C] ui-display.c}) does with {@code hnd->hook(row, 0)}.
     *
     * <p>Function drawInvokesTheHookWithTheGivenCoordinates coded before 261231, commented in full on
     * 261231, renamed on 261231 to follow {@code draw}.
     */
    @Test
    void drawInvokesTheHookWithTheGivenCoordinates() {
        int[] seenRow = new int[1];
        int[] seenCol = new int[1];
        SideHandler handler = new SideHandler((row, col) -> {
            seenRow[0] = row;
            seenCol[0] = col;
        }, 1, GameEventType.EVENT_RACE_CLASS);

        handler.draw(7, 3);

        assertEquals(7, seenRow[0]);
        assertEquals(3, seenCol[0]);
    }

    /**
     * A blank row keeps its priority and has no type, as C's {@code { NULL, 15, 0 }} does
     * ({@code side_handlers[]}, {@code [C] ui-display.c}).
     *
     * <p>Function blankRowKeepsItsPriorityAndHasNoType coded on 261231, commented in full on 261231.
     */
    @Test
    void blankRowKeepsItsPriorityAndHasNoType() {
        SideHandler handler = new SideHandler(null, 15, null);

        assertEquals(15, handler.getPriority());
        assertNull(handler.getType());
    }

    /**
     * Drawing a blank row throws. C never makes the call, because {@code update_sidebar}
     * ({@code [C] ui-display.c}) tests the hook first, so this pins that the test is the caller's.
     *
     * <p>Function drawOnABlankRowThrows coded on 261231, commented in full on 261231.
     */
    @Test
    void drawOnABlankRowThrows() {
        SideHandler handler = new SideHandler(null, 21, null);

        assertThrows(NullPointerException.class, () -> handler.draw(1, 0));
    }

    /**
     * A negative priority is stored with its sign, as C's {@code int priority} is;
     * {@code update_sidebar} ({@code [C] ui-display.c}) needs the sign to draw from the bottom.
     *
     * <p>Function negativePriorityKeepsItsSign coded on 261231, commented in full on 261231.
     */
    @Test
    void negativePriorityKeepsItsSign() {
        SideHandler handler = new SideHandler((row, col) -> {
        }, -3, GameEventType.EVENT_HP);

        assertEquals(-3, handler.getPriority());
    }

    /**
     * The hook runs once for each {@code draw} and never before the first, as a C function pointer
     * stored in {@code side_handlers[]} ({@code [C] ui-display.c}) does. Column {@code 0} is the one
     * {@code update_sidebar} passes.
     *
     * <p>Function hookRunsOncePerDrawAndNotOnConstruction coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void hookRunsOncePerDrawAndNotOnConstruction() {
        List<String> calls = new ArrayList<>();
        SideHandler handler = new SideHandler((row, col) -> calls.add(row + "," + col),
                12, GameEventType.EVENT_MONSTERHEALTH);
        handler.getPriority();
        handler.getType();

        assertEquals(List.of(), calls);

        handler.draw(1, 0);
        handler.draw(18, 0);

        assertEquals(List.of("1,0", "18,0"), calls);
    }
}
