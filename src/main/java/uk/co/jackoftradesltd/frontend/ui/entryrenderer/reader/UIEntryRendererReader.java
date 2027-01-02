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

package uk.co.jackoftradesltd.frontend.ui.entryrenderer.reader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.CheckReturnValue;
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

/**
 * First stage of the {@code ui_entry_renderer.txt} pipeline: drives the ANTLR-generated
 * {@link UIEntryRendererLexer} and {@link UIEntryRendererGrammar}, and hands the raw text of each
 * record to the {@link UIEntryRendererAssembler} as a {@link UIEntryRendererParseRecord}. It
 * implements the shared {@link Reader} contract and is the thin handwritten boundary between the
 * generated grammar code and the game.
 *
 * <p>The C original is {@code ui-entry-renderers.c}, where {@code init_parse_ui_entry_renderer}
 * registers ten directives, each with its own {@code parse_renderer_*} callback: {@code name},
 * {@code code}, {@code combine}, {@code colors}, {@code labelcolors}, {@code symbols},
 * {@code ndigit}, {@code sign}, {@code units} and {@code combined-renderer}. The grammar here takes
 * seven of them; {@code combine}, {@code units} and {@code combined-renderer} are left out.
 * {@code finish_parse_ui_entry_renderer} applies the backend defaults afterwards. Here the split is
 * different: this class and the grammar do the parsing, holding text only, while the assembler does
 * the merge of a repeated name, the {@code code} and {@code sign} lookups, the {@code ndigit} range
 * check and the defaulting.
 *
 * <p>What this class itself stands for is {@code run_parse_ui_entry_renderer}, which is one call to
 * {@code parse_file} ({@code datafile.c}) on {@code ui_entry_renderer}. C tries a copy in the user
 * directory first; this reader opens only the path it is given, and that difference is parked in
 * {@code docs/Parked.md}. A file with no records is clean and gives an empty list, as in C.
 *
 * <p>Every error is fatal, as in C, where {@code run_parser} quits on a missing file or on the first
 * bad line. A missing file throws an {@code IOException}. A grammar or lexer error makes
 * {@link GrammarDriver#run} throw a {@code ParseCancellationException} before any record is
 * assembled. A record the assembler refuses throws a {@code DataFileParseException}. In each case
 * nothing is returned, so no partial list of renderers ever reaches the caller. Because the whole
 * file is parsed first, a syntax error is reported ahead of a refused value on an earlier line,
 * where C stops at the earlier line (accepted, in {@code docs/Accepted_Deviations.md}).
 *
 * <p>These differences from C are parked, in {@code docs/Parked.md}, and the shipped file reaches
 * none of them:
 * <ul>
 *   <li>C also takes {@code combine:}, {@code units:} and {@code combined-renderer:}, takes the
 *       directives after {@code name:} in any order, lets a directive be written twice in a block
 *       (the last line wins) and loads a block with no {@code code:}. Each of these is a syntax
 *       error here.</li>
 *   <li>C takes any text after {@code colors:} and {@code labelcolors:}, and reads {@code ndigit:}
 *       with {@code strtol} in base 0. Here a character that is not a colour letter, or an
 *       {@code ndigit:} such as {@code 0x2}, {@code +3} or {@code 3x}, is a syntax error. A blank at
 *       the end of a palette is dropped, where C reads it as one more colour, dark.</li>
 *   <li>C names the line it is reading when it refuses a value. Here the message names the
 *       {@code name:} line of the record.</li>
 * </ul>
 * The mandatory {@code code:} also limits the merge of a repeated {@code name}: the assembler merges
 * the two blocks as C does, but a second block with no {@code code:} line is a syntax error before
 * it gets there.
 *
 * <p>Class UIEntryRendererReader coded before 260929, commented in full on 270102, updated on
 * 261105 for the removal of the soft-error path and the {@code record-count:} header, on 261227
 * once {@code extract} became a lambda, for the merge the assembler now does, and for the C
 * cross-reference, and on 270102 for the full list of parked differences.
 *
 * @author Rowan Crowther
 */
public class UIEntryRendererReader implements Reader<UIEntryRenderer> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * class's name before rethrowing it. Lexer and grammar errors are logged by {@code ParseErrors},
     * and a refused record by {@link UIEntryRendererAssembler}, each under its own name.
     *
     * <p>Field logger coded before 260929, commented in full on 270102, corrected on 261227 for
     * what is logged here.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Reads {@code filename} through {@link GrammarDriver#run}, wiring in the generated lexer and
     * grammar, a lambda that runs the {@code file} rule and returns its records, and a new
     * {@link UIEntryRendererAssembler} as the second stage, and returns the renderers wrapped in a
     * {@link ParseResult}.
     *
     * <p>This is the Java form of {@code run_parse_ui_entry_renderer} ({@code ui-entry-renderers.c}),
     * one call to {@code parse_file} ({@code datafile.c}). C names the file itself and looks in the
     * user directory first; here the caller gives the path, and only that path is opened. The
     * records are appended in file order, as {@code parse_renderer_name} appends to C's array.
     *
     * <p>Every error is fatal. A grammar or lexer error throws a
     * {@code ParseCancellationException} from {@link GrammarDriver#run}. An assembler rejection,
     * such as an unknown {@code code}, an unknown {@code sign} or an {@code ndigit} below 1, throws
     * a {@code DataFileParseException}. A result is only returned when every record loaded.
     *
     * <p>Function parseWithResults coded before 260929, commented in full on 270102, updated on
     * 261105 for the removal of the soft-error path, and on 261227 once {@code extract} became a
     * lambda, and on 261228 when it replaced {@code parse} in {@link Reader}, and on 270102 for what
     * is returned for a repeated name.
     *
     * @param filename the path of the file being parsed
     * @return a {@link ParseResult} holding one {@link UIEntryRenderer} for each distinct name in the
     *         file, in the order the names first appear; empty for a file with no records
     * @throws IOException when the file cannot be read or does not exist
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the parse raised any lexer or
     *                                                              grammar error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if the assembler refuses
     *                                                                      a record
     */
    @NotNull
    @CheckReturnValue
    @Override
    public ParseResult<UIEntryRenderer> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                UIEntryRendererLexer::new,
                UIEntryRendererGrammar::new,
                parser -> parser.file().renderers,
                new UIEntryRendererAssembler(), logger);
    }
}