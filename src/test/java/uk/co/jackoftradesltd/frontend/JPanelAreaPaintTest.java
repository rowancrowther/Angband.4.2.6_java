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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.colour.Colour;

import javax.swing.plaf.basic.BasicGraphicsUtils;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * {@link SwingUI.JPanelArea#paintComponent}, the port of the {@code text_hook} a C front end
 * installs ({@code [C] src/ui-term.h}). C hands that hook the {@code wchar_t}s themselves, so a cell
 * has to appear on screen as its character, whole.
 *
 * <p>Each test paints the panel into an image and compares it, pixel for pixel, with an image that
 * has the expected text drawn at the cell's position. That catches a glyph drawn as its number,
 * which fills the screen with {@code 32}s where the spaces are.
 *
 * <p>The panel is built on its own and painted into an image, so none of this needs a display.
 *
 * <p>Class JPanelAreaPaintTest coded on 261228, commented in full on 261228, updated on 261230 with
 * the edge, null-cell and wrong-size cases, and on 261231 with the background cases.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class JPanelAreaPaintTest {

    private static final int ROW = 2;
    private static final int COL = 3;

    private SwingUI.JPanelArea area;
    private int width;
    private int height;

    private Font savedFont;
    private int savedWidth;
    private int savedHeight;
    private int savedAscent;

    @BeforeEach
    void buildAnArea() {
        savedFont = SwingUI.JPanelArea.font;
        savedWidth = SwingUI.JPanelArea.charWidth;
        savedHeight = SwingUI.JPanelArea.charHeight;
        savedAscent = SwingUI.JPanelArea.charAscent;

        Colour.init();
        area = new SwingUI.JPanelArea();

        Font font = new Font(Font.MONOSPACED, Font.PLAIN, 16);
        FontMetrics metrics = area.getFontMetrics(font);
        SwingUI.JPanelArea.font = font;
        SwingUI.JPanelArea.charWidth = metrics.charWidth('M');
        SwingUI.JPanelArea.charHeight = metrics.getHeight();
        SwingUI.JPanelArea.charAscent = metrics.getAscent();

        width = 80 * SwingUI.JPanelArea.charWidth;
        height = 24 * SwingUI.JPanelArea.charHeight;
        area.setSize(width, height);
    }

    /**
     * Puts the panel's shared font and cell sizes back. They are static, so they outlive the test.
     */
    @AfterEach
    void restoreTheSharedFont() {
        if (area == null) return;
        SwingUI.JPanelArea.font = savedFont;
        SwingUI.JPanelArea.charWidth = savedWidth;
        SwingUI.JPanelArea.charHeight = savedHeight;
        SwingUI.JPanelArea.charAscent = savedAscent;
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private int[] painted() {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        area.paintComponent(g);
        g.dispose();
        return pixels(image);
    }

    /**
     * A black screen with {@code text} drawn at ({@link #ROW}, {@link #COL}) and nothing else.
     */
    private int[] blackScreenWith(String text, ColourEnum colour) {
        return blackScreenWith(text, colour, ROW, COL);
    }

    /**
     * A black screen with {@code text} drawn at the given cell and nothing else.
     */
    private int[] blackScreenWith(String text, ColourEnum colour, int row, int col) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setFont(SwingUI.JPanelArea.font);
        g.setColor(Colour.getColour(colour));
        BasicGraphicsUtils.drawString(g, text, -1, col * SwingUI.JPanelArea.charWidth,
                row * SwingUI.JPanelArea.charHeight + SwingUI.JPanelArea.charAscent);
        g.dispose();
        return pixels(image);
    }

    private static AngbandDisplayCharacter[][] blankCells() {
        AngbandDisplayCharacter[][] cells = new AngbandDisplayCharacter[24][80];
        for (AngbandDisplayCharacter[] line : cells) {
            Arrays.fill(line, AngbandDisplayCharacter.blank);
        }
        return cells;
    }

    private void showOnly(int codePoint, ColourEnum colour) {
        AngbandDisplayCharacter[][] cells = blankCells();
        cells[ROW][COL] = new AngbandDisplayCharacter(codePoint, colour);
        area.setChars(cells);
    }

    /**
     * A fresh panel is all spaces, so nothing but black is painted.
     */
    @Test
    void aBlankScreenPaintsBlack() {
        assertArrayEquals(new int[]{0xFF000000}, Arrays.stream(painted()).distinct().toArray());
    }

    /**
     * An ordinary letter is drawn as the letter, in its own colour.
     */
    @Test
    void aLetterIsPaintedAsTheLetter() {
        showOnly('H', ColourEnum.COLOUR_LIGHT_GREEN);

        assertArrayEquals(blackScreenWith("H", ColourEnum.COLOUR_LIGHT_GREEN), painted());
    }

    /**
     * A glyph above {@code 0xFFFF} is handed to the font whole, not as NUL or half a surrogate pair.
     * A
     * font with no picture for it usually draws a box, and the comparison holds for that too.
     */
    @Test
    void aGlyphAboveTheBasicPlaneIsPaintedWhole() {
        String dagger = Character.toString(0x1F5E1);
        showOnly(0x1F5E1, ColourEnum.COLOUR_WHITE);

        int[] expected = blackScreenWith(dagger, ColourEnum.COLOUR_WHITE);
        assumeFalse(Arrays.stream(expected).allMatch(pixel -> pixel == 0xFF000000),
                "the font draws nothing for this glyph, so there is nothing to compare");
        assertArrayEquals(expected, painted());
    }

    /**
     * A cell nothing was ever written to is black, as an unwritten cell of a C terminal is. The
     * title screen depends on it: its grid starts with every cell {@code null}.
     *
     * <p>Function aNullCellIsPaintedBlack coded on 261230, commented in full on 261230.
     */
    @Test
    void aNullCellIsPaintedBlack() {
        AngbandDisplayCharacter[][] cells = new AngbandDisplayCharacter[24][80];
        cells[ROW][COL] = new AngbandDisplayCharacter('H', ColourEnum.COLOUR_WHITE);
        area.setChars(cells);

        assertArrayEquals(blackScreenWith("H", ColourEnum.COLOUR_WHITE), painted());
    }

    /**
     * At exactly 80 by 24 cells the bottom right cell fits. Row 23 carries the loading notes, so
     * losing it would show.
     *
     * <p>Function theLastCellIsPaintedAtTheExactSize coded on 261230, commented in full on 261230.
     */
    @Test
    void theLastCellIsPaintedAtTheExactSize() {
        AngbandDisplayCharacter[][] cells = blankCells();
        cells[23][79] = new AngbandDisplayCharacter('H', ColourEnum.COLOUR_WHITE);
        area.setChars(cells);

        assertArrayEquals(blackScreenWith("H", ColourEnum.COLOUR_WHITE, 23, 79), painted());
    }

    /**
     * A panel one pixel too narrow loses its last column and nothing else: the row below is still
     * drawn.
     *
     * <p>Function aPanelTooNarrowLosesOnlyItsLastColumn coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void aPanelTooNarrowLosesOnlyItsLastColumn() {
        AngbandDisplayCharacter[][] cells = blankCells();
        cells[ROW - 1][79] = new AngbandDisplayCharacter('X', ColourEnum.COLOUR_WHITE);
        cells[ROW][COL] = new AngbandDisplayCharacter('H', ColourEnum.COLOUR_WHITE);
        area.setChars(cells);
        area.setSize(width - 1, height);

        assertArrayEquals(blackScreenWith("H", ColourEnum.COLOUR_WHITE), painted());
    }

    /**
     * A panel one pixel too short loses its last row and nothing else.
     *
     * <p>Function aPanelTooShortLosesOnlyItsLastRow coded on 261230, commented in full on 261230.
     */
    @Test
    void aPanelTooShortLosesOnlyItsLastRow() {
        AngbandDisplayCharacter[][] cells = blankCells();
        cells[23][COL] = new AngbandDisplayCharacter('X', ColourEnum.COLOUR_WHITE);
        cells[ROW][COL] = new AngbandDisplayCharacter('H', ColourEnum.COLOUR_WHITE);
        area.setChars(cells);
        area.setSize(width, height - 1);

        assertArrayEquals(blackScreenWith("H", ColourEnum.COLOUR_WHITE), painted());
    }

    /**
     * A grid of the wrong size is refused in either direction, and the panel keeps the screen it
     * had.
     *
     * <p>Function setCharsRefusesAGridOfTheWrongSize coded on 261230, commented in full on 261230.
     */
    @Test
    void setCharsRefusesAGridOfTheWrongSize() {
        showOnly('H', ColourEnum.COLOUR_WHITE);

        for (int[] size : new int[][]{{23, 80}, {25, 80}, {24, 79}, {24, 81}}) {
            assertThrows(IllegalStateException.class,
                    () -> area.setChars(new AngbandDisplayCharacter[size[0]][size[1]]),
                    size[0] + " rows by " + size[1] + " columns");
        }

        assertArrayEquals(blackScreenWith("H", ColourEnum.COLOUR_WHITE), painted());
    }

    /**
     * A black screen with one cell filled in the given colour.
     */
    private int[] blackScreenWithBlock(ColourEnum colour, int row, int col) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Colour.getColour(colour));
        g.fillRect(col * SwingUI.JPanelArea.charWidth, row * SwingUI.JPanelArea.charHeight,
                SwingUI.JPanelArea.charWidth, SwingUI.JPanelArea.charHeight);
        g.dispose();
        return pixels(image);
    }

    private void showOnly(AngbandDisplayCharacter cell, int row, int col) {
        AngbandDisplayCharacter[][] cells = blankCells();
        cells[row][col] = cell;
        area.setChars(cells);
    }

    /**
     * A background fills its own cell and nothing else, on the first row, the last and between. C's
     * {@code term_text_hook} ({@code [C] src/main-sdl2.c}) fills the rectangle that starts
     * {@code row * font_height} down and is one font height tall. The ascent plays no part in it.
     *
     * <p>Function aBackgroundFillsExactlyItsOwnCell coded on 261231, commented in full on 261231.
     */
    @Test
    void aBackgroundFillsExactlyItsOwnCell() {
        for (int[] cell : new int[][]{{0, 0}, {0, 79}, {1, 5}, {ROW, COL}, {10, 20}, {23, 0}, {23, 79}}) {
            for (ColourEnum background : new ColourEnum[]{ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_SHADE}) {
                showOnly(new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE, background), cell[0], cell[1]);

                assertArrayEquals(blackScreenWithBlock(background, cell[0], cell[1]), painted(),
                        background + " at row " + cell[0] + ", column " + cell[1]);
            }
        }
    }

    /**
     * A solid wall is C's {@code BG_SAME}: the glyph has the colour of its background, so only a full
     * block shows.
     *
     * <p>Function aSolidWallIsABlock coded on 261231, commented in full on 261231.
     */
    @Test
    void aSolidWallIsABlock() {
        showOnly(new AngbandDisplayCharacter('#', ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_WHITE), ROW, COL);

        assertArrayEquals(blackScreenWithBlock(ColourEnum.COLOUR_WHITE, ROW, COL), painted());
    }

    /**
     * A hybrid wall is C's {@code BG_DARK}: the glyph shows on top of the shaded cell.
     *
     * <p>Function aHybridWallIsDrawnOverItsShade coded on 261231, commented in full on 261231.
     */
    @Test
    void aHybridWallIsDrawnOverItsShade() {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        int top = ROW * SwingUI.JPanelArea.charHeight;
        int left = COL * SwingUI.JPanelArea.charWidth;
        g.setColor(Colour.getColour(ColourEnum.COLOUR_SHADE));
        g.fillRect(left, top, SwingUI.JPanelArea.charWidth, SwingUI.JPanelArea.charHeight);
        g.setFont(SwingUI.JPanelArea.font);
        g.setColor(Colour.getColour(ColourEnum.COLOUR_WHITE));
        BasicGraphicsUtils.drawString(g, "#", -1, left, top + SwingUI.JPanelArea.charAscent);
        g.dispose();

        showOnly(new AngbandDisplayCharacter('#', ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_SHADE), ROW, COL);

        assertArrayEquals(pixels(image), painted());
    }

    /**
     * One row's backgrounds, Dark ones included, do not cover another row's text.
     *
     * <p>Function textIsWholeOnEveryRow coded on 261231, commented in full on 261231.
     */
    @Test
    void textIsWholeOnEveryRow() {
        for (int row = 0; row < 24; row++) {
            showOnly(new AngbandDisplayCharacter('H', ColourEnum.COLOUR_WHITE), row, COL);

            assertArrayEquals(blackScreenWith("H", ColourEnum.COLOUR_WHITE, row, COL), painted(), "row " + row);
        }
    }

    /**
     * A cell that does not fit the panel gets no background either.
     *
     * <p>Function aCellOffThePanelGetsNoBackground coded on 261231, commented in full on 261231.
     */
    @Test
    void aCellOffThePanelGetsNoBackground() {
        AngbandDisplayCharacter wall =
                new AngbandDisplayCharacter('#', ColourEnum.COLOUR_WHITE, ColourEnum.COLOUR_WHITE);

        showOnly(wall, ROW, 79);
        area.setSize(width - 1, height);
        assertArrayEquals(new int[]{0xFF000000}, Arrays.stream(painted()).distinct().toArray());

        showOnly(wall, 23, COL);
        area.setSize(width, height - 1);
        assertArrayEquals(new int[]{0xFF000000}, Arrays.stream(painted()).distinct().toArray());
    }
}
