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

package uk.co.jackoftradesltd.backend.parser.gameconstants;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.gameconstants.GameConstantsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.gameconstants.GameConstantsLexer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link GameConstantsParseRecord}, the raw one-line DTO between
 * {@code GameConstantsGrammar} and {@code GameConstantsAssembler}.
 *
 * <p>C has no such object, so the expected values come from the format strings that
 * {@code init_parse_constants()} in {@code init.c} registers: every {@code sym label int value}
 * category carries two fields after the category, {@code melee-critical-level} and
 * {@code ranged-critical-level} carry four ({@code int cutoff int mult int add str msg}) and the
 * two {@code o-*-critical-level} categories carry three ({@code uint chance uint dice str msg}).
 * The record must hold those tokens untouched and in order, and must do no conversion of its own.
 *
 * @author Rowan Crowther
 */
class GameConstantsParseRecordTest {

    /** The path of the shipped constants.txt, relative to the project root as in the reader test. */
    private static final String REAL_FILE = "lib/gamedata/constants.txt";

    /**
     * Field counts after the category, from the {@code parser_reg} format strings in
     * {@code init_parse_constants()}.
     */
    private static final Map<String, Integer> C_ARITY = Map.ofEntries(
            Map.entry("level-max", 2), Map.entry("mon-gen", 2), Map.entry("mon-play", 2),
            Map.entry("dun-gen", 2), Map.entry("world", 2), Map.entry("carry-cap", 2),
            Map.entry("store", 2), Map.entry("obj-make", 2), Map.entry("player", 2),
            Map.entry("melee-critical", 2), Map.entry("melee-critical-level", 4),
            Map.entry("ranged-critical", 2), Map.entry("ranged-critical-level", 4),
            Map.entry("o-melee-critical", 2), Map.entry("o-melee-critical-level", 3),
            Map.entry("o-ranged-critical", 2), Map.entry("o-ranged-critical-level", 3));

    /** Parses {@code src} with the real grammar and returns the records it builds. */
    private static List<GameConstantsParseRecord> parse(String src) {
        GameConstantsLexer lexer = new GameConstantsLexer(CharStreams.fromString(src));
        return new GameConstantsGrammar(new CommonTokenStream(lexer)).file().results;
    }

    @Test
    void gettersReturnWhatTheConstructorWasGiven() {
        List<String> fields = List.of("chance", "500");
        GameConstantsParseRecord rec = new GameConstantsParseRecord("mon-gen", fields, 17);

        assertEquals("mon-gen", rec.getCategory());
        assertEquals(List.of("chance", "500"), rec.getFields());
        assertEquals(17, rec.getLineNumber());
    }

    @Test
    void fieldsListIsTheCallersOwnNotACopy() {
        // Documented behaviour: the constructor and getter pass the list straight through.
        List<String> fields = new ArrayList<>(List.of("chance", "500"));
        GameConstantsParseRecord rec = new GameConstantsParseRecord("mon-gen", fields, 1);

        assertSame(fields, rec.getFields());
        fields.add("extra");
        assertEquals(3, rec.getFields().size());
    }

    @Test
    void nothingIsValidatedOrConverted() {
        // C would refuse an unknown category and a non-numeric value; the record is raw text only.
        GameConstantsParseRecord rec = new GameConstantsParseRecord("no-such-category", List.of("x", "-1"), 0);

        assertEquals("no-such-category", rec.getCategory());
        assertEquals(List.of("x", "-1"), rec.getFields());
        assertEquals(0, rec.getLineNumber());
    }

    @Test
    void nullsAreStoredAsGiven() {
        GameConstantsParseRecord rec = new GameConstantsParseRecord(null, null, -5);

        assertNull(rec.getCategory());
        assertNull(rec.getFields());
        assertEquals(-5, rec.getLineNumber());
    }

    @Test
    void negativeNumberStaysTextOnTheGrammarPath() {
        // C: "melee-critical-level int cutoff int mult int add str msg" - cutoff -1 is converted by
        // C's parser; the Java record keeps the token "-1" and leaves conversion to the assembler.
        List<GameConstantsParseRecord> records = parse("melee-critical-level:-1:4:20:HIT_HI_SUPERB\n");

        assertEquals(1, records.size());
        assertEquals(List.of("-1", "4", "20", "HIT_HI_SUPERB"), records.get(0).getFields());
    }

    @Test
    void lineNumberCountsSkippedCommentAndBlankLines() {
        List<GameConstantsParseRecord> records =
                parse("# header\n\nlevel-max:monsters:1024\n# gap\nmon-gen:chance:500\n");

        assertEquals(2, records.size());
        assertEquals(3, records.get(0).getLineNumber());
        assertEquals(5, records.get(1).getLineNumber());
    }

    @Test
    void everyLineOfTheShippedFileHasTheFieldCountCRegisters() throws IOException {
        List<GameConstantsParseRecord> records = parse(Files.readString(Path.of(REAL_FILE)));

        assertTrue(records.size() > 100, "constants.txt should yield well over 100 records");
        for (GameConstantsParseRecord rec : records) {
            Integer expected = C_ARITY.get(rec.getCategory());
            assertTrue(expected != null,
                    () -> "line " + rec.getLineNumber() + ": category '" + rec.getCategory()
                            + "' is not one C registers");
            assertEquals(expected, rec.getFields().size(),
                    () -> "line " + rec.getLineNumber() + " (" + rec.getCategory() + ") field count");
        }
    }
}
