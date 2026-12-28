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
import uk.co.jackoftradesltd.backend.parser.grammars.pain.PainGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.pain.PainLexer;
import uk.co.jackoftradesltd.backend.parser.pain.PainAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/pain.txt} into {@link MonsterPain} objects - the monster "pain
 * message" sets that a {@code pain:} line in {@code monster_base.txt} refers to by index. It is the
 * thin hand-written bridge between the generated {@code PainLexer} / {@code PainGrammar} pair and
 * the game, plugged into the shared {@link GrammarDriver} pipeline and implementing the common
 * {@link Reader} contract.
 * <p>
 * It stands in for the pain-message data-file machinery in {@code mon-init.c}:
 * <ul>
 *   <li>{@code init_parse_pain}, {@code parse_pain_type} and {@code parse_pain_message} become the
 *       grammar plus {@link PainAssembler}: the grammar collects each {@code type:} line and its
 *       {@code message:} lines, and the assembler parses the serial into the pain index and checks
 *       the message count;</li>
 *   <li>{@code run_parse_pain} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_pain} becomes the list handed back, one {@link MonsterPain} per
 *       {@code type:} block in file order. Filing the sets into {@code pain_messages} under their
 *       index and setting {@code z_info->mp_max} is not done here; the loader hands the list to
 *       {@code MonsterRegistry}.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the lambda that runs the {@code file} rule and returns its parse records, and the
 * assembler - and owns the logger.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the assembler
 * refuses is thrown as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}.
 * Neither is caught here.
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>The list is base 0 and holds only real records: no blank slot 0, and no blank slot for an
 *       index the file skips. This is the accepted deviation recorded in the registry's class
 *       block, so {@code mp_max} is the plain record count, one lower than C's.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} would look for a
 *       customized copy in the user directory first.</li>
 *   <li>Serials are not checked for order or uniqueness here, and every record comes back in file
 *       order. C builds its list newest-first ({@code parse_pain_type} links each new set in front
 *       of the last) and {@code finish_parse_pain} copies each set into
 *       {@code pain_messages[pain_idx]}, so a serial that appears twice leaves one set there, the
 *       one nearest the top of the file. A file that skips a serial leaves a blank record in C and
 *       no record here.</li>
 * </ul>
 *
 * <p>Class PainReader coded before 260915, commented in full on 261017, updated on 261105 for the
 * removal of the soft-error path, and on 261212 to drop the exactly-seven-messages claim and to
 * record how C files repeated and skipped serials, and on 261227 once {@code extract} became a
 * lambda, and on 261228 for spelling.
 *
 * @author Rowan Crowther
 */
public class PainReader implements Reader<MonsterPain> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code pain.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it: {@code ParseErrors} logs each syntax error,
     * and the assembler, or a helper it calls, logs each refused record, before throwing to the
     * caller.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, and on 261228 for where syntax and assembler errors are
     * logged.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Parse the given file and return just the assembled pain sets, in file order, unwrapped from
     * the {@link ParseResult} that {@link #parseWithResults} gives. Satisfies the {@link Reader}
     * contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the data file to parse
     * @return every {@link MonsterPain} in the file, in file order
     * @throws IOException if the file cannot be read
     */
    @NotNull
    @Override
    public List<MonsterPain> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the given file, returning the assembled {@link MonsterPain} list wrapped in a
     * {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_pain} and the {@code parse_pain_*} handlers
     * in {@code mon-init.c}: it wires {@code PainLexer}, {@code PainGrammar}, the {@code file} rule
     * lambda and {@link PainAssembler} into {@link GrammarDriver#run}. As C stops at the first
     * error, so does this: a syntax error throws a {@code ParseCancellationException}, an assembler
     * error throws a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and no
     * result is returned. An unreadable file is an {@link IOException}, the analogue of
     * {@code parse_file_quit_not_found}'s {@code quit()}.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261017, updated on
     * 261105 for the removal of the soft-error path, and on 261227 once {@code extract} became a
     * lambda, and on 261228 for the {@code @NotNull} return.
     *
     * @param filename the data file to parse
     * @return every pain set in the file, in file order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<MonsterPain> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                PainLexer::new,
                PainGrammar::new,
                parser -> parser.file().monsterPain,
                new PainAssembler(), logger);
    }
}
