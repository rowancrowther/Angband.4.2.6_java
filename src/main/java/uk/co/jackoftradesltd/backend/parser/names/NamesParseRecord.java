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

package uk.co.jackoftradesltd.backend.parser.names;

import java.util.List;

/**
 * Extraction record for one {@code names.txt} section: a random-name fragment list, later turned
 * into the {@code Name} domain type by {@link NamesAssembler}. The grammar builds one per
 * {@code section:} line, holding the {@code word:} lines that follow it.
 *
 * <p>It stands in for C's {@code struct names_parse} ({@code init.c}), which holds the current
 * section number, a count of words per section and a linked list of words per section. C's
 * {@code parse_names_section} only sets the current section, and {@code parse_names_word}
 * prepends each word to that section's list, so C's lists come out in reverse file order. The
 * grammar here keeps one record per {@code section:} line instead and appends, so {@code word}
 * is in file order and its {@code size()} is C's count. Joining the records of a repeated
 * section into one list is left to {@code MiscRegistry.setNames}, and the section number is read
 * and range-checked by {@link NamesAssembler}, not here.
 *
 * <p>The record is only shallowly immutable: it keeps the grammar's own word list without copying
 * it, so {@code word()} hands that list back. {@link NamesAssembler} copies it before building a
 * {@code Name}, so nothing downstream sees a later change.
 *
 * <p>Record NamesParseRecord coded before 260915, commented in full on 261219 ({@code line} added
 * 261027; immutability note added 261219; C cross-reference added 261219).
 *
 * @param section the section number as text, resolved to an {@code int} by the assembler
 * @param word    the name fragments belonging to this section, in file order; each is the whole
 *                text after {@code word:}, as C's {@code parser_getstr} gives it
 * @param line    the file line of the {@code section:} directive, for the assembler's error
 *                messages
 * @author Rowan Crowther
 */
public record NamesParseRecord(String section,
                               List<String> word,
                               int line) {
}
