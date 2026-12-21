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

package uk.co.jackoftradesltd.backend.parser.playerproperty;

import java.util.List;

/**
 * Raw, unresolved parse record for one {@code player_property.txt} entry, as emitted
 * by the {@code PlayerPropertyGrammar} parser. Every field except {@code line} is kept as
 * the text the grammar matched ({@code bindui} as lists of that text). The grammar checks
 * the shape of a line, not what it means, so a {@code code:} on an {@code element} record or a
 * {@code value:} on a {@code player} record reaches the record as written. All interpretation
 * (mapping strings to enums, parsing numbers, refusing what C refuses) is deferred to
 * {@link PlayerPropertyAssembler}, so this type stays decoupled from the churning domain
 * API - the grammar-extracts, assembler-resolves split used across the parser suite. The
 * assembler does not look the {@code bindui} entry names up either: it stores each name and tag
 * as one string.
 *
 * <p>A directive that has no line in the record leaves its field as the empty string. C leaves
 * an absent {@code name:} or {@code desc:} {@code NULL}; that is an accepted deviation, set out
 * in the {@link PlayerPropertyAssembler} class block.
 *
 * <p>Record PlayerPropertyParseRecord coded before 261105, updated on 261105 for the removal of
 * the soft-error path, and on 261221 for the corrected {@code code}, {@code bindui},
 * {@code value} and class-block wording.
 *
 * @param type   the record's {@code type:} value - {@code player}, {@code object} or
 *               {@code element}.
 * @param code   the {@code code:} value: the flag name to resolve ({@code PF_}/
 *               {@code OF_} is prepended by the assembler's lookup). Kept for every record
 *               type, an {@code element} record included, which the assembler then refuses.
 *               The last {@code code:} line wins. Empty when the record has no {@code code:}
 *               line.
 * @param bindui the {@code bindui:} lines, each as a four-element list in field order
 *               {@code [entryName, tag, aux, value]}: the UI-entry base name, its
 *               {@code <TAG>} (empty when absent), the aux text (such as {@code "0"},
 *               {@code "1"} or {@code "0x1"}, which the assembler reads as C does, in base 0,
 *               and takes as aux when non-zero), and the value text ({@code "special"} or
 *               whatever follows the aux's colon: the grammar does not check it is a number,
 *               the assembler does). The outer list holds one entry per {@code bindui:}
 *               line, in file order (may be empty).
 * @param name   the {@code name:} display text. The last {@code name:} line wins. Empty when
 *               there is none.
 * @param desc   the {@code desc:} text, the lines joined with no separator as C's
 *               {@code string_append} joins them if the file spread it over several
 *               {@code desc:} lines. Empty when there is none.
 * @param value  the {@code value:} text, an optional minus sign and decimal digits, whatever
 *               the record's type: {@code 1}/{@code 3}/{@code -1} on the shipped
 *               {@code element} records for resistance/immunity/vulnerability, but a
 *               {@code value:} on a {@code player} or {@code object} record, or a figure
 *               other than those three, is kept as written (the assembler keeps it only for
 *               an {@code element} record). The last {@code value:} line wins. Empty when
 *               there is none.
 * @param line   the 1-based source line the record started on, quoted in the
 *               {@code DataFileParseException} the assembler throws if it refuses the record.
 * @author Rowan Crowther
 */
public record PlayerPropertyParseRecord(String type, String code,
                                        List<List<String>> bindui, String name,
                                        String desc, String value, int line) {
}
