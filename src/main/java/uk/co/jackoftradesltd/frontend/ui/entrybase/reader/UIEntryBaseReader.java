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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.frontend.ui.entrybase.reader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.entrybase.antlr4.uientrybase.UIEntryBaseGrammar;
import uk.co.jackoftradesltd.frontend.ui.entrybase.antlr4.uientrybase.UIEntryBaseLexer;
import uk.co.jackoftradesltd.frontend.ui.entrybase.assembler.UIEntryBaseAssembler;

import java.io.IOException;

/**
 * Loads {@code ui_entry_base.txt}, the templates that {@code ui_entry.txt} records name in their
 * {@code template:} line, into {@link UIEntry} objects. Each one is a plain {@link UIEntry} flagged
 * {@code ENTRY_FLAG_TEMPLATE_ONLY}, as in C, where bases and ordinary entries share one list.
 *
 * <p>This class only supplies the pieces {@link GrammarDriver#run} needs: the {@link UIEntryBaseLexer}
 * and {@link UIEntryBaseGrammar} constructors, the lambda that reads the records off the
 * {@code file} rule, and the {@link UIEntryBaseAssembler}. It does not register what it returns;
 * {@code UIDataLoader.loadUIEntryBases()} does that.
 *
 * <p>In C this is the first half of {@code run_parse_ui_entry} ({@code ui-entry.c}), which parses
 * {@code ui_entry_base.txt}, flags every entry so far as a template, and goes on to
 * {@code ui_entry.txt} with the same parser. Here the second file has its own reader,
 * {@code UIEntryReader}, and the assembler sets the flag. C goes on only if the first file parses
 * clean and {@code hatch_last_embryo} succeeds, as that last record is still held as an embryo. Here
 * the assembler completes every record as it reads it, and a failure throws, so
 * {@code ui_entry.txt} is never reached. The grammar takes a narrower record than C
 * does; that is parked, in {@code docs/Parked.md}. So is the copy of a data file in the user
 * directory, which C's {@code parse_file} ({@code datafile.c}) opens in preference to the shipped one.
 * A file with no records is clean and gives an empty list, as in C.
 *
 * <p>Class UIEntryBaseReader coded before 261227, commented in full on 270101.
 *
 * @author Rowan Crowther
 */
public class UIEntryBaseReader implements Reader<UIEntry> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * class's name before rethrowing it. Lexer and grammar errors are logged by {@code ParseErrors},
     * and a refused record by {@link UIEntryBaseAssembler}, each under its own name.
     *
     * <p>Field logger coded before 261227, commented in full on 261227.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Runs the full lexer &rarr; parser &rarr; assembler pipeline for
     * {@code ui_entry_base.txt} through {@link GrammarDriver#run} and returns the
     * assembled entries.
     * Every error is fatal and none is caught here: a syntax error is thrown as a
     * {@code ParseCancellationException} by {@link GrammarDriver#run}, and a record the
     * assembler refuses as a {@code DataFileParseException}.
     * <p>
     * The whole file must be records, comments and blank lines: the grammar's {@code file} rule ends
     * at the end of the file, so a stray line after the last record is a syntax error and is not
     * passed over. C's {@code parser_parse} ({@code parser.c}) refuses an unknown directive in the
     * same way. A missing file is an {@link IOException}, where {@code parse_file}
     * ({@code datafile.c}) returns {@code PARSE_ERROR_NO_FILE_FOUND} and {@code run_parser} quits.
     *
     * <p>The renderers must be in {@code UIRegistry} first, as the assembler looks each
     * {@code renderer:} name up there. C has the same order, set by the {@code pl[]} table in
     * {@code init.c}, but its unloaded renderer table is simply empty, so there every
     * {@code renderer:} line would be refused as an unknown name.
     *
     * <p>A repeated name edits the earlier entry, as in C. The order of the list is not C's:
     * {@code ui-entry.c} keeps its {@code entries[]} sorted by name throughout, where the sort here
     * waits until {@code UIEntryAssembler} has added the entries of {@code ui_entry.txt}.
     *
     * <p>Method parseWithResults coded before 261104, commented in full on 261104
     * for the removal of the soft-error path, updated on 261227 once {@code extract}
     * became a lambda and for the merge of a repeated name, on 261228 when it replaced
     * {@code parse} in {@link Reader}, and on 270101 for the load order, the order of the list,
     * the unchecked exceptions, the end of the file and a missing file.
     *
     * @param filename the path of the {@code ui_entry_base.txt} data file to read
     * @return a {@link ParseResult} carrying the assembled {@code TEMPLATE_ONLY}
     * {@link UIEntry} objects, one per distinct name in order of first appearance
     * @throws IOException if the file cannot be read
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the file has a lexer or
     *                                                              grammar error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if the assembler refuses
     *                                                                      a record
     * @throws IllegalArgumentException if the file has a record and the renderers have not been
     *                                  loaded
     */
    @Override
    public @NotNull ParseResult<UIEntry> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                UIEntryBaseLexer::new,
                UIEntryBaseGrammar::new,
                parser -> parser.file().uiEntryBases,
                new UIEntryBaseAssembler(), logger);
    }
}