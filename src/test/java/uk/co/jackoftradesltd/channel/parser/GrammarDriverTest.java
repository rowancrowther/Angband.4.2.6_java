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

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import uk.co.jackoftradesltd.backend.parser.grammars.activations.ActivationsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.activations.ActivationsLexer;
import uk.co.jackoftradesltd.backend.parser.grammars.hint.HintGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.hint.HintLexer;
import uk.co.jackoftradesltd.backend.parser.hint.HintParseRecord;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link GrammarDriver#run}.
 *
 * <p>{@code run} has no single C original; it stands in for the parse-then-finish sequence of
 * {@code run_parser()} ({@code datafile.c}), which quits on the first error. The tests pin the
 * one rule that follows from that: every failure leaves {@code run} as an exception, and a
 * {@link ParseResult} is only built for a clean file. The records function and the assembler are
 * test doubles in all but the long-line and encoding tests, so the tests are about the driver's plumbing
 * rather than any one grammar:
 * <ul>
 *   <li>a clean run hands the parsed records to the assembler and wraps its list;</li>
 *   <li>the assembler runs once, with the file name, even when there are no records;</li>
 *   <li>a grammar error makes {@code run} call {@link ParseErrors#throwIfAny()} and throw a
 *       {@link ParseCancellationException}, and the assembler never runs;</li>
 *   <li>a {@link DataFileParseException} from the assembler propagates unchanged;</li>
 *   <li>a missing file is an {@link IOException}, and neither callback runs;</li>
 *   <li>a line longer than C's read buffer is read whole, an accepted deviation. This one runs the
 *       hint grammar, because the file's content has to be read;</li>
 *   <li>a file is read as UTF-8, and a byte that is not valid UTF-8 becomes {@code U+FFFD}, an accepted
 *       deviation. These two run the hint grammar as well;</li>
 *   <li>an unloaded registry's exception propagates unchanged and is not logged here;</li>
 *   <li>an unreadable file is logged under the caller's logger, and a syntax error is logged with
 *       the file name and line.</li>
 * </ul>
 *
 * @author Rowan Crowther
 *
 * <p>Class GrammarDriverTest coded on 260915, commented in full on 260915, rewritten on 261104
 * for the removal of the soft-error path and of {@code checkRecordCount}, updated on 261227 for the
 * single assembler call, for the long line, and for the plain function that replaced the
 * {@code Extractor} interface, and on 261228 for what is logged, for the encoding and for the unloaded
 * registry.
 */
class GrammarDriverTest {

    private static final Logger logger = LogManager.getLogger();

    @TempDir
    Path tempDir;

    /**
     * Writes a throwaway file for {@code run} to open, for the tests whose test-double records
     * function never runs the parser: the file only has to exist.
     *
     * <p>Function anyFile coded on 261104, commented in full on 261104.
     *
     * @return the path of the written file
     * @throws IOException if the temp file cannot be written
     */
    private String anyFile() throws IOException {
        Path file = tempDir.resolve("any.txt");
        Files.writeString(file, "");
        return file.toString();
    }

    @Test
    void aCleanRunWrapsTheAssemblersListInFileOrder() throws IOException {
        Function<ActivationsGrammar, List<String>> toRecords = parser -> List.of("first", "second");
        Assembler<String, List<String>> assembler = (records, filename) ->
                records.stream().map(String::toUpperCase).toList();

        ParseResult<String> result = GrammarDriver.run(anyFile(), ActivationsLexer::new,
                ActivationsGrammar::new, toRecords, assembler, logger);

        assertEquals(List.of("FIRST", "SECOND"), result.items());
    }

    @Test
    void aGrammarErrorPropagatesAndTheAssemblerNeverRuns() throws IOException {
        // C: run_parser() quits on the first parser error, before finish_parse_* is called.
        // toRecords returns normally, so the throw can only come from run's own throwIfAny() call.
        Function<ActivationsGrammar, List<String>> toRecords = parser -> {
            parser.file();
            return List.of("discarded");
        };
        Assembler<String, List<String>> assembler = (records, filename) -> {
            fail("assembler should not run after a grammar error");
            return List.of();
        };
        Path bad = tempDir.resolve("bad.txt");
        Files.writeString(bad, "this is not a directive\n");
        String file = bad.toString();

        assertThrows(ParseCancellationException.class, () -> GrammarDriver.run(file,
                ActivationsLexer::new, ActivationsGrammar::new, toRecords, assembler, logger));
    }

    @Test
    void anAssemblerErrorPropagatesUnchanged() throws IOException {
        // C: a non-zero finish_parse_* return makes run_parser() quit; here the assembler throws.
        DataFileParseException thrown = new DataFileParseException("refused");
        Function<ActivationsGrammar, List<String>> toRecords = parser -> List.of("x");
        Assembler<String, List<String>> assembler = (records, filename) -> {
            throw thrown;
        };
        String file = anyFile();

        DataFileParseException caught = assertThrows(DataFileParseException.class, () -> GrammarDriver.run(file,
                ActivationsLexer::new, ActivationsGrammar::new, toRecords, assembler, logger));
        assertSame(thrown, caught);
    }

    @Test
    void theAssemblerRunsOnceWithTheParsedRecordsAndTheFileName() throws IOException {
        // C: run_parser() calls finish once, after the whole file has parsed.
        List<String> extracted = List.of("second", "first", "second");
        List<List<String>> calls = new ArrayList<>();
        List<String> names = new ArrayList<>();
        Function<ActivationsGrammar, List<String>> toRecords = parser -> extracted;
        Assembler<String, List<String>> assembler = (records, filename) -> {
            calls.add(records);
            names.add(filename);
            return records;
        };
        String file = anyFile();

        GrammarDriver.run(file, ActivationsLexer::new, ActivationsGrammar::new, toRecords, assembler, logger);

        assertEquals(List.of(extracted), calls);
        assertEquals(List.of(file), names);
    }

    @Test
    void aFileWithNoRecordsStillReachesTheAssembler() throws IOException {
        // C: run_parser() calls finish whenever run returns 0, however many records there were.
        List<List<Object>> calls = new ArrayList<>();
        Function<ActivationsGrammar, List<Object>> toRecords = parser -> List.of();
        Assembler<Object, List<Object>> assembler = (records, filename) -> {
            calls.add(records);
            return List.of();
        };

        ParseResult<Object> result = GrammarDriver.run(anyFile(), ActivationsLexer::new,
                ActivationsGrammar::new, toRecords, assembler, logger);

        assertEquals(List.of(List.of()), calls);
        assertTrue(result.items().isEmpty());
    }

    @Test
    void runPropagatesIOExceptionForAMissingFile() {
        Function<ActivationsGrammar, List<Object>> toRecords = parser -> {
            fail("toRecords should not run when the file cannot be opened");
            return List.of();
        };
        Assembler<Object, List<Object>> assembler = (records, filename) -> {
            fail("assembler should not run when the file cannot be opened");
            return List.of();
        };

        assertThrows(IOException.class, () -> GrammarDriver.run(
                tempDir.resolve("no-such-file-should-exist.txt").toString(),
                ActivationsLexer::new,
                ActivationsGrammar::new,
                toRecords,
                assembler,
                logger));
    }

    @Test
    void aLineOver1023BytesIsReadWholeHereWhereCSplitsIt() throws IOException {
        // C: parse_file() (datafile.c) reads into a 1024-byte buffer, so file_getl() (z-file.c)
        // returns the first 1023 bytes and hands back the rest as the next line, which
        // parser_parse() refuses as an unknown directive. Accepted: "Line length in every data
        // file" in docs/Accepted_Deviations.md.
        String hint = "a".repeat(1022);
        Path file = tempDir.resolve("long-line.txt");
        Files.writeString(file, "H:" + hint + "\nH:next\n");
        Function<HintGrammar, List<HintParseRecord>> toRecords = parser -> parser.file().hints;
        Assembler<HintParseRecord, List<HintParseRecord>> assembler = (records, filename) -> records;

        ParseResult<HintParseRecord> result = GrammarDriver.run(file.toString(), HintLexer::new,
                HintGrammar::new, toRecords, assembler, logger);

        // Newest first: C's parse_hint() (init.c) puts each hint at the head of its list.
        assertEquals(List.of("next", hint), result.items().stream().map(HintParseRecord::hint).toList());
    }

    /**
     * Writes {@code H:café} in the given encoding and runs it through the hint grammar.
     *
     * <p>Function hintSavedAs coded on 261228, commented in full on 261228.
     *
     * @param encoding the encoding to save the file in
     * @return the text of the one hint read back
     * @throws IOException if the temp file cannot be written or read
     */
    private String hintSavedAs(Charset encoding) throws IOException {
        Path file = tempDir.resolve("encoding.txt");
        Files.write(file, "H:caf\u00E9\n".getBytes(encoding));
        Function<HintGrammar, List<HintParseRecord>> toRecords = parser -> parser.file().hints;
        Assembler<HintParseRecord, List<HintParseRecord>> assembler = (records, filename) -> records;

        ParseResult<HintParseRecord> result = GrammarDriver.run(file.toString(), HintLexer::new,
                HintGrammar::new, toRecords, assembler, logger);

        assertEquals(1, result.items().size());
        return result.items().getFirst().hint();
    }

    @Test
    void aUtf8FileKeepsItsAccentedLetters() throws IOException {
        // C: file_getl() (z-file.c) copies the bytes unchanged, so the UTF-8 text survives.
        assertEquals("caf\u00E9", hintSavedAs(StandardCharsets.UTF_8));
    }

    @Test
    void aByteThatIsNotUtf8BecomesTheReplacementCharacterHereWhereCKeepsIt() throws IOException {
        // C: file_getl() (z-file.c) copies the byte E9 unchanged. Accepted: "Encoding of every data
        // file" in docs/Accepted_Deviations.md.
        assertEquals("caf\uFFFD", hintSavedAs(StandardCharsets.ISO_8859_1));
    }

    /**
     * Keeps the events one logger is sent, for the tests about what {@code run} logs.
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
            super("GrammarDriverTest-recorder", null, null, true, Property.EMPTY_ARRAY);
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

    /**
     * Runs {@code action} with a {@link Recorder} on {@code target}, and takes it off again.
     *
     * <p>Function eventsLoggedTo coded on 261228, commented in full on 261228.
     *
     * @param target the logger to listen to
     * @param action what to run while listening
     * @return the events logged, oldest first
     */
    private static List<LogEvent> eventsLoggedTo(Logger target, Runnable action) {
        var core = (org.apache.logging.log4j.core.Logger) target;
        Recorder recorder = new Recorder();
        recorder.start();
        core.addAppender(recorder);
        try {
            action.run();
        } finally {
            core.removeAppender(recorder);
            recorder.stop();
        }
        return recorder.events;
    }

    @Test
    void anUnreadableFileIsLoggedUnderTheCallersLogger() {
        // C: parse_file_quit_not_found() (datafile.c) names the file it cannot open as it quits.
        Logger callers = LogManager.getLogger("GrammarDriverTest.caller");
        String file = tempDir.resolve("no-such-file.txt").toString();
        Function<ActivationsGrammar, List<Object>> toRecords = parser -> List.of();
        Assembler<Object, List<Object>> assembler = (records, filename) -> List.of();
        List<IOException> thrown = new ArrayList<>();

        List<LogEvent> events = eventsLoggedTo(callers, () -> thrown.add(assertThrows(IOException.class,
                () -> GrammarDriver.run(file, ActivationsLexer::new, ActivationsGrammar::new, toRecords,
                        assembler, callers))));

        assertEquals(1, events.size());
        assertEquals(Level.ERROR, events.getFirst().getLevel());
        assertTrue(events.getFirst().getMessage().getFormattedMessage().contains(file));
        assertSame(thrown.getFirst(), events.getFirst().getThrown());
    }

    @Test
    void anUnloadedRegistrysExceptionPropagatesUnchangedAndIsNotLoggedHere() throws IOException {
        // No C counterpart: a fault in the load order, not in the file, so run leaves it alone.
        IllegalStateException unloaded = new IllegalStateException("registry not loaded");
        Logger callers = LogManager.getLogger("GrammarDriverTest.registryCaller");
        Function<ActivationsGrammar, List<String>> toRecords = parser -> List.of("x");
        Assembler<String, List<String>> assembler = (records, filename) -> {
            throw unloaded;
        };
        String file = anyFile();

        List<LogEvent> events = eventsLoggedTo(callers, () -> assertSame(unloaded,
                assertThrows(IllegalStateException.class, () -> GrammarDriver.run(file, ActivationsLexer::new,
                        ActivationsGrammar::new, toRecords, assembler, callers))));

        assertTrue(events.isEmpty());
    }

    @Test
    void aSyntaxErrorIsLoggedWithTheFileNameAndLine() throws IOException {
        // C: print_error() (datafile.c) says "Parse error in <file> line <n> ...". The first line
        // is a comment, so the fault is on line 2.
        Path bad = tempDir.resolve("bad-line-two.txt");
        Files.writeString(bad, "# a comment\nthis is not a directive\n");
        String file = bad.toString();
        Function<ActivationsGrammar, List<String>> toRecords = parser -> {
            parser.file();
            return List.of();
        };
        Assembler<String, List<String>> assembler = (records, filename) -> records;

        List<LogEvent> events = eventsLoggedTo(LogManager.getLogger(ParseErrors.class),
                () -> assertThrows(ParseCancellationException.class, () -> GrammarDriver.run(file,
                        ActivationsLexer::new, ActivationsGrammar::new, toRecords, assembler, logger)));

        assertFalse(events.isEmpty());
        String first = events.getFirst().getMessage().getFormattedMessage();
        assertTrue(first.startsWith("file: " + file + " line 2:"), first);
    }
}
