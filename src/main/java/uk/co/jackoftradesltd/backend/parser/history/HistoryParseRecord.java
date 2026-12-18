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

package uk.co.jackoftradesltd.backend.parser.history;

/**
 * Immutable extraction record for one {@code history.txt} entry: the raw, still-unresolved
 * fields of a background-history chart link, later turned into the {@code PlayerHistoryChart}
 * domain type by {@link HistoryAssembler}.
 *
 * <p>One record is one {@code chart:} line together with every {@code phrase:} line that follows it
 * before the next {@code chart:} line, which is what C's {@code parse_history_chart} and
 * {@code parse_history_phrase} in {@code init.c} build between them as one {@code history_entry}.
 * The one exception is a chart number that repeats after a different chart has been created: C
 * then puts the repeated line's phrases on the newer chart's newest entry, and
 * {@link HistoryAssembler} does the same, so the record's phrase does not stay with its own entry.
 * The three numbers are kept as text because {@link HistoryAssembler} reads them with
 * {@link uk.co.jackoftradesltd.channel.parser.ParseUtils#parseIntString}, so that a bad one is
 * reported with its line and file.
 *
 * <p>The fields carry C's names for the same values: {@code currentChart} is the {@code chart}
 * argument of the {@code chart} directive (stored in C as the {@code unsigned int idx} of a
 * {@code history_chart}), {@code nextChart} is {@code next} (C's {@code isucc}), and
 * {@code percentage} is {@code roll}.
 *
 * <p>Record HistoryParseRecord coded before 260915, commented in full on 261218.
 *
 * @param currentChart the chart number this entry belongs to, still as text (C's {@code idx})
 * @param nextChart    the successor chart number, still as text ({@code "0"} marks the end of a
 *                     chain; C's {@code isucc}); every record for the same {@link #currentChart} must agree on this,
 *                     a port-only rule recorded under "History" in
 *                     {@code docs/Accepted_Deviations.md}, as C keeps a successor on every entry
 *                     and never compares them
 * @param percentage   the entry's cumulative cut-off on 1d100, still as text (C's {@code roll}): C's
 *                     {@code get_history} takes the first entry, in file order, whose cut-off is
 *                     at least the roll, so cut-offs of 10, 20, 95 and 100 give odds of 10, 10,
 *                     75 and 5 in 100
 * @param phrase       the background text this entry contributes when rolled (except after a
 *                     repeated chart number, as above): every {@code phrase:}
 *                     line after the {@code chart:} line, joined with no separator as C's repeated
 *                     {@code string_append} joins them; the empty string, never {@code null}, when
 *                     no {@code phrase:} line follows
 * @param line         the line of the {@code chart:} directive, for error messages
 * @author Rowan Crowther
 */
public record HistoryParseRecord(String currentChart,
                                 String nextChart,
                                 String percentage,
                                 String phrase,
                                 int line) {
}
