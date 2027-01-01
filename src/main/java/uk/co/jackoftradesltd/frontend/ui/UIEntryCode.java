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

import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.entries.UIEntryIterator;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;

import java.util.List;
import java.util.OptionalInt;
import java.util.function.BiPredicate;

/**
 * Builds {@link UIEntryIterator}s over {@link UIRegistry}'s entries - the port of C's
 * {@code initialize_ui_entry_iterator} and its private sort comparator {@code cmp_desc_prio}
 * (both in {@code ui-entry.c}). C's {@code sort()} takes a plain function pointer with no closure
 * argument, so C hands the sort category to the comparator through a file-scope static,
 * {@code category_for_cmp_desc_prio}. Java needs no such static: the lambda given to
 * {@link List#sort} captures the category and passes it on as an ordinary argument.
 *
 * <p>The comparator's category lookup, C's {@code ui_entry_search_categories}, is done here by the
 * private {@code searchCategories}. The iterator itself, C's {@code struct ui_entry_iterator}, is
 * {@link UIEntryIterator}.
 *
 * <p>Class UIEntryCode coded before 260924, commented in full on 270101.
 *
 * @author Rowan Crowther
 */
public class UIEntryCode {
    /**
     * Builds an iterator over every {@link UIRegistry} entry for which {@code categoryCheck} returns
     * true, excluding template-only entries, ordered by descending priority within
     * {@code sortCategory} - the port of C's {@code initialize_ui_entry_iterator}
     * ({@code ui-entry.c}). C's predicate takes the entry first and a {@code void *closure} second;
     * this port has the closure array first and the entry second. That order is the port's own choice
     * and does not affect which entries are included.
     *
     * <p>Entries carrying {@code sortCategory} come first, highest priority first; entries without it
     * follow. Name breaks a tie between equal priorities and orders the entries without the category.
     * The sort works on the iterator's own list, so the registry keeps its order, as C sorts a copy of
     * its {@code entries} pointers. C's caller frees the result with
     * {@code release_ui_entry_iterator}; Java leaves that to the garbage collector.
     *
     * <p>{@link ChannelEntryFlag#ENTRY_FLAG_TEMPLATE_ONLY} is tested here rather than left to
     * {@code categoryCheck}, as C tests {@code entries[i]->flags & ENTRY_FLAG_TEMPLATE_ONLY} beside
     * its predicate call. An entry carrying the flag is never included, whatever the predicate would
     * say. The records of {@code ui_entry_base.txt} are loaded with the flag set; an entry that names
     * one of them in a {@code template:} line does not inherit it, so it can be included.
     *
     * <p>Function initializeUIEntryIterator coded before 260924, commented in full on 270101.
     *
     * @param categoryCheck the predicate an entry must satisfy to be included, called with
     *                      {@code closure} first and the candidate entry second
     * @param closure       the value passed as {@code categoryCheck}'s first argument for every entry
     * @param sortCategory  the category whose priority sets the enumeration order, or {@code null}/
     *                      empty to sort by name alone
     * @return an iterator over the matching entries, in descending {@code sortCategory} priority order
     */
    public static UIEntryIterator initializeUIEntryIterator(BiPredicate<String[], UIEntry> categoryCheck,
                                                            String[] closure, String sortCategory) {
        List<UIEntry> entries = UIRegistry.getUIEntries();

        UIEntryIterator it = new UIEntryIterator();

        for (UIEntry entry : entries) {
            if (!entry.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY) && categoryCheck.test(closure, entry))
                it.addEntry(entry);
        }

        it.getEntries().sort((entry1, entry2) -> sortFunction(entry1, entry2, sortCategory));

        return it;
    }

    /**
     * Compares two entries for {@link #initializeUIEntryIterator}'s sort - the port of C's
     * {@code cmp_desc_prio} ({@code ui-entry.c}). When {@code sortCategoryName} is {@code null} or
     * empty, the entries sort by name alone, as in C when {@code category_for_cmp_desc_prio} is
     * {@code NULL}: C then skips the category search and falls through to {@code strcmp}. Otherwise an
     * entry carrying {@code sortCategoryName} sorts before one that does not; between two entries that
     * both carry it, the higher {@link UIEntryCategory#getPriority()} sorts first, with name as the
     * tiebreak; if neither carries it, name alone decides. C has no separate test for an empty
     * category name: it searches, finds nothing in either entry and reaches the same
     * {@code strcmp}.
     *
     * <p>Names compare case-sensitively by character value, so every capital sorts before every small
     * letter. {@link String#compareTo} orders ASCII names as {@code strcmp} does.
     *
     * <p>Function sortFunction coded before 260924, commented in full on 270101.
     *
     * @param entry1           the first entry to compare
     * @param entry2           the second entry to compare
     * @param sortCategoryName the category whose priority orders the entries, or {@code null}/empty to
     *                         sort by name alone
     * @return a negative number if {@code entry1} sorts first, a positive number if {@code entry2}
     * sorts first, or {@code 0} if they are equivalent for sorting purposes
     */
    private static int sortFunction(UIEntry entry1, UIEntry entry2, String sortCategoryName) {
        if (sortCategoryName == null || sortCategoryName.isEmpty())
            return entry1.getName().compareTo(entry2.getName());

        OptionalInt value1 = searchCategories(entry1, sortCategoryName);
        boolean found1 = value1.isPresent();
        String string1 = entry1.getName();

        OptionalInt value2 = searchCategories(entry2, sortCategoryName);
        boolean found2 = value2.isPresent();
        String string2 = entry2.getName();

        if (!found1 && found2)
            return 1;
        if (found1 && !found2)
            return -1;

        if (!found1 && !found2) {
            return string1.compareTo(string2);
        }

        int val1 = value1.getAsInt();
        int val2 = value2.getAsInt();
        if (val1 == val2)
            return string1.compareTo(string2);

        // Sort descending
        return Integer.compare(val2, val1);
    }

    /**
     * Finds the priority an entry has in the named category. Does the work of C's
     * {@code ui_entry_search_categories} ({@code ui-entry.c}) for {@link #sortFunction}: C reports
     * found or not found and gives the category's index, from which {@code cmp_desc_prio} reads the
     * priority, while this returns the priority itself. The match is exact and case-sensitive, as C's
     * {@code strcmp} is. C keeps each entry's categories sorted by name and searches them by halving;
     * this walks the list, which finds the same category as long as an entry names each one once.
     *
     * <p>"Not found" is an empty {@link OptionalInt} rather than a marker number because any
     * {@code int} can be a real priority: {@code ui_entry.txt} uses {@code -1} for several entries.
     *
     * <p>Function searchCategories coded on 270101, commented in full on 270101.
     *
     * @param entry            the entry whose categories are searched
     * @param sortCategoryName the category name to look for
     * @return the entry's priority in that category, or empty if the entry does not carry it
     */
    private static OptionalInt searchCategories(UIEntry entry, String sortCategoryName) {
        for (UIEntryCategory category : entry.getCategories()) {
            if (category.getName().equals(sortCategoryName)) {
                return OptionalInt.of(category.getPriority());
            }
        }

        return OptionalInt.empty();
    }
}
