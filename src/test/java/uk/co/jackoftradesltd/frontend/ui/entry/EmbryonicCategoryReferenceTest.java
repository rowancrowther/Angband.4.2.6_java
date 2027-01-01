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

package uk.co.jackoftradesltd.frontend.ui.entry;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.ui.entry.assembler.helperfunctions.UIEntryPriorityScheme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link EmbryonicCategoryReference}, checked against C's
 * {@code struct embryonic_category_reference} ({@code ui-entry.c}: {@code name},
 * {@code psource_index}, {@code priority}, {@code priority_set}) and the sorted-by-name invariant
 * {@code insert_embryo_category} ({@code ui-entry.c}) maintains over an entry's
 * in-progress category list via binary search.
 *
 * <p>Class EmbryonicCategoryReferenceTest coded before 270101, commented in full on 270101.
 * Cases for schemes, shared categories and name-only ordering added on 270101.
 *
 * @author Rowan Crowther
 */
class EmbryonicCategoryReferenceTest {

    private static EmbryonicCategoryReference withCategoryName(String name) {
        return new EmbryonicCategoryReference(
                new UIEntryCategory(name, 0, false), UIEntryPriorityScheme.PRIORITY_SCHEME_NONE);
    }

    // ---- constructor, priority set: the values parse_entry_priority (ui-entry.c) leaves behind for -
    // ---- a scheme (psource_index set, priority 0) and for a literal number (psource_index 0) --------

    @Test
    void constructorStoresASchemeDerivedPriorityVerbatim() {
        UIEntryCategory category = new UIEntryCategory("stat_modifiers", 0, true);

        EmbryonicCategoryReference ref = new EmbryonicCategoryReference(
                category, UIEntryPriorityScheme.PRIORITY_SCHEME_NEGATIVE_INDEX);

        assertSame(category, ref.getCategory());
        assertEquals(UIEntryPriorityScheme.PRIORITY_SCHEME_NEGATIVE_INDEX, ref.getPriorityScheme());
        assertEquals(0, ref.getPriority());
        assertTrue(ref.isPrioritySet());
    }

    @Test
    void constructorStoresALiteralPriorityWithNoScheme() {
        UIEntryCategory category = new UIEntryCategory("CHAR_SCREEN1", 3, true);

        EmbryonicCategoryReference ref = new EmbryonicCategoryReference(
                category, UIEntryPriorityScheme.PRIORITY_SCHEME_NONE);

        assertEquals(UIEntryPriorityScheme.PRIORITY_SCHEME_NONE, ref.getPriorityScheme());
        assertEquals(3, ref.getPriority());
        assertTrue(ref.isPrioritySet());
    }

    // ---- constructor, priority unset: mirrors insert_embryo_category's call from --------------------
    // ---- parse_entry_category (ui-entry.c), which always passes priority_set=false ------------------

    @Test
    void constructorStoresAnUnsetPriorityAsPassedRatherThanNormalizingItToZero() {
        UIEntryCategory category = new UIEntryCategory("resistances", 7, false);

        EmbryonicCategoryReference ref = new EmbryonicCategoryReference(
                category, UIEntryPriorityScheme.PRIORITY_SCHEME_NONE);

        assertFalse(ref.isPrioritySet());
        // C's insert_embryo_category stores the priority it is given even when the flag is false.
        // Zeroing an unset priority is parameterize_category_list's job, later on.
        assertEquals(7, ref.getPriority());
    }

    // ---- setters: the priority and flag are held here and in the category, where C has one of each, -
    // ---- so every setter here must leave the two in step --------------------------------------------

    @Test
    void setPriorityWritesToTheCategoryTooAndLeavesTheFlagAlone() {
        EmbryonicCategoryReference ref = withCategoryName("abilities");

        ref.setPriority(3);

        assertEquals(3, ref.getPriority());
        assertEquals(3, ref.getCategory().getPriority());
        assertFalse(ref.isPrioritySet());
        assertFalse(ref.getCategory().isPrioritySet());
    }

    @Test
    void setPrioritySetWritesToTheCategoryToo() {
        EmbryonicCategoryReference ref = withCategoryName("abilities");

        ref.setPrioritySet(true);

        assertTrue(ref.isPrioritySet());
        assertTrue(ref.getCategory().isPrioritySet());
    }

    @Test
    void setCategoryTakesThePriorityAndFlagFromTheNewCategoryAndLeavesItUnchanged() {
        EmbryonicCategoryReference ref = withCategoryName("abilities");
        UIEntryCategory replacement = new UIEntryCategory("hindrances", 3, true);

        ref.setCategory(replacement);

        assertSame(replacement, ref.getCategory());
        assertEquals(3, ref.getPriority());
        assertTrue(ref.isPrioritySet());
        assertEquals(3, replacement.getPriority());
        assertTrue(replacement.isPrioritySet());
    }

    // ---- a scheme on an unset category: parse_entry_category (ui-entry.c) passes the record's -------
    // ---- current psource_index with priority_set false, so both must be held ------------------------

    @Test
    void constructorHoldsASchemeOnAnUnsetCategory() {
        UIEntryCategory category = new UIEntryCategory("resistances", 2, false);

        EmbryonicCategoryReference ref = new EmbryonicCategoryReference(
                category, UIEntryPriorityScheme.PRIORITY_SCHEME_INDEX);

        assertEquals(UIEntryPriorityScheme.PRIORITY_SCHEME_INDEX, ref.getPriorityScheme());
        assertEquals(2, ref.getPriority());
        assertFalse(ref.isPrioritySet());
    }

    // ---- parse_entry_priority (ui-entry.c) on a new record: writes psource_index, priority and ------
    // ---- priority_set together; a scheme leaves priority 0, a number leaves psource_index 0 ---------

    @Test
    void aSchemePriorityLineLeavesTheSchemeWithPriorityZeroAndTheFlagSet() {
        EmbryonicCategoryReference ref = new EmbryonicCategoryReference(
                new UIEntryCategory("modifiers", 5, false), UIEntryPriorityScheme.PRIORITY_SCHEME_NONE);

        ref.setPriorityScheme(UIEntryPriorityScheme.PRIORITY_SCHEME_NEGATIVE_INDEX);
        ref.setPriority(0);
        ref.setPrioritySet(true);

        assertEquals(UIEntryPriorityScheme.PRIORITY_SCHEME_NEGATIVE_INDEX, ref.getPriorityScheme());
        assertEquals(0, ref.getPriority());
        assertTrue(ref.isPrioritySet());
        assertEquals(0, ref.getCategory().getPriority());
        assertTrue(ref.getCategory().isPrioritySet());
    }

    @Test
    void aLiteralPriorityLineReplacesAnEarlierScheme() {
        EmbryonicCategoryReference ref = new EmbryonicCategoryReference(
                new UIEntryCategory("modifiers", 0, true), UIEntryPriorityScheme.PRIORITY_SCHEME_INDEX);

        ref.setPriorityScheme(UIEntryPriorityScheme.PRIORITY_SCHEME_NONE);
        ref.setPriority(-4);

        assertEquals(UIEntryPriorityScheme.PRIORITY_SCHEME_NONE, ref.getPriorityScheme());
        assertEquals(-4, ref.getPriority());
        assertTrue(ref.isPrioritySet());
    }

    // ---- the category object is shared, so the entry holding it sees a later priority: line ---------

    @Test
    void aSetterIsSeenByAnotherHolderOfTheSameCategory() {
        UIEntryCategory category = new UIEntryCategory("abilities", 0, false);
        EmbryonicCategoryReference ref = new EmbryonicCategoryReference(
                category, UIEntryPriorityScheme.PRIORITY_SCHEME_NONE);

        ref.setPriority(9);
        ref.setPrioritySet(true);

        assertEquals(9, category.getPriority());
        assertTrue(category.isPrioritySet());
    }

    @Test
    void setCategoryLeavesTheSchemeAlone() {
        EmbryonicCategoryReference ref = new EmbryonicCategoryReference(
                new UIEntryCategory("abilities", 0, false), UIEntryPriorityScheme.PRIORITY_SCHEME_INDEX);

        ref.setCategory(new UIEntryCategory("hindrances", 3, true));

        assertEquals(UIEntryPriorityScheme.PRIORITY_SCHEME_INDEX, ref.getPriorityScheme());
    }

    // ---- strcmp (ui-entry.c) is case sensitive and looks at the name alone --------------------------

    @Test
    void compareToTreatsNamesDifferingOnlyInCaseAsDifferent() {
        assertTrue(withCategoryName("Abilities").compareTo(withCategoryName("abilities")) < 0);
    }

    @Test
    void compareToIgnoresPriorityFlagAndScheme() {
        EmbryonicCategoryReference a = new EmbryonicCategoryReference(
                new UIEntryCategory("modifiers", 1, false), UIEntryPriorityScheme.PRIORITY_SCHEME_NONE);
        EmbryonicCategoryReference b = new EmbryonicCategoryReference(
                new UIEntryCategory("modifiers", 8, true), UIEntryPriorityScheme.PRIORITY_SCHEME_INDEX);

        assertEquals(0, a.compareTo(b));
    }

    // ---- compareTo: the sorted-by-category-name order that insert_embryo_category and the binary ----
    // ---- search in search_embryo_categories (ui-entry.c) rely on ------------------------------------

    @Test
    void compareToOrdersByCategoryNameAscending() {
        EmbryonicCategoryReference a = withCategoryName("abilities");
        EmbryonicCategoryReference b = withCategoryName("hindrances");

        assertTrue(a.compareTo(b) < 0);
        assertTrue(b.compareTo(a) > 0);
    }

    @Test
    void compareToReportsEqualCategoryNamesAsZero() {
        EmbryonicCategoryReference a = withCategoryName("modifiers");
        EmbryonicCategoryReference b = withCategoryName("modifiers");

        assertEquals(0, a.compareTo(b));
    }

    @Test
    void sortingByThisOrderReproducesTheArrayInvariantInsertEmbryoCategoryMaintains() {
        List<EmbryonicCategoryReference> refs = new ArrayList<>(List.of(
                withCategoryName("resistances"), withCategoryName("CHAR_SCREEN1"),
                withCategoryName("EQUIPCMP_SCREEN"), withCategoryName("abilities")));

        Collections.sort(refs);

        List<String> names = refs.stream().map(r -> r.getCategory().getName()).toList();
        assertEquals(List.of("CHAR_SCREEN1", "EQUIPCMP_SCREEN", "abilities", "resistances"), names);
    }
}
