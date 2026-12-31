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
 * Shows the player a map of the whole level in the front end's own way, such as with tiles shrunk to
 * fit the window. This is the port of the {@code view_map_hook} function pointer in C's
 * {@code struct term} ({@code [C] src/ui-term.h}).
 *
 * <p>The hook is optional, and {@code null} in {@link Term} means that the front end has no map view
 * of its own. C's {@code do_cmd_view_map} ({@code [C] src/ui-map.c}) then draws the ordinary map
 * itself. Three of C's front ends install one: {@code main-win.c}, {@code main-sdl.c} and
 * {@code main-sdl2.c}.
 *
 * <p>Interface TermViewMapHook coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public interface TermViewMapHook {
    /**
     * Show the map on the given terminal, wait for the player to press a key, and leave the screen
     * ready for play to go on. All of that is the hook's job, because C's {@code do_cmd_view_map}
     * ({@code [C] src/ui-map.c}) returns straight after calling it.
     *
     * <p>A hook can ask for the ordinary map by calling {@code do_cmd_view_map} itself, but it has to
     * set the terminal's hook to {@code null} first and put it back afterwards. Otherwise the two
     * would call each other without end. C's {@code term_view_map_hook} ({@code [C] src/main-win.c})
     * does this when graphics are off, and {@code Term_view_map_sdl} ({@code [C] src/main-sdl.c})
     * does it every time, after swapping in small tiles if it has a set.
     *
     * <p>Nothing in Java calls this yet, as {@code do_cmd_view_map} is not ported. The port of that
     * function has to check that a hook is set before calling it.
     *
     * <p>Function viewMap coded before 261231, commented in full on 261231.
     *
     * @param term the terminal to show the map on; C always passes the current one
     */
    void viewMap(Term term);
}
