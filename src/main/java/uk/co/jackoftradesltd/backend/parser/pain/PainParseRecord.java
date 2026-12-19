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

package uk.co.jackoftradesltd.backend.parser.pain;

import java.util.List;

/**
 * Raw parse record for one {@code type:} block of {@code pain.txt}, produced by {@code PainGrammar}
 * and consumed by {@link PainAssembler}. Following the pipeline's raw-string DTO convention, it
 * holds only unresolved text: no serial or message is interpreted until assembly.
 *
 * <p>{@code messages} arrives as {@code [typeNum, msg1..msgN]} - the {@code type:} serial number is
 * carried as element 0 ahead of the {@code message:} strings, for the assembler to peel off. N is
 * whatever the file holds: the grammar takes any number of {@code message:} lines after a
 * {@code type:} line, so a set may have none or more than seven. {@code PainAssembler} is where the
 * count is checked: it refuses more than seven and pads fewer with {@code null}.
 * {@code line} is the source line of the {@code type:} header, quoted in the
 * {@code DataFileParseException} the assembler throws if it refuses the block.
 *
 * <p>C has no counterpart to this record: {@code mon-init.c} builds a {@code struct monster_pain}
 * straight from the two line handlers, {@code parse_pain_type} (the {@code uint} serial, stored as
 * {@code pain_idx}) and {@code parse_pain_message} (fills {@code messages[7]} in order, refusing an
 * eighth). Here the grammar only collects the text and this record carries it to
 * {@link PainAssembler}, which does what those two handlers do. For example, {@code type:5} with
 * {@code message:a} and {@code message:b} gives {@code messages = ["5", "a", "b"]}, and a bare
 * {@code type:5} gives {@code ["5"]}; {@code line} is that of the {@code type:} line in both cases.
 *
 * <p>Record PainParseRecord coded before 261105, updated on 261105 for the removal of the
 * soft-error path, commented in full on 261219 (message count corrected from seven to any number,
 * C cross-reference and worked examples added).
 *
 * @param messages the serial number followed by the raw message strings, however many the block has
 * @param line     the 1-based source line of this block's {@code type:} header
 * @author Rowan Crowther
 */
public record PainParseRecord(List<String> messages, int line) {
}
