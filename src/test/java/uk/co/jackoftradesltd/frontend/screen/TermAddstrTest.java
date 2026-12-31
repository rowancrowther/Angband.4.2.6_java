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
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link Term#termPutstr} and {@link Term#addstr}, checked against C's {@code Term_putstr} and
 * {@code Term_addstr} ({@code [C] src/ui-term.c}). {@code Term_putstr} is just
 * {@code Term_gotoxy} then {@code Term_addstr}, so its failure modes are covered by
 * {@link TermGotoXYTest} and are only spot-checked here; the interesting behaviour is
 * {@code Term_addstr}'s own: it clips a run that would reach or pass the right edge to
 * however many columns are actually left, marks the cursor unusable whenever that clip
 * fires - even if every character still fit - and returns that clipped count rather than
 * {@code 0}, so a caller checking only for {@code -1} (as {@link Term#termPutstr} does) treats
 * a truncated write as success.
 *
 * <p>A width of {@code 10} is used deliberately, narrow enough that the right-edge clip
 * is cheap to trigger without a long string.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermAddstrTest {

    private static final int WIDTH = 10;
    private static final int HEIGHT = 5;

    /**
     * A glyph above {@code 0xFFFF}: one {@code wchar_t} in C, two {@code char}s in a Java string.
     *
     * <p>Field WIDE coded on 261225, commented in full on 261225.
     */
    private static final int WIDE = 0x1F5E1;

    private Term term;
    private CellGrid grid;

    @BeforeEach
    void buildATenByFiveTerm() {
        term = new Term();
        grid = new CellGrid(HEIGHT, WIDTH);
        term.termInit(WIDTH, HEIGHT, 1024, new Screen(grid, new ArrayList<>()));
    }

    private AngbandDisplayCharacter cell(int row, int col) {
        return grid.get(row, col);
    }

    /**
     * {@code addstr} writes at the cursor's current position - {@code (0, 0)} on a freshly
     * initialised term, with no {@code gotoXY} needed first, matching {@code Term_addstr}
     * reading {@code Term->scr->cx}/{@code cy} as they stand.
     */
    @Test
    void addstrWritesAtTheCurrentCursorPositionWithNoPriorGotoXY() {
        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_RED, "Hi"));

        assertEquals('H', cell(0, 0).getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell(0, 0).getAttributeColour());
        assertEquals('i', cell(0, 1).getCharacter());
    }

    /**
     * {@code putstr} moves the cursor first, then writes - the ordinary path through both
     * of {@code Term_putstr}'s internal steps.
     */
    @Test
    void putstrMovesThenWrites() {
        assertEquals(0, term.termPutstr(3, 2, -1, ColourEnum.COLOUR_BLUE, "Yo"));

        assertEquals('Y', cell(2, 3).getCharacter());
        assertEquals(ColourEnum.COLOUR_BLUE, cell(2, 3).getAttributeColour());
        assertEquals('o', cell(2, 4).getCharacter());
    }

    /**
     * An explicit length shorter than the string truncates it - C's
     * {@code k = (n < 0) ? (w + 1) : n} taking the given {@code n} as-is when it is not
     * negative.
     */
    @Test
    void explicitLengthTruncatesTheString() {
        assertEquals(0, term.termPutstr(0, 0, 1, ColourEnum.COLOUR_RED, "Hi"));

        assertEquals('H', cell(0, 0).getCharacter());
        assertNull(cell(0, 1));
    }

    /**
     * An explicit length of {@code 0} draws nothing at all - C's usable-length loop
     * {@code for (n = 0; (n < k) && s[n]; n++)} never runs when {@code k} is {@code 0}.
     */
    @Test
    void explicitLengthZeroDrawsNothing() {
        assertEquals(0, term.termPutstr(0, 0, 0, ColourEnum.COLOUR_RED, "Hi"));

        assertNull(cell(0, 0));
    }

    /**
     * A write that lands exactly on the last column still trips C's {@code cx + n >= w}
     * check - {@code >=}, not {@code >} - so every character is drawn, but the return
     * value is the clipped count rather than {@code 0}, and the cursor is marked unusable
     * for the next call, even though nothing was actually cut off.
     */
    @Test
    void aWriteThatExactlyFillsToTheEdgeStillReturnsPositiveAndMarksTheCursorUnusable() {
        assertEquals(2, term.termPutstr(8, 0, -1, ColourEnum.COLOUR_RED, "Hi"));

        assertEquals('H', cell(0, 8).getCharacter());
        assertEquals('i', cell(0, 9).getCharacter());
    }

    /**
     * A write that would run past the right edge is clipped to the columns actually
     * remaining, and the clipped count is returned rather than {@code 0}.
     */
    @Test
    void overflowClipsToTheRemainingWidthAndReturnsTheClippedCount() {
        assertEquals(2, term.termPutstr(8, 0, -1, ColourEnum.COLOUR_RED, "Hello"));

        assertEquals('H', cell(0, 8).getCharacter());
        assertEquals('e', cell(0, 9).getCharacter());
    }

    /**
     * Once a clip has marked the cursor unusable, a further {@code addstr} at the same
     * position writes nothing and returns {@code -1} immediately - C's
     * {@code if (Term->scr->cu) return (-1);} guard, checked before anything else.
     */
    @Test
    void cursorMarkedUnusableAfterAClipRejectsFurtherAddstrCalls() {
        term.termPutstr(8, 0, -1, ColourEnum.COLOUR_RED, "Hello");

        assertEquals(-1, term.addstr(-1, ColourEnum.COLOUR_RED, "X"));
        assertEquals('e', cell(0, 9).getCharacter(), "the earlier clipped write must stand");
    }

    /**
     * {@code gotoXY} unconditionally clears the "unusable" flag, so moving to a new cell
     * after a clip lets a normal write succeed again - the C original's
     * {@code Term_gotoxy} sets {@code scr->cu = 0} regardless of its previous value.
     */
    @Test
    void gotoXyResetsTheUnusableCursorAllowingRecovery() {
        term.termPutstr(8, 0, -1, ColourEnum.COLOUR_RED, "Hello");

        assertEquals(0, term.termPutstr(0, 1, -1, ColourEnum.COLOUR_RED, "Hi"));
        assertEquals('H', cell(1, 0).getCharacter());
        assertEquals('i', cell(1, 1).getCharacter());
    }

    /**
     * {@code putstr} propagates a {@code gotoXY} failure and never reaches {@code addstr} -
     * matching {@code Term_putstr} returning early, without calling {@code Term_addstr},
     * when {@code Term_gotoxy} fails.
     */
    @Test
    void putstrPropagatesGotoXyFailureAndNeverCallsAddstr() {
        assertEquals(-1, term.termPutstr(-1, 0, -1, ColourEnum.COLOUR_RED, "Hi"));

        assertNull(cell(0, 0));
    }

    /**
     * {@code Term_addstr} counts {@code wchar_t}s and moves {@code cx} by that count, so one wide
     * glyph moves the cursor one column and the next write lands beside it.
     *
     * <p>Function aWideGlyphMovesTheCursorOneColumn coded on 261225, commented in full on 261225.
     */
    @Test
    void aWideGlyphMovesTheCursorOneColumn() {
        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_RED, Character.toString(WIDE)));
        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_RED, "A"));

        assertEquals(new AngbandDisplayCharacter(WIDE, ColourEnum.COLOUR_RED), cell(0, 0));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_RED), cell(0, 1));
        assertNull(cell(0, 2));
    }

    /**
     * In the last column, C's {@code res = n = w - cx} is 1, which is the whole glyph: it is drawn
     * complete and the call returns 1.
     *
     * <p>Function aWideGlyphInTheLastColumnIsDrawnWhole coded on 261225, commented in full on
     * 261225.
     */
    @Test
    void aWideGlyphInTheLastColumnIsDrawnWhole() {
        assertEquals(1, term.termPutstr(9, 0, -1, ColourEnum.COLOUR_RED, Character.toString(WIDE)));

        assertEquals(new AngbandDisplayCharacter(WIDE, ColourEnum.COLOUR_RED), cell(0, 9));
    }

    /**
     * An explicit length counts {@code wchar_t}s, so a length of 2 takes the wide glyph and the
     * letter after it.
     *
     * <p>Function anExplicitLengthCountsAWideGlyphAsOne coded on 261225, commented in full on
     * 261225.
     */
    @Test
    void anExplicitLengthCountsAWideGlyphAsOne() {
        assertEquals(0, term.termPutstr(0, 0, 2, ColourEnum.COLOUR_RED, Character.toString(WIDE) + "AB"));

        assertEquals(new AngbandDisplayCharacter(WIDE, ColourEnum.COLOUR_RED), cell(0, 0));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_RED), cell(0, 1));
        assertNull(cell(0, 2));
    }

    /**
     * C clips when {@code cx + n >= w}. Nine characters on a row of ten fall just short of that,
     * so the next character goes into the last column and only then is the cursor unusable.
     *
     * <p>Function aWriteOneShortOfTheEdgeLeavesTheCursorInTheLastColumn coded on 261230, commented
     * in full on 261230.
     */
    @Test
    void aWriteOneShortOfTheEdgeLeavesTheCursorInTheLastColumn() {
        assertEquals(0, term.termPutstr(0, 0, -1, ColourEnum.COLOUR_RED, "ABCDEFGHI"));

        assertEquals(1, term.addstr(-1, ColourEnum.COLOUR_BLUE, "J"));
        assertEquals(new AngbandDisplayCharacter('J', ColourEnum.COLOUR_BLUE), cell(0, 9));
        assertEquals(-1, term.addstr(-1, ColourEnum.COLOUR_BLUE, "K"));
    }

    /**
     * C counts no characters in an empty string, so it returns {@code 0} and adds nothing to the
     * cursor's column.
     *
     * <p>Function anEmptyStringWritesNothingAndDoesNotMoveTheCursor coded on 261230, commented in
     * full on 261230.
     */
    @Test
    void anEmptyStringWritesNothingAndDoesNotMoveTheCursor() {
        term.gotoXY(3, 1);

        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_RED, ""));
        assertNull(cell(1, 3));

        assertEquals(0, term.addstr(-1, ColourEnum.COLOUR_RED, "A"));
        assertEquals(new AngbandDisplayCharacter('A', ColourEnum.COLOUR_RED), cell(1, 3));
    }

    /**
     * The edge test uses the length asked for, once the string has been counted up to it, not the
     * whole length of the string.
     *
     * <p>Function aLengthThatStopsShortOfTheEdgeIsNotClippedByALongerString coded on 261230,
     * commented in full on 261230.
     */
    @Test
    void aLengthThatStopsShortOfTheEdgeIsNotClippedByALongerString() {
        assertEquals(0, term.termPutstr(7, 0, 2, ColourEnum.COLOUR_RED, "ABCDEF"));
        assertNull(cell(0, 9));

        assertEquals(3, term.termPutstr(7, 1, 8, ColourEnum.COLOUR_RED, "ABCDEF"));
        assertEquals(new AngbandDisplayCharacter('C', ColourEnum.COLOUR_RED), cell(1, 9));
    }

    /**
     * Any negative length means "as many as fit", not only {@code -1}: {@code Term_addstr} tests
     * {@code n < 0}.
     *
     * <p>Function anyNegativeLengthMeansAsManyAsFit coded on 261231, commented in full on 261231.
     */
    @Test
    void anyNegativeLengthMeansAsManyAsFit() {
        assertEquals(0, term.addstr(-7, ColourEnum.COLOUR_RED, "ABC"));

        assertEquals('C', cell(0, 2).getCharacter());
    }

    /**
     * A length longer than the row is still cut to the columns left, {@code w - cx}.
     *
     * <p>Function aLengthLongerThanTheRowIsCutToTheColumnsLeft coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void aLengthLongerThanTheRowIsCutToTheColumnsLeft() {
        assertEquals(WIDTH, term.addstr(100, ColourEnum.COLOUR_RED, "ABCDEFGHIJKL"));

        assertEquals('J', cell(0, WIDTH - 1).getCharacter());
        assertNull(cell(1, 0));
    }
}
