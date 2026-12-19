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
import uk.co.jackoftradesltd.backend.parser.grammars.pain.PainGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.pain.PainLexer;
import uk.co.jackoftradesltd.backend.parser.pain.PainParseRecord;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Grammar-level tests for the split {@code PainLexer}/{@code PainGrammar} pair, driving them straight
 * into the {@link PainParseRecord} list the {@code file} rule builds. There is deliberately no
 * {@link PainReader}/assembler in the loop yet - these pin only what the two {@code .g4} files are
 * responsible for, so they can act as the green target the reader and {@code PainAssembler} are built
 * against later (mirroring how {@code ObjectBaseReaderTest} drops to the raw parser for its
 * flag-merge case).
 *
 * <p>The behaviours under test are the ones we reasoned through while fixing the grammar:
 * <ul>
 *   <li>the lexer's {@code FREE_TEXT_MODE} keeps {@code STRING} from swallowing the {@code type:}
 *       keyword lines (the maximal-munch bug);</li>
 *   <li>the {@code file} rule loops the entries, one record each;</li>
 *   <li>each {@code painEntry} yields a record of {@code [typeNum, msg1..msgN]} (the serial number is
 *       carried as element 0 for the assembler to peel off, and N is not capped here: the assembler
 *       refuses more than seven) plus the {@code type:} line number;</li>
 *   <li>the {@code [s]} / {@code [ies|y]} pluralisation and {@code |} alternation syntax in the
 *       message text survives verbatim through the lexer.</li>
 * </ul>
 *
 * <p>Both lexer and parser are wired to {@link #FAIL_FAST} so any hard syntax error surfaces as a
 * test failure rather than ANTLR's silent recovery.
 *
 * <p>Class PainGrammarTest coded before 261104, updated on 261104 once the {@code record-count:} header was removed.
 *
 * @author Rowan Crowther
 */
class PainGrammarTest {

    private static final String REAL_FILE = "lib/gamedata/pain.txt";

    /**
     * Seven filler messages - what a full set holds in C. The grammar does not require seven.
     */
    private static final String[] SEVEN =
            {"m1", "m2", "m3", "m4", "m5", "m6", "m7"};

    /**
     * Error listener that turns any lexer/parser syntax error into an {@link AssertionError}, so a
     * misparse fails the test loudly instead of being recovered from and hidden.
     */
    private static final BaseErrorListener FAIL_FAST = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new AssertionError("syntax error at " + line + ":" + charPositionInLine + " - " + msg);
        }
    };

    // ---- fixture helpers -------------------------------------------------

    /**
     * Render one {@code type:}/{@code message:} block with however many messages are given.
     */
    private static String entry(int type, String... sevenMessages) {
        StringBuilder sb = new StringBuilder("type:").append(type).append("\n");
        for (String m : sevenMessages) {
            sb.append("message:").append(m).append("\n");
        }
        return sb.toString();
    }

    private static PainGrammar.FileContext parse(CharStream stream) {
        PainLexer lexer = new PainLexer(stream);
        lexer.removeErrorListeners();
        lexer.addErrorListener(FAIL_FAST);

        PainGrammar parser = new PainGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(FAIL_FAST);
        return parser.file();
    }

    private static PainGrammar.FileContext parse(String source) {
        return parse(CharStreams.fromString(source));
    }

    // ---- Happy path: the real shipped file -------------------------------

    @Test
    void cleanLoadOfTheRealFileParsesAll12Sets() throws IOException {
        PainGrammar.FileContext file = parse(CharStreams.fromFileName(REAL_FILE));

        assertEquals(12, file.monsterPain.size(), "one PainParseRecord per type: block");
        for (PainParseRecord record : file.monsterPain) {
            assertEquals(8, record.messages().size(),
                    () -> "expected typeNum + 7 messages, got: " + record.messages());
        }
    }

    @Test
    void firstSetKeepsItsTypeThenSevenMessagesInFileOrder() throws IOException {
        PainGrammar.FileContext file = parse(CharStreams.fromFileName(REAL_FILE));

        PainParseRecord first = file.monsterPain.get(0);
        assertEquals("1", first.messages().get(0), "serial number carried as element 0");
        assertEquals("shrug[s] off the attack.", first.messages().get(1), "first graduated message");
        assertEquals("cr[ies|y] out feebly.", first.messages().get(7), "last graduated message");
        assertEquals(21, first.line(), "line is the type: line in C's pain.txt");
    }

    @Test
    void pluralisationAndAlternationSyntaxSurvivesVerbatim() throws IOException {
        // Proves STRING (inside FREE_TEXT_MODE) captures '[', '|', ']' and '.' as ordinary text
        // rather than choking on them or splitting the message.
        PainGrammar.FileContext file = parse(CharStreams.fromFileName(REAL_FILE));

        PainParseRecord first = file.monsterPain.get(0);
        assertEquals("cr[ies|y] out in pain.", first.messages().get(3),
                () -> "alternation syntax should round-trip intact, got: " + first.messages());
    }

    // ---- Synthetic structure checks --------------------------------------

    @Test
    void everyEntryBecomesItsOwnRecord() {
        PainGrammar.FileContext file = parse(
                entry(1, SEVEN) + entry(2, SEVEN));

        assertEquals(2, file.monsterPain.size());
        assertEquals("1", file.monsterPain.get(0).messages().get(0));
        assertEquals("2", file.monsterPain.get(1).messages().get(0));
    }

    @Test
    void aMessageContainingPipesAndBracketsLexesAsOneString() {
        // Same alternation syntax, but synthetic and sitting in an arbitrary slot, to prove it is the
        // lexer mode (not the specific shipped data) that keeps the message whole.
        String tricky = "cr[ies|y] out | [s] in pain.";
        PainGrammar.FileContext file = parse(
                entry(1, tricky, "m2", "m3", "m4", "m5", "m6", "m7"));

        List<String> messages = file.monsterPain.get(0).messages();
        assertEquals(8, messages.size());
        assertEquals(tricky, messages.get(1), "the whole tricky line should be one message");
        assertTrue(messages.get(1).contains("|"), "pipes must survive as literal text");
    }

    // ---- Whitespace / comment / line-ending handling ---------------------

    @Test
    void commentsAndBlankLinesAreSkippedAroundAndWithinEntries() {
        // The shared CommentsAndEol import skips '#' comment lines and blank lines; they must be
        // invisible to the parser whether they sit between entries or between an entry's messages.
        String src = "# a leading comment\n"
                + "\n"
                + "type:1\n"
                + "message:m1\n"
                + "# an interleaved comment\n"
                + "message:m2\n"
                + "\n"
                + "message:m3\n"
                + "message:m4\n"
                + "message:m5\n"
                + "message:m6\n"
                + "message:m7\n";
        PainGrammar.FileContext file = parse(src);

        assertEquals(1, file.monsterPain.size());
        assertEquals(8, file.monsterPain.get(0).messages().size());
    }

    /**
     * The grammar takes any number of {@code message:} lines (see {@code PainGrammar.g4}, rule
     * {@code painEntry}); C refuses an eighth in {@code parse_pain_message}, and
     * {@code PainAssembler} does that. So eight messages give a nine-element record here, not an
     * error.
     */
    @Test
    void eightMessagesGiveANineElementRecordAndNoGrammarError() {
        String[] eight = {"m1", "m2", "m3", "m4", "m5", "m6", "m7", "m8"};
        PainGrammar.FileContext file = parse(entry(3, eight));

        List<String> messages = file.monsterPain.get(0).messages();
        assertEquals(9, messages.size());
        assertEquals("3", messages.get(0));
        assertEquals("m8", messages.get(8));
    }

    /**
     * {@code parse_pain_type} alone is a valid set in C (all seven slots stay {@code NULL}), so a
     * {@code type:} with no {@code message:} lines is a one-element record holding only the serial,
     * with its {@code type:} line number.
     */
    @Test
    void aTypeWithNoMessagesGivesAOneElementRecord() {
        PainGrammar.FileContext file = parse("# header\n\ntype:5\n");

        assertEquals(1, file.monsterPain.size());
        PainParseRecord record = file.monsterPain.get(0);
        assertEquals(List.of("5"), record.messages());
        assertEquals(3, record.line());
    }

    /**
     * The {@code type:} lines of C's shipped {@code lib/gamedata/pain.txt}, read off the file with
     * {@code grep -n '^type:'}: every record's {@code line} is its own header, not the first or last.
     */
    @Test
    void everyRealRecordCarriesTheLineOfItsOwnTypeHeader() throws IOException {
        int[] expectedLines = {21, 30, 39, 48, 57, 66, 75, 84, 93, 102, 111, 120};
        PainGrammar.FileContext file = parse(CharStreams.fromFileName(REAL_FILE));

        assertEquals(expectedLines.length, file.monsterPain.size());
        for (int i = 0; i < expectedLines.length; i++) {
            PainParseRecord record = file.monsterPain.get(i);
            assertEquals(String.valueOf(i + 1), record.messages().get(0), "serial of record " + i);
            assertEquals(expectedLines[i], record.line(), "type: line of record " + i);
        }
    }

    /**
     * Comments and blank lines between sets push the second {@code type:} line down; the record's
     * {@code line} follows the header, not the count of records or messages above it.
     */
    @Test
    void aLaterRecordLineIsItsHeaderLineWhenCommentsSeparateTheSets() {
        PainGrammar.FileContext file = parse(
                "# header\n"          // 1
                + "type:1\n"          // 2
                + "message:a\n"       // 3
                + "\n"                // 4
                + "# next set\n"      // 5
                + "type:2\n"          // 6
                + "message:b\n");     // 7

        assertEquals(2, file.monsterPain.size());
        assertEquals(2, file.monsterPain.get(0).line());
        assertEquals(6, file.monsterPain.get(1).line());
    }

    /**
     * A bare {@code type:} followed straight by another {@code type:} gives two one-element records,
     * as C's two handlers would build two {@code monster_pain} structs with no messages.
     */
    @Test
    void consecutiveTypesWithNoMessagesGiveTwoOneElementRecords() {
        PainGrammar.FileContext file = parse("type:1\ntype:2\n");

        assertEquals(2, file.monsterPain.size());
        assertEquals(List.of("1"), file.monsterPain.get(0).messages());
        assertEquals(1, file.monsterPain.get(0).line());
        assertEquals(List.of("2"), file.monsterPain.get(1).messages());
        assertEquals(2, file.monsterPain.get(1).line());
    }

    @Test
    void crlfLineEndingsAreHandledAndNotCapturedInMessages() {
        // On Windows the file arrives CRLF; STRING stops at '\r' and the EOL rule eats "\r\n", so no
        // stray carriage return should cling to a message.
        String src = (entry(1, SEVEN)).replace("\n", "\r\n");
        PainGrammar.FileContext file = parse(src);

        PainParseRecord record = file.monsterPain.get(0);
        assertEquals("1", record.messages().get(0));
        assertEquals("m1", record.messages().get(1), "no trailing \\r should cling to the message");
    }
}
