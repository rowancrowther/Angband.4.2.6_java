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

package uk.co.jackoftradesltd.frontend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link SwingUI.JPanelArea#put(int, int, int, ColourEnum)} and
 * {@link SwingUI.JPanelArea#put(int, int, String, ColourEnum)}, checked against C's
 * {@code Term_putch} and {@code Term_putstr} ({@code [C] src/ui-term.c}), by way of the
 * {@code Term_gotoxy}/{@code Term_addch}/{@code Term_addstr} helpers both are built from.
 *
 * <p>{@code display} has no public accessor, so it is read here by reflection, the same pattern
 * {@link SwingUIActiveTermDataTest} uses for {@code SwingUI#terms}.
 *
 * <p>A panel is built on its own, with no window round it, so none of this needs a display.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class JPanelAreaPutTest {

    private SwingUI.JPanelArea area;

    private static AngbandDisplayCharacter[][] display(SwingUI.JPanelArea area) throws Exception {
        Field field = SwingUI.JPanelArea.class.getDeclaredField("display");
        field.setAccessible(true);
        return (AngbandDisplayCharacter[][]) field.get(area);
    }

    private static void assertBlank(AngbandDisplayCharacter[][] display, int row, int col) {
        AngbandDisplayCharacter cell = display[row][col];
        assertEquals(' ', cell.getCharacter());
        assertEquals(ColourEnum.COLOUR_WHITE, cell.getAttributeColour());
    }

    @BeforeEach
    void buildAnArea() {
        area = new SwingUI.JPanelArea();
    }

    /**
     * The ordinary case: {@code Term_gotoxy} succeeds and {@code Term_addch} queues the glyph, so
     * exactly the named cell changes.
     */
    @Test
    void putCharWritesTheCell() throws Exception {
        area.put(5, 10, 'k', ColourEnum.COLOUR_RED);

        AngbandDisplayCharacter cell = display(area)[5][10];
        assertEquals('k', cell.getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell.getAttributeColour());
    }

    /**
     * A negative row is declined the way {@code Term_gotoxy} declines {@code y < 0}: nothing is
     * written, and - unlike the class's old Javadoc claim - nothing is thrown either.
     */
    @Test
    void putCharDeclinesNegativeRow() throws Exception {
        assertDoesNotThrow(() -> area.put(-1, 10, 'k', ColourEnum.COLOUR_RED));

        assertBlank(display(area), 0, 10);
    }

    /**
     * A row at or past the grid's height is declined the way {@code Term_gotoxy} declines
     * {@code y >= h}.
     */
    @Test
    void putCharDeclinesRowAtHeight() throws Exception {
        assertDoesNotThrow(() -> area.put(24, 10, 'k', ColourEnum.COLOUR_RED));

        assertBlank(display(area), 23, 10);
    }

    /**
     * A negative column is declined the way {@code Term_gotoxy} declines {@code x < 0}.
     */
    @Test
    void putCharDeclinesNegativeColumn() throws Exception {
        assertDoesNotThrow(() -> area.put(5, -1, 'k', ColourEnum.COLOUR_RED));

        assertBlank(display(area), 5, 0);
    }

    /**
     * A column at or past the grid's width is declined the way {@code Term_gotoxy} declines
     * {@code x >= w}.
     */
    @Test
    void putCharDeclinesColumnAtWidth() throws Exception {
        assertDoesNotThrow(() -> area.put(5, 80, 'k', ColourEnum.COLOUR_RED));

        assertBlank(display(area), 5, 79);
    }

    /**
     * The ordinary case for the string form: every character lands in its own cell, in order,
     * matching {@code Term_addstr}'s character-by-character queueing.
     */
    @Test
    void putStringWritesEachCell() throws Exception {
        area.put(3, 2, "hi", ColourEnum.COLOUR_BLUE);

        AngbandDisplayCharacter[][] display = display(area);
        assertEquals('h', display[3][2].getCharacter());
        assertEquals('i', display[3][3].getCharacter());
        assertEquals(ColourEnum.COLOUR_BLUE, display[3][2].getAttributeColour());
        assertEquals(ColourEnum.COLOUR_BLUE, display[3][3].getAttributeColour());
    }

    /**
     * A string overrunning the right edge is clipped, not wrapped - {@code Term_addstr} computes
     * {@code n = w - cx} once {@code cx + n >= w} ({@code [C] src/ui-term.c}) and queues only
     * that many characters. Starting at column 75 with an 8-character string leaves room for 5.
     */
    @Test
    void putStringClipsAtTheRightEdge() throws Exception {
        area.put(1, 75, "abcdefgh", ColourEnum.COLOUR_GREEN);

        AngbandDisplayCharacter[][] display = display(area);
        assertEquals('a', display[1][75].getCharacter());
        assertEquals('b', display[1][76].getCharacter());
        assertEquals('c', display[1][77].getCharacter());
        assertEquals('d', display[1][78].getCharacter());
        assertEquals('e', display[1][79].getCharacter());
    }

    /**
     * A negative starting column declines the whole call, matching {@code Term_putstr} calling
     * {@code Term_gotoxy} first ({@code [C] src/ui-term.c}): a negative {@code x} fails there
     * and {@code Term_addstr} never runs, so C draws none of the string - not even the trailing
     * part that would otherwise fit on screen.
     */
    @Test
    void putStringDeclinesNegativeColumn() throws Exception {
        assertDoesNotThrow(() -> area.put(2, -3, "abcdef", ColourEnum.COLOUR_YELLOW));

        AngbandDisplayCharacter[][] display = display(area);
        assertBlank(display, 2, 0);
        assertBlank(display, 2, 1);
        assertBlank(display, 2, 2);
    }

    /**
     * A starting column exactly at the grid's width fails {@code Term_gotoxy} the same way a
     * negative one does, so this too draws nothing.
     */
    @Test
    void putStringDeclinesColumnAtWidth() throws Exception {
        assertDoesNotThrow(() -> area.put(2, 80, "hi", ColourEnum.COLOUR_YELLOW));

        assertBlank(display(area), 2, 79);
    }

    /**
     * A NUL is refused the way {@code Term_addch} refuses it ({@code if (!c) return (-2)}), so the
     * cell keeps the glyph and the colour it had.
     *
     * <p>Function putCharRefusesNul coded on 261230, commented in full on 261230.
     */
    @Test
    void putCharRefusesNul() throws Exception {
        area.put(5, 10, 'k', ColourEnum.COLOUR_RED);

        area.put(5, 10, 0, ColourEnum.COLOUR_BLUE);

        AngbandDisplayCharacter cell = display(area)[5][10];
        assertEquals('k', cell.getCharacter());
        assertEquals(ColourEnum.COLOUR_RED, cell.getAttributeColour());
    }

    /**
     * A glyph above {@code 0xFFFF} takes one cell and the text after it follows straight on.
     * {@code Term_addstr} turns the text into {@code wchar_t}s before it counts, so a dagger
     * (U+1F5E1) is one of them, where Java holds it as two {@code char}s.
     *
     * <p>Function putStringGivesAGlyphAboveTheBasicPlaneOneCell coded on 261230, commented in full
     * on 261230.
     */
    @Test
    void putStringGivesAGlyphAboveTheBasicPlaneOneCell() throws Exception {
        area.put(1, 0, Character.toString(0x1F5E1) + "ab", ColourEnum.COLOUR_WHITE);

        AngbandDisplayCharacter[][] display = display(area);
        assertEquals(0x1F5E1, display[1][0].getCharacter());
        assertEquals('a', display[1][1].getCharacter());
        assertEquals('b', display[1][2].getCharacter());
        assertBlank(display, 1, 3);
    }

    /**
     * The clip at the right edge counts the same way: from column 78 there is room for two glyphs,
     * so the dagger and the {@code a} are drawn, the {@code b} is dropped and nothing wraps.
     *
     * <p>Function putStringClipsByGlyphNotByChar coded on 261230, commented in full on 261230.
     */
    @Test
    void putStringClipsByGlyphNotByChar() throws Exception {
        area.put(1, 78, Character.toString(0x1F5E1) + "ab", ColourEnum.COLOUR_WHITE);

        AngbandDisplayCharacter[][] display = display(area);
        assertEquals(0x1F5E1, display[1][78].getCharacter());
        assertEquals('a', display[1][79].getCharacter());
        assertBlank(display, 2, 0);
    }

    /**
     * A NUL ends the string, as it ends any C string: {@code Term_addstr} counts characters only up
     * to the first one, so the {@code b} after it is never drawn.
     *
     * <p>Function putStringStopsAtANul coded on 261230, commented in full on 261230.
     */
    @Test
    void putStringStopsAtANul() throws Exception {
        area.put(1, 0, "a\0b", ColourEnum.COLOUR_WHITE);

        AngbandDisplayCharacter[][] display = display(area);
        assertEquals('a', display[1][0].getCharacter());
        assertBlank(display, 1, 1);
        assertBlank(display, 1, 2);
    }

    /**
     * The far corner is inside the terminal: {@code Term_gotoxy} refuses only {@code x >= w} and
     * {@code y >= h}.
     */
    @Test
    void putCharWritesTheLastCell() throws Exception {
        area.put(23, 79, 'z', ColourEnum.COLOUR_RED);

        assertEquals('z', display(area)[23][79].getCharacter());
    }

    /**
     * {@code Term_putstr} moves first, so a row off either end draws none of the string.
     */
    @Test
    void putStringDeclinesARowOffTheScreen() throws Exception {
        area.put(-1, 0, "no", ColourEnum.COLOUR_RED);
        area.put(24, 0, "no", ColourEnum.COLOUR_RED);

        for (int row = 0; row < 24; row++) {
            for (int col = 0; col < 80; col++) {
                assertBlank(display(area), row, col);
            }
        }
    }

    /**
     * Started in the last column, {@code Term_addstr} cuts the length to {@code w - cx}, which is
     * one, and nothing wraps to the next row.
     */
    @Test
    void putStringFromTheLastColumnWritesOneCell() throws Exception {
        area.put(3, 79, "ab", ColourEnum.COLOUR_RED);

        assertEquals('a', display(area)[3][79].getCharacter());
        assertBlank(display(area), 4, 0);
    }

    /**
     * An empty string has a usable length of nought, so nothing is queued.
     */
    @Test
    void putEmptyStringWritesNothing() throws Exception {
        area.put(3, 10, "", ColourEnum.COLOUR_RED);

        assertBlank(display(area), 3, 10);
    }
}
