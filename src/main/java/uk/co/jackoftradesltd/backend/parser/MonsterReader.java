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
import uk.co.jackoftradesltd.backend.parser.grammars.monster.MonsterGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.monster.MonsterLexer;
import uk.co.jackoftradesltd.backend.parser.monster.MonsterAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.monsters.MonsterRace;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/monster.txt} into {@link MonsterRace} objects - every monster in the
 * game, from the {@code <player>} placeholder that opens the file to the last unique - each with its
 * base template, stats, flags, spells, blows, drops, companions, mimic kinds, shapes and
 * description. It is the thin hand-written bridge between the generated {@code MonsterLexer} /
 * {@code MonsterGrammar} pair and the game, plugged into the shared {@link GrammarDriver} pipeline
 * and implementing the common {@link Reader} contract.
 * <p>
 * It stands in for {@code monster_parser} in {@code mon-init.c}:
 * <ul>
 *   <li>{@code init_parse_monster} and its 33 {@code parse_monster_*} handlers become the grammar
 *       plus {@link MonsterAssembler}: the grammar collects each directive's raw text, and the
 *       assembler resolves the {@code base:} name to a monster base, the blow method and effect
 *       names, the flag and spell names, the {@code drop:} and {@code mimic:} tval/sval pairs to
 *       object kinds, the {@code friends-base:} names to monster bases, the {@code color:} code and
 *       the {@code color-cycle:} name. The names in {@code friends:} and {@code shape:} are left as
 *       text, because they may name a race further down the file;</li>
 *   <li>{@code run_parse_monster} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_monster} is shared out. The list handed back, one {@link MonsterRace}
 *       per {@code name:} block, is the copy into {@code r_info}.
 *       {@code MonsterDataLoader.loadMonsters} gives it to {@code MonsterRegistry.setMonsterRaces},
 *       which does the scan for {@code r_max} and {@code mon_blows_max}. {@code loadMonsters} then
 *       runs the second pass itself: resolving the {@code friends:} and {@code shape:} names to
 *       races and giving every race a blank {@code MonsterLore}, which stands in for the
 *       {@code l_list} allocation.
 *       Copying each race's blows into an array of {@code mon_blows_max} entries, and numbering
 *       each race with {@code ridx}, are not done: a race's blow list is not padded, and its index
 *       is its position in the list;</li>
 *   <li>{@code cleanup_monster} has no counterpart, since the garbage collector frees the list.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the lambda that runs the {@code file} rule and returns its parse records, and the
 * assembler - and owns the logger.
 * <p>
 * <strong>List order.</strong> The list that comes back is in file order, and so is C's
 * {@code r_info}. C's chain is built head-first, so it holds the records in reverse, but
 * {@code finish_parse_monster} starts at the chain head with the highest index and counts down,
 * which puts the last record in the file in the last slot. (Contrast {@code finish_parse_meth},
 * which counts up and so reverses the blow methods.) That keeps the {@code <player>} record at
 * element 0 and lets {@code MonsterRegistry.lookupMonsterRace} find the first of two races that
 * share a name, as {@code lookup_monster} does.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the assembler
 * refuses (an unresolved base, blow method, blow effect, flag, spell, tval or sval, or a number out
 * of range) is thrown as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}.
 * Neither is caught here.
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>C takes the directives in any order and leaves any but {@code name:} out, and so does the
 *       grammar: a record with only a {@code name:} line, or a file with no records, loads as in C.
 *       The shapes the grammar accepts for numbers, flag lists, colours and messages are narrower
 *       than C's; see {@code docs/grammar_issues.md}. The assembler's remaining differences are in
 *       {@code docs/Accepted_Deviations.md}.</li>
 *   <li>The list is base 0 and holds only real records: no blank slot at the end. This is the
 *       accepted deviation recorded in the registry's class block, so C's {@code r_max}, one higher
 *       than the record count, has no counterpart: {@code MonsterRegistry.monsterRaceMax} is the
 *       plain size.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} would look for a
 *       customized copy in the user directory first.</li>
 * </ul>
 *
 * <p>Class MonsterReader coded before 260915, commented in full on 261211, updated on 261105 for
 * the removal of the soft-error path, and on 261211 now that a name-only record and an empty file
 * load, and on 261227 once {@code extract} became a lambda, and on 261228 for where the differences
 * are recorded.
 *
 * @author Rowan Crowther
 */
public class MonsterReader implements Reader<MonsterRace> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code monster.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it: {@code ParseErrors} logs each syntax error,
     * and the assembler, or a helper it calls, logs each refused record, before throwing to the
     * caller.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, and on 261228 for where syntax and assembler errors are
     * logged.
     */
    private final static Logger logger = LogManager.getLogger();

    /**
     * Parse the given file and return just the assembled monster races, in file order (which is
     * C's {@code r_info} order too, see the class block), unwrapped from the {@link ParseResult}
     * that {@link #parseWithResults} gives. Satisfies the {@link Reader} contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the data file to read
     * @return every {@link MonsterRace} in the file, in file order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<MonsterRace> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the given file, returning the assembled {@link MonsterRace} list (in file order)
     * wrapped in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_monster} and the {@code parse_monster_*}
     * handlers in {@code mon-init.c}: it wires {@code MonsterLexer}, {@code MonsterGrammar}, the
     * {@code file} rule lambda and {@link MonsterAssembler} into {@link GrammarDriver#run}. As C
     * stops at the first error, so does this: a syntax error throws a
     * {@code ParseCancellationException}, and an unresolved base, blow, flag, spell, drop or mimic
     * throws a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and no result
     * is returned. An unreadable file is an {@link IOException}, the analogue of
     * {@code parse_file_quit_not_found}'s {@code quit()}.
     * <p>
     * The result is only the first half of {@code finish_parse_monster}; the friend and shape names
     * are still text until {@code MonsterDataLoader.loadMonsters} runs its second pass.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261017, updated on
     * 261105 for the removal of the soft-error path, and on 261227 once {@code extract} became a
     * lambda, and on 261228 for the {@code @NotNull} return.
     *
     * @param filename the monster data file to read
     * @return every monster race in the file, in file order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<MonsterRace> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                MonsterLexer::new,
                MonsterGrammar::new,
                parser -> parser.file().monsters,
                new MonsterAssembler(), logger);
    }
}
