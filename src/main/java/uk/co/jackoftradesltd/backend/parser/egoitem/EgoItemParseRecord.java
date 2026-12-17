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

package uk.co.jackoftradesltd.backend.parser.egoitem;

import uk.co.jackoftradesltd.backend.parser.grammars.Directive;

import java.util.List;

/**
 * The raw, still-textual result of parsing a single {@code ego_item.txt} entry, as produced by the
 * grammar and handed to {@link EgoItemAssembler} for resolution into an {@code EgoItem}.
 *
 * <p>The record holds one thing: the entry's {@link Directive}s, in the order they were written.
 * As the grammar builds it the {@code name:} comes first and every other directive
 * ({@code info:}, {@code alloc:}, {@code type:}, {@code item:}, {@code combat:},
 * {@code min-combat:}, {@code act:}, {@code time:}, {@code flags:}, {@code flags-off:},
 * {@code values:}, {@code min-values:}, {@code desc:}, {@code slay:}, {@code brand:},
 * {@code curse:}) follows in any order and any number of times. The record itself checks nothing,
 * so a hand-built record may have no directives, or a first directive that is not {@code name:}.
 * Each directive carries its own name, its values as the raw text the lexer cut, and the line it
 * was written on. Nothing is converted here, and a directive the file does not have is simply
 * not in the list.
 *
 * <p>A repeated directive is kept every time, not only the last. C runs its {@code parse_ego_*}
 * handlers in {@code obj-init.c} on each line as it reads it, and what a repeat does depends on
 * the directive: a later {@code info:}, {@code alloc:}, {@code combat:}, {@code min-combat:},
 * {@code act:} or {@code time:} overwrites the earlier value, a later {@code desc:} is appended to
 * the earlier text ({@code string_append}), and each {@code type:}, {@code item:}, {@code slay:},
 * {@code brand:}, {@code flags:}, {@code flags-off:}, {@code values:}, {@code min-values:} or
 * {@code curse:} adds to what the earlier ones set. Every handler but {@code parse_ego_name}
 * returns {@code PARSE_ERROR_MISSING_RECORD_HEADER} when no {@code name:} has been seen, and an
 * earlier bad line has already stopped the load before a later one is read. Keeping every
 * directive lets {@link EgoItemAssembler} do the same. Interpretation (integer and dice
 * conversion, flag, value, slay, brand and curse lookup, kind resolution, error reporting) is
 * deliberately deferred to the assembler, which stops the load with the file and the line of the
 * directive that failed.
 *
 * <p>Class EgoItemParseRecord coded before 261216, commented in full on 261217.
 *
 * @param directives the entry's directives in file order, the {@code name:} first when the
 *                   grammar built the record
 * @author Rowan Crowther
 */
public record EgoItemParseRecord(List<Directive> directives) {
}
