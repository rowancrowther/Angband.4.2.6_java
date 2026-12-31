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
 * The main front end's map view, for C's {@code term_view_map_hook} ({@code [C] src/main-win.c}),
 * which shows the whole level in tiles shrunk to fit the main window. It is a stub: {@link #viewMap}
 * does nothing yet.
 *
 * <p>C's {@code term_data_link} ({@code [C] src/main-win.c}) installs the hook on every terminal. The
 * matching line in {@link uk.co.jackoftradesltd.frontend.screen.TermData#termDataLink} is commented
 * out while this is a stub, because an installed hook replaces the ordinary map and the player would
 * see nothing.
 *
 * <p>Class TermViewMapWin coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class TermViewMapWin implements TermViewMapHook {
    /**
     * Show the map, wait for a key or a mouse click and put the screen back. This is a stub and does
     * nothing.
     *
     * <p>With graphics off, C's {@code term_view_map_hook} ({@code [C] src/main-win.c}) shows the
     * ordinary map instead, since its fonts cannot be scaled. It sets the current terminal's hook to
     * {@code NULL}, calls {@code do_cmd_view_map} ({@code [C] src/ui-map.c}) and then puts the hook
     * back.
     *
     * <p>With graphics on, it calls {@code windows_map}, which clears the window and has
     * {@code windows_map_aux} size the tiles so that the level fits and draw each grid through the
     * terminal's {@code pict_hook}. Grids whose attribute lacks the high bit are not tiles and are
     * skipped. The cursor is drawn on the player's grid. C then waits with {@code Term_inkey}
     * ({@code [C] src/ui-term.c}), which returns on a mouse click as well as a key press. After that it
     * throws away any input still waiting and redraws the screen.
     *
     * <p>While the map is up C refuses the menu items that start or open a game, save, exit, reset the
     * windows, or change the graphics or the tile set's size. The items that show or hide a sub-window,
     * or change a window's tile width or height, still work.
     *
     * <p>C ignores the terminal it is given, and both maps are drawn on the current one. The tile map
     * takes its tile sizes, its {@code map_active} flag and its {@code pict_hook} from the main window,
     * {@code data[0]}, so it only comes out right while the main terminal is the current one.
     *
     * <p>Function viewMap coded before 261231, commented in full on 261231.
     *
     * @param term the terminal to show the map on; C's version does not use it
     */
    @Override
    public void viewMap(Term term) {
        // Stub function
        // TODO: Implement as part of Chapter 4/5
    }
}
