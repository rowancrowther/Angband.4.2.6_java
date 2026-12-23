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

package uk.co.jackoftradesltd.backend.parser.visuals;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.visuals.VisualsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.visuals.VisualsLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins what each {@link VisualsFlickerParseRecord} component holds after a parse, against C's
 * {@code flicker sym color str name} and {@code flicker-color sym color} lines
 * ({@code ui-visuals.c}). Nothing downstream reads {@code name} or {@code line}, so a wrong value in
 * either shows up only here.
 *
 * <p>Class VisualsFlickerParseRecordTest coded on 261223, commented in full on 261223.
 *
 * @author Rowan Crowther
 */
class VisualsFlickerParseRecordTest {

    /**
     * The {@code flicker:} records of {@code content}, which must parse with no syntax error.
     *
     * <p>Function parse coded on 261223, commented in full on 261223.
     */
    private static List<VisualsFlickerParseRecord> parse(String content) {
        VisualsLexer lexer = new VisualsLexer(CharStreams.fromString(content));
        VisualsGrammar parser = new VisualsGrammar(new CommonTokenStream(lexer));
        List<VisualsFlickerParseRecord> records = parser.file().flickers;
        assertEquals(0, parser.getNumberOfSyntaxErrors());
        return records;
    }

    /** Asserts that {@code content} has at least one syntax error. */
    private static void assertRefused(String content) {
        VisualsLexer lexer = new VisualsLexer(CharStreams.fromString(content));
        VisualsGrammar parser = new VisualsGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.file();
        assertTrue(parser.getNumberOfSyntaxErrors() > 0);
    }

    @Test
    void aBlockCarriesItsNameBaseColourAndStepsInFileOrder() {
        VisualsFlickerParseRecord record = parse("""
                flicker:d:black light-dark light-red
                flicker-color:d
                flicker-color:D
                flicker-color:R
                """).getFirst();

        assertEquals("black light-dark light-red", record.name());
        assertEquals("d", record.colourText());
        assertEquals(List.of("d", "D", "R"), record.colours());
        assertEquals(1, record.line());
    }

    @Test
    void eachBlockKeepsItsOwnStepsAndHeaderLineCountingEveryLine() {
        List<VisualsFlickerParseRecord> records = parse("""
                # comment

                flicker:r:a
                flicker-color:r
                # between colours
                flicker-color:g

                  flicker:b:b
                flicker-color:B
                """);

        assertEquals(List.of(
                new VisualsFlickerParseRecord("a", "r", List.of("r", "g"), 3),
                new VisualsFlickerParseRecord("b", "b", List.of("B"), 8)), records);
    }

    /** The name is a {@code str} in C, so {@code parser_parse} takes the rest of the line, colons and all. */
    @Test
    void colonsInTheNameAreKeptAsCsStrFieldKeepsThem() {
        assertEquals("a:b", parse("flicker:d:a:b\nflicker-color:r\n").getFirst().name());
        assertEquals("a:", parse("flicker:d:a:\nflicker-color:r\n").getFirst().name());
    }

    /** {@code strtok} drops only the one colon that ended the colour, so the second starts the name. */
    @Test
    void anExtraColonBeforeTheNameStaysInTheNameAsInC() {
        assertEquals(":a", parse("flicker:d::a\nflicker-color:r\n").getFirst().name());
    }

    @Test
    void spacesAroundTheNameAreKeptAsInC() {
        assertEquals(" my name ", parse("flicker:d: my name \nflicker-color:r\n").getFirst().name());
    }

    @Test
    void windowsLineEndsAreNotPartOfAnyField() {
        assertEquals(new VisualsFlickerParseRecord("n", "d", List.of("r"), 1),
                parse("flicker:d:n\r\nflicker-color:r\r\n").getFirst());
    }

    @Test
    void coloursAreCarriedWholeForTheAssemblerToCut() {
        VisualsFlickerParseRecord record =
                parse("flicker:Red:n\nflicker-color:Mauve\nflicker-color: \n").getFirst();

        assertEquals("Red", record.colourText());
        assertEquals(List.of("Mauve", " "), record.colours());
    }

    /** C drops a fourth step when it writes the table; here the assembler does, so the record has all four. */
    @Test
    void aFourthStepIsStillCarriedForTheAssemblerToDrop() {
        assertEquals(List.of("r", "g", "b", "o"),
                parse("flicker:d:n\nflicker-color:r\nflicker-color:g\nflicker-color:b\nflicker-color:o\n")
                        .getFirst().colours());
    }

    /** Only a line that starts with {@code #} is a comment in C, so a {@code #} in the name is text. */
    @Test
    void aHashInTheNameIsNotAComment() {
        assertEquals("#1 # two", parse("flicker:d:#1 # two\nflicker-color:r\n").getFirst().name());
    }

    /** C's {@code name} is not optional, so an empty one is {@code PARSE_ERROR_MISSING_FIELD}. */
    @Test
    void anEmptyNameIsRefusedAsInC() {
        assertRefused("flicker:d:\nflicker-color:r\n");
    }

    /** {@code strtok} finds no token in either field, so C reports the colour or the name as missing. */
    @Test
    void aHeaderWithNoColourIsRefusedAsInC() {
        assertRefused("flicker:\nflicker-color:r\n");
        assertRefused("flicker::\nflicker-color:r\n");
    }
}
