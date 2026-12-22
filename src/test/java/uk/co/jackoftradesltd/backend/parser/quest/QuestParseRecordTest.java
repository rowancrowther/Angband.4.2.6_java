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

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.grammars.quest.QuestGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.quest.QuestLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for the contents of the {@link QuestParseRecord}s that {@code QuestGrammar} builds, before any
 * assembly.
 *
 * <p>Expected values come from C: {@code parser_parse} ({@code parser.c}) counts every line, comments and
 * blanks included, and takes a {@code str} field to the end of the line untrimmed; the hooks in
 * {@code player-quest.c} fill the quest started by the last {@code name:}. The values stay as text here,
 * so no race data is needed.
 *
 * <p>Class QuestParseRecordTest coded on 261222, commented in full on 261222.
 *
 * @author Rowan Crowther
 */
class QuestParseRecordTest {

    private static List<QuestParseRecord> parse(String text) {
        QuestLexer lexer = new QuestLexer(CharStreams.fromString(text));
        QuestGrammar parser = new QuestGrammar(new CommonTokenStream(lexer));
        List<QuestParseRecord> records = parser.file().quests;
        assertEquals(0, parser.getNumberOfSyntaxErrors());
        return records;
    }

    private static Directive directive(String name, String value, int line) {
        return new Directive(name, List.of(value), line);
    }

    @Test
    void aRecordHoldsEachDirectiveWithItsNameValueAndLine() {
        List<QuestParseRecord> records = parse("""
                name:Sauron
                level:99
                race:Sauron, the Sorcerer
                number:1
                """);

        assertEquals(List.of(new QuestParseRecord(List.of(
                directive("name", "Sauron", 1),
                directive("level", "99", 2),
                directive("race", "Sauron, the Sorcerer", 3),
                directive("number", "1", 4)))), records);
    }

    @Test
    void commentsAndBlankLinesCountTowardsTheLineNumber() {
        List<QuestParseRecord> records = parse("""
                # header

                name:A

                # between
                level:1
                """);

        assertEquals(List.of(directive("name", "A", 3), directive("level", "1", 6)),
                records.getFirst().directives());
    }

    @Test
    void numericValuesStayAsTheTextTheFileHas() {
        List<Directive> directives = parse("""
                name:A
                level:0x1F
                level:+5
                level:ab
                number:010
                number:-1
                """).getFirst().directives();

        assertEquals(List.of("A", "0x1F", "+5", "ab", "010", "-1"),
                directives.stream().map(d -> d.values().getFirst()).toList());
    }

    @Test
    void textValuesKeepColonsAndEndBlanks() {
        List<Directive> directives = parse("name: A:B \nrace: no such: race \n").getFirst().directives();

        assertEquals(List.of(directive("name", " A:B ", 1), directive("race", " no such: race ", 2)),
                directives);
    }

    @Test
    void eachNameStartsANewRecordAndDirectivesKeepFileOrder() {
        List<QuestParseRecord> records = parse("""
                name:A
                number:2
                level:5
                number:3
                name:B
                name:C
                level:7
                """);

        assertEquals(List.of(
                new QuestParseRecord(List.of(
                        directive("name", "A", 1),
                        directive("number", "2", 2),
                        directive("level", "5", 3),
                        directive("number", "3", 4))),
                new QuestParseRecord(List.of(directive("name", "B", 5))),
                new QuestParseRecord(List.of(
                        directive("name", "C", 6),
                        directive("level", "7", 7)))), records);
    }

    @Test
    void aFileWithNoQuestsGivesNoRecords() {
        assertEquals(List.of(), parse(""));
        assertEquals(List.of(), parse("# only a comment\n\n"));
    }
}
