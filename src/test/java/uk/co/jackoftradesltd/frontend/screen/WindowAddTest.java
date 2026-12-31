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

package uk.co.jackoftradesltd.frontend.screen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.frontend.SwingUI;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * {@link Window#add(Component)} and {@link Window#getArea()}: the window remembers the character
 * grid it is given. There is no C original to check against, so the expected results come from what
 * the two methods promise and from {@link Container#add(Component)}.
 *
 * <p>Class WindowAddTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class WindowAddTest {
    /**
     * A new window with nothing in it.
     *
     * <p>Field window coded on 261231, commented in full on 261231.
     */
    private Window window;

    /**
     * Builds the empty window, or skips the test where there is no display.
     *
     * <p>Function buildAnEmptyWindow coded on 261231, commented in full on 261231.
     */
    @BeforeEach
    void buildAnEmptyWindow() {
        assumeFalse(GraphicsEnvironment.isHeadless(),
                "needs a display: a Window is a JFrame");

        window = new Window();
    }

    /**
     * There is no grid until one is added.
     *
     * <p>Function aNewWindowHasNoGrid coded on 261231, commented in full on 261231.
     */
    @Test
    void aNewWindowHasNoGrid() {
        assertNull(window.getArea());
    }

    /**
     * A grid is remembered, placed in the window and handed back.
     *
     * <p>Function addRemembersTheGrid coded on 261231, commented in full on 261231.
     */
    @Test
    void addRemembersTheGrid() {
        SwingUI.JPanelArea grid = new SwingUI.JPanelArea();

        assertSame(grid, window.add(grid));

        assertSame(grid, window.getArea());
        assertSame(window.getContentPane(), grid.getParent());
    }

    /**
     * Any other component is added as usual and leaves the remembered grid alone.
     *
     * <p>Function addDoesNotMistakeAnotherComponentForTheGrid coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void addDoesNotMistakeAnotherComponentForTheGrid() {
        SwingUI.JPanelArea grid = new SwingUI.JPanelArea();
        JPanel other = new JPanel();
        window.add(grid);

        assertSame(other, window.add(other));

        assertSame(grid, window.getArea());
        assertSame(window.getContentPane(), other.getParent());
    }

    /**
     * The last grid added is the one remembered.
     *
     * <p>Function addKeepsTheLastGrid coded on 261231, commented in full on 261231.
     */
    @Test
    void addKeepsTheLastGrid() {
        SwingUI.JPanelArea second = new SwingUI.JPanelArea();
        window.add(new SwingUI.JPanelArea());

        window.add(second);

        assertSame(second, window.getArea());
    }

    /**
     * Only the one-argument {@code add} captures the grid. One added with a layout constraint goes
     * into the window without being remembered.
     *
     * <p>Function addWithAConstraintDoesNotRememberTheGrid coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void addWithAConstraintDoesNotRememberTheGrid() {
        SwingUI.JPanelArea grid = new SwingUI.JPanelArea();

        window.add(grid, BorderLayout.CENTER);

        assertNull(window.getArea());
        assertSame(window.getContentPane(), grid.getParent());
    }

    /**
     * Null is refused, as {@link Container#add(Component)} refuses it, and the remembered grid stays.
     *
     * <p>Function addRefusesNull coded on 261231, commented in full on 261231.
     */
    @Test
    void addRefusesNull() {
        SwingUI.JPanelArea grid = new SwingUI.JPanelArea();
        window.add(grid);

        assertThrows(NullPointerException.class, () -> window.add((Component) null));

        assertSame(grid, window.getArea());
    }
}
