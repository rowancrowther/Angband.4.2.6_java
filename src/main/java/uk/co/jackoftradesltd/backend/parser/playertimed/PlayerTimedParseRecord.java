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

package uk.co.jackoftradesltd.backend.parser.playertimed;

import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;

import java.util.List;

/**
 * The raw, still-textual capture of one {@code name:} record in {@code player_timed.txt}, exactly
 * as the grammar read it and before any resolution to domain types. It is the hand-off between the
 * generated parser and {@link PlayerTimedAssembler}: every field is a {@code String}, a list of
 * strings or sub-records, or (for {@code line}) an {@code int}, so that parsing stays lossless and
 * all validation — enum look-ups, integer parsing, brand/slay resolution, the "1-character means
 * dummy" grade rule — happens in one place, the assembler, which stops the load at the first value
 * that does not resolve.
 *
 * <p>Fields that a record may omit are captured as the empty string (or an empty list), including
 * the two effect chains. The one exception is a grade's down message, which is {@code null} when the
 * line gives none (see {@link PlayerTimedGradeParseRecord}).
 *
 * <p><b>Repeated directives:</b> {@code grade:}, {@code fail:}, {@code flags:},
 * {@code on-begin-effect:} and {@code on-end-effect:} add up, so they are lists. The text directives
 * ({@code desc:}, {@code on-end:}, {@code on-increase:} and {@code on-decrease:}) also add up, and
 * their lines are joined with no separator into one string, as C's {@code string_append} does. A
 * repeated single-value directive ({@code msgt:}, {@code resist:}, {@code brand:}, {@code slay:},
 * {@code lower-bound:} and {@code flag-synonym:}, whose code and exactness are replaced together)
 * keeps its last line, as C's handler overwrites its field. {@code brand:} and {@code slay:} are
 * single strings because C holds a single {@code temp_brand}/{@code temp_slay} index.
 *
 * <p><b>Effect chains:</b> every {@code on-begin-effect:} or {@code on-end-effect:} line opens one
 * more {@link EffectParseRecord} on its chain, in file order, as C appends a new effect to the end of
 * {@code on_begin_effect} or {@code on_end_effect}. An {@code effect-dice:} line is already folded
 * into the effect opened last, whichever chain that is and whatever lines sit in between, as C's
 * {@code ps->e} does, so the assembler sees each effect with its own dice and never sees the
 * directive. The grammar refuses an {@code effect-dice:}, {@code effect-yx:}, {@code effect-msg:} or
 * {@code effect-expr:} line that comes with no effect open (straight after {@code name:}, before the
 * effect line, or after a new {@code name:}), as C returns {@code PARSE_ERROR_MISSING_RECORD_HEADER}
 * for it, so the load stops with a {@code ParseCancellationException}. {@code effect-expr:} is
 * refused in one more case: the open effect has no {@code effect-dice:} yet, as C's handler tests
 * {@code ps->e->dice} as well as {@code ps->e}, and for the same reason (an expression binds a
 * variable of the dice string, so it has nothing to bind to).
 *
 * <p><b>C cross-reference:</b> {@code player-timed.c}, the {@code parse_player_timed_*} handlers
 * registered in {@code init_parse_player_timed()}, which fill a {@code struct timed_effect_data}
 * through the {@code struct timed_effect_parse_state} pair {@code t} (the record open) and {@code e}
 * (the effect open). Every {@code name:} line sets {@code t} and clears {@code e}, so a record here
 * ends where the next {@code name:} line begins. The record carries no behaviour: the fields C resolves while it parses (food scaling of a grade maximum, the 32767
 * ceiling on a grade maximum or lower bound, the brand, slay, element and message-type look-ups) are
 * all left to {@link PlayerTimedAssembler}.
 *
 * <p>Class PlayerTimedParseRecord coded before 261119, commented in full on 261221 (updated on
 * 261119 for the two effect fields becoming lists, and on 261221 for the repeated-directive rules,
 * the absent down message, the refusal of an effect directive with no effect open, and the
 * {@code effect-expr:} no-dice refusal).
 *
 * @param name             the {@code name:} token — a {@code TMD_*} identifier, still unprefixed
 * @param description      the {@code desc:} free text
 * @param grades           the ordered {@code grade:} lines (see {@link PlayerTimedGradeParseRecord})
 * @param onEnd            the {@code on-end:} message, or empty
 * @param onIncrease       the {@code on-increase:} message, or empty
 * @param onDecrease       the {@code on-decrease:} message, or empty
 * @param msgT             the {@code msgt:} message-type token, or empty
 * @param fail             the {@code fail:} conditions, one per line, newest line first because the
 *                         grammar adds each at the head, as C links each line in at the head of its
 *                         list (see {@link FailureParseRecord})
 * @param onBeginEffect    the {@code on-begin-effect:} blocks, one raw {@link EffectParseRecord} per
 *                         line in file order, each carrying its own {@code effect-dice:}; empty if none
 * @param onEndEffect      the {@code on-end-effect:} blocks, one raw {@link EffectParseRecord} per
 *                         line in file order, each carrying its own {@code effect-dice:}; empty if none
 * @param resist           the {@code resist:} element token, or empty
 * @param brand            the {@code brand:} code, or empty; a later line replaces an earlier one
 * @param slay             the {@code slay:} code, or empty; a later line replaces an earlier one
 * @param flagSynonymFlag  the object-property code from {@code flag-synonym:}, or empty
 * @param flagSynonymValue the {@code flag-synonym:} exactness flag ("0"/non-"0"), or empty
 * @param lowerBound       the {@code lower-bound:} value, or empty
 * @param flags            the accumulated {@code flags:} tokens (e.g. {@code NONSTACKING})
 * @param line             the source line the record opened on, for error messages
 * @author Rowan Crowther
 */
public record PlayerTimedParseRecord(String name,
                                     String description,
                                     List<PlayerTimedGradeParseRecord> grades,
                                     String onEnd,
                                     String onIncrease,
                                     String onDecrease,
                                     String msgT,
                                     List<FailureParseRecord> fail,
                                     List<EffectParseRecord> onBeginEffect,
                                     List<EffectParseRecord> onEndEffect,
                                     String resist,
                                     String brand,
                                     String slay,
                                     String flagSynonymFlag,
                                     String flagSynonymValue,
                                     String lowerBound,
                                     List<String> flags,
                                     int line) {

    /**
     * One {@code grade:} line, still textual. A grade is
     * {@code colour:max:status:up-message[:down-message]}. A single-character status or up-message
     * is the "dummy" sentinel the assembler collapses to {@code null}; the down-message has no such
     * rule and is kept as written. The assembler resolves {@code colour} to a {@link ColourEnum} and
     * parses {@code max} to an int.
     *
     * <p>The down-message is optional. With no fifth field, or a colon with no text after it, it is
     * {@code null}, as C's zeroed {@code down_msg}; the empty string never arrives from the grammar.
     * Note that the components run {@code msgDown} then {@code msgUp}, the reverse of the file's
     * up-then-down order, so a constructor call must put the down-message first.
     *
     * <p><b>C cross-reference:</b> {@code player-timed.c}, function {@code parse_player_timed_grade()},
     * whose directive is {@code grade sym color int max sym name sym up_msg ?sym down_msg}. C tests
     * {@code strlen(...) == 1} on the status and the up-message only, and reads the colour as a
     * full name when it is longer than one character and as a one-letter code otherwise; that
     * choice, and the range checks on {@code max}, are the assembler's here.
     *
     * <p>Class PlayerTimedGradeParseRecord coded before 261221, commented in full on 261221.
     *
     * @param colour  the one-letter code or full colour name
     * @param max     the inclusive upper bound of this grade's range
     * @param status  the status-line label (single character = suppress)
     * @param msgDown the message shown on falling into this grade, or {@code null} if the line gives none
     * @param msgUp   the message shown on rising into this grade, or single-character dummy
     * @author Rowan Crowther
     */
    public record PlayerTimedGradeParseRecord(String colour,
                                              String max,
                                              String status,
                                              String msgDown,
                                              String msgUp) {
    }

    /**
     * One {@code fail:} line, still textual — a condition under which the status fails to apply.
     * A record may carry several. {@code type} is the numeric selector ("1"–"5": object flag,
     * resist, vulnerability, player flag, timed effect) and {@code value} is the flag/element/effect
     * token the assembler resolves against the matching enum.
     *
     * <p>The lines of a record are held newest first (see {@code fail} on
     * {@link PlayerTimedParseRecord}), as C links each new {@code struct timed_failure} in at the head
     * of {@code ps->t->fail}. C resolves the token as it parses, by the code: an object flag
     * ({@code 1}), an element name ({@code 2} and {@code 3}), a player flag ({@code 4}) or a timed
     * effect name ({@code 5}); any other code is {@code PARSE_ERROR_INVALID_FLAG}.
     *
     * <p><b>C cross-reference:</b> {@code player-timed.c}, function {@code parse_player_timed_fail()}.
     *
     * <p>Class FailureParseRecord coded before 261221, commented in full on 261221.
     *
     * @param type  the numeric condition selector, "1"–"5"
     * @param value the flag/element/effect token to resolve
     * @author Rowan Crowther
     */
    public record FailureParseRecord(String type,
                                     String value) {
    }
}
