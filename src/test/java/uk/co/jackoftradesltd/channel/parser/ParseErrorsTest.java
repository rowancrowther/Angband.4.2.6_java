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

package uk.co.jackoftradesltd.channel.parser;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;

import uk.co.jackoftradesltd.backend.parser.grammars.activations.ActivationsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.activations.ActivationsLexer;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ParseErrors}, the shared collect-and-report error listener.
 *
 * <p>Expected values come from {@code datafile.c}, functions {@code parse_file()},
 * {@code run_parser()} and {@code print_error()}: an error names the file and a line counted
 * from 1, and any error makes the load fail. The deliberate differences (all errors kept, not
 * just the first; ANTLR's character offset in place of C's field number) are pinned here so a
 * change to them is noticed.
 *
 * <p>Two groups of behaviour are exercised:
 * <ul>
 *   <li>the collector itself — {@code syntaxError}, {@code hasErrors}, {@code getErrors},
 *       {@code throwIfAny} — driven directly, without parsing;</li>
 *   <li>the {@code syntaxError} hook, driven by actually parsing valid and malformed
 *       sources through the Activations grammar with the collector installed, to prove
 *       it accumulates parser errors rather than throwing on the first one.</li>
 * </ul>
 *
 * <p>Class ParseErrorsTest coded before 261104, extended on 261104 for the port pass, and on 261228
 * moved here from {@code backend/parser}, rewritten for the removal of the {@code add} methods and
 * extended for what {@code throwIfAny} logs, for a lexer error and for the counting of comment
 * lines.
 *
 * @author Rowan Crowther
 */
class ParseErrorsTest {

    /**
     * Builds a {@link ParseErrors} attached to a fresh Activations lexer/parser over an empty
     * source, without running the parser. Used for the tests that drive the collector directly.
     *
     * <p>Function freshCollector coded before 261104, commented in full on 261228.
     *
     * @param filename the source name to give the collector
     * @return the installed, empty collector
     */
    private static ParseErrors freshCollector(String filename) {
        ActivationsLexer lexer = new ActivationsLexer(CharStreams.fromString(""));
        ActivationsGrammar parser = new ActivationsGrammar(new CommonTokenStream(lexer));
        return ParseErrors.install(lexer, parser, filename);
    }

    /**
     * Installs a collector, runs the parser over {@code src}, and returns the collector
     * so its accumulated errors can be inspected. The default error strategy is left in
     * place, so the parser recovers and reports rather than throwing.
     *
     * <p>Function parse coded before 261104, commented in full on 261228.
     *
     * @param src      the text to parse
     * @param filename the source name to give the collector
     * @return the collector, holding whatever the parse reported
     */
    private static ParseErrors parse(String src, String filename) {
        ActivationsLexer lexer = new ActivationsLexer(CharStreams.fromString(src));
        ActivationsGrammar parser = new ActivationsGrammar(new CommonTokenStream(lexer));
        ParseErrors errors = ParseErrors.install(lexer, parser, filename);
        parser.file();
        return errors;
    }

    /**
     * Reports one error to {@code errors} the way ANTLR does, leaving out the arguments the
     * collector doesn't read.
     *
     * <p>Function report coded on 261228, commented in full on 261228.
     *
     * @param errors the collector to report to
     * @param line   the line, counting from 1
     * @param offset the character offset within the line, counting from 0
     * @param msg    the error message
     */
    private static void report(ParseErrors errors, int line, int offset, String msg) {
        errors.syntaxError(null, null, line, offset, msg, null);
    }

    @Test
    void freshCollectorHasNoErrors() {
        ParseErrors errors = freshCollector("test.txt");

        assertFalse(errors.hasErrors());
        assertTrue(errors.getErrors().isEmpty());
    }

    @Test
    void throwIfAnyDoesNotThrowWhenEmpty() {
        ParseErrors errors = freshCollector("test.txt");

        assertDoesNotThrow(errors::throwIfAny);
    }

    @Test
    void throwIfAnyThrowsWhenErrorsPresent() {
        ParseErrors errors = freshCollector("test.txt");
        report(errors, 1, 0, "boom");

        assertThrows(ParseCancellationException.class, errors::throwIfAny);
    }

    @Test
    void cleanParseCollectsNothing() {
        // A well-formed record, so the parse reports nothing.
        String src = "name:CURE_POISON\naim:0\nlevel:5\npower:1\neffect:CURE:POISONED\ndesc:neutralizes poison\n";

        ParseErrors errors = parse(src, "clean.txt");

        assertFalse(errors.hasErrors(), () -> errors.getErrors().toString());
    }

    @Test
    void malformedParseCollectsAtLeastOneError() {
        // A record must begin with "name:"; starting with "power:" is a syntax error the
        // collector accumulates.
        ParseErrors errors = parse("power:5\n", "malformed.txt");

        assertTrue(errors.hasErrors());
    }

    @Test
    void getErrorsReturnsAnUnmodifiableView() {
        ParseErrors errors = freshCollector("test.txt");
        report(errors, 1, 0, "boom");

        List<String> view = errors.getErrors();

        assertThrows(UnsupportedOperationException.class, () -> view.add("nope"));
    }

    @Test
    void installMakesTheCollectorTheOnlyListenerOnLexerAndParser() {
        // C has one reporting path per file; ANTLR's ConsoleErrorListener must be gone.
        ActivationsLexer lexer = new ActivationsLexer(CharStreams.fromString(""));
        ActivationsGrammar parser = new ActivationsGrammar(new CommonTokenStream(lexer));

        ParseErrors errors = ParseErrors.install(lexer, parser, "test.txt");

        assertEquals(List.of(errors), parser.getErrorListeners());
        assertEquals(List.of(errors), lexer.getErrorListeners());
    }

    @Test
    void syntaxErrorFormatsFileLineAndOffset() {
        ParseErrors errors = freshCollector("f.txt");

        report(errors, 7, 3, "bad token");

        assertEquals(List.of("file: f.txt line 7:3 bad token"), errors.getErrors());
        assertTrue(errors.hasErrors());
    }

    @Test
    void errorsAreKeptInTheOrderReported() {
        // Reported out of line order, so a list sorted by line would fail here.
        ParseErrors errors = freshCollector("o.txt");

        report(errors, 3, 0, "first");
        report(errors, 1, 0, "second");
        report(errors, 2, 0, "third");

        assertEquals(List.of("file: o.txt line 3:0 first", "file: o.txt line 1:0 second",
                "file: o.txt line 2:0 third"), errors.getErrors());
    }

    @Test
    void malformedParseReportsTheLineCountedFromOne() {
        // C's parse_file counts lines from 1, so the bad line after a blank one is line 2.
        ParseErrors errors = parse("\npower:5\n", "malformed.txt");

        String first = errors.getErrors().get(0);
        assertTrue(first.startsWith("file: malformed.txt line 2:"), first);
    }

    @Test
    void parseKeepsGoingPastTheFirstError() {
        // C stops at the first bad line; this collector deliberately keeps them all.
        String src = "name:A\naim:x\nlevel:5\nname:B\naim:y\nlevel:5\n";

        ParseErrors errors = parse(src, "two.txt");

        assertTrue(errors.getErrors().size() >= 2, () -> errors.getErrors().toString());
    }

    @Test
    void throwIfAnyUsesTheFixedMessageAndThrowsAgainOnSecondCall() {
        ParseErrors errors = freshCollector("test.txt");
        report(errors, 1, 0, "boom");

        ParseCancellationException ex =
                assertThrows(ParseCancellationException.class, errors::throwIfAny);
        assertEquals("Errors occurred during parsing, check Error logfile for details.",
                ex.getMessage());
        // The list is not cleared, so a repeat call is still fatal.
        assertThrows(ParseCancellationException.class, errors::throwIfAny);
        assertEquals(1, errors.getErrors().size());
    }

    @Test
    void throwIfAnyThrowsAfterAMalformedParse() {
        ParseErrors errors = parse("power:5\n", "malformed.txt");

        assertThrows(ParseCancellationException.class, errors::throwIfAny);
    }

    @Test
    void getErrorsIsALiveView() {
        ParseErrors errors = freshCollector("test.txt");
        List<String> view = errors.getErrors();

        report(errors, 1, 0, "later");

        assertEquals(1, view.size());
    }

    /**
     * Keeps the events the {@link ParseErrors} logger is sent.
     *
     * <p>Class Recorder coded on 261228, commented in full on 261228.
     */
    private static final class Recorder extends AbstractAppender {
        /**
         * The events seen so far, oldest first.
         *
         * <p>Field events coded on 261228, commented in full on 261228.
         */
        private final List<LogEvent> events = new ArrayList<>();

        /**
         * Builds a recorder that is not attached to any logger yet.
         *
         * <p>Constructor Recorder coded on 261228, commented in full on 261228.
         */
        private Recorder() {
            super("ParseErrorsTest-recorder", null, null, true, Property.EMPTY_ARRAY);
        }

        /**
         * Keeps a copy of the event, because log4j may reuse the one it passes in.
         *
         * <p>Function append coded on 261228, commented in full on 261228.
         *
         * @param event the event the logger was sent
         */
        @Override
        public void append(LogEvent event) {
            events.add(event.toImmutable());
        }
    }

    @Test
    void throwIfAnyLogsEveryErrorInOrderAtErrorLevel() {
        // C: print_error() (datafile.c) shows the one error it stops at. Every collected error is
        // logged here, because the exception's fixed message names none of them.
        ParseErrors errors = freshCollector("log.txt");
        report(errors, 3, 0, "first");
        report(errors, 1, 4, "second");
        Logger target = (Logger) LogManager.getLogger(ParseErrors.class);
        Recorder recorder = new Recorder();
        recorder.start();
        target.addAppender(recorder);

        try {
            assertThrows(ParseCancellationException.class, errors::throwIfAny);
        } finally {
            target.removeAppender(recorder);
            recorder.stop();
        }

        assertEquals(List.of("file: log.txt line 3:0 first", "file: log.txt line 1:4 second"),
                recorder.events.stream().map(e -> e.getMessage().getFormattedMessage()).toList());
        assertTrue(recorder.events.stream().allMatch(e -> e.getLevel() == Level.ERROR));
    }

    @Test
    void lexerErrorsAreCollectedAlongWithParserErrors() {
        // C: parser_parse() (parser.c) refuses an unknown directive, so text that no token rule
        // matches must be collected too, not only what the grammar rejects.
        ParseErrors errors = parse("@\n", "lexer.txt");

        String first = errors.getErrors().get(0);
        assertTrue(first.startsWith("file: lexer.txt line 1:0 token recognition error"), first);
        assertThrows(ParseCancellationException.class, errors::throwIfAny);
    }

    @Test
    void commentAndBlankLinesAreCountedInTheLineNumber() {
        // C: parser_parse() adds to lineno before it skips a comment or an empty line.
        ParseErrors errors = parse("# comment\n\npower:5\n", "malformed.txt");

        String first = errors.getErrors().get(0);
        assertTrue(first.startsWith("file: malformed.txt line 3:"), first);
    }
}
