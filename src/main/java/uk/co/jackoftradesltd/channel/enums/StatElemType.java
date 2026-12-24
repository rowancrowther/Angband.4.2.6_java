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

package uk.co.jackoftradesltd.channel.enums;

import java.util.Arrays;

/**
 * Whether a UI entry is parameterized by player stat, by damage element, or
 * not at all. Mirrors the three entries of C's {@code name_parameters} table
 * ({@code ui-entry.c}): the {@code "stat"} and {@code "element"} strings the
 * data file's {@code parameter:} field accepts, and the {@code ""} default for
 * a record with no {@code parameter:} line. C keeps the chosen table index in the
 * embryonic entry's {@code param_index}; the port keeps the constant. C's table
 * lists {@code element} before {@code stat}, which is not the order declared here:
 * callers must compare constants and not rely on ordinals.
 *
 * <p>Class StatElemType coded before 260916, commented in full on 260916,
 * Javadoc updated on 261224 to cover the unparameterized case,
 * commented in full on 261224.
 *
 * @author Rowan Crowther
 */
public enum StatElemType {
    /**
     * The record has no {@code parameter:} line, so it makes a single entry
     * rather than one per stat or element. Corresponds to the {@code ""} entry
     * at index 0 of C's {@code name_parameters}, which {@code hatch_embryo}
     * ({@code ui-entry.c}) treats as "Not parameterized", storing {@code -1} as
     * the finished entry's {@code param_index}.
     *
     * <p>Constant NONE coded before 260916, commented in full on 260916,
     * Javadoc corrected on 261224 to name its C counterpart.
     */
    NONE(""),
    /**
     * The parameter is a player stat (STR, INT, …): the record makes one entry per
     * stat, named {@code name<STAT>}, taking the names {@code hatch_embryo}
     * ({@code ui-entry.c}) reads from {@code stat_names}, built from
     * {@code list-stats.h}. Corresponds to the {@code "stat"} entry of C's
     * {@code name_parameters}.
     *
     * <p>Constant STAT coded before 260916, commented in full on 261224.
     */
    STAT("stat"),
    /**
     * The parameter is a damage element (fire, cold, …): the record makes one entry
     * per element, named {@code name<ELEMENT>}, taking the names {@code hatch_embryo}
     * ({@code ui-entry.c}) reads from {@code element_names}, built from
     * {@code list-elements.h}. Corresponds to the {@code "element"} entry of C's
     * {@code name_parameters}.
     *
     * <p>Constant ELEMENT coded before 260916, commented in full on 261224.
     */
    ELEMENT("element");

    /**
     * The name {@link #lookup} matches for this constant, as spelled in C's
     * {@code name_parameters} table ({@code ui-entry.c}).
     *
     * <p>Field value coded before 261224, commented in full on 261224.
     */
    private final String value;

    /**
     * Creates a constant matched by the given parameter name.
     *
     * <p>Constructor StatElemType coded before 261224, commented in full on 261224.
     *
     * @param value the parameter name, or {@code ""} for the unparameterized case
     */
    StatElemType(String value) {
        this.value = value;
    }

    /**
     * Resolves the data file's {@code parameter:} field text to a
     * {@link StatElemType} constant. Ports the linear scan in C's
     * {@code parse_entry_parameter} ({@code ui-entry.c}), which walks
     * {@code name_parameters[]} until the name matches; this returns
     * {@code null} where C reports {@code PARSE_ERROR_INVALID_VALUE}. The match is
     * exact and case-sensitive, as C's {@code streq} is. C's other check in that
     * function, refusing {@code parameter:} on an entry that already exists, is not
     * made here and is left to the caller.
     *
     * <p>Function lookup coded before 260916, commented in full on 261224,
     * renamed from {@code fromValue} on 261224.
     *
     * @param value the data-file parameter name ({@code "stat"} or {@code "element"}), or
     *              {@code ""} when the record has no {@code parameter:} line
     * @return the matching constant, or {@code null} if none matches
     */
    public static StatElemType lookup(String value) {
        return Arrays.stream(StatElemType.values()).filter(s -> s.value.equals(value))
                .findFirst().orElse(null);
    }
}
