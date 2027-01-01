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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.backend.parser.grammars.uientry;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;
import uk.co.jackoftradesltd.frontend.ui.entry.antlr4.uientry.UIEntryGrammar;
import uk.co.jackoftradesltd.frontend.ui.entry.antlr4.uientry.UIEntryLexer;
import uk.co.jackoftradesltd.frontend.ui.entry.assembler.UIEntryParseRecord;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the generated {@link UIEntryGrammar} parser (paired with {@link UIEntryLexer}).
 *
 * <p>These drive the {@code file} start rule and assert on the extraction output — the declared
 * {@code record-count} (a {@code String}) and the list of {@link UIEntryParseRecord}s, each a DTO
 * carrying the record's fields verbatim. Everything the grammar emits is a raw string; enum
 * resolution, defaulting and the generic-entry expansion are the reader/assembler's job.
 *
 * <p>The {@code uiEntry} rule is {@code name} followed by every other field optional, in a fixed
 * relative order. Two field behaviours deserve a note because they are easy to get wrong:
 * <ul>
 *   <li><b>A {@code <TAG>} on the name never sets {@code parameter}.</b> The tag stays in the name, as
 *       in C, which looks the whole name up (see {@link #aNameTagStaysInTheNameAndSetsNoParameter()}).
 *       Only a {@code parameter:} line sets {@code parameter}, and without one it is {@code ""} (see
 *       {@link #minimalRecordIsJustNameAndLeavesOptionalFieldsUnset()}). A record can have both (see
 *       {@link #parameterLineAndNameTagAreCapturedIndependently()}).</li>
 *   <li><b>{@code category} appears in two slots.</b> Once before {@code parameter} and once after
 *       {@code priority}; each slot feeds its own list on the record -
 *       {@link UIEntryParseRecord#categoriesBeforePriority()} and
 *       {@link UIEntryParseRecord#categoriesAfterPriority()} - so the assembler can tell which
 *       categories had no priority in force yet from which came after one (see
 *       {@link #categoriesAreKeptSeparateByPositionRelativeToPriority()}). The second slot also takes a
 *       category in a record with no {@code priority:} line (see
 *       {@link #aCategoryAfterCombineWithNoPriorityLineGoesInTheSecondSlot()}).</li>
 * </ul>
 *
 * <p>The failure tests confirm the collect-and-report contract: the parser does not stop on the first
 * syntax error but recovers and keeps going, so {@link ParseErrors} accumulates every error and
 * {@link ParseErrors#throwIfAny()} reports them together — see
 * {@link #twoMalformedRecordsBothReportedThenThrownTogether()}.
 *
 * <p>Class UIEntryGrammarTest coded before 261104, updated on 261104 once the {@code record-count:} header was removed
 * and on 270101 for the name tag, repeated and unchecked priorities and the fixed line order.
 *
 * @author Rowan Crowther
 */
class UIEntryGrammarTest {

    /**
     * A lightweight error listener that records each syntax error as {@code line:pos msg}, so a test
     * can assert on the count and the offending positions without pulling in the logging machinery.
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
     * Build a parser over {@code src} wired to a local {@link Errors} listener on both lexer and
     * parser (the defaults, which print to stderr and throw, are removed).
     */
    private UIEntryGrammar parser(String src, Errors errors) {
        UIEntryLexer lexer = new UIEntryLexer(CharStreams.fromString(src));
        UIEntryGrammar parser = new UIEntryGrammar(new CommonTokenStream(lexer));
        lexer.removeErrorListeners();
        parser.removeErrorListeners();
        lexer.addErrorListener(errors);
        parser.addErrorListener(errors);
        return parser;
    }

    // ---------------------------------------------------------------------------------------------
    // Passes
    // ---------------------------------------------------------------------------------------------

    @Test
    void fullRecordKeepsEveryFieldVerbatimAndCapturesTheLineNumber() {
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx = parser(
                "name:foo\ntemplate:tmpl\nlabel:Acid\nlabel5:Acidx\nlabel2:Ac\n"
                        + "category:CHAR_SCREEN1\nparameter:element\nrenderer:some_renderer\n"
                        + "combine:RESIST_0\npriority:negative_index\ncategory:EQUIPCMP_SCREEN\n"
                        + "flags:TIMED_AS_AUX\ndesc:hello world\n",
                errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(1, ctx.entries.size());
        UIEntryParseRecord rec = ctx.entries.get(0);
        assertEquals("foo", rec.name());
        assertEquals("tmpl", rec.template());
        assertEquals("Acid", rec.label());
        assertEquals("Acidx", rec.label5());
        assertEquals("Ac", rec.label2());
        assertEquals("element", rec.parameter());
        assertEquals("some_renderer", rec.renderer());
        assertEquals("RESIST_0", rec.combine());
        assertEquals("negative_index", rec.priority());
        // CHAR_SCREEN1 sits before parameter:, EQUIPCMP_SCREEN after priority: - the two slots.
        assertEquals(List.of("CHAR_SCREEN1"), rec.categoriesBeforePriority());
        assertEquals(List.of("EQUIPCMP_SCREEN"), rec.categoriesAfterPriority());
        assertEquals(List.of("TIMED_AS_AUX"), rec.flags());
        assertEquals("hello world", rec.desc());
        // name: is the first line of the source.
        assertEquals(1, rec.line());
    }

    @Test
    void minimalRecordIsJustNameAndLeavesOptionalFieldsUnset() {
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx =
                parser("name:bar\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(1, ctx.entries.size());
        UIEntryParseRecord rec = ctx.entries.get(0);
        assertEquals("bar", rec.name());
        // With no parameter: line, parameter keeps its "" default.
        assertEquals("", rec.parameter());
        // The optional single-valued fields default to the empty string, the list fields to empty lists.
        assertEquals("", rec.template());
        assertEquals("", rec.label());
        assertEquals("", rec.label5());
        assertEquals("", rec.label2());
        assertEquals("", rec.renderer());
        assertEquals("", rec.combine());
        assertEquals("", rec.priority());
        assertEquals("", rec.desc());
        assertTrue(rec.categoriesBeforePriority().isEmpty());
        assertTrue(rec.categoriesAfterPriority().isEmpty());
        assertTrue(rec.flags().isEmpty());
    }

    @Test
    void aNameTagStaysInTheNameAndSetsNoParameter() {
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx =
                parser("name:resist_ui_compact_0<STR>\nlabel:Str\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        UIEntryParseRecord rec = ctx.entries.get(0);
        // The <STR> tag stays in the name: the name keeps the full tagged form so that
        // bindui look-ups by "name<TAG>" still match. With no parameter: line, parameter stays empty.
        assertEquals("resist_ui_compact_0<STR>", rec.name());
        assertEquals("", rec.parameter());
        assertEquals("Str", rec.label());
    }

    @Test
    void parameterLineAndNameTagAreCapturedIndependently() {
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx =
                parser("name:foo<ACID>\nparameter:element\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        UIEntryParseRecord rec = ctx.entries.get(0);
        // The name keeps its <ACID> tag and parameter holds the text of the parameter: line.
        assertEquals("foo<ACID>", rec.name());
        assertEquals("element", rec.parameter());
    }

    @Test
    void categoriesAreKeptSeparateByPositionRelativeToPriority() {
        // A category before parameter: has no priority in force yet when it's inserted; a category
        // after priority: does. The grammar keeps the two slots on separate record fields rather than
        // merging them, so the assembler can tell which is which.
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx = parser(
                "name:foo\ncategory:CHAR_SCREEN1\nparameter:element\n"
                        + "priority:index\ncategory:EQUIPCMP_SCREEN\n",
                errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(List.of("CHAR_SCREEN1"), ctx.entries.get(0).categoriesBeforePriority());
        assertEquals(List.of("EQUIPCMP_SCREEN"), ctx.entries.get(0).categoriesAfterPriority());
    }

    @Test
    void flagListWithDigitBearingNamesIsKeptVerbatim() {
        // The grammar does not validate flag enums; it keeps each raw symbolic name, digits and all,
        // and a '|'-separated list is collected in order (here including the digit-tail RAND_50).
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx = parser(
                "name:foo\nflags:RAND_50 | TIMED_AS_AUX\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(List.of("RAND_50", "TIMED_AS_AUX"), ctx.entries.get(0).flags());
    }

    /**
     * Parses one {@code flags:} value inside a record, either mid-file (followed by a {@code desc:}
     * line) or as the last line of the file with no final newline, and returns the record's flags.
     * Fails the calling test if the parse reports any error.
     *
     * <p>Function flagsOf coded on 261120, commented in full on 261120.
     *
     * @param value     the text after {@code flags:}
     * @param lastLine  {@code true} to end the file straight after the value, with no newline
     * @return the flags the grammar collected, in file order
     */
    private List<String> flagsOf(String value, boolean lastLine) {
        Errors errors = new Errors();
        String src = "name:foo\nflags:" + value + (lastLine ? "" : "\ndesc:x\n");
        UIEntryGrammar.FileContext ctx = parser(src, errors).file();

        assertTrue(errors.messages.isEmpty(),
                () -> "flags:[" + value + "] lastLine=" + lastLine + " unexpected errors: " + errors.messages);
        assertEquals(1, ctx.entries.size());
        if (!lastLine) {
            assertEquals("x", ctx.entries.get(0).desc(), "the line after flags: must still be read");
        }
        return ctx.entries.get(0).flags();
    }

    /**
     * Any run of blanks and bars between two names separates them, as C's {@code parse_entry_flags}
     * in {@code ui-entry.c} does with {@code strtok(flags, " |")}. {@code A | | B} arrives as two
     * {@code FLAG_OR} tokens in a row, so it also checks the {@code (FLAG_OR FLAG?)*} loop.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesFlagsAsInC coded on 261120, commented in full on 261120.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsAsInC() {
        for (String sep : List.of(" ", "    ", "|", " |", "| ", " | ", "  |  ", "||", " | | ", "| |", " |  | ")) {
            assertEquals(List.of("TIMED_AS_AUX", "RAND_50"),
                    flagsOf("TIMED_AS_AUX" + sep + "RAND_50", false), () -> "separator [" + sep + "]");
        }
    }

    /**
     * A blank or bar, or a run of them, before the first name or after the last is skipped, as
     * {@code strtok} skips leading and trailing delimiters in C.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnFlagsLoadsAsInC coded on 261120, commented in full on 261120.
     */
    @Test
    void aLeadingOrTrailingDelimiterOnFlagsLoadsAsInC() {
        for (String value : List.of(" TIMED_AS_AUX", "|TIMED_AS_AUX", "| TIMED_AS_AUX", "||TIMED_AS_AUX",
                " | | TIMED_AS_AUX", "TIMED_AS_AUX|", "TIMED_AS_AUX ", "TIMED_AS_AUX | ")) {
            assertEquals(List.of("TIMED_AS_AUX"), flagsOf(value, false), () -> "flags:[" + value + "]");
        }
    }

    /**
     * A bare {@code flags:}, a blank-only value and a delimiter-only value all load with no flag.
     * C registers the directive as {@code flags ?str flags}: a bare line has no value and
     * {@code parse_entry_flags} returns at its {@code parser_hasval} check, and for a blank or
     * delimiter-only value {@code strtok} finds no name, so nothing is set and the load goes on.
     *
     * <p>Function aBareBlankOrDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC coded on 261120, commented in
     * full on 261120.
     */
    @Test
    void aBareBlankOrDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC() {
        for (String value : List.of("", " ", "  ", "|", "||", " | |", "|  |")) {
            assertEquals(List.of(), flagsOf(value, false), () -> "flags:[" + value + "]");
        }
    }

    /**
     * A {@code flags:} line that ends the file with no final newline loads, in every shape, as C's
     * {@code file_getl} hands an unterminated last line to the parser.
     *
     * <p>Function aFlagsLineWithNoFinalNewlineLoadsAsInC coded on 261120, commented in full on 261120.
     */
    @Test
    void aFlagsLineWithNoFinalNewlineLoadsAsInC() {
        assertEquals(List.of("TIMED_AS_AUX"), flagsOf("TIMED_AS_AUX", true));
        assertEquals(List.of("TIMED_AS_AUX", "RAND_50"), flagsOf("TIMED_AS_AUX RAND_50", true));
        assertEquals(List.of("TIMED_AS_AUX", "RAND_50"), flagsOf("TIMED_AS_AUX | | RAND_50", true));
        assertEquals(List.of("TIMED_AS_AUX"), flagsOf("| TIMED_AS_AUX |", true));
        assertEquals(List.of(), flagsOf("", true));
        assertEquals(List.of(), flagsOf(" ", true));
        assertEquals(List.of(), flagsOf(" | |", true));
    }

    /**
     * {@code combine:} shares {@code FLAG_MODE} with {@code flags:} but is a single value in C
     * ({@code combine str combine}, looked up whole by {@code ui_entry_combiner_lookup}), so the wider
     * separator must not turn it into a list. Two names, with a bar or a blank between them, are refused.
     *
     * <p>Function combineStillTakesOneValueThoughItSharesTheFlagMode coded on 261120, commented in full
     * on 261120.
     */
    @Test
    void combineStillTakesOneValueThoughItSharesTheFlagMode() {
        for (String value : List.of("ADD|RESIST_0", "ADD RESIST_0", "ADD | RESIST_0")) {
            Errors errors = new Errors();
            parser("name:foo\ncombine:" + value + "\n", errors).file();
            assertFalse(errors.messages.isEmpty(), () -> "combine:[" + value + "] must not parse");
        }
    }

    @Test
    void repeatedDescLinesAreConcatenatedInOrder() {
        // Each desc: STRING captures from just after the colon to end of line; the rule appends them
        // with no separator, so the leading space on the continuation line is preserved verbatim.
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx =
                parser("name:foo\ndesc:one\ndesc: two\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals("one two", ctx.entries.get(0).desc());
    }

    @Test
    void integerPriorityIsKeptAsAVerbatimString() {
        // priority: is free text to the grammar (index/negative_index/number are only distinguished
        // later, in the assembler); a numeric priority survives as its raw string.
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx =
                parser("name:foo\npriority:5\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals("5", ctx.entries.get(0).priority());
    }

    /**
     * C's {@code parse_entry_priority} ({@code ui-entry.c}) overwrites the value each time, so the last
     * of several {@code priority:} lines in a row is the one that counts. With no category before them
     * it is the entry's default priority; with one, it is that category's.
     *
     * <p>Function theLastOfSeveralPriorityLinesInARowWinsAsInC coded on 270101, commented in full on
     * 270101.
     */
    @Test
    void theLastOfSeveralPriorityLinesInARowWinsAsInC() {
        for (String before : List.of("", "category:CHAR_SCREEN1\n")) {
            Errors errors = new Errors();
            UIEntryGrammar.FileContext ctx =
                    parser("name:foo\n" + before + "priority:1\npriority:2\n", errors).file();

            assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
            assertEquals("2", ctx.entries.get(0).priority());
        }
    }

    /**
     * C's {@code parse_entry_priority} ({@code ui-entry.c}) returns {@code PARSE_ERROR_NOT_NUMBER} for
     * each of these values as it reads the line, so the load stops there whatever follows. Rule
     * {@code uiEntry} keeps only the last {@code priority:} line, so a bad one above it is dropped
     * without a word, and only a bad last line reaches the assembler. Parked 270101, see
     * {@code docs/Parked.md}.
     *
     * <p>Function aBadEarlierPriorityLineIsDroppedHereWhereCRefusesIt coded on 270101, commented in full
     * on 270101.
     */
    @Test
    void aBadEarlierPriorityLineIsDroppedHereWhereCRefusesIt() {
        for (String bad : List.of("abc", "5x", "5 ", "INDEX", "-")) {
            Errors errors = new Errors();
            UIEntryGrammar.FileContext ctx =
                    parser("name:foo\npriority:" + bad + "\npriority:5\n", errors).file();

            assertTrue(errors.messages.isEmpty(), () -> bad + ": " + errors.messages);
            assertEquals("5", ctx.entries.get(0).priority(), bad);

            ctx = parser("name:foo\npriority:5\npriority:" + bad + "\n", errors).file();
            assertTrue(errors.messages.isEmpty(), () -> bad + ": " + errors.messages);
            assertEquals(bad, ctx.entries.get(0).priority());
        }
    }

    /**
     * The second category slot follows {@code parameter:}, {@code renderer:}, {@code combine:} and
     * {@code priority:}, so a category after any of them lands there even when the record has no
     * {@code priority:} line.
     *
     * <p>Function aCategoryAfterCombineWithNoPriorityLineGoesInTheSecondSlot coded on 270101, commented
     * in full on 270101.
     */
    @Test
    void aCategoryAfterCombineWithNoPriorityLineGoesInTheSecondSlot() {
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx =
                parser("name:foo\ncombine:ADD\ncategory:CHAR_SCREEN1\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        UIEntryParseRecord rec = ctx.entries.get(0);
        assertEquals("", rec.priority());
        assertEquals(List.of(), rec.categoriesBeforePriority());
        assertEquals(List.of("CHAR_SCREEN1"), rec.categoriesAfterPriority());
    }

    /**
     * An empty file parses to no entries, as C's {@code parse_file} returns 0 for one.
     *
     * <p>Function anEmptyFileParsesToNoEntries coded on 261227, commented in full on 261227. It
     * replaces fileWithNoEntriesIsAParseError, which expected the old one-or-more file rule.
     */
    @Test
    void anEmptyFileParsesToNoEntries() {
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx = parser("", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertTrue(ctx.entries.isEmpty());
    }

    // ---------------------------------------------------------------------------------------------
    // Failures
    // ---------------------------------------------------------------------------------------------

    /**
     * C registers the directive as {@code name str name} ({@code init_parse_ui_entry} in
     * {@code ui-entry.c}), so it takes any text as a name. Here it is lower-case letters, digits and
     * underscores. Parked 270101, see {@code docs/Parked.md}.
     *
     * <p>Function anUpperCaseNameIsASyntaxErrorHereWhereCTakesAnyText coded before 270101, renamed from
     * uppercaseNameValueIsAParseError and commented in full on 270101.
     */
    @Test
    void anUpperCaseNameIsASyntaxErrorHereWhereCTakesAnyText() {
        // An all-caps value lexes as PARAMETER_VALUE, so it cannot satisfy `NAME LCASE`.
        Errors errors = new Errors();
        parser("name:FOO\n", errors).file();

        assertFalse(errors.messages.isEmpty(), "an upper-case name: value must not parse");
        assertTrue(errors.messages.stream().anyMatch(m -> m.contains("LCASE")),
                () -> "expected an LCASE mismatch, got: " + errors.messages);
    }

    @Test
    void unterminatedNameTagIsAParseError() {
        // The tag rule is `LTHAN PARAMETER_VALUE GTHAN`; dropping the closing '>' leaves the tag open.
        Errors errors = new Errors();
        parser("name:foo<ACID\n", errors).file();

        assertFalse(errors.messages.isEmpty(), "an unterminated <TAG> must not parse");
        assertTrue(errors.messages.stream().anyMatch(m -> m.contains("'>'")),
                () -> "expected a missing '>' error, got: " + errors.messages);
    }

    /**
     * Accepted deviation 261102: C's {@code init_parse_ui_entry} registers {@code label1} to
     * {@code label10}, where the grammar has only {@code label}, {@code label5} and {@code label2}.
     *
     * <p>Function aLabelNumberOtherThanTwoOrFiveIsASyntaxErrorHereWhereCReadsOneToTen coded on 270101,
     * commented in full on 270101.
     */
    @Test
    void aLabelNumberOtherThanTwoOrFiveIsASyntaxErrorHereWhereCReadsOneToTen() {
        for (int number : List.of(1, 3, 4, 6, 7, 8, 9, 10)) {
            Errors errors = new Errors();
            parser("name:foo\nlabel" + number + ":A\n", errors).file();

            assertFalse(errors.messages.isEmpty(), "label" + number + ": must not parse");
        }
        for (int number : List.of(2, 5)) {
            Errors errors = new Errors();
            parser("name:foo\nlabel" + number + ":A\n", errors).file();

            assertTrue(errors.messages.isEmpty(), () -> "label" + number + ": " + errors.messages);
        }
    }

    /**
     * C's parser takes the directives after {@code name:} in any order and lets each repeat
     * ({@code init_parse_ui_entry} in {@code ui-entry.c} registers them with no order between them).
     * Rule {@code uiEntry} fixes the order, so each of these records is a syntax error at its last line.
     * Parked 270101, see {@code docs/Parked.md}.
     *
     * <p>Function aLineOutOfOrderIsASyntaxErrorHereWhereCTakesAnyOrder coded on 270101, commented in
     * full on 270101.
     */
    @Test
    void aLineOutOfOrderIsASyntaxErrorHereWhereCTakesAnyOrder() {
        for (String lines : List.of(
                "renderer:some_renderer\ntemplate:tmpl\n",
                "combine:ADD\nrenderer:some_renderer\n",
                "label2:Ac\nlabel5:Acidx\n",
                "combine:ADD\ncombine:FIRST\n",
                "priority:1\ncategory:CHAR_SCREEN1\npriority:2\n")) {
            Errors errors = new Errors();
            parser("name:foo\n" + lines, errors).file();

            int lastLine = 1 + (int) lines.lines().count();
            assertEquals(1, errors.messages.size(), () -> lines + errors.messages);
            assertTrue(errors.messages.getFirst().startsWith(lastLine + ":0 "), () -> lines + errors.messages);
        }
    }

    @Test
    void twoMalformedRecordsBothReportedThenThrownTogether() {
        // The heart of the collect-and-report contract: two independent bad records in one file each
        // produce their own syntax error, the parser recovers between them, and ParseErrors holds both
        // so throwIfAny() reports them one after the other before raising a single cancellation.
        UIEntryLexer lexer = new UIEntryLexer(CharStreams.fromString(
                "name:FOO\nname:BAR\n"));
        UIEntryGrammar parser = new UIEntryGrammar(new CommonTokenStream(lexer));
        ParseErrors errorCatcher = ParseErrors.install(lexer, parser, "two-faults");

        parser.file();

        assertTrue(errorCatcher.hasErrors());
        List<String> collected = errorCatcher.getErrors();
        assertEquals(2, collected.size(), () -> "expected exactly two collected errors, got: " + collected);
        // Two distinct failures, one per bad record, on consecutive source lines (1 and 2).
        assertTrue(collected.get(0).contains("line 1"), () -> collected.toString());
        assertTrue(collected.get(1).contains("line 2"), () -> collected.toString());
        // Only after both are collected does throwIfAny raise - and it raises once, for the pair.
        assertThrows(ParseCancellationException.class, errorCatcher::throwIfAny);
    }

    /**
     * Two records are collected in file order across a skipped comment, each carrying the line of
     * its {@code name:}.
     *
     * <p>Function multipleRecordsAreCollectedAcrossSkippedComments coded on 261104, commented in full
     * on 261104. It replaces recordCountIsCapturedAndMultipleRecordsAreCollectedAcrossSkippedComments,
     * whose {@code record-count:} half went with the header.
     */
    @Test
    void multipleRecordsAreCollectedAcrossSkippedComments() {
        Errors errors = new Errors();
        UIEntryGrammar.FileContext ctx = parser("name:a\n# a comment line\nname:b\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(2, ctx.entries.size());
        assertEquals("a", ctx.entries.get(0).name());
        assertEquals("b", ctx.entries.get(1).name());
        // First name: on line 1; the comment on line 2 is skipped but still counted, so b is line 3.
        assertEquals(1, ctx.entries.get(0).line());
        assertEquals(3, ctx.entries.get(1).line());
    }
}
