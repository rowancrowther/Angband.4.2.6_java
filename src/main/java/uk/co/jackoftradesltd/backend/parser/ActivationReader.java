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
import uk.co.jackoftradesltd.backend.parser.activation.ActivationAssembler;
import uk.co.jackoftradesltd.backend.parser.grammars.activations.ActivationsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.activations.ActivationsLexer;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.Activation;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/activation.txt} into {@link Activation} objects - the catalogue of
 * named powers (CURE_POISON, FIRE_BOLT, DRAGON_POWER and so on) that artifacts and some objects
 * activate. It is the thin hand-written bridge between the generated {@code ActivationsLexer} /
 * {@code ActivationsGrammar} pair and the game, plugged into the shared {@link GrammarDriver}
 * pipeline and implementing the common {@link Reader} contract.
 * <p>
 * It stands in for {@code act_parser} in {@code obj-init.c}:
 * <ul>
 *   <li>{@code init_parse_act} and the {@code parse_act_*} handlers become the grammar plus
 *       {@link ActivationAssembler}: the grammar collects each record's directives as raw text,
 *       each with its own line, and the assembler turns {@code aim:} into a boolean,
 *       {@code level:} and {@code power:} into ints, joins repeated {@code msg:} and {@code desc:}
 *       lines, and hands the {@code effect:}, {@code effect-yx:}, {@code dice:} and {@code expr:}
 *       directives to {@code Effect2Assembler};</li>
 *   <li>{@code run_parse_act} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_act} becomes the list handed back, one {@link Activation} per
 *       {@code name:} block. Counting {@code z_info->act_max}, copying the chain into the
 *       {@code activations} array and numbering each entry's {@code index} are not done here:
 *       {@code ActivationAssembler} numbers the list through {@code Activation.setIndex}, and
 *       {@code ObjectDataLoader.loadActivations} hands it to {@code ObjectRegistry}.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the lambda that runs the {@code file} rule and returns its parse records, and the
 * assembler - and owns the logger.
 * <p>
 * <strong>List order.</strong> The grammar returns the parse records in file order, but the
 * {@link Activation} list that comes back is in <em>reverse</em> file order, because
 * {@link ActivationAssembler} puts each activation at the front. That is C's order:
 * {@code parse_act_name} pushes each record on the head of a chain, and {@code finish_parse_act}
 * fills {@code activations} from slot 1 upward starting at that head, so slot 1 is the last record
 * in the file (DRAGON_POWER in the shipped data). It matters wherever a name is used twice, since
 * C's {@code findact} then finds the later record first.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the assembler
 * refuses (a number that cannot be read, a negative {@code power:}, or an effect that does not
 * resolve) is thrown as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}.
 * Neither is caught here.
 * <p>
 * Differences from C worth knowing about. The first five are accepted deviations; the last is
 * parked, in {@code docs/Parked.md}:
 * <ul>
 *   <li>C keeps the low 32 bits of a {@code level:} or {@code power:} too big for its type, and
 *       Java clamps it to the range of an {@code int}. This is the global clamp deviation in
 *       {@code docs/Accepted_Deviations.md} ("An integer too big for its C type is clamped, where
 *       C wraps it").</li>
 *   <li>The same clamp applies to {@code aim:}, so an out-of-range {@code aim:} is true, where C
 *       reads a multiple of 2^32 as false. Accepted deviations, section Activation.</li>
 *   <li>C refuses an {@code aim:} token that starts with {@code -}, as it is a {@code uint}; Java
 *       reads the sign, so {@code aim:-1} is true and {@code aim:-0} is false. Accepted
 *       deviations, section Activation.</li>
 *   <li>The effect directives are assembled after the record's other directives, so a block with a
 *       bad effect and a bad number reports the number first, even when the effect is written
 *       nearer the top; C stops at whichever line comes first. Accepted deviations, section
 *       Activation.</li>
 *   <li>The list is base 0 and holds only real records: no blank slot 0. This is the accepted
 *       deviation recorded in the registry's class block, so {@code act_max} is the plain record
 *       count, one lower than C's.</li>
 *   <li>Parked: the file is opened at exactly the path given. C's {@code parse_file} would look for
 *       a customized copy in the user directory first, and the port does not yet. See
 *       {@code docs/Parked.md}, "A customized copy of a data file in the user directory".</li>
 * </ul>
 *
 * <p>Class ActivationReader coded before 260915, commented in full on 261017, updated on 261105 for
 * the removal of the soft-error path, on 261205 for the stale "Differences from C" list and the
 * wording of what stops the load, and on 261208 for the {@code aim:} clamp, the line named in a
 * message and the effect hand-off to {@code Effect2Assembler}, and again on 261208 for where each
 * "Differences from C" bullet is recorded and the parked user-directory lookup, and on 261227 once
 * {@code extract} became a lambda, and on 261228 for spelling.
 *
 * @author Rowan Crowther
 */
public class ActivationReader implements Reader<Activation> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code activation.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it: {@link ParseErrors} logs each syntax error before it
     * throws, and {@link ActivationAssembler} logs its own fatal message before it throws.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, and on 261205 for which logger records which error.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Parse the given file and return just the assembled activations, in C's order (the reverse of
     * the file's, see the class block), unwrapped from the {@link ParseResult} that
     * {@link #parseWithResults} gives. Satisfies the {@link Reader} contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the activation data file to read
     * @return every {@link Activation} in the file, in C's order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<Activation> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the given file, returning the assembled {@link Activation} list (in C's order, the
     * reverse of the file's) wrapped in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_act} and the {@code parse_act_*} handlers in
     * {@code obj-init.c}: it wires {@code ActivationsLexer}, {@code ActivationsGrammar}, the
     * {@code file} rule lambda and {@link ActivationAssembler} into {@link GrammarDriver#run}. As C
     * stops at the first error, so does this: a syntax error throws a
     * {@code ParseCancellationException}, and a number that cannot be read, a negative
     * {@code power:} or an effect that does not resolve throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and no result is
     * returned. An unreadable file is an {@link IOException}, the analogue of
     * {@code parse_file_quit_not_found}'s {@code quit()}.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261017, updated on
     * 261105 for the removal of the soft-error path, and on 261205 for what stops the load, and on
     * 261227 once {@code extract} became a lambda, and on 261228 for the {@code @NotNull} return.
     *
     * @param filename the activation data file to read
     * @return every activation in the file, in C's order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<Activation> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                ActivationsLexer::new,
                ActivationsGrammar::new,
                parser -> parser.file().records,
                new ActivationAssembler(), logger);
    }
}