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

package uk.co.jackoftradesltd.backend.parser.grammars.world;

import org.antlr.v4.runtime.*;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.world.WorldParseRecord;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the generated {@link WorldGrammar} parser (grammar-track step 8, parser half; paired
 * with {@link WorldLexer}).
 *
 * <p>These drive the {@code file} start rule on small inline sources and assert on the extraction
 * output ({@code levels}, one {@link WorldParseRecord} per {@code level:} line) and on the syntax
 * errors collected via a custom listener. They lock in the design decisions: the four fields of the
 * line are extracted verbatim as {@code String}s (the {@code "None"} sentinel passed through, not
 * mapped to null), each record carries its own source line number, line numbers survive skipped
 * comment/blank lines, and a record that is short of a field or has a non-integer depth is a parse
 * error. The lexer's {@code NAME} token is permissive, so the non-integer depth is refused here
 * rather than in {@link WorldLexer}.
 *
 * <p>Class WorldGrammarTest coded before 261104, updated on 261104 once the {@code record-count:}
 * header was removed, its Javadoc brought into line with the grammar on 261109, and updated on
 * 261122 once the name, up and down fields took an {@code INTEGER} token, and on 261223 once the
 * grammar built {@link WorldParseRecord}s and not lists of strings.
 *
 * @author Rowan Crowther
 */
class WorldGrammarTest {

    /**
     * Collects syntax errors raised during a parse.
     */
    private static final class Errors extends BaseErrorListener {
        final List<String> messages = new ArrayList<>();

        @Override
        public void syntaxError(Recognizer<?, ?> r, Object sym, int line, int pos,
                                String msg, RecognitionException e) {
            messages.add(line + ":" + pos + " " + msg);
        }
    }

    /**
     * Builds a {@link WorldGrammar} parser over {@code src}, routing errors to {@code errors}.
     */
    private WorldGrammar parser(String src, Errors errors) {
        WorldLexer lexer = new WorldLexer(CharStreams.fromString(src));
        WorldGrammar parser = new WorldGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(errors);
        return parser;
    }

    @Test
    void singleRecordExtractsAllFiveFieldsVerbatim() {
        Errors errors = new Errors();
        WorldGrammar.FileContext ctx = parser("level:0:Town:None:Angband 1\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(1, ctx.levels.size());
        // Depth first, then name, as in C's parse_world_level; "None" is verbatim (not null), and the level sits on
        // source line 1.
        assertEquals(new WorldParseRecord("0", "Town", "None", "Angband 1", 1), ctx.levels.get(0));
    }

    /**
     * Pins that the name, up and down fields take an {@code INTEGER} token as well as a
     * {@code NAME}. A field made only of digits (with or without a minus) lexes as {@code INTEGER},
     * which is listed before {@code NAME}, and C keeps any {@code sym} as written.
     *
     * <p>Function digitOnlyNameUpAndDownAreExtractedVerbatim coded on 261122, commented in full on
     * 261122.
     */
    @Test
    void digitOnlyNameUpAndDownAreExtractedVerbatim() {
        Errors errors = new Errors();
        WorldGrammar.FileContext ctx = parser("level:5:7:-3:007\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(List.of(new WorldParseRecord("5", "7", "-3", "007", 1)), ctx.levels);
    }

    @Test
    void lineNumbersSurviveSkippedComments() {
        Errors errors = new Errors();
        WorldGrammar.FileContext ctx = parser(
                "level:0:Town:None:Angband 1\n"
                        + "# a comment line\n"
                        + "level:1:Angband 1:Town:Angband 2\n",
                errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(2, ctx.levels.size());
        // The comment on line 3 carries no record, but line counting still advances, so the second
        // record reports line 3 (first level=1, comment=2, second level=3).
        assertEquals(1, ctx.levels.get(0).lineNumber());
        assertEquals(3, ctx.levels.get(1).lineNumber());
    }

    @Test
    void recordMissingAFieldIsAParseError() {
        // "level:0:Town:None" has no down level, so upAndDown (NAME COLON NAME) can't complete.
        Errors errors = new Errors();
        parser("level:0:Town:None\n", errors).file();

        assertFalse(errors.messages.isEmpty(), "a level record missing the down field must not parse");
    }

    /**
     * Pins that a non-integer depth is refused by the parser. The lexer is permissive and turns
     * {@code 1.5} into a {@code NAME} token (see {@code WorldLexerTest}), so {@code levelNum}, which
     * requires an {@code INTEGER}, is where the record is rejected.
     *
     * <p>Function decimalDepthIsAParseError coded on 261109, commented in full on 261109.
     */
    @Test
    void decimalDepthIsAParseError() {
        Errors errors = new Errors();
        parser("level:1.5:Town:None:Angband 1\n", errors).file();

        assertFalse(errors.messages.isEmpty(), "a decimal depth must not parse as a level record");
    }
}
