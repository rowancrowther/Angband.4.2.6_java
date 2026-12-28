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
import uk.co.jackoftradesltd.backend.parser.grammars.pit.PitGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.pit.PitLexer;
import uk.co.jackoftradesltd.backend.parser.pit.PitAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.cave.PitProfile;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/pit.txt} into {@link PitProfile} objects - the recipes for themed monster
 * pits and nests: which monster bases, colours, race flags and spells the occupants must or must not
 * have, how deep and rare the room is, and how thickly it is strewn with objects. It is the thin
 * hand-written bridge between the generated {@code PitLexer} / {@code PitGrammar} pair and the game,
 * plugged into the shared {@link GrammarDriver} pipeline and implementing the common {@link Reader}
 * contract.
 * <p>
 * It stands in for {@code pit_parser} in {@code mon-init.c}:
 * <ul>
 *   <li>{@code init_parse_pit} and the {@code parse_pit_*} handlers become the grammar plus
 *       {@link PitAssembler}: the grammar collects each record's raw text, and the assembler turns it
 *       into a {@link PitProfile} - room digit to {@code PitRoomType}, {@code innate-freq:} to
 *       {@code 100 / pct}, flag, spell and colour codes to their enums, {@code mon-base:} to a
 *       {@code MonsterBase} and {@code mon-ban:} to a {@code MonsterRace};</li>
 *   <li>{@code run_parse_pit} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_pit} becomes the list handed back, one {@link PitProfile} per
 *       {@code name:} block. Copying the chain into the {@code pit_info} array, numbering
 *       {@code pit_idx}, linking the {@code next} pointers and setting {@code z_info->pit_max} is not
 *       done here; {@code MonsterDataLoader.loadPitProfiles} hands the list to {@code MonsterRegistry}.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the lambda that runs the {@code file} rule and returns its parse records, and the
 * assembler - and owns the logger.
 * <p>
 * <strong>List order.</strong> The profiles come back in file order, which is C's {@code pit_info}
 * order: {@code parse_pit_name} pushes each record on the head of a chain, but
 * {@code finish_parse_pit} fills {@code pit_info} downward from the end, so slot 0 is the first
 * record in the file. The lists inside a profile (bases, colours, forbidden monsters) are in the
 * reverse of file order, as in C, which pushes each entry on the head of its list: {@link PitAssembler}
 * builds each one with {@code addFirst}, so the entry written last is held first. Play cannot tell
 * the order apart either way: {@code mon_pit_hook} in {@code gen-room.c} only asks whether a race
 * matches some entry.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the assembler
 * refuses (an unknown flag, spell or monster base, a {@code room:}, {@code alloc:} or
 * {@code obj-rarity:} number that is negative or has no digit to read, or an {@code innate-freq:}
 * that is not a number from 1 to 100) is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here. An
 * unresolved {@code mon-ban:} name is not an error: it is kept as a {@code null} race, as C keeps a
 * {@code NULL} one.
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>C takes the directives in any order, and so does the grammar. A {@code name:} with no
 *       directive after it is a whole pit, and a file with no records loads nothing, in both. The
 *       grammar is stricter only in the value shapes it lexes (a blank before a number, text or an
 *       extra {@code :} after one); see {@code docs/Accepted_Deviations.md} and
 *       {@code docs/grammar_issues.md}.</li>
 *   <li>The list is base 0 and holds only real records: no blank slot after the last. This is the
 *       accepted deviation recorded in the registry's class block, so {@code pit_max} is the plain
 *       record count, one lower than C's.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} would look for a
 *       customized copy in the user directory first.</li>
 * </ul>
 *
 * <p>Class PitReader coded before 260915, commented in full on 261017, updated on 261105 for the
 * removal of the soft-error path and on 261212 for the list order and the grammar's record rule,
 * and on 261227 once {@code extract} became a lambda, and on 261228 for the full list of refusals
 * and spelling.
 *
 * @author Rowan Crowther
 */
public class PitReader implements Reader<PitProfile> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code pit.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it: {@code ParseErrors} logs each syntax error,
     * and the assembler, or a helper it calls, logs each refused record, before throwing to the
     * caller.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, and on 261228 for where syntax and assembler errors are
     * logged.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Parse the given file and return just the assembled pit profiles, in file order (which is
     * C's {@code pit_info} order, see the class block), unwrapped from the {@link ParseResult}
     * that {@link #parseWithResults} gives. Satisfies the {@link Reader} contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the data file to read
     * @return every {@link PitProfile} in the file, in file order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<PitProfile> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the given file, returning the assembled {@link PitProfile} list (in file order, which
     * is C's {@code pit_info} order) wrapped in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_pit} and the {@code parse_pit_*} handlers in
     * {@code mon-init.c}: it wires {@code PitLexer}, {@code PitGrammar}, the {@code file} rule
     * lambda and {@link PitAssembler} into {@link GrammarDriver#run}, so the reader stays a thin
     * wiring layer. As C stops at the first error, so does this: a syntax error throws a
     * {@code ParseCancellationException}, and an unknown code, an unknown monster base or a refused
     * number (see the class block) throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and no result is
     * returned. An unreadable file is an {@link IOException}, the analogue of
     * {@code parse_file_quit_not_found}'s {@code quit()}.
     * <p>
     * Order of loading matters: {@link PitAssembler} resolves each {@code mon-base:} and
     * {@code mon-ban:} name against {@code MonsterRegistry} while it assembles, as C's
     * {@code parse_pit_mon_base} and {@code parse_pit_mon_ban} call {@code lookup_monster_base} and
     * {@code lookup_monster}, so {@code monster_base.txt} and {@code monster.txt} must already be
     * loaded when this runs; {@code PitAssembler} documents what happens if they are not.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261017, updated on
     * 261105 for the removal of the soft-error path and on 261212 for the loading-order note, and
     * on 261227 once {@code extract} became a lambda, and on 261228 for the full list of refusals.
     *
     * @param filename the data file to parse
     * @return every pit profile in the file, in file order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<PitProfile> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                PitLexer::new,
                PitGrammar::new,
                parser -> parser.file().pits,
                new PitAssembler(), logger);
    }
}
