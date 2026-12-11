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
import uk.co.jackoftradesltd.backend.parser.grammars.monsterspell.MonsterSpellGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.monsterspell.MonsterSpellLexer;
import uk.co.jackoftradesltd.backend.parser.monsterspell.MonsterSpellAssembler;
import uk.co.jackoftradesltd.backend.parser.monsterspell.MonsterSpellParseRecord;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.monsters.MonsterSpellType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads {@code lib/gamedata/monster_spell.txt} into {@link MonsterSpellType} objects - what each
 * monster spell does: its message type, hit chance, effects, and the lore text and cast messages
 * for each tier of spell power. It is the thin hand-written bridge between the generated
 * {@code MonsterSpellLexer} / {@code MonsterSpellGrammar} pair and the game, plugged into the
 * shared {@link GrammarDriver} pipeline and implementing the common {@link Reader} contract.
 * <p>
 * It stands in for {@code mon_spell_parser} in {@code mon-init.c}:
 * <ul>
 *   <li>{@code init_parse_mon_spell} and the {@code parse_mon_spell_*} handlers become the grammar
 *       plus {@link MonsterSpellAssembler}: the grammar collects each record's raw text, and the
 *       assembler turns it into a {@link MonsterSpellType} - {@code name:} to a {@code MonsterSpell}
 *       by way of its {@code RSF_} prefix, {@code msgt:} to a {@code MessageType} (left at
 *       {@code MSG_GENERIC}, C's zeroed value, when the line is absent), {@code hit:} to an int,
 *       the effect lines to {@code Effect}s through {@code EffectAssembler}, and the
 *       {@code power-cutoff:} tiers to {@code MonsterSpellLevel}s;</li>
 *   <li>{@code run_parse_mon_spell} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_mon_spell} becomes the list handed back, one {@link MonsterSpellType}
 *       per {@code name:} block. C does nothing more than point the global {@code monster_spells} at
 *       the chain; here {@code MonsterDataLoader.loadMonsterSpellTypes} hands the list to
 *       {@code MonsterRegistry}, which keeps it and has no lookup over it yet. C's parser starts
 *       with its private pointer NULL ({@code init_parse_mon_spell}), so a file with no records
 *       leaves {@code monster_spells} NULL with no error; here that is an empty list;</li>
 *   <li>{@code cleanup_mon_spell}, which frees the chain, has no counterpart: the garbage
 *       collector reclaims the list and its levels and effects.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the {@link #extract} step and the assembler - and owns the logger.
 * <p>
 * <strong>List order.</strong> The spells come back last record first, as C's chain does:
 * {@code parse_mon_spell_name} pushes each new record on the head of the chain and
 * {@code finish_parse_mon_spell} keeps it as it is, so {@code monster_spells} starts with the last
 * record in the file. {@link MonsterSpellAssembler} matches it by putting each spell at the head of
 * its list. The order shows only for a spell named twice: {@code monster_spell_by_index} in
 * {@code mon-spell.c} returns the first match down the chain, which is the later record, and a
 * first-match lookup over this list finds the same one.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link #extract} as a {@code ParseCancellationException}, and a record the assembler refuses (an
 * unknown spell name or message type, a bad {@code hit:} value, an effect that does not resolve)
 * is thrown as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is
 * caught here.
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>The grammar refuses some number fields that C reads. These are a blank before the number,
 *       a {@code :} field after it ({@code hit:5:6}, {@code effect-yx:1:2:3},
 *       {@code effect:BOLT:ARROW:5:3:9}), and a doubled {@code :} between an effect's name and its
 *       sub-type ({@code effect:BOLT::ARROW:5}). C skips or drops each of them. They are accepted
 *       deviations, listed under "Numbers in every data file" in
 *       {@code docs/Accepted_Deviations.md}.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} would look for a
 *       customised copy in the user directory first.</li>
 * </ul>
 *
 * <p>Class MonsterSpellReader coded before 260915, commented in full on 261017, updated on 261105
 * for the removal of the soft-error path, and on 261211 for the reversed list order, the closed
 * grammar and assembler differences, the empty-file case and {@code cleanup_mon_spell}.
 *
 * @author Rowan Crowther
 */
public class MonsterSpellReader implements Reader<MonsterSpellType> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code monster_spell.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it; they are thrown unlogged to the caller.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, and rechecked on 261211.
     */
    private final static Logger logger = LogManager.getLogger(MonsterSpellReader.class);

    /**
     * Parse the given file and return just the assembled monster spells, last record first as in
     * C's chain (see the class block), unwrapped from the {@link ParseResult} that
     * {@link #parseWithResults} gives. Satisfies the {@link Reader} contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path, and on 261211 for the reversed list order.
     *
     * @param filename the data file to read
     * @return every {@link MonsterSpellType} in the file, last record first
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<MonsterSpellType> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * The {@link GrammarDriver.Extractor} for this grammar: run the parser's {@code file} entry
     * rule, fail closed on any hard lexer/parser error, and hand back the raw
     * {@link MonsterSpellParseRecord}s, still holding unconverted text.
     * <p>
     * Ordering matters: {@link ParseErrors#throwIfAny()} must fire <em>after</em> the parse but
     * <em>before</em> the records are used, so a malformed file aborts with a
     * {@code ParseCancellationException} here rather than reaching the assembler. That covers the
     * cases where C returns a parser error too, such as a malformed {@code hit:} or
     * {@code power-cutoff:} number or a directive before any {@code name:} (C's
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER}).
     * <p>
     * The records stay in file order. The copy at the end detaches the result from the parse tree,
     * so the returned list is the caller's to keep.
     *
     * <p>Function extract coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path and the {@code record-count:} header, and rechecked on
     * 261211.
     *
     * @param parser       the generated parser for this file
     * @param errorCatcher the live hard-error collector installed by the driver
     * @return the parsed {@link MonsterSpellParseRecord}s in file order
     */
    private static List<MonsterSpellParseRecord> extract(
            @NotNull MonsterSpellGrammar parser,
            @NotNull ParseErrors errorCatcher) {
        MonsterSpellGrammar.FileContext output = parser.file();
        List<MonsterSpellParseRecord> records = output.monsterSpells;
        errorCatcher.throwIfAny();

        return new ArrayList<>(records);
    }

    /**
     * Parse the given file, returning the assembled {@link MonsterSpellType} list (last record
     * first as in C's chain, see the class block) wrapped in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_mon_spell} and the
     * {@code parse_mon_spell_*} handlers in {@code mon-init.c}: it wires {@code MonsterSpellLexer},
     * {@code MonsterSpellGrammar}, {@link #extract} and {@link MonsterSpellAssembler} into
     * {@link GrammarDriver#run}, so the reader stays a thin wiring layer. As C stops at the first
     * error, so does this: a syntax error throws a {@code ParseCancellationException}, and an
     * unknown name or message type, a bad {@code hit:} value or an unresolved effect throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and no result is
     * returned. An unreadable file is an {@link IOException}, the analogue of
     * {@code parse_file_quit_not_found}'s {@code quit()}.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261017, updated on
     * 261105 for the removal of the soft-error path, and on 261211 for the reversed list order.
     *
     * @param filename the monster-spell data file to read
     * @return every monster spell in the file, last record first
     * @throws IOException if the file cannot be read
     */
    public ParseResult<MonsterSpellType> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                MonsterSpellLexer::new,
                MonsterSpellGrammar::new,
                MonsterSpellReader::extract,
                new MonsterSpellAssembler(), logger);
    }
}
