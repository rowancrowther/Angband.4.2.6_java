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
import uk.co.jackoftradesltd.backend.parser.grammars.itemobject.ItemObjectGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.itemobject.ItemObjectLexer;
import uk.co.jackoftradesltd.backend.parser.itemobject.ItemObjectAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/object.txt} into {@link ObjectKind} objects - the table of item
 * <em>kinds</em> (a Wooden Torch, a Potion of Cure Light Wounds, a Dagger) that every object in the
 * game is made from. It is the thin hand-written bridge between the generated
 * {@code ItemObjectLexer} / {@code ItemObjectGrammar} pair and the game, plugged into the shared
 * {@link GrammarDriver} pipeline and implementing the common {@link Reader} contract.
 * <p>
 * It stands in for {@code object_parser} in {@code obj-init.c}:
 * <ul>
 *   <li>{@code init_parse_object} and the {@code parse_object_*} handlers become the grammar plus
 *       {@link ItemObjectAssembler}: the grammar collects each record's raw text, and the assembler
 *       resolves the tval, base, colour, flags, {@code values:} entries, brands, slays, curses and
 *       effects and turns the numbers and dice into ints and {@code Random}s;</li>
 *   <li>{@code run_parse_object} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_object} becomes the list handed back, one {@link ObjectKind} per
 *       {@code name:} block. Of what C does there, the merging of the base's kind flags into each
 *       kind is done in {@link ItemObjectAssembler}; the numbering is done by
 *       {@code ObjectDataLoader.loadItemObjects}, which registers each kind through
 *       {@code ObjectRegistry.addObjectKind} (the next sval under its base and its index in the
 *       table) and then calls {@code ObjectRegistry.updateObjectBaseKindMax} for C's
 *       {@code ordinary_kind_max}. A kind straight out of this reader therefore still has sval 0
 *       and index 0;</li>
 *   <li>{@code cleanup_object}, the fourth member of C's {@code object_parser} record, frees the
 *       names, texts, brand, slay and curse arrays and effect chains of {@code k_info}. It has no
 *       Java counterpart: the garbage collector reclaims the kinds.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the lambda that runs the {@code file} rule and returns its parse records, and the
 * assembler - and owns the logger.
 * <p>
 * <strong>List order.</strong> The list is in file order, which is {@code k_info} order:
 * {@code parse_object_name} pushes each record on the head of a chain, but
 * {@code finish_parse_object} starts at that head with the highest index and counts down, so the
 * first record in the file is {@code kidx} 0. (The sibling readers whose C lists run last-first,
 * such as {@code SlayReader}, are the opposite case.) The first four records of the shipped file
 * are the sentinels {@code <pile>}, {@code <unknown item>}, {@code <unknown treasure>} and
 * {@code <curse object>}; they load like any other record, and {@code ObjectDataLoader} picks the
 * ones it needs out afterwards.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the assembler
 * refuses (an unknown tval, flag, value name, element, brand, slay or curse, an effect that does
 * not resolve, an {@code alloc:} depth at or beyond the {@code int} limits, or a number or dice
 * string that does not parse) is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here. A
 * colour that does not resolve is not an error; it becomes white, as in C.
 * <p>
 * As in C, the directives after {@code name:} come in any order, and a record may be its
 * {@code name:} line alone. A repeated scalar directive overwrites the earlier one, while
 * {@code flags:}, {@code values:}, {@code slay:}, {@code brand:}, {@code curse:},
 * {@code effect:}, {@code msg:}, {@code vis-msg:} and {@code desc:} accumulate (the three texts
 * are joined with no separator). A dice directive the record leaves out is a zero
 * {@code Random}, as C's zeroed record holds a zero {@code struct random}.
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>The list is base 0 and holds only real records: no blank slot at the end, which is where
 *       C keeps it. This is the accepted deviation recorded in the registry's class block, so the
 *       count is the plain record count, one lower than C's {@code k_max}.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} would look for a
 *       customized copy in the user directory first.</li>
 * </ul>
 *
 * <p>Class ItemObjectReader coded before 260915, commented in full on 261017, updated on 261105 for
 * the removal of the soft-error path, updated on 261211 to move the name-only record and the zero
 * dice out of the differences from C, re-checked against {@code obj-init.c} on 261211 and
 * {@code cleanup_object} added to the list above, and on 261227 once {@code extract} became a
 * lambda, and on 261228 for the full list of refusals.
 *
 * @author Rowan Crowther
 */
public class ItemObjectReader implements Reader<ObjectKind> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code object.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it: {@code ParseErrors} logs each syntax error,
     * and the assembler, or a helper it calls, logs each refused record, before throwing to the
     * caller.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, and on 261228 for where syntax and assembler errors are
     * logged.
     */
    private final static Logger logger = LogManager.getLogger();

    /**
     * Parse the given file and return just the assembled kinds, in file order, unwrapped from the
     * {@link ParseResult} that {@link #parseWithResults} gives. Satisfies the {@link Reader}
     * contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the object data file to read
     * @return every {@link ObjectKind} in the file, in file order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<ObjectKind> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the given file, returning the assembled {@link ObjectKind} list (in file order) wrapped
     * in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_object} and the {@code parse_object_*}
     * handlers in {@code obj-init.c}: it wires {@code ItemObjectLexer}, {@code ItemObjectGrammar},
     * the {@code file} rule lambda and {@link ItemObjectAssembler} into {@link GrammarDriver#run}.
     * As C stops at the first error, so does this: a syntax error throws a
     * {@code ParseCancellationException}, and an unresolved tval, flag, value name, element, brand,
     * slay or curse, an effect that does not resolve, an {@code alloc:} depth at or beyond the
     * {@code int} limits, or a number or dice string that does not parse, throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and no result is
     * returned. An unreadable file is an {@link IOException}, the analogue of
     * {@code parse_file_quit_not_found}'s {@code quit()}.
     *
     * <p>Function parseWithResults coded before 260915, commented in full before 260915, provenance
     * stamp added on 260915, commented in full again on 261017, updated on 261105 for the removal
     * of the soft-error path, updated on 261211 to list an unknown element, and on 261227 once
     * {@code extract} became a lambda, and on 261228 for the {@code @NotNull} return and the full
     * list of refusals.
     *
     * @param filename the object data file to read
     * @return every object kind in the file, in file order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<ObjectKind> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                ItemObjectLexer::new,
                ItemObjectGrammar::new,
                parser -> parser.file().itemObjects,
                new ItemObjectAssembler(), logger);
    }
}
