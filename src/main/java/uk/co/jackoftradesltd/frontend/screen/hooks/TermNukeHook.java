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
 * Does whatever a front end needs done when a terminal is shut down, such as removing its window or
 * restoring the display. This is the port of the {@code nuke_hook} function pointer in C's
 * {@code struct term} ({@code [C] src/ui-term.h}).
 *
 * <p>The hook is optional, and {@code null} in {@link Term} means that there is nothing to do. C's
 * curses front end installs one, {@code Term_nuke_gcu} ({@code [C] src/main-gcu.c}), and so do the
 * front ends in {@code main-cocoa.m}, {@code main-ibm.c}, {@code main-nds.c}, {@code main-stats.c},
 * {@code main-test.c} and the template {@code main-xxx.c}. The Windows front end does not:
 * {@code term_data_link} ({@code [C] src/main-win.c}) has the assignment, but it is compiled out, and
 * the {@code Term_nuke_win} it names is empty.
 *
 * <p>Interface TermNukeHook coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public interface TermNukeHook {
    /**
     * Clean up the front end's side of the given terminal. This is not the counterpart of C's
     * {@code term_nuke}, despite the name: that function calls this hook, and then frees the
     * terminal's own buffers itself.
     *
     * <p>In C, {@code term_nuke} ({@code [C] src/ui-term.c}) calls the hook only for a terminal whose
     * {@code active_flag} is on, so one that was never activated is not passed to it. It then turns
     * off {@code active_flag} and {@code mapped_flag}. The buffers are freed after that, so the
     * terminal is still whole when the hook sees it.
     *
     * <p>Nothing in Java calls this yet, as {@code term_nuke} is not ported. The port of that function
     * has both to check that a hook is set and that the terminal is active before calling it.
     *
     * <p>Function termNuke coded before 261231, commented in full on 261231.
     *
     * @param term the terminal being shut down
     */
    void termNuke(Term term);
}
