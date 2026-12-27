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

package uk.co.jackoftradesltd.frontend.ui.entry.reader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.entry.antlr4.uientry.UIEntryGrammar;
import uk.co.jackoftradesltd.frontend.ui.entry.antlr4.uientry.UIEntryLexer;
import uk.co.jackoftradesltd.frontend.ui.entry.assembler.UIEntryAssembler;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/ui_entry.txt} into {@link UIEntry} objects, the thin
 * hand-written bridge between the generated grammar code and the game and the
 * Java port of the equivalent C data-file parser.
 * <p>
 * All the heavy lifting is delegated to {@link GrammarDriver#run}: this class
 * only supplies the three pieces the driver cannot know - the
 * {@link UIEntryLexer}/{@link UIEntryGrammar} constructors, the lambda
 * that pulls the parse records off the {@code file} parse tree, and the
 * {@link UIEntryAssembler} that resolves them into domain objects. It implements
 * the shared {@link Reader} contract so callers can treat every data file
 * uniformly.
 * <p>
 * <strong>Relation to the C original.</strong> There is no single C function this class
 * ports. In {@code ui-entry.c} the {@code ui_entry_parser} {@code file_parser} bundles the
 * directive registration ({@code init_parse_ui_entry}, which here is the
 * {@code UIEntryGrammar} itself), the two-file run ({@code run_parse_ui_entry}) and the
 * finishing pass ({@code finish_parse_ui_entry}). This class covers only the second half of
 * {@code run_parse_ui_entry}'s job: reading {@code ui_entry.txt}. The
 * {@code ui_entry_base.txt} read that C performs first is a separate boundary,
 * {@code UIEntryBaseReader}, and the ordering between the two (bases first, then entries)
 * is enforced by {@code UIDataLoader}, not here. The assembler seeds its result list from the
 * entries already in {@code UIRegistry}, so a call to this reader is only meaningful after
 * the base file has been loaded.
 * <p>
 * C opens a copy of the file in the user directory in preference to the shipped one
 * ({@code parse_file} in {@code datafile.c}); this reader opens only the path it is given, and
 * that difference is parked in {@code docs/Parked.md}.
 *
 * <p>Class UIEntryReader coded before 260929, commented in full on 260929, updated on 261227 once
 * {@code extract} became a lambda and for the user-directory copy.
 *
 * @author Rowan Crowther
 */
public class UIEntryReader implements Reader<UIEntry> {
    /**
     * Logger handed to {@link GrammarDriver#run} so an IO failure while reading
     * {@code ui_entry.txt} is logged under this reader's name. Lexer and grammar errors are logged by
     * {@code ParseErrors}, and a refused record by {@link UIEntryAssembler}, each under its own name.
     *
     * <p>Field logger coded before 260929, commented in full on 261227.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Parse the file into assembled {@link UIEntry} objects, unwrapping the
     * {@link ParseResult} that {@link #parseWithResults} returns. Every error
     * is thrown, as there. It is the {@link Reader} contract's shorter form and
     * has no C function of its own.
     *
     * <p>Method parse coded before 260929, commented in full on 260929,
     * updated on 261104 for the removal of the soft-error path, and on 261227 for
     * the order of the list and the parse errors it throws.
     *
     * @param filename the path of the {@code ui_entry.txt} data file to read.
     * @return the entries already in {@code UIRegistry} plus those assembled from
     * the file, sorted by name as C's {@code entries[]} is.
     * @throws IOException if the file cannot be read.
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the parse raised any lexer or
     *                                                              grammar error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if the assembler refuses
     *                                                                      a record
     */
    @Override
    public @NotNull List<UIEntry> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the file and return the assembled {@link UIEntry} objects wrapped
     * in a {@link ParseResult}, by driving it through {@link GrammarDriver#run}.
     * <p>
     * Every error is fatal and none is caught here, mirroring C's
     * {@code parse_file} returning non-zero, which {@code run_parse_ui_entry}
     * ({@code ui-entry.c}) passes straight back to {@code run_parser}. A syntax error is thrown as a
     * {@code ParseCancellationException} by {@link GrammarDriver#run}; an entry the
     * assembler refuses is thrown as a {@code DataFileParseException}. A
     * result is only returned for a clean file. A file with no entries is
     * clean, as in C, and gives back only the entries already registered.
     *
     * <p>Method parseWithResults coded before 260929, commented in full on 260929,
     * updated on 261104 for the removal of the soft-error path, and on 261227 once
     * {@code extract} became a lambda and for the file with no entries.
     *
     * @param filename the path of the {@code ui_entry.txt} data file to read.
     * @return the entries already in {@code UIRegistry} plus those assembled from
     * the file, sorted by name as C's {@code entries[]} is.
     * @throws IOException if the file cannot be read.
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the parse raised any lexer or
     *                                                              grammar error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if the assembler refuses
     *                                                                      a record
     */
    public @NotNull ParseResult<UIEntry> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                UIEntryLexer::new,
                UIEntryGrammar::new,
                parser -> parser.file().entries,
                new UIEntryAssembler(), logger);
    }
}