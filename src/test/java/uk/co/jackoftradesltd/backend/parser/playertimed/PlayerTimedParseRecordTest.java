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

package uk.co.jackoftradesltd.backend.parser.playertimed;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.playertimed.PlayerTimedGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.playertimed.PlayerTimedLexer;
import uk.co.jackoftradesltd.backend.parser.playertimed.PlayerTimedParseRecord.FailureParseRecord;
import uk.co.jackoftradesltd.backend.parser.playertimed.PlayerTimedParseRecord.PlayerTimedGradeParseRecord;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of {@link PlayerTimedParseRecord} as {@code PlayerTimedGrammar} writes it: the raw text of
 * each directive, with nothing resolved, which is what the record promises and what
 * {@link PlayerTimedAssembler} relies on. The record has no logic, so every test runs a few lines of
 * {@code player_timed.txt} through the lexer and grammar and reads the record back, without the
 * assembler. The assembler's reading of the same text is pinned in {@code PlayerTimedReaderTest} and
 * the {@code PlayerTimedAssembler*Test} classes.
 *
 * <p>The expected values come from the {@code parse_player_timed_*} handlers in [C]
 * {@code player-timed.c}: a directive never read leaves the {@code mem_zalloc}'d zero, the text
 * directives are joined by {@code string_append}, {@code grade:}, {@code fail:}, {@code flags:} and
 * the effect directives add to what is there, {@code fail:} at the head of its list, and a repeated
 * single-value directive assigns over the earlier line. Only the six {@code ps->e} directives need
 * the grammar to hold the effect list; nothing here depends on the assembler.
 *
 * <p>Class PlayerTimedParseRecordTest coded on 261221, commented in full on 261221.
 *
 * @author Rowan Crowther
 */
class PlayerTimedParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, as {@code PlayerTimedReader} does but
     * without the assembler, and returns the raw records in file order.
     *
     * <p>Function records coded on 261221, commented in full on 261221.
     *
     * @param text the lines of a {@code player_timed.txt}
     * @return the parse records, in file order
     */
    private static List<PlayerTimedParseRecord> records(String text) {
        PlayerTimedLexer lexer = new PlayerTimedLexer(CharStreams.fromString(text));
        PlayerTimedGrammar parser = new PlayerTimedGrammar(new CommonTokenStream(lexer));
        return parser.file().results;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261221, commented in full on 261221.
     *
     * @param text the lines of one record
     * @return the only record in the text
     */
    private static PlayerTimedParseRecord record(String text) {
        List<PlayerTimedParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive lands in its own component as the text written: the colour is still a letter,
     * the maximum still digits, the {@code fail:} code still a digit and the {@code exact} flag
     * still a digit.
     *
     * <p>Function everyDirectiveIsKeptAsRawText coded on 261221, commented in full on 261221.
     */
    @Test
    @DisplayName("every directive is kept as the text written, unconverted")
    void everyDirectiveIsKeptAsRawText() {
        PlayerTimedParseRecord r = record(
                "name:FAST\n"
                        + "desc:haste\n"
                        + "grade:y:10000:Haste:You feel yourself moving faster!:You feel slower.\n"
                        + "on-end:You feel yourself slow down.\n"
                        + "on-increase:You feel faster still.\n"
                        + "on-decrease:You feel a little slower.\n"
                        + "msgt:SPEED\n"
                        + "fail:1:FREE_ACT\n"
                        + "resist:FIRE\n"
                        + "brand:FIRE_3\n"
                        + "slay:EVIL_2\n"
                        + "flag-synonym:PROT_FEAR:1\n"
                        + "lower-bound:1\n"
                        + "flags:NONSTACKING\n");

        assertEquals("FAST", r.name());
        assertEquals("haste", r.description());
        assertEquals(List.of(new PlayerTimedGradeParseRecord("y", "10000", "Haste",
                "You feel slower.", "You feel yourself moving faster!")), r.grades());
        assertEquals("You feel yourself slow down.", r.onEnd());
        assertEquals("You feel faster still.", r.onIncrease());
        assertEquals("You feel a little slower.", r.onDecrease());
        assertEquals("SPEED", r.msgT());
        assertEquals(List.of(new FailureParseRecord("1", "FREE_ACT")), r.fail());
        assertEquals("FIRE", r.resist());
        assertEquals("FIRE_3", r.brand());
        assertEquals("EVIL_2", r.slay());
        assertEquals("PROT_FEAR", r.flagSynonymFlag());
        assertEquals("1", r.flagSynonymValue());
        assertEquals("1", r.lowerBound());
        assertEquals(List.of("NONSTACKING"), r.flags());
    }

    /**
     * {@code line} is the line {@code name:} is on, record by record, and not the first line of the
     * file or the line of a later directive.
     *
     * <p>Function lineIsWhereNameIs coded on 261221, commented in full on 261221.
     */
    @Test
    @DisplayName("line is the line of name:, record by record")
    void lineIsWhereNameIs() {
        List<PlayerTimedParseRecord> all = records(
                "# a comment\n\nname:FAST\ndesc:haste\nmsgt:SPEED\nname:SLOW\ndesc:slowness\n");

        assertEquals(List.of("FAST", "SLOW"),
                all.stream().map(PlayerTimedParseRecord::name).toList());
        assertEquals(List.of(3, 6), all.stream().map(PlayerTimedParseRecord::line).toList());
    }

    /**
     * A bare {@code name:} is a whole record, as C's {@code parse_player_timed_name} makes one: no
     * other directive was read, so every text component is empty, every list is empty, and nothing is
     * {@code null} (the only {@code null} the record has is a grade's down message).
     *
     * <p>Function aNameOnlyRecordCarriesTheAbsentValues coded on 261221, commented in full on 261221.
     */
    @Test
    @DisplayName("a name-only record carries empty text and empty lists")
    void aNameOnlyRecordCarriesTheAbsentValues() {
        PlayerTimedParseRecord r = record("name:FAST\n");

        assertEquals("FAST", r.name());
        assertEquals("", r.description());
        assertTrue(r.grades().isEmpty());
        assertEquals("", r.onEnd());
        assertEquals("", r.onIncrease());
        assertEquals("", r.onDecrease());
        assertEquals("", r.msgT());
        assertTrue(r.fail().isEmpty());
        assertTrue(r.onBeginEffect().isEmpty());
        assertTrue(r.onEndEffect().isEmpty());
        assertEquals("", r.resist());
        assertEquals("", r.brand());
        assertEquals("", r.slay());
        assertEquals("", r.flagSynonymFlag());
        assertEquals("", r.flagSynonymValue());
        assertEquals("", r.lowerBound());
        assertTrue(r.flags().isEmpty());
    }

    /**
     * {@code fail:} lines are held newest first, as C links each new {@code struct timed_failure} in
     * at the head of {@code ps->t->fail}: lines written 1, 2, 4 come back 4, 2, 1.
     *
     * <p>Function failLinesAreHeldNewestFirst coded on 261221, commented in full on 261221.
     */
    @Test
    @DisplayName("fail: lines are held newest first, as C links each at the head")
    void failLinesAreHeldNewestFirst() {
        PlayerTimedParseRecord r = record(
                "name:FAST\nfail:1:FREE_ACT\nfail:2:FIRE\nfail:4:UNAWARE\n");

        assertEquals(List.of(new FailureParseRecord("4", "UNAWARE"),
                new FailureParseRecord("2", "FIRE"),
                new FailureParseRecord("1", "FREE_ACT")), r.fail());
    }

    /**
     * {@code grade:} lines stay in file order, unlike {@code fail:}, as C walks to the last grade and
     * appends. A single-character status or up-message is still the single character here: C's
     * {@code strlen == 1} dummy rule is the assembler's.
     *
     * <p>Function gradesStayInFileOrderAndDummiesAreNotCollapsed coded on 261221, commented in full on
     * 261221.
     */
    @Test
    @DisplayName("grade: lines keep file order and a one-character dummy is not collapsed here")
    void gradesStayInFileOrderAndDummiesAreNotCollapsed() {
        PlayerTimedParseRecord r = record(
                "name:FOOD\ngrade:u:1:Starving:You are starving!\ngrade:G:2:A:A\n");

        assertEquals(List.of(
                new PlayerTimedGradeParseRecord("u", "1", "Starving", null, "You are starving!"),
                new PlayerTimedGradeParseRecord("G", "2", "A", null, "A")), r.grades());
    }

    /**
     * The down message of a grade is {@code null} with no fifth field, as C's zeroed {@code down_msg};
     * with a colon and no text after it, since {@code strtok} then finds no token and
     * {@code parser_hasval} is false, the same; and a one-character down message is kept as written,
     * C having no dummy rule for it.
     *
     * <p>Function aGradesDownMessageIsNullOnlyWhenTheLineGivesNone coded on 261221, commented in full on
     * 261221.
     */
    @Test
    @DisplayName("a grade's down message is null when absent or empty, and kept when one character")
    void aGradesDownMessageIsNullOnlyWhenTheLineGivesNone() {
        PlayerTimedParseRecord r = record(
                "name:FAST\n"
                        + "grade:y:10:Haste:Up one\n"
                        + "grade:y:20:Haste:Up two:\n"
                        + "grade:y:30:Haste:Up three:Down three\n"
                        + "grade:y:40:Haste:Up four:A\n");

        assertNull(r.grades().get(0).msgDown());
        assertNull(r.grades().get(1).msgDown());
        assertEquals("Down three", r.grades().get(2).msgDown());
        assertEquals("A", r.grades().get(3).msgDown());
    }

    /**
     * The four free-text directives each add to what the record holds, with no separator, as
     * {@code string_append} does: {@code "one"} then {@code "two"} is {@code "onetwo"}, with no space.
     *
     * <p>Function repeatedTextDirectivesAreJoinedWithNoSeparator coded on 261221, commented in full on
     * 261221.
     */
    @Test
    @DisplayName("repeated desc:, on-end:, on-increase: and on-decrease: lines are joined, no separator")
    void repeatedTextDirectivesAreJoinedWithNoSeparator() {
        PlayerTimedParseRecord r = record(
                "name:FAST\n"
                        + "desc:one\ndesc:two\n"
                        + "on-end:a\non-end:b\n"
                        + "on-increase:c\non-increase:d\n"
                        + "on-decrease:e\non-decrease:f\n");

        assertEquals("onetwo", r.description());
        assertEquals("ab", r.onEnd());
        assertEquals("cd", r.onIncrease());
        assertEquals("ef", r.onDecrease());
    }

    /**
     * A repeated single-value directive keeps its last line, as C's handler overwrites its field, and
     * {@code flag-synonym:} replaces both halves together: the code from the second line and the
     * exactness from the second line, never the first line's code with the second's exactness.
     *
     * <p>Function aRepeatedSingleValueDirectiveKeepsItsLastLine coded on 261221, commented in full on
     * 261221.
     */
    @Test
    @DisplayName("a repeated single-value directive keeps its last line")
    void aRepeatedSingleValueDirectiveKeepsItsLastLine() {
        PlayerTimedParseRecord r = record(
                "name:FAST\n"
                        + "msgt:SPEED\nmsgt:SLOW\n"
                        + "resist:FIRE\nresist:COLD\n"
                        + "brand:FIRE_3\nbrand:COLD_3\n"
                        + "slay:EVIL_2\nslay:DEMON_5\n"
                        + "flag-synonym:AFRAID:1\nflag-synonym:PROT_FEAR:0\n"
                        + "lower-bound:1\nlower-bound:7\n");

        assertEquals("SLOW", r.msgT());
        assertEquals("COLD", r.resist());
        assertEquals("COLD_3", r.brand());
        assertEquals("DEMON_5", r.slay());
        assertEquals("PROT_FEAR", r.flagSynonymFlag());
        assertEquals("0", r.flagSynonymValue());
        assertEquals("7", r.lowerBound());
    }

    /**
     * {@code flags:} lines add up, as C ORs each token into {@code ps->t->flags}: tokens from two lines
     * are all kept, in the order read.
     *
     * <p>Function flagsLinesAddUp coded on 261221, commented in full on 261221.
     */
    @Test
    @DisplayName("flags: lines add up in the order read")
    void flagsLinesAddUp() {
        PlayerTimedParseRecord r = record(
                "name:FAST\nflags:NONSTACKING\nflags:NONSTACKING | NONSTACKING\n");

        assertEquals(List.of("NONSTACKING", "NONSTACKING", "NONSTACKING"), r.flags());
    }

    /**
     * An {@code on-begin-effect:} line and an {@code on-end-effect:} line each add an effect to their
     * own chain, in file order, as C appends to {@code on_begin_effect} or {@code on_end_effect}; and
     * an {@code effect-dice:} line goes to the effect opened last, whichever chain that is: the dice
     * after the end effect belong to the end effect, not the begin effect above it.
     *
     * <p>Function effectsSplitByChainAndDiceGoToTheEffectOpenedLast coded on 261221, commented in full
     * on 261221.
     */
    @Test
    @DisplayName("effects split into their two chains and effect-dice: goes to the effect opened last")
    void effectsSplitByChainAndDiceGoToTheEffectOpenedLast() {
        PlayerTimedParseRecord r = record(
                "name:SPRINT\n"
                        + "on-begin-effect:TIMED_INC\n"
                        + "on-end-effect:TIMED_INC_NO_RES:SLOW\n"
                        + "effect-dice:100\n"
                        + "on-begin-effect:HEAL_HP\n"
                        + "effect-dice:5\n");

        assertEquals(List.of("TIMED_INC", "HEAL_HP"),
                r.onBeginEffect().stream().map(EffectParseRecord::typeInit).toList());
        assertEquals(List.of("", "5"),
                r.onBeginEffect().stream().map(EffectParseRecord::diceString).toList());
        assertEquals(List.of("TIMED_INC_NO_RES"),
                r.onEndEffect().stream().map(EffectParseRecord::typeInit).toList());
        assertEquals("SLOW", r.onEndEffect().getFirst().subTypeWrapper());
        assertEquals("100", r.onEndEffect().getFirst().diceString());
    }

    /**
     * A second {@code name:} opens a second record, even for a name already seen: the grammar does not
     * merge them, as the reader says, so a repeated name gives two records in file order, which C
     * would have continued as one effect. The merge is the assembler's.
     *
     * <p>Function aRepeatedNameOpensASecondRecord coded on 261221, commented in full on 261221.
     */
    @Test
    @DisplayName("a repeated name: opens a second record here, merged later by the assembler")
    void aRepeatedNameOpensASecondRecord() {
        List<PlayerTimedParseRecord> all = records(
                "name:FAST\ndesc:one\nname:FAST\ndesc:two\n");

        assertEquals(2, all.size());
        assertEquals("one", all.get(0).description());
        assertEquals("two", all.get(1).description());
    }
}
