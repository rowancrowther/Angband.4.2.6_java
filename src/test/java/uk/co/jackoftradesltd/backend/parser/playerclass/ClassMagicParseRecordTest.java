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
 * {@link ClassMagicParseRecord}, before {@link ClassMagicAssembler} sees it.
 *
 * <p>C registers the line in {@code init.c} as {@code "magic uint first uint weight uint books"} and
 * {@code parse_class_magic()} reads the three fields with {@code parser_getuint}. The record holds
 * them as text, so a value C refuses later (a leading minus, no digit) is still captured here; a
 * line with fewer than three fields is a syntax error and no record is made. C refuses a second
 * {@code magic:} line in one class only when the first line allocated books, and the grammar hands
 * every second block on as an all-{@code null} record, which these tests pin.
 *
 * <p>The tests drive the lexer and the grammar directly and never reach the assembler, so an
 * assembler that quietly repaired bad text could not pass them.
 *
 * <p>Class ClassMagicParseRecordTest coded and commented in full on 261220.
 *
 * @author Rowan Crowther
 */
class ClassMagicParseRecordTest {

    /** Turns any lexer or grammar error into an exception, so a bad line cannot be skipped silently. */
    private static final BaseErrorListener THROWING = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new ParseCancellationException("line " + line + ":" + charPositionInLine + " " + msg);
        }
    };

    private static final String BOOK = "book:magic book:town:[Test Book]:1:arcane\n";

    /** Lexes and parses {@code text} and returns the {@code magic()} record of its first class. */
    private static ClassMagicParseRecord magicRecord(String text) {
        PlayerClassLexer lexer = new PlayerClassLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        PlayerClassGrammar parser = new PlayerClassGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        parser.setErrorHandler(new BailErrorStrategy());
        List<PlayerClassParseRecord> classes = parser.file().playerClasses;
        assertEquals(1, classes.size());
        return classes.get(0).magic();
    }

    @Test
    void anOrdinaryLineFillsTheScalarsAndTheLine() {
        // Three fields in spec order; the line is that of the magic: directive (line 2, after name:).
        ClassMagicParseRecord record = magicRecord("name:Mage\nmagic:1:300:5\n");

        assertEquals("1", record.firstSpell());
        assertEquals("300", record.spellWeight());
        assertEquals("5", record.numBooks());
        assertEquals(2, record.line());
        assertTrue(record.books().isEmpty());
    }

    @Test
    void aClassWithoutAMagicLineHasNoRecord() {
        // C leaves c->magic.books NULL for a non-caster; the grammar leaves the record null.
        assertNull(magicRecord("name:Warrior\n"));
    }

    @Test
    void aSignedHexOctalOrTrailingTextScalarIsKeptAsWritten() {
        // strtoul in base 0 reads +5 as 5, 0x10 as 16, 010 as 8 and 5x as 5; the record reads none of them.
        ClassMagicParseRecord record = magicRecord("name:Mage\nmagic:+5:0x10:010\n");
        ClassMagicParseRecord tail = magicRecord("name:Mage\nmagic:5x:5x:5x\n");

        assertEquals("+5", record.firstSpell());
        assertEquals("0x10", record.spellWeight());
        assertEquals("010", record.numBooks());
        assertEquals("5x", tail.firstSpell());
        assertEquals("5x", tail.spellWeight());
        assertEquals("5x", tail.numBooks());
    }

    @Test
    void aNegativeScalarIsStillCapturedForTheAssemblerToRefuse() {
        // C refuses a uint whose first character is '-' (so -0 too); that is the assembler's test, not the grammar's.
        ClassMagicParseRecord record = magicRecord("name:Mage\nmagic:-1:-0:2\n");

        assertEquals("-1", record.firstSpell());
        assertEquals("-0", record.spellWeight());
        assertEquals("2", record.numBooks());
    }

    @Test
    void booksFollowTheMagicLineInFileOrderEachWithItsOwnLine() {
        ClassMagicParseRecord record = magicRecord("name:Mage\nmagic:1:300:2\n" + BOOK + BOOK);

        assertEquals(2, record.books().size());
        assertEquals(3, record.books().get(0).line());
        assertEquals(4, record.books().get(1).line());
    }

    @Test
    void fewerThanThreeFieldsIsASyntaxErrorAndMakesNoRecord() {
        // C: the line format needs all three uints, so parser_parse stops on a missing field.
        assertThrows(ParseCancellationException.class, () -> magicRecord("name:Mage\nmagic:1:300\n"));
        assertThrows(ParseCancellationException.class, () -> magicRecord("name:Mage\nmagic:1\n"));
    }

    @Test
    void aSecondMagicBlockIsHandedOnWithAllThreeScalarsNull() {
        // C: PARSE_ERROR_REPEATED_DIRECTIVE. The grammar defers the refusal to the assembler.
        ClassMagicParseRecord record = magicRecord("name:Mage\nmagic:1:300:1\n" + BOOK + "magic:2:200:1\n");

        assertNull(record.firstSpell());
        assertNull(record.spellWeight());
        assertNull(record.numBooks());
        assertEquals(4, record.line());
    }

    @Test
    void theRepeatedBlockReplacesTheFirstAndKeepsItsOwnBooks() {
        // The grammar keeps only the last block it builds: the first block's book is gone from the
        // class record, and the repeated block carries the book that follows it.
        ClassMagicParseRecord record = magicRecord("name:Mage\nmagic:1:300:1\n" + BOOK + BOOK
                + "magic:2:200:1\n" + BOOK);

        assertNull(record.numBooks());
        assertEquals(1, record.books().size());
        assertEquals(6, record.books().get(0).line());
    }

    @Test
    void aSecondBlockAfterAFirstThatDeclaredZeroBooksIsStillNullScalars() {
        // C tests c->magic.books, which a zero-length allocation leaves NULL, so C would load this
        // second line and replace the first. The grammar refuses it regardless (see the Javadoc of
        // ClassMagicAssembler); pinned so a change to that decision is a visible one.
        ClassMagicParseRecord record = magicRecord("name:Mage\nmagic:1:300:0\nmagic:2:200:1\n");

        assertNull(record.firstSpell());
        assertNull(record.spellWeight());
        assertNull(record.numBooks());
        assertEquals(3, record.line());
    }

    @Test
    void theRepeatedFlagResetsForEachClass() {
        // A second class with its own single magic: line is not a repeat of the first class's.
        PlayerClassLexer lexer = new PlayerClassLexer(CharStreams.fromString(
                "name:Mage\nmagic:1:300:1\n" + BOOK + "name:Priest\nmagic:1:350:1\n" + BOOK));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        PlayerClassGrammar parser = new PlayerClassGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        parser.setErrorHandler(new BailErrorStrategy());
        List<PlayerClassParseRecord> classes = parser.file().playerClasses;

        assertEquals(2, classes.size());
        assertEquals("300", classes.get(0).magic().spellWeight());
        assertEquals("350", classes.get(1).magic().spellWeight());
    }

    @Test
    void recordEqualityFollowsTheComponents() {
        ClassMagicParseRecord a = new ClassMagicParseRecord("1", "300", "1", List.of(), 2);

        assertEquals(a, new ClassMagicParseRecord("1", "300", "1", List.of(), 2));
        assertNotEquals(a, new ClassMagicParseRecord("1", "300", "1", List.of(), 3));
        assertNotEquals(a, new ClassMagicParseRecord(null, null, null, List.of(), 2));
    }
}
