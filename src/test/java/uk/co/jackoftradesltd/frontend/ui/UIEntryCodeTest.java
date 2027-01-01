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

package uk.co.jackoftradesltd.frontend.ui;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.StatElemType;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.entries.UIEntryIterator;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link UIEntryCode}, the port of C's {@code initialize_ui_entry_iterator} and its private
 * comparator {@code cmp_desc_prio} (both in {@code ui-entry.c}).
 *
 * <p>Expected orderings are derived from {@code cmp_desc_prio} directly: an entry not carrying the
 * sort category is pushed to the end regardless of name, two entries both carrying it sort by
 * descending priority with name as the tiebreak, and two entries neither carrying it (or no sort
 * category at all) sort by name alone.
 *
 * <p>Class UIEntryCodeTest coded on 260924, commented in full on 260924, ordering and filtering
 * tests added on 270101.
 *
 * @author Rowan Crowther
 */
class UIEntryCodeTest {

    private static Flag<ChannelEntryFlag> noFlags() {
        return new Flag<>(ChannelEntryFlag.class);
    }

    private static Flag<ChannelEntryFlag> templateOnlyFlag() {
        Flag<ChannelEntryFlag> flag = new Flag<>(ChannelEntryFlag.class);
        flag.on(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY);
        return flag;
    }

    private static UIEntry entry(String name, Flag<ChannelEntryFlag> flags, UIEntryCategory... categories) {
        return new UIEntry(name, null, ElementEnum.ELEM_NONE, StatElemType.NONE, null, CombinerName.NONE,
                List.of(categories), 0, "", flags, "test", "", "", "");
    }

    @BeforeEach
    void resetRegistry() {
        UIRegistry.setUIEntries(List.of());
    }

    @Nested
    @DisplayName("initializeUIEntryIterator")
    class InitializeUIEntryIterator {

        @Test
        @DisplayName("excludes template-only entries even when the predicate accepts them")
        void excludesTemplateOnlyEntries() {
            UIEntry real = entry("real", noFlags());
            UIEntry template = entry("template", templateOnlyFlag());
            UIRegistry.setUIEntries(List.of(real, template));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "");

            assertEquals(1, it.getEntries().size());
            assertEquals("real", it.getEntries().getFirst().getName());
        }

        @Test
        @DisplayName("excludes entries the predicate rejects")
        void excludesEntriesThePredicateRejects() {
            UIEntry accepted = entry("accepted", noFlags());
            UIEntry rejected = entry("rejected", noFlags());
            UIRegistry.setUIEntries(List.of(accepted, rejected));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator(
                    (closure, e) -> e.getName().equals("accepted"), new String[0], "");

            assertEquals(1, it.getEntries().size());
            assertEquals("accepted", it.getEntries().getFirst().getName());
        }

        @Test
        @DisplayName("with no sort category, orders entries by name")
        void ordersByNameWithNoSortCategory() {
            UIEntry b = entry("b", noFlags());
            UIEntry a = entry("a", noFlags());
            UIRegistry.setUIEntries(List.of(b, a));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "");

            assertEquals(List.of("a", "b"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        @Test
        @DisplayName("orders entries carrying the sort category by descending priority")
        void ordersByDescendingCategoryPriority() {
            UIEntry low = entry("low", noFlags(), new UIEntryCategory("cat", 1, true));
            UIEntry high = entry("high", noFlags(), new UIEntryCategory("cat", 5, true));
            UIRegistry.setUIEntries(List.of(low, high));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("high", "low"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        @Test
        @DisplayName("an entry carrying the sort category always sorts before one that does not")
        void categoryMemberSortsBeforeNonMember() {
            UIEntry member = entry("z", noFlags(), new UIEntryCategory("cat", 0, true));
            UIEntry nonMember = entry("a", noFlags());
            UIRegistry.setUIEntries(List.of(nonMember, member));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("z", "a"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        @Test
        @DisplayName("two entries tied on category priority fall back to name order")
        void tiedPriorityFallsBackToName() {
            UIEntry b = entry("b", noFlags(), new UIEntryCategory("cat", 3, true));
            UIEntry a = entry("a", noFlags(), new UIEntryCategory("cat", 3, true));
            UIRegistry.setUIEntries(List.of(b, a));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("a", "b"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        @Test
        @DisplayName("two entries neither carrying the sort category fall back to name order")
        void neitherCarryingCategoryFallsBackToName() {
            UIEntry b = entry("b", noFlags());
            UIEntry a = entry("a", noFlags());
            UIRegistry.setUIEntries(List.of(b, a));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("a", "b"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        /**
         * C passes {@code sortcategory} straight to {@code category_for_cmp_desc_prio}, and
         * {@code cmp_desc_prio} searches no categories when that is {@code NULL}, leaving name order.
         * The priorities here would give the opposite order if they were read.
         *
         * <p>Function nullSortCategoryOrdersByName coded on 270101, commented in full on 270101.
         */
        @Test
        @DisplayName("a null sort category orders entries by name")
        void nullSortCategoryOrdersByName() {
            UIEntry b = entry("b", noFlags(), new UIEntryCategory("cat", 9, true));
            UIEntry a = entry("a", noFlags(), new UIEntryCategory("cat", 1, true));
            UIRegistry.setUIEntries(List.of(b, a));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], null);

            assertEquals(List.of("a", "b"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        /**
         * The mirror of {@link #categoryMemberSortsBeforeNonMember()}: with the member already first in
         * the registry, the comparator sees the non-member as its first argument, which is the branch
         * where {@code cmp_desc_prio} finds only the right-hand entry in the category.
         *
         * <p>Function categoryMemberStaysBeforeNonMember coded on 270101, commented in full on 270101.
         */
        @Test
        @DisplayName("an entry carrying the sort category stays first when it is already first")
        void categoryMemberStaysBeforeNonMember() {
            UIEntry member = entry("z", noFlags(), new UIEntryCategory("cat", 0, true));
            UIEntry nonMember = entry("a", noFlags());
            UIRegistry.setUIEntries(List.of(member, nonMember));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("z", "a"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        /**
         * Each category an entry belongs to has its own priority, and {@code cmp_desc_prio} reads the
         * one for the sort category. The first-listed category here has priorities that would give the
         * opposite order.
         *
         * <p>Function readsThePriorityOfTheSortCategory coded on 270101, commented in full on 270101.
         */
        @Test
        @DisplayName("reads the priority of the sort category, not of the entry's first category")
        void readsThePriorityOfTheSortCategory() {
            UIEntry a = entry("a", noFlags(), new UIEntryCategory("other", 9, true), new UIEntryCategory("cat", 1, true));
            UIEntry b = entry("b", noFlags(), new UIEntryCategory("other", 1, true), new UIEntryCategory("cat", 9, true));
            UIRegistry.setUIEntries(List.of(a, b));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("b", "a"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        /**
         * Every numeric {@code priority:} line in {@code ui_entry.txt} is zero or below, and
         * {@code -1} is a real priority there, not a marker for "not in the category". All three
         * members sort before the non-member, in descending order.
         *
         * <p>Function negativePrioritiesSortDescending coded on 270101, commented in full on 270101.
         */
        @Test
        @DisplayName("negative priorities, -1 included, sort descending and ahead of a non-member")
        void negativePrioritiesSortDescending() {
            UIEntry nonMember = entry("a", noFlags());
            UIEntry minusTwo = entry("x", noFlags(), new UIEntryCategory("cat", -2, true));
            UIEntry minusOne = entry("y", noFlags(), new UIEntryCategory("cat", -1, true));
            UIEntry zero = entry("z", noFlags(), new UIEntryCategory("cat", 0, true));
            UIRegistry.setUIEntries(List.of(nonMember, minusTwo, minusOne, zero));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("z", "y", "x", "a"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        /**
         * {@code ui_entry_search_categories} matches with {@code strcmp}, so {@code "Cat"} is not
         * {@code "cat"}: the entry carrying {@code "Cat"} is a non-member, however high its priority.
         *
         * <p>Function categoryMatchIsCaseSensitive coded on 270101, commented in full on 270101.
         */
        @Test
        @DisplayName("the sort category is matched case-sensitively")
        void categoryMatchIsCaseSensitive() {
            UIEntry wrongCase = entry("a", noFlags(), new UIEntryCategory("Cat", 9, true));
            UIEntry member = entry("b", noFlags(), new UIEntryCategory("cat", 1, true));
            UIRegistry.setUIEntries(List.of(wrongCase, member));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("b", "a"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        /**
         * {@code strcmp} compares byte values: {@code 'B'} (66) and {@code '_'} (95) are both below
         * {@code 'a'} (97), and a name sorts before any longer name
         * it begins. {@code '<'} (60) is below every letter.
         *
         * <p>Function namesCompareByCharacterValue coded on 270101, commented in full on 270101.
         */
        @Test
        @DisplayName("names are ordered by character value, as strcmp orders them")
        void namesCompareByCharacterValue() {
            UIRegistry.setUIEntries(List.of(entry("ab", noFlags()), entry("a_b", noFlags()),
                    entry("a", noFlags()), entry("B", noFlags()), entry("a<FIRE>", noFlags())));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("B", "a", "a<FIRE>", "a_b", "ab"),
                    it.getEntries().stream().map(UIEntry::getName).toList());
        }

        /**
         * {@code cmp_desc_prio} compares the two priorities with {@code >} and {@code <} rather than by
         * subtracting them, so the ends of the {@code int} range order correctly.
         *
         * <p>Function extremePrioritiesDoNotOverflow coded on 270101, commented in full on 270101.
         */
        @Test
        @DisplayName("priorities at the ends of the int range sort descending")
        void extremePrioritiesDoNotOverflow() {
            UIEntry lowest = entry("a", noFlags(), new UIEntryCategory("cat", Integer.MIN_VALUE, true));
            UIEntry highest = entry("b", noFlags(), new UIEntryCategory("cat", Integer.MAX_VALUE, true));
            UIRegistry.setUIEntries(List.of(lowest, highest));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "cat");

            assertEquals(List.of("b", "a"), it.getEntries().stream().map(UIEntry::getName).toList());
        }

        /**
         * C tests the template flag before {@code &&}, so the predicate is never called for a
         * template-only entry.
         *
         * <p>Function predicateIsNotCalledForTemplateOnlyEntries coded on 270101, commented in full on
         * 270101.
         */
        @Test
        @DisplayName("the predicate is not called for a template-only entry")
        void predicateIsNotCalledForTemplateOnlyEntries() {
            UIRegistry.setUIEntries(List.of(entry("real", noFlags()), entry("template", templateOnlyFlag())));
            List<String> asked = new ArrayList<>();

            UIEntryCode.initializeUIEntryIterator((closure, e) -> asked.add(e.getName()), new String[0], "");

            assertEquals(List.of("real"), asked);
        }

        /**
         * C sorts the iterator's own array of pointers, leaving {@code entries} as it was, and the new
         * iterator's cursor starts at the first of them.
         *
         * <p>Function sortingLeavesTheRegistryOrderAlone coded on 270101, commented in full on 270101.
         */
        @Test
        @DisplayName("sorting leaves the registry order alone and the cursor at the start")
        void sortingLeavesTheRegistryOrderAlone() {
            UIEntry b = entry("b", noFlags());
            UIEntry a = entry("a", noFlags());
            UIRegistry.setUIEntries(List.of(b, a));

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "");

            assertEquals(List.of(b, a), UIRegistry.getUIEntries());
            assertEquals(0, it.getIndex());
            assertEquals(2, it.getNum());
        }

        @Test
        @DisplayName("the closure array is passed through to the predicate unchanged")
        void closureIsPassedThroughToThePredicate() {
            UIEntry only = entry("only", noFlags());
            UIRegistry.setUIEntries(List.of(only));
            String[] closure = {"needle"};

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator(
                    (c, e) -> c.length == 1 && c[0].equals("needle"), closure, "");

            assertTrue(it.getEntries().contains(only));
        }

        @Test
        @DisplayName("an empty registry produces an empty iterator")
        void emptyRegistryProducesEmptyIterator() {
            UIRegistry.setUIEntries(List.of());

            UIEntryIterator it = UIEntryCode.initializeUIEntryIterator((closure, e) -> true, new String[0], "");

            assertFalse(it.getEntries().iterator().hasNext());
        }
    }
}
