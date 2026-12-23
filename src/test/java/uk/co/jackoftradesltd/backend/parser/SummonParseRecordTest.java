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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.summon.SummonGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.summon.SummonLexer;
import uk.co.jackoftradesltd.backend.parser.summon.SummonParseRecord;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests of {@link SummonParseRecord} as {@code SummonGrammar} writes it: the raw text of each
 * directive, with no conversion. The record has no logic, so every test runs a few lines of
 * {@code summon.txt} through the lexer and grammar and reads the record back, without the assembler.
 *
 * <p>The expected values come from the {@code parse_summon_*} handlers in [C] {@code mon-summon.c}
 * and {@code struct summon} in {@code mon-summon.h}: a directive that is never read leaves the zeroed
 * member (empty here), a repeated {@code fallback:} or {@code desc:} assigns over the earlier one,
 * every {@code base:} line is kept, and a new {@code name:} line starts a fresh summon. The repeated
 * {@code msgt:}, {@code uniques:} and {@code race-flag:} lines are kept one by one, so that the
 * assembler can check each as C's handlers do.
 *
 * <p>Class SummonParseRecordTest coded on 261223, commented in full on 261223.
 *
 * @author Rowan Crowther
 */
class SummonParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, without the assembler.
     *
     * <p>Function records coded on 261223, commented in full on 261223.
     *
     * @param text the lines of a {@code summon.txt}
     * @return the parse records, in file order
     */
    private static List<SummonParseRecord> records(String text) {
        SummonLexer lexer = new SummonLexer(CharStreams.fromString(text));
        SummonGrammar parser = new SummonGrammar(new CommonTokenStream(lexer));
        List<SummonParseRecord> records = parser.file().summons;
        assertEquals(0, parser.getNumberOfSyntaxErrors());
        return records;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261223, commented in full on 261223.
     *
     * @param text the lines of one record
     * @return the only record in the text
     */
    private static SummonParseRecord record(String text) {
        List<SummonParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive lands in its own component as written.
     *
     * <p>Function everyDirectiveIsKeptAsRawText coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("every directive is kept as the text written")
    void everyDirectiveIsKeptAsRawText() {
        assertEquals(new SummonParseRecord("WRAITH", List.of("SUM_WRAITH"), List.of("1"),
                        List.of("wraith"), List.of("UNDEAD"), "HI_UNDEAD", "wraiths", 1),
                record("name:WRAITH\nmsgt:SUM_WRAITH\nuniques:1\nbase:wraith\nrace-flag:UNDEAD\n"
                        + "fallback:HI_UNDEAD\ndesc:wraiths\n"));
    }

    /**
     * A bare {@code name:} is a whole record, as C allocates a zeroed summon for it.
     *
     * <p>Function aNameOnlyRecordIsAllEmpty coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a bare name: gives empty text and empty lists")
    void aNameOnlyRecordIsAllEmpty() {
        assertEquals(new SummonParseRecord("ANY", List.of(), List.of(), List.of(), List.of(), "", "", 1),
                record("name:ANY\n"));
    }

    /**
     * Each repeated line is kept, in file order, with nothing merged or dropped.
     *
     * <p>Function repeatedListDirectivesKeepEveryLine coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("msgt:, uniques: and race-flag: keep every line in file order")
    void repeatedListDirectivesKeepEveryLine() {
        SummonParseRecord r = record("name:X\nmsgt:SUM_MONSTER\nuniques:1\nrace-flag:UNDEAD\n"
                + "msgt:SUM_DEMON\nuniques:0\nrace-flag:DEMON\n");

        assertEquals(List.of("SUM_MONSTER", "SUM_DEMON"), r.msgType());
        assertEquals(List.of("1", "0"), r.uniques());
        assertEquals(List.of("UNDEAD", "DEMON"), r.raceFlag());
    }

    /**
     * {@code base:} lines split by another directive all reach the one list, in file order; C holds
     * them in reverse, which is the assembler's job.
     *
     * <p>Function splitBaseLinesAreAllKeptInFileOrder coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("split base: lines are all kept, in file order")
    void splitBaseLinesAreAllKeptInFileOrder() {
        assertEquals(List.of("ancient dragon", "wraith", "lich"),
                record("name:X\nbase:ancient dragon\nbase:wraith\nuniques:0\nbase:lich\n").bases());
    }

    /**
     * The handlers for the two single strings assign over whatever was there.
     *
     * <p>Function aRepeatedFallbackOrDescKeepsTheLast coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a repeated fallback: or desc: keeps the last")
    void aRepeatedFallbackOrDescKeepsTheLast() {
        SummonParseRecord r = record("name:X\nfallback:A\ndesc:one\nfallback:B\ndesc:two\n");

        assertEquals("B", r.fallback());
        assertEquals("two", r.desc());
    }

    /**
     * The {@code msgt:} value is the whole rest of the line, colons included.
     *
     * <p>Function aMessageTypeKeepsItsColons coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("msgt: keeps the rest of its line, colons and all")
    void aMessageTypeKeepsItsColons() {
        assertEquals(List.of(":SUM_DEMON:x"), record("name:X\nmsgt::SUM_DEMON:x\n").msgType());
    }

    /**
     * Each {@code name:} starts a fresh record which inherits nothing, and {@code line} is its own.
     *
     * <p>Function eachNameStartsAFreshRecordWithItsOwnLine coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("each name: starts a fresh record with its own line number")
    void eachNameStartsAFreshRecordWithItsOwnLine() {
        List<SummonParseRecord> all = records("# comment\n\nname:A\nbase:lich\ndesc:a\n\nname:B\n");

        assertEquals(2, all.size());
        assertEquals(3, all.getFirst().line());
        assertEquals(new SummonParseRecord("B", List.of(), List.of(), List.of(), List.of(), "", "", 7),
                all.get(1));
    }

    /**
     * C allocates nothing until it reads a {@code name:}.
     *
     * <p>Function aFileWithNoNameGivesNoRecords coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a file of comments gives no records")
    void aFileWithNoNameGivesNoRecords() {
        assertEquals(List.of(), records("# nothing here\n\n"));
    }
}
