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

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.playerclass.PlayerClassGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.playerclass.PlayerClassLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what {@code PlayerClassLexer} and {@code PlayerClassGrammar} put into a
 * {@link ClassSpellParseRecord}, before {@link ClassSpellAssembler} sees it.
 *
 * <p>C registers the lines in {@code init.c} as {@code "spell sym name int level int mana int fail int
 * exp"} and {@code "desc str desc"}. {@code parse_class_desc} appends each {@code desc:} line to the
 * latest spell's text with no separator, and leaves the text {@code NULL} when there is none. The
 * record holds every figure as text, so a value C refuses later is still captured here.
 *
 * <p>The tests drive the lexer and the grammar directly and never reach the assembler, so an
 * assembler that quietly repaired bad text could not pass them. Each figure in the first test has a
 * different value, so a swap of two components shows up.
 *
 * <p>Class ClassSpellParseRecordTest coded and commented in full on 261221.
 *
 * @author Rowan Crowther
 */
class ClassSpellParseRecordTest {

    /** Turns any lexer or grammar error into an exception, so a bad line cannot be skipped silently. */
    private static final BaseErrorListener THROWING = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new ParseCancellationException("line " + line + ":" + charPositionInLine + " " + msg);
        }
    };

    /** Lines 1 to 3: the class name, its {@code magic:} line and one book, so a spell starts at line 4. */
    private static final String HEADER = "name:Mage\nmagic:1:300:2\n"
            + "book:magic book:town:[First Spells]:7:arcane\n";
    private static final String EFFECT = "effect:BOLT_AWARE:MISSILE\ndice:3d4\n";

    /** Lexes and parses {@code text} and returns the spells of the first book of the first class. */
    private static List<ClassSpellParseRecord> spells(String text) {
        PlayerClassLexer lexer = new PlayerClassLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        PlayerClassGrammar parser = new PlayerClassGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        parser.setErrorHandler(new BailErrorStrategy());
        List<PlayerClassParseRecord> classes = parser.file().playerClasses;
        assertEquals(1, classes.size());
        List<ClassSpellBookParseRecord> books = classes.get(0).magic().books();
        assertEquals(1, books.size());
        return books.get(0).spells();
    }

    private static ClassSpellParseRecord spell(String text) {
        List<ClassSpellParseRecord> spells = spells(text);
        assertEquals(1, spells.size());
        return spells.get(0);
    }

    @Test
    void theSpellLineFillsTheFiveScalarsAndItsOwnLine() {
        // Five different values in spec order; the line is that of the spell: directive (line 4).
        ClassSpellParseRecord record = spell(HEADER + "spell:Magic Missile:5:3:22:4\n" + EFFECT);

        assertEquals("Magic Missile", record.name());
        assertEquals("5", record.level());
        assertEquals("3", record.mana());
        assertEquals("22", record.fail());
        assertEquals("4", record.exp());
        assertEquals(4, record.line());
    }

    @Test
    void theFiguresAreKeptAsWrittenForTheAssemblerToJudge() {
        // C reads the four int fields with strtol in base 0 (010 is 8) and has no range check;
        // the record keeps the text, so leading zeros survive and nothing is evaluated here.
        ClassSpellParseRecord record = spell(HEADER + "spell:S:010:08:150:0\n" + EFFECT);

        assertEquals("010", record.level());
        assertEquals("08", record.mana());
        assertEquals("150", record.fail());
        assertEquals("0", record.exp());
    }

    @Test
    void aNegativeFigureIsStillCaptured() {
        // C stores a negative int as given; Java refuses it later, in the assembler (accepted 261028).
        // That refusal is not the grammar's, so the record holds the text.
        ClassSpellParseRecord record = spell(HEADER + "spell:S:-1:-2:-3:-4\n" + EFFECT);

        assertEquals("-1", record.level());
        assertEquals("-2", record.mana());
        assertEquals("-3", record.fail());
        assertEquals("-4", record.exp());
    }

    @Test
    void aSpellWithNoDescLineHoldsAnEmptyStringNeverNull() {
        // C leaves spell->text NULL; the grammar seeds "" so the assembler passes it on safely.
        ClassSpellParseRecord record = spell(HEADER + "spell:S:1:1:22:4\n" + EFFECT);

        assertEquals("", record.desc());
    }

    @Test
    void descLinesAreJoinedWithNoSeparator() {
        // parse_class_desc calls string_append for each desc: line and adds nothing between them.
        ClassSpellParseRecord record = spell(HEADER + "spell:S:1:1:22:4\n" + EFFECT
                + "desc:Fires a bolt\ndesc:of magic.\n");

        assertEquals("Fires a boltof magic.", record.desc());
    }

    @Test
    void descLinesAreGatheredWhereverTheyFallAmongTheEffectLines() {
        // C attaches each desc: to the latest spell, so one ahead of the effect, one after it and one
        // between its dice: line and the next effect all reach the same text, in file order.
        ClassSpellParseRecord record = spell(HEADER + "spell:S:1:1:22:4\n"
                + "desc:one\n" + EFFECT + "desc:two\n" + EFFECT + "desc:three\n");

        assertEquals("onetwothree", record.desc());
        assertEquals(2, record.effects().size());
    }

    @Test
    void effectBlocksAreKeptInFileOrderWithTheirFollowingLinesFolded() {
        // The dice: line belongs to the effect: line before it, so two effects make two entries.
        ClassSpellParseRecord record = spell(HEADER + "spell:S:1:1:22:4\n"
                + "effect:BOLT_AWARE:MISSILE\ndice:3d4\n"
                + "effect:HEAL_HP\ndice:15\n");

        assertEquals(2, record.effects().size());
        assertEquals("BOLT_AWARE", record.effects().get(0).typeInit());
        assertEquals("3d4", record.effects().get(0).diceString());
        assertEquals("HEAL_HP", record.effects().get(1).typeInit());
        assertEquals("15", record.effects().get(1).diceString());
    }

    @Test
    void aSpellWithNoEffectLinesHoldsAnEmptyList() {
        ClassSpellParseRecord record = spell(HEADER + "spell:S:1:1:22:4\n");

        assertTrue(record.effects().isEmpty());
    }

    @Test
    void eachSpellOwnsItsEffectsDescriptionAndLine() {
        // Nothing may leak from one spell to the next: the second has one effect and no desc: line.
        List<ClassSpellParseRecord> spells = spells(HEADER
                + "spell:First:1:1:22:4\n" + EFFECT + EFFECT + "desc:first text\n"
                + "spell:Second:3:2:26:4\n" + EFFECT);

        assertEquals(2, spells.size());
        assertEquals("First", spells.get(0).name());
        assertEquals(2, spells.get(0).effects().size());
        assertEquals("first text", spells.get(0).desc());
        assertEquals(4, spells.get(0).line());
        assertEquals("Second", spells.get(1).name());
        assertEquals(1, spells.get(1).effects().size());
        assertEquals("", spells.get(1).desc());
        // lines: name 1, magic 2, book 3, first 4, its four effect lines 5 to 8, its desc 9, second 10
        assertEquals(10, spells.get(1).line());
    }

    @Test
    void aSpellLineWithAFieldMissingIsASyntaxErrorAndMakesNoRecord() {
        // C: the line format needs all five fields, so parser_parse stops on a missing one.
        assertThrows(ParseCancellationException.class, () -> spells(HEADER + "spell:S:1:1:22\n" + EFFECT));
    }

    @Test
    void recordEqualityFollowsTheComponents() {
        // Built by parsing, so the test does not depend on the order of the constructor arguments.
        String text = HEADER + "spell:S:1:1:22:4\n" + EFFECT + "desc:text\n";

        assertEquals(spell(text), spell(text));
        assertNotEquals(spell(text), spell(HEADER + "spell:S:1:1:22:5\n" + EFFECT + "desc:text\n"));
        assertNotEquals(spell(text), spell(HEADER + "spell:S:1:1:22:4\n" + EFFECT + "desc:other\n"));
    }
}
