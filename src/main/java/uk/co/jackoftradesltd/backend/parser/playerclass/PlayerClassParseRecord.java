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

package uk.co.jackoftradesltd.backend.parser.playerclass;

import java.util.List;
import java.util.Map;

/**
 * The raw, unvalidated capture of one whole class entry from {@code class.txt} — the root DTO the
 * grammar hands to {@link PlayerClassAssembler} to become a
 * {@link uk.co.jackoftradesltd.middle.player.PlayerClass}. Every scalar is held as verbatim file text,
 * and the three maps ({@link #stats}, {@link #baseSkills}, {@link #skillIncrements}) are keyed by
 * the grammar's own token names (e.g. {@code "STAT_STR"}, {@code "SKILL_TO_HIT_MELEE"}); resolving
 * those to enums, parsing the integers and folding in the cross-file references all happen in the
 * assembler, where a bad value is fatal to the whole load, as it is in C.
 *
 * <p>The record mirrors C's {@code struct player_class} ({@code player.h}) as filled by the
 * {@code parse_class_*} handlers of {@code init.c}: {@code c_adj} is {@link #stats}, {@code c_skills}
 * and {@code x_skills} are {@link #baseSkills} and {@link #skillIncrements}, {@code c_mhp},
 * {@code c_exp}, {@code max_attacks}, {@code min_weight} and {@code att_multiply} are the five scalars,
 * {@code title[10]} is {@link #titles}, {@code flags} and {@code pflags} are {@link #oFlags} and
 * {@link #pFlags}, {@code start_items} is {@link #equipment} and {@code magic} is {@link #magic}.
 * C's {@code cidx} is not here: it is given out after the whole file is read, by
 * {@code finish_parse_class()}.
 *
 * <p>The {@code skill-*} lines each carry a base and an increment: the base goes into
 * {@link #baseSkills} and the increment into {@link #skillIncrements}, under the same key. C's
 * {@code player-calcs.c} adds the increment in proportion to character level, as
 * {@code x_skills * level / 10} with integer division, so an increment of 45 adds 4 at level 1 and 22
 * at level 5; it is not a step taken once every ten levels.
 *
 * <p><b>Absent lines.</b> A class with no {@code hitdie:}, {@code exp:}, {@code max-attacks:},
 * {@code min-weight:} or {@code strength-multiplier:} line carries {@code ""} for that scalar, which
 * the assembler reads as 0, as C's zero-filled class does. A {@code stats:} line fills all five stat
 * keys at once, so the stat map is either empty or complete; each {@code skill-*} line fills one key
 * in both skill maps, and a skill with no line has no entry. A repeated {@code stats:} or
 * {@code skill-*} line replaces the earlier one.
 *
 * <p>C's {@code title[10]} holds ten titles and {@code parse_class_title()} refuses an eleventh with
 * {@code PARSE_ERROR_TOO_MANY_ENTRIES}; this record only carries the titles it is given.
 *
 * <p>Record PlayerClassParseRecord coded before 261221, commented in full on 261221.
 *
 * @param name            the class's display name, e.g. {@code "Ranger"}
 * @param stats           per-stat adjustments, keyed by {@code STAT_*} name, values as raw text
 * @param baseSkills      starting skill levels, keyed by {@code SKILL_*} name, values as raw text
 * @param skillIncrements per-ten-level skill growth, keyed by {@code SKILL_*} name, values as raw text
 * @param hitdie          the class's hit-die contribution, as raw text
 * @param exp             the class's experience-penalty percentage, as raw text
 * @param maxAttacks      the maximum blows per round, as raw text
 * @param minWeight       the no-penalty weapon-weight threshold (tenths of a pound), as raw text
 * @param strengthMult    the strength multiplier in the blows formula, as raw text
 * @param equipment       the starting-equipment entries (from both class-level and in-book {@code equip:}
 *                        lines, since C's {@code parse_class_equip()} files both on the class), in file
 *                        order; C's {@code start_items} chain is the reverse, which
 *                        {@link ClassEquipAssembler} produces
 * @param oFlags          object-property flag names as written in the file (shipped data omits the
 *                        {@code OF_} prefix, but the lexer keeps whatever is written), to be resolved
 *                        to {@code ObjectFlag}s
 * @param pFlags          player-property flag names as written in the file (shipped data omits the
 *                        {@code PF_} prefix, but the lexer keeps whatever is written), to be resolved
 *                        to {@code PlayerFlag}s
 * @param titles          the per-level class titles, in file order
 * @param magic           the caster profile, or {@code null} for a class with no {@code magic:} line;
 *                        a non-null value is not always a valid profile, since a repeated
 *                        {@code magic:} line arrives as a record whose three scalars are all
 *                        {@code null} (see {@link ClassMagicParseRecord})
 * @param line            the 1-based source line of the {@code name:} line, for error reporting
 * @author Rowan Crowther
 */
public record PlayerClassParseRecord(String name,
                                     Map<String, String> stats,
                                     Map<String, String> baseSkills,
                                     Map<String, String> skillIncrements,
                                     String hitdie,
                                     String exp,
                                     String maxAttacks,
                                     String minWeight,
                                     String strengthMult,
                                     List<ClassEquipParseRecord> equipment,
                                     List<String> oFlags,
                                     List<String> pFlags,
                                     List<String> titles,
                                     ClassMagicParseRecord magic,
                                     int line) {
}