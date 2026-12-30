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

package uk.co.jackoftradesltd.frontend.entries;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.StatElemType;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link UIEntryIterator}, checked against C's
 * {@code struct ui_entry_iterator} and its free functions
 * {@code count_ui_entry_iterator} and {@code advance_ui_entry_iterator}, all in {@code ui-entry.c}.
 *
 * <p>Expected values are derived from the C reference implementation directly:
 * {@code advance_ui_entry_iterator} reads {@code entries[i]} then increments
 * {@code i} (so the first call returns index 0, not index 1), and
 * {@code count_ui_entry_iterator} returns {@code n - i}, the count remaining
 * rather than the original total.
 *
 * @author Rowan Crowther
 */
class UIEntryIteratorTest {

    private static UIEntry entry(String name) {
        return new UIEntry(name, null, ElementEnum.ELEM_ACID, StatElemType.ELEMENT,
                null, CombinerName.ADD, List.of(), 5, null, new Flag<>(ChannelEntryFlag.class),
                "some description", "Label", "Lbl5", "L2");
    }

    private static List<UIEntry> entries(String... names) {
        List<UIEntry> list = new ArrayList<>();
        for (String name : names) {
            list.add(entry(name));
        }
        return list;
    }

    // ---- advance(): read-then-increment, matching advance_ui_entry_iterator ------------------

    @Test
    void advanceReturnsEntriesInOrderStartingAtIndexZero() {
        List<UIEntry> list = entries("a", "b", "c");
        UIEntryIterator it = new UIEntryIterator(list);

        assertEquals("a", it.advance().getName());
        assertEquals("b", it.advance().getName());
        assertEquals("c", it.advance().getName());
    }

    @Test
    void advanceIncrementsIndexAfterReading() {
        UIEntryIterator it = new UIEntryIterator(entries("a", "b"));

        assertEquals(0, it.getIndex());
        it.advance();
        assertEquals(1, it.getIndex());
        it.advance();
        assertEquals(2, it.getIndex());
    }

    @Test
    void advancePastTheEndReturnsNullRatherThanThrowing() {
        UIEntryIterator it = new UIEntryIterator(entries("a"));

        it.advance();
        assertNull(it.advance());
    }

    @Test
    void advanceOnAnEmptyIteratorReturnsNullImmediately() {
        UIEntryIterator it = new UIEntryIterator(new ArrayList<>());

        assertNull(it.advance());
    }

    // ---- getNum(): n - i, matching count_ui_entry_iterator ------------------------------------

    @Test
    void getNumAtConstructionEqualsTheEntryCount() {
        UIEntryIterator it = new UIEntryIterator(entries("a", "b", "c"));

        assertEquals(3, it.getNum());
    }

    @Test
    void getNumFallsByOneWithEachAdvanceAndReachesZeroWhenExhausted() {
        UIEntryIterator it = new UIEntryIterator(entries("a", "b", "c"));

        assertEquals(3, it.getNum());
        it.advance();
        assertEquals(2, it.getNum());
        it.advance();
        assertEquals(1, it.getNum());
        it.advance();
        assertEquals(0, it.getNum());
    }

    @Test
    void getNumOnAnEmptyIteratorIsZero() {
        UIEntryIterator it = new UIEntryIterator(new ArrayList<>());

        assertEquals(0, it.getNum());
    }

    // ---- addEntry()/no-arg constructor: the build-up path used by UIEntryCode ----------------

    @Test
    void noArgConstructorStartsEmptyAndAddEntryAppendsInCallOrder() {
        UIEntryIterator it = new UIEntryIterator();

        assertEquals(0, it.getNum());

        it.addEntry(entry("a"));
        it.addEntry(entry("b"));

        assertEquals(2, it.getNum());
        assertEquals("a", it.advance().getName());
        assertEquals("b", it.advance().getName());
    }

    @Test
    void getEntriesReturnsTheBackingListInEnumerationOrder() {
        List<UIEntry> list = entries("a", "b");
        UIEntryIterator it = new UIEntryIterator(list);

        assertEquals(List.of("a", "b"), it.getEntries().stream().map(UIEntry::getName).toList());
    }

    // ---- the iterator holds entries as given; sorting belongs to the caller --------------------

    @Test
    void advanceReturnsTheSameInstancesInListOrderWithoutResorting() {
        List<UIEntry> list = entries("c", "a", "b");
        UIEntryIterator it = new UIEntryIterator(list);

        assertSame(list.get(0), it.advance());
        assertSame(list.get(1), it.advance());
        assertSame(list.get(2), it.advance());
    }

    @Test
    void sortingTheBackingListBeforeIterationSetsTheEnumerationOrder() {
        UIEntryIterator it = new UIEntryIterator();
        it.addEntry(entry("b"));
        it.addEntry(entry("a"));

        it.getEntries().sort((x, y) -> x.getName().compareTo(y.getName()));

        assertEquals("a", it.advance().getName());
        assertEquals("b", it.advance().getName());
    }

    @Test
    void advancingLeavesTheBackingListIntact() {
        UIEntryIterator it = new UIEntryIterator(entries("a", "b"));

        it.advance();

        assertEquals(2, it.getEntries().size());
        assertEquals(1, it.getNum());
    }

    // ---- over-advance: undefined in C, a guarded no-op here ------------------------------------

    @Test
    void repeatedAdvancePastTheEndLeavesTheCursorAndCountAlone() {
        UIEntryIterator it = new UIEntryIterator(entries("a"));
        it.advance();

        assertNull(it.advance());
        assertNull(it.advance());
        assertEquals(1, it.getIndex());
        assertEquals(0, it.getNum());
    }
}
