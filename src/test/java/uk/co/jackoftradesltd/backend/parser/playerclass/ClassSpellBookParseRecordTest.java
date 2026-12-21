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
 * {@link ClassSpellBookParseRecord}, before {@link ClassSpellBookAssembler} sees it.
 *
 * <p>C registers the lines in {@code init.c} as {@code "book sym tval sym quality sym name uint spells
 * str realm"}, {@code "book-graphics char glyph sym color"} and {@code "book-properties int cost int
 * common str minmax"}. The graphics and properties callbacks each act on the latest book, in either
 * order, and each runs only if its line is present. The record holds every value as text, so a value
 * C refuses later is still captured here, and an absent line leaves {@code ""}.
 *
 * <p>The tests drive the lexer and the grammar directly and never reach the assembler, so an
 * assembler that quietly repaired bad text could not pass them.
 *
 * <p>Class ClassSpellBookParseRecordTest coded and commented in full on 261220.
 *
 * @author Rowan Crowther
 */
class ClassSpellBookParseRecordTest {

    /** Turns any lexer or grammar error into an exception, so a bad line cannot be skipped silently. */
    private static final BaseErrorListener THROWING = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new ParseCancellationException("line " + line + ":" + charPositionInLine + " " + msg);
        }
    };

    private static final String HEADER = "name:Mage\nmagic:1:300:2\n";
    private static final String BOOK = "book:magic book:town:[First Spells]:7:arcane\n";
    private static final String SPELL = "spell:Magic Missile:1:1:22:4\neffect:BOLT_AWARE:MISSILE\ndice:3d4\n";

    /** Lexes and parses {@code text} and returns the books of the first class's {@code magic:} block. */
    private static List<ClassSpellBookParseRecord> books(String text) {
        PlayerClassLexer lexer = new PlayerClassLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        PlayerClassGrammar parser = new PlayerClassGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        parser.setErrorHandler(new BailErrorStrategy());
        List<PlayerClassParseRecord> classes = parser.file().playerClasses;
        assertEquals(1, classes.size());
        return classes.get(0).magic().books();
    }

    private static ClassSpellBookParseRecord book(String text) {
        List<ClassSpellBookParseRecord> books = books(text);
        assertEquals(1, books.size());
        return books.get(0);
    }

    @Test
    void theBookLineFillsTheFiveScalarsAndItsOwnLine() {
        // Five fields in spec order; the line is that of the book: directive (line 3, after name: and magic:).
        ClassSpellBookParseRecord record = book(HEADER + BOOK);

        assertEquals("magic book", record.oBase());
        assertEquals("town", record.locFrom());
        assertEquals("[First Spells]", record.name());
        assertEquals("7", record.noOfSpells());
        assertEquals("arcane", record.realm());
        assertEquals(3, record.line());
        assertTrue(record.spells().isEmpty());
    }

    @Test
    void aBookWithNeitherOptionalLineHoldsEmptyStringsNeverNull() {
        // C never calls parse_class_book_graphics or parse_class_book_properties here, so the kind keeps
        // write_book_kind's defaults; the record says "absent" with "" so the assembler cannot NPE.
        ClassSpellBookParseRecord record = book(HEADER + BOOK);

        assertEquals("", record.glyph());
        assertEquals("", record.colour());
        assertEquals("", record.cost());
        assertEquals("", record.commonness());
        assertEquals("", record.min());
        assertEquals("", record.max());
    }

    @Test
    void theGraphicsLineFillsOnlyTheGlyphAndColour() {
        ClassSpellBookParseRecord record = book(HEADER + BOOK + "book-graphics:?:R\n");

        assertEquals("?", record.glyph());
        assertEquals("R", record.colour());
        assertEquals("", record.cost());
        assertEquals("", record.commonness());
        assertEquals("", record.min());
        assertEquals("", record.max());
    }

    @Test
    void thePropertiesLineSplitsTheRangeAndLeavesTheGraphicsEmpty() {
        // "minmax" is read by C with grab_int_range(.., "to"); the record keeps the two numbers as text.
        ClassSpellBookParseRecord record = book(HEADER + BOOK + "book-properties:25:40:1 to 100\n");

        assertEquals("25", record.cost());
        assertEquals("40", record.commonness());
        assertEquals("1", record.min());
        assertEquals("100", record.max());
        assertEquals("", record.glyph());
        assertEquals("", record.colour());
    }

    @Test
    void aReversedRangeIsKeptAsWritten() {
        // C stores amin = first number, amax = second, with no comparison; the record does the same.
        ClassSpellBookParseRecord record = book(HEADER + BOOK + "book-properties:25:40:100 to 1\n");

        assertEquals("100", record.min());
        assertEquals("1", record.max());
    }

    @Test
    void theTwoOptionalLinesAreCapturedInEitherOrder() {
        // C: each callback acts on the latest book, so properties ahead of graphics loads too.
        ClassSpellBookParseRecord graphicsFirst = book(HEADER + BOOK
                + "book-graphics:?:R\nbook-properties:25:40:1 to 100\n");
        ClassSpellBookParseRecord propertiesFirst = book(HEADER + BOOK
                + "book-properties:25:40:1 to 100\nbook-graphics:?:R\n");

        assertEquals(graphicsFirst, propertiesFirst);
        assertEquals("?", propertiesFirst.glyph());
        assertEquals("25", propertiesFirst.cost());
    }

    @Test
    void aRepeatedGraphicsLineTakesTheLast() {
        // C: the callback rewrites the kind each time it runs, so the second line wins.
        ClassSpellBookParseRecord record = book(HEADER + BOOK + "book-graphics:?:R\nbook-graphics:!:G\n");

        assertEquals("!", record.glyph());
        assertEquals("G", record.colour());
    }

    @Test
    void aGraphicsLineAfterTheSpellsStillReachesTheBook() {
        // C: book-graphics acts on the latest book wherever it falls.
        ClassSpellBookParseRecord record = book(HEADER + BOOK + SPELL + "book-graphics:?:R\n");

        assertEquals("?", record.glyph());
        assertEquals(1, record.spells().size());
    }

    @Test
    void spellsComeInFileOrderEachWithItsOwnLine() {
        ClassSpellBookParseRecord record = book(HEADER + BOOK
                + "spell:First:1:1:22:4\neffect:BOLT_AWARE:MISSILE\ndice:3d4\n"
                + "spell:Second:3:2:22:4\neffect:BOLT_AWARE:MISSILE\ndice:3d4\n");

        assertEquals(2, record.spells().size());
        assertEquals("First", record.spells().get(0).name());
        assertEquals("Second", record.spells().get(1).name());
        assertEquals(4, record.spells().get(0).line());
        assertEquals(7, record.spells().get(1).line());
    }

    @Test
    void theOptionalFieldsResetForEachBook() {
        // The second book writes no optional lines, so it must not inherit the first book's values.
        List<ClassSpellBookParseRecord> books = books(HEADER + BOOK
                + "book-graphics:?:R\nbook-properties:25:40:1 to 100\n"
                + "book:magic book:town:[Conjurings and Tricks]:6:arcane\n");

        assertEquals(2, books.size());
        assertEquals("?", books.get(0).glyph());
        assertEquals("", books.get(1).glyph());
        assertEquals("", books.get(1).colour());
        assertEquals("", books.get(1).cost());
        assertEquals("", books.get(1).commonness());
        assertEquals("", books.get(1).min());
        assertEquals("", books.get(1).max());
        // lines: name 1, magic 2, book 3, graphics 4, properties 5, second book 6
        assertEquals(6, books.get(1).line());
    }

    @Test
    void anyQualityTextIsKeptForTheAssemblerToJudge() {
        // C reads quality as a free sym and only the exact text "dungeon" matters; the record keeps both.
        assertEquals("dungeon", book(HEADER + "book:magic book:dungeon:[Wizard's Tome of Power]:5:arcane\n").locFrom());
        assertEquals("Dungeon", book(HEADER + "book:magic book:Dungeon:[Wizard's Tome of Power]:5:arcane\n").locFrom());
    }

    @Test
    void aNegativeOrOversizedSpellCountIsStillCaptured() {
        // C parses spells as a uint and refuses a leading minus; that is the assembler's test, not the grammar's.
        assertEquals("-1", book(HEADER + "book:magic book:town:[B]:-1:arcane\n").noOfSpells());
    }

    @Test
    void aBookLineWithAFieldMissingIsASyntaxErrorAndMakesNoRecord() {
        // C: the line format needs all five fields, so parser_parse stops on a missing one.
        assertThrows(ParseCancellationException.class, () -> books(HEADER + "book:magic book:town:[B]:5\n"));
    }

    @Test
    void recordEqualityFollowsTheComponents() {
        ClassSpellBookParseRecord a = new ClassSpellBookParseRecord("magic book", "town", "[B]", "1", "arcane",
                "", "", "", "", "", "", List.of(), 3);

        assertEquals(a, new ClassSpellBookParseRecord("magic book", "town", "[B]", "1", "arcane",
                "", "", "", "", "", "", List.of(), 3));
        assertNotEquals(a, new ClassSpellBookParseRecord("magic book", "town", "[B]", "1", "arcane",
                "?", "", "", "", "", "", List.of(), 3));
    }
}
