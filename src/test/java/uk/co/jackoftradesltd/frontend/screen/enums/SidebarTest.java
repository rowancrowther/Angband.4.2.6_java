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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link Sidebar}, checked against the {@code SIDEBAR_*} defines in {@code [C] src/ui-term.h}. C
 * saves the mode as a number and indexes its map tables with it, so the order is part of the port.
 *
 * <p>Class SidebarTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class SidebarTest {

    /**
     * Each mode's ordinal is the number C defines for it.
     *
     * <p>Function theModesKeepCsNumbers coded on 261231, commented in full on 261231.
     */
    @Test
    void theModesKeepCsNumbers() {
        assertEquals(0, Sidebar.SIDEBAR_LEFT.ordinal());
        assertEquals(1, Sidebar.SIDEBAR_TOP.ordinal());
        assertEquals(2, Sidebar.SIDEBAR_NONE.ordinal());
    }

    /**
     * C defines {@code SIDEBAR_MAX} as {@code SIDEBAR_NONE + 1}, the number of modes.
     *
     * <p>Function sidebarMaxIsTheNumberOfModes coded on 261231, commented in full on 261231.
     */
    @Test
    void sidebarMaxIsTheNumberOfModes() {
        assertEquals(3, Sidebar.SIDEBAR_MAX.ordinal());
    }

    /**
     * The numbers below {@code SIDEBAR_MAX}, which C's {@code do_cmd_sidebar_mode} cycles through,
     * are exactly the three modes, and the count sentinel is the last constant.
     *
     * <p>Function onlyTheThreeModesComeBeforeSidebarMax coded on 261231, commented in full on 261231.
     */
    @Test
    void onlyTheThreeModesComeBeforeSidebarMax() {
        assertArrayEquals(
                new Sidebar[]{Sidebar.SIDEBAR_LEFT, Sidebar.SIDEBAR_TOP, Sidebar.SIDEBAR_NONE, Sidebar.SIDEBAR_MAX},
                Sidebar.values());
    }
}
