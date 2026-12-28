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

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.gameconstants.GameConstantsAssembler;
import uk.co.jackoftradesltd.backend.parser.gameconstants.GameConstantsParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.gameconstants.GameConstantsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.gameconstants.GameConstantsLexer;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;
import uk.co.jackoftradesltd.middle.game.globals.data.GameConstantsData;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/constants.txt} into a single {@link GameConstantsData} by driving
 * {@code GameConstantsLexer} and {@code GameConstantsGrammar}, and hands it back to
 * {@code GameConstants.loadGameConstants}. The thin hand-written bridge between the generated grammar
 * code and the game.
 *
 * <p>Stands in for the {@code constants_parser} in {@code init.c}: {@code init_parse_constants} (the
 * table of {@code <category>:<label>:<value>} directives, each handled by a {@code parse_constants_*}
 * function, here {@code GameConstantsAssembler}), {@code run_parse_constants} (read the file, quitting
 * if it is missing) and {@code finish_parse_constants} (reject melee or ranged critical levels whose
 * cutoffs do not strictly increase, here {@code GameConstantsData.GameConstantsBuilder}'s
 * {@code checkCriticalLevelDataLists}).
 *
 * <p>Unlike the list readers in this package it does not implement {@code Reader}, and unlike most of
 * them it does not delegate to
 * {@link uk.co.jackoftradesltd.channel.parser.GrammarDriver}: the assembler yields one aggregate, not
 * a {@code List}, so the lex/parse/assemble steps are written out in {@link #parseWithResults}.
 *
 * <p>Differences from C worth knowing:
 * <ul>
 *   <li>There is no {@code record-count:} header, as in C, so there is no count check.</li>
 *   <li>Any error means no constants, and the load stops, as C's {@code quit_fmt} does. A grammar
 *   or lexer error is thrown by {@link ParseErrors#throwIfAny()}, after every such error in the
 *   file has been logged; C stops at the first. Only a file with no such error reaches the
 *   assembler, which throws at the first bad line. The builder throws too: from inside the
 *   assembler's loop at an O-combat level row whose {@code chance} is 0, and after the last line at
 *   the first melee or ranged cutoff list that does not strictly increase. As in C, the last cutoff
 *   in a list is unused and is not compared, so two rows with cutoffs of 5 and 5 load.</li>
 *   <li>Because the grammar reads the whole file first, a syntax error later in the file is
 *   reported ahead of a refused line earlier in it. C's {@code parse_file} stops at whichever
 *   comes first. With {@code nonsense:foo:1} on line 1 and {@code LEVEL-MAX:monsters:1} on line 2,
 *   C names line 1 (no {@code nonsense} directive) and Java names line 2 (no upper-case category).
 *   Accepted: see "Load order in every data file" in {@code docs/Accepted_Deviations.md}.</li>
 *   <li>A message name must be in capitals, where C ignores case. See "Enum lookups" in
 *   {@code docs/Accepted_Deviations.md}.</li>
 *   <li>A file that cannot be read throws, where C quits.</li>
 *   <li>The reader opens exactly the path it is given. C's {@code parse_file} ({@code datafile.c})
 *   tries a customized {@code constants.txt} in the user directory first and falls back to the
 *   game-data one, so a user-directory copy is never read here. Parked: see {@code docs/Parked.md},
 *   "A customized copy of a data file in the user directory".</li>
 * </ul>
 *
 * <p>Class GameConstantsReader coded before 260915, commented in full on 261019, updated on 261104
 * for the removal of the soft-error path, and on 261211 for the load-order deviation, the wording
 * about the other list readers, the builder's two throws and the parked user-directory copy, and on
 * 261228 for spelling, the last cutoff and the message names.
 *
 * @author Rowan Crowther
 */
public class GameConstantsReader {
    /**
     * Alias for {@link #parseWithResults}: the two methods are identical. Most of the list readers in
     * this package have a {@code parse} that unwraps the {@code ParseResult} from their
     * {@code parseWithResults} to its items; this reader returns one {@link GameConstantsData} with no
     * wrapper, so there is nothing to unwrap. This method exists only so the class keeps the
     * {@code parse} entry point that every list reader has.
     *
     * <p>Function parse coded before 260915, commented in full on 261019, updated on 261104 once
     * the {@code GameConstantsParseResult} wrapper was deleted, and on 261211 once the sentence
     * about the other readers was corrected, and on 261228 for the {@code @NotNull} return.
     *
     * @param filename the name of the file to parse
     * @return the assembled game constants, never {@code null}
     * @throws IOException if the file cannot be read
     */
    public @NotNull GameConstantsData parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename);
    }

    /**
     * Parses {@code constants.txt} and returns the assembled {@link GameConstantsData}. Unlike most
     * readers in this package, this does not delegate to
     * {@link uk.co.jackoftradesltd.channel.parser.GrammarDriver} -
     * {@code GameConstantsAssembler} produces a single aggregate rather than a {@code List}, so the
     * lex/parse/assemble ritual is inlined here instead.
     *
     * <p>Every error is fatal, as in C's {@code run_parser()}, and none is caught here:
     * <ul>
     *   <li>a lexer or grammar error is collected by {@link ParseErrors} and thrown by its
     *   {@code throwIfAny}, before anything is assembled;</li>
     *   <li>an unknown category or label, a wrong number of fields, a value that is not an
     *   {@code int}, a negative value in a category that takes none
     *   ({@code level-max:monsters:-1}), or an unknown message name is thrown by
     *   {@code GameConstantsAssembler} as a {@code DataFileParseException};</li>
     *   <li>critical-level cutoffs that do not strictly increase, the last one aside (C's
     *   {@code finish_parse_constants}), are thrown by
     *   {@code GameConstantsData.GameConstantsBuilder}, also as a
     *   {@code DataFileParseException}.</li>
     * </ul>
     * A clean file gives the data. An empty file, or one of only comments, is clean and gives every
     * constant as {@code 0} and empty critical-level lists, as C's {@code mem_zalloc}ed
     * {@code struct angband_constants} would.
     *
     * <p>{@code throwIfAny} is called once, before assembling. The assembler throws its own
     * exceptions and adds nothing to the {@link ParseErrors} listener, so there is nothing to check
     * after it.
     *
     * <p>An {@link IOException} from opening the file is neither logged nor wrapped here: it passes
     * straight to the caller, and {@code GameConstants.loadGameConstants} logs it once before
     * rethrowing. {@link #parse} is an alias for this.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261019, updated on
     * 261104 for the removal of the soft-error path, and on 261211 once the second
     * {@code throwIfAny}, the {@code IOException} logging and the {@code logger} field were
     * removed, and on 261228 for the {@code @NotNull} return and the negative value.
     *
     * @param filename the name of the file to parse
     * @return the assembled game constants, never {@code null}
     * @throws IOException if the file cannot be read
     */
    @CheckReturnValue
    public @NotNull GameConstantsData parseWithResults(@NotNull String filename) throws IOException {
        CharStream input = CharStreams.fromFileName(filename);
        GameConstantsLexer lexer = new GameConstantsLexer(input);
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        GameConstantsGrammar parser = new GameConstantsGrammar(tokens);

        ParseErrors errorCatcher = ParseErrors.install(lexer, parser, filename);

        GameConstantsGrammar.FileContext output = parser.file();

        errorCatcher.throwIfAny();

        List<GameConstantsParseRecord> records = output.results;

        return new GameConstantsAssembler().assemble(records, filename);
    }
}