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

package uk.co.jackoftradesltd.backend.parser;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.history.HistoryGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.history.HistoryLexer;
import uk.co.jackoftradesltd.backend.parser.history.HistoryParseRecord;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins what {@link HistoryParseRecord} holds when the generated {@code HistoryGrammar} builds it,
 * before {@code HistoryAssembler} reads it. The record is a plain carrier, so the C reference is the
 * pair of handlers in {@code init.c} that run once per line: {@code parse_history_chart} (fields
 * {@code chart}, {@code next}, {@code roll}) starts a new entry, and {@code parse_history_phrase}
 * ({@code str text}) {@code string_append}s onto that entry's text, so every {@code phrase:} line
 * joins the one before it with nothing between.
 *
 * <p>The tests feed text straight to the lexer and grammar, with no reader and no assembler, so what
 * they see is the raw text of each number (C converts them in the handler; the port converts them in
 * {@code HistoryAssembler}) and the line each {@code chart:} directive was written on.
 *
 * <p>Class HistoryParseRecordTest coded on 261218, commented in full on 261218.
 *
 * @author Rowan Crowther
 */
class HistoryParseRecordTest {

    /**
     * Runs {@code text} through {@code HistoryLexer} and {@code HistoryGrammar}'s {@code file} rule
     * and returns the records, in file order.
     *
     * <p>Function records coded on 261218, commented in full on 261218.
     *
     * @param text the contents of a {@code history.txt}-style file
     * @return the parse records the grammar built
     */
    private static List<HistoryParseRecord> records(String text) {
        HistoryLexer lexer = new HistoryLexer(CharStreams.fromString(text));
        HistoryGrammar parser = new HistoryGrammar(new CommonTokenStream(lexer));
        return parser.file().records;
    }

    /**
     * {@code parse_history_chart} reads {@code chart}, {@code next} and {@code roll} with
     * {@code parser_getuint} and {@code parser_getint}, so C converts the text at once; the record
     * keeps the text the lexer cut, unconverted, which is why {@code 010} stays {@code "010"} here
     * (C reads it as 8, as {@code HistoryAssembler} does later) and {@code -0} keeps its sign.
     *
     * <p>Function theThreeNumbersAreKeptAsTheTextTheLexerCut coded on 261218, commented in full on
     * 261218.
     */
    @Test
    void theThreeNumbersAreKeptAsTheTextTheLexerCut() {
        List<HistoryParseRecord> records = records("chart:010:-0:100\nphrase:x\n");

        assertEquals(1, records.size());
        assertEquals("010", records.get(0).currentChart());
        assertEquals("-0", records.get(0).nextChart());
        assertEquals("100", records.get(0).percentage());
    }

    /**
     * One {@code chart:} line is one {@code history_entry} in C, and the record follows it: a chart
     * number that repeats is two records, and the grouping into one {@code history_chart} is the
     * assembler's job ({@code findchart}), not the grammar's.
     *
     * <p>Function aRepeatedChartNumberIsTwoRecords coded on 261218, commented in full on 261218.
     */
    @Test
    void aRepeatedChartNumberIsTwoRecords() {
        List<HistoryParseRecord> records = records("chart:1:2:50\nphrase:a\nchart:1:2:100\nphrase:b\n");

        assertEquals(2, records.size());
        assertEquals("1", records.get(0).currentChart());
        assertEquals("1", records.get(1).currentChart());
        assertEquals("a", records.get(0).phrase());
        assertEquals("b", records.get(1).phrase());
    }

    /**
     * {@code parse_history_phrase} does {@code string_append(entry->text, text)} with no separator,
     * so two lines {@code one} and {@code two} give {@code onetwo}, and a third joins the same way.
     *
     * <p>Function everyPhraseLineAfterAChartLineIsJoinedWithNoSeparator coded on 261218, commented
     * in full on 261218.
     */
    @Test
    void everyPhraseLineAfterAChartLineIsJoinedWithNoSeparator() {
        List<HistoryParseRecord> records = records("chart:1:0:100\nphrase:one\nphrase:two\nphrase:three\n");

        assertEquals("onetwothree", records.get(0).phrase());
    }

    /**
     * The phrases stop at the next {@code chart:} line: C's next {@code parse_history_chart} makes a
     * fresh zeroed entry, so the later phrase does not join the earlier text.
     *
     * <p>Function aChartLineEndsThePhraseJoin coded on 261218, commented in full on 261218.
     */
    @Test
    void aChartLineEndsThePhraseJoin() {
        List<HistoryParseRecord> records =
                records("chart:1:0:50\nphrase:a\nphrase:b\nchart:2:0:100\nphrase:c\n");

        assertEquals("ab", records.get(0).phrase());
        assertEquals("c", records.get(1).phrase());
    }

    /**
     * A {@code chart:} line with no {@code phrase:} line leaves C's entry text {@code NULL}. The
     * record cannot hold that, so it holds the empty string and never {@code null}, and
     * {@code HistoryAssembler} appends it as nothing.
     *
     * <p>Function aChartWithNoPhraseHasAnEmptyStringNotNull coded on 261218, commented in full on
     * 261218.
     */
    @Test
    void aChartWithNoPhraseHasAnEmptyStringNotNull() {
        List<HistoryParseRecord> records = records("chart:1:0:50\nchart:2:0:100\nphrase:z\n");

        assertEquals(2, records.size());
        assertEquals("", records.get(0).phrase());
        assertEquals("z", records.get(1).phrase());
    }

    /**
     * {@code str text} is the rest of the line, so colons and leading and trailing spaces are part of
     * the phrase and nothing in it is a separator.
     *
     * <p>Function aPhraseKeepsColonsAndSurroundingSpaces coded on 261218, commented in full on
     * 261218.
     */
    @Test
    void aPhraseKeepsColonsAndSurroundingSpaces() {
        List<HistoryParseRecord> records = records("chart:1:0:100\nphrase:  a: b:c \n");

        assertEquals("  a: b:c ", records.get(0).phrase());
    }

    /**
     * The record's {@code line} is the line of the {@code chart:} directive, not of its phrase and
     * not counted from the first record; comment and blank lines before it count as lines.
     *
     * <p>Function lineIsTheLineOfTheChartDirective coded on 261218, commented in full on 261218.
     */
    @Test
    void lineIsTheLineOfTheChartDirective() {
        List<HistoryParseRecord> records =
                records("# header\n\nchart:1:0:50\nphrase:a\nphrase:b\nchart:2:0:100\nphrase:c\n");

        assertEquals(3, records.get(0).line());
        assertEquals(6, records.get(1).line());
    }

    /**
     * A file with no {@code chart:} line gives no records; C's parser builds nothing and
     * {@code finish_parse_history} hands back an empty chart list.
     *
     * <p>Function aFileWithNoChartLineGivesNoRecords coded on 261218, commented in full on 261218.
     */
    @Test
    void aFileWithNoChartLineGivesNoRecords() {
        assertTrue(records("# only a comment\n").isEmpty());
    }
}
