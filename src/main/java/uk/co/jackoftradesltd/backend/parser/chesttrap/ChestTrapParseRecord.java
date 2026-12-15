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

package uk.co.jackoftradesltd.backend.parser.chesttrap;

import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;

import java.util.List;

/**
 * Shallowly immutable extraction record for one {@code chest_trap.txt} record, as captured by
 * {@code ChestTrapGrammar}: the raw, still-unresolved fields, later turned into a
 * {@link uk.co.jackoftradesltd.middle.objects.ChestTrap} by {@link ChestTrapAssembler}.
 *
 * <p><strong>What it stands in for.</strong> C has no extraction record. {@code parse_chest_trap_name}
 * in {@code obj-chest.c} allocates a zeroed {@code struct chest_trap} ({@code object.h}), and the
 * handlers after it, {@code parse_chest_trap_code} through {@code parse_chest_trap_msg_death}, fill
 * it in place as each line is read. This record holds the same raw fields, one component each:
 * {@code name}, {@code code}, {@code level}, {@code effect}, {@code destroy}, {@code magic},
 * {@code msg} and {@code msg_death} (as {@code msgDeath}). Two C fields have no component:
 * {@code next}, because the list of records is already in file order, and {@code pval}, covered
 * below. {@code line} has no C field either; {@code parser.c} keeps the line number itself.
 *
 * <p>Only the components are fixed: none can be reassigned, but {@code effect} is the list the
 * grammar built (an {@code ArrayList}), held as given and not copied, so a caller could still add
 * to or remove from it. Today nothing does: {@link ChestTrapAssembler} passes it to
 * {@code EffectAssembler.assemble}, which only reads it. This is the same shallow immutability as
 * {@code BodyParseRecord} and {@code CurseParseRecord}, whose parked fix is a copy in a compact
 * constructor (see {@code docs/Parked.md}); a copy here would have to allow a {@code null}
 * {@code effect}, which {@link ChestTrapAssembler} treats as no effects.
 *
 * <p>Every value that is an integer, a boolean or an enum in the domain type is carried here as a
 * {@code String}, so that a value the assembler cannot read is reported against its line instead
 * of failing in the grammar. {@code code:} takes the rest of the line, so any text reaches the
 * record. The three number directives, {@code level:}, {@code destroy:} and {@code magic:}, take
 * the lexer's {@code EFFECT_INTEGER} token: an optional sign, an optional {@code 0x}, one or more
 * hexadecimal digits ({@code a} to {@code f} count), then any tail up to a colon or the end of the
 * line. So {@code 0x19}, {@code 010} and {@code 1 yes} reach the record as written, and so does
 * {@code level:abc}, which the assembler then refuses as C refuses it ({@code strtol} reads no
 * digit, {@code PARSE_ERROR_NOT_NUMBER} in {@code parser.c}). Text that does not start that way,
 * such as {@code destroy:yes}, fails in the lexer and never reaches a record. A directive that was
 * <em>absent</em> arrives as {@code ""} (the grammar's {@code @init} defaults), except
 * {@code msg:} and {@code msg-death:}, which arrive as {@code null} as C leaves {@code NULL}.
 *
 * <p>Repeated lines follow C's handlers. A repeated {@code code:} or {@code level:} replaces the
 * earlier text. A repeated {@code msg:} or {@code msg-death:} is joined onto the text so far with
 * nothing between, as {@code string_append} does ({@code "a"} then {@code "b"} gives
 * {@code "ab"}). A repeated {@code destroy:} or {@code magic:} keeps the last, where C never clears
 * the flag, a parked deviation (see {@code destroy} below). A second {@code name:} starts a fresh
 * record, as {@code parse_chest_trap_name} allocates a fresh zeroed trap. The directives after
 * {@code name:} may come in any order, as C registers each on its own.
 *
 * <p>A directive that is <em>present but has no value</em>, such as a bare {@code level:}, is a
 * syntax error, as C refuses it ({@code PARSE_ERROR_MISSING_FIELD} in {@code parser.c}). ANTLR's
 * error recovery usually conjures the missing token, so the component holds its label,
 * {@code "<missing EFFECT_INTEGER>"} or {@code "<missing STRING>"}; only when the next token
 * cannot follow is it {@code null}. {@code ChestTrapReader} throws on any syntax error before the
 * assembler runs, so the assembler never sees either form from the grammar. Its guards for a
 * {@code null} name, code, effect list, {@code destroy:} and {@code magic:} cover a hand-built
 * record, and {@code level:} has none.
 *
 * <p>There is no {@code pval} component. C synthesizes that field while parsing, one bit per record
 * in file order ({@code parse_chest_trap_name} in {@code obj-chest.c}); here it belongs to
 * {@link uk.co.jackoftradesltd.middle.objects.enums.ChestTrapCode}, so nothing at parse time needs it.
 *
 * <p>Record ChestTrapParseRecord coded before 261215, commented in full on 261215, C counterpart
 * and number-token description corrected on 261215.
 *
 * @param name     the trap's display name; not unique across records
 * @param code     the trap's identifier, resolved to a {@code ChestTrapCode} by the assembler
 * @param level    the minimum chest level this trap can appear on, unparsed; C keeps a trap in
 *                 the draw for a chest when {@code trap->level <= level}
 *                 ({@code pick_one_chest_trap})
 * @param effect   the trap's effect blocks in file order, one per {@code effect:} line, as C
 *                 appends each new effect at the tail of the list; may be empty, and may hold
 *                 several. A {@code dice:} or {@code expr:} line is folded into the last block, as
 *                 C binds it to the tail of the list, and is ignored when no block precedes it
 *                 ({@code expr:} also when that block has no dice), as in C. An
 *                 {@code effect-yx:} line is folded in the same way, though C registers no such
 *                 directive for chest traps (an accepted deviation; see {@code ChestTrapReader})
 * @param destroy  whether springing the trap destroys the chest's contents, as the
 *                 {@code destroy:} text written: any non-zero number, such as {@code "1"}, sets it
 *                 as in C, {@code "0"} does not, and {@code ""} means no line; a repeated line
 *                 keeps the last, where C never clears the flag (parked)
 * @param magic    whether the trap is magical rather than physical, as the {@code magic:} text
 *                 written, read as {@code destroy} is
 * @param msg      the message shown when the trap fires; {@code null} when absent; repeated
 *                 {@code msg:} lines are joined end to end with no separator, as C's
 *                 {@code string_append} does
 * @param msgDeath the message shown if the trap kills the character, C's {@code msg_death};
 *                 {@code null} when absent; repeated {@code msg-death:} lines are joined as
 *                 {@code msg} is
 * @param line     the line the record's {@code name:} was found on, for error reporting
 * @author Rowan Crowther
 */
public record ChestTrapParseRecord(String name,
                                   String code,
                                   String level,
                                   List<EffectParseRecord> effect,
                                   String destroy,
                                   String magic,
                                   String msg,
                                   String msgDeath,
                                   int line) {
}
