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

package uk.co.jackoftradesltd.backend.parser;

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.StatElemType;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;
import uk.co.jackoftradesltd.frontend.ui.entry.assembler.UIEntryAssembler;
import uk.co.jackoftradesltd.frontend.ui.entry.reader.UIEntryReader;
import uk.co.jackoftradesltd.frontend.ui.entrybase.reader.UIEntryBaseReader;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.reader.UIEntryRendererReader;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end tests for the UIEntry pipeline: text file → ANTLR lexer/parser →
 * {@link UIEntryReader} → {@link UIEntryAssembler} →
 * resolved {@link UIEntry} domain objects, wrapped in a {@link ParseResult}.
 *
 * <p>The happy-path test runs against the real shipped {@code lib/gamedata/ui_entry.txt}; a clean
 * load of all 47 records is itself the assertion that every renderer, template, combiner and flag
 * resolved. It also spot-checks the {@code parameter:} expansion. The remaining tests inject one
 * defect each: a syntax error is thrown as a {@link ParseCancellationException}, and an unknown
 * renderer or template or a bad {@code parameter:} kind as a {@link DataFileParseException}, as a
 * failed {@code parse_entry_*} callback ends the load in C.
 *
 * <p>The assembler resolves against the renderer and entry registries, so {@link #seedRegistries()}
 * loads the real renderer file and leaves the entry registry empty. The two tests that need the base
 * entries register them and clear them again.
 *
 * <p>Class UIEntryReaderTest coded before 261227, updated on 261227 for the two rewritten pipeline
 * tests and on 270101 for the empty file read on top of the base entries, the headless directive after
 * them and the refused last record.
 *
 * @author Rowan Crowther
 */
class UIEntryReaderTest {

    private static final String REAL_FILE = "lib/gamedata/ui_entry.txt";

    @TempDir
    Path tempDir;

    @BeforeAll
    static void seedRegistries() throws Exception {
        // Renderers first: the entry assembler resolves renderers, so it needs them seeded.
        List<UIEntryRenderer> renderers = new UIEntryRendererReader()
                .parseWithResults("lib/gamedata/ui_entry_renderer.txt").items();
        setStatic("uiEntryRenderers", renderers);

        // The tests below assume UIEntryAssembler.assemble() starts from an empty registry, so the
        // base entries are deliberately not registered here; a test that needs them does it itself.
        UIRegistry.setUIEntries(List.of());
    }

    private static void setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        f.set(null, value);
    }

    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    private static UIEntry byName(List<UIEntry> items, String name) {
        return items.stream().filter(u -> name.equals(u.getName())).findFirst()
                .orElseThrow(() -> new AssertionError("no UIEntry named " + name));
    }

    private static boolean hasName(List<UIEntry> items, String name) {
        return items.stream().anyMatch(u -> name.equals(u.getName()));
    }

    // ---- happy path -------------------------------------------------------------------------

    /**
     * The shipped file on top of the shipped bases. The count follows C's {@code hatch_embryo}
     * ({@code ui-entry.c}): 47 records, of which the 13 {@code resist_ui_compact_0<...>} ones edit an
     * entry that already exists, one expands to the 25 elements of {@code list-elements.h} and one to
     * the 5 stats of {@code list-stats.h}, so 32 + 25 + 5 = 62, plus the 3 base entries.
     *
     * <p>Function cleanLoadOfTheRealFileResolvesAllEntries coded before 261227, rewritten and commented
     * in full on 261227: it had been disabled since 260919 and expected 51.
     */
    @Test
    void cleanLoadOfTheRealFileResolvesAllEntries() throws IOException {
        UIRegistry.setUIEntries(new UIEntryBaseReader().parseWithResults("lib/gamedata/ui_entry_base.txt").items());
        try {
            List<UIEntry> items = new UIEntryReader().parseWithResults(REAL_FILE).items();

            assertEquals(65, items.size());

            // hatch_embryo renames the parameterized entry too, so the bare names are gone.
            assertFalse(hasName(items, "resist_ui_compact_0"));
            assertFalse(hasName(items, "stat_mod_ui_compact_0"));

            assertEquals(ElementEnum.ELEM_DARK, byName(items, "resist_ui_compact_0<DARK>").getParameter());

            // C: entry->param_index is the stat's place in list-stats.h.
            UIEntry con = byName(items, "stat_mod_ui_compact_0<CON>");
            assertEquals(StatElemType.STAT, con.getStatOrElement());
            assertEquals(4, con.getStatParameter());
        } finally {
            UIRegistry.setUIEntries(List.of());
        }
    }

    /**
     * {@code parameter:element} makes one entry per element, while a tag written in the name is just
     * part of the name: C gives it a {@code param_index} of -1 like any other plain entry.
     *
     * <p>Function parameterAndNameTagSplitSurviveTheWholePipeline coded before 261227, rewritten and
     * commented in full on 261227: it had been disabled since 260919, and its records had no
     * {@code combine:}, which C's {@code hatch_embryo} refuses.
     */
    @Test
    void parameterAndNameTagSplitSurviveTheWholePipeline() throws IOException {
        String path = tempFile("split.txt",
                "name:generic_thing\nparameter:element\ncombine:ADD\nname:tagged_thing<ACID>\ncombine:ADD\n");

        List<UIEntry> items = new UIEntryReader().parseWithResults(path).items();

        assertEquals(26, items.size());

        UIEntry generic = byName(items, "generic_thing<ACID>");
        assertEquals(StatElemType.ELEMENT, generic.getStatOrElement());
        assertEquals(ElementEnum.ELEM_ACID, generic.getParameter());

        UIEntry tagged = byName(items, "tagged_thing<ACID>");
        assertEquals(StatElemType.NONE, tagged.getStatOrElement());
        assertEquals(ElementEnum.ELEM_NONE, tagged.getParameter());
    }

    // ---- fatal errors ------------------------------------------------------------------------

    /**
     * Read the file, expecting a fatal {@link DataFileParseException}, and return its message.
     */
    private static String fatalMessage(String path) {
        return assertThrows(DataFileParseException.class,
                () -> new UIEntryReader().parseWithResults(path)).getMessage();
    }

    @Test
    void unknownRendererIsFatal() throws IOException {
        // A failed parse_entry_renderer ends the load in C; no partial list comes back.
        String path = tempFile("bad-renderer.txt", "name:foo\nrenderer:no_such_renderer\n");

        assertEquals("UI entry starting at line: 1 of file: " + path
                + " has an illegal renderer value: no_such_renderer", fatalMessage(path));
    }

    @Test
    void unknownTemplateIsFatal() throws IOException {
        String path = tempFile("bad-template.txt", "name:foo\ntemplate:no_such_base\n");

        assertEquals("UI entry starting at line: 1 of file: " + path
                + " has an illegal template value: no_such_base", fatalMessage(path));
    }

    @Test
    void illegalParameterKindIsFatal() throws IOException {
        String path = tempFile("bad-param.txt", "name:foo\nparameter:bogus\n");

        assertEquals("UI entry starting at line: 1 of file: " + path
                + " has an illegal parameter value: bogus", fatalMessage(path));
    }

    // ---- between and after the two files ------------------------------------------------------

    /**
     * C's {@code run_parse_ui_entry} ({@code ui-entry.c}) hatches the last base record before it
     * opens {@code ui_entry.txt}, which clears the parser's record in progress. A directive ahead of
     * the first {@code name:} line is therefore still {@code PARSE_ERROR_MISSING_RECORD_HEADER}, and
     * does not edit the last base entry.
     *
     * <p>Function aDirectiveBeforeAnyNameIsRefusedAfterTheBasesToo coded on 270101, commented in full
     * on 270101.
     */
    @Test
    void aDirectiveBeforeAnyNameIsRefusedAfterTheBasesToo() throws IOException {
        UIRegistry.setUIEntries(new UIEntryBaseReader().parseWithResults("lib/gamedata/ui_entry_base.txt").items());
        try {
            String path = tempFile("headless-after-bases.txt", "combine:ADD\n");

            assertThrows(ParseCancellationException.class,
                    () -> new UIEntryReader().parseWithResults(path));
        } finally {
            UIRegistry.setUIEntries(List.of());
        }
    }

    /**
     * No {@code name:} line follows the last record, so C hatches it in
     * {@code finish_parse_ui_entry}. {@code hatch_embryo} refuses a new entry with no combiner there
     * as it does anywhere else, and the load fails.
     *
     * <p>Function aRefusedLastRecordStopsTheLoad coded on 270101, commented in full on 270101.
     */
    @Test
    void aRefusedLastRecordStopsTheLoad() throws IOException {
        String path = tempFile("bad-last.txt", "name:foo\ncombine:ADD\nname:bar\n");

        assertEquals("UI entry starting at line: 3 of file: " + path + " has no combiner",
                fatalMessage(path));
    }

    // ---- reader plumbing (a valid record, so the assembler does not stop the load first) ----

    @Test
    void aSingleEntryLoadsUnderItsOwnName() throws IOException {
        String path = tempFile("same.txt", "name:foo\ncombine:ADD\n");

        assertEquals(List.of("foo"), new UIEntryReader().parseWithResults(path).items().stream()
                .map(UIEntry::getName).toList());
    }

    @Test
    void missingFileIsAnIOException() {
        String path = tempDir.resolve("does-not-exist.txt").toString();

        assertThrows(IOException.class, () -> new UIEntryReader().parseWithResults(path));
    }

    /**
     * A syntax error stops the load, so no partial list comes back.
     *
     * <p>Function aSyntaxErrorFailsClosed coded on 261104, commented in full on 261104. It replaces
     * syntaxErrorAfterAValidHeaderFailsClosedAndSkipsTheCountCheck.
     */
    @Test
    void aSyntaxErrorFailsClosed() throws IOException {
        String path = tempFile("garbage.txt", "this is not a directive\n");

        assertThrows(ParseCancellationException.class, () -> new UIEntryReader().parseWithResults(path));
    }

    // ---- no records --------------------------------------------------------------------------

    /**
     * C's {@code parse_file} returns 0 for a file with no records and {@code hatch_last_embryo} has
     * nothing to hatch, so the load succeeds and adds nothing.
     *
     * <p>Function anEmptyFileLoadsNothingAsInC coded on 261227, commented in full on 261227.
     */
    @Test
    void anEmptyFileLoadsNothingAsInC() throws IOException {
        assertTrue(new UIEntryReader().parseWithResults(tempFile("empty.txt", "")).items().isEmpty());
    }

    /**
     * C reads both files into the one {@code entries[]}, so an empty {@code ui_entry.txt} leaves the
     * three entries of {@code ui_entry_base.txt} there, in the {@code strcmp} order
     * {@code ui_entry_insert} keeps, which is not their order in the file.
     *
     * <p>Function anEmptyFileGivesBackTheBaseEntriesAsInC coded on 270101, commented in full on 270101.
     */
    @Test
    void anEmptyFileGivesBackTheBaseEntriesAsInC() throws IOException {
        UIRegistry.setUIEntries(new UIEntryBaseReader().parseWithResults("lib/gamedata/ui_entry_base.txt").items());
        try {
            List<UIEntry> items = new UIEntryReader().parseWithResults(tempFile("empty.txt", "")).items();

            assertEquals(List.of("good_flag_ui_compact_0", "numeric_as_sign_ui_0", "other_flag_ui_compact_0"),
                    items.stream().map(UIEntry::getName).toList());
        } finally {
            UIRegistry.setUIEntries(List.of());
        }
    }

    // ---- lines that are not records -----------------------------------------------------------

    /**
     * C's {@code parser_parse} ({@code parser.c}) passes over blank lines and {@code #} lines, so a
     * file of nothing else is as clean as an empty one.
     *
     * <p>Function aFileOfCommentsAndBlankLinesLoadsNothing coded on 261227, commented in full on
     * 261227.
     */
    @Test
    void aFileOfCommentsAndBlankLinesLoadsNothing() throws IOException {
        String path = tempFile("comments.txt", "# a comment\n\n# another\n\n");

        assertTrue(new UIEntryReader().parseWithResults(path).items().isEmpty());
    }

    /**
     * A directive with no {@code name:} above it. C's {@code parse_entry_renderer} returns
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER}, which ends the load.
     *
     * <p>Function aDirectiveBeforeAnyNameStopsTheLoad coded on 261227, commented in full on 261227.
     */
    @Test
    void aDirectiveBeforeAnyNameStopsTheLoad() throws IOException {
        String path = tempFile("headless.txt", "renderer:anything\n");

        assertThrows(ParseCancellationException.class,
                () -> new UIEntryReader().parseWithResults(path));
    }
}
