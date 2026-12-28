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

package uk.co.jackoftradesltd.backend.parser;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.grammars.history.HistoryGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.history.HistoryLexer;
import uk.co.jackoftradesltd.backend.parser.history.HistoryAssembler;
import uk.co.jackoftradesltd.backend.parser.history.HistoryParseRecord;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.player.PlayerHistoryChart;

import java.io.IOException;
import java.util.List;

/**
 * Reads {@code history.txt} into {@link PlayerHistoryChart}s by driving {@code HistoryLexer} and
 * {@code HistoryGrammar}, the hand-written bridge between the generated parser and the game. It
 * stands in for {@code history_parser} in the C original's {@code init.c}: {@code init_parse_history}
 * (the two directives {@code chart:} and {@code phrase:}, which the grammar's {@code chart} and
 * {@code phrase} rules take), {@code run_parse_history} (a single call to
 * {@code parse_file_quit_not_found}) and the reading half of {@code finish_parse_history}.
 *
 * <p>The rest of C's work is done elsewhere. {@code parse_history_chart} and
 * {@code parse_history_phrase} are the grammar and {@link HistoryAssembler}: the grammar makes one
 * {@link HistoryParseRecord} per {@code chart:} line, joining every {@code phrase:} line that follows
 * it as {@code string_append} does (none gives empty text, where C's is {@code NULL}), and the
 * assembler folds the records that share a chart number into one {@link PlayerHistoryChart}.
 * The second half of {@code finish_parse_history}, resolving each successor number to a chart with
 * {@code findchart}, is the assembler's second pass. The reversal of each chart's entry list that
 * {@code finish_parse_history} does is not needed, as the assembler appends in file order.
 * {@code cleanup_history} has no counterpart, as the garbage collector frees the charts. The
 * caller is {@code PlayerDataLoader.loadPlayerHistories()}, which registers the result in
 * {@code PlayerRegistry} before the races, each of which starts at a named chart.
 *
 * <p>The charts come back newest first, as C's list does: C pushes each new chart on the front of
 * {@code histories}, and the assembler reverses its first-appearance list to match. A chart that
 * appears again later keeps the place its first line gave it. Each chart's entries are in file
 * order, as in C once reversed, and that order is what the roll depends on.
 *
 * <p>C quits on the first bad line, and so does this reader: a lexer or grammar error is thrown
 * from {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the
 * assembler refuses (a bad chart number, a successor that names no chart or disagrees with an
 * earlier one) is thrown as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}.
 * Neither is caught here, and no charts are returned. A file that cannot be opened is an
 * {@link IOException}, where C quits. One accepted difference: the whole file is parsed before any
 * record is assembled, so a grammar error below a refused value is the one reported, where C names
 * the earlier line ({@code docs/Accepted_Deviations.md}, "Load order in every data file").
 *
 * <p>The grammar is stricter than C in two places: anything after the roll on a {@code chart:} line
 * ({@code :extra}, {@code abc}), which C drops, and a hexadecimal number such as {@code 0x10},
 * which C reads in base sixteen, are both hard errors here. They are written up in
 * {@code docs/grammar_issues.md}. The refusal of a chart repeated with a different successor is
 * accepted, in {@code docs/Accepted_Deviations.md}.
 *
 * <p>Class HistoryReader coded before 260915, commented in full on 261211, updated on 261105 for
 * the removal of the soft-error path and the {@code record-count:} header, and on 261211 for the
 * newest-first chart order and the zero-or-more {@code phrase:} grammar, and on 261227 once
 * {@code extract} became a lambda, and on 261228 for where the differences are recorded.
 *
 * @author Rowan Crowther
 */
public class HistoryReader implements Reader<PlayerHistoryChart> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * reader's name before rethrowing it. The reader itself never logs.
     *
     * <p>Field logger coded before 260915, commented in full on 261211.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Reads {@code filename} and returns the assembled charts, one per distinct chart number,
     * newest first as in C, unwrapped from the {@link ParseResult} that
     * {@link #parseWithResults} gives. Any error throws exactly as it does there.
     *
     * <p>Function parse coded before 260915, commented in full on 261211, updated on 261105 for
     * the removal of the soft-error path, and on 261211 for the newest-first chart order.
     *
     * @param filename the history data file to read
     * @return every chart in the file, newest first
     * @throws IOException if the file cannot be opened or read
     */
    @Override
    public @NotNull List<PlayerHistoryChart> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Reads {@code filename} and returns the assembled {@link PlayerHistoryChart}s wrapped in a
     * {@link ParseResult}. This is the Java form of C's {@code run_parse_history} followed by
     * {@code finish_parse_history}, and the entry point
     * {@code PlayerDataLoader.loadPlayerHistories()} uses. {@link GrammarDriver#run} does the lex,
     * parse, extract and assemble.
     *
     * <p>As C's {@code finish_parse_history} returns {@code -1} and the load stops when a successor
     * names no chart, the assembler throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException} there, as it does for a
     * bad chart number; a grammar error throws a {@code ParseCancellationException}. No result is
     * returned for a file that fails. A file that cannot be opened is an {@link IOException}, where
     * C's {@code parse_file_quit_not_found} quits.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261211, updated on
     * 261105 for the removal of the soft-error path, and on 261211 for the newest-first chart
     * order, and on 261228 for the {@code @NotNull} return.
     *
     * @param filename the history data file to load
     * @return every chart in the file, newest first
     * @throws IOException if the file cannot be opened or read
     */
    public @NotNull ParseResult<PlayerHistoryChart> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                HistoryLexer::new,
                HistoryGrammar::new,
                parser -> parser.file().records,
                new HistoryAssembler(), logger);
    }
}
