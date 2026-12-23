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

package uk.co.jackoftradesltd.backend.parser.trap;

import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;

import java.util.List;

/**
 * The text of one {@code trap.txt} record, as {@code TrapGrammar} collected it and before any of it
 * is interpreted. The values are kept as Strings, or lists of Strings, with only the directive
 * keyword and the separators removed; the two effect lists hold {@link EffectParseRecord}s, whose
 * own values are text in the same way. {@link TrapAssembler} reads the numbers and dice and looks up
 * the colour, flags and effects to make a {@link uk.co.jackoftradesltd.middle.cave.TrapKind}. The
 * one {@code int}, {@code line}, is the grammar's own note of where the record starts.
 *
 * <p>It stands in for the text that the {@code parse_trap_*} handlers ({@code init.c}) are given
 * while they fill one {@code struct trap_kind} ({@code trap.h}). The struct's {@code tidx} has no
 * component, as it is not read from the file: {@link TrapAssembler} numbers the kinds by file
 * position from 0.
 *
 * <p><strong>Two names cross over</strong>, as in C: the second field of the {@code name:} line is
 * {@link #description} (C {@code desc}, the text {@code lookupTrap} searches by), and the
 * {@code desc:} line is {@link #text} (C {@code text}).
 *
 * <p><strong>Repeated lines</strong> are folded together, as C's handlers do:
 * <ul>
 *   <li>{@code desc:} and the four message lines are joined in file order with no separator, as
 *       {@code string_append()} joins them.</li>
 *   <li>{@code flags:} and {@code save:} lines each add to one list, in file order.</li>
 *   <li>{@code graphics:}, {@code appear:} and {@code visibility:} keep the last line. An earlier
 *       line's value is lost, so the assembler never checks it, where C checks each line as it reads
 *       it. So a negative {@code appear:} number followed by a good line loads, where C stops. This
 *       is parked in {@code docs/Parked.md}.</li>
 *   <li>{@code effect:} and {@code effect-xtra:} lines each add an entry to their own list. The
 *       {@code effect-yx:}, {@code dice:} and {@code expr:} lines fill in the last entry of
 *       {@link #effects}, and their {@code -xtra} forms the last of {@link #xtraEffects}. One with no
 *       entry to act on, or an {@code expr:} whose entry has no dice, is dropped, as in C.</li>
 * </ul>
 *
 * <p>A line the record leaves out gives empty text or an empty list, never {@code null}. The one
 * component that can be {@code null} is {@link #description}, when nothing follows the second colon
 * of the {@code name:} line ({@code name:pit:}). C refuses that line as a missing field, and
 * {@link TrapAssembler} refuses the record.
 *
 * <p><strong>What the grammar takes differs from C in two places</strong> that bear on these
 * components:
 * <ul>
 *   <li>a bare {@code save:} line loads and adds nothing to {@link #saveFlags}, where C refuses it
 *       as a missing field (parked, {@code docs/Parked.md});</li>
 *   <li>an {@code appear:} number reaches the record only as digits with an optional leading minus.
 *       A trailing blank or tab, a leading {@code +} and a {@code 0x} prefix are syntax errors,
 *       where C's {@code strtoul} in base 0 loads all of them.</li>
 * </ul>
 *
 * <p>Record TrapParseRecord coded before 261105, updated on 261105 for the removal of the
 * soft-error path, commented in full on 261223 (updated that day for the bare {@code save:} line and
 * the {@code appear:} forms).
 *
 * @param name        the first field of the {@code name:} line, the grouping name, which several
 *                    kinds may share
 * @param text        the flavour text, joined across {@code desc:} lines (C {@code text}), or empty
 * @param description the rest of the {@code name:} line after the second colon, colons included: the
 *                    short description (C {@code desc}), or {@code null} if nothing follows the colon
 * @param message     the message shown when the trap is set off, joined across {@code msg:} lines,
 *                    or empty
 * @param saveMessage the message shown when the player avoids the trap, joined across
 *                    {@code msg-good:} lines, or empty
 * @param failMessage the message shown when the player does not avoid the trap, joined across
 *                    {@code msg-bad:} lines, or empty
 * @param xtraMessage the message shown when the extra effects fire, joined across {@code msg-xtra:}
 *                    lines, or empty
 * @param glyph       the display glyph from {@code graphics:}, or empty if the record has none
 * @param colour      the colour character or name from {@code graphics:}, as written; empty exactly
 *                    when {@code glyph} is. It is the rest of the line, colons included, where C's
 *                    {@code parser_parse()} ({@code parser.c}) cuts it at the next colon; parked in
 *                    {@code docs/Parked.md}
 * @param rarity      the first {@code appear:} number as text, or empty
 * @param minDepth    the second {@code appear:} number, the minimum depth, as text, or empty
 * @param maxNum      the third {@code appear:} number, the most on one level, as text, or empty (C
 *                    stores it in {@code max_num}, which {@code trap.h} marks as unused)
 * @param power       the {@code visibility:} dice text, or empty
 * @param flags       the trap flag names from every {@code flags:} line, as written, or an empty list
 * @param saveFlags   the object flag names from every {@code save:} line, as written, or an empty
 *                    list
 * @param effects     the {@code effect:} entries, in file order, or an empty list
 * @param xtraEffects the {@code effect-xtra:} entries, in file order, or an empty list
 * @param line        the 1-based line of the record's {@code name:}, for error reporting
 * @author Rowan Crowther
 */
public record TrapParseRecord(String name,
                              String text,
                              String description,
                              String message,
                              String saveMessage,
                              String failMessage,
                              String xtraMessage,
                              String glyph,
                              String colour,
                              String rarity,
                              String minDepth,
                              String maxNum,
                              String power,
                              List<String> flags,
                              List<String> saveFlags,
                              List<EffectParseRecord> effects,
                              List<EffectParseRecord> xtraEffects,
                              int line) {
}
