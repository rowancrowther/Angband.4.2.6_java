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
import uk.co.jackoftradesltd.backend.parser.grammars.slay.SlayGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.slay.SlayLexer;
import uk.co.jackoftradesltd.backend.parser.slay.SlayParseRecord;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests of {@link SlayParseRecord} as {@code SlayGrammar} writes it: the raw text of each
 * directive, with no conversion. The record has no logic, so every test runs a few lines of
 * {@code slay.txt} through the lexer and grammar and reads the record back, without the assembler.
 *
 * <p>The expected values come from the handlers in [C] {@code obj-init.c} ({@code parse_slay_code}
 * through {@code parse_slay_range_verb}) and from {@code struct slay} in {@code object.h}: a
 * directive that is never read leaves the zeroed member (empty text here), a repeated name, verb or
 * number assigns over the earlier one, a second {@code race-flag:} or {@code base:} is refused (the
 * {@code ERROR} text here), and a new {@code code:} line starts a fresh slay.
 *
 * <p>Class SlayParseRecordTest coded on 261223, commented in full on 261223.
 *
 * @author Rowan Crowther
 */
class SlayParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, without the assembler.
     *
     * <p>Function records coded on 261223, commented in full on 261223.
     *
     * @param text the lines of a {@code slay.txt}
     * @return the parse records, in file order
     */
    private static List<SlayParseRecord> records(String text) {
        SlayLexer lexer = new SlayLexer(CharStreams.fromString(text));
        SlayGrammar parser = new SlayGrammar(new CommonTokenStream(lexer));
        List<SlayParseRecord> records = parser.file().records;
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
    private static SlayParseRecord record(String text) {
        List<SlayParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive of the race-flag form lands in its own component as written.
     *
     * <p>Function everyDirectiveIsKeptAsRawText coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("every directive is kept as the text written")
    void everyDirectiveIsKeptAsRawText() {
        assertEquals(new SlayParseRecord("EVIL_2", "evil creatures", "EVIL", "", "2", "17", "110", "smite", "pierces", 1),
                record("code:EVIL_2\nname:evil creatures\nrace-flag:EVIL\nmultiplier:2\n"
                        + "o-multiplier:17\npower:110\nmelee-verb:smite\nrange-verb:pierces\n"));
    }

    /**
     * The base form fills {@code base} and leaves {@code raceFlag} empty; a base name may hold spaces.
     *
     * <p>Function aBaseIsKeptAndTheRaceFlagLeftEmpty coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("base: fills base and leaves raceFlag empty")
    void aBaseIsKeptAndTheRaceFlagLeftEmpty() {
        assertEquals(new SlayParseRecord("X", "", "", "ancient dragon", "", "", "", "", "", 1),
                record("code:X\nbase:ancient dragon\n"));
    }

    /**
     * A bare {@code code:} is a whole record, as C allocates a zeroed slay for it.
     *
     * <p>Function aCodeOnlyRecordIsAllEmptyText coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a bare code: gives empty text everywhere else")
    void aCodeOnlyRecordIsAllEmptyText() {
        assertEquals(new SlayParseRecord("X", "", "", "", "", "", "", "", "", 1), record("code:X\n"));
    }

    /**
     * C frees and remakes each string, and assigns over each number, so the last line wins.
     *
     * <p>Function aRepeatedNameNumberOrVerbKeepsTheLastLine coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a repeated name, number or verb keeps the last line")
    void aRepeatedNameNumberOrVerbKeepsTheLastLine() {
        assertEquals(new SlayParseRecord("X", "b", "", "", "4", "6", "8", "d", "f", 1),
                record("code:X\nname:a\nmultiplier:3\no-multiplier:5\npower:7\nmelee-verb:c\n"
                        + "range-verb:e\nname:b\nmultiplier:4\no-multiplier:6\npower:8\n"
                        + "melee-verb:d\nrange-verb:f\n"));
    }

    /**
     * C refuses a second {@code race-flag:}, same value or not; the record marks it, and a third keeps the mark.
     *
     * <p>Function aSecondRaceFlagIsMarked coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a second or third race-flag: becomes ERROR")
    void aSecondRaceFlagIsMarked() {
        assertEquals("ERROR", record("code:X\nrace-flag:EVIL\nrace-flag:EVIL\n").raceFlag());
        assertEquals("ERROR",
                record("code:X\nrace-flag:EVIL\nrace-flag:ORC\nrace-flag:TROLL\n").raceFlag());
    }

    /**
     * C refuses a second {@code base:} likewise.
     *
     * <p>Function aSecondBaseIsMarked coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a second or third base: becomes ERROR")
    void aSecondBaseIsMarked() {
        assertEquals("ERROR", record("code:X\nbase:orc\nbase:orc\n").base());
        assertEquals("ERROR", record("code:X\nbase:orc\nbase:troll\nbase:ogre\n").base());
    }

    /**
     * Refusing both targets is the assembler's job, so the record carries both.
     *
     * <p>Function aRaceFlagAndABaseAreBothKept coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a race flag and a base are both kept")
    void aRaceFlagAndABaseAreBothKept() {
        SlayParseRecord r = record("code:X\nbase:orc\nrace-flag:EVIL\n");

        assertEquals("EVIL", r.raceFlag());
        assertEquals("orc", r.base());
    }

    /**
     * Number text keeps its sign and radix, and a flag keeps its {@code RF_} prefix, for the assembler.
     *
     * <p>Function textIsNotInterpreted coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("signs, radix prefixes and RF_ reach the assembler")
    void textIsNotInterpreted() {
        SlayParseRecord r = record(
                "code:X\nrace-flag:RF_EVIL\nmultiplier:-3\no-multiplier:0x10\npower:010\n");

        assertEquals("RF_EVIL", r.raceFlag());
        assertEquals("-3", r.mult());
        assertEquals("0x10", r.oMult());
        assertEquals("010", r.power());
    }

    /**
     * A second {@code code:} starts a new record that inherits nothing, not even the repeat mark, and {@code line} is the line each {@code code:} is on.
     *
     * <p>Function aNewCodeStartsAFreshRecord coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a second code: starts a fresh record with its own line")
    void aNewCodeStartsAFreshRecord() {
        assertEquals(List.of(
                        new SlayParseRecord("ONE", "one", "EVIL", "", "", "", "", "", "", 3),
                        new SlayParseRecord("TWO", "", "ORC", "", "", "", "", "", "", 6)),
                records("# a comment\n\ncode:ONE\nname:one\nrace-flag:EVIL\ncode:TWO\nrace-flag:ORC\n"));
    }

    /**
     * An empty file is no records.
     *
     * <p>Function anEmptyFileIsNoRecords coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("an empty file gives no records")
    void anEmptyFileIsNoRecords() {
        assertEquals(0, records("").size());
    }
}
