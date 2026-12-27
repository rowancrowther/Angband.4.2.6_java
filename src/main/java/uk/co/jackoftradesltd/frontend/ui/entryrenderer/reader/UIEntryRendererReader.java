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

package uk.co.jackoftradesltd.frontend.ui.entryrenderer.reader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.antlr4.uientryrenderer.UIEntryRendererGrammar;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.antlr4.uientryrenderer.UIEntryRendererLexer;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.assembler.UIEntryRendererAssembler;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.assembler.UIEntryRendererParseRecord;

import java.io.IOException;
import java.util.List;

/**
 * First stage of the {@code ui_entry_renderer.txt} pipeline: drives the ANTLR-generated
 * {@link UIEntryRendererLexer} and {@link UIEntryRendererGrammar}, and hands the raw text of each
 * record to the {@link UIEntryRendererAssembler} as a {@link UIEntryRendererParseRecord}. It
 * implements the shared {@link Reader} contract and is the thin handwritten boundary between the
 * generated grammar code and the game.
 *
 * <p>The C original is {@code ui-entry-renderers.c}, where {@code init_parse_ui_entry_renderer}
 * registers one callback per directive ({@code parse_renderer_name}, {@code parse_renderer_code},
 * {@code parse_renderer_colors}, {@code parse_renderer_labelcolors}, {@code parse_renderer_symbols},
 * {@code parse_renderer_ndigit}, {@code parse_renderer_sign}) and
 * {@code finish_parse_ui_entry_renderer} applies the backend defaults afterwards. Here the split
 * is different: this class and the grammar do the parsing, holding text only, while the assembler
 * does the {@code code} and {@code sign} lookups, the {@code ndigit} range check and the defaulting.
 *
 * <p>What this class itself stands for is {@code run_parse_ui_entry_renderer}, which is one call to
 * {@code parse_file} ({@code datafile.c}) on {@code ui_entry_renderer}. C tries a copy in the user
 * directory first; this reader opens only the path it is given, and that difference is parked in
 * {@code docs/Parked.md}. A file with no records is clean and gives an empty list, as in C.
 *
 * <p>Every error is fatal, as in C, where {@code run_parser} quits on the first bad line. A grammar
 * or lexer error makes {@link GrammarDriver#run} throw a {@code ParseCancellationException} before
 * any record is assembled. A record the assembler refuses throws a {@code DataFileParseException}.
 * Either way nothing is returned, so no partial list of renderers ever reaches the caller.
 *
 * <p>The directives C accepts that this reader cannot carry ({@code combine}, {@code units},
 * {@code combined-renderer}), the fixed directive order and the mandatory {@code code} are parked,
 * in {@code docs/Parked.md}; none of them is reached by the shipped file. The mandatory
 * {@code code} also limits the merge of a repeated {@code name}: the assembler merges the two
 * blocks as C does, but a second block with no {@code code:} line is a syntax error before it gets
 * there.
 *
 * <p>Class UIEntryRendererReader coded before 260929, commented in full on 260929, updated on
 * 261105 for the removal of the soft-error path and the {@code record-count:} header, and on 261227
 * once {@code extract} became a lambda, for the merge the assembler now does, and for the C
 * cross-reference.
 *
 * @author Rowan Crowther
 */
public class UIEntryRendererReader implements Reader<UIEntryRenderer> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * class's name before rethrowing it. Lexer and grammar errors are logged by {@code ParseErrors},
     * and a refused record by {@link UIEntryRendererAssembler}, each under its own name.
     *
     * <p>Field logger coded before 260929, commented in full on 260929, corrected on 261227 for
     * what is logged here.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Reads {@code filename} and returns the resolved renderers. It is exactly
     * {@code parseWithResults(filename).items()}, and any grammar, lexer or assembler error
     * throws out of it, as from {@link #parseWithResults}. C has no counterpart of its own: it is the
     * {@link Reader} contract's shorter form of {@code run_parse_ui_entry_renderer}.
     *
     * <p>Function parse coded before 260929, commented in full on 260929, updated on 261105 for the
     * removal of the soft-error path, and on 261227 for the C cross-reference.
     *
     * @param filename the path of the data file, normally {@code lib/gamedata/ui_entry_renderer.txt}
     * @return the renderers read from the file, in file order, never null
     * @throws IOException when the file cannot be read or does not exist
     */
    @NotNull
    @Contract("_ -> !null")
    @Override
    public List<UIEntryRenderer> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Reads {@code filename} through {@link GrammarDriver#run}, wiring in the generated lexer and
     * grammar, a lambda that runs the {@code file} rule and returns its records, and a new
     * {@link UIEntryRendererAssembler} as the second stage, and returns the renderers wrapped in a
     * {@link ParseResult}.
     *
     * <p>Every error is fatal. A grammar or lexer error throws a
     * {@code ParseCancellationException} from {@link GrammarDriver#run}. An assembler rejection,
     * such as an unknown {@code code}, an unknown {@code sign} or an {@code ndigit} below 1, throws
     * a {@code DataFileParseException}. A result is only returned when every record loaded.
     *
     * <p>Function parseWithResults coded before 260929, commented in full on 260929, updated on
     * 261105 for the removal of the soft-error path, and on 261227 once {@code extract} became a
     * lambda.
     *
     * @param filename the path of the file being parsed
     * @return a {@link ParseResult} holding every {@link UIEntryRenderer} in the file, in file order
     * @throws IOException when the file cannot be read or does not exist
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the parse raised any lexer or
     *                                                              grammar error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if the assembler refuses
     *                                                                      a record
     */
    @NotNull
    @CheckReturnValue
    public ParseResult<UIEntryRenderer> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                UIEntryRendererLexer::new,
                UIEntryRendererGrammar::new,
                parser -> parser.file().renderers,
                new UIEntryRendererAssembler(), logger);
    }
}