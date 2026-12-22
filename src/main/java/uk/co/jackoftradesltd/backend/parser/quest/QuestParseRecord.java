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

package uk.co.jackoftradesltd.backend.parser.quest;

import uk.co.jackoftradesltd.backend.parser.grammars.Directive;

import java.util.List;

/**
 * The raw, still-textual form of a single {@code quest.txt} record, produced by
 * {@code QuestGrammar} and consumed by {@link QuestAssembler}.
 *
 * <p>A record is one {@code name:} line and the {@code level:}, {@code race:} and {@code number:} lines
 * that follow it, up to the next {@code name:}. C has no such record: in {@code player-quest.c},
 * {@code parse_quest_name} starts a {@code struct quest}, and {@code parse_quest_level},
 * {@code parse_quest_race} and {@code parse_quest_number} fill the one started last, each as its line is
 * read. The grammar's {@code quest} rule makes the same grouping, so that the assembler gets one record
 * per quest. The struct's other fields, such as {@code index} and {@code cur_num}, are not read from the
 * file and so are not here.
 *
 * <p>Per the suite's "grammars extract, readers assemble" split, the grammar does no interpretation:
 * it copies each directive's value out verbatim as a {@code String} inside a {@link Directive} and
 * leaves all conversion (integer parsing, monster-race lookup) to the assembler. Keeping the values as
 * raw text here means a bad value that the lexer accepts (a {@code level} of {@code ab} or {@code -1}, an
 * unknown race name) reaches the assembler and can be reported with its original spelling. A line that the
 * lexer or grammar rejects ({@code level:x1}, {@code level:99:7}) stops the load before any record is
 * assembled.
 *
 * <p>The {@code directives} are in file order. The first is always {@code name}; the rest are any mix of
 * {@code level}, {@code race} and {@code number}, each of which may repeat or be absent, as C allows.
 * Nothing in the record enforces that: a hand-built one can start with any directive, which is why
 * {@link QuestAssembler} checks for a name itself.
 *
 * <p>Record QuestParseRecord coded before 261105, commented in full on 261222 (C counterpart named;
 * earlier updates 261105 for the removal of the soft-error path, 261118 for the directive list and
 * grouping, and 261222 for the malformed-value sentence).
 *
 * @param directives the record's directives in file order, each carrying its name, its raw value and
 *                   its line
 * @author Rowan Crowther
 */
public record QuestParseRecord(List<Directive> directives) {
}
