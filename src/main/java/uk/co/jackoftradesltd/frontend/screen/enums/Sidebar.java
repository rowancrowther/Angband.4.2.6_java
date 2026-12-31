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

package uk.co.jackoftradesltd.frontend.screen.enums;

/**
 * The placement options for the player status sidebar, mirroring the
 * {@code SIDEBAR_*} layout modes of the C original.
 *
 * <p>The order is C's numbering ({@code ui-term.h}): left is 0, top is 1 and none is 2. C uses the
 * number itself: {@code save.c} writes it to the savefile as a byte, and the {@code ROW_MAP},
 * {@code ROW_BOTTOM_MAP} and {@code COL_MAP} macros ({@code ui-term.h}) index the tables that place
 * the map with it. Reordering the constants would change what a mode number means.
 *
 * <p>A new term starts in left mode ({@code term_init}, {@code ui-term.c}). On loading a savefile,
 * {@code load.c} replaces a stored number of {@code SIDEBAR_MAX} or more with left mode.
 *
 * <p>Enum Sidebar coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public enum Sidebar {
    /**
     * Sidebar down the left edge of the screen; C's {@code SIDEBAR_LEFT}, 0, and the mode a new term
     * starts in. C's map starts at row 1, column 13, leaving the sidebar the columns to its left, and
     * one row is kept below it. {@code update_sidebar} ({@code ui-display.c}) drops the least
     * important entries when the screen is too short for all of them.
     *
     * <p>Constant SIDEBAR_LEFT coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    SIDEBAR_LEFT,
    /**
     * Sidebar across the top of the screen; C's {@code SIDEBAR_TOP}, 1. C's map starts at row 4,
     * column 0, with no row kept below it. {@code update_sidebar} ({@code ui-display.c}) hands the
     * drawing to {@code update_topbar}, and the status line moves from the bottom row to row 3.
     *
     * <p>Constant SIDEBAR_TOP coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    SIDEBAR_TOP,
    /**
     * No sidebar shown; C's {@code SIDEBAR_NONE}, 2. C's {@code update_sidebar}
     * ({@code ui-display.c}) returns without drawing, and the map starts at row 1, column 0, with no
     * row kept below it. This is a real mode that the player can choose, not an unset value.
     *
     * <p>Constant SIDEBAR_NONE coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    SIDEBAR_NONE,
    /**
     * Count sentinel: its ordinal, 3, is the number of sidebar modes. It is not a mode itself, so
     * code that cycles through the modes, as C's {@code do_cmd_sidebar_mode} ({@code ui-options.c})
     * does, must wrap before reaching it; {@code values().length} is 4.
     *
     * <p>Constant SIDEBAR_MAX coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    SIDEBAR_MAX
}
