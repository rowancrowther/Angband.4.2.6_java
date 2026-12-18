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

package uk.co.jackoftradesltd.backend.parser.monster;

import uk.co.jackoftradesltd.middle.monsters.MonsterSpellText;

import java.util.List;

/**
 * The raw, unresolved result of parsing one {@code monster.txt} record: every field is captured as the
 * plain text the grammar read, and cross-references (base, blows, drops, mimics, friends, shapes) are
 * left as names or strings for the {@code MonsterAssembler} to resolve into domain objects. The nested
 * records hold the multi-part directives. This is the DTO layer between the ANTLR grammar and the
 * assembler; {@code line} carries the source line number for error messages.
 *
 * <p>Each directive of C's {@code init_parse_monster} ({@code mon-init.c}) has a component here, so
 * nothing the {@code parse_monster_*} functions store is lost. Where C overwrites a scalar on each
 * line ({@code speed:}, {@code glyph:} and the rest), the record keeps the last line's text; where C
 * chains entries, the record keeps a list in the order C's chain ends up in (noted per component).
 * Two orderings are not kept: the interleaving of {@code flags:} and {@code flags-off:} lines, and the
 * position of {@code base:} among the other lines; see {@code flagsOn} and {@code base}.
 *
 * <p>Class MonsterParseRecord coded before 260815, commented in full on 261218, {@code plural}
 * documented as {@code null} when absent, updated on 261218 for {@code spellPowerFromSpellLine},
 * {@code spellMessages} and the order of each list; directive names corrected to the data file's
 * ({@code hit-points:}, {@code armor-class:}, {@code experience:}) on 261218.
 *
 * @param name             the monster's internal/display name ({@code name:})
 * @param plural           the plural form of the name ({@code plural:}), {@code null} if not given, as C
 *                         leaves {@code plural} NULL. C also leaves it NULL for an empty
 *                         {@code plural:} line; the grammar refuses that line instead (open item in
 *                         {@code docs/grammar_issues.md})
 * @param base             the {@code base:} monster-base name, resolved by the assembler. Only the
 *                         last {@code base:} line is kept and it is applied first, whereas C applies
 *                         each {@code base:} line where it falls, so a {@code glyph:} or
 *                         {@code flags-off:} line before it is overridden (accepted deviation,
 *                         {@code docs/Accepted_Deviations.md})
 * @param glyph            the display glyph as written ({@code glyph:}), empty if inherited from
 *                         the base
 * @param colour           the display colour code ({@code color:})
 * @param speed            the speed value as text ({@code speed:})
 * @param hitPoints        the hit-point value as text ({@code hit-points:}), empty if not given
 * @param light            the light radius as text ({@code light:}), empty if not given
 * @param hearing          the hearing value as text ({@code hearing:}), empty if not given
 * @param smell            the smell value as text ({@code smell:}), empty if not given
 * @param shapes           the {@code shape:} base/race names this monster can polymorph into,
 *                         unresolved, in reverse file order, as C prepends each to its
 *                         {@code shapes} chain
 * @param colourCycleGroup the visuals-cycler group name ({@code color-cycle:}), empty if none
 * @param colourCycleName  the visuals-cycler entry name within that group, empty if none
 * @param armourClass      the armour class as text ({@code armor-class:}), empty if not given
 * @param sleepiness       the sleepiness value as text ({@code sleepiness:}), empty if not given
 * @param depth            the native depth as text ({@code depth:}), empty if not given
 * @param spellPowerFromSpellLine {@code true} if the last of the record's {@code depth:} and
 *                         {@code spell-power:} lines was {@code spell-power:}; {@code false} if it
 *                         was {@code depth:} or neither line appears. The assembler refuses a minus
 *                         in {@code spellPower} only when this is {@code true}, as C reads
 *                         {@code spell-power:} as a {@code uint} and {@code depth:} as an
 *                         {@code int}
 * @param rarity           the rarity value as text ({@code rarity:}), empty if not given
 * @param experience       the experience value as text ({@code experience:}), empty if not given
 * @param blows            the {@code blow:} entries, each a raw method/effect/damage triple, in
 *                         file order, as C appends each blow to the end of its chain
 * @param flagsOn          the race flag codes to add ({@code flags:}), each without its
 *                         {@code RF_} prefix, unresolved, in file order across every
 *                         {@code flags:} line
 * @param flagsOff         the race flag codes to remove ({@code flags-off:}), unresolved, in file
 *                         order. The two lists lose how the lines interleaved: C adds and removes
 *                         one line at a time, so {@code flags-off:X} then {@code flags:X} leaves X on,
 *                         but the assembler adds every {@code flagsOn} code and then removes every
 *                         {@code flagsOff} code, leaving X off (accepted deviation,
 *                         {@code docs/Accepted_Deviations.md})
 * @param innateFreq       the innate-attack frequency as text ({@code innate-freq:}), empty if
 *                         not given; the assembler then stores 4 if the race has an innate spell
 *                         and 0 if not, as C's {@code parse_monster_spells} does
 * @param spellFreq        the spell-cast frequency as text ({@code spell-freq:}), empty if not
 *                         given; the assembler then stores 4 if the race has a spell that is
 *                         neither innate nor a breath and 0 if not, as C's
 *                         {@code parse_monster_spells} does
 * @param spellPower       the spell power as text: the value of the last {@code depth:} or
 *                         {@code spell-power:} line, as C's {@code parse_monster_depth} seeds
 *                         {@code spell_power} from the level and a later {@code spell-power:}
 *                         overrides it; empty if neither line is given
 * @param spells           the monster spell codes ({@code spells:}), each without its
 *                         {@code RSF_} prefix, unresolved
 * @param spellMessages    the {@code message-vis:}, {@code message-invis:} and
 *                         {@code message-miss:} entries, in reverse file order across all three,
 *                         as C prepends each to its {@code spell_msgs} chain
 * @param desc             the monster's descriptive text ({@code desc:}): every {@code desc:} line
 *                         joined end to end with no separator, as C's {@code string_append} does;
 *                         empty if there is none, which the assembler stores as {@code null} text
 * @param drops            the {@code drop:} and {@code drop-base:} entries, in reverse file order
 *                         across both directives, as C prepends each to its {@code drops} chain; a
 *                         {@code drop-base:} entry has an empty {@code name}
 * @param mimics           the {@code mimic:} entries this monster can disguise itself as, in
 *                         reverse file order, as C prepends each to its {@code mimic_kinds} chain
 * @param friends          the {@code friends:} entries: other races summoned alongside this one,
 *                         in reverse file order, as C prepends each to its {@code friends} chain
 * @param friendsBase      the {@code friends-base:} entries: allies of a named monster base
 *                         summoned alongside this one, in reverse file order, as C prepends each
 *                         to its {@code friends_base} chain
 * @param line             the source line the record's {@code name:} directive started on, for
 *                         error messages
 * @author Rowan Crowther
 */
public record MonsterParseRecord(String name,
                                 String plural,
                                 String base,
                                 String glyph,
                                 String colour,
                                 String speed,
                                 String hitPoints,
                                 String light,
                                 String hearing,
                                 String smell,
                                 List<String> shapes,
                                 String colourCycleGroup,
                                 String colourCycleName,
                                 String armourClass,
                                 String sleepiness,
                                 String depth,
                                 boolean spellPowerFromSpellLine,
                                 String rarity,
                                 String experience,
                                 List<MonsterBlowParseRecord> blows,
                                 List<String> flagsOn,
                                 List<String> flagsOff,
                                 String innateFreq,
                                 String spellFreq,
                                 String spellPower,
                                 List<String> spells,
                                 List<SpellMessageParseRecord> spellMessages,
                                 String desc,
                                 List<MonsterDropParseRecord> drops,
                                 List<MonsterMimicParseRecord> mimics,
                                 List<MonsterFriendsParseRecord> friends,
                                 List<MonsterFriendsParseRecord> friendsBase,
                                 int line) {

    /**
     * One {@code message-vis:}, {@code message-invis:} or {@code message-miss:} entry: the text
     * that replaces one spell's standard message when the player sees the monster, cannot see
     * it, or the spell misses. The spell name and text are left unresolved; the message type is
     * not, because the grammar knows it from which directive matched.
     *
     * <p>Class SpellMessageParseRecord coded before 261218, commented in full on 261218, updated
     * on 261218 once {@code messageType} became an enum.
     *
     * @param messageType   which directive the entry came from: {@code VIS}, {@code INVIS} or
     *                      {@code MISS}, set by the grammar as C's {@code parse_monster_msg_vis},
     *                      {@code _invis} and {@code _miss} each pass their own constant
     * @param spellName     the spell name as written, without its {@code RSF_} prefix, resolved
     *                      by the assembler
     * @param messageString the message text, or {@code null} when the line has none; the
     *                      assembler stores a {@code null} or blank-only message as empty, as C's
     *                      {@code add_alternate_spell_message} does
     * @author Rowan Crowther
     */
    public record SpellMessageParseRecord(MonsterSpellText.MonsterSpellMessageType messageType,
                                          String spellName,
                                          String messageString) {
    }
    
    /**
     * One {@code mimic:} entry: the tval/sval pair of an object kind this monster can disguise
     * itself as, unresolved.
     *
     * <p>Both parts are kept as written. C's {@code parse_monster_mimic} resolves them with
     * {@code tval_find_idx}, {@code lookup_sval} and {@code lookup_kind}, refusing an unknown tval
     * or sval, so the {@code MonsterAssembler} does the same lookups.
     *
     * <p>Class MonsterMimicParseRecord coded before 261218, commented in full on 261218.
     *
     * @param tVal the object tval name (or number) as text
     * @param sVal the object kind (sval) name as text
     * @author Rowan Crowther
     */
    public record MonsterMimicParseRecord(String tVal,
                                          String sVal) {
    }

    /**
     * One {@code blow:} entry: a monster attack's method, effect and damage dice, all
     * unresolved. {@code effect} and {@code damage} may be empty - an omitted effect resolves to
     * {@code NONE} and an omitted damage to a zeroed die in {@link MonsterAssembler}.
     *
     * <p>C's {@code blow} directive is {@code sym method ?sym effect ?rand damage}: the method is
     * required, the other two optional, and each is looked up (method, effect) or rolled
     * (damage) only when the assembler resolves it.
     *
     * <p>Class MonsterBlowParseRecord coded before 261218, commented in full on 261218.
     *
     * @param method the blow method name, resolved against the loaded {@code BlowMethod}s
     * @param effect the blow effect name, empty if none given
     * @param damage the damage dice expression as text, empty if none given
     * @author Rowan Crowther
     */
    public record MonsterBlowParseRecord(String method,
                                         String effect,
                                         String damage) {
    }

    /**
     * One {@code drop:} or {@code drop-base:} entry: an object this monster can drop, with its
     * allocation chance and quantity range, all unresolved. A {@code drop:} entry names a
     * specific object kind; a {@code drop-base:} entry leaves {@code name} empty, meaning any
     * object of that tval.
     *
     * <p>Class MonsterDropParseRecord coded before 261218, commented in full on 261218.
     *
     * @param type   the object tval name as text
     * @param name   the object kind name (sval) as text, empty for a {@code drop-base:} entry
     * @param chance the drop chance percentage as text
     * @param min    the minimum quantity as text; C refuses a value over 99
     * @param max    the maximum quantity as text; C refuses a value over 99
     * @author Rowan Crowther
     */
    public record MonsterDropParseRecord(String type,
                                         String name,
                                         String chance,
                                         String min,
                                         String max) {
    }

    /**
     * One {@code friends:} or {@code friends-base:} entry: an ally summoned alongside this
     * monster, with its chance, count die and group role, all unresolved. Shared between both
     * directives - for {@code friends-base:} {@code name} is a monster-base name rather than a
     * race name.
     *
     * <p>Class MonsterFriendsParseRecord coded before 261218, commented in full on 261218.
     *
     * @param chance the summon chance percentage as text
     * @param number the count-die expression as text (e.g. {@code "1d2"}); both grammar rules
     *               require it, as C's {@code rand} field does, so it is never empty
     * @param name   for {@code friends:}, the ally's race name, or {@code "same"} in any case
     *               (C's {@code finish_parse_monster} uses {@code my_stricmp}) for this monster's
     *               own race; for {@code friends-base:}, a monster-base name
     * @param role   the group role ({@code servant}/{@code bodyguard}, lower case only, as C
     *               compares with {@code streq}), empty for the default plain member role
     * @author Rowan Crowther
     */
    public record MonsterFriendsParseRecord(String chance,
                                            String number,
                                            String name,
                                            String role) {
    }
}
