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
 * <p><b>Constructing a {@code JPanelArea} means constructing a {@code SwingUI}</b>, the same
 * reason {@link JPanelAreaDisplaySizeTest} needs a display.
 *
 * <p>Class JPanelAreaPaintTest coded on 261228, commented in full on 261228.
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
        assumeFalse(GraphicsEnvironment.isHeadless(),
                "needs a display: constructing a JPanelArea constructs the SwingUI enclosing it");

        savedFont = SwingUI.JPanelArea.font;
        savedWidth = SwingUI.JPanelArea.charWidth;
        savedHeight = SwingUI.JPanelArea.charHeight;
        savedAscent = SwingUI.JPanelArea.charAscent;

        Colour.init();
        area = new SwingUI(null, null, null).new JPanelArea();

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
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setFont(SwingUI.JPanelArea.font);
        g.setColor(Colour.getColour(colour));
        BasicGraphicsUtils.drawString(g, text, -1, COL * SwingUI.JPanelArea.charWidth,
                ROW * SwingUI.JPanelArea.charHeight + SwingUI.JPanelArea.charAscent);
        g.dispose();
        return pixels(image);
    }

    private void showOnly(int codePoint, ColourEnum colour) {
        AngbandDisplayCharacter[][] cells = new AngbandDisplayCharacter[24][80];
        for (AngbandDisplayCharacter[] line : cells) {
            Arrays.fill(line, AngbandDisplayCharacter.blank);
        }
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
}
