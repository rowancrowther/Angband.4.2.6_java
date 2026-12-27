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

package uk.co.jackoftradesltd.frontend.ui.entrybase.reader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.entrybase.antlr4.uientrybase.UIEntryBaseGrammar;
import uk.co.jackoftradesltd.frontend.ui.entrybase.antlr4.uientrybase.UIEntryBaseLexer;
import uk.co.jackoftradesltd.frontend.ui.entrybase.assembler.UIEntryBaseAssembler;

import java.io.IOException;
import java.util.List;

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
 * {@code UIEntryReader}, and the assembler sets the flag. The grammar takes a narrower record than C
 * does; that is parked, in {@code docs/Parked.md}. So is the copy of a data file in the user
 * directory, which C's {@code parse_file} ({@code datafile.c}) opens in preference to the shipped one.
 * A file with no records is clean and gives an empty list, as in C.
 *
 * <p>Class UIEntryBaseReader coded before 261227, commented in full on 261227.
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
     * Reads {@code filename} and returns the template entries. It is exactly
     * {@code parseWithResults(filename).items()}, and any lexer, grammar or assembler error is
     * thrown out of it, as from {@link #parseWithResults}.
     *
     * <p>Function parse coded before 261227, commented in full on 261227.
     *
     * @param filename the path of the data file, normally {@code lib/gamedata/ui_entry_base.txt}
     * @return the template entries, one per distinct name in order of first appearance, never null
     * @throws IOException if the file cannot be read or does not exist
     */
    @NotNull
    @Contract("_ -> !null")
    @Override
    public List<UIEntry> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Runs the full lexer &rarr; parser &rarr; assembler pipeline for
     * {@code ui_entry_base.txt} through {@link GrammarDriver#run} and returns the
     * assembled entries. This is the method {@link #parse(String)} delegates to.
     * Every error is fatal and none is caught here: a syntax error is thrown as a
     * {@code ParseCancellationException} by {@link GrammarDriver#run}, and a record the
     * assembler refuses as a {@code DataFileParseException}.
     *
     * <p>Method parseWithResults coded before 261104, commented in full on 261104
     * for the removal of the soft-error path, updated on 261227 once {@code extract}
     * became a lambda and for the merge of a repeated name.
     *
     * @param filename the name of the file to parse
     * @return a {@link ParseResult} carrying the assembled {@code TEMPLATE_ONLY}
     * {@link UIEntry} objects, one per distinct name in order of first appearance;
     * a repeated name edits the earlier entry, as in C
     * @throws IOException if the file cannot be found or its {@code CharStream}
     *                     cannot be created
     */
    public ParseResult<UIEntry> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                UIEntryBaseLexer::new,
                UIEntryBaseGrammar::new,
                parser -> parser.file().uiEntryBases,
                new UIEntryBaseAssembler(), logger);
    }
}