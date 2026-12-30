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

package uk.co.jackoftradesltd.frontend.globals;

import org.junit.jupiter.api.*;
import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.frontend.screen.TermData;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;

import java.awt.*;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Tests {@link UIGlobals}' {@code textOutIndent} holder against the C original's {@code int
 * text_out_indent = 0;} ({@code [C] src/z-textblock.c}), a plain, unbounded global that call
 * sites read and write directly with no validation, and its two terminal slots against C's
 * {@code Term} and {@code angband_term[0]} ({@code [C] src/ui-term.c}), which are separate globals.
 *
 * <p>Every test resets the indent back to {@code 0} afterwards, matching the C convention (seen
 * in {@code ui-birth.c}, {@code ui-store.c}, {@code ui-target.c}, and elsewhere) of always
 * restoring {@code text_out_indent} to {@code 0} once the indented block of output is done. The
 * terminal slots are put back to whatever they held before the test.
 *
 * <p>Class UIGlobalsTest coded before 261230, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
class UIGlobalsTest {

    /**
     * The indent as it stood before any test here ran, captured by {@link #captureInitialIndent()}.
     *
     * <p>Field initialIndent coded on 261230, commented in full on 261230.
     */
    private static int initialIndent;

    /**
     * The main terminal before the test, put back by {@link #restoreGlobals()}.
     *
     * <p>Field savedMain coded on 261230, commented in full on 261230.
     */
    private TermData savedMain;

    /**
     * The active terminal before the test, put back by {@link #restoreGlobals()}.
     *
     * <p>Field savedActive coded on 261230, commented in full on 261230.
     */
    private TermData savedActive;

    /**
     * Reads the indent before {@link #restoreGlobals()} first writes to it, so
     * {@link #defaultsToZero()} sees the class's own starting value whatever order the tests run in.
     *
     * <p>Function captureInitialIndent coded on 261230, commented in full on 261230.
     */
    @BeforeAll
    static void captureInitialIndent() {
        initialIndent = UIGlobals.getTextOutIndent();
    }

    /**
     * Builds a terminal with no window, enough to be told apart from another one.
     *
     * <p>Function terminal coded on 261230, commented in full on 261230.
     *
     * @return a new terminal
     */
    private static TermData terminal() {
        return new TermData(new Screen(new CellGrid(1, 1), new ArrayList<>()));
    }

    /**
     * Saves both terminal slots.
     *
     * <p>Function saveTerminals coded on 261230, commented in full on 261230.
     */
    @BeforeEach
    void saveTerminals() {
        savedMain = UIGlobals.getMainTermData();
        savedActive = UIGlobals.getActiveTermData();
    }

    /**
     * Puts the indent back to the C original's default of {@code 0} and both terminal slots back to
     * what they held, so a test running after this one sees what it expected.
     *
     * <p>Function restoreGlobals coded before 261230, commented in full on 261230.
     */
    @AfterEach
    void restoreGlobals() {
        UIGlobals.setTextOutIndent(0);
        UIGlobals.setMainTermData(savedMain);
        UIGlobals.setActiveTermData(savedActive);
    }

    /**
     * Before anything sets it, the holder reads {@code 0}, matching C's {@code int text_out_indent =
     * 0;} initialization.
     */
    @Test
    @DisplayName("defaults to 0, matching C's initialized global")
    void defaultsToZero() {
        assertEquals(0, initialIndent);
    }

    /**
     * The main and active slots are independent, as C's {@code angband_term[0]} and {@code Term}
     * are: each reads back its own terminal, and changing the active one leaves the main one alone.
     *
     * <p>Function terminalSlotsAreIndependent coded on 261230, commented in full on 261230.
     */
    @Test
    @DisplayName("the main and active terminals are held separately")
    void terminalSlotsAreIndependent() {
        TermData main = terminal();
        TermData subwindow = terminal();

        UIGlobals.setMainTermData(main);
        UIGlobals.setActiveTermData(main);
        assertSame(main, UIGlobals.getMainTermData());
        assertSame(main, UIGlobals.getActiveTermData());

        UIGlobals.setActiveTermData(subwindow);
        assertSame(main, UIGlobals.getMainTermData());
        assertSame(subwindow, UIGlobals.getActiveTermData());
    }

    /**
     * Assigning the main slot leaves the active one alone, as C's assignment to
     * {@code term_screen} in {@code main-win.c} does not change {@code Term}; only
     * {@code Term_activate} does that.
     *
     * <p>Function settingMainLeavesActiveAlone coded on 261230, commented in full on 261230.
     */
    @Test
    @DisplayName("setting the main terminal does not activate it")
    void settingMainLeavesActiveAlone() {
        TermData active = terminal();
        UIGlobals.setActiveTermData(active);

        UIGlobals.setMainTermData(terminal());

        assertSame(active, UIGlobals.getActiveTermData());
    }

    /**
     * Building a {@link SwingUI} fills both slots with its one terminal. C's start-up does the
     * same: {@code ui-init.c} activates {@code term_screen}, so {@code Term} and
     * {@code angband_term[0]} start out equal.
     *
     * <p>Function swingUiFillsBothSlots coded on 261230, commented in full on 261230.
     */
    @Test
    @DisplayName("building a SwingUI fills both slots with its own terminal")
    void swingUiFillsBothSlots() {
        assumeFalse(GraphicsEnvironment.isHeadless(),
                "needs a display: constructing SwingUI builds a JFrame");
        UIGlobals.setMainTermData(null);
        UIGlobals.setActiveTermData(null);

        SwingUI swingUi = new SwingUI(null, null, null);

        assertNotNull(swingUi.getActiveTermData());
        assertSame(swingUi.getActiveTermData(), UIGlobals.getMainTermData());
        assertSame(swingUi.getActiveTermData(), UIGlobals.getActiveTermData());
    }

    /**
     * A positive value round-trips through the setter and getter, matching a C call site such as
     * {@code ui-birth.c}'s {@code text_out_indent = RACE_AUX_COL;}.
     */
    @Test
    @DisplayName("a set value is read back unchanged")
    void setThenGetRoundTrips() {
        UIGlobals.setTextOutIndent(5);

        assertEquals(5, UIGlobals.getTextOutIndent());
    }

    /**
     * Setting and reading is repeatable, matching the C global being written and read many times
     * over a program's life rather than being fixed once.
     */
    @Test
    @DisplayName("later sets overwrite earlier ones")
    void repeatedSetsOverwrite() {
        UIGlobals.setTextOutIndent(3);
        assertEquals(3, UIGlobals.getTextOutIndent());

        UIGlobals.setTextOutIndent(11);
        assertEquals(11, UIGlobals.getTextOutIndent());
    }

    /**
     * Setting back to {@code 0} after a non-zero value reproduces the reset call sites make once
     * their indented block of {@code text_out} calls is finished, for example {@code ui-birth.c}'s
     * {@code text_out_indent = 0;} after {@code RACE_AUX_COL}.
     */
    @Test
    @DisplayName("can be reset to 0 after a non-zero value")
    void resetsToZero() {
        UIGlobals.setTextOutIndent(7);
        assertEquals(7, UIGlobals.getTextOutIndent());

        UIGlobals.setTextOutIndent(0);
        assertEquals(0, UIGlobals.getTextOutIndent());
    }

    /**
     * C places no bounds on {@code text_out_indent} - it is a plain {@code int} - so a negative
     * value round-trips just like any other; the setter neither clamps nor rejects it.
     */
    @Test
    @DisplayName("a negative value round-trips, since C places no bounds on the global either")
    void negativeValueRoundTrips() {
        UIGlobals.setTextOutIndent(-1);

        assertEquals(-1, UIGlobals.getTextOutIndent());
    }
}
