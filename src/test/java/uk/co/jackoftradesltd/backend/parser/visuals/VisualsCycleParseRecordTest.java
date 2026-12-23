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

/**
 * Pins what each {@link VisualsCycleParseRecord} component holds after a parse, against what C's
 * {@code visuals_parse_cycle} and {@code visuals_parse_cycle_color} ({@code ui-visuals.c}) read from
 * the same text.
 *
 * <p>Class VisualsCycleParseRecordTest coded on 261223, commented in full on 261223.
 *
 * @author Rowan Crowther
 */
class VisualsCycleParseRecordTest {

    private static List<VisualsCycleParseRecord> parse(String content) {
        VisualsLexer lexer = new VisualsLexer(CharStreams.fromString(content));
        VisualsGrammar parser = new VisualsGrammar(new CommonTokenStream(lexer));
        List<VisualsCycleParseRecord> records = parser.file().cycles;
        assertEquals(0, parser.getNumberOfSyntaxErrors());
        return records;
    }

    @Test
    void aBlockCarriesItsGroupNameAndColoursInFileOrder() {
        VisualsCycleParseRecord record =
                parse("cycle:fancy:rainbow\ncycle-color:r\ncycle-color:o\ncycle-color:r\n").getFirst();

        assertEquals("fancy", record.group());
        assertEquals("rainbow", record.name());
        assertEquals(List.of("r", "o", "r"), record.colours());
        assertEquals(1, record.line());
    }

    @Test
    void eachBlockKeepsItsOwnColoursAndHeaderLineCountingEveryLine() {
        List<VisualsCycleParseRecord> records = parse("""
                # comment

                cycle:fancy:a
                cycle-color:r
                # between colours
                cycle-color:g

                  cycle:flicker:b
                cycle-color:b
                """);

        assertEquals(List.of(
                new VisualsCycleParseRecord("fancy", "a", List.of("r", "g"), 3),
                new VisualsCycleParseRecord("flicker", "b", List.of("b"), 8)), records);
    }

    @Test
    void spacesInTheGroupAndNameAreKeptAsCsSymbolFieldsKeepThem() {
        VisualsCycleParseRecord record = parse("cycle: my group : my name \ncycle-color:r\n").getFirst();

        assertEquals(" my group ", record.group());
        assertEquals(" my name ", record.name());
    }

    @Test
    void windowsLineEndsAreNotPartOfAnyField() {
        assertEquals(new VisualsCycleParseRecord("g", "n", List.of("r"), 1),
                parse("cycle:g:n\r\ncycle-color:r\r\n").getFirst());
    }

    @Test
    void aColourIsCarriedWholeForTheAssemblerToCut() {
        assertEquals(List.of("red", " "),
                parse("cycle:g:n\ncycle-color:red\ncycle-color: \n").getFirst().colours());
    }

    /** C reads {@code rainbow}: {@code strtok} skips the empty field between the two colons. */
    @Test
    void anExtraColonBeforeTheNameStaysInTheNameHereWhereCSkipsIt() {
        assertEquals(":rainbow", parse("cycle:fancy::rainbow\ncycle-color:r\n").getFirst().name());
    }
}
