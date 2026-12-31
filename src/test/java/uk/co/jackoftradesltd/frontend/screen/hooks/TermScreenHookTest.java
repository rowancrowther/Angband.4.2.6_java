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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.GridRegion;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link TermScreenHook}, checked directly rather than through {@link uk.co.jackoftradesltd.frontend.screen.Term}.
 * Every live caller in {@code Term} pre-clips {@code n} to a non-negative value before
 * calling {@link TermTextHook#putStr} - {@code Term.addstr} always computes
 * {@code n} as the smaller of {@code k} and the string's code point count first - so the
 * hook's own {@code n < 0} "unlimited" branch, and its reliance on {@link GridRegion}'s own
 * clipping rather than clipping itself, is never exercised by any {@code Term}-level test. These tests call the hook directly to cover that branch, and the
 * {@code (col, row)} to {@code (row, col)} parameter swap in {@link TermScreenHook#erase},
 * on their own terms.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermScreenHookTest {

    private static final int WIDTH = 10;
    private static final int HEIGHT = 5;

    private TermScreenHook hook;
    private CellGrid grid;
    private Screen screen;

    @BeforeEach
    void buildATenByFiveHookOverAnEmptyGrid() {
        grid = new CellGrid(HEIGHT, WIDTH);
        screen = new Screen(grid, new ArrayList<>());
        hook = new TermScreenHook(screen);
    }

    /**
     * A negative {@code n} draws the whole string unclipped by the hook itself - no
     * {@code substring} call at all - matching the C original's use of {@code n < 0} to
     * mean "as many as fit", which by this point in the call chain is entrusted entirely
     * to the painting surface.
     */
    @Test
    void negativeNDrawsTheWholeStringWithNoTruncation() {
        hook.putStr(2, 1, -1, ColourEnum.COLOUR_RED, "Hi");

        assertEquals('H', grid.get(1, 2).getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, grid.get(1, 2).getAttributeColour());
        assertEquals('i', grid.get(1, 3).getCharacter());
    }

    /**
     * A negative {@code n} that would overrun the region's right edge is still not
     * clipped by the hook - it is handed to {@link GridRegion#put}
     * exactly as given, which does the actual clipping. The write must not throw despite
     * the string running past the grid's width.
     */
    @Test
    void negativeNReliesOnTheRegionsOwnRightEdgeClipping() {
        hook.putStr(8, 0, -1, ColourEnum.COLOUR_RED, "Hello");

        assertEquals('H', grid.get(0, 8).getCharacter());
        assertEquals('e', grid.get(0, 9).getCharacter());
    }

    /**
     * An {@code n} of {@code 0} truncates to the empty string and draws nothing, rather
     * than being treated the same as "unlimited".
     */
    @Test
    void nOfZeroDrawsNothing() {
        hook.putStr(0, 0, 0, ColourEnum.COLOUR_RED, "Hi");

        assertNull(grid.get(0, 0));
    }

    /**
     * An explicit {@code n} shorter than the string truncates to exactly the first
     * {@code n} characters.
     */
    @Test
    void explicitNTruncatesToExactlyNCharacters() {
        hook.putStr(0, 0, 1, ColourEnum.COLOUR_RED, "Hi");

        assertEquals('H', grid.get(0, 0).getCharacter());
        assertNull(grid.get(0, 1));
    }

    /**
     * {@code n} counts whole characters, as the {@code n} of C's {@code Term_queue_chars} counts
     * {@code wchar_t}s. A glyph above {@code 0xFFFF} is two {@code char}s in a Java string, so a cut
     * by {@code char} at an {@code n} of 1 would keep only half of it.
     *
     * <p>Function explicitNKeepsAWideGlyphWhole coded on 261225, commented in full on 261225.
     */
    @Test
    void explicitNKeepsAWideGlyphWhole() {
        int wide = 0x1F5E1;

        hook.putStr(0, 0, 1, ColourEnum.COLOUR_RED, Character.toString(wide) + "A");

        assertEquals(new AngbandDisplayCharacter(wide, ColourEnum.COLOUR_RED), grid.get(0, 0));
        assertNull(grid.get(0, 1));
    }

    /**
     * An {@code n} longer than the string draws the whole string and does not throw, a wide glyph
     * included.
     *
     * <p>Function anNLongerThanTheStringDrawsAllOfIt coded on 261225, commented in full on 261225.
     */
    @Test
    void anNLongerThanTheStringDrawsAllOfIt() {
        int wide = 0x1F5E1;

        hook.putStr(0, 0, 5, ColourEnum.COLOUR_RED, "A" + Character.toString(wide));

        assertEquals('A', grid.get(0, 0).getCharacter());
        assertEquals(new AngbandDisplayCharacter(wide, ColourEnum.COLOUR_RED), grid.get(0, 1));
        assertNull(grid.get(0, 2));
    }

    /**
     * {@code erase}'s own parameter order is {@code (col, row, n)}, but it must call
     * {@link GridRegion#erase} with {@code (row, col, n)} -
     * this proves the swap happens, rather than the two coordinates being passed straight
     * through. A sentinel character is placed at the transposed cell first; if the swap
     * were missing, that sentinel would be the one erased instead of the run at
     * {@code (row, col)}.
     */
    @Test
    void eraseSwapsColRowIntoRegionsRowColOrder() {
        screen.root().put(1, 3, 'A', ColourEnum.COLOUR_RED);
        screen.root().put(1, 4, 'B', ColourEnum.COLOUR_RED);
        screen.root().put(3, 1, 'S', ColourEnum.COLOUR_RED);

        hook.erase(3, 1, 2);

        assertEquals(' ', grid.get(1, 3).getCharacter());
        assertEquals(' ', grid.get(1, 4).getCharacter());
        assertEquals('S', grid.get(3, 1).getCharacter(), "a swapped erase would have hit this cell instead");
    }

    /**
     * An oversized {@code n} - the {@code 255} that {@code Term.clearFrom} and
     * {@code Term.cPrt} both pass, deliberately larger than any real row width - blanks
     * only the columns actually remaining, rather than throwing or writing past the row.
     */
    @Test
    void oversizedNClipsToTheRowsRemainingColumns() {
        hook.putStr(0, 0, -1, ColourEnum.COLOUR_RED, "0123456789");

        hook.erase(8, 0, 255);

        assertEquals('7', grid.get(0, 7).getCharacter());
        assertEquals(' ', grid.get(0, 8).getCharacter());
        assertEquals(' ', grid.get(0, 9).getCharacter());
    }

    /**
     * {@code n} cells are written and no more, as the loop in C's {@code Term_queue_chars} runs
     * exactly {@code n} times: what was already beyond them stays.
     *
     * <p>Function explicitNLeavesTheCellsBeyondItAlone coded on 261231, commented in full on 261231.
     */
    @Test
    void explicitNLeavesTheCellsBeyondItAlone() {
        hook.putStr(0, 0, -1, ColourEnum.COLOUR_RED, "abcd");

        hook.putStr(0, 0, 2, ColourEnum.COLOUR_WHITE, "XYZ");

        assertEquals(new AngbandDisplayCharacter('X', ColourEnum.COLOUR_WHITE), grid.get(0, 0));
        assertEquals(new AngbandDisplayCharacter('Y', ColourEnum.COLOUR_WHITE), grid.get(0, 1));
        assertEquals(new AngbandDisplayCharacter('c', ColourEnum.COLOUR_RED), grid.get(0, 2));
        assertEquals(new AngbandDisplayCharacter('d', ColourEnum.COLOUR_RED), grid.get(0, 3));
    }

    /**
     * C's {@code Term_erase} fills each cell with {@code COLOUR_WHITE} and a space, whatever was
     * there, and writes a cell that was never drawn on to the same pair.
     *
     * <p>Function eraseWritesWhiteSpaces coded on 261231, commented in full on 261231.
     */
    @Test
    void eraseWritesWhiteSpaces() {
        hook.putStr(0, 0, -1, ColourEnum.COLOUR_RED, "a");
        AngbandDisplayCharacter blank = new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE);

        hook.erase(0, 0, 2);

        assertEquals(blank, grid.get(0, 0));
        assertEquals(blank, grid.get(0, 1));
        assertNull(grid.get(0, 2));
    }

    /**
     * C's blanking loop, {@code for (i = 0; i < n; ...)}, never starts for a count of zero or less.
     *
     * <p>Function eraseOfZeroOrFewerBlanksNothing coded on 261231, commented in full on 261231.
     */
    @Test
    void eraseOfZeroOrFewerBlanksNothing() {
        hook.putStr(0, 0, -1, ColourEnum.COLOUR_RED, "ab");

        hook.erase(0, 0, 0);
        hook.erase(1, 0, -1);

        assertEquals(new AngbandDisplayCharacter('a', ColourEnum.COLOUR_RED), grid.get(0, 0));
        assertEquals(new AngbandDisplayCharacter('b', ColourEnum.COLOUR_RED), grid.get(0, 1));
    }

    /**
     * The edge of C's {@code if (x + n > w) n = w - x;}: a count that ends on the last column, and
     * one a single column longer, both blank to the end of the row and touch no other row.
     *
     * <p>Function eraseStopsAtTheRightEdge coded on 261231, commented in full on 261231.
     */
    @Test
    void eraseStopsAtTheRightEdge() {
        hook.putStr(0, 1, -1, ColourEnum.COLOUR_RED, "0123456789");
        hook.putStr(0, 2, -1, ColourEnum.COLOUR_RED, "0123456789");
        hook.putStr(0, 3, -1, ColourEnum.COLOUR_RED, "0123456789");

        hook.erase(8, 1, WIDTH - 8);
        hook.erase(8, 2, WIDTH - 8 + 1);

        for (int row = 1; row <= 2; row++) {
            assertEquals('7', grid.get(row, 7).getCharacter());
            assertEquals(' ', grid.get(row, 8).getCharacter());
            assertEquals(' ', grid.get(row, 9).getCharacter());
        }
        assertEquals('0', grid.get(2, 0).getCharacter(), "the longer run must not wrap");
        assertEquals('0', grid.get(3, 0).getCharacter(), "the longer run must not wrap");
        assertEquals('9', grid.get(3, 9).getCharacter());
    }

    /**
     * Without a background the cell gets Dark, C's {@code BG_BLACK}, whose set number of 0 leaves the
     * colour number as it was. Writing over a cell that had another background resets it, as storing a
     * plain colour number does in C.
     *
     * <p>Function textWithoutABackgroundIsOnDark coded on 261231, commented in full on 261231.
     */
    @Test
    void textWithoutABackgroundIsOnDark() {
        hook.putStr(0, 0, 1, ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_SHADE, "#");

        hook.putStr(0, 0, 1, ColourEnum.COLOUR_WHITE, "a");

        assertEquals(ColourEnum.COLOUR_DARK, grid.get(0, 0).getBackgroundColour());
    }

    /**
     * The three walls {@code grid_get_attr} ({@code [C] src/ui-map.c}) can ask for, in white: 1 on
     * {@code BG_BLACK}, 257 on {@code BG_SAME} and 513 on {@code BG_DARK}. Each is one white
     * {@code #}, and the front ends draw them on black, on white and on {@code COLOUR_SHADE}.
     *
     * <p>Function eachWallKeepsItsOwnBackground coded on 261231, commented in full on 261231.
     */
    @Test
    void eachWallKeepsItsOwnBackground() {
        ColourEnum[] backgrounds = {ColourEnum.COLOUR_DARK, ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_SHADE};

        for (int col = 0; col < backgrounds.length; col++) {
            hook.putStr(col, 0, 1, ColourEnum.COLOUR_WHITE, backgrounds[col], "#");
        }

        for (int col = 0; col < backgrounds.length; col++) {
            assertEquals('#', grid.get(0, col).getCharacter());
            assertEquals(ColourEnum.COLOUR_WHITE, grid.get(0, col).getAttributeColour());
            assertEquals(backgrounds[col], grid.get(0, col).getBackgroundColour());
        }
    }

    /**
     * The background goes to exactly the {@code n} cells written, a wide glyph counting as one, since
     * C stores it with each cell's colour.
     *
     * <p>Function theBackgroundStopsAtN coded on 261231, commented in full on 261231.
     */
    @Test
    void theBackgroundStopsAtN() {
        String text = Character.toString(0x1F5E1) + "bc";

        hook.putStr(0, 0, 2, ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_SHADE, text);

        assertEquals(new AngbandDisplayCharacter(0x1F5E1, ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_SHADE),
                grid.get(0, 0));
        assertEquals(new AngbandDisplayCharacter('b', ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_SHADE),
                grid.get(0, 1));
        assertNull(grid.get(0, 2));
    }

    /**
     * C's {@code Term_erase} stores plain {@code COLOUR_WHITE}, with no background set added, so an
     * erased wall leaves no shading behind.
     *
     * <p>Function eraseRemovesTheBackground coded on 261231, commented in full on 261231.
     */
    @Test
    void eraseRemovesTheBackground() {
        hook.putStr(0, 0, 1, ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_WHITE, "#");

        hook.erase(0, 0, 1);

        assertEquals(new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_DARK), grid.get(0, 0));
    }
}
