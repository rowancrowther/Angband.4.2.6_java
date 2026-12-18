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

package uk.co.jackoftradesltd.backend.parser.flavour;

/**
 * The raw, unresolved form of one {@code flavor:} or {@code fixed:} line from
 * {@code flavor.txt}, as produced by {@code FlavourGrammar}. Every field is kept
 * as its source string so the grammar stays free of domain concerns. The
 * {@link FlavourAssembler} parses the index and resolves the colour; the sval
 * symbol of a fixed record is resolved one level up, in
 * {@link FlavourKindAssembler}, which has the block's tval.
 *
 * <p>A {@code fixed:} line and a plain {@code flavor:} line share this record;
 * they are told apart by {@link #sVal()} — non-null for a fixed record, null for
 * a plain flavour. C does the same: {@code init.c} registers both
 * {@code "flavor uint index sym attr ?str desc"} and
 * {@code "fixed uint index sym sval sym attr ?str desc"} against the one handler,
 * {@code parse_flavor_flavor()}, which asks {@code parser_hasval(p, "sval")} to decide
 * whether a sub-type was given and otherwise stores {@code SV_UNKNOWN}.
 *
 * <p>The record carries only what is on the line itself. The tval and the glyph
 * ({@code d_char}) that {@code parse_flavor_flavor()} copies from the file-scope statics
 * {@code flavor_tval} and {@code flavor_glyph} belong to the enclosing {@code kind:} block,
 * so they live in {@link FlavourKindParseRecord}. The record also does no validation.
 * C's {@code parser_getuint()} refusal of a non-numeric or negative index, the colour
 * lookup ({@code color_char_to_attr()} for a one-character code, {@code color_text_to_attr()}
 * for a name) and the sval lookup all happen when the {@link FlavourAssembler} and
 * {@link FlavourKindAssembler} read it, so for example {@code "-1"} is a legal index here.
 *
 * <p>Examples of what the grammar hands in: {@code flavor:1:d:Plain} gives
 * {@code ("1", null, "d", "Plain")}; {@code fixed:2:Escaping:r:Ruby} gives
 * {@code ("2", "Escaping", "r", "Ruby")}; a scroll line {@code flavor:5:w} gives
 * {@code ("5", null, "w", null)}.
 *
 * <p>Class FlavourParseRecord coded before 261218, commented in full on 261218.
 *
 * @param index the flavour's numeric index ({@code fidx} in C), still as text
 * @param sVal  the sub-type symbol a {@code fixed:} line binds to (resolved the
 *              way C's {@code lookup_sval} does), or {@code null} for a plain
 *              {@code flavor:} line
 * @param attr  the colour, as a single-character code or a colour name
 * @param text  the flavour description, or {@code null} when the line has none
 *              or nothing follows the colon after the colour: scroll flavours,
 *              whose names are generated at runtime, and a {@code fixed:} line
 *              with no description, as C's optional {@code desc} allows
 * @param line  the source line number, retained for error messages
 * @author Rowan Crowther
 */
public record FlavourParseRecord(String index,
                                 String sVal,
                                 String attr,
                                 String text,
                                 int line) {
}
