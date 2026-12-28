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
import uk.co.jackoftradesltd.backend.parser.grammars.trap.TrapGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.trap.TrapLexer;
import uk.co.jackoftradesltd.backend.parser.trap.TrapAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.cave.TrapKind;

import java.io.IOException;
import java.util.List;

/**
 * Reads {@code trap.txt} into {@link TrapKind}s (traps, runes, glyphs, decoys, door locks and webs)
 * by driving {@code TrapLexer} and {@code TrapGrammar}, the hand-written bridge between the
 * generated parser and the game. It stands in for {@code trap_parser} in the C original's
 * {@code init.c}: {@code init_parse_trap} (every directive of the file, from {@code name} to
 * {@code msg-xtra}, which the grammar's {@code trapRecord} rule takes), {@code run_parse_trap} (a
 * single call to {@code parse_file_quit_not_found}) and the list-building half of
 * {@code finish_parse_trap}.
 *
 * <p>The rest of C's work is done elsewhere. The {@code parse_trap_*} handlers are
 * {@link TrapAssembler} and {@code EffectAssembler}: they resolve the colour, the {@code TRF_} flags,
 * the {@code OF_} save flags, the {@code visibility:} dice and both effect lists.
 * {@code cleanup_trap} has no counterpart, as the garbage collector frees the kinds. The caller is
 * {@code TerrainDataLoader.loadTraps()}, which also refuses a list whose first kind is not
 * {@code no trap}.
 *
 * <p>The kinds come back in file order, which is C's {@code trap_info} order: {@code parse_trap_name}
 * pushes each record on the front of a list, and {@code finish_parse_trap} copies the list into the
 * array from the back, so the first record in the file is {@code tidx} 0. {@link TrapAssembler} numbers
 * {@code trapKindIndex} by position. C also allocates one blank element after the last kind and counts
 * {@code z_info->trap_max} without it; the Java list holds only real kinds and its size is that count,
 * the accepted deviation recorded on {@code TerrainDataLoader.loadTraps()}.
 *
 * <p>Every error is fatal, as in C, which quits: a lexer or grammar error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a value the assembler
 * refuses is thrown as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}.
 * Neither is caught here, and no kinds are returned. A file that cannot be opened is an
 * {@link IOException}, where C quits. Two things about the load differ from C's {@code parse_file},
 * which runs each line's handler as it reads. It reports the first bad line, whereas this reader
 * parses the whole file before assembling, so a syntax error anywhere in the file is the one
 * reported even when an earlier line holds a refused value (accepted,
 * {@code docs/Accepted_Deviations.md}, "Load order in every data file"). And {@code parse_file}
 * tries a customized {@code trap.txt} in the user directory before the gamedata one, where this
 * reader opens only the path it is given, which {@code TerrainDataLoader.loadTraps()} builds from
 * the gamedata directory.
 *
 * <p>The reader takes and refuses the same lines as C in almost every case: a record with only a
 * {@code name:} line, a colon in the description, flags separated by a space, an empty
 * {@code flags:} line, {@code effect-yx-xtra:}, a {@code dice:}, {@code dice-xtra:} or
 * {@code expr:} with no effect before it, a file with no record, and {@code effect-msg:} (which C
 * has no directive for) all behave as C does. Five differences are pinned in
 * {@code TrapReaderTest}: a space inside the {@code visibility:} dice is refused where C skips it
 * ({@code docs/grammar_issues.md}); {@code dice:garbage} before any effect is refused where C drops
 * it ({@code docs/Accepted_Deviations.md}); a colon after the {@code graphics:} colour makes it
 * white where C cuts the value there, and a bare {@code save:} loads where C refuses it
 * ({@code docs/Parked.md}); and an {@code expr:} on a dice string with no variable loads where C
 * refuses it, because that check waits for the roll engine. The {@code appear:} numbers differ too:
 * a hexadecimal one ({@code appear:0x1:2:3}, {@code docs/Parked.md}), a blank before one and text
 * after one ({@code appear:1x:2:3}, {@code docs/Accepted_Deviations.md}, "Numbers in every data
 * file") are refused where C reads the number.
 *
 * <p>Class TrapReader coded before 260915, commented in full on 261018, updated on 261105 for the
 * removal of the soft-error path and the {@code record-count:} header, and for the assembler now
 * refusing negative {@code appear:} values and sentinel flags, and on 261212 for the paragraph on
 * the differences from C, and again on 261212 for the load order and the user-directory copy, and
 * on 261227 once {@code extract} became a lambda, and on 261228 for spelling and the
 * {@code appear:} numbers.
 *
 * @author Rowan Crowther
 */
public class TrapReader implements Reader<TrapKind> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * reader's name before rethrowing it. The reader itself never logs.
     *
     * <p>Field logger coded before 260915, commented in full on 261018.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Reads {@code filename} and returns the assembled trap kinds in file order, unwrapped from the
     * {@link ParseResult} that {@link #parseWithResults} gives. Any error throws exactly as it does
     * there.
     *
     * <p>Function parse coded before 260915, commented in full on 261018, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the trap data file to read
     * @return every trap kind in the file, in file order
     * @throws IOException if the file cannot be opened or read
     */
    @Override
    public @NotNull List<TrapKind> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Reads {@code filename} and returns the assembled {@link TrapKind}s wrapped in a
     * {@link ParseResult}. This is the Java form of C's {@code run_parse_trap} followed by
     * {@code finish_parse_trap}, and the entry point {@code TerrainDataLoader.loadTraps()} uses.
     * {@link GrammarDriver#run} does the lex, parse, extract and assemble.
     *
     * <p>As C quits on a flag, save flag or effect it cannot resolve, or on a bad {@code appear:}
     * number, the assembler throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException} there; a non-numeric
     * number and a malformed {@code visibility:} are rejected by the lexer and thrown as a
     * {@code ParseCancellationException}. No result is returned for a file that fails. A file that
     * cannot be opened is an {@link IOException}, where C's {@code parse_file_quit_not_found}
     * quits.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261018, updated on
     * 261105 for the removal of the soft-error path, and on 261228 for the {@code @NotNull} return
     * and the unknown effect.
     *
     * @param filename the trap data file to read
     * @return every trap kind in the file, in file order
     * @throws IOException if the file cannot be opened or read
     */
    public @NotNull ParseResult<TrapKind> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                TrapLexer::new,
                TrapGrammar::new,
                parser -> parser.file().traps,
                new TrapAssembler(), logger);
    }
}
