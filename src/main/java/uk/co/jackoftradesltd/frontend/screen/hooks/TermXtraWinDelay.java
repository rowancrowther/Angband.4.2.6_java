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

import uk.co.jackoftradesltd.frontend.screen.enums.TermXtraEventEnum;

/**
 * A {@link TermEventHook} implementation dedicated to delay handling only, the Java
 * counterpart to C's {@code Term_xtra_win_delay(int v)} ({@code [C] src/main-win.c}),
 * the handler {@code Term_xtra_win} dispatches to for {@code TERM_XTRA_DELAY}. The
 * {@link TermXtraEventEnum} passed to {@link #termXtra} is never looked at: this hook
 * delays whichever action it is given, so {@code TERM_XTRA_NOISE} with a value of 100 also
 * sleeps for 100 milliseconds. In C the choice of action is made before the handler is reached,
 * which is why the handler is given only the value; here {@link TermXtraWin} makes that choice and
 * hands the action on with it. The hook holds no state.
 *
 * <p>Class TermXtraWinDelay coded on 260916, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class TermXtraWinDelay implements TermEventHook {

    /**
     * Pause the calling thread for {@code value} milliseconds, as C's
     * {@code Term_xtra_win_delay} ({@code [C] src/main-win.c}) does with
     * {@code if (v > 0) Sleep(v)}. A negative {@code value} returns at once. A {@code value} of
     * zero, which C's guard also excludes, reaches {@link Thread#sleep(long)} and returns without
     * any meaningful pause. C's handler returns 0 for success; this returns nothing (see
     * {@link TermEventHook#termXtra}).
     *
     * <p>Unlike {@code Sleep()}, {@link Thread#sleep(long)} can be interrupted. An interrupt during
     * the pause ends it early, and one already pending when the method is called skips the pause
     * altogether. Either way the {@link InterruptedException} is caught and the thread's interrupt
     * status is set again with {@link Thread#interrupt()}, so the caller can still see it.
     *
     * <p>Function termXtra coded on 260916, commented in full on 261231.
     *
     * @param event the requested action (ignored; this hook always delays)
     * @param value the delay in milliseconds; zero or less gives no pause
     */
    @Override
    public void termXtra(TermXtraEventEnum event, int value) {
        if (value < 0) return;

        try {
            Thread.sleep((long) value);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
