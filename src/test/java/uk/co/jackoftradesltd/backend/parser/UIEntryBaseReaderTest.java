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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;
import uk.co.jackoftradesltd.frontend.ui.entrybase.assembler.UIEntryBaseAssembler;
import uk.co.jackoftradesltd.frontend.ui.entrybase.reader.UIEntryBaseReader;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.reader.UIEntryRendererReader;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end tests for the {@code ui_entry_base.txt} pipeline: text file → ANTLR lexer/parser →
 * {@link UIEntryBaseReader} →
 * {@link UIEntryBaseAssembler} → {@code TEMPLATE_ONLY}
 * {@link UIEntry} objects, wrapped in a {@link ParseResult}.
 *
 * <p>These drive real fixtures through the whole chain. Every error stops the load, as C's
 * {@code run_parser()} quits on the first one:
 * <ul>
 *   <li>a grammar or lexer error (a record missing a mandatory field) is thrown as a
 *       {@link ParseCancellationException};</li>
 *   <li>a record the assembler refuses (an unknown {@code renderer}, an illegal {@code combine})
 *       is thrown as a {@link DataFileParseException}, at the first bad record.</li>
 * </ul>
 * The assembler looks each {@code renderer:} name up in {@link UIRegistry}, so
 * {@link #seedRenderers()} registers the shipped renderers first and {@link #restoreRenderers()}
 * puts back what was there.
 *
 * <p>Class UIEntryBaseReaderTest coded before 261104, updated on 261104 for the removal of the
 * soft-error path and the {@code record-count:} header, on 261227 for {@code parse}, a missing
 * file and an empty file, and on 270101 for the load order, for how the renderers are registered,
 * and for the end of the file, its line endings and its tabs.
 *
 * @author Rowan Crowther
 */
class UIEntryBaseReaderTest {

    private static final String REAL_FILE = "lib/gamedata/ui_entry_base.txt";

    @TempDir
    Path tempDir;

    /**
     * The renderers {@link UIRegistry} held before this class ran, or {@code null} if none were
     * loaded; {@link #restoreRenderers()} puts them back.
     *
     * <p>Field savedRenderers coded on 270101, commented in full on 270101.
     */
    private static List<UIEntryRenderer> savedRenderers;

    /**
     * Saves the registered renderers and registers those of the shipped
     * {@code ui_entry_renderer.txt}. {@link UIRegistry#getUIEntryRenderers()} throws a
     * {@link NullPointerException} when none are loaded, which is saved as {@code null}.
     *
     * <p>Function seedRenderers coded before 261104, commented in full on 270101, updated on 270101
     * to use the public setter and to save what was there.
     */
    @BeforeAll
    static void seedRenderers() throws IOException {
        try {
            savedRenderers = UIRegistry.getUIEntryRenderers();
        } catch (NullPointerException unloaded) {
            savedRenderers = null;
        }
        UIRegistry.setUIEntryRenderers(new UIEntryRendererReader()
                .parseWithResults("lib/gamedata/ui_entry_renderer.txt").items());
    }

    /**
     * Puts back the renderers {@link #seedRenderers()} found, so the next test class is not given
     * this one's.
     *
     * <p>Function restoreRenderers coded on 270101, commented in full on 270101.
     */
    @AfterAll
    static void restoreRenderers() {
        UIRegistry.setUIEntryRenderers(savedRenderers);
    }

    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    /**
     * A full, well-formed record with a renderer known to the real registry.
     */
    private static String record(String name, String renderer, String combine) {
        return "name:" + name + "\nrenderer:" + renderer + "\ncombine:" + combine
                + "\ncategory:CHAR_SCREEN1\nflags:TIMED_AS_AUX\ndesc:hello\n";
    }

    // ---- happy path -------------------------------------------------------------------------

    /**
     * The expected values are the three records of {@code ui_entry_base.txt} as written there, in
     * file order. {@code run_parse_ui_entry} ({@code ui-entry.c}) ORs {@code ENTRY_FLAG_TEMPLATE_ONLY}
     * into every one of them, and {@code parse_entry_category} leaves each category's priority unset.
     *
     * <p>Function cleanLoadOfTheRealFileResolvesAllTemplates coded before 261104, commented in full on
     * 270101, updated on 270101 to check every record, its categories and its flags.
     */
    @Test
    void cleanLoadOfTheRealFileResolvesAllTemplates() throws IOException {
        List<UIEntry> items = new UIEntryBaseReader().parseWithResults(REAL_FILE).items();

        assertEquals(3, items.size());
        assertTemplate(items.get(0), "good_flag_ui_compact_0", "char_screen1_flag_renderer",
                CombinerName.LOGICAL_OR, "abilities");
        assertTemplate(items.get(1), "other_flag_ui_compact_0", "char_screen1_flag_renderer",
                CombinerName.LOGICAL_OR, "hindrances");
        assertTemplate(items.get(2), "numeric_as_sign_ui_0", "char_screen1_numeric_as_sign_renderer",
                CombinerName.ADD, "modifiers");
    }

    /**
     * Checks one shipped template. All three share the categories {@code CHAR_SCREEN1} and
     * {@code EQUIPCMP_SCREEN} and the flag {@code TIMED_AS_AUX}, and differ in the rest.
     *
     * <p>Function assertTemplate coded on 270101, commented in full on 270101.
     *
     * @param entry        the template read from the file
     * @param name         its expected {@code name:}
     * @param renderer     its expected {@code renderer:}
     * @param combiner     its expected {@code combine:}
     * @param lastCategory the expected third {@code category:}
     */
    private static void assertTemplate(UIEntry entry, String name, String renderer,
                                       CombinerName combiner, String lastCategory) {
        assertEquals(name, entry.getName());
        assertEquals(renderer, entry.getRenderer().getName(), name);
        assertEquals(combiner, entry.getCombineType(), name);
        assertEquals(List.of("CHAR_SCREEN1", "EQUIPCMP_SCREEN", lastCategory),
                entry.getCategories().stream().map(UIEntryCategory::getName).toList(), name);
        assertTrue(entry.getCategories().stream().noneMatch(UIEntryCategory::isPrioritySet), name);
        assertTrue(entry.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY), name);
        assertTrue(entry.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX), name);
    }

    // ---- load order ---------------------------------------------------------------------------

    /**
     * The renderers have to be loaded first. C's {@code pl[]} table ({@code init.c}) runs the renderer
     * parser before this one; were it not to, {@code ui_entry_renderer_lookup} would find nothing and
     * {@code parse_entry_renderer} would refuse the line. Here the registry throws instead.
     *
     * <p>Function aRecordReadBeforeTheRenderersAreLoadedStopsTheLoad coded on 270101, commented in full
     * on 270101, updated on 270102 for the exception type.
     */
    @Test
    void aRecordReadBeforeTheRenderersAreLoadedStopsTheLoad() {
        List<UIEntryRenderer> seeded = UIRegistry.getUIEntryRenderers();
        UIRegistry.setUIEntryRenderers(null);
        try {
            assertThrows(IllegalStateException.class,
                    () -> new UIEntryBaseReader().parseWithResults(REAL_FILE));
        } finally {
            UIRegistry.setUIEntryRenderers(seeded);
        }
    }

    // ---- assembler errors ---------------------------------------------------------------------

    /**
     * An unknown renderer stops the load, naming the renderer.
     *
     * <p>Function unknownRendererStopsTheLoad coded on 261104, commented in full on 261104. It
     * replaces unknownRendererIsLoggedAndRecordSkipped.
     */
    @Test
    void unknownRendererStopsTheLoad() throws IOException {
        String path = tempFile("bad-renderer.txt",
                record("x", "no_such_renderer", "LOGICAL_OR"));

        DataFileParseException thrown =
                assertThrows(DataFileParseException.class, () -> new UIEntryBaseReader().parseWithResults(path));

        assertTrue(thrown.getMessage().contains("no_such_renderer"), thrown.getMessage());
    }

    // ---- grammar errors -----------------------------------------------------------------------

    /**
     * C needs only {@code name:} and a combiner ({@code hatch_embryo} in {@code ui-entry.c}), so a
     * record with no {@code desc:} loads there. The grammar here needs all six directives, in one
     * order. Parked, in {@code docs/Parked.md}.
     *
     * <p>Function aRecordWithNoDescIsRefusedHereWhereCLoadsIt coded before 261227, renamed from
     * recordMissingMandatoryDescFailsClosed and commented in full on 261227.
     */
    @Test
    void aRecordWithNoDescIsRefusedHereWhereCLoadsIt() throws IOException {
        String path = tempFile("no-desc.txt",
                "name:x\nrenderer:char_screen1_flag_renderer\ncombine:LOGICAL_OR\n"
                        + "category:CHAR_SCREEN1\nflags:TIMED_AS_AUX\n");

        assertThrows(ParseCancellationException.class, () -> new UIEntryBaseReader().parseWithResults(path));
    }

    // ---- reader plumbing ---------------------------------------------------------------------

    @Test
    void missingFileIsAnIOException() {
        String path = tempDir.resolve("does-not-exist.txt").toString();

        assertThrows(IOException.class, () -> new UIEntryBaseReader().parseWithResults(path));
    }

    /**
     * C's {@code parse_file} returns 0 for a file with no records and {@code hatch_last_embryo} has
     * nothing to hatch, so the load goes on.
     *
     * <p>Function anEmptyFileLoadsNothingAsInC coded on 261227, commented in full on 261227.
     */
    @Test
    void anEmptyFileLoadsNothingAsInC() throws IOException {
        assertTrue(new UIEntryBaseReader().parseWithResults(tempFile("empty.txt", "")).items().isEmpty());
    }

    // ---- several distinct failures at once ---------------------------------------------------

    /**
     * With two bad records among good ones, the load stops at the first bad one, the unknown
     * renderer, and the later illegal {@code combine} is never reached.
     *
     * <p>Function theFirstOfSeveralFailuresStopsTheLoad coded on 261104, commented in full on 261104.
     * It replaces multipleDistinctFailuresAreLoggedAndGoodRecordsSurvive.
     */
    @Test
    void theFirstOfSeveralFailuresStopsTheLoad() throws IOException {
        String path = tempFile("mixed.txt", record("good_first", "char_screen1_flag_renderer", "LOGICAL_OR")
                + record("bad_renderer", "no_such_renderer", "LOGICAL_OR")
                + record("bad_combine", "char_screen1_flag_renderer", "BOGUS")
                + record("good_last", "char_screen1_numeric_as_sign_renderer", "ADD"));

        DataFileParseException thrown =
                assertThrows(DataFileParseException.class, () -> new UIEntryBaseReader().parseWithResults(path));

        assertTrue(thrown.getMessage().contains("no_such_renderer"), thrown.getMessage());
        assertFalse(thrown.getMessage().contains("BOGUS"), thrown.getMessage());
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

        assertTrue(new UIEntryBaseReader().parseWithResults(path).items().isEmpty());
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
                () -> new UIEntryBaseReader().parseWithResults(path));
    }

    // ---- the ends of lines and of the file ---------------------------------------------------

    /**
     * C's {@code hatch_last_embryo} ({@code ui-entry.c}) completes the record still being built when
     * the file ends, and {@code file_getl} ({@code z-file.c}) returns a last line that has no line
     * end. So the last record loads, with or without a final newline.
     *
     * <p>Function theLastRecordLoadsWithoutAFinalNewline coded on 270101, commented in full on
     * 270101.
     */
    @Test
    void theLastRecordLoadsWithoutAFinalNewline() throws IOException {
        String two = record("first", "char_screen1_flag_renderer", "LOGICAL_OR")
                + record("last", "char_screen1_numeric_as_sign_renderer", "ADD");
        String path = tempFile("no-final-newline.txt", two.substring(0, two.length() - 1));

        List<UIEntry> items = new UIEntryBaseReader().parseWithResults(path).items();

        assertEquals(List.of("first", "last"), items.stream().map(UIEntry::getName).toList());
        assertEquals(CombinerName.ADD, items.get(1).getCombineType());
    }

    /**
     * {@code parser_parse} ({@code parser.c}) returns {@code PARSE_ERROR_UNDEFINED_DIRECTIVE} for a
     * line it has no handler for, wherever the line is, so good records before it do not save the
     * file.
     *
     * <p>Function anUnknownDirectiveAfterAGoodRecordStopsTheLoad coded on 270101, commented in full
     * on 270101.
     */
    @Test
    void anUnknownDirectiveAfterAGoodRecordStopsTheLoad() throws IOException {
        String path = tempFile("trailing.txt",
                record("x", "char_screen1_flag_renderer", "LOGICAL_OR") + "bogus:line\n");

        assertThrows(ParseCancellationException.class,
                () -> new UIEntryBaseReader().parseWithResults(path));
    }

    /**
     * {@code file_getl} ({@code z-file.c}) takes a carriage return with a newline as one line end, so
     * the shipped file saved that way loads as it does with newlines alone.
     *
     * <p>Function carriageReturnLineEndsLoadAsInC coded on 270101, commented in full on 270101.
     */
    @Test
    void carriageReturnLineEndsLoadAsInC() throws IOException {
        String crlf = Files.readString(Path.of(REAL_FILE)).replace("\r\n", "\n").replace("\n", "\r\n");

        List<UIEntry> items = new UIEntryBaseReader().parseWithResults(tempFile("crlf.txt", crlf)).items();

        assertEquals(3, items.size());
        assertTemplate(items.get(2), "numeric_as_sign_ui_0", "char_screen1_numeric_as_sign_renderer",
                CombinerName.ADD, "modifiers");
    }
}
