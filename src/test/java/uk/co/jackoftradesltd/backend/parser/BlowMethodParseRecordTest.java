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
import uk.co.jackoftradesltd.backend.parser.blowmethod.BlowMethodParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.blowmethod.BlowMethodGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.blowmethod.BlowMethodLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests of {@link BlowMethodParseRecord} as {@code BlowMethodGrammar} writes it: the raw text of
 * each directive, with no conversion, which is what the record promises and what
 * {@code BlowMethodAssembler} relies on. The record has no logic, so every test runs a few lines of
 * {@code blow_methods.txt} through the lexer and grammar and reads the record back, without the
 * assembler. The assembler's reading of the same text is pinned in {@code BlowMethodAssemblerTest}
 * and {@code BlowMethodReaderTest}.
 *
 * <p>The expected values come from the handlers in [C] {@code mon-init.c} ({@code parse_meth_name}
 * through {@code parse_meth_desc}) and from {@code struct blow_method} in {@code mon-blows.h}: a
 * directive that is never read leaves the {@code mem_zalloc}'d zero, a repeated flag or {@code msg:}
 * line assigns over the earlier one, {@code act:} lines each add a message, {@code desc:} lines are
 * joined by {@code string_append}, and a new {@code name:} starts a fresh, zeroed record.
 *
 * <p>Class BlowMethodParseRecordTest coded on 261214, commented in full on 261214.
 *
 * @author Rowan Crowther
 */
class BlowMethodParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, as {@code BlowMethodReader} does but
     * without the assembler, and returns the raw records in file order.
     *
     * <p>Function records coded on 261214, commented in full on 261214.
     *
     * @param text the lines of a {@code blow_methods.txt}
     * @return the parse records, in file order
     */
    private static List<BlowMethodParseRecord> records(String text) {
        BlowMethodLexer lexer = new BlowMethodLexer(CharStreams.fromString(text));
        BlowMethodGrammar parser = new BlowMethodGrammar(new CommonTokenStream(lexer));
        return parser.file().records;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261214, commented in full on 261214.
     *
     * @param text the lines of one record
     * @return the only record in the text
     */
    private static BlowMethodParseRecord record(String text) {
        List<BlowMethodParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive lands in its own component as the text written, with nothing converted: the
     * flags are still digits and {@code msg} is still a name.
     *
     * <p>Function everyDirectiveIsKeptAsRawText coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("every directive is kept as the text written, unconverted")
    void everyDirectiveIsKeptAsRawText() {
        BlowMethodParseRecord r = record(
                "name:POKE\ncut:1\nstun:0\nmiss:1\nphys:7\nmsg:MON_HIT\nact:pokes {target}\ndesc:poke\n");

        assertEquals(new BlowMethodParseRecord("POKE", "1", "0", "1", "7", "MON_HIT",
                List.of("pokes {target}"), "poke", 1), r);
    }

    /**
     * {@code line} is the line {@code name:} is on, for each record, and not the first line of the
     * file or the line of a later directive.
     *
     * <p>Function lineIsWhereNameIs coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("line is the line of name:, record by record")
    void lineIsWhereNameIs() {
        List<BlowMethodParseRecord> all = records(
                "# a comment\n\nname:ONE\ncut:1\nact:a\nname:TWO\nact:b\n");

        assertEquals(List.of("ONE", "TWO"), all.stream().map(BlowMethodParseRecord::name).toList());
        assertEquals(List.of(3, 6), all.stream().map(BlowMethodParseRecord::line).toList());
    }

    /**
     * A bare {@code name:} is a whole record, as C's {@code parse_meth_name} makes one: the four
     * flags were never read, so they are {@code null}, there is no message line, and no
     * {@code act:} or {@code desc:}.
     *
     * <p>Function aNameOnlyRecordCarriesTheAbsentValues coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("a bare name: gives null flags, msg \"\", no acts and desc \"\"")
    void aNameOnlyRecordCarriesTheAbsentValues() {
        BlowMethodParseRecord r = record("name:POKE\n");

        assertEquals("POKE", r.name());
        assertNull(r.cut());
        assertNull(r.stun());
        assertNull(r.miss());
        assertNull(r.phys());
        assertEquals("", r.msg());
        assertEquals(List.of(), r.act());
        assertEquals("", r.desc());
    }

    /**
     * The three states of {@code msg}: a name, {@code ""} for a line that is not there, and
     * {@code null} for a bare {@code msg:}. C's {@code "msg ?str msg"} gives the last two the same
     * result, {@code msgt} left at zero.
     *
     * <p>Function msgHasThreeStates coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("msg is a name, \"\" when omitted, or null when bare")
    void msgHasThreeStates() {
        assertEquals("MON_HIT", record("name:A\nmsg:MON_HIT\n").msg());
        assertEquals("", record("name:A\n").msg());
        assertNull(record("name:A\nmsg:\n").msg());
    }

    /**
     * A bare {@code msg:} first and a named one after it gives the name, as C does:
     * {@code parse_meth_message_type} sets {@code msgt} on the second line.
     *
     * <p>Function aNamedMsgAfterABareOneGivesTheName coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("msg: then msg:MON_HIT gives MON_HIT")
    void aNamedMsgAfterABareOneGivesTheName() {
        assertEquals("MON_HIT", record("name:A\nmsg:\nmsg:MON_HIT\n").msg());
    }

    /**
     * Two named {@code msg:} lines: the later one wins, as the C handler assigns {@code msgt}
     * each time.
     *
     * <p>Function theLaterNamedMsgWins coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("msg:MON_HIT then msg:MON_BITE gives MON_BITE")
    void theLaterNamedMsgWins() {
        assertEquals("MON_BITE", record("name:A\nmsg:MON_HIT\nmsg:MON_BITE\n").msg());
    }

    /**
     * A bare {@code msg:} after a named one. C's {@code parse_meth_message_type} sees no value and
     * leaves {@code msgt} as the first line set it, so C keeps {@code MSG_MON_HIT}. The grammar
     * overwrites the name with {@code null}, and the assembler then reads {@code MSG_GENERIC}. The
     * shipped file never repeats {@code msg:}, and this has not been ruled on; if the grammar is
     * changed to agree with C, this is the pin to flip, to {@code "MON_HIT"}.
     *
     * <p>Function aBareMsgAfterANamedOneIsNullHereWhereCKeepsTheName coded on 261214, commented in
     * full on 261214.
     */
    @Test
    @DisplayName("msg:MON_HIT then a bare msg: gives null here, where C keeps MON_HIT")
    void aBareMsgAfterANamedOneIsNullHereWhereCKeepsTheName() {
        assertNull(record("name:A\nmsg:MON_HIT\nmsg:\n").msg());
    }

    /**
     * A repeated flag line assigns over the earlier one, as {@code parse_meth_cut} and its
     * siblings do, so the record holds the last text, and each flag is held apart from the others.
     *
     * <p>Function aRepeatedFlagKeepsTheLastText coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("a repeated cut: keeps the last text and leaves the other flags alone")
    void aRepeatedFlagKeepsTheLastText() {
        BlowMethodParseRecord r = record("name:A\ncut:1\nstun:1\ncut:0\n");

        assertEquals("0", r.cut());
        assertEquals("1", r.stun());
        assertNull(r.miss());
        assertNull(r.phys());
    }

    /**
     * The flag text is carried as written, so {@code 00} is not turned into {@code 0} or
     * {@code 0x10} into {@code 16}; that reading is the assembler's.
     *
     * <p>Function flagTextIsNotNormalised coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("flag text is carried as written: 00 and 0x10 stay as they are")
    void flagTextIsNotNormalised() {
        BlowMethodParseRecord r = record("name:A\ncut:00\nstun:0x10\n");

        assertEquals("00", r.cut());
        assertEquals("0x10", r.stun());
    }

    /**
     * {@code act:} lines are kept in file order, each as its own entry. C pushes each onto the head
     * of {@code messages}, so its chain runs the other way and {@code num_messages} is the count;
     * the reversal is done by the assembler, and the record is not to do it too.
     *
     * <p>Function actLinesAreKeptInFileOrder coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("act: lines are kept in file order, one entry each")
    void actLinesAreKeptInFileOrder() {
        BlowMethodParseRecord r = record("name:A\nact:one\nact:two\nact:three\n");

        assertEquals(List.of("one", "two", "three"), r.act());
    }

    /**
     * Two {@code desc:} lines are joined with nothing between them, as {@code string_append} does
     * in {@code parse_meth_desc}; the space comes from the second value. This is
     * {@code test_desc0} in C's {@code tests/parse/blowm.c}.
     *
     * <p>Function descLinesAreJoinedEndToEnd coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("desc:hit then desc: something is \"hit something\"")
    void descLinesAreJoinedEndToEnd() {
        assertEquals("hit something", record("name:A\ndesc:hit\ndesc: something\n").desc());
    }

    /**
     * The directives may come in any order after {@code name:}, as C reads each on its own, and the
     * record is the same whichever order they were written in. {@code act:} and {@code desc:} keep
     * their own order within their kind.
     *
     * <p>Function directiveOrderDoesNotChangeTheRecord coded on 261214, commented in full on
     * 261214.
     */
    @Test
    @DisplayName("the directives after name: give the same record in any order")
    void directiveOrderDoesNotChangeTheRecord() {
        BlowMethodParseRecord inOrder = record(
                "name:A\ncut:1\nstun:0\nmiss:1\nphys:1\nmsg:MON_HIT\nact:x\nact:y\ndesc:d\n");
        BlowMethodParseRecord shuffled = record(
                "name:A\ndesc:d\nact:x\nphys:1\nmsg:MON_HIT\nact:y\nmiss:1\nstun:0\ncut:1\n");

        assertEquals(inOrder, shuffled);
    }

    /**
     * A second {@code name:} starts a fresh record, as {@code parse_meth_name} allocates a zeroed
     * one: nothing the first record said carries over, flags, message, acts or description.
     *
     * <p>Function aNewNameStartsAFreshRecord coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("a second name: starts a fresh record that inherits nothing")
    void aNewNameStartsAFreshRecord() {
        List<BlowMethodParseRecord> all = records(
                "name:ONE\ncut:1\nstun:1\nmiss:1\nphys:1\nmsg:MON_HIT\nact:a\ndesc:one\nname:TWO\n");

        assertEquals(2, all.size());
        assertEquals(new BlowMethodParseRecord("TWO", null, null, null, null, "", List.of(), "", 9),
                all.get(1));
    }

    /**
     * A file with no records gives an empty list, as {@code finish_parse_meth} on an empty chain
     * gives {@code blow_methods_max} of 0.
     *
     * <p>Function anEmptyFileGivesNoRecords coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("an empty file gives no records")
    void anEmptyFileGivesNoRecords() {
        assertEquals(List.of(), records(""));
    }
}
