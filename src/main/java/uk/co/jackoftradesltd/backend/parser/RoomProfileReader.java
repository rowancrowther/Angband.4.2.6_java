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
import uk.co.jackoftradesltd.backend.parser.grammars.roomprofiler.RoomProfileGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.roomprofiler.RoomProfileLexer;
import uk.co.jackoftradesltd.backend.parser.roomprofile.RoomProfileAssembler;
import uk.co.jackoftradesltd.backend.parser.roomprofile.RoomProfileParseRecord;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.cave.profiles.room.RoomTemplate;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads {@code room_template.txt} into a list of {@link RoomTemplate}s. The four
 * {@code room_template}-specific pieces — {@link RoomProfileLexer}, {@link RoomProfileGrammar},
 * {@link #extract} and {@link RoomProfileAssembler} — are handed to {@link GrammarDriver}, which
 * owns the shared lex/parse/assemble ritual that most {@code lib/gamedata} readers follow
 * ({@code GameConstantsReader}, {@code LoreReader} and {@code RandomReader} do not use it).
 *
 * <p>The name is a leftover: this is the room <em>template</em> file, not the room profiles of
 * {@code dungeon_profile.txt}, which are a separate reader.
 *
 * <p><b>C counterpart:</b> {@code room_parser} in {@code generate.c}, run as the second of the
 * three parsers in {@code run_template_parser}. Its nine {@code parse_room_*} handlers,
 * registered by {@code init_parse_room}, are performed by {@link RoomProfileAssembler}, as is the
 * building of the list that {@code finish_parse_room} hands to the global {@code room_templates};
 * {@code run_parse_room} ({@code parse_file_quit_not_found}) is the file open inside
 * {@link GrammarDriver}, where a missing file is an {@link IOException} for the caller to turn
 * into a fatal error. This class itself only wires the grammar to the driver, so it has no C logic
 * of its own to mismatch.
 *
 * <p><b>Not ported here:</b> C's {@code parse_file} looks for a customised
 * {@code room_template.txt} in the user directory before the game-data one; this reader opens
 * exactly the path it is given, so choosing between the two is the caller's job. C's
 * {@code cleanup_room}, which frees the list, has no counterpart because the garbage collector does
 * that.
 *
 * <p><b>Order of the result:</b> the list is in reverse file order, because
 * {@link RoomProfileAssembler} prepends each template, as {@code parse_room_name} does by pointing
 * the new record's {@code next} at the previous head. {@link #extract} itself keeps file order.
 *
 * <p><b>Where the Java differs from C</b> (the grammar half is recorded in
 * {@code docs/grammar_issues.md}, the assembler half in {@code docs/Assembler_Issues.md}): C
 * registers nine independent one-line directives, so after {@code name:} the other eight come in
 * any order, each optional and repeatable. {@code RoomProfileGrammar} does the same: a record is a
 * {@code name:} followed by any mix of the other eight, and a file is any number of records,
 * including none. A directive left out is C's zero, a repeated {@code flags:} line adds to the
 * earlier ones, {@code D:} lines append in file order whatever lies between them, and a repeated
 * number or {@code tval:} keeps its last text.
 *
 * <p>The differences that remain are these. C checks {@code type:}, {@code rows:},
 * {@code columns:}, {@code doors:} and {@code tval:} as each line is read, so a bad value stops the
 * load even when a good one follows; the grammar hands the assembler only the last text of each, so
 * that case loads (parked in {@code docs/Parked.md}, pinned by
 * {@code aBadFirstValueOfARepeatedDirectiveIsLostHereWhereCRefusesIt}). A hexadecimal row count
 * and a field after a value are refused here where C reads or ignores them. A bare {@code flags:}
 * line loads here with no flags, where C refuses it as a missing required {@code str} (parked in
 * {@code docs/Parked.md}, pinned by {@code aBareFlagsLineLoadsWithNoFlagsHereWhereCRefusesIt}).
 *
 * <p>A {@code flags:} line is not one of the differences: C splits it with {@code strtok(" |")},
 * and {@code RoomProfileLexer} does the same, so any run of blanks and bars separates two flags.
 *
 * <p><b>Errors:</b> as in C, where every {@code PARSE_ERROR_*} result stops the load, the first
 * error stops it here and nothing is returned. A syntax error is thrown from {@link #extract} as a
 * {@code ParseCancellationException}, and a record the assembler refuses is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here.
 *
 * <p>Class RoomProfileReader coded before 260915, commented in full on 261019, updated on 261105
 * for the removal of the soft-error path and the {@code record-count:} header, comments updated on
 * 261119 for the optional, repeatable directives, and on 261212 for the {@code flags:} separator,
 * the bare {@code flags:} line and the readers that do not use {@link GrammarDriver}, and on
 * 261212 again for the user-directory file and {@code cleanup_room}.
 *
 * @author Rowan Crowther
 */
public class RoomProfileReader implements Reader<RoomTemplate> {
    /**
     * Logger handed to {@link GrammarDriver#run}, explicitly scoped to
     * {@code RoomProfileReader.class} rather than inferred, so an I/O failure opening the data file
     * is reported under this reader's name. C has no counterpart: it reports a missing file through
     * {@code quit()}.
     *
     * <p>Field logger coded before 260915, commented in full on 261019.
     */
    private static final Logger logger = LogManager.getLogger(RoomProfileReader.class);

    /**
     * Parse the file and return just the assembled room templates, unwrapped from the
     * {@link ParseResult} that {@link #parseWithResults} gives.
     *
     * <p>Any error throws exactly as it does there, so there is no partial result, as in C. The C
     * counterpart is the {@code room_parser} run as a whole ({@code generate.c}).
     *
     * <p>Function parse coded before 260915, commented in full on 261019, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the data file to parse
     * @return every room template in the file, in reverse file order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<RoomTemplate> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * The one grammar-specific step {@link GrammarDriver} cannot perform itself: run the parser's
     * {@code file} rule and pull the raw records out of its result.
     *
     * <p>Ordering is deliberate. {@link ParseErrors#throwIfAny()} fires straight after the parse, so
     * a hard grammar or lexer error fails closed with a {@code ParseCancellationException} before
     * any record is used. The records come back in file order, and the grammar's own
     * {@code ArrayList} is copied so the caller owns the result. {@link RoomProfileAssembler} then
     * type-checks them, and is where the order becomes C's.
     *
     * <p>Function extract coded before 260915, commented in full on 261019, updated on 261105 for
     * the removal of the soft-error path and the {@code record-count:} header.
     *
     * @param parser       the constructed parser, ready to run its entry rule
     * @param errorCatcher the installed error listener; {@link ParseErrors#throwIfAny()} must run
     *                     before the records are read out, so a lexer/parser failure aborts here
     *                     rather than handing back a partially-built list
     * @return the raw parse records, in file order
     */
    private static List<RoomProfileParseRecord> extract(
            @NotNull RoomProfileGrammar parser,
            @NotNull ParseErrors errorCatcher) {
        RoomProfileGrammar.FileContext output = parser.file();
        List<RoomProfileParseRecord> result = output.records;
        errorCatcher.throwIfAny();
        
        return new ArrayList<>(result);
    }

    /**
     * Parses {@code filename} and returns the assembled templates, in reverse file order, wrapped
     * in a {@link ParseResult}.
     *
     * <p>A missing or unreadable file is an {@link IOException} (C: {@code parse_file_quit_not_found}
     * quits). A hard grammar or lexer error throws a {@code ParseCancellationException}. Every
     * problem {@link RoomProfileAssembler} finds (a size over the {@code room template} builder's
     * cap, a negative unsigned number, an unknown {@code tval:} or flag) throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, as C stops on a
     * {@code PARSE_ERROR_*} ({@code run_parser} reports it with {@code print_error} and quits). The
     * layout is not one of those problems: as in C, a ragged one, or
     * one whose line count differs from {@code rows:}, loads. No result is returned for a file
     * that fails.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261019, updated on
     * 261105 for the removal of the soft-error path, comments updated on 261212 for the layout.
     *
     * @param filename the data file to parse
     * @return every room template in the file, in reverse file order
     * @throws IOException if the file cannot be read
     */
    public ParseResult<RoomTemplate> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                RoomProfileLexer::new,
                RoomProfileGrammar::new,
                RoomProfileReader::extract,
                new RoomProfileAssembler(), logger);
    }
}
