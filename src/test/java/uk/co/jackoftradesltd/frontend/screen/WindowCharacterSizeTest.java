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

import java.awt.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * {@link Window#getCharacterWidth()} and {@link Window#getCharacterHeight()}, a pass-through
 * to {@link SwingUI.JPanelArea#getDisplayWidth()}/{@code getDisplayHeight()} - already checked
 * against C's {@code Term_get_size} ({@code [C] src/ui-term.c}) by
 * {@code JPanelAreaDisplaySizeTest}. What this class checks is that the window reports its own
 * panel's size.
 *
 * <p>Class WindowCharacterSizeTest coded before 261231, updated on 261231 with a check that can
 * tell the panel's size from a stored one.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class WindowCharacterSizeTest {

    private Window window;

    @BeforeEach
    void buildAWindowWithAPanel() {
        assumeFalse(GraphicsEnvironment.isHeadless(),
                "needs a display: a Window is a JFrame");

        SwingUI swingUi = new SwingUI(null, null, null);
        window = swingUi.getActiveWindow();
        window.add(new SwingUI.JPanelArea());
    }

    /**
     * The standard grid is eighty columns wide.
     */
    @Test
    void widthIsEightyColumns() {
        assertEquals(80, window.getCharacterWidth());
    }

    /**
     * The standard grid is twenty-four rows tall.
     */
    @Test
    void heightIsTwentyFourRows() {
        assertEquals(24, window.getCharacterHeight());
    }

    /**
     * The window asks its panel for the size on every call and keeps no copy. The panel here is a
     * stand-in that reports 132 by 50 and then 100 by 40, because {@code setChars} refuses a real
     * grid of any size but the standard one.
     *
     * <p>Function asksThePanelForItsSizeEveryTime coded on 261231, commented in full on 261231.
     */
    @Test
    void asksThePanelForItsSizeEveryTime() {
        ResizablePanel panel = new ResizablePanel();
        window.add(panel);

        panel.width = 132;
        panel.height = 50;
        assertEquals(132, window.getCharacterWidth());
        assertEquals(50, window.getCharacterHeight());

        panel.width = 100;
        panel.height = 40;
        assertEquals(100, window.getCharacterWidth());
        assertEquals(40, window.getCharacterHeight());
    }

    /**
     * A window with no grid has no size to report. C's {@code Term_get_size} answers 80 by 24 when
     * there is no terminal at all; {@code Window} has no fallback, and both getters promise to
     * throw.
     *
     * <p>Function aWindowWithNoGridHasNoSize coded on 261231, commented in full on 261231.
     */
    @Test
    void aWindowWithNoGridHasNoSize() {
        Window empty = new Window();

        assertThrows(NullPointerException.class, empty::getCharacterWidth);
        assertThrows(NullPointerException.class, empty::getCharacterHeight);
    }

    /**
     * A panel that reports whatever size the test gives it.
     *
     * <p>Class ResizablePanel coded on 261231, commented in full on 261231.
     */
    private static class ResizablePanel extends SwingUI.JPanelArea {
        /**
         * The width to report, in columns.
         *
         * <p>Field width coded on 261231, commented in full on 261231.
         */
        private int width;
        /**
         * The height to report, in rows.
         *
         * <p>Field height coded on 261231, commented in full on 261231.
         */
        private int height;

        /**
         * The width the test set.
         *
         * <p>Function getDisplayWidth coded on 261231, commented in full on 261231.
         *
         * @return the width, in columns
         */
        @Override
        public int getDisplayWidth() {
            return width;
        }

        /**
         * The height the test set.
         *
         * <p>Function getDisplayHeight coded on 261231, commented in full on 261231.
         *
         * @return the height, in rows
         */
        @Override
        public int getDisplayHeight() {
            return height;
        }
    }
}
