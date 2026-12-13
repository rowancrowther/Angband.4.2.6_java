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

package uk.co.jackoftradesltd.backend.parser.activation;

import uk.co.jackoftradesltd.backend.parser.grammars.Directive;

import java.util.List;

/**
 * The raw, still-textual result of parsing a single {@code activation.txt} block,
 * as produced by the grammar and handed to {@link ActivationAssembler} for
 * resolution into a domain {@link uk.co.jackoftradesltd.middle.Activation}.
 * <p>
 * The record holds one thing: the block's {@link Directive}s, in the order they were written. As
 * the grammar builds it the {@code name:} comes first, but the record does not check that, so a
 * hand-built record may have none. {@link ActivationAssembler} refuses a record whose first
 * directive is not {@code name:} (C's {@code PARSE_ERROR_MISSING_RECORD_HEADER}), but a record
 * with no directives at all gives it nothing to refuse. Each directive carries its own name
 * ({@code "aim"}, {@code "effect-yx"} and so on), its values as the raw text the lexer cut, and
 * the line it was written on. Nothing is converted here, and a directive the file does not have
 * is simply not in the list, so an absent {@code aim:}, {@code level:}, {@code power:},
 * {@code msg:} or {@code desc:} is for the assembler to leave at C's zeroed default (false, 0 or
 * {@code null}), as {@code mem_zalloc} leaves {@code struct activation} in {@code parse_act_name}.
 *
 * <p>A repeated directive is kept every time, not only the last. C runs its {@code parse_act_*}
 * handlers on each line as it reads it, and what a repeat does depends on the directive: a later
 * {@code aim:}, {@code level:} or {@code power:} overwrites the earlier value, a later
 * {@code msg:} or {@code desc:} is appended to the earlier text ({@code string_append}), and each
 * {@code effect:} adds a new effect to the end of the list. An earlier bad line has also already
 * stopped the load before a later one is read. Keeping every directive lets
 * {@link ActivationAssembler} do the same. Interpretation (integer conversion, joining
 * {@code msg:} and {@code desc:}, effect resolution, error reporting) is deliberately deferred to
 * the assembler, which stops the load with the file and the line of the directive that failed.
 * {@code finish_parse_act} in {@code obj-init.c} just counts, copies and numbers the records, and
 * the assembler does that too.
 *
 * <p>Class ActivationParseRecord coded before 260815, commented in full on 261213. Rewritten on
 * 261208 for the record that holds a list of directives where it held a field per directive.
 *
 * @param directives the block's directives in file order, the {@code name:} first when the
 *                   grammar built the record
 * @author Rowan Crowther
 */
public record ActivationParseRecord(List<Directive> directives) {}