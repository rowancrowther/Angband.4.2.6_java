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
import uk.co.jackoftradesltd.backend.parser.grammars.world.WorldGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.world.WorldLexer;
import uk.co.jackoftradesltd.backend.parser.world.WorldAssembler;
import uk.co.jackoftradesltd.backend.parser.world.WorldParseRecord;
import uk.co.jackoftradesltd.channel.parser.*;
import uk.co.jackoftradesltd.middle.cave.World;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads the data-file lib/gamedata/world.txt entries into {@link World} records by driving
 * {@code WorldLexer} and {@code WorldGrammar}. The thin hand-written bridge between the generated
 * grammar code and the game, implementing the shared {@link Reader} contract.
 *
 * <p>Stands in for the {@code world_parser} in {@code init.c}: {@code init_parse_world} (which
 * registers the one directive, {@code level int depth sym name sym up sym down}, so a line is
 * {@code level:<depth>:<name>:<up>:<down>}), {@code parse_world_level} (one {@code level:} record
 * per line, filled by {@code WorldAssembler}) and {@code run_parse_world} (read the file, quitting
 * if it is missing). C chains the records into a linked list, the global {@code world}, in file
 * order; here they come back as a {@link List} in file order. {@code finish_parse_world}, which
 * checks that every named neighbour exists, is not done here; it is {@code WorldDataLoader.loadWorld}'s
 * job.
 *
 * <p>Differences from C worth knowing:
 * <ul>
 *   <li>A level number outside the range of {@code int} is clamped to it by
 *   {@link uk.co.jackoftradesltd.channel.parser.ParseUtils}, where C's {@code strtol} clamps it to a
 *   {@code long} and truncates it to {@code int}. Accepted 261124.</li>
 *   <li>The {@code "None"} that marks a missing neighbour is passed through as text, not turned into
 *   {@code NULL}; see {@code WorldAssembler}.</li>
 * </ul>
 *
 * <p>The level number is read in base 0 as C's {@code strtol} reads it: {@code 0x10} is 16, {@code 010}
 * is 8, and a sign is allowed.
 *
 * <p>Every error is fatal, as in C: a grammar error is thrown from {@link #extract} as a
 * {@code ParseCancellationException}, and a level number with no digits (such as {@code abc}) is
 * thrown as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught
 * here, and no levels are returned.
 *
 * <p>Class WorldReader coded before 260915, commented in full on 261019, updated on 261105 for the
 * removal of the soft-error path and the {@code record-count:} header, and on 261124 for the base 0
 * level number and its clamp, and on 261212 for the removal of the note that an empty file is refused
 * (it loads as an empty world, as in C) and for the file name reaching {@link #extract} as a
 * parameter, where it was read from a static field, and on 261212 for the {@code init_parse_world}
 * registration and the linked list of C being a {@link List} here.
 *
 * @author Rowan Crowther
 */
public class WorldReader implements Reader<World> {
    /**
     * Logger used to report file-loading failures. Handed to {@link GrammarDriver}, which logs an
     * unreadable file here before rethrowing the {@link IOException}. C has no counterpart: it reports
     * through {@code quit()}.
     *
     * <p>Field logger coded before 260915, commented in full on 261019.
     */
    private static final Logger logger = LogManager.getLogger(WorldReader.class);

    /**
     * Parses {@code filename} and returns just the assembled worlds, unwrapped from the
     * {@link ParseResult} that {@link #parseWithResults} gives. Any error throws exactly as it does
     * there.
     *
     * <p>Function parse coded before 260915, commented in full on 261019, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the data file to read
     * @return every world level in the file, in file order
     * @throws IOException if the file cannot be read
     */
    @NotNull
    @Override
    public List<World> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * The grammar-specific extraction step handed to {@link GrammarDriver}: runs the {@code file}
     * rule, checks each level number, and builds one {@link WorldParseRecord} per level.
     *
     * <p>Two checks, both fatal, and nothing loads after either:
     * <ul>
     *   <li>any grammar error, collected by {@code errorCatcher} and thrown as a
     *   {@code ParseCancellationException} by {@link ParseErrors#throwIfAny()} straight after the
     *   parse;</li>
     *   <li>a level number with no digits, thrown directly as a
     *   {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException} by
     *   {@code ParseUtils.parseIntString}. The lexer's {@code INTEGER} token lets a run of hex
     *   letters through ({@code abc}), so that is what can fail here. A figure outside the
     *   {@code int} range does not fail: it is clamped, and {@code WorldAssembler} reads it the same
     *   way. C reads the same field with {@code strtol} and never rejects it.</li>
     * </ul>
     *
     * <p>Each entry of {@code levels} is the five strings that the {@code line} rule of
     * {@code WorldGrammar.g4} builds: the depth text, the name, the {@code up} name, the
     * {@code down} name, and the line the record starts on. The four fields are copied across
     * verbatim, {@code "None"} included, as C's {@code streq(up, "None")} test is left to
     * {@code WorldDataLoader}. Records are kept in file order, as C appends each to the tail of its
     * list.
     *
     * <p>Function extract coded before 260915, commented in full on 261019, updated on 261105 for
     * the removal of the soft-error path and the {@code record-count:} header, and on 261212 for
     * the file name arriving as a parameter, where it was read from a static field, and for the
     * shape of each grammar result.
     *
     * @param parser       the generated parser, positioned at the start of the file
     * @param errorCatcher the hard-error channel; {@code throwIfAny} aborts on a grammar error
     * @param filename     the file being read, for the message of a level number with no digits;
     *                     {@link #parseWithResults} passes in the name it was given
     * @return the parsed world-level records, in file order
     */
    private static List<WorldParseRecord> extract(
            @NotNull WorldGrammar parser,
            @NotNull ParseErrors errorCatcher,
            @NotNull String filename) {
        List<WorldParseRecord> records = new ArrayList<>();
        WorldGrammar.FileContext output = parser.file();
        List<List<String>> results = output.levels;
        errorCatcher.throwIfAny();
        
        for (List<String> result : results) {
            // Test for a level number with no digits. It is tested here and not left to
            // WorldAssembler because the assembler passes line 0 to the same call, so its message
            // would not name the line. The last element of each result is that line number, which
            // the line rule in WorldGrammar.g4 appends. The value returned is thrown away.
            ParseUtils.parseIntString("World", result.getFirst(), 
                    Integer.parseInt(result.getLast()), filename, "level number");

            // The last element is the line number again, kept on the record.
            records.add(new WorldParseRecord(result.getFirst(),
                    result.get(1), result.get(2), result.get(3),
                    result.getLast()));
        }
        return records;
    }

    /**
     * Parses {@code filename} and returns the assembled {@link World} levels wrapped in a
     * {@link ParseResult}. {@code WorldAssembler} refuses nothing, so the only errors are the two
     * from {@link #extract}: a grammar error and a level number with no digits, each of which throws
     * and gives no result. A file that cannot be read throws an {@link IOException}, where C quits.
     * {@link #parse} is the items-only convenience over this.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261019, updated on
     * 261105 for the removal of the soft-error path, and on 261212 for the file name reaching
     * {@link #extract} through a lambda, where it was read from a static field.
     *
     * @param filename the name of the file to parse
     * @return a {@link ParseResult} of type {@link World}
     * @throws IOException when there is a problem finding or reading
     *                     the file
     */
    public ParseResult<World> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                WorldLexer::new,
                WorldGrammar::new,
                (parser, errorCatcher) -> extract(parser, errorCatcher, filename),
                new WorldAssembler(), logger);
    }
}