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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link TermWin#init}: the port of C's {@code term_win_init} ({@code [C] src/ui-term.c}),
 * which allocates each layer's flat {@code height * width} buffer and points its row array
 * into it, leaving every cell zeroed - attr {@code 0} ({@code COLOUR_DARK}) and character
 * {@code 0} ({@code '\0'}).
 *
 * <p>Deliberately exercises non-square dimensions (width != height, both ways), since an
 * earlier version of {@link TermWin#init} declared its grids {@code [width][height]} while
 * filling them {@code [row < height][col < width]} - correct only when width and height
 * happened to be equal, and an {@link ArrayIndexOutOfBoundsException} otherwise.
 *
 * <p>Read back by reflection, since {@link TermWin} exposes no accessor for its content
 * layers - {@link TermWinCursorTest} uses the same helper shape for the cursor fields.
 *
 * <p>Class TermWinInitTest coded before 261231, updated on 261231 when {@link TermWin} lost its
 * duplicate {@code va} and {@code vta} grids.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermWinInitTest {

    private static Field field(String name) throws Exception {
        Field field = TermWin.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static AngbandDisplayCharacter[][] layer(TermWin win, String name) throws Exception {
        return (AngbandDisplayCharacter[][]) field(name).get(win);
    }

    /**
     * A wide-short window (width &gt; height, the shape of a real terminal - e.g. Angband's
     * default 80x24) sizes every layer {@code height} rows by {@code width} columns. This is
     * the exact shape that threw {@link ArrayIndexOutOfBoundsException} before the
     * {@code [row][col]} ordering was corrected.
     */
    @Test
    void initSizesEveryLayerHeightRowsByWidthColumnsWhenWiderThanTall() throws Exception {
        TermWin win = new TermWin();
        win.init(80, 24);

        for (String name : new String[]{"a", "ta"}) {
            AngbandDisplayCharacter[][] grid = layer(win, name);
            assertEquals(24, grid.length, name + " should have one row per height");
            for (AngbandDisplayCharacter[] row : grid) {
                assertEquals(80, row.length, name + " should have one column per width");
            }
        }
    }

    /**
     * A tall-narrow window (height &gt; width) sizes every layer the same way, the other
     * direction. The earlier {@code [width][height]} grids failed here too, but on the other index:
     * a tall window ran out of rows, where a wide one ran out of columns.
     *
     * <p>Function initSizesEveryLayerHeightRowsByWidthColumnsWhenTallerThanWide coded before 261231,
     * comment updated on 261231.
     */
    @Test
    void initSizesEveryLayerHeightRowsByWidthColumnsWhenTallerThanWide() throws Exception {
        TermWin win = new TermWin();
        win.init(10, 40);

        for (String name : new String[]{"a", "ta"}) {
            AngbandDisplayCharacter[][] grid = layer(win, name);
            assertEquals(40, grid.length, name + " should have one row per height");
            for (AngbandDisplayCharacter[] row : grid) {
                assertEquals(10, row.length, name + " should have one column per width");
            }
        }
    }

    /**
     * Every cell in every layer is filled with the same blank placeholder C's
     * {@code mem_zalloc} produces for free: character {@code '\0'} at
     * {@link ColourEnum#COLOUR_DARK} (attr {@code 0}).
     */
    @Test
    void initFillsEveryCellWithTheZeroedCState() throws Exception {
        TermWin win = new TermWin();
        win.init(80, 24);

        AngbandDisplayCharacter blank = new AngbandDisplayCharacter('\0', ColourEnum.COLOUR_DARK);

        for (String name : new String[]{"a", "ta"}) {
            AngbandDisplayCharacter[][] grid = layer(win, name);
            for (AngbandDisplayCharacter[] row : grid) {
                for (AngbandDisplayCharacter cell : row) {
                    assertEquals(blank, cell, name + " cell should be the blank/zeroed placeholder");
                }
            }
        }
    }

    /**
     * A 1x1 window is the smallest legal shape - a single blank cell in every layer, with no
     * off-by-one on either dimension.
     */
    @Test
    void initHandlesTheSmallestWindow() throws Exception {
        TermWin win = new TermWin();
        win.init(1, 1);

        for (String name : new String[]{"a", "ta"}) {
            AngbandDisplayCharacter[][] grid = layer(win, name);
            assertEquals(1, grid.length, name + " should have exactly one row");
            assertEquals(1, grid[0].length, name + " should have exactly one column");
            assertEquals(new AngbandDisplayCharacter('\0', ColourEnum.COLOUR_DARK), grid[0][0]);
        }
    }

    /**
     * A fresh window's {@code cv}, {@code cnx} and {@code cny} are zero: C allocates the struct
     * with {@code mem_zalloc} and {@code term_win_init} writes none of them.
     * {@link TermWinGettersTest} covers the three cursor fields that have getters.
     *
     * <p>Function aFreshWindowHasTheOtherCursorFieldsZeroed coded on 261231, commented in full
     * on 261231.
     */
    @Test
    void aFreshWindowHasTheOtherCursorFieldsZeroed() throws Exception {
        TermWin win = new TermWin();
        win.init(80, 24);

        assertFalse(field("cv").getBoolean(win));
        assertEquals(0, field("cnx").getInt(win));
        assertEquals(0, field("cny").getInt(win));
    }

    /**
     * {@link TermWin#init} fills the grids and writes no cursor field, as C's
     * {@code term_win_init} writes none.
     *
     * <p>Function initLeavesTheCursorFieldsAlone coded on 261231, commented in full on 261231.
     */
    @Test
    void initLeavesTheCursorFieldsAlone() throws Exception {
        TermWin win = new TermWin();
        field("cu").setBoolean(win, true);
        field("cv").setBoolean(win, true);
        for (String name : new String[]{"cx", "cy", "cnx", "cny"}) {
            field(name).setInt(win, 7);
        }

        win.init(80, 24);

        assertTrue(field("cu").getBoolean(win));
        assertTrue(field("cv").getBoolean(win));
        for (String name : new String[]{"cx", "cy", "cnx", "cny"}) {
            assertEquals(7, field(name).getInt(win), name + " should be untouched");
        }
    }

    /**
     * No two rows share storage, within a layer or across the two: C points each row at its own
     * stretch of that layer's block ({@code va + w * y}, {@code vta + w * y}).
     *
     * <p>Function everyRowOfEveryLayerIsItsOwnStorage coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void everyRowOfEveryLayerIsItsOwnStorage() throws Exception {
        TermWin win = new TermWin();
        win.init(80, 24);

        Set<AngbandDisplayCharacter[]> rows = Collections.newSetFromMap(new IdentityHashMap<>());
        for (String name : new String[]{"a", "ta"}) {
            Collections.addAll(rows, layer(win, name));
        }

        assertEquals(48, rows.size());
    }

    /**
     * A window with no rows gets two empty layers; C's loop over the rows does not run.
     *
     * <p>Function initWithNoRowsMakesEmptyLayers coded on 261231, commented in full on 261231.
     */
    @Test
    void initWithNoRowsMakesEmptyLayers() throws Exception {
        TermWin win = new TermWin();
        win.init(80, 0);

        assertEquals(0, layer(win, "a").length);
        assertEquals(0, layer(win, "ta").length);
    }
}
