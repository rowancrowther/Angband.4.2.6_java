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
import uk.co.jackoftradesltd.backend.parser.grammars.shape.ShapeGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.shape.ShapeLexer;
import uk.co.jackoftradesltd.backend.parser.shape.ShapeAssembler;
import uk.co.jackoftradesltd.backend.parser.shape.ShapeParseRecord;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.player.PlayerShape;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads {@code shape.txt} into {@link PlayerShape}s by driving {@code ShapeLexer} and
 * {@code ShapeGrammar}, the hand-written bridge between the generated parser and the game. It
 * stands in for {@code shape_parser} in the C original's {@code init.c}: {@code init_parse_shape}
 * (the directives {@code name}, {@code combat}, the eight {@code skill-*} lines, {@code obj-flags},
 * {@code player-flags}, {@code values}, the effect lines and {@code blow}, which the grammar's
 * {@code shape} rule takes), {@code run_parse_shape} (a single call to
 * {@code parse_file_quit_not_found}) and the list-building half of {@code finish_parse_shape}.
 *
 * <p>The rest of C's work is done elsewhere. The {@code parse_shape_*} handlers live in
 * {@link ShapeAssembler}, which hands the effect lines to {@code EffectAssembler}. C's global
 * {@code shapes} list and its counter {@code z_info->shape_max} have no counterpart in this
 * class: the list this reader returns is installed, and counted, by
 * {@code PlayerDataLoader.loadPlayerShapes} through {@code PlayerRegistry.setPlayerShape}. C's
 * {@code cleanup_shape} is not ported, as the garbage collector frees the shapes.
 *
 * <p>The list comes back in reverse file order, as C's {@code shapes} does. C's
 * {@code parse_shape_name} pushes each new shape onto the head of its list, while each shape's
 * {@code sidx} counts up in file order. {@code ShapeAssembler} reverses the list and stores the
 * {@code sidx}, and {@code PlayerRegistry} looks shapes up first-match, so of two shapes with
 * the same name the later one in the file is found, as in C. The shipped file has nine shapes
 * with unique names.
 *
 * <p>C quits on the first bad line, and so does this reader: a lexer or grammar error is thrown
 * from {@link #extract} as a {@code ParseCancellationException}, and a shape whose flags, values
 * or effects do not resolve is thrown by the assembler as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here, and
 * no shapes are returned. A file that cannot be opened is an {@link IOException}, where C quits.
 *
 * <p>Nothing carries over between calls. C's {@code init_parse_shape} zeroes
 * {@code z_info->shape_max} and starts the parser's private list at {@code NULL}, so every load
 * numbers its shapes from 0 and a file with no {@code name:} line leaves {@code shapes} {@code NULL}.
 * Here each call builds a new lexer, parser and list, so a second call on the same reader numbers
 * from 0 again and an empty file gives an empty list.
 *
 * <p>Class ShapeReader coded before 260915, commented in full on 261212, updated on 261105 for the
 * removal of the soft-error path and the {@code record-count:} header, and on 261212 for the
 * reversed list order.
 *
 * @author Rowan Crowther
 */
public class ShapeReader implements Reader<PlayerShape> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * reader's name before rethrowing it. The reader itself never logs.
     *
     * <p>Field logger coded before 260915, commented in full on 261212.
     */
    private static final Logger logger = LogManager.getLogger(ShapeReader.class);

    /**
     * Reads {@code filename} and returns the assembled shapes in reverse file order, as C's list
     * is, unwrapped from the {@link ParseResult} that {@link #parseWithResults} gives. Any error
     * throws exactly as it does there.
     *
     * <p>Function parse coded before 260915, commented in full on 261212, updated on 261105 for
     * the removal of the soft-error path, and on 261212 for the reversed list order.
     *
     * @param filename the data file to read
     * @return every player shape in the file, in reverse file order, each holding its place in the
     *         file as its {@code sidx}
     * @throws IOException if the file cannot be opened or read
     */
    @Override
    public @NotNull List<PlayerShape> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * The grammar-specific step handed to {@link GrammarDriver}: runs the grammar's {@code file}
     * rule and fails closed on any hard lexer or grammar error through
     * {@link ParseErrors#throwIfAny()}. No value is interpreted here: the numbers, flag names and
     * {@code values:} tokens are resolved by the assembler, as they are in C's
     * {@code parse_shape_*} handlers.
     *
     * <p>The grammar builds each {@link ShapeParseRecord} itself, so the records are only copied
     * into a new list. A directive that takes one value ({@code combat}, a {@code skill-*} line)
     * keeps its last value when repeated, as C's handlers overwrite, and {@code obj-flags},
     * {@code player-flags}, {@code values}, {@code blow} and each effect block accumulate. The
     * rule accepts an empty file, as C does, and drops an {@code effect-msg:}, {@code dice:},
     * {@code effect-yx:} or {@code expr:} line that comes before the first {@code effect:} line, as
     * C's handlers do when the shape has no effect yet.
     *
     * <p>The records come back in file order and are not reversed here; the reversal that matches
     * C's head-first list is {@link ShapeAssembler}'s. Nothing in this method reads the file, so the
     * {@code IOException} is only the one {@link GrammarDriver.Extractor#extract} declares.
     *
     * <p>Function extract coded before 260915, commented in full on 261212, updated on 261105 for
     * the removal of the soft-error path and the {@code record-count:} header, and on 261212 for
     * the empty-file and early effect-line behaviour.
     *
     * @param parser       the generated parser, positioned at the start of the file
     * @param errorCatcher the hard-error channel; {@code throwIfAny} aborts before the records are used
     * @return the raw shape parse records, one per {@code name:} line, in file order
     * @throws IOException declared by the extractor contract; never thrown here
     */
    private static List<ShapeParseRecord> extract(
            @NotNull ShapeGrammar parser,
            @NotNull ParseErrors errorCatcher) throws IOException {
        ShapeGrammar.FileContext output = parser.file();
        List<ShapeParseRecord> records = output.shapes;
        errorCatcher.throwIfAny();

        return new ArrayList<>(records);
    }

    /**
     * Reads {@code filename} and returns the assembled {@link PlayerShape}s, in reverse file order
     * as C's list is, wrapped in a {@link ParseResult}. This is the Java form of C's
     * {@code run_parse_shape} followed by {@code finish_parse_shape}.
     *
     * <p>A clean file gives nine shapes for the shipped data. A lexer or grammar error throws a
     * {@code ParseCancellationException}. A shape whose flags, values or effects do not resolve
     * throws a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, as C raises a
     * parse error and quits. A file that cannot be opened is an {@link IOException}. No result is
     * returned for a file that fails.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261212, updated on
     * 261105 for the removal of the soft-error path, and on 261212 for the reversed list order.
     *
     * @param filename the shape data file to read
     * @return every player shape in the file, in reverse file order, each holding its place in the
     *         file as its {@code sidx}
     * @throws IOException if the file cannot be opened or read
     */
    public @NotNull ParseResult<PlayerShape> parseWithResults(String filename) throws IOException {
        return GrammarDriver.run(filename,
                ShapeLexer::new,
                ShapeGrammar::new,
                ShapeReader::extract,
                new ShapeAssembler(), logger);
    }
}
