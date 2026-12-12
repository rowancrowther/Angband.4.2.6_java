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

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link PainReader}: file text -> {@code PainLexer}/{@code
 * PainGrammar} -> {@code PainParseRecord} -> {@code PainAssembler} -> {@link MonsterPain}. Where
 * {@code PainGrammarTest} stops at the raw parse record, these pin the assembler half - the
 * {@code type:} serial being peeled back off the front of the message list and parsed, the
 * message count (fewer than seven padded with null), and the faults that stop the load. A bad
 * serial or an eighth message
 * ends it with a {@code DataFileParseException}, as C quits on the first bad line.
 *
 * <p>Test class PainReaderTest coded before 261105, updated on 261105 for the removal of the
 * soft-error path.
 *
 * @author Rowan Crowther
 */
class PainReaderTest {

    private static final String REAL_FILE = "lib/gamedata/pain.txt";

    @TempDir
    Path tempDir;


    /**
     * Render one {@code type:}/{@code message:} block from the messages given. Callers pass seven
     * for a full block; the grammar takes any number.
     */
    private static String entry(int type, String... sevenMessages) {
        StringBuilder sb = new StringBuilder("type:").append(type).append("\n");
        for (String m : sevenMessages) {
            sb.append("message:").append(m).append("\n");
        }
        return sb.toString();
    }

    private static final String[] SEVEN = {"m1", "m2", "m3", "m4", "m5", "m6", "m7"};

    private ParseResult<MonsterPain> load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return new PainReader().parseWithResults(file.toString());
    }

    // ---- Happy path: the real shipped file -------------------------------

    @Test
    void cleanLoadOfTheRealFileYieldsTwelveMonsterPains() throws IOException {
        ParseResult<MonsterPain> result = new PainReader().parseWithResults(REAL_FILE);

        assertEquals(12, result.items().size());
    }

    @Test
    void firstMonsterPainHasTheRightIndexAndGraduatedMessages() throws IOException {
        ParseResult<MonsterPain> result = new PainReader().parseWithResults(REAL_FILE);

        MonsterPain first = result.items().get(0);
        assertEquals(1, first.getPainIndex(), "type: serial peeled off and parsed as the index");
        // The type number must NOT leak into the messages; level 0 is the first real message.
        assertEquals("shrug[s] off the attack.", first.getMessage(0));
        assertEquals("cr[ies|y] out in pain.", first.getMessage(2), "alternation syntax survives");
        assertEquals("cr[ies|y] out feebly.", first.getMessage(6), "seventh/last message");
    }

    // ---- Assembler number and message-count branches --------------------

    @Test
    void aSerialBeyondIntRangeIsClampedAndLoads() throws IOException {
        // Accepted deviation (261027): C keeps the low 32 bits of the strtoul result, the port
        // clamps to an int. The record loads; nothing is reported and nothing is skipped.
        String oversized = "type:99999999999999999999\n"
                + "message:m1\nmessage:m2\nmessage:m3\nmessage:m4\n"
                + "message:m5\nmessage:m6\nmessage:m7\n";
        ParseResult<MonsterPain> result = load("oversized-type.txt", oversized);

        assertEquals(Integer.MAX_VALUE, result.items().get(0).getPainIndex());
    }

    @Test
    void twoWellFormedEntriesBothAssemble() throws IOException {
        ParseResult<MonsterPain> result =
                load("two.txt", entry(1, SEVEN) + entry(2, SEVEN));

        assertEquals(2, result.items().size());
        assertEquals(1, result.items().get(0).getPainIndex());
        assertEquals(2, result.items().get(1).getPainIndex());
    }

    @Test
    void negativeTypeSerialStopsTheLoad() {
        // The lexer's UINT token lets a leading '-' through, but C reads the serial as a uint and
        // parser_parse returns PARSE_ERROR_NOT_NUMBER when the token starts with '-'. The
        // assembler throws, naming the type: line (1, the first line of this file) and the file.
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("neg.txt", entry(-1, SEVEN)));

        assertTrue(thrown.getMessage().contains("illegal negative found on the type value: -1"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("neg.txt"), thrown::getMessage);
    }

    // ---- Message counts, and hard (fail-closed) errors that stop the load ----------

    @Test
    void tooFewMessagesLoadWithNullSlotsAsInC() throws IOException {
        // parse_pain_message only refuses an eighth line; with six it leaves messages[6] NULL.
        // The grammar accepts any number of message: lines and the assembler pads with null.
        String sixMsgs = "type:1\n"
                + "message:m1\nmessage:m2\nmessage:m3\nmessage:m4\nmessage:m5\nmessage:m6\n";
        ParseResult<MonsterPain> result = load("too-few.txt", sixMsgs);

        assertEquals("m6", result.items().get(0).getMessage(5));
        assertNull(result.items().get(0).getMessage(6));
    }

    @Test
    void tooManyMessagesStopsTheLoad() {
        // C: parse_pain_message returns PARSE_ERROR_TOO_MANY_ENTRIES on the eighth message: line.
        // The grammar lets it through, so the assembler throws, naming the type: line and the file.
        String eightMsgs = entry(1, SEVEN) + "message:extra\n";
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("too-many.txt", eightMsgs));

        assertTrue(thrown.getMessage().contains("Should be 7, is: 8"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("too-many.txt"), thrown::getMessage);
    }

    @Test
    void emptyMessageBodyIsAHardError() throws IOException {
        // "message:" with no text leaves the lexer in FREE_TEXT_MODE facing a newline it has no rule
        // for (STRING needs >=1 char), so it is a hard lexer error - not a silently empty message.
        String emptyFirst = "type:1\n"
                + "message:\nmessage:m2\nmessage:m3\nmessage:m4\nmessage:m5\nmessage:m6\nmessage:m7\n";
        assertThrows(ParseCancellationException.class, () -> load("empty-msg.txt", emptyFirst));

    }

    // ---- Contract of the reader itself (expected values from C's pain.txt and mon-init.c) ----

    @Test
    void recordsComeBackInFileOrderWithIndicesOneToTwelve() throws IOException {
        // Upstream lib/gamedata/pain.txt has twelve type: lines, 1 to 12 ascending. C's
        // finish_parse_pain files each into pain_messages[pain_idx], so reading the array from 1
        // upwards gives file order; here the list is base 0 (no blank slot 0), so index = position + 1.
        List<MonsterPain> items = new PainReader().parseWithResults(REAL_FILE).items();

        for (int i = 0; i < 12; i++) {
            assertEquals(i + 1, items.get(i).getPainIndex(), "record " + i);
        }
    }

    @Test
    void everyRecordOfTheRealFileCarriesSevenMessages() throws IOException {
        // Upstream pain.txt has 84 message: lines, 7 under each of the 12 types.
        for (MonsterPain pain : new PainReader().parseWithResults(REAL_FILE).items()) {
            for (int level = 0; level < 7; level++) {
                assertFalse(pain.getMessage(level).isEmpty(),
                        "type " + pain.getPainIndex() + " level " + level);
            }
        }
    }

    @Test
    void lastRecordAndAMiddleRecordMatchTheUpstreamText() throws IOException {
        // Messages copied from upstream lib/gamedata/pain.txt, types 12 and 7.
        List<MonsterPain> items = new PainReader().parseWithResults(REAL_FILE).items();

        MonsterPain seventh = items.get(6);
        assertEquals(7, seventh.getPainIndex());
        assertEquals("ignore[s] the attack.", seventh.getMessage(0));
        assertEquals("twitch[es] in pain.", seventh.getMessage(3));
        assertEquals("jerk[s] feebly.", seventh.getMessage(6));

        MonsterPain last = items.get(11);
        assertEquals(12, last.getPainIndex());
        assertEquals("laugh[s] off the attack.", last.getMessage(0));
        assertEquals("bellow[s] in rage.", last.getMessage(3));
        assertEquals("wince[s].", last.getMessage(6));
    }

    @Test
    void parseReturnsTheSameSetsAsParseWithResults() throws IOException {
        PainReader reader = new PainReader();

        List<Integer> viaParse = reader.parse(REAL_FILE).stream().map(MonsterPain::getPainIndex).toList();
        List<Integer> viaResults = reader.parseWithResults(REAL_FILE).items().stream()
                .map(MonsterPain::getPainIndex).toList();

        assertEquals(viaResults, viaParse);
        assertEquals(12, viaParse.size());
    }

    @Test
    void parseThrowsOnASyntaxErrorRatherThanReturningAnEmptyList() throws IOException {
        Path file = tempDir.resolve("broken.txt");
        Files.writeString(file, "message:orphan\n");

        assertThrows(ParseCancellationException.class, () -> new PainReader().parse(file.toString()));
    }

    @Test
    void missingFileIsAnIOExceptionNotAnEmptyResult() {
        // C: parse_file_quit_not_found() quits with "Cannot open 'pain.txt'".
        String missing = tempDir.resolve("no_such_file.txt").toString();

        assertThrows(IOException.class, () -> new PainReader().parseWithResults(missing));
        assertThrows(IOException.class, () -> new PainReader().parse(missing));
    }

    /**
     * C: {@code finish_parse_pain} scans an empty record list, leaves {@code mp_max} at 0 and
     * allocates the one blank slot, so a {@code pain.txt} with no records loads. Here that is an
     * empty list, not an error. The three texts are an empty file, a lone newline and a file of
     * comments and blank lines.
     *
     * <p>Test aFileWithNoRecordsLoadsNothingAsInC coded on 261212, commented in full on 261212.
     */
    @ParameterizedTest(name = "[{0}] loads nothing")
    @ValueSource(strings = {"", "\n", "# only a comment\n\n# and another\n"})
    void aFileWithNoRecordsLoadsNothingAsInC(String text) throws IOException {
        ParseResult<MonsterPain> result = load("no-records.txt", text);

        assertTrue(result.items().isEmpty());
        assertTrue(new PainReader().parse(tempDir.resolve("no-records.txt").toString()).isEmpty());
    }

    @Test
    void messageBeforeAnyTypeLineIsAHardError() throws IOException {
        // C: parse_pain_message returns PARSE_ERROR_MISSING_RECORD_HEADER while the private pointer
        // is still NULL, and the init code quits on any parser error.
        assertThrows(ParseCancellationException.class, () -> load("headless.txt", "message:m1\n" + entry(1, SEVEN)));

    }

    @Test
    void typeSerialsAreNotRequiredToAscendAndFileOrderIsKept() throws IOException {
        // pain.txt's header says serials "must increase", but parse_pain_type only reads a uint and
        // checks nothing, so a descending pair loads. Here the list stays in file order.
        ParseResult<MonsterPain> result =
                load("desc.txt", entry(5, SEVEN) + entry(2, SEVEN));

        assertEquals(List.of(5, 2), result.items().stream().map(MonsterPain::getPainIndex).toList());
    }

    @Test
    void repeatedTypeSerialKeepsBothRecordsInFileOrder() throws IOException {
        // C would file both into the same pain_messages slot, the earlier one in the file winning
        // (the parser list is newest-first, so the earlier record is copied last). The list here
        // keeps both; MonsterRegistry.lookupMonsterPain finds the earlier, so lookups agree with C.
        ParseResult<MonsterPain> result = load("dup.txt", entry(3, "a1", "a2", "a3", "a4", "a5", "a6", "a7")
                        + entry(3, "b1", "b2", "b3", "b4", "b5", "b6", "b7"));

        assertEquals(2, result.items().size());
        assertEquals("a1", result.items().get(0).getMessage(0));
        assertEquals("b1", result.items().get(1).getMessage(0));
    }

    @Test
    void messageTextRunsToTheEndOfTheLineColonsAndSpacesIncluded() throws IOException {
        // C declares the field "str message", and parser_parse hands a str the whole remainder of
        // the line (strtok with an empty delimiter set): colons are kept and nothing is trimmed.
        ParseResult<MonsterPain> result = load("colon.txt", entry(1, "a: b", " lead", "x:y:z", "m4", "m5", "m6", "m7"));

        MonsterPain pain = result.items().get(0);
        assertEquals("a: b", pain.getMessage(0));
        assertEquals(" lead", pain.getMessage(1));
        assertEquals("x:y:z", pain.getMessage(2));
    }

    @Test
    void messagesComeBackInTheOrderTheLinesAppear() throws IOException {
        // C fills messages[0..6] in order; level 0 is the first message: line.
        ParseResult<MonsterPain> result = load("order.txt", entry(4, "m1", "m2", "m3", "m4", "m5", "m6", "m7"));

        MonsterPain pain = result.items().get(0);
        for (int level = 0; level < 7; level++) {
            assertEquals("m" + (level + 1), pain.getMessage(level));
        }
    }

    @Test
    void indexZeroIsAcceptedAsARealRecord() throws IOException {
        // C reads the serial with parser_getuint, so 0 is legal there (it would simply land in the
        // blank slot 0 of pain_messages). Nothing here treats 0 as special.
        ParseResult<MonsterPain> result = load("zero.txt", entry(0, SEVEN));

        assertEquals(0, result.items().get(0).getPainIndex());
    }

    // ---- Known differences from C's line handling (see docs/grammar_issues.md) ----

    @Test
    void indentedDirectiveLineLoadsAsInC() throws IOException {
        // C: parser_parse skips leading isspace() before it looks for the directive, so "  type:1"
        // reads as "type:1". The INDENT rule in CommentsAndEol skips it here too.
        ParseResult<MonsterPain> result = load("indented.txt", "  " + entry(1, SEVEN));

        assertEquals(1, result.items().get(0).getPainIndex());
    }

    @Test
    void indentedCommentLineLoadsAsInC() throws IOException {
        // C: after the leading whitespace is skipped, a line starting '#' is a comment. INDENT takes
        // the blanks and COMMENT takes the rest.
        ParseResult<MonsterPain> result = load("indented-comment.txt", "  # note\n" + entry(1, SEVEN));

        assertEquals(1, result.items().get(0).getPainIndex());
    }

    // ---- The type: serial as C's uint reading (strtoul, base 0) -----------

    /**
     * C registers {@code type:} as a {@code uint} and {@code parser_parse} reads it with
     * {@code strtoul} in base 0: a leading {@code 0} is octal ({@code 010} is 8, {@code 08} stops
     * at the 8 and is 0), {@code 0x} or {@code 0X} is hexadecimal, a leading {@code +} is allowed,
     * a {@code 0x} with no hex digit after it reads the {@code 0}, and text after the digits is
     * ignored. The lexer hands the serial over as written and the assembler does the reading.
     *
     * <p>Test aSerialIsReadAsStrtoulReadsIt coded on 261112, commented in full on 261112.
     */
    @ParameterizedTest(name = "type:[{0}] is {1}")
    @CsvSource({
            "0,0", "5,5", "010,8", "08,0", "0x10,16", "0X1f,31", "0x,0", "0xg,0",
            "+5,5", "5abc,5", "'5 ',5"
    })
    void aSerialIsReadAsStrtoulReadsIt(String text, int expected) throws IOException {
        ParseResult<MonsterPain> result =
                load("serial.txt", "type:" + text + "\n" + "message:m\n".repeat(7));

        assertEquals(expected, result.items().get(0).getPainIndex());
    }

    /**
     * {@code parser_parse} refuses a {@code uint} token that starts with {@code -} (even {@code -0})
     * or in which {@code strtoul} finds no digit ({@code ff} has none in base 0, as no {@code 0x}
     * precedes it). The lexer lets these through as a serial and the assembler ends the load.
     *
     * <p>Test aSerialStrtoulRefusesEndsTheLoad coded on 261112, commented in full on 261112.
     */
    @ParameterizedTest(name = "type:[{0}] ends the load")
    @ValueSource(strings = {"-0", "-5", "ff", "abc"})
    void aSerialStrtoulRefusesEndsTheLoad(String text) {
        assertThrows(DataFileParseException.class,
                () -> load("bad-serial.txt", "type:" + text + "\n" + "message:m\n".repeat(7)));
    }

    /**
     * {@code +-5}: the sign is followed by another sign, so there is no digit for either reader.
     * C refuses it; here the lexer does, before the assembler is reached.
     *
     * <p>Test aDoubleSignedSerialIsRefusedByTheLexer coded on 261112, commented in full on 261112.
     */
    @Test
    void aDoubleSignedSerialIsRefusedByTheLexer() {
        assertThrows(ParseCancellationException.class,
                () -> load("double-sign.txt", "type:+-5\n" + "message:m\n".repeat(7)));
    }

    // ---- Record boundaries and line shapes the reader's extract step has to get right ----

    /**
     * C declares {@code type uint index}, so a {@code type:} line with nothing after the colon is
     * {@code PARSE_ERROR_MISSING_FIELD} from {@code parser_parse} and the load quits. The grammar
     * wants a serial after {@code TYPE}, so here it is a syntax error thrown from the extract step,
     * whether the empty line comes first or follows a good record.
     *
     * <p>Test aTypeLineWithNoSerialIsAHardError coded on 261212, commented in full on 261212.
     */
    @Test
    void aTypeLineWithNoSerialIsAHardError() {
        assertThrows(ParseCancellationException.class,
                () -> load("no-serial.txt", "type:\n" + "message:m\n".repeat(7)));
        assertThrows(ParseCancellationException.class,
                () -> load("no-serial-second.txt", entry(1, SEVEN) + "type:\n" + "message:m\n".repeat(7)));
    }

    /**
     * C: {@code parse_pain_type} allocates a zeroed set and nothing fills it, so a {@code type:}
     * line with no {@code message:} lines is a set of seven {@code NULL} messages, and the next
     * {@code type:} starts a new set. Here both sets are kept, in file order.
     *
     * <p>Test aTypeWithNoMessagesIsASetOfSevenNulls coded on 261212, commented in full on 261212.
     */
    @Test
    void aTypeWithNoMessagesIsASetOfSevenNulls() throws IOException {
        ParseResult<MonsterPain> result = load("bare-type.txt", "type:1\n" + entry(2, SEVEN));

        assertEquals(2, result.items().size());
        assertEquals(1, result.items().get(0).getPainIndex());
        for (int level = 0; level < 7; level++) {
            assertNull(result.items().get(0).getMessage(level), "level " + level);
        }
        assertEquals("m1", result.items().get(1).getMessage(0), "the second set is not swallowed");
    }

    /**
     * C: blank lines and {@code #} comment lines never reach {@code parse_pain_message}, so they
     * neither end a set nor take a message slot. The two messages stay in one set, at levels 0 and 1.
     *
     * <p>Test blankAndCommentLinesBetweenMessagesKeepOneSet coded on 261212, commented in full on
     * 261212.
     */
    @Test
    void blankAndCommentLinesBetweenMessagesKeepOneSet() throws IOException {
        ParseResult<MonsterPain> result =
                load("gaps.txt", "# header\n\ntype:3\nmessage:a\n\n# between\nmessage:b\n\n");

        assertEquals(1, result.items().size());
        assertEquals("a", result.items().get(0).getMessage(0));
        assertEquals("b", result.items().get(0).getMessage(1));
        assertNull(result.items().get(0).getMessage(2));
    }

    /**
     * C reads a line with {@code file_getl}, which does not need a final newline, so a last
     * {@code message:} line with none still loads and keeps its whole text.
     *
     * <p>Test aLastMessageLineWithNoNewlineLoads coded on 261212, commented in full on 261212.
     */
    @Test
    void aLastMessageLineWithNoNewlineLoads() throws IOException {
        ParseResult<MonsterPain> result =
                load("no-eol.txt", "type:1\nmessage:m1\nmessage:m2: last");

        assertEquals("m2: last", result.items().get(0).getMessage(1));
        assertNull(result.items().get(0).getMessage(2));
    }
}
