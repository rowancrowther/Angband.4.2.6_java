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
import uk.co.jackoftradesltd.backend.parser.grammars.slay.SlayGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.slay.SlayLexer;
import uk.co.jackoftradesltd.backend.parser.slay.SlayAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.objects.Slay;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/slay.txt} into {@link Slay} objects - the catalogue of slays (EVIL_2,
 * DRAGON_5 and so on) that ego items, artifacts and object kinds name by code. It is the thin
 * hand-written bridge between the generated {@code SlayLexer} / {@code SlayGrammar} pair and the
 * game, plugged into the shared {@link GrammarDriver} pipeline and implementing the common
 * {@link Reader} contract.
 * <p>
 * It stands in for {@code slay_parser} in {@code obj-init.c}:
 * <ul>
 *   <li>{@code init_parse_slay} and the {@code parse_slay_*} handlers become the grammar plus
 *       {@link SlayAssembler}: the grammar collects each record's raw text, and the assembler
 *       resolves the {@code race-flag:} or {@code base:} target and turns the three numbers into
 *       ints;</li>
 *   <li>{@code run_parse_slay} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_slay} becomes the list handed back, one {@link Slay} per {@code code:}
 *       block. Copying the chain into the {@code slays} array, setting {@code z_info->slay_max} and
 *       the 254-entry limit are not done here; {@code ObjectDataLoader.loadSlays} hands the list to
 *       {@code ObjectRegistry}, and its Javadoc records that the limit is not applied;</li>
 *   <li>{@code cleanup_slay}, which frees the strings and the {@code slays} array, needs no port:
 *       the JVM reclaims the {@link Slay} objects.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the lambda that runs the {@code file} rule and returns its parse records, and the
 * assembler - and owns the logger.
 * <p>
 * <strong>List order.</strong> The grammar returns the parse records in file order, but the
 * {@link Slay} list that comes back is in <em>reverse</em> file order, because
 * {@link SlayAssembler} puts each slay at the front. That is C's order: {@code parse_slay_code}
 * pushes each record on the head of a chain, and {@code finish_parse_slay} fills {@code slays} from
 * slot 1 upward starting at that head, so slot 1 is the last record in the file (UNDEAD_5 in the
 * shipped data) and EVIL_2 comes last. It matters wherever two slays are equivalent and the first
 * is kept, such as {@code Rune.initRunes}.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the assembler
 * refuses (an unknown race flag or monster base, {@code NONE} as a race flag, a race flag and a
 * base together, a second {@code race-flag:} or a second {@code base:} in one record, a number that
 * starts with {@code -}, or a number with no digits) is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. A record with neither a race
 * flag nor a base is not refused, and a number above {@code Integer.MAX_VALUE} is clamped, not
 * refused. Neither exception is caught here.
 * <p>
 * <strong>Which fault is named.</strong> Whatever the fault, the load stops and nothing is
 * returned; only the one named can differ from C. C reads line by line and stops at the first
 * line that fails, shape or value. Here the whole file is parsed before any record is assembled, so
 * a syntax error anywhere is named ahead of a refused value earlier in the file (see "Load order
 * in every data file" in {@code docs/Accepted_Deviations.md}). Inside one record, {@link SlayAssembler}
 * checks a repeated race flag, a repeated base, a race flag with a base, the race flag or base
 * itself, and then the multiplier, o-multiplier and power in that fixed order, where C takes the
 * lines in file order. The in-record order is parked, not accepted: a directive-style grammar and
 * assembler, one directive per line assembled in file order, would remove it (see
 * {@code docs/Parked.md}).
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>A {@code base:} line is resolved here and refused by C. C's {@code init.c} reads
 *       {@code slays} before {@code monster bases}, so every base lookup misses and every
 *       {@code base:} line ends the load; Java loads the monster bases first, so a name that
 *       matches one loads. No shipped slay uses {@code base:}. See "Slay" in
 *       {@code docs/Accepted_Deviations.md}.</li>
 *   <li>Two forms only a hand-edited file reaches are read differently at the lexer. Blanks after a
 *       {@code race-flag:} value are skipped, where C passes them to {@code lookup_flag} and
 *       refuses the flag. A {@code base:} value runs to the end of the line, where C cuts it at
 *       the first colon. Both are accepted deviations; see "Slay" in
 *       {@code docs/Accepted_Deviations.md}.</li>
 *   <li>The list is base 0 and holds only real records: no blank slot 0. This is the accepted
 *       deviation recorded in the registry's class block, so {@code slay_max} is the plain record
 *       count, one lower than C's.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} would look for a
 *       customized copy in the user directory first.</li>
 * </ul>
 *
 * <p>Class SlayReader coded before 260915, commented in full on 261017, updated on 261105 for the
 * removal of the soft-error path, on 261112 for the differences-from-C list and the list of what
 * stops the load, on 261212 for the repeated race flag or base, now refused as in C, and again on
 * 261212 for which fault is named and the {@code base:} deviation, and a third time on 261212 for
 * the parked directive-style change, and on 261227 once {@code extract} became a lambda, and on
 * 261228 for spelling.
 *
 * @author Rowan Crowther
 */
public class SlayReader implements Reader<Slay> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code slay.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it: {@code ParseErrors} logs each syntax error and
     * {@code SlayAssembler} logs each refused record, each under its own logger, before throwing to
     * the caller.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, and on 261212 for where syntax and assembler errors are logged.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Parse the given file and return just the assembled slays, in C's order (the reverse of the
     * file's, see the class block), unwrapped from the {@link ParseResult} that
     * {@link #parseWithResults} gives. Satisfies the {@link Reader} contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the slay data file to read
     * @return every {@link Slay} in the file, in C's order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<Slay> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the given file, returning the assembled {@link Slay} list (in C's order, the reverse of
     * the file's) wrapped in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_slay} and the {@code parse_slay_*} handlers
     * in {@code obj-init.c}: it wires {@code SlayLexer}, {@code SlayGrammar}, the {@code file} rule
     * lambda and {@link SlayAssembler} into {@link GrammarDriver#run}. As C stops at the first
     * error, so does this: a syntax error throws a {@code ParseCancellationException}, and an
     * unresolved race flag or monster base, a record naming both, a second race flag or a second
     * base in one record, or a number the assembler refuses throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and no result is
     * returned. A record naming neither a race flag nor a base loads, as in C. An unreadable file
     * is an {@link IOException}, the analogue of {@code parse_file_quit_not_found}'s
     * {@code quit()}.
     *
     * <p>Function parseWithResults coded before 260915, commented in full before 260915, provenance
     * stamp added on 260915, commented in full again on 261017, updated on 261105 for the removal
     * of the soft-error path, on 261112 for the list of what stops the load, and on 261212 for the
     * repeated race flag or base and for which fault is named (see the class block), and on 261227
     * once {@code extract} became a lambda.
     *
     * @param filename the slay data file to read
     * @return every slay in the file, in C's order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<Slay> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                SlayLexer::new,
                SlayGrammar::new,
                parser -> parser.file().records,
                new SlayAssembler(), logger);
    }
}
