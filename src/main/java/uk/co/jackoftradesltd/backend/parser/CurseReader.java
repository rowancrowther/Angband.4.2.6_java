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
import uk.co.jackoftradesltd.backend.parser.curse.CurseAssembler;
import uk.co.jackoftradesltd.backend.parser.curse.CurseParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.curse.CurseGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.curse.CurseLexer;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.objects.Curse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads {@code lib/gamedata/curse.txt} into {@link Curse} objects - the catalogue of curses
 * (vulnerability, teleportation, siren and so on) that can be rolled onto a piece of equipment,
 * each with the object kinds it may afflict, the modifiers, flags and random effect it carries and
 * the curses it cannot share an item with. It is the thin hand-written bridge between the generated
 * {@code CurseLexer} / {@code CurseGrammar} pair and the game, plugged into the shared
 * {@link GrammarDriver} pipeline and implementing the common {@link Reader} contract.
 * <p>
 * It stands in for {@code curse_parser} in {@code obj-init.c}:
 * <ul>
 *   <li>{@code init_parse_curse} and the {@code parse_curse_*} handlers become the grammar plus
 *       {@link CurseAssembler}: the grammar collects each record's raw text, and the assembler
 *       resolves the {@code type:} names to object bases, splits {@code flags:} and
 *       {@code values:} into object flags, modifiers and per-element data, builds the effects and
 *       links the {@code conflict:} names;</li>
 *   <li>{@code run_parse_curse} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_curse} becomes the list handed back, one {@link Curse} per
 *       {@code name:} block. Both of its checks are made in {@link CurseAssembler}, not here: no
 *       more than 254 curses, and no {@code MULTIPLY_WEIGHT} curse with a negative weight
 *       adjustment. Copying the chain into the {@code curses} array and setting
 *       {@code z_info->curse_max} are done by {@code ObjectDataLoader.loadCurses}, which hands the
 *       list to {@code ObjectRegistry};</li>
 *   <li>{@code cleanup_curse} has no counterpart, as the garbage collector frees the records.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the {@link #extract} step and the assembler - and owns the logger.
 * <p>
 * <strong>List order.</strong> {@link #extract} returns the parse records in file order, but the
 * {@link Curse} list that comes back is in <em>reverse</em> file order, because
 * {@link CurseAssembler} reverses it before numbering. That is C's order: {@code parse_curse_name}
 * pushes each record on the head of a chain, and {@code finish_parse_curse} fills {@code curses}
 * from slot 1 upward starting at that head, so slot 1 is the last record in the file
 * ({@code air swing} in the shipped data) and {@code vulnerability} comes last. The order shows
 * wherever two curses share a name and the first is kept ({@code lookup_curse}), and a curse's
 * index is its position in this list.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link #extract} as a {@code ParseCancellationException}, and a record the assembler refuses (an
 * unknown type, flag, modifier or element, a weight outside 16 bits, a negative weight on a
 * {@code MULTIPLY_WEIGHT} curse, an effect that does not resolve, an unknown
 * {@code conflict-flags:} name, a {@code time:} value that is not a valid random value, an
 * unmatched {@code conflict:} name, more than 254 curses) is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here.
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>A {@code conflict:} name that no curse has ends the load. C stores it as {@code |name|} and
 *       never checks it, so it simply never matches. This is an accepted deviation; see "Curse" in
 *       {@code docs/Accepted_Deviations.md}.</li>
 *   <li>Four {@code values:} entries load differently from C, all accepted deviations in the same
 *       section: {@code STR[]} (C reads 0), {@code STR[ 5]} (C skips the blank) and
 *       {@code STR[5]x} (C ignores the text after {@code ]}) are syntax errors here, and a number at
 *       or beyond the int range, such as {@code STR[2147483648]}, is clamped or kept where C refuses
 *       it.</li>
 *   <li>A bare {@code flags:}, {@code values:} or {@code conflict-flags:} with nothing after the
 *       colon loads with no entries. C refuses it with {@code PARSE_ERROR_MISSING_FIELD}, though it
 *       loads the same line with a blank after the colon. This is parked; see
 *       {@code docs/Parked.md}.</li>
 *   <li>A second {@code expr:} line for the same letter on one {@code dice:} adds a second
 *       expression, where C's {@code dice_bind_expression} replaces the first. This is parked too;
 *       see {@code docs/Parked.md}.</li>
 *   <li>The list is base 0 and holds only real records: no blank slot 0. This is the accepted
 *       deviation recorded in the registry's class block, so {@code curse_max} is the plain record
 *       count, one lower than C's.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} (in
 *       {@code datafile.c}) would look for a customised copy in the user directory first.</li>
 *   <li>Load order. C's {@code parse_file} hands each line to the parser as it is read, so the
 *       first fault in file order stops the load, whether it is a syntax fault or a refused
 *       value. Here {@link GrammarDriver#run} parses the whole file, through {@link #extract},
 *       before {@link CurseAssembler} sees any record, so a syntax error late in the file is the
 *       one reported even when an earlier record holds a refused value. The load fails either
 *       way and nothing is returned; only the error named differs. This is an accepted deviation;
 *       see "Load order in every data file" in {@code docs/Accepted_Deviations.md}.</li>
 * </ul>
 *
 * <p>Class CurseReader coded before 260915, commented in full on 261017, updated on 261105 for the
 * removal of the soft-error path, and on 261211 to bring the differences from C and the list of
 * refusals up to date and to add the load-order note, re-checked against {@code obj-init.c} and
 * {@code datafile.c} the same day.
 *
 * @author Rowan Crowther
 */
public class CurseReader implements Reader<Curse> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code curse.txt} is logged under this reader's name before it is rethrown. It is the only
     * thing this logger records. Syntax errors are logged by {@link ParseErrors} when
     * {@link ParseErrors#throwIfAny()} collects them, and a record the assembler refuses is logged
     * at fatal level by {@link CurseAssembler} under its own logger; both are then thrown to the
     * caller without passing back through here.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, and on 261211 to say where syntax and assembler errors are
     * logged, re-checked against {@code GrammarDriver} and {@code CurseAssembler} the same day.
     */
    private static final Logger logger = LogManager.getLogger(CurseReader.class);

    /**
     * Parse the given file and return just the assembled curses, in C's order (the reverse of the
     * file's, see the class block), unwrapped from the {@link ParseResult} that
     * {@link #parseWithResults} gives. Satisfies the {@link Reader} contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the curse data file to read
     * @return every {@link Curse} in the file, in C's order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<Curse> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * The {@link GrammarDriver.Extractor} for this grammar: run the parser's {@code file} entry
     * rule, fail closed on any hard lexer/parser error, and hand back the raw
     * {@link CurseParseRecord}s, still holding unresolved text.
     * <p>
     * Ordering matters: {@link ParseErrors#throwIfAny()} must fire <em>after</em> the parse but
     * <em>before</em> the records are used, so a malformed file aborts with a
     * {@code ParseCancellationException} here rather than reaching the assembler. That covers the
     * cases where C returns a parser error too: a directive before any {@code name:} line (C's
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER}), an unknown directive
     * ({@code PARSE_ERROR_UNDEFINED_DIRECTIVE}) and a numeric directive with no number
     * ({@code PARSE_ERROR_NOT_NUMBER}).
     * <p>
     * The records stay in file order here. The reversal into C's order is done later, by
     * {@link CurseAssembler}. The copy at the end detaches the result from the parse tree, so the
     * returned list is the caller's to keep.
     *
     * <p>Function extract coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path and the {@code record-count:} header.
     *
     * @param parser       the generated Curse parser, positioned at the start of the file
     * @param errorCatcher the live hard-error collector installed by the driver
     * @return the parsed {@link CurseParseRecord}s in file order
     */
    private static List<CurseParseRecord> extract(
            @NotNull CurseGrammar parser,
            @NotNull ParseErrors errorCatcher) {
        CurseGrammar.FileContext output = parser.file();
        List<CurseParseRecord> records = output.records;
        errorCatcher.throwIfAny();

        return new ArrayList<>(records);
    }

    /**
     * Parse the given file, returning the assembled {@link Curse} list (in C's order, the reverse
     * of the file's) wrapped in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_curse} and the {@code parse_curse_*}
     * handlers in {@code obj-init.c}: it wires {@code CurseLexer}, {@code CurseGrammar},
     * {@link #extract} and {@link CurseAssembler} into {@link GrammarDriver#run}. As C stops at the
     * first error, so does this: a syntax error throws a {@code ParseCancellationException}, and an
     * unknown type, flag, modifier or element, a weight outside 16 bits, a negative weight on a
     * {@code MULTIPLY_WEIGHT} curse, an effect that does not resolve, an unknown
     * {@code conflict-flags:} name, a {@code time:} value that is not a valid random value, an
     * unmatched {@code conflict:} name (which C never checks; see the class block) or a file of
     * more than 254 curses throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and no result is
     * returned. An unreadable file is an {@link IOException}, the analogue of
     * {@code parse_file_quit_not_found}'s {@code quit()}.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261017, updated on
     * 261105 for the removal of the soft-error path, and on 261211 for the full list of refusals,
     * re-checked against {@code run_parse_curse} the same day.
     *
     * @param filename the curse data file to read
     * @return every curse in the file, in C's order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<Curse> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                CurseLexer::new,
                CurseGrammar::new,
                CurseReader::extract,
                new CurseAssembler(), logger);
    }
}