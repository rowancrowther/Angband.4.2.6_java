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

import org.antlr.v4.runtime.*;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.monsterspell.MonsterSpellGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.monsterspell.MonsterSpellLexer;
import uk.co.jackoftradesltd.backend.parser.monsterspell.MonsterSpellParseRecord;
import uk.co.jackoftradesltd.backend.parser.monsterspell.MonsterSpellParseRecord.MonsterSpellLevelParseRecord;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Grammar-level tests for {@link MonsterSpellParseRecord} and {@link MonsterSpellLevelParseRecord}:
 * {@code monster_spell.txt} text is driven through {@code MonsterSpellLexer} and
 * {@code MonsterSpellGrammar} straight into the record list the {@code file} rule builds, with no
 * assembler in the loop. They pin the contract the record's Javadoc states and the assemblers rely
 * on: an absent top-level field is an empty string, an absent tier colour or power is
 * {@code null}, an absent text field of a tier is empty, a block with no lore, colour, message or
 * {@code power-cutoff:} line has no levels at all, and a tier's {@code line} is where it began.
 *
 * <p>The expected values come from the data-file format and from C's handlers in
 * {@code mon-init.c}: {@code parse_mon_spell_name} allocates a zeroed level, so a block with no
 * tier lines has no level text and no colours until the assembler adds the blank level 0;
 * {@code parse_mon_spell_power_cutoff} appends a further zeroed level; and the lore and message
 * handlers {@code string_append} to the last level, which is why repeated lines arrive joined.
 *
 * <p>Both lexer and parser are wired to {@link #FAIL_FAST} so a hard syntax error fails the test
 * rather than being recovered from.
 *
 * <p>Class MonsterSpellParseRecordTest coded on 261219.
 *
 * @author Rowan Crowther
 */
class MonsterSpellParseRecordTest {

    private static final String REAL_FILE = "lib/gamedata/monster_spell.txt";

    /** Turns any lexer or parser syntax error into an {@link AssertionError}. */
    private static final BaseErrorListener FAIL_FAST = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new AssertionError("syntax error at " + line + ":" + charPositionInLine + " - " + msg);
        }
    };

    // ---- fixture helpers -------------------------------------------------

    private static List<MonsterSpellParseRecord> parse(CharStream stream) {
        MonsterSpellLexer lexer = new MonsterSpellLexer(stream);
        lexer.removeErrorListeners();
        lexer.addErrorListener(FAIL_FAST);
        MonsterSpellGrammar parser = new MonsterSpellGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(FAIL_FAST);
        return parser.file().monsterSpells;
    }

    /** Parse text that holds exactly one record and return it. */
    private static MonsterSpellParseRecord one(String source) {
        List<MonsterSpellParseRecord> records = parse(CharStreams.fromString(source));
        assertEquals(1, records.size());
        return records.getFirst();
    }

    // ---- the top-level record ----------------------------------------------

    /**
     * C's {@code parse_mon_spell_name} allocates the spell and one zeroed level, and nothing else
     * runs for a block with only a name. The record holds no level for it: the assembler adds the
     * blank level 0.
     *
     * <p>Function aNameOnlyBlockHasEmptyScalarsAndNoLevels coded on 261219.
     */
    @Test
    void aNameOnlyBlockHasEmptyScalarsAndNoLevels() {
        MonsterSpellParseRecord r = one("""
                name:BLINK
                """);

        assertEquals("BLINK", r.name());
        assertEquals("", r.messageType());
        assertEquals("", r.hit());
        assertTrue(r.effects().isEmpty());
        assertTrue(r.levels().isEmpty());
        assertEquals(1, r.line());
    }

    /**
     * The scalars are kept as the text written, and the line is that of {@code name:}, not of the
     * first directive after it.
     *
     * <p>Function msgtAndHitAreKeptAsWrittenAndLineIsTheNameLine coded on 261219.
     */
    @Test
    void msgtAndHitAreKeptAsWrittenAndLineIsTheNameLine() {
        MonsterSpellParseRecord r = one("""
                name:BR_ACID
                msgt:BR_ACID
                hit:0x1F
                """);

        assertEquals("BR_ACID", r.messageType());
        assertEquals("0x1F", r.hit());
        assertEquals(1, r.line());
    }

    /**
     * C overwrites {@code hit} and {@code msgt} on each line, so the last one written wins.
     *
     * <p>Function aRepeatedHitOrMsgtKeepsTheLastLine coded on 261219.
     */
    @Test
    void aRepeatedHitOrMsgtKeepsTheLastLine() {
        MonsterSpellParseRecord r = one("""
                name:BR_ACID
                msgt:BR_ACID
                hit:10
                msgt:BR_FIRE
                hit:20
                """);

        assertEquals("BR_FIRE", r.messageType());
        assertEquals("20", r.hit());
    }

    // ---- the tiers ---------------------------------------------------------

    /**
     * A run of lore and message lines straight after {@code name:} is one tier with no power. The
     * colours it does not name are {@code null}, not empty, and the text it does not give is
     * empty. The tier's line is the first line of the run.
     *
     * <p>Function aLeadingRunIsATierWithNullPowerAndNullColours coded on 261219.
     */
    @Test
    void aLeadingRunIsATierWithNullPowerAndNullColours() {
        MonsterSpellParseRecord r = one("""
                name:BLINK
                lore:blink about
                message-vis:{name} blinks.
                """);

        assertEquals(1, r.levels().size());
        MonsterSpellLevelParseRecord level = r.levels().getFirst();
        assertNull(level.power());
        assertEquals("blink about", level.loreDesc());
        assertNull(level.loreBaseColour());
        assertNull(level.loreResistColour());
        assertNull(level.loreImmuneColour());
        assertEquals("{name} blinks.", level.visMessage());
        assertEquals("", level.invisMessage());
        assertEquals("", level.missMessage());
        assertEquals("", level.saveMessage());
        assertEquals(2, level.line());
    }

    /**
     * A colour directive arrives as the code or name written, and the two it does not name stay
     * {@code null}; the assembler resolves the text.
     *
     * <p>Function aNamedColourIsKeptAsWrittenAndTheOthersStayNull coded on 261219.
     */
    @Test
    void aNamedColourIsKeptAsWrittenAndTheOthersStayNull() {
        MonsterSpellLevelParseRecord level = one("""
                name:BLINK
                lore-color-base:Orange
                lore-color-immune:r
                """).levels().getFirst();

        assertEquals("Orange", level.loreBaseColour());
        assertNull(level.loreResistColour());
        assertEquals("r", level.loreImmuneColour());
    }

    /**
     * C's {@code string_append} joins repeated lore and message lines on the last level, with no
     * separator, so the record arrives with the text already joined. A repeated colour line
     * replaces the earlier one.
     *
     * <p>Function repeatedTextLinesAreJoinedAndARepeatedColourIsReplaced coded on 261219.
     */
    @Test
    void repeatedTextLinesAreJoinedAndARepeatedColourIsReplaced() {
        MonsterSpellLevelParseRecord level = one("""
                name:BLINK
                lore:blink
                lore: about
                lore-color-base:Orange
                lore-color-base:Blue
                """).levels().getFirst();

        assertEquals("blink about", level.loreDesc());
        assertEquals("Blue", level.loreBaseColour());
    }

    /**
     * A {@code power-cutoff:} opens a tier that carries its power as written, and the tier's line
     * is that of the {@code power-cutoff:} line, not of the lore after it.
     *
     * <p>Function aPowerCutoffTierCarriesItsPowerAndItsOwnLine coded on 261219.
     */
    @Test
    void aPowerCutoffTierCarriesItsPowerAndItsOwnLine() {
        MonsterSpellParseRecord r = one("""
                name:SHOT
                lore:a shot
                power-cutoff:25
                lore:a stronger shot
                lore-color-base:Orange
                """);

        assertEquals(2, r.levels().size());
        MonsterSpellLevelParseRecord first = r.levels().get(0);
        MonsterSpellLevelParseRecord second = r.levels().get(1);
        assertNull(first.power());
        assertEquals(2, first.line());
        assertEquals("25", second.power());
        assertEquals("a stronger shot", second.loreDesc());
        assertEquals("Orange", second.loreBaseColour());
        assertEquals(3, second.line());
    }

    /**
     * C's {@code parse_mon_spell_power_cutoff} appends a zeroed level that nothing after it
     * fills, so a cutoff with no lines under it is a tier of empty text and no colours.
     *
     * <p>Function aPowerCutoffWithNothingAfterItIsAnEmptyTier coded on 261219.
     */
    @Test
    void aPowerCutoffWithNothingAfterItIsAnEmptyTier() {
        MonsterSpellLevelParseRecord level = one("""
                name:SHOT
                power-cutoff:25
                """).levels().getFirst();

        assertEquals("25", level.power());
        assertEquals("", level.loreDesc());
        assertNull(level.loreBaseColour());
        assertNull(level.loreResistColour());
        assertNull(level.loreImmuneColour());
        assertEquals("", level.visMessage());
        assertEquals("", level.invisMessage());
        assertEquals("", level.missMessage());
        assertEquals("", level.saveMessage());
        assertEquals(2, level.line());
    }

    /**
     * A {@code hit:} line between two lore lines splits the run into two records, both with a
     * null power. C edits the last level on every such line, so the level assembler merges the
     * second into the first; the record only reports the two runs and where each began.
     *
     * <p>Function aLineThatSplitsARunGivesASecondTierWithNullPower coded on 261219.
     */
    @Test
    void aLineThatSplitsARunGivesASecondTierWithNullPower() {
        MonsterSpellParseRecord r = one("""
                name:BLINK
                lore:blink
                hit:100
                lore: about
                """);

        assertEquals(2, r.levels().size());
        assertNull(r.levels().get(0).power());
        assertEquals(2, r.levels().get(0).line());
        assertNull(r.levels().get(1).power());
        assertEquals(" about", r.levels().get(1).loreDesc());
        assertEquals(4, r.levels().get(1).line());
        assertEquals("100", r.hit());
    }

    // ---- the shipped file --------------------------------------------------

    /**
     * The numbers the record's Javadoc quotes, counted from the upstream file: 91 records, 49 with
     * no {@code msgt:}, and a first tier with no power in every one (the implicit tier C allocates
     * at {@code name:} time).
     *
     * <p>Function theShippedFileMatchesTheNumbersTheRecordDocQuotes coded on 261219.
     */
    @Test
    void theShippedFileMatchesTheNumbersTheRecordDocQuotes() throws IOException {
        List<MonsterSpellParseRecord> records = parse(CharStreams.fromFileName(REAL_FILE));

        assertEquals(91, records.size());
        assertEquals(49, records.stream().filter(r -> r.messageType().isEmpty()).count());
        for (MonsterSpellParseRecord r : records) {
            assertFalse(r.levels().isEmpty(), r.name() + " has no tier");
            assertNull(r.levels().getFirst().power(), r.name() + " starts with a power-cutoff:");
        }
    }
}
