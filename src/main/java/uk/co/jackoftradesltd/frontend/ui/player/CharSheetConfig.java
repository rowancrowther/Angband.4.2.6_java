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

import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.output.OutputRegion;

import java.util.HashMap;
import java.util.Map;

/**
 * Cached layout for the character sheet's resistance panel and stat-modifier rows — the Java form
 * of C's {@code struct char_sheet_config} ({@code [C] ui-player.c}). C's comment gives the reason
 * for the cache: the resistance panel "is no longer hardwired". The stat-modifier entries are kept
 * here too, for C's {@code display_player_sust_info}.
 *
 * <p>This is a plain data holder with no behaviour of its own; the layout arithmetic (column
 * offsets, row capping, entry counting) lives in {@code UIPlayer.configureCharSheet()}. C's
 * {@code release_char_sheet_config()} has no counterpart here: the arrays are garbage-collected
 * along with the object.
 *
 * <p>Built once per {@code UIPlayer.configureCharSheet()} call and held by that class's own
 * cache field, reused across draws until that layout is found stale. Every field here is set by
 * that one method; none is mutated anywhere else, and the only reader outside it is
 * {@code UIPlayer.haveValidCharSheetConfig()}.
 *
 * <p>C also reads the struct in {@code display_resistance_panel},
 * {@code display_player_sust_info} and {@code write_character_dump} ({@code [C] ui-player.c}).
 * A port of any of these outside this package will need getters for {@link #statModEntries} and
 * {@link #nStatModEntries}, which have none.
 *
 * <p>Class CharSheetConfig coded on 260925, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class CharSheetConfig {
    /**
     * The player's stat-modifier UI entries — the Java form of C's {@code stat_mod_entries}
     * ({@code [C] ui-player.c}, {@code struct char_sheet_config}). Null until
     * {@link #initStatModEntries(int)} allocates it, then filled one slot at a time by
     * {@link #setStatModEntry(int, UIEntry)}. The cap at {@code ChannelRegistry.STAT_MAX}
     * (C's {@code STAT_MAX}, linked to the hardcoded stats display) is applied by the caller
     * before allocation, not by this class. With no matching entries the array is empty, where
     * C's {@code mem_alloc} of zero bytes returns a null pointer.
     *
     * <p>Field statModEntries coded on 260925, renamed on 270102, commented in full on 270102.
     */
    UIEntry[] statModEntries;

    /**
     * The position and size of the four resistance-panel regions, one per category
     * ({@code "resistances"}, {@code "abilities"}, {@code "hindrances"}, {@code "modifiers"}) —
     * the Java form of C's {@code res_regions[4]} ({@code [C] ui-player.c},
     * {@code struct char_sheet_config}). The constructor fills every slot with a zero-valued
     * {@link OutputRegion} so there is a real object to set the column, row, width and page rows on;
     * C needs no such step, since {@code res_regions} holds the structs themselves rather than
     * pointers to them.
     *
     * <p>In C only the column and row are read back; the width and page rows are set and never read
     * in {@code ui-player.c}.
     *
     * <p>Field resRegions coded on 260925, commented in full on 270102.
     */
    OutputRegion[] resRegions = new OutputRegion[4];

    /**
     * The resistance entries within each of the four regions, indexed by region (0-3) and then keyed
     * by the entry's position within that region — the Java form of C's {@code resists_by_region[4]}
     * ({@code [C] ui-player.c}, {@code struct char_sheet_config}), an array of four pointers, each to
     * a separately {@code mem_alloc}'d array of {@code n_resist_by_region[i]} structs. A {@link Map}
     * per region stands in for that C array, whose length is only known once the matching
     * {@link UIEntry}s have been counted.
     *
     * <p>A position that has not been stored reads back as {@code null}. In C a position at or past
     * the count is beyond the end of the array, and a region with no entries has a null pointer.
     *
     * <p>Field resistsByRegion coded on 260925, commented in full on 270102.
     */
    @SuppressWarnings("unchecked")
    Map<Integer, CharSheetResist>[] resistsByRegion = new HashMap[]{new HashMap<Integer, CharSheetResist>(),
            new HashMap<Integer, CharSheetResist>(), new HashMap<Integer, CharSheetResist>(),
            new HashMap<Integer, CharSheetResist>()};

    /**
     * How many resistance entries fall in each of the four regions — the Java form of C's
     * {@code n_resist_by_region[4]} ({@code [C] ui-player.c}, {@code struct char_sheet_config}).
     * This is the count after C's row-capping step, so it can be smaller than the number of
     * matching {@link UIEntry}s; it is the bound for iterating {@link #resistsByRegion}.
     *
     * <p>Field nResistsByRegion coded on 260925, commented in full on 270102.
     */
    int[] nResistsByRegion = new int[4];

    /**
     * How many stat-modifier entries {@link #statModEntries} holds — the Java form of C's
     * {@code n_stat_mod_entries} ({@code [C] ui-player.c}, {@code struct char_sheet_config}).
     * Kept as a separate field, as in C. It has its own setter, and
     * {@code UIPlayer.configureCharSheet()} gives it the same value as the array's length.
     *
     * <p>Field nStatModEntries coded on 260925, commented in full on 270102.
     */
    int nStatModEntries;

    /**
     * The resistance panel's column count per region: {@link #resNLabel} plus one plus the
     * player's current body-part count — the Java form of C's {@code res_cols}
     * ({@code [C] ui-player.c}, {@code struct char_sheet_config} and function
     * {@code configure_char_sheet}). The plus one is the player's own column: C's
     * {@code display_resistance_panel} draws one column per body slot, then one more for the player
     * under the {@code @} heading. C's {@code have_valid_char_sheet_config} works the sum out again
     * and compares it with this value, to detect a stale layout after a body-shape change.
     *
     * <p>Field resCols coded on 260925, commented in full on 270102.
     */
    int resCols;

    /**
     * The largest of the four regions' resistance entry counts — the Java form of C's
     * {@code res_rows} ({@code [C] ui-player.c}, {@code struct char_sheet_config}). Every region's
     * {@link OutputRegion#getPageRows()} is then set to {@code resRows + 2}, once all four have been
     * measured.
     *
     * <p>Field resRows coded on 260925, commented in full on 270102.
     */
    int resRows;

    /**
     * The width of a row heading in the resistance panel, set to {@code 6}: five characters of label
     * and the colon. The Java form of C's {@code res_nlabel} ({@code [C] ui-player.c},
     * {@code struct char_sheet_config}). C also uses it as the offset from a region's column to the
     * first per-slot symbol.
     *
     * <p>Field resNLabel coded on 260925, commented in full on 270102.
     */
    int resNLabel;

    /**
     * Builds an empty configuration: all four {@link #resRegions} slots hold a zero-valued
     * {@link OutputRegion}, made here, and all four {@link #resistsByRegion} slots hold an empty map,
     * made by that field's initializer.
     *
     * <p>C needs no equivalent step, since its {@code res_regions} array is embedded by value and
     * {@code configure_char_sheet} points each {@code resists_by_region} slot at its own
     * {@code mem_alloc}'d array. The scalar fields start at zero; C's {@code mem_alloc} leaves them,
     * and those pointers, uninitialized, but {@code configure_char_sheet} assigns every one before
     * use, so the difference is invisible.
     *
     * <p>Constructor CharSheetConfig coded on 260925, updated on 270102, commented in full on
     * 270102.
     */
    public CharSheetConfig() {
        for (int index = 0; index < 4; index++) {
            resRegions[index] = new OutputRegion(0, 0, 0, 0);
        }
    }

    /**
     * Reads one resistance entry back out of a region — the Java form of C's
     * {@code config->resists_by_region[index][position]}. Callers should stay below
     * {@link #getNResistsByRegion(int)} for that region.
     *
     * <p>Method getResistsByRegion coded on 260925, commented in full on 270102.
     *
     * @param index    the region index, 0-3
     * @param position the entry's position within that region
     * @return the resist entry stored at that position, or {@code null} if none has been stored
     * there
     * @throws ArrayIndexOutOfBoundsException if {@code index} is not 0-3
     */
    public CharSheetResist getResistsByRegion(int index, int position) {
        return resistsByRegion[index].getOrDefault(position, null);
    }

    /**
     * Stores one resistance entry into a region — the Java form of assigning to
     * {@code config->resists_by_region[index][position]}. Unlike a C array, the map has no
     * fixed capacity, so the position is not checked against {@link #nResistsByRegion}; an existing
     * entry at the same position is replaced.
     *
     * <p>Method setResistsByRegion coded on 260925, commented in full on 270102.
     *
     * @param index    the region index, 0-3
     * @param position the entry's position within that region
     * @param value    the resist entry to store
     * @throws ArrayIndexOutOfBoundsException if {@code index} is not 0-3
     */
    public void setResistsByRegion(int index, int position, CharSheetResist value) {
        this.resistsByRegion[index].put(position, value);
    }

    /**
     * Reads {@link #resCols}, the resistance panel's column count per region.
     *
     * <p>Method getResCols coded on 260925, commented in full on 270102.
     *
     * @return the resistance panel's column count per region
     */
    public int getResCols() {
        return resCols;
    }

    /**
     * Sets {@link #resCols}. The caller is expected to pass {@link #getResNLabel()} plus one
     * plus the player's body-part count, as C does.
     *
     * <p>Method setResCols coded on 260925, commented in full on 270102.
     *
     * @param i the resistance panel's column count per region
     */
    public void setResCols(int i) {
        this.resCols = i;
    }

    /**
     * Reads {@link #resRows}, the running maximum of per-region entry counts.
     *
     * <p>Method getResRows coded on 260925, commented in full on 270102.
     *
     * @return the tallest per-region resistance entry count seen across all four regions
     */
    public int getResRows() {
        return resRows;
    }

    /**
     * Sets {@link #resRows}. The caller resets it to zero before measuring the regions and
     * raises it whenever a region's count exceeds it.
     *
     * <p>Method setResRows coded on 260925, commented in full on 270102.
     *
     * @param i the tallest per-region resistance entry count seen so far
     */
    public void setResRows(int i) {
        this.resRows = i;
    }

    /**
     * Reads {@link #resNLabel}, the label width used both for the column arithmetic and for
     * building each entry's label.
     *
     * <p>Method getResNLabel coded on 260925, commented in full on 270102.
     *
     * @return the resistance panel's label width in characters
     */
    public int getResNLabel() {
        return resNLabel;
    }

    /**
     * Sets {@link #nStatModEntries}. This does not resize {@link #statModEntries}; call
     * {@link #initStatModEntries(int)} with the same count for that.
     *
     * <p>Method setNStatModEntries coded on 260925, commented in full on 270102.
     *
     * @param num how many stat-modifier entries {@link #statModEntries} holds
     */
    public void setNStatModEntries(int num) {
        nStatModEntries = num;
    }

    /**
     * Allocates {@link #statModEntries} to hold {@code num} entries, all initially null — the
     * Java form of C's {@code mem_alloc(n * sizeof(*cached_config->stat_mod_entries))}
     * ({@code [C] ui-player.c}, function {@code configure_char_sheet}). Any previous array is
     * discarded.
     *
     * <p>Method initStatModEntries coded on 260925, commented in full on 270102.
     *
     * @param num how many stat-modifier entries to make room for
     * @throws NegativeArraySizeException if {@code num} is negative
     */
    public void initStatModEntries(int num) {
        statModEntries = new UIEntry[num];
    }

    /**
     * Stores a stat-modifier entry into {@link #statModEntries} — the Java form of C's
     * {@code cached_config->stat_mod_entries[i] = ...} ({@code [C] ui-player.c}, function
     * {@code configure_char_sheet}). An index outside the array throws, where the same C store would
     * write out of bounds. Must be called after {@link #initStatModEntries(int)}, or the array is
     * null and this throws.
     *
     * <p>Method setStatModEntry coded on 260925, updated on 270102, commented in full on
     * 270102.
     *
     * @param index the slot to fill, within the bounds set by {@link #initStatModEntries(int)}
     * @param entry the stat-modifier entry to store there
     * @throws ArrayIndexOutOfBoundsException if {@code index} is outside the array
     * @throws NullPointerException           if the array has not been allocated
     */
    public void setStatModEntry(int index, UIEntry entry) {
        statModEntries[index] = entry;
    }

    /**
     * Sets {@link #resNLabel}. {@code UIPlayer.configureCharSheet()} passes {@code 6}, the value C's
     * {@code configure_char_sheet} assigns.
     *
     * <p>Method setResNLabel coded on 260925, renamed on 270102, commented in full on 270102.
     *
     * @param i the resistance panel's label width in characters
     */
    public void setResNLabel(int i) {
        this.resNLabel = i;
    }

    /**
     * Returns the live {@link OutputRegion} for one category, not a copy, so the caller can go on to
     * set its column, row, width and page rows in place — the Java form of taking
     * {@code &config->res_regions[index]}.
     *
     * <p>Method getResRegion coded on 260925, commented in full on 270102.
     *
     * @param index the region index, 0-3
     * @return that region's position and size
     * @throws ArrayIndexOutOfBoundsException if {@code index} is not 0-3
     */
    public OutputRegion getResRegion(int index) {
        return resRegions[index];
    }

    /**
     * Reads one element of {@link #nResistsByRegion}.
     *
     * <p>Method getNResistsByRegion coded on 260925, renamed on 270102, commented in full on
     * 270102.
     *
     * @param index the region index, 0-3
     * @return how many resistance entries fall in that region
     * @throws ArrayIndexOutOfBoundsException if {@code index} is not 0-3
     */
    public int getNResistsByRegion(int index) {
        return nResistsByRegion[index];
    }

    /**
     * Sets one element of {@link #nResistsByRegion}, the region's entry count after C's
     * row-capping step.
     *
     * <p>Method setNResistsByRegion coded on 260925, renamed on 270102, commented in full on
     * 270102.
     *
     * @param index the region index, 0-3
     * @param value how many resistance entries fall in that region
     * @throws ArrayIndexOutOfBoundsException if {@code index} is not 0-3
     */
    public void setNResistsByRegion(int index, int value) {
        this.nResistsByRegion[index] = value;
    }
}
