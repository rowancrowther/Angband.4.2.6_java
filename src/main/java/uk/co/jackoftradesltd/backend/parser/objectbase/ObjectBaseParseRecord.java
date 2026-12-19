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

package uk.co.jackoftradesltd.backend.parser.objectbase;

import java.util.List;

/**
 * Extraction record for one {@code object_base.txt} entry: the raw, still-unresolved fields
 * parsed by the grammar, later turned into the {@code ObjectBase} domain type by
 * {@link ObjectBaseAssembler}. Nothing in the project changes the record, or the {@code flags}
 * list it holds, once the grammar has built it.
 *
 * <p>The components stand in for the {@code struct object_base} slots that the
 * {@code parse_object_base_*} handlers in {@code obj-init.c} write: {@code parse_object_base_name}
 * (the tval and the optional name), {@code parse_object_base_graphics} (the colour),
 * {@code parse_object_base_break}, {@code parse_object_base_max_stack} and
 * {@code parse_object_base_flags}. C resolves each value as its line arrives. Here the record keeps the
 * text and {@link ObjectBaseAssembler} resolves it later, so a bad tval, colour, flag or number
 * is not noticed until then. The one extra component is {@code line}, which C does not store: it
 * is there so the assembler's error messages can name the record.
 *
 * <p>After {@code name:} the other directives may be left out, so a component can arrive empty,
 * and {@link ObjectBaseAssembler} gives each empty value what C's copied defaults hold:
 * <ul>
 *   <li>{@code name} is {@code ""} when the {@code name:} line has no plural part. C leaves
 *       {@code kb->name} NULL, and the assembler turns {@code ""} into {@code null};</li>
 *   <li>{@code colour} is {@code ""} when the record has no {@code graphics:} line. C never runs
 *       its colour handler then, so the colour keeps the zero of the copied defaults, which is
 *       {@code COLOUR_DARK};</li>
 *   <li>{@code breakChance} and {@code maxStack} hold the record's own {@code break:} or
 *       {@code max-stack:} value, or else the file-wide {@code default:} value, which the grammar's
 *       {@code file} rule folds in before the record is collected. They are {@code ""} only when
 *       neither gave one, and {@code ParseUtils.parseIntString} reads {@code ""} as 0, the zeroed
 *       default of C. C copies the running {@code default:} values into a record when its
 *       {@code name:} line arrives, so a {@code default:} line anywhere changes only the records
 *       after it. The grammar takes {@code default:} lines only before the first {@code name:},
 *       and one after it is a syntax error: an accepted deviation, recorded under "Object base"
 *       in {@code docs/Accepted_Deviations.md}, which the shipped file never reaches;</li>
 *   <li>{@code flags} is an empty list when the record has no {@code flags:} line.</li>
 * </ul>
 *
 * <p>Record ObjectBaseParseRecord coded before 261219, commented in full on 261219.
 *
 * @param name        the name part of the {@code name:} line, after the tval; {@code ""} when the
 *                    line has none
 * @param tVal        the object tval name as text, resolved to {@code TValue} by the assembler
 * @param colour      the display colour code as text, resolved to {@code ColourEnum}; the last
 *                    {@code graphics:} line if there are several, {@code ""} when there is none
 * @param flags       the flag names, unresolved, from every {@code flags:} line in the record, in
 *                    file order; empty when there is none. The assembler offers each name to the
 *                    object flags, the kind flags and the element flags, and a name that one of
 *                    them accepts sets its bit, so a {@code HATES_} or {@code IGNORE_} name sets an
 *                    element bit, while another name sets an object flag or a kind flag
 * @param breakChance the break-chance percentage as text: the record's own, else the file-wide
 *                    default; {@code ""} when neither was given
 * @param maxStack    the maximum stack size as text: the record's own, else the file-wide
 *                    default; {@code ""} when neither was given
 * @param line        the line of the record's {@code name:} line, for error messages
 * @author Rowan Crowther
 */
public record ObjectBaseParseRecord(String name, String tVal, String colour,
                                    List<String> flags, String breakChance,
                                    String maxStack, int line) {
}
