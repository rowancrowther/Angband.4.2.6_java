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
import uk.co.jackoftradesltd.backend.parser.grammars.quest.QuestGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.quest.QuestLexer;
import uk.co.jackoftradesltd.backend.parser.quest.QuestAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.player.Quest;

import java.io.IOException;
import java.util.List;

/**
 * Reads {@code quest.txt} into a list of {@link Quest}s.
 *
 * <p>Like the other list-shaped readers it is a thin front for {@link GrammarDriver}: it supplies
 * the four grammar-specific knobs ({@link QuestLexer}, {@link QuestGrammar}, the {@code file} rule
 * lambda, and a {@link QuestAssembler}) and lets the shared driver own the ANTLR plumbing, the
 * error-listener install, and the {@link ParseResult} wrapping.
 *
 * <p><b>C counterpart:</b> {@code quests_parser} in {@code player-quest.c}. Its four
 * {@code parse_quest_*} handlers and the numbering done by {@code finish_parse_quest} are performed by
 * {@link QuestAssembler}; {@code run_parse_quest} ({@code parse_file_quit_not_found}) is the file open
 * inside {@link GrammarDriver}, where a missing file is an {@link IOException} for
 * {@code WorldDataLoader.loadQuests} to turn into a fatal error. This class itself only wires the
 * grammar to the driver, so it has no C logic of its own to mismatch.
 *
 * <p><b>Where the grammar differs from C:</b> C registers four independent one-line directives.
 * {@code QuestGrammar} groups them as C's {@code parse_quest_name} does: a record is a
 * {@code name:} and then any number of {@code level:}, {@code race:} and {@code number:} lines in
 * any order, so a missing or repeated directive loads as in C (the last of a kind wins) and a file
 * with no quests is legal. Numbers are read in base 0, so {@code 0x10} is 16 and {@code 010} is 8
 * (since 261124). Four differences remain: a {@code level:}, {@code race:} or {@code number:} ahead
 * of the file's first {@code name:} is a syntax error where C asserts (accepted deviation, 261118),
 * a further {@code :} field after a number ({@code level:99:7}) is refused where C ignores it, a
 * blank before a number ({@code level: 1}) or text after one ({@code level:1x}) is refused where C
 * reads the number, and a {@code level:} or {@code number:} figure beyond the {@code int} range is
 * clamped to {@link Integer#MAX_VALUE} where C wraps it (accepted deviation, 261027; see
 * {@link QuestAssembler}). The shipped {@code quest.txt} satisfies all of that.
 *
 * <p><b>Errors:</b> as in C, the first error stops the load and nothing is returned. A syntax error
 * is thrown from {@link GrammarDriver#run} as a {@code ParseCancellationException}, and an
 * unresolved {@code race:} or a bad integer is thrown by {@link QuestAssembler} as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here.
 *
 * <p><b>Load order.</b> C's {@code parse_file} reads one line, runs its hook and stops at the first
 * line that fails, whether the fault is in the line's shape or its value. Here the grammar reads
 * the whole file before {@link QuestAssembler} sees any of it, so with two faults, a refused
 * {@code race:} above an unknown directive, C names the {@code race:} line and this reader names
 * the unknown directive (the "Load order in every data file" entry in
 * {@code docs/Accepted_Deviations.md}, decided 261211). The load stops and nothing is returned
 * either way.
 *
 * <p><b>What needs no port.</b> {@code finish_parse_quest} also sets {@code z_info->quest_max} and
 * fills the global {@code quests} array; here {@code WorldDataLoader.loadQuests} hands the returned
 * list to {@code WorldRegistry}, whose count is the list size, which is C's {@code quest_max}
 * (quests carry no blank slot in C). {@code cleanup_quest} frees the names and the array, which the
 * garbage collector does. The reader holds no state, so one instance can read any number of files.
 *
 * <p>Class QuestReader coded before 260915, commented in full on 261019, updated on 261105 for the
 * removal of the soft-error path and the {@code record-count:} header, grammar paragraph corrected
 * on 261124 for the directive order and base 0, on 261212 for the count of remaining differences,
 * and again on 261212 with the load-order and finish/cleanup paragraphs, and on 261227 once
 * {@code extract} became a lambda, and on 261228 for the blank before a number and the text after
 * one.
 *
 * @author Rowan Crowther
 */
public class QuestReader implements Reader<Quest> {
    /**
     * Logger handed to {@link GrammarDriver#run} so an {@link IOException} on the quest file is logged
     * under this reader's name before it is rethrown. C has no counterpart: it reports through
     * {@code quit()}.
     *
     * <p>Field logger coded before 260915, commented in full on 261019.
     */
    private final static Logger logger = LogManager.getLogger();

    /**
     * Parse the file and return just the assembled quests, unwrapped from the {@link ParseResult}
     * that {@link #parseWithResults} gives.
     *
     * <p>Any error throws exactly as it does there, so there is no partial result, as in C. The C
     * counterpart is the {@code quests_parser} run as a whole ({@code player-quest.c}).
     *
     * <p>Function parse coded before 260915, commented in full on 261212, updated on 261105 for
     * the removal of the soft-error path, and on 261212 for the {@code @throws} tags.
     *
     * @param filename the quest data file to read
     * @return every quest in the file, in file order; empty for a file with no {@code name:} line
     * @throws IOException if the file cannot be read
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the file has a syntax or
     *         lexer error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if a {@code race:} matches
     *         no monster or a {@code level:} or {@code number:} is negative or has no digits
     */
    @Override
    public @NotNull List<Quest> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the file and return the assembled quests, in file order, wrapped in a
     * {@link ParseResult}. This is the entry point {@code WorldDataLoader.loadQuests} uses.
     *
     * <p>A missing or unreadable file is an {@link IOException} (C: {@code parse_file_quit_not_found}
     * quits). A grammar error throws a {@code ParseCancellationException}, and an unresolved
     * {@code race:} or a bad integer throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException} from
     * {@link QuestAssembler}, as C's parse errors abort the load. No result is returned for a file
     * that fails.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261212, updated on
     * 261105 for the removal of the soft-error path, and on 261212 for the {@code @throws} tags,
     * and on 261228 for the {@code @NotNull} return.
     *
     * @param filename the quest data file to read
     * @return every quest in the file, in file order, each numbered from 0 by its position
     * @throws IOException if the file cannot be read
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the file has a syntax or
     *         lexer error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if a {@code race:} matches
     *         no monster or a {@code level:} or {@code number:} is negative or has no digits
     */
    public @NotNull ParseResult<Quest> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                QuestLexer::new,
                QuestGrammar::new,
                parser -> parser.file().quests,
                new QuestAssembler(), logger);
    }
}
