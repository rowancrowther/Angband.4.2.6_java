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

package uk.co.jackoftradesltd.backend.parser.world;

import org.antlr.v4.runtime.*;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.world.WorldGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.world.WorldLexer;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Tests what a {@link WorldParseRecord} holds once {@code WorldGrammar} has built it, against the
 * fields {@code parse_world_level} in {@code init.c} reads and the line count of {@code parser_parse}
 * in {@code parser.c}, which counts every line, comment and blank lines included.
 *
 * <p>Class WorldParseRecordTest coded on 261223, commented in full on 261223.
 *
 * @author Rowan Crowther
 */
class WorldParseRecordTest {

    /** Runs the {@code file} rule over {@code input}, failing on any lexer or parser error. */
    private static List<WorldParseRecord> records(CharStream input) {
        BaseErrorListener failing = new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object symbol, int line, int column,
                                    String message, RecognitionException e) {
                fail(line + ":" + column + " " + message);
            }
        };
        WorldLexer lexer = new WorldLexer(input);
        lexer.removeErrorListeners();
        lexer.addErrorListener(failing);
        WorldGrammar parser = new WorldGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(failing);
        return parser.file().levels;
    }

    private static List<WorldParseRecord> records(String text) {
        return records(CharStreams.fromString(text));
    }

    @Test
    void everyRecordOfTheShippedFileHoldsItsFieldsAndLine() throws IOException {
        List<WorldParseRecord> records = records(CharStreams.fromFileName("lib/gamedata/world.txt"));

        assertEquals(128, records.size());
        assertEquals(new WorldParseRecord("0", "Town", "None", "Angband 1", 6), records.get(0));
        for (int i = 1; i <= 127; i++) {
            assertEquals(new WorldParseRecord(Integer.toString(i), "Angband " + i,
                    i == 1 ? "Town" : "Angband " + (i - 1),
                    i == 127 ? "None" : "Angband " + (i + 1),
                    i + 6), records.get(i));
        }
    }

    @Test
    void theLevelNumberIsHeldAsWritten() {
        // "abc" is refused by C at this point; the record carries it to the assembler, which refuses it.
        for (String depth : new String[]{"010", "0x10", "+3", "-1", "3000000000", "abc", "12ab"}) {
            assertEquals(List.of(new WorldParseRecord(depth, "Name", "None", "None", 1)),
                    records("level:" + depth + ":Name:None:None\n"), depth);
        }
    }

    @Test
    void blanksInsideAndAfterANameAreKeptAsInC() {
        // A sym is everything up to the next colon; parser_parse trims only the start of the line.
        assertEquals(List.of(new WorldParseRecord("1", " A  b ", " c ", "d ", 1)),
                records("level:1: A  b : c :d \n"));
    }

    @Test
    void textAfterTheDownFieldIsInNoComponent() {
        for (String tail : new String[]{":", ":extra", "::a:b"}) {
            assertEquals(List.of(new WorldParseRecord("0", "Town", "None", "Angband 1", 1)),
                    records("level:0:Town:None:Angband 1" + tail + "\n"), tail);
        }
    }

    @Test
    void theLineNumberCountsBlankCommentAndIndentedLines() {
        String text = "\n# comment\n   \n  # indented\n\tlevel:0:Town:None:A\n\n\nlevel:1:A:Town:None";

        assertEquals(List.of(5, 8), records(text).stream().map(WorldParseRecord::lineNumber).toList());
    }

    @Test
    void crLfLineEndsCountAsOneLineEach() {
        String text = "# comment\r\n\r\nlevel:0:Town:None:A\r\nlevel:1:A:Town:None\r\n";

        assertEquals(List.of(new WorldParseRecord("0", "Town", "None", "A", 3),
                new WorldParseRecord("1", "A", "Town", "None", 4)), records(text));
    }

    /**
     * C's {@code file_getl} in {@code z-file.c} ends a line at a bare {@code \r}, so C has the second
     * record on line 2. ANTLR counts only {@code \n}, so it is on line 1 here. Accepted 261223 under
     * "World" in {@code Accepted_Deviations.md}.
     *
     * <p>Function aBareCarriageReturnDoesNotAddToTheLineNumberHereWhereCCountsIt coded on 261223,
     * commented in full on 261223.
     */
    @Test
    void aBareCarriageReturnDoesNotAddToTheLineNumberHereWhereCCountsIt() {
        assertEquals(List.of(new WorldParseRecord("0", "Town", "None", "A", 1),
                        new WorldParseRecord("1", "A", "Town", "None", 1)),
                records("level:0:Town:None:A\rlevel:1:A:Town:None\n"));
    }
}
