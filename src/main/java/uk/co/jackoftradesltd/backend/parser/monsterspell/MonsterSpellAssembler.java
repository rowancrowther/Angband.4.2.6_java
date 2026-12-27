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

package uk.co.jackoftradesltd.backend.parser.monsterspell;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.grammars.EffectAssembler;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.monsters.MonsterSpellLevel;
import uk.co.jackoftradesltd.middle.monsters.MonsterSpellType;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterSpell;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw {@link MonsterSpellParseRecord}s the grammar produced into domain
 * {@link MonsterSpellType} objects - the interpretation half of the {@code monster_spell.txt}
 * pipeline, where deliberately unconverted token text becomes enums, ints and effects. It stands
 * in for the handlers {@code parse_mon_spell_name}, {@code parse_mon_spell_message_type},
 * {@code parse_mon_spell_hit}, {@code parse_mon_spell_effect} and its {@code effect-yx},
 * {@code dice} and {@code expr} companions, and the {@code power-cutoff}, {@code lore} and
 * {@code message-*} handlers in {@code mon-init.c}, which fill one {@code struct monster_spell}
 * a line at a time.
 * <p>
 * Five conversions carry real risk of diverging from the C original, and each is commented at
 * the point it happens in {@link #assemble}:
 * <ul>
 *   <li>the spell <em>name</em>, which indexes {@code list-mon-spells.h} through
 *       {@link MonsterSpell#lookup}. C's {@code grab_name} scans that table from row 0, so
 *       {@code NONE} and {@code MAX} resolve here too. C matches the bare name in exact case;
 *       the lookup ignores case and takes the {@code RSF_} prefix as optional, the accepted
 *       enum-lookup leniency;</li>
 *   <li>the <em>optional</em> {@code msgt:} directive - 49 of the 91 shipped records omit it,
 *       and C's {@code parse_mon_spell_message_type} simply never runs for an absent line. When
 *       it is present it goes through {@link MessageType#lookupByName}, the port of
 *       {@code message_lookup_by_name}, so it may be a name or a number, and cannot be
 *       {@code NONE}. A name must be in capitals, where C ignores case: an accepted
 *       deviation;</li>
 *   <li>the <em>unsigned</em> {@code hit:}, which C reads with {@code parser_getuint} and refuses
 *       if the text starts with {@code -}; an absent {@code hit:} is 0, the {@code mem_zalloc}
 *       value;</li>
 *   <li>the effect block, delegated to {@link EffectAssembler}, which throws on the first
 *       unresolvable effect; and</li>
 *   <li>the per-power levels, delegated to {@link MonsterSpellLevelAssembler}.</li>
 * </ul>
 * <p>
 * Every failure is fatal, as in C, where each handler returns a parser error and the load stops.
 * This class throws {@link DataFileParseException} itself for an unknown spell name, an unknown
 * message type and a negative {@code hit:}, logging each first, and
 * {@link ParseUtils#parseIntString} throws for a {@code hit:} with no digits; all four name the
 * file and the line of the {@code name:} directive. A bad effect or {@code power-cutoff:} is
 * thrown from inside {@link EffectAssembler} or {@link MonsterSpellLevelAssembler}, naming its
 * own line, and passes straight through. Nothing here skips a record.
 * <p>
 * The spells come back in C's order, not file order. {@code parse_mon_spell_name} pushes each new
 * record on the head of the chain ({@code s->next = h}), so {@code monster_spells} starts with the
 * last record in the file, and the assembler puts each spell at the front of its list to match. It
 * matters only when a name is used twice: {@code monster_spell_by_index} in {@code mon-spell.c}
 * then answers the later record, and a first-match search over this list does the same.
 * <p>
 * Dice and expression text inside the effects is kept raw and checked when the roll engine
 * exists, not here (see {@link EffectAssembler}). The levels come back as C builds them:
 * {@link MonsterSpellLevelAssembler} reads an unknown lore colour as white and adds the blank
 * level 0 that {@code parse_mon_spell_name} allocates.
 *
 * <p>Class MonsterSpellAssembler coded before 260915, commented in full on 261027, name bullet
 * updated on 261219 for the move to {@code MonsterSpell.lookup}; failure and level paragraphs
 * corrected on 261219, and the {@code msgt:} bullet on 261227 for the strict message names.
 *
 * @author Rowan Crowther
 */
public class MonsterSpellAssembler implements Assembler<MonsterSpellParseRecord, List<MonsterSpellType>> {
    /**
     * Logger that records the reason just before a {@link DataFileParseException} is thrown, so the
     * failing record's line and value are in the log as well as in the exception.
     *
     * <p>Field logger coded before 260915, commented in full on 261027.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assemble every parsed monster-spell record into a {@link MonsterSpellType}, in C's order.
     *
     * <p>For each record, in file order:
     * <ol>
     *   <li><b>Name.</b> The name is looked up with {@link MonsterSpell#lookup}, not
     *       {@link MonsterSpell#lookupNoSentinel}, because C's {@code grab_name} scans from row
     *       0: {@code NONE} and {@code MAX} resolve. A name that matches no constant is fatal,
     *       as {@code PARSE_ERROR_INVALID_SPELL_NAME} is. Where C's {@code streq} wants the bare
     *       name in exact case, {@code blink} and {@code RSF_BLINK} also resolve here (accepted
     *       enum-lookup leniency).</li>
     *   <li><b>Message type.</b> An empty value means the line was absent and gives
     *       {@link MessageType#MSG_GENERIC}, C's zeroed {@code msgt}. Otherwise
     *       {@link MessageType#lookupByName} decides, and {@code null} from it is fatal, as
     *       {@code PARSE_ERROR_INVALID_MESSAGE} is.</li>
     *   <li><b>Hit chance.</b> Text starting with {@code -} is fatal, as C's {@code uint} test is,
     *       even for {@code -0}. The test looks at the first character only, so {@code " -5"}
     *       passes in C and here alike and reads as -5 ({@code strtoul} skips the blank and wraps
     *       the negative figure, which the {@code int hit} field shows as -5). Otherwise {@link ParseUtils#parseIntString} reads it in base 0, so
     *       {@code 010} is 8, and empty text, an absent {@code hit:}, is 0. Neither C nor this
     *       checks it against 0 to 100. A value too big for an {@code int} differs: C wraps it
     *       into its {@code int hit} field ({@code hit:3000000000} becomes -1294967296), and
     *       {@code parseIntString} clamps it to 2147483647, the accepted deviation "An integer
     *       too big for its C type is clamped, where C wraps it".</li>
     *   <li><b>Effects.</b> {@link EffectAssembler#assemble} returns every effect or throws.</li>
     *   <li><b>Levels.</b> {@link MonsterSpellLevelAssembler#assemble} returns every level or
     *       throws; it never returns {@code null}.</li>
     * </ol>
     * The finished spell is added at the front of the result, so the last record in the file ends
     * up first, as in C's {@code monster_spells} chain.
     *
     * <p>A fault in a spell's effects or levels is thrown from inside the effect or level
     * assembler, and passes straight through this method; no spell is dropped.
     *
     * <p>Function assemble coded before 260915, commented in full on 261027, updated on 261105 for
     * the removal of the soft-error path, and on 261219 for the name lookup through
     * {@code MonsterSpell.lookup} and the {@code hit:} clamp.
     *
     * @param records  the raw parse records, in file order
     * @param filename the data file the records came from, for error messages
     * @return the assembled monster spells, one per record, last record first
     * @throws DataFileParseException if a name, message type, hit chance, effect or level fails
     *                                to resolve
     */
    @Override
    public List<MonsterSpellType> assemble(@NotNull List<MonsterSpellParseRecord> records,
                                    String filename) {
        List<MonsterSpellType> monsterSpellTypes = new ArrayList<>();
        MonsterSpellLevelAssembler levelAssembler = new MonsterSpellLevelAssembler();

        for (MonsterSpellParseRecord record : records) {
            int line = record.line();
            String nameString = record.name();
            // While RSF_NONE is normally a sentinel value, it is valid here, so we use
            // lookup not lookupNoSentinel. [C] grab_name scans r_info_spell_flags from row 0,
            // where lookup_flag (the spells: line of monster.txt) starts at FLAG_START and skips it.
            MonsterSpell nameType = MonsterSpell.lookup(nameString);
            if (nameType == null) {
                String msg = "Monster spell starting at line: " + line +" of file: " + filename + " has " +
                        "an illegal monster spell value: " + record.name();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            // msgt: is optional. [C] parse_mon_spell_message_type never runs for an absent line,
            // leaving the mem_zalloc'd msgt of 0 - and list-message.h starts at MSG(GENERIC), so
            // zero is MSG_GENERIC. 49 of the 91 shipped records omit the directive, so treating
            // an empty value as an invalid message type would stop the load at the first of them.
            MessageType messageType = MessageType.MSG_GENERIC;
            if (!record.messageType().isEmpty()) {
                messageType = MessageType.lookupByName(record.messageType());
                if (messageType == null) {
                    String msg = "Monster spell starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal message type value: " + record.messageType();
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
            }
            int hit = 0;
            if (!record.hit().isEmpty()) {
                // The text is tested, not the number, so -0 is refused although its value is 0:
                // [C] parser_parse refuses a uint whose token starts with '-' (*tok == '-').
                if (ParseUtils.minusFound(record.hit())) {
                    String msg = "Monster spell starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal monster hit value: " + record.hit();
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                hit = ParseUtils.parseIntString("Monster spell", record.hit(), line, filename, "hit");
            }
            // EffectAssembler is all-or-nothing: it returns every effect in this spell's block or
            // throws on the first one that fails to resolve, so a spell is never built with one of
            // its effects missing. It never returns null.
            List<Effect> effects = EffectAssembler.assemble(record.effects(), filename);
            // The level assembler throws for itself on a bad power-cutoff:, naming the level's own
            // line, and never returns null, so there is nothing to check here.
            List<MonsterSpellLevel> levels = levelAssembler.assemble(record.levels(), filename);
            monsterSpellTypes.addFirst(new MonsterSpellType(nameType, messageType, hit, effects, levels));
        }

        return monsterSpellTypes;
    }
}
