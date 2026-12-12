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
import uk.co.jackoftradesltd.backend.parser.grammars.objectbase.ObjectBaseGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.objectbase.ObjectBaseLexer;
import uk.co.jackoftradesltd.backend.parser.objectbase.ObjectBaseAssembler;
import uk.co.jackoftradesltd.backend.parser.objectbase.ObjectBaseParseRecord;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.objects.ObjectBase;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads {@code lib/gamedata/object_base.txt} into {@link ObjectBase} objects - the per-tval
 * defaults (display colour, breakage chance, maximum stack size, shared kind flags and hated
 * elements) that every object kind of that type inherits. It is the thin hand-written bridge
 * between the generated {@code ObjectBaseLexer} / {@code ObjectBaseGrammar} pair and the game,
 * plugged into the shared {@link GrammarDriver} pipeline and implementing the common {@link Reader}
 * contract.
 * <p>
 * It stands in for {@code object_base_parser} in {@code obj-init.c}:
 * <ul>
 *   <li>{@code init_parse_object_base} and its handlers ({@code parse_object_base_defaults},
 *       {@code _name}, {@code _graphics}, {@code _break}, {@code _max_stack} and {@code _flags})
 *       become the grammar plus {@link ObjectBaseAssembler}. The grammar collects each record's raw
 *       text and folds the file-wide {@code default:} values into any record that left out its own
 *       {@code break:} or {@code max-stack:}, which is what C's {@code memcpy} of the defaults
 *       into each new record does. The assembler then resolves the tval name, the colour and the
 *       flag names, and turns the two numbers into ints;</li>
 *   <li>{@code run_parse_object_base} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_object_base} becomes the list handed back, one {@link ObjectBase} per
 *       {@code name:} block. C copies each record into {@code kb_info}, an array with one slot per
 *       tval, and frees the chain; here {@code ObjectDataLoader.loadObjectBases} hands the list to
 *       {@code ObjectRegistry}, which finds a base by walking it. C's {@code TV_MAX} range check on
 *       each record has no counterpart, because no tval name resolves outside the range;</li>
 *   <li>{@code cleanup_object_base}, which frees each name and {@code kb_info}, has no counterpart
 *       either: the list is garbage-collected.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the {@link #extract} step and the assembler - and owns the logger.
 * <p>
 * <strong>List shape and duplicate tvals.</strong> The list is in file order, followed by one
 * synthetic {@code TV_NONE} base that {@link ObjectBaseAssembler} always appends to stand in for a
 * zeroed {@code kb_info} slot, so the shipped file's 34 records come back as 35 bases. C's chain is
 * walked from its head, the last record, and each copy overwrites the slot for its tval, so when two
 * records name the same tval the <em>earlier</em> one is the one C keeps. The Java list keeps both,
 * but {@code ObjectRegistry.getBaseFromTVal} takes the first match, so a lookup by tval finds the
 * same base. Order matters nowhere else: a lookup by name also takes the first match.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link #extract} as a {@code ParseCancellationException}, and an error found by
 * {@link ObjectBaseAssembler} (an unknown tval or an unknown flag) is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. A {@code break:},
 * {@code max-stack:} or {@code default:} value that is not a number is a syntax error, not an
 * assembler error, because the lexer's integer token always holds a digit. Neither exception is
 * caught here, so no record is skipped and no partial list comes back.
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>C takes the directives in any order, leaves any of them out and lets a repeated one
 *       overwrite, and accepts any number of {@code default:} lines anywhere, each affecting only
 *       the records that follow it. The grammar does the same for the record directives: after
 *       {@code name:}, any of {@code graphics:}, {@code break:}, {@code max-stack:} and
 *       {@code flags:} may come in any order, each optional and repeatable, a repeated one
 *       overwriting and {@code flags:} lines accumulating. It takes any number of {@code default:}
 *       lines, or none, but only before the first {@code name:}; a {@code default:} line after
 *       that is a syntax error and costs the whole file (accepted deviation, parked; see "Object
 *       base" in {@code docs/Accepted_Deviations.md}). A {@code name:} line with no plural part or a
 *       {@code flags:} line as the last line of the file, with no final newline, loads as in C.</li>
 *   <li>The assembler agrees with C where it once did not: an unknown colour is white, an
 *       {@code IGNORE_} element flag sets the ignore bit, a default the file left out is 0 and the
 *       synthetic {@code TV_NONE} base, like a record with no plural part, has a {@code null} name.
 *       A number outside the range of an {@code int} is clamped where C wraps it; see
 *       {@link ObjectBaseAssembler} and {@code docs/Accepted_Deviations.md}.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} would look for a
 *       customized copy in the user directory first.</li>
 * </ul>
 *
 * <p>Class ObjectBaseReader coded before 260915, commented in full on 261028, updated on 261105
 * for the removal of the soft-error path, on 261119 for the grammar taking its directives in
 * any order and on 261212 for the end-of-file note on {@code name:} and {@code flags:}, the
 * non-number error channel, the spelling, the {@code TV_MAX} check and {@code cleanup_object_base}.
 *
 * @author Rowan Crowther
 */
public class ObjectBaseReader implements Reader<ObjectBase> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code object_base.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it: a syntax error is thrown to the caller without being
     * logged, and every assembler error is logged at fatal level by the class that throws it before
     * the exception leaves: {@link ObjectBaseAssembler} for a tval or flag it cannot resolve,
     * {@code ParseUtils} for a break chance or maximum stack it cannot read (a case the lexer's
     * integer token keeps from arising in practice).
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path and on 261212 for the assembler's logging, the field
     * becoming {@code private} and the number errors being logged by {@code ParseUtils}.
     */
    private static final Logger logger = LogManager.getLogger(ObjectBaseReader.class);

    /**
     * Parse the given file and return just the assembled bases, unwrapped from the
     * {@link ParseResult} that {@link #parseWithResults} gives. Satisfies the {@link Reader}
     * contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so a list
     * that comes back always ends in the synthetic {@code TV_NONE} base.
     *
     * <p>Function parse coded before 260915, commented in full on 261028, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the object-base data file to read
     * @return the assembled {@link ObjectBase} list, ending in the synthetic {@code TV_NONE} base
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<ObjectBase> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * The {@link GrammarDriver.Extractor} for this grammar: run the parser's {@code file} entry
     * rule, fail closed on any hard lexer/parser error, and hand back the raw
     * {@link ObjectBaseParseRecord}s, still holding unresolved text.
     * <p>
     * Ordering matters: {@link ParseErrors#throwIfAny()} must fire <em>after</em> the parse but
     * <em>before</em> the records are used, so a malformed file aborts with a
     * {@code ParseCancellationException} here rather than reaching the assembler. That covers the
     * cases where C returns a parser error too: a {@code graphics:}, {@code break:},
     * {@code max-stack:} or {@code flags:} line before any {@code name:} (C's
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER}), a {@code default:} label other than the two C
     * knows (C's {@code PARSE_ERROR_UNDEFINED_DIRECTIVE}) and a numeric directive with no number.
     * <p>
     * The records come back in file order, with the file-wide {@code default:} values already folded
     * into any record that omitted {@code break:} or {@code max-stack:}; that folding is done by the
     * grammar's {@code file} rule, not here. The copy at the end detaches the result from the parse
     * tree, so the returned list is the caller's to keep.
     *
     * <p>Function extract coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path and the {@code record-count:} header.
     *
     * @param parser       the generated ObjectBase parser, positioned at the start of the file
     * @param errorCatcher the live hard-error collector installed by the driver
     * @return the parsed {@link ObjectBaseParseRecord}s in file order
     */
    private static List<ObjectBaseParseRecord> extract(
            @NotNull ObjectBaseGrammar parser,
            @NotNull ParseErrors errorCatcher) {
        ObjectBaseGrammar.FileContext output = parser.file();
        List<ObjectBaseParseRecord> result = output.objectBaseList;
        errorCatcher.throwIfAny();

        return new ArrayList<>(result);
    }

    /**
     * Parse the given file, returning the assembled {@link ObjectBase} list (file order, then the
     * synthetic {@code TV_NONE} base) wrapped in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_object_base} and the
     * {@code parse_object_base_*} handlers in {@code obj-init.c}: it wires {@code ObjectBaseLexer},
     * {@code ObjectBaseGrammar}, {@link #extract} and {@link ObjectBaseAssembler} into
     * {@link GrammarDriver#run}. As C stops at the first error, so does this: a syntax error throws
     * a {@code ParseCancellationException} (a {@code break:}, {@code max-stack:} or {@code default:}
     * value that is not a number is one), and an unresolved tval or flag throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException} from
     * {@link ObjectBaseAssembler}, and no result is returned. An unreadable file is an
     * {@link IOException}, the analogue of {@code parse_file_quit_not_found}'s {@code quit()}. An
     * unknown colour is not an error: it is white, as in C.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261028, updated on
     * 261105 for the removal of the soft-error path and on 261212 for the non-number error channel.
     *
     * @param filename the object-base data file to read
     * @return every base in the file, in file order, then the synthetic {@code TV_NONE} base
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<ObjectBase> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                ObjectBaseLexer::new,
                ObjectBaseGrammar::new,
                ObjectBaseReader::extract,
                new ObjectBaseAssembler(), logger);
    }
}