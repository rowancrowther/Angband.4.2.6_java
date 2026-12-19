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

import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;

import java.util.List;

/**
 * One {@code name:} block of {@code monster_spell.txt}, exactly as the grammar read it.
 * <p>
 * This is the flat, uninterpreted hand-off between the parser and
 * {@link MonsterSpellAssembler}: every field is the raw token text, with no lookup, conversion
 * or validation applied. {@code hit} is a {@link String} rather than an {@code int} for that
 * reason - turning it into a number is the assembler's job, so that a malformed value is refused
 * with a {@code DataFileParseException} naming the file line, not an exception from inside the
 * grammar.
 * <p>
 * An absent optional directive arrives as an empty string rather than null in this record,
 * because the grammar initializes each accumulator before the alternation that fills it.
 * {@code messageType} is the one that matters: it is empty for the 49 shipped records that carry
 * no {@code msgt:} line. The tiers in {@link MonsterSpellLevelParseRecord} are the exception: an
 * absent colour or power is null there, not empty.
 * <p>
 * The C original keeps one {@code struct monster_spell} ({@code monster.h}) per block and fills
 * it in the {@code parse_mon_spell_*} handlers registered by {@code init_parse_mon_spell} in
 * {@code mon-init.c}. Each component here is the raw text of what one of those handlers reads:
 * {@code name:} (looked up in {@code r_info_spell_flags} for the spell's index), {@code msgt:}
 * (looked up as a message type), {@code hit:} (a {@code uint} in the directive, an {@code int}
 * in the struct), the {@code effect:} family, and the tier directives ({@code power-cutoff:},
 * {@code lore:}, the three {@code lore-color-*:} lines and the four {@code message-*:} lines).
 * The lookups and conversions happen later, in the assemblers.
 *
 * <p>Record MonsterSpellParseRecord coded before 261105, updated on 261105 for the removal of
 * the soft-error path, commented in full on 261219.
 *
 * @param name        the spell's name, without its {@code RSF_} prefix
 * @param messageType the message type without its {@code MSG_} prefix, empty if not given
 * @param hit         the base to-hit chance as written, empty if not given; nothing checks it
 *                    against 0 to 100, in C or here, though the assembler refuses a minus sign
 *                    as C's {@code uint} does
 * @param effects     the spell's effect blocks, in file order
 * @param levels      the spell's power tiers, in file order; empty when the block has no lore,
 *                    colour, message or {@code power-cutoff:} line, in which case
 *                    {@link MonsterSpellLevelAssembler} supplies the blank level 0 that C
 *                    allocates at {@code name:} time
 * @param line        the file line of the {@code name:} directive, for error messages
 * @author Rowan Crowther
 */
public record MonsterSpellParseRecord(String name,
                                      String messageType,
                                      String hit,
                                      List<EffectParseRecord> effects,
                                      List<MonsterSpellLevelParseRecord> levels,
                                      int line) {

    /**
     * One power tier within a spell block - the lore and messages that apply from a given spell
     * power upwards.
     * <p>
     * {@code power} is null for every tier that no {@code power-cutoff:} directive leads: the run
     * of lore, colour and message lines straight after {@code name:}, and any run that comes back
     * after an {@code effect:}, {@code hit:} or {@code msgt:} line or after a cutoff block. That
     * is not a defect: the C original allocates a level at {@code name:} time
     * ({@code parse_mon_spell_name} in {@code mon-init.c}), so the lore and messages before the
     * first cutoff belong to an implicit tier whose power is zero, and every later line edits the
     * last tier. Every shipped record has such a first run. {@link MonsterSpellLevelAssembler}
     * merges a later power-less tier into the one before it.
     * <p>
     * The free-text fields arrive already concatenated where a directive was repeated, matching
     * the C original's {@code string_append} rather than an overwrite. An absent text field is
     * empty, but an absent colour is null: the assembler reads null as "not named" (dark for a new
     * tier, the earlier colour kept when merging) and any text as a colour to look up.
     *
     * <p>Record MonsterSpellLevelParseRecord coded before 261219, commented in full on 261219.
     *
     * @param power            the power cutoff as written (C reads an {@code int}, so a sign or
     *                         {@code 0x} prefix is kept as text), or null for a tier no
     *                         {@code power-cutoff:} line leads
     * @param loreDesc         the lore text, empty if not given
     * @param loreBaseColour   the normal lore colour, a code or a name as written, null if not given
     * @param loreResistColour the resisted lore colour, as written, null if not given
     * @param loreImmuneColour the immune lore colour, as written, null if not given
     * @param visMessage       the message shown when the cast is seen, empty if not given
     * @param invisMessage     the message shown when the player is blind, empty if not given
     * @param missMessage      the message shown when the spell misses, empty if not given
     * @param saveMessage      the message shown when the player saves, empty if not given
     * @param line             the file line the tier began on, for error messages: the
     *                         {@code power-cutoff:} line for a tier with a power, otherwise the
     *                         first lore, colour or message line of the run
     * @author Rowan Crowther
     */
    public record MonsterSpellLevelParseRecord(String power,
                                               String loreDesc,
                                               String loreBaseColour,
                                               String loreResistColour,
                                               String loreImmuneColour,
                                               String visMessage,
                                               String invisMessage,
                                               String missMessage,
                                               String saveMessage,
                                               int line) {
    }
}
