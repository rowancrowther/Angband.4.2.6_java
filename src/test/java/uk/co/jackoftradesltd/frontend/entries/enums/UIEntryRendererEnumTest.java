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

package uk.co.jackoftradesltd.frontend.entries.enums;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Unit tests for {@link UIEntryRendererEnum}, checked against the
 * {@code UI_ENTRY_RENDERER} table entries in C's
 * {@code src/list-ui-entry-renderers.h}, not against the Java source, so a
 * transcription error in the enum's packed colour/symbol strings would still
 * be visible here.
 *
 * <p>Class UIEntryRendererEnumTest coded before 270102, updated on 270102 to read the combiner
 * column through {@link UIEntryRendererEnum#getDefaultCombiner()} instead of by reflection.
 *
 * @author Rowan Crowther
 */
class UIEntryRendererEnumTest {

    // ---- COMPACT_RESIST_RENDERER_WITH_COMBINED_AUX: list-ui-entry-renderers.h --------------

    @Test
    void compactResistRendererMatchesTheCTableRow() {
        UIEntryRendererEnum r = UIEntryRendererEnum.UI_ENTRY_RENDERER_COMPACT_RESIST_RENDERER_WITH_COMBINED_AUX;

        assertEquals("wwwwwwGGGrrGGGwGrGwwrwWWWWWWGGGrrGGGWGrGWWrW", r.getDefaultColours());
        assertEquals("swBrgwBrwBwBr", r.getDefaultLabelColours());
        assertEquals("?..+-*!^.=.%%%~!=%~+=~", r.getDefaultSymbols());
        assertEquals(0, r.getDefaultDigits());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, r.getDefaultEntrySign());
    }

    // ---- COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX: list-ui-entry-renderers.h ----------------

    @Test
    void compactFlagRendererMatchesTheCTableRow() {
        UIEntryRendererEnum r = UIEntryRendererEnum.UI_ENTRY_RENDERER_COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX;

        assertEquals("wwwwGWWWWG", r.getDefaultColours());
        assertEquals("swBw", r.getDefaultLabelColours());
        assertEquals("?..+!", r.getDefaultSymbols());
        assertEquals(0, r.getDefaultDigits());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, r.getDefaultEntrySign());
    }

    // ---- COMPACT_FLAG_WITH_CANCEL_RENDERER_WITH_COMBINED_AUX ------------------------------

    @Test
    void compactFlagWithCancelRendererMatchesTheCTableRow() {
        UIEntryRendererEnum r = UIEntryRendererEnum.UI_ENTRY_RENDERER_COMPACT_FLAG_WITH_CANCEL_RENDERER_WITH_COMBINED_AUX;

        assertEquals("wwwwwGwwGGwWWWWWGWWGGW", r.getDefaultColours());
        assertEquals("swwwwBw", r.getDefaultLabelColours());
        assertEquals("?..+-!+-=.-", r.getDefaultSymbols());
        assertEquals(0, r.getDefaultDigits());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, r.getDefaultEntrySign());
    }

    // ---- NUMERIC_AS_SIGN_RENDERER_WITH_COMBINED_AUX ---------------------------------------

    @Test
    void numericAsSignRendererMatchesTheCTableRow() {
        UIEntryRendererEnum r = UIEntryRendererEnum.UI_ENTRY_RENDERER_NUMERIC_AS_SIGN_RENDERER_WITH_COMBINED_AUX;

        assertEquals("wwwGowGowGoWWWGoWGoWGo", r.getDefaultColours());
        assertEquals("swwwBBBrrr", r.getDefaultLabelColours());
        assertEquals("?....+!+--=", r.getDefaultSymbols());
        assertEquals(0, r.getDefaultDigits());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, r.getDefaultEntrySign());
    }

    // ---- NUMERIC_RENDERER_WITH_COMBINED_AUX (1-digit boundary) ----------------------------

    @Test
    void numericRendererMatchesTheCTableRow() {
        UIEntryRendererEnum r = UIEntryRendererEnum.UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_COMBINED_AUX;

        assertEquals("wwwboBbPrRowwwboBbPrRo", r.getDefaultColours());
        assertEquals("swwwBBBrrr", r.getDefaultLabelColours());
        assertEquals("?0000+-", r.getDefaultSymbols());
        assertEquals(1, r.getDefaultDigits());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, r.getDefaultEntrySign());
    }

    // ---- NUMERIC_RENDERER_WITH_BOOL_AUX (1-digit boundary) --------------------------------

    @Test
    void numericRendererWithBoolAuxMatchesTheCTableRow() {
        UIEntryRendererEnum r = UIEntryRendererEnum.UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_BOOL_AUX;

        assertEquals("wdsgGgrRwdsgGgrR", r.getDefaultColours());
        assertEquals("wwwwwww", r.getDefaultLabelColours());
        assertEquals("? .s*=", r.getDefaultSymbols());
        assertEquals(1, r.getDefaultDigits());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, r.getDefaultEntrySign());
    }

    // ---- UI_ENTRY_RENDERER_NONE: Java-only sentinel for C's NULL backend ---------------------------
    // C's list-ui-entry-renderers.h has no row for this; it stands for the NULL backend that C's
    // struct renderer_info keeps when the data file gives no code: line.

    @Test
    void noneSentinelCarriesEmptyTables() {
        UIEntryRendererEnum r = UIEntryRendererEnum.UI_ENTRY_RENDERER_NONE;

        assertEquals("", r.getDefaultColours());
        assertEquals("", r.getDefaultLabelColours());
        assertEquals("", r.getDefaultSymbols());
        assertEquals(0, r.getDefaultDigits());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, r.getDefaultEntrySign());
    }

    // ---- Count: C's six table rows plus the NONE sentinel ------------------------------------------

    @Test
    void allSevenConstantsExist() {
        assertEquals(7, UIEntryRendererEnum.values().length);
    }

    // ---- Row order: C's backends[] index is the table row, 1-based once index 0 means "none" -------

    @Test
    void constantsFollowTheCTableRowOrderAfterTheNoneSentinel() {
        List<String> cRowOrder = List.of(
                "COMPACT_RESIST_RENDERER_WITH_COMBINED_AUX",
                "COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX",
                "COMPACT_FLAG_WITH_CANCEL_RENDERER_WITH_COMBINED_AUX",
                "NUMERIC_AS_SIGN_RENDERER_WITH_COMBINED_AUX",
                "NUMERIC_RENDERER_WITH_COMBINED_AUX",
                "NUMERIC_RENDERER_WITH_BOOL_AUX");

        assertEquals(0, UIEntryRendererEnum.UI_ENTRY_RENDERER_NONE.ordinal());
        for (int i = 0; i < cRowOrder.size(); i++) {
            UIEntryRendererEnum r = UIEntryRendererEnum.valueOf("UI_ENTRY_RENDERER_" + cRowOrder.get(i));
            assertEquals(i + 1, r.ordinal(), cRowOrder.get(i));
        }
    }

    // ---- getDefaultEntrySign: finish_parse_ui_entry_renderer's sign fallback; every C row is NO_SIGN -----------

    @Test
    void everyConstantDefaultsToNoSign() {
        for (UIEntryRendererEnum r : UIEntryRendererEnum.values()) {
            assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, r.getDefaultEntrySign(), r.name());
        }
    }

    // ---- Packed tables: augment_colors/augment_symbols pad from these, so no C row is empty ---------

    @Test
    void everyCRowHasNonEmptyTables() {
        for (UIEntryRendererEnum r : UIEntryRendererEnum.values()) {
            if (r == UIEntryRendererEnum.UI_ENTRY_RENDERER_NONE) {
                continue;
            }
            assertFalse(r.getDefaultColours().isEmpty(), r.name());
            assertFalse(r.getDefaultLabelColours().isEmpty(), r.name());
            assertFalse(r.getDefaultSymbols().isEmpty(), r.name());
        }
    }

    // ---- default_combiner_name column, in C row order ----------------------------------------------

    @Test
    void defaultCombinersMatchTheCTable() {
        List<CombinerName> cColumn = List.of(
                CombinerName.RESIST_0,
                CombinerName.LOGICAL_OR,
                CombinerName.LOGICAL_OR_WITH_CANCEL,
                CombinerName.ADD,
                CombinerName.ADD,
                CombinerName.ADD);

        for (int i = 0; i < cColumn.size(); i++) {
            UIEntryRendererEnum r = UIEntryRendererEnum.values()[i + 1];
            assertEquals(cColumn.get(i), r.getDefaultCombiner(), r.name());
        }
    }

    @Test
    void theNoneSentinelHasNoCombiner() {
        // C: a renderer with no backend keeps combiner_index 0, which names no combiner.
        assertEquals(CombinerName.NONE, UIEntryRendererEnum.UI_ENTRY_RENDERER_NONE.getDefaultCombiner());
    }
}
