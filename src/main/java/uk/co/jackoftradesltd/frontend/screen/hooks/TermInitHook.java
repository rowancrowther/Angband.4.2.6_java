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

import uk.co.jackoftradesltd.frontend.screen.Term;

/**
 * Does whatever a front end needs done when a terminal is first activated, such as preparing the
 * display or the keyboard. This is the port of the {@code init_hook} function pointer in C's
 * {@code struct term} ({@code [C] src/ui-term.h}).
 *
 * <p>The hook is optional, and {@code null} in {@link Term} means that there is nothing to do. C's
 * curses front end installs one, {@code Term_init_gcu} ({@code [C] src/main-gcu.c}), and so do the
 * front ends in {@code main-ibm.c}, {@code main-nds.c}, {@code main-stats.c}, {@code main-test.c}
 * and the template {@code main-xxx.c}. The Windows front end does not: {@code term_data_link}
 * ({@code [C] src/main-win.c}) has the assignment, but it is compiled out, and the
 * {@code Term_init_win} it names is empty.
 *
 * <p>Interface TermInitHook coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public interface TermInitHook {
    /**
     * Prepare the front end for the given terminal. This is not {@link Term#termInit}, the port of C's
     * {@code term_init}, which resets the terminal's own fields and clears this hook along with the
     * others.
     *
     * <p>In C, {@code Term_activate} ({@code [C] src/ui-term.c}) calls the hook when it switches to a
     * terminal whose {@code active_flag} is off, before it makes that terminal the current one. It then
     * turns the flag on, so switching back to the same terminal later does not call the hook again.
     * Only {@code term_nuke} turns the flag off again, or {@code term_init}, which wipes the whole
     * structure.
     *
     * <p>Function termInit coded before 261231, commented in full on 261231.
     *
     * @param term the terminal being activated, which is not yet the current one
     */
    void termInit(Term term);
}
