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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.frontend.screen.hooks;

import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.screen.grid.GridRegion;

/**
 * Draws text on a region of the screen, starting each piece where the last one stopped. A partial
 * port of {@code text_out_to_screen()} ({@code [C] src/ui-output.c}), with as much of it as the title
 * screen needs.
 *
 * <p>C starts from the terminal's cursor. A {@link GridRegion} has no cursor, so this class keeps its
 * own position. Use one hook for everything that should follow on, because a new one starts again at
 * the top left.
 *
 * <p>Not carried over from C:
 * <ul>
 *     <li>Word wrapping. C moves a whole word down to the next row, and this splits it at the edge.
 *     Accepted for now ({@code docs/Accepted_Deviations.md}).</li>
 *     <li>The last row. C's cursor cannot leave the terminal, so C runs any further rows together
 *     along the bottom one. This lets the position run on past the bottom, where nothing is drawn.
 *     Accepted too.</li>
 *     <li>The layout globals {@code text_out_wrap}, {@code text_out_indent} and
 *     {@code text_out_pad}. Text always starts at the left of the region and runs to its full
 *     width.</li>
 *     <li>Clearing. C clears each new row before it writes there, and this leaves what is there.</li>
 *     <li>Unprintable characters. C draws a space for each, and this stores the character.</li>
 * </ul>
 *
 * <p>Class ScreenTextOutHook coded on 270101, commented in full on 270101.
 *
 * @author Rowan Crowther
 */
public class ScreenTextOutHook implements TextOutHook {
    /**
     * The rectangle this draws in. It clips anything outside its edges, and its width is where the
     * text wraps.
     *
     * <p>Field region coded on 270101, commented in full on 270101.
     */
    private final GridRegion region;

    /**
     * The row the next character goes on, counted from the top of {@link #region}. It can pass the
     * bottom, and then nothing is drawn.
     *
     * <p>Field row coded on 270101, commented in full on 270101.
     */
    private int row;
    /**
     * The column the next character goes in, counted from the left of {@link #region}. Trailing
     * spaces can take it past the right edge, where they are not drawn.
     *
     * <p>Field col coded on 270101, commented in full on 270101.
     */
    private int col;

    /**
     * Start at the top left of a region. Nothing is drawn or cleared yet.
     *
     * <p>Constructor ScreenTextOutHook coded on 270101, commented in full on 270101.
     *
     * @param region the rectangle to draw in, such as {@code Screen.root()} for the whole screen
     */
    public ScreenTextOutHook(GridRegion region) {
        this.region = region;
        row = 0;
        col = 0;
    }

    /**
     * Draw {@code string} in the given colour, carrying on from the last call. A newline moves to the
     * start of the next row.
     *
     * <p>As in C, no visible character goes in the last column. One that would land there, or beyond,
     * starts the next row instead. A space never wraps: it is drawn in the last column and dropped
     * past it. So a line with spaces running off the edge takes one row and not two.
     *
     * <p>Each code point takes one cell, so a character above {@code 0xFFFF} is not split into its two
     * {@code char}s.
     *
     * <p>Function output coded on 270101, commented in full on 270101.
     *
     * @param attribute the colour to draw in
     * @param string    the text to draw; an empty string draws nothing and leaves the position alone
     */
    @Override
    public void output(ColourEnum attribute, String string) {
        for (int c : string.codePoints().toArray()) {
            if (c == '\n') {
                row++;
                col = 0;
            } else {
                // The - 1 is C's rule: the last column never holds a visible character. Spaces do not
                // wrap, or a line that ends in spaces would leave an empty row below it
                if (c != ' ' && col >= region.cols() - 1) {
                    col = 0;
                    row++;
                }

                AngbandDisplayCharacter a = new AngbandDisplayCharacter(c, attribute);

                region.put(row, col, a);
                col++;
            }
        }
    }
}
