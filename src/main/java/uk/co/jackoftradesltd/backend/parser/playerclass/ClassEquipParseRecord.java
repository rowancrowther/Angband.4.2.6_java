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

package uk.co.jackoftradesltd.backend.parser.playerclass;

/**
 * The raw, unvalidated capture of a single {@code equip:} line from {@code class.txt} — one
 * piece of a class's starting equipment. The five text components hold the file text exactly as
 * the lexer cut it, with nothing interpreted (a "lossless DTO"); {@code line} is the one
 * component that is not text. Interpretation into a
 * {@link uk.co.jackoftradesltd.middle.player.StartItem} — resolving the tval, parsing the
 * quantities and expanding the exclusion options — is deferred to {@link ClassEquipAssembler},
 * which refuses a bad value with a {@code DataFileParseException} naming the file line.
 *
 * <p>Format: {@code equip:tval:sval:min:max:eopts}.
 *
 * <p>What reaches a record is decided by {@code PlayerClassLexer.g4}, not by the assembler. The
 * tval and the sval are read as text, so a number in either is kept as the text it was written
 * in. The min and the max are read as numbers, so a value the lexer cannot read as a number is a
 * syntax error in the grammar and no record is made for the line.
 *
 * <p>C cross-reference: {@code init.c} registers the line as
 * {@code "equip sym tval sym sval uint min uint max sym eopts"} and {@code parse_class_equip()}
 * reads it. The five text components are those five fields in the same order, and {@code line} has
 * no field in C, where the parser keeps the line number itself. C reads {@code min} and {@code max}
 * as {@code uint}s and {@code parser.c} refuses one only when {@code strtoul} reads nothing or the
 * first character is {@code -}; the lexer lets a sign, a hex prefix and trailing text through, so a
 * record can hold {@code "-1"}, {@code "+7"}, {@code "0x07"} or {@code "7x"}, and it is the
 * assembler that decides which of those C would refuse. The 99 ceiling on {@code min} and
 * {@code max} and the birth-option check on {@code eopts} are also the assembler's, not the
 * record's.
 *
 * <p>Record ClassEquipParseRecord coded before 261105, commented in full on 261220, updated on
 * 261105 for the removal of the soft-error path and on 261220 for what the lexer lets through.
 *
 * @param tValue the item's base type as written, a name such as {@code "sword"} or a number
 *               (resolved to a {@code TValue} by the assembler)
 * @param sValue the item's subtype as written, a name such as {@code "Dagger"} or a number
 *               (resolved later by lookup)
 * @param min    the minimum quantity granted at birth, as the number text the lexer read, which
 *               may carry a sign, a hex prefix or trailing text (for example {@code "+7"} or {@code "7x"})
 * @param max    the maximum quantity granted at birth, as the number text the lexer read, with the
 *               same latitude as {@code min}
 * @param eopts  the birth-option exclusion clause ({@code "none"}, or a space/{@code |}-separated
 *               list), cut at the first colon as C's {@code strtok} on {@code ":"} cuts it
 * @param line   the 1-based source line of the {@code equip:} directive, quoted in the
 *               {@code DataFileParseException} the assembler throws if it refuses the record
 * @author Rowan Crowther
 */
public record ClassEquipParseRecord(String tValue,
                                    String sValue,
                                    String min,
                                    String max,
                                    String eopts,
                                    int line) {
}
