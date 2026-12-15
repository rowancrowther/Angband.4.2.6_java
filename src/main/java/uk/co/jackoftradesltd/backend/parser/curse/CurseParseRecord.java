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

package uk.co.jackoftradesltd.backend.parser.curse;

import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;

import java.util.List;
import java.util.Map;

/**
 * Shallowly immutable extraction record for one {@code curse.txt} entry: the raw, still-unresolved
 * text of each directive as {@code CurseGrammar} read it, later turned into the {@code Curse}
 * domain type by {@link CurseAssembler}. Nothing here is converted or checked, so a value that C
 * refuses (a weight outside 16 bits, an unknown flag) is still in the record for the assembler to
 * refuse. The component references cannot be reassigned, but the lists and the map they hold are
 * the grammar's own mutable ones, not copies; nothing mutates them after construction today.
 * <p>
 * It stands in for C's {@code struct curse} in {@code object.h} and the {@code struct object} it
 * points to, as the {@code parse_curse_*} handlers in {@code obj-init.c} fill them in. A record
 * begins at a {@code name:} line, as C allocates a fresh, zeroed curse in {@code parse_curse_name}:
 * a second {@code name:} starts a new record that inherits nothing from the first, and a directive
 * before the first {@code name:} never reaches a record (C returns
 * {@code PARSE_ERROR_MISSING_RECORD_HEADER}; here the grammar reports a syntax error).
 * <p>
 * What a repeated or misplaced directive leaves in the record, as in C:
 * <ul>
 *   <li>{@code weight:}, {@code combat:} and {@code time:} assign, so the last line wins;</li>
 *   <li>{@code msg:} appends with no separator, so two lines make one string;</li>
 *   <li>{@code type:}, {@code flags:} and {@code conflict-flags:} accumulate across lines, and a
 *       {@code values:} label given twice keeps its last value, as C's second write over the same
 *       modifier or resistance does;</li>
 *   <li>{@code desc:} and {@code conflict:} keep one entry per line in file order, with
 *       {@code conflict:} text held whole, never split at a {@code |} (an accepted deviation, see
 *       {@link CurseAssembler});</li>
 *   <li>{@code effect:} starts a new {@link EffectParseRecord}, and {@code effect-yx:},
 *       {@code dice:} and {@code expr:} amend the last one. With no effect before them they leave
 *       no trace, as in C where each returns {@code PARSE_ERROR_NONE}, and {@code expr:} leaves
 *       none either when the last effect has no dice, as C's {@code effect->dice == NULL} test
 *       does.</li>
 * </ul>
 * A directive that is never written leaves what C's {@code mem_zalloc} leaves, expressed as the
 * component's own absent value: {@code ""} for the text of {@code weight:}, {@code combat:} and
 * {@code time:} (C's zero), {@code null} for {@code msg:} (C's {@code NULL} {@code effect_msg}),
 * and an empty list or map for the rest.
 *
 * <p>Class CurseParseRecord coded before 260815, commented in full on 261215 (absent
 * {@code msg:} documented as {@code null} and repeated {@code msg:} lines as appended on 261020,
 * shallow immutability and the absent {@code combat:} value on 261215, C struct and handlers,
 * repeated and misplaced directives added on 261215, re-checked against {@code obj-init.c} and
 * the grammar the same day).
 *
 * @param name             the curse's name, the text of the {@code name:} line that begins the
 *                         record; never {@code null}, as a record cannot begin without one
 * @param type             the object base types this curse can appear on, one entry per
 *                         {@code type:} line in file order, by tvalue name; a name given twice is
 *                         held twice, where C's {@code poss[tval] = true} holds it once; empty if
 *                         there is no {@code type:} line
 * @param weightAdjustment the weight adjustment applied to a cursed item, unparsed; {@code ""}
 *                         if the line is absent (no adjustment)
 * @param combatToH        the combat to-hit adjustment, unparsed; {@code ""} if the
 *                         {@code combat:} line is absent
 * @param combatToD        the combat to-damage adjustment, unparsed; {@code ""} if the
 *                         {@code combat:} line is absent
 * @param combatToA        the combat to-AC adjustment, unparsed; {@code ""} if the
 *                         {@code combat:} line is absent
 * @param effects          the curse's effect blocks in file order, each already amended by the
 *                         {@code effect-yx:}, {@code dice:} and {@code expr:} lines that follow
 *                         it; empty if there is no {@code effect:} line
 * @param flags            the {@code flags:} directive's raw tokens, every line in file order; a
 *                         {@code HATES_}/{@code IGNORE_}-prefixed token sets an element flag,
 *                         everything else is an object flag; empty if absent
 * @param values           the {@code values:} directive as label/value text pairs, in the order
 *                         each label was first written; a {@code RES_}-prefixed key is an element
 *                         resistance level, everything else an additive object modifier; empty if
 *                         absent
 * @param message          the message shown when the curse triggers; repeated {@code msg:} lines
 *                         are appended with no separator, as C does, and it is {@code null}
 *                         if the line is absent, as C leaves {@code effect_msg} NULL
 * @param desc             the curse's description, one entry per {@code desc:} line in file order;
 *                         the assembler joins them with no separator, as C's {@code string_append}
 *                         does; empty if absent
 * @param conflict         the names of curses this one conflicts with, one whole name per
 *                         {@code conflict:} line, resolved to instances by the assembler's second
 *                         pass; empty if absent
 * @param cFlag            the object flags that conflict with this curse, every
 *                         {@code conflict-flags:} line's raw tokens in file order, as C's
 *                         {@code conflict_flags} bits; an object that has one of them cannot take
 *                         the curse; empty if absent
 * @param time             raw dice string from the record's own {@code time:} line (C's
 *                         {@code curse->obj->time}), or {@code ""} if absent; the assembler parses
 *                         it into the {@code Random} set on the curse's object, zero when empty. It
 *                         belongs to the record, not to the last {@link EffectParseRecord}
 * @param line             the source line the record begins on, which is the line of its
 *                         {@code name:} directive, for error reporting
 * @author Rowan Crowther
 */
public record CurseParseRecord(String name,
                               List<String> type,
                               String weightAdjustment,
                               String combatToH,
                               String combatToD,
                               String combatToA,
                               List<EffectParseRecord> effects,
                               List<String> flags,
                               Map<String, String> values,
                               String message,
                               List<String> desc,
                               List<String> conflict,
                               List<String> cFlag,
                               String time,
                               int line) {
}
