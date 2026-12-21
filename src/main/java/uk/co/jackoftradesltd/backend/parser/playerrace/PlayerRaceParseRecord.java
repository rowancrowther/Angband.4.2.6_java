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

package uk.co.jackoftradesltd.backend.parser.playerrace;

import java.util.List;
import java.util.Map;

/**
 * Extraction record for one {@code p_race.txt} entry: the raw, still-unresolved fields parsed
 * by the grammar, later turned into the {@code PlayerRace} domain type by
 * {@link PlayerRaceAssembler}.
 *
 * <p>This is the boundary between the grammar and the assembler, and it stands in for the
 * {@code struct player_race} that C's {@code init_parse_p_race} fills in {@code init.c}. C's
 * {@code parse_p_race_*} handlers read each number and resolve each name the moment the line is
 * parsed; here the grammar only copies the text of each directive into a component, and
 * {@link PlayerRaceAssembler} does the reading afterwards. Each C directive has a home in the
 * record: {@code name:} is {@code name}; {@code stats:} fills {@code stats}, in the file's
 * STR, INT, WIS, DEX, CON order; the ten {@code skill-*} lines fill {@code playerSkills}, where
 * {@code skill-melee}, {@code skill-shoot}, {@code skill-throw} and {@code skill-dig} are keyed
 * {@code SKILL_TO_HIT_MELEE}, {@code SKILL_TO_HIT_BOW}, {@code SKILL_TO_HIT_THROW} and
 * {@code SKILL_DIGGING}; {@code hitdie:}, {@code exp:}, {@code infravision:}, {@code history:},
 * {@code age:}, {@code height:} and {@code weight:} fill the matching text components (the last
 * three give a base and a modifier each); {@code obj-flags:} and {@code player-flags:} fill the
 * two flag lists; and {@code values:} fills {@code values}. Three things in C's
 * {@code struct player_race} are not here: {@code body}, which C fixes at 0 and the assembler
 * does the same; {@code ridx}, which {@code finish_parse_p_race} numbers and the assembler
 * numbers from file order; and {@code next}, because the grammar's list of records is in file
 * order.
 *
 * <p>The record is only shallowly immutable: its components are final, but the maps and lists
 * are the grammar's own {@code HashMap}s and {@code ArrayList}s, so they are not read-only and
 * the maps do not keep file order. Nothing changes them after the grammar builds the record. A
 * directive the race never gave reaches here as empty text, an empty map or an empty list, never
 * as null, and the assembler relies on that: empty text reads as 0, and an empty {@code history}
 * gives a null history chart. Nothing in the record has been checked beyond what the lexer
 * accepts, so a name is held exactly as written.
 *
 * <p>A directive given twice behaves as it does in C, where the handler simply runs again. A
 * scalar, a stat or a skill takes the later text, because the grammar overwrites the component
 * or the map entry. Flag names and {@code values:} entries add to what is already there, and a
 * repeated {@code values:} name takes the later figure. A {@code values:} entry written with
 * empty brackets arrives with the text {@code "0"}, as that is what the grammar puts in when no
 * figure is given.
 *
 * <p>Record PlayerRaceParseRecord coded before 261105, updated on 261105 for the removal of the
 * soft-error path, commented in full on 261221 (the C cross-reference, the directive-to-component
 * map and the repeated-directive rules added; wording on mutability, key names and {@code line}
 * corrected).
 *
 * @param name           the race's display name, from {@code name:}, e.g. {@code "Half-Troll"}
 * @param stats          per-stat adjustments from {@code stats:}, keyed {@code STAT_STR},
 *                       {@code STAT_INT}, {@code STAT_WIS}, {@code STAT_DEX} and {@code STAT_CON},
 *                       values as raw text; empty if the race has no {@code stats:} line
 * @param playerSkills   per-skill adjustments from the {@code skill-*} lines, keyed by
 *                       {@code SKILL_*} name, values as raw text; holds only the skills the race
 *                       gave a line for
 * @param hitdie         the hit-die modifier from {@code hitdie:}, as raw text (C's {@code r_mhp})
 * @param exp            the experience factor from {@code exp:}, as raw text (C's {@code r_exp})
 * @param infraVision    the infravision range from {@code infravision:}, as raw text (C's
 *                       {@code infra})
 * @param history        the {@code history:} chart number, as raw text; the assembler resolves it
 *                       to a {@code PlayerHistoryChart}, and empty text means no chart
 * @param ageBase        the base starting age from {@code age:}, as raw text (C's {@code b_age})
 * @param ageModifier    the random age modifier from {@code age:}, as raw text (C's {@code m_age})
 * @param baseHeight     the base height from {@code height:}, as raw text
 * @param heightModifier the random height modifier from {@code height:}, as raw text
 * @param baseWeight     the base weight from {@code weight:}, as raw text
 * @param weightModifier the random weight modifier from {@code weight:}, as raw text
 * @param objectFlags    object-property flag names from {@code obj-flags:}, as written, to be
 *                       resolved to {@code ObjectFlag}s
 * @param playerFlags    player-property flag names from {@code player-flags:}, as written, to be
 *                       resolved to {@code PlayerFlag}s
 * @param values         per-element resistance figures from {@code values:}, keyed by the name as
 *                       written (the assembler refuses any that does not start with {@code RES_}),
 *                       figures as raw text
 * @param line           the 1-based source line of the race's {@code name:} directive, not of the
 *                       directive that fails; quoted in the {@code DataFileParseException} the
 *                       assembler throws if it refuses the record
 * @author Rowan Crowther
 */
public record PlayerRaceParseRecord(String name,
                                    Map<String, String> stats,
                                    Map<String, String> playerSkills,
                                    String hitdie,
                                    String exp,
                                    String infraVision,
                                    String history,
                                    String ageBase, String ageModifier,
                                    String baseHeight, String heightModifier,
                                    String baseWeight, String weightModifier,
                                    List<String> objectFlags,
                                    List<String> playerFlags,
                                    Map<String, String> values,
                                    int line) {
}
