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
import uk.co.jackoftradesltd.backend.parser.grammars.terrainfeature.TerrainFeatureGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.terrainfeature.TerrainFeatureLexer;
import uk.co.jackoftradesltd.backend.parser.terrainfeature.TerrainFeatureAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.cave.Feature;

import java.io.IOException;
import java.util.List;

/**
 * Reads {@code terrain.txt} into {@link Feature}s by driving {@code TerrainFeatureLexer} and
 * {@code TerrainFeatureGrammar}, the hand-written bridge between the generated parser and the game.
 * It stands in for {@code feat_parser} in the C original's {@code init.c}: {@code init_parse_feat}
 * (the sixteen directives from {@code code} to {@code resist-flag}, which the grammar's
 * {@code terrain} rule takes), {@code run_parse_feat} (a single call to
 * {@code parse_file_quit_not_found}) and the list-building half of {@code finish_parse_feat}.
 *
 * <pre>
 *   terrain.txt
 *     &rarr; TerrainFeatureLexer / TerrainFeatureGrammar  (ANTLR-generated)
 *     &rarr; TerrainFeatureParseRecord                    (raw-String DTO, one per record)
 *     &rarr; TerrainFeatureAssembler                      (resolves codes/flags, builds Feature)
 *     &rarr; ParseResult&lt;Feature&gt;
 * </pre>
 *
 * <p>The rest of C's work is done elsewhere. The {@code parse_feat_*} handlers and the look-string
 * half of {@code finish_parse_feat} are {@link TerrainFeatureAssembler}; the other half, the shop
 * numbers and {@code z_info->store_max}, is {@code TerrainDataLoader.loadTerrainFeatures()}, the
 * caller. {@code cleanup_feat} has no counterpart, as the garbage collector frees the features.
 *
 * <p>The features come back in file order, one per distinct {@code code:}: a repeated code is merged
 * into the feature its first record made, which keeps its place in the list, so the position is where
 * the code first appears. C allocates {@code f_info} with exactly {@code FEAT_MAX}
 * slots in {@code init_parse_feat} and files each record under its {@code code:}, so the table is in
 * {@code list-terrain.h} order whatever the file order and a code the file leaves out stays a zeroed
 * slot. The two agree for the shipped file, which has all 25 records in that order; for a shorter or
 * shuffled file the Java list has only the records it was given, and the missing code has no entry.
 *
 * <p>C quits on the first bad line, and so does this reader, with one difference in which line that
 * is: a lexer or grammar error is thrown from {@link GrammarDriver#run} as a
 * {@code ParseCancellationException}, and a value the assembler cannot resolve is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. The whole file is lexed and
 * parsed before any record is assembled, so a syntax error late in the file is reported ahead of an
 * unresolvable value earlier in it, where C stops at the earlier line. A directive ahead of the
 * first {@code code:} line is a syntax error too, as C's {@code PARSE_ERROR_MISSING_RECORD_HEADER}
 * is, because the grammar's {@code terrain} rule opens with the {@code code:} line. Neither
 * exception is caught here, and no features are returned. A file that cannot be opened is an
 * {@link IOException}, where C quits.
 *
 * <p>The grammar is stricter than C in three places, each a hard error where C loads the file, and
 * each part of the accepted "Numbers in every data file" deviation in
 * {@code docs/Accepted_Deviations.md}: a blank between the colon and the number of
 * {@code priority:} or {@code digging:}, text after either number ({@code priority:3x},
 * {@code digging:2x}), and a second field after either ({@code priority:3:x},
 * {@code digging:2:junk}). Everything else that used to differ now loads as C does: a record in any
 * order or with no {@code name:} or {@code graphics:} line, a repeated {@code graphics:} line (the
 * last wins), any run of blanks and bars between flags, an empty {@code flags:} line, a file with
 * no records, a hexadecimal or octal number, a second field after {@code resist-flag:} (ignored),
 * an unknown colour name (white) and an indented line. A repeated {@code walk-msg:},
 * {@code run-msg:}, {@code hurt-msg:}, {@code die-msg:}, {@code confused-msg:},
 * {@code look-prefix:} or {@code look-in-preposition:} line is joined to the earlier one, as C's
 * {@code string_append} does. The history is in {@code docs/grammar_issues.md}.
 *
 * <p>The invariant lex, parse and assemble skeleton lives in {@link GrammarDriver}: this class
 * supplies only the lexer and parser constructors, the lambda that pulls the parse records off the
 * {@code file} rule, and the assembler. Implementing {@link Reader} gives the readers a common
 * {@code parse(String)} entry point. The caller is a loader, here
 * {@code TerrainDataLoader.loadTerrainFeatures()}, the only one: like the other loaders with their
 * readers, it builds a {@code TerrainReader} and calls {@link #parseWithResults} directly.
 *
 * <p>Class TerrainReader coded before 260915, commented in full on 261019, updated on 261105 for
 * the removal of the soft-error path and the {@code record-count:} header, and on 261212 for the
 * differences from C that have since closed, a repeated code's place in the list, the
 * {@code Reader} sentence, and which line is reported first, and on 261227 once {@code extract}
 * became a lambda, and on 261228 for the number shapes both directives refuse.
 *
 * @author Rowan Crowther
 */
public class TerrainReader implements Reader<Feature> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * reader's name, with the offending filename, before rethrowing it. The reader itself never logs.
     *
     * <p>Field logger coded before 260915, commented in full on 261019.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * {@link Reader} entry point: reads {@code filename} and returns the assembled features, one per
     * distinct code in the order each first appears, unwrapped from the {@link ParseResult} that
     * {@link #parseWithResults} gives. Any error throws exactly as it does there, as C quits.
     *
     * <p>Function parse coded before 260915, commented in full on 261019, updated on 261105 for
     * the removal of the soft-error path, and on 261212 for a repeated code's place in the list.
     *
     * @param filename the terrain data file to read
     * @return one feature per distinct code, in the order each code first appears
     * @throws IOException if the file cannot be opened or read
     */
    @NotNull
    @Override
    public List<Feature> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Reads {@code filename} and returns the assembled {@link Feature}s wrapped in a
     * {@link ParseResult}. This is the Java form of C's {@code run_parse_feat} followed by the
     * list-building half of {@code finish_parse_feat}, and the entry point
     * {@code TerrainDataLoader.loadTerrainFeatures()} uses. {@link GrammarDriver#run} does the lex,
     * parse, extract and assemble.
     *
     * <p>As C quits on a code, mimic, flag, resist flag or number it cannot resolve, or on a second
     * {@code name:} for the same code ({@code PARSE_ERROR_REPEATED_DIRECTIVE}), the assembler throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException} there. A repeated
     * {@code code:} alone is not an error: as in C, where {@code parse_feat_code} points at the same
     * {@code f_info} slot, the assembler merges the records into one feature. An unknown colour is
     * not an error either: it is drawn white, as C's {@code color_text_to_attr} does. No result is
     * returned for a file that fails. A file that cannot be opened is an {@link IOException}, where
     * C's {@code parse_file_quit_not_found} quits.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261019, updated on
     * 261105 for the removal of the soft-error path, and on 261212 for repeated codes, unknown
     * colours and the order of the list, and on 261228 for the {@code @NotNull} return.
     *
     * @param filename the terrain data file to read
     * @return one feature per distinct code, in the order each code first appears
     * @throws IOException if the file cannot be opened or read
     */
    public @NotNull ParseResult<Feature> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                TerrainFeatureLexer::new,
                TerrainFeatureGrammar::new,
                parser -> parser.file().features,
                new TerrainFeatureAssembler(),
                logger);
    }

}
