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

package uk.co.jackoftradesltd.frontend.ui.entry.assembler.helperfunctions;

import java.util.function.Function;

/**
 * The automatic-priority schemes a {@code priority:} directive can select instead of a literal
 * number, one constant per row of C's {@code priority_schemes[]} table ({@code ui-entry.c}). A
 * scheme turns a parameter index, such as 0 for STR up to 4 for CON, into a priority. C's table holds
 * one {@code priority} function pointer per row; here each constant is built with a reference to the
 * matching private method of this enum.
 *
 * <p>C's {@code cmp_desc_prio} ({@code ui-entry.c}) sorts by the priority an entry holds in the
 * category being listed, highest first, and by name where two are equal. A category with no
 * priority of its own is given the entry's default priority by {@code finish_parse_ui_entry}
 * ({@code ui-entry.c}). So where that priority comes from a scheme, {@code index} shows a
 * parameterized entry's rows in the reverse of parameter order, CON before STR, and
 * {@code negative_index} shows them in parameter order. A literal priority on the category itself
 * overrides this.
 *
 * <p>C's {@code parse_entry_priority} ({@code ui-entry.c}) matches the directive's text against this
 * table and calls the function it finds. Java does not: {@code UIEntryAssembler} compares the text
 * and works out the number itself, in its {@code getEntryPriority}, so a change to a scheme has to be
 * made there as well as here.
 *
 * <p>Class UIEntryPriorityScheme coded before 260924, commented in full on 270101.
 *
 * @author Rowan Crowther
 */
public enum UIEntryPriorityScheme {
    /**
     * No scheme: the priority is a literal number, or there is none at all. The Java form of C's
     * {@code priority_schemes[0]} ({@code ui-entry.c}: {@code { "", get_dummy_priority }}).
     *
     * <p>This constant does not hold the literal number, and its {@link #getPriority(int)} always
     * returns {@code 0}, so for {@code priority:5} it gives 0 and not 5. A caller has to check for
     * this constant first and use the literal number itself. C's callers do the same by testing
     * {@code psource_index}, so C never calls {@code get_dummy_priority}.
     *
     * <p>Constant PRIORITY_SCHEME_NONE coded before 270101, commented in full on 270101.
     */
    PRIORITY_SCHEME_NONE("", UIEntryPriorityScheme::getDummyPriority),
    /**
     * {@code priority:index} - the Java form of C's {@code priority_schemes[1]}
     * ({@code ui-entry.c}: {@code { "index", get_priority_from_index }}). The priority is the
     * parameter index itself, STR 0 to CON 4. The highest priority is shown first, so a parameterized
     * entry's rows appear in the reverse of parameter order.
     *
     * <p>Constant PRIORITY_SCHEME_INDEX coded before 270101, commented in full on 270101.
     */
    PRIORITY_SCHEME_INDEX("index", UIEntryPriorityScheme::getPriorityFromIndex),
    /**
     * {@code priority:negative_index} - the Java form of C's {@code priority_schemes[2]}
     * ({@code ui-entry.c}: {@code { "negative_index", get_priority_from_negative_index }}). The
     * priority is the parameter index negated, STR 0 to CON -4. The highest priority is shown first,
     * so a parameterized entry's rows appear in parameter order.
     *
     * <p>Constant PRIORITY_SCHEME_NEGATIVE_INDEX coded before 270101, commented in full on 270101.
     */
    PRIORITY_SCHEME_NEGATIVE_INDEX("negative_index", UIEntryPriorityScheme::getPriorityFromNegativeIndex);

    /**
     * The {@code priority:} text that names this scheme, or {@code ""} for
     * {@link #PRIORITY_SCHEME_NONE}. The Java form of C's {@code ui_entry_priority_scheme.name}
     * ({@code ui-entry.c}).
     *
     * <p>Field name coded before 260924, commented in full on 270101.
     */
    private final String name;
    /**
     * Resolves a parameter index to the priority this scheme assigns it. The Java form of C's
     * {@code ui_entry_priority_scheme.priority} function pointer ({@code ui-entry.c}).
     *
     * <p>Field priorityResolver coded before 260924, commented in full on 270101.
     */
    private final Function<Integer, Integer> priorityResolver;

    /**
     * Build a priority scheme from its {@code priority:} text and its priority resolver. The Java
     * form of one row of C's {@code priority_schemes[]} table ({@code ui-entry.c}).
     *
     * <p>Function UIEntryPriorityScheme coded before 260924, commented in full on 270101.
     *
     * @param name             the {@code priority:} text that names this scheme
     * @param priorityResolver resolves a parameter index to the priority this scheme assigns it
     */
    UIEntryPriorityScheme(String name, Function<Integer, Integer> priorityResolver) {
        this.name = name;
        this.priorityResolver = priorityResolver;
    }

    /**
     * Returns the {@code priority:} text that names this scheme.
     *
     * <p>Function getName coded before 260924, commented in full on 270101.
     *
     * @return this scheme's {@code priority:} text, or {@code ""} for {@link #PRIORITY_SCHEME_NONE}
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the priority this scheme assigns to the value at {@code index}. Corresponds to calling
     * C's {@code ui_entry_priority_scheme.priority} function with {@code index} ({@code ui-entry.c}).
     * {@link #PRIORITY_SCHEME_NONE} returns 0 whatever the record's literal priority is, so check for
     * it before calling this.
     *
     * <p>Function getPriority coded before 260924, commented in full on 270101.
     *
     * @param index the parameter index to convert to a priority; C passes {@code -1} for an existing
     *              entry with no parameter
     * @return the priority this scheme assigns to {@code index}
     */
    public int getPriority(int index) {
        return priorityResolver.apply(index);
    }

    /**
     * Returns 0 for every index, the resolver for {@link #PRIORITY_SCHEME_NONE}. The Java form of C's
     * {@code get_dummy_priority} ({@code ui-entry.c}), which fills the table's first row and is never
     * called.
     *
     * <p>Function getDummyPriority coded before 270101, commented in full on 270101.
     *
     * @param index the parameter index, which is ignored
     * @return 0
     */
    private static int getDummyPriority(int index) {
        return 0;
    }

    /**
     * Returns the index unchanged, the resolver for {@link #PRIORITY_SCHEME_INDEX}. The Java form of
     * C's {@code get_priority_from_index} ({@code ui-entry.c}).
     *
     * <p>Function getPriorityFromIndex coded before 270101, commented in full on 270101.
     *
     * @param index the parameter index
     * @return {@code index}
     */
    private static int getPriorityFromIndex(int index) {
        return index;
    }

    /**
     * Returns the index negated, the resolver for {@link #PRIORITY_SCHEME_NEGATIVE_INDEX}. The Java
     * form of C's {@code get_priority_from_negative_index} ({@code ui-entry.c}).
     *
     * <p>Function getPriorityFromNegativeIndex coded before 270101, commented in full on 270101.
     *
     * @param index the parameter index
     * @return {@code -index}
     */
    private static int getPriorityFromNegativeIndex(int index) {
        return -index;
    }
}
