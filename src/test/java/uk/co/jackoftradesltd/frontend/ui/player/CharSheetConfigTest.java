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

package uk.co.jackoftradesltd.frontend.ui.player;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.output.OutputRegion;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link CharSheetConfig}, the Java form of C's {@code struct char_sheet_config}
 * ({@code ui-player.c}). Expected values come from the C function {@code configure_char_sheet}:
 * {@code res_cols = res_nlabel + 1 + body.count}, region {@code col = i * (res_cols + 1)},
 * {@code row = 2 + STAT_MAX}, {@code width = res_cols}, {@code page_rows = res_rows + 2}.
 *
 * <p>Class CharSheetConfigTest coded on 260929, updated on 270102, commented in full on 270102.
 */
class CharSheetConfigTest {

    /**
     * A fresh configuration has four zero-valued regions, four empty maps and zeroed scalars.
     */
    @Test
    void constructorPopulatesRegionsAndMaps() {
        CharSheetConfig config = new CharSheetConfig();
        for (int i = 0; i < 4; i++) {
            OutputRegion region = config.getResRegion(i);
            assertNotNull(region);
            assertEquals(0, region.getCol());
            assertEquals(0, region.getRow());
            assertEquals(0, region.getWidth());
            assertEquals(0, region.getPageRows());
            assertNull(config.getResistsByRegion(i, 0));
            assertEquals(0, config.getNResistsByRegion(i));
        }
        assertEquals(0, config.getResCols());
        assertEquals(0, config.getResRows());
        assertEquals(0, config.getResNLabel());
        assertNull(config.statModEntries);
    }

    /**
     * The four regions must be distinct objects, since each is mutated independently.
     */
    @Test
    void regionsAreDistinctObjects() {
        CharSheetConfig config = new CharSheetConfig();
        for (int i = 0; i < 4; i++) {
            for (int j = i + 1; j < 4; j++) {
                assertNotSame(config.getResRegion(i), config.getResRegion(j));
            }
        }
        config.getResRegion(2).setCol(42);
        assertEquals(0, config.getResRegion(1).getCol());
        assertEquals(0, config.getResRegion(3).getCol());
    }

    /**
     * Every layout field gives back what was put in it. The figures are C's for a twelve-slot body;
     * {@code UIPlayerTest} checks the arithmetic that produces them.
     *
     * <p>Function layoutFieldsHoldWhatTheyAreGiven coded on 260929, updated on 270102 to use plain
     * figures, commented in full on 270102.
     */
    @Test
    void layoutFieldsHoldWhatTheyAreGiven() {
        CharSheetConfig config = new CharSheetConfig();
        int[] cols = {0, 20, 40, 60};
        int[] counts = {7, 12, 3, 11};

        config.setResNLabel(6);
        config.setResCols(19);
        config.setResRows(12);
        for (int i = 0; i < 4; i++) {
            OutputRegion region = config.getResRegion(i);
            region.setCol(cols[i]);
            region.setRow(7);
            region.setWidth(19);
            region.setPageRows(14);
            config.setNResistsByRegion(i, counts[i]);
        }

        assertEquals(6, config.getResNLabel());
        assertEquals(19, config.getResCols());
        assertEquals(12, config.getResRows());
        for (int i = 0; i < 4; i++) {
            OutputRegion region = config.getResRegion(i);
            assertEquals(cols[i], region.getCol());
            assertEquals(7, region.getRow());
            assertEquals(19, region.getWidth());
            assertEquals(14, region.getPageRows());
            assertEquals(counts[i], config.getNResistsByRegion(i));
        }
    }

    /**
     * The per-region counts are independent of one another.
     */
    @Test
    void resistCountsAreIndependentPerRegion() {
        CharSheetConfig config = new CharSheetConfig();
        config.setNResistsByRegion(1, 9);
        assertEquals(0, config.getNResistsByRegion(0));
        assertEquals(9, config.getNResistsByRegion(1));
        assertEquals(0, config.getNResistsByRegion(2));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> config.getNResistsByRegion(4));
    }

    /**
     * Stored resist entries come back by position, per region, and unset slots read as null.
     */
    @Test
    void resistsByRegionStoreAndRetrieve() {
        CharSheetConfig config = new CharSheetConfig();
        CharSheetResist a = new CharSheetResist(null);
        CharSheetResist b = new CharSheetResist(null);
        CharSheetResist c = new CharSheetResist(null);

        config.setResistsByRegion(0, 0, a);
        config.setResistsByRegion(0, 1, b);
        config.setResistsByRegion(3, 0, c);

        assertSame(a, config.getResistsByRegion(0, 0));
        assertSame(b, config.getResistsByRegion(0, 1));
        assertSame(c, config.getResistsByRegion(3, 0));
        assertNull(config.getResistsByRegion(1, 0));
        assertNull(config.getResistsByRegion(0, 2));

        // replacing an occupied position overwrites
        config.setResistsByRegion(0, 0, c);
        assertSame(c, config.getResistsByRegion(0, 0));
    }

    /**
     * The label is mutated through the stored entry, as configureCharSheet does.
     */
    @Test
    void storedResistLabelIsMutableThroughConfig() {
        CharSheetConfig config = new CharSheetConfig();
        config.setResistsByRegion(2, 0, new CharSheetResist(null));
        config.getResistsByRegion(2, 0).setLabel("rAcid:");
        assertEquals("rAcid:", config.getResistsByRegion(2, 0).getLabel());
    }

    /**
     * initStatModEntries allocates the requested number of null slots; setStatModEntry rejects nothing in range.
     */
    @Test
    void statModEntriesAllocateAndFill() {
        CharSheetConfig config = new CharSheetConfig();
        config.setNStatModEntries(5);
        config.initStatModEntries(5);
        assertEquals(5, config.statModEntries.length);
        assertEquals(5, config.nStatModEntries);
        for (int i = 0; i < 5; i++) {
            assertNull(config.statModEntries[i]);
            config.setStatModEntry(i, null);
        }
    }

    /**
     * Zero is a legitimate count (C: mem_alloc(0)); any store is then out of range and throws.
     */
    @Test
    void statModEntriesZeroLength() {
        CharSheetConfig config = new CharSheetConfig();
        config.initStatModEntries(0);
        assertEquals(0, config.statModEntries.length);
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> config.setStatModEntry(0, null));
    }

    /**
     * An index outside the array throws, on either side; the same store in C writes out of bounds.
     */
    @Test
    void setStatModEntryThrowsOutsideTheArray() {
        CharSheetConfig config = new CharSheetConfig();
        config.initStatModEntries(2);
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> config.setStatModEntry(2, null));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> config.setStatModEntry(-1, null));
    }

    /**
     * Each stat-modifier entry lands in the slot it was given, as C's
     * {@code stat_mod_entries[i] = ...} does.
     *
     * <p>Function setStatModEntryStoresEachEntryInItsSlot coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void setStatModEntryStoresEachEntryInItsSlot() {
        CharSheetConfig config = new CharSheetConfig();
        UIEntry first = entry("first");
        UIEntry second = entry("second");
        config.initStatModEntries(3);

        config.setStatModEntry(0, first);
        config.setStatModEntry(1, second);

        assertSame(first, config.statModEntries[0]);
        assertSame(second, config.statModEntries[1]);
        assertNull(config.statModEntries[2]);
    }

    /**
     * C declares {@code res_regions[4]}, {@code resists_by_region[4]} and
     * {@code n_resist_by_region[4]}, so 0 to 3 are the only regions there are.
     *
     * <p>Function onlyFourRegionsExist coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void onlyFourRegionsExist() {
        CharSheetConfig config = new CharSheetConfig();
        CharSheetResist resist = new CharSheetResist(null);
        for (int index : new int[]{-1, 4}) {
            assertThrows(ArrayIndexOutOfBoundsException.class, () -> config.getResRegion(index));
            assertThrows(ArrayIndexOutOfBoundsException.class, () -> config.getResistsByRegion(index, 0));
            assertThrows(ArrayIndexOutOfBoundsException.class,
                    () -> config.setResistsByRegion(index, 0, resist));
            assertThrows(ArrayIndexOutOfBoundsException.class, () -> config.getNResistsByRegion(index));
            assertThrows(ArrayIndexOutOfBoundsException.class, () -> config.setNResistsByRegion(index, 1));
        }
    }

    /**
     * C writes straight into {@code cached_config->res_regions[i]}, so what is set on the region
     * handed out must still be there the next time it is asked for.
     *
     * <p>Function getResRegionHandsOutTheRegionItself coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void getResRegionHandsOutTheRegionItself() {
        CharSheetConfig config = new CharSheetConfig();
        OutputRegion region = config.getResRegion(3);
        region.setPageRows(15);

        assertSame(region, config.getResRegion(3));
        assertEquals(15, config.getResRegion(3).getPageRows());
    }

    /**
     * C stores {@code n_stat_mod_entries} and allocates {@code stat_mod_entries} in separate
     * statements, so setting the count allocates nothing.
     *
     * <p>Function setNStatModEntriesDoesNotAllocate coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void setNStatModEntriesDoesNotAllocate() {
        CharSheetConfig config = new CharSheetConfig();
        config.setNStatModEntries(5);

        assertEquals(5, config.nStatModEntries);
        assertNull(config.statModEntries);
    }

    /**
     * A count is never negative in C; if one were, {@code mem_alloc} would be asked for a huge
     * block and quit. Java throws.
     *
     * <p>Function initStatModEntriesRejectsANegativeCount coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void initStatModEntriesRejectsANegativeCount() {
        CharSheetConfig config = new CharSheetConfig();
        assertThrows(NegativeArraySizeException.class, () -> config.initStatModEntries(-1));
    }

    /**
     * Builds a UI entry with only its name and label filled in.
     *
     * <p>Function entry coded on 270102, commented in full on 270102.
     *
     * @param name the entry's name, used for its label too
     * @return the entry
     */
    private UIEntry entry(String name) {
        return new UIEntry(name, null, null, null, null, null, List.of(), 0, null, null,
                "desc", name, null, null);
    }

    /**
     * Storing before allocation is a caller error and throws, rather than being silently skipped.
     */
    @Test
    void setStatModEntryBeforeInitThrows() {
        CharSheetConfig config = new CharSheetConfig();
        assertThrows(NullPointerException.class, () -> config.setStatModEntry(0, null));
    }

    /**
     * Re-initializing discards the previous array.
     */
    @Test
    void initStatModEntriesReplacesArray() {
        CharSheetConfig config = new CharSheetConfig();
        config.initStatModEntries(3);
        var first = config.statModEntries;
        config.initStatModEntries(5);
        assertNotSame(first, config.statModEntries);
        assertEquals(5, config.statModEntries.length);
    }

    /**
     * Two configurations never share state.
     */
    @Test
    void instancesDoNotShareState() {
        CharSheetConfig one = new CharSheetConfig();
        CharSheetConfig two = new CharSheetConfig();
        one.setResistsByRegion(0, 0, new CharSheetResist(null));
        one.getResRegion(0).setCol(9);
        one.setResCols(19);
        assertNull(two.getResistsByRegion(0, 0));
        assertEquals(0, two.getResRegion(0).getCol());
        assertEquals(0, two.getResCols());
    }
}
