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

package uk.co.jackoftradesltd.frontend.ui.globals;

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import uk.co.jackoftradesltd.channel.directories.AngbandDirs;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.enums.StatElemType;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link UIDataLoader}: its private finishing steps, {@code finalPass} and
 * {@code fillOutShortened}, checked against the C original's whole-file finishing loop
 * ({@code finish_parse_ui_entry} in {@code ui-entry.c}), and what its three public loaders register,
 * or leave alone when a file fails.
 *
 * <p>The base-to-placeholder-entry conversion (C's {@code run_parse_ui_entry} post-base-file
 * {@code ENTRY_FLAG_TEMPLATE_ONLY} pass, in {@code ui-entry.c}) lives in
 * {@code UIEntryBaseAssembler.parseEachEntry}, which {@code UIEntryBaseAssemblerTest} exercises.
 * Pinned here is that {@link UIDataLoader#loadUIEntryBases()} registers what that assembler returns,
 * since the assembler no longer does.
 *
 * <p>{@code finalPass} and {@code fillOutShortened} are private and static, so most of their tests
 * reach them through reflection, on entries built by hand.
 * {@link #loadUIEntriesRegistersFinishedEntries()} is the one that goes through the public
 * {@code loadUIEntries()} and the shipped files.
 *
 * <p>Class UIDataLoaderTest coded before 270102, updated on 270102 for the tests of the public loaders
 * and of files with no records.
 *
 * @author Rowan Crowther
 */
class UIDataLoaderTest {

    private static Method finalPassMethod() throws NoSuchMethodException {
        Method method = UIDataLoader.class.getDeclaredMethod("finalPass", List.class);
        method.setAccessible(true);
        return method;
    }

    private static Method fillOutShortenedMethod() throws NoSuchMethodException {
        Method method = UIDataLoader.class.getDeclaredMethod("fillOutShortened", UIEntry.class);
        method.setAccessible(true);
        return method;
    }

    /**
     * {@code loadUIEntryBases} is the only thing that registers the base file's entries now: the
     * three records of the shipped {@code ui_entry_base.txt} must end up in {@link UIRegistry},
     * each flagged {@code TEMPLATE_ONLY}.
     */
    @Test
    void loadUIEntryBasesRegistersTheBaseEntries() throws Exception {
        List<UIEntryRenderer> savedRenderers = safely(UIRegistry::getUIEntryRenderers);
        List<UIEntry> savedEntries = safely(UIRegistry::getUIEntries);
        try {
            UIDataLoader.loadUIEntryRenderers();
            UIRegistry.setUIEntries(null);

            UIDataLoader.loadUIEntryBases();

            assertEquals(3, UIRegistry.getUIEntries().size());
            UIEntry first = UIRegistry.getUIEntry("good_flag_ui_compact_0");
            assertNotNull(first, "the first base record should be registered");
            assertTrue(first.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY));
        } finally {
            UIRegistry.setUIEntryRenderers(savedRenderers);
            UIRegistry.setUIEntries(savedEntries);
        }
    }

    /**
     * C's {@code finish_parse_ui_entry} runs over every entry of both files, once
     * {@code ui_entry.txt} is in. The expected values come from the shipped files:
     * <ul>
     *   <li>the base {@code good_flag_ui_compact_0} has no {@code label:}, so it takes its name;</li>
     *   <li>{@code resist_ui_compact_0<POIS>} sets {@code label:Poison} and {@code label5:Pois}. Its
     *       priority is {@code negative_index} of poison, which is row 4 of
     *       {@code list-elements.h} counted from 0, and no category sets its own;</li>
     *   <li>{@code pblind_ui_compact_0} has {@code priority:-1}, which its template's three categories
     *       take.</li>
     * </ul>
     *
     * <p>Function loadUIEntriesRegistersFinishedEntries coded on 270102, commented in full on 270102.
     */
    @Test
    void loadUIEntriesRegistersFinishedEntries() throws Exception {
        List<UIEntryRenderer> savedRenderers = safely(UIRegistry::getUIEntryRenderers);
        List<UIEntry> savedEntries = safely(UIRegistry::getUIEntries);
        try {
            UIDataLoader.loadUIEntryRenderers();
            UIDataLoader.loadUIEntryBases();
            assertEquals("", UIRegistry.getUIEntry("good_flag_ui_compact_0").getLabel(),
                    "nothing is finished until ui_entry.txt is in");

            UIDataLoader.loadUIEntries();

            UIEntry base = UIRegistry.getUIEntry("good_flag_ui_compact_0");
            assertEquals("good_flag_ui_compact_0", base.getLabel());
            assertEquals("good_", base.getShortenedLabel(4));

            UIEntry poison = UIRegistry.getUIEntry("resist_ui_compact_0<POIS>");
            assertEquals("Poison", poison.getLabel());
            assertEquals("Po", poison.getShortenedLabel(1));
            assertEquals("Pois", poison.getShortenedLabel(4));
            assertEquals("Poison", poison.getShortenedLabel(9));
            assertCategoriesAllHavePriority(-4, 3, poison);

            assertCategoriesAllHavePriority(-1, 3, UIRegistry.getUIEntry("pblind_ui_compact_0"));
        } finally {
            UIRegistry.setUIEntryRenderers(savedRenderers);
            UIRegistry.setUIEntries(savedEntries);
        }
    }

    /**
     * Checks that an entry has {@code count} categories, each set and each at {@code priority}.
     *
     * <p>Function assertCategoriesAllHavePriority coded on 270102, commented in full on 270102.
     */
    private static void assertCategoriesAllHavePriority(int priority, int count, UIEntry entry) {
        assertEquals(count, entry.getCategories().size(), entry.getName());
        for (UIEntryCategory category : entry.getCategories()) {
            assertTrue(category.isPrioritySet(), entry.getName() + " " + category.getName());
            assertEquals(priority, category.getPriority(), entry.getName() + " " + category.getName());
        }
    }

    /**
     * A loader call, which may throw the checked {@link IOException}.
     *
     * <p>Interface Loader coded on 270102, commented in full on 270102.
     */
    @FunctionalInterface
    private interface Loader {
        void load() throws IOException;
    }

    /**
     * One loader, the file it reads, and a record of that file the grammar takes and the assembler
     * refuses.
     *
     * <p>Record FailureCase coded on 270102, commented in full on 270102.
     *
     * @param file          the data file's name
     * @param loader        the loader call
     * @param refusedRecord text that parses but does not assemble
     */
    private record FailureCase(String file, Loader loader, String refusedRecord) {
        @Override
        public String toString() {
            return file;
        }
    }

    /**
     * The three loaders. In C an unknown {@code renderer:} is {@code PARSE_ERROR_INVALID_VALUE}
     * ({@code parse_entry_renderer} in {@code ui-entry.c}), and so is an unknown {@code sign:}
     * ({@code parse_renderer_sign} in {@code ui-entry-renderers.c}).
     *
     * <p>Function loaders coded on 270102, commented in full on 270102.
     */
    static Stream<FailureCase> loaders() {
        return Stream.of(
                new FailureCase("ui_entry_renderer.txt", UIDataLoader::loadUIEntryRenderers,
                        "name:x\ncode:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\nsign:BOGUS\n"),
                new FailureCase("ui_entry_base.txt", UIDataLoader::loadUIEntryBases,
                        "name:x\nrenderer:no_such_renderer\ncombine:ADD\ncategory:abilities\n"
                                + "flags:TIMED_AS_AUX\ndesc:text\n"),
                new FailureCase("ui_entry.txt", UIDataLoader::loadUIEntries,
                        "name:x\nrenderer:no_such_renderer\n"));
    }

    /**
     * C's {@code parse_file} returns {@code PARSE_ERROR_NO_FILE_FOUND} for a missing file and
     * {@code run_parser} quits ({@code datafile.c}).
     *
     * <p>Function aMissingFileStopsTheLoad coded on 270102, commented in full on 270102.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("loaders")
    void aMissingFileStopsTheLoad(FailureCase failure, @TempDir Path dir) {
        assertLoadFails(IOException.class, failure, dir);
    }

    /**
     * C's {@code parser_parse} ({@code parser.c}) refuses a directive it does not know, and
     * {@code run_parser} quits.
     *
     * <p>Function aSyntaxErrorStopsTheLoad coded on 270102, commented in full on 270102.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("loaders")
    void aSyntaxErrorStopsTheLoad(FailureCase failure, @TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve(failure.file()), "nonsense:1\n");

        assertLoadFails(ParseCancellationException.class, failure, dir);
    }

    /**
     * A handler that returns an error ends {@code parse_file}, and {@code run_parser} quits. The
     * assembler's exception must come out as it was thrown, naming the file.
     *
     * <p>Function aRefusedRecordStopsTheLoad coded on 270102, commented in full on 270102.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("loaders")
    void aRefusedRecordStopsTheLoad(FailureCase failure, @TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve(failure.file()), failure.refusedRecord());

        Throwable thrown = assertLoadFails(DataFileParseException.class, failure, dir);

        assertTrue(thrown.getMessage().contains(failure.file()), thrown.getMessage());
    }

    /**
     * C checks no record count: {@code parse_file} ({@code datafile.c}) returns success for a file
     * holding only comments, so the renderer and base parsers end with nothing loaded.
     *
     * <p>Function rendererAndBaseFilesWithNoRecordsRegisterEmptyLists coded on 270102, commented in
     * full on 270102.
     */
    @Test
    void rendererAndBaseFilesWithNoRecordsRegisterEmptyLists(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("ui_entry_renderer.txt"), "# no records\n");
        Files.writeString(dir.resolve("ui_entry_base.txt"), "# no records\n");
        List<UIEntryRenderer> savedRenderers = safely(UIRegistry::getUIEntryRenderers);
        List<UIEntry> savedEntries = safely(UIRegistry::getUIEntries);
        String savedGamedata = AngbandDirs.ANGBAND_DIRS.GAMEDATA.getPath();
        try {
            AngbandDirs.ANGBAND_DIRS.GAMEDATA.setPath(dir + File.separator);

            UIDataLoader.loadUIEntryRenderers();
            UIDataLoader.loadUIEntryBases();

            assertTrue(UIRegistry.getUIEntryRenderers().isEmpty());
            assertTrue(UIRegistry.getUIEntries().isEmpty());
        } finally {
            AngbandDirs.ANGBAND_DIRS.GAMEDATA.setPath(savedGamedata);
            UIRegistry.setUIEntryRenderers(savedRenderers);
            UIRegistry.setUIEntries(savedEntries);
        }
    }

    /**
     * C keeps both files' records in the one {@code entries[]}, so a {@code ui_entry.txt} with no
     * records still leaves the base entries there, and {@code finish_parse_ui_entry}
     * ({@code ui-entry.c}) finishes them.
     *
     * <p>Function anEntryFileWithNoRecordsStillFinishesTheBaseEntries coded on 270102, commented in
     * full on 270102.
     */
    @Test
    void anEntryFileWithNoRecordsStillFinishesTheBaseEntries(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("ui_entry.txt"), "# no records\n");
        List<UIEntryRenderer> savedRenderers = safely(UIRegistry::getUIEntryRenderers);
        List<UIEntry> savedEntries = safely(UIRegistry::getUIEntries);
        String savedGamedata = AngbandDirs.ANGBAND_DIRS.GAMEDATA.getPath();
        try {
            UIDataLoader.loadUIEntryRenderers();
            UIDataLoader.loadUIEntryBases();
            AngbandDirs.ANGBAND_DIRS.GAMEDATA.setPath(dir + File.separator);

            UIDataLoader.loadUIEntries();

            assertEquals(3, UIRegistry.getUIEntries().size());
            for (UIEntry base : UIRegistry.getUIEntries()) {
                assertTrue(base.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY), base.getName());
                assertEquals(base.getName(), base.getLabel());
                assertEquals(base.getName().substring(0, 10), base.getShortenedLabel(9));
                for (UIEntryCategory category : base.getCategories()) {
                    assertTrue(category.isPrioritySet(), base.getName() + " " + category.getName());
                }
            }
        } finally {
            AngbandDirs.ANGBAND_DIRS.GAMEDATA.setPath(savedGamedata);
            UIRegistry.setUIEntryRenderers(savedRenderers);
            UIRegistry.setUIEntries(savedEntries);
        }
    }

    /**
     * Runs a loader against {@code dir} and checks that it throws {@code expected} and leaves both
     * registry lists as they were. The gamedata path and the registry are put back afterwards.
     *
     * <p>Function assertLoadFails coded on 270102, commented in full on 270102.
     *
     * @return what the loader threw
     */
    private static Throwable assertLoadFails(Class<? extends Throwable> expected, FailureCase failure, Path dir) {
        List<UIEntryRenderer> savedRenderers = safely(UIRegistry::getUIEntryRenderers);
        List<UIEntry> savedEntries = safely(UIRegistry::getUIEntries);
        String savedGamedata = AngbandDirs.ANGBAND_DIRS.GAMEDATA.getPath();
        try {
            UIDataLoader.loadUIEntryRenderers();
            List<UIEntryRenderer> renderersBefore = List.copyOf(UIRegistry.getUIEntryRenderers());
            List<UIEntry> entriesBefore = List.of(entry("already_there", "label", null, null, 0, List.of()));
            UIRegistry.setUIEntries(entriesBefore);
            AngbandDirs.ANGBAND_DIRS.GAMEDATA.setPath(dir + File.separator);

            Throwable thrown = assertThrows(expected, failure.loader()::load);

            assertEquals(renderersBefore, UIRegistry.getUIEntryRenderers());
            assertEquals(entriesBefore, UIRegistry.getUIEntries());
            return thrown;
        } catch (IOException e) {
            return fail("the shipped renderers would not load", e);
        } finally {
            AngbandDirs.ANGBAND_DIRS.GAMEDATA.setPath(savedGamedata);
            UIRegistry.setUIEntryRenderers(savedRenderers);
            UIRegistry.setUIEntries(savedEntries);
        }
    }

    private static <T> List<T> safely(java.util.function.Supplier<List<T>> getter) {
        try {
            return getter.get();
        } catch (NullPointerException unloaded) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<UIEntry> finalPass(List<UIEntry> entries) throws Exception {
        return (List<UIEntry>) finalPassMethod().invoke(null, entries);
    }

    private static void fillOutShortened(UIEntry entry) throws Exception {
        fillOutShortenedMethod().invoke(null, entry);
    }

    private static UIEntry entry(String name, String label, String label5, String label2,
                                 int priorityNum, List<UIEntryCategory> categories) {
        return new UIEntry(name, null, null, StatElemType.NONE, null, null, categories,
                priorityNum, null, new Flag<>(ChannelEntryFlag.class), "d", label, label5, label2);
    }

    /**
     * The regression case for the bug {@code UIEntryAssembler}'s create path had: a category left
     * with {@code priority_set=false} (as every category copied from a template that
     * left it unset is - see {@code UIEntryAssembler}'s {@code parseEachEntry}) must still pick up the entry's real default priority
     * here, matching C's {@code if (! entries[i]->categories[j].priority_set)} backfill
     * ({@code finish_parse_ui_entry} in {@code ui-entry.c}).
     */
    @Test
    void finalPassBackfillsAnUnsetCategoryPriorityFromTheEntrysDefault() throws Exception {
        UIEntryCategory unset = new UIEntryCategory("CHAR_SCREEN1", 0, false);
        UIEntry pblind = entry("pblind_ui_compact_0", "Blindess resistance", "pBlnd", null,
                -1, List.of(unset));

        finalPass(List.of(pblind));

        assertTrue(unset.isPrioritySet());
        assertEquals(-1, unset.getPriority(),
                "an unset category must take the entry's own default_priority, not be left at 0");
    }

    /**
     * The other half of the same C condition: a category whose priority was already explicitly set
     * (by its own {@code category:}/{@code priority:} pair) must survive {@code finalPass} untouched,
     * even when the entry's default priority differs.
     */
    @Test
    void finalPassLeavesAnAlreadySetCategoryPriorityUntouched() throws Exception {
        UIEntryCategory alreadySet = new UIEntryCategory("resistances", 7, true);
        UIEntry withOwnPriority = entry("t", "label", null, null, -1, List.of(alreadySet));

        finalPass(List.of(withOwnPriority));

        assertEquals(7, alreadySet.getPriority());
        assertTrue(alreadySet.isPrioritySet());
    }

    @Test
    void finalPassOnlyBackfillsTheCategoriesThatAreUnset() throws Exception {
        UIEntryCategory unset = new UIEntryCategory("CHAR_SCREEN1", 0, false);
        UIEntryCategory alreadySet = new UIEntryCategory("abilities", 3, true);
        UIEntry mixed = entry("t", "label", null, null, -5, List.of(unset, alreadySet));

        finalPass(List.of(mixed));

        assertEquals(-5, unset.getPriority());
        assertEquals(3, alreadySet.getPriority(), "an already-set category must not be overwritten");
    }

    /**
     * Matches C's {@code if (entries[i]->nlabel == 0)} in {@code finish_parse_ui_entry}
     * ({@code ui-entry.c}): an entry whose data-file record never set {@code label:} falls back to
     * its own name.
     */
    @Test
    void finalPassDefaultsAnEmptyLabelToTheEntrysName() throws Exception {
        UIEntry noLabel = entry("regen_ui_compact_0", "", null, null, 0, List.of());

        finalPass(List.of(noLabel));

        assertEquals("regen_ui_compact_0", noLabel.getLabel());
    }

    /**
     * {@code resist_ui_compact_0<POIS>} ({@code [C] lib/gamedata/ui_entry.txt}) sets {@code label5}
     * but no other shortened width, so every other width must cascade from whichever set width is
     * nearest, or the full label past the last one - matching {@code fill_out_shortened}'s search
     * ({@code ui-entry.c}).
     */
    @Test
    void fillOutShortenedCascadesFromTheNearestLongerAbbreviationOrTheFullLabel() throws Exception {
        UIEntry poison = entry("resist_ui_compact_0<POIS>", "Poison", "Pois", null, 0, List.of());

        fillOutShortened(poison);

        assertEquals("P", poison.getShortenedLabel(0), "index 0 truncates the nearest source to 1 char");
        assertEquals("Po", poison.getShortenedLabel(1), "label2 (index 1) truncates \"Pois\" to 2 chars");
        assertEquals("Poi", poison.getShortenedLabel(2));
        assertEquals("Pois", poison.getShortenedLabel(3), "index 3 takes \"Pois\" whole, at its own width");
        assertEquals("Pois", poison.getShortenedLabel(4), "the explicitly-set label5 is left untouched");
        assertEquals("Poison", poison.getShortenedLabel(5),
                "past the last set width, the cascade falls back to the full label");
        assertEquals("Poison", poison.getShortenedLabel(9));
    }

    /**
     * C's {@code finish_parse_ui_entry} keeps the label when {@code nlabel != 0}.
     */
    @Test
    void finalPassKeepsAnExistingLabel() throws Exception {
        UIEntry labelled = entry("some_name", "Real Label", null, null, 0, List.of());

        finalPass(List.of(labelled));

        assertEquals("Real Label", labelled.getLabel());
    }

    /**
     * C fills the label from the name <em>before</em> calling {@code fill_out_shortened}, so an
     * entry with no label at all must derive every shortened width from its name.
     */
    @Test
    void finalPassFillsTheLabelBeforeTheShortenedLabelsAreDerived() throws Exception {
        UIEntry bare = entry("regen", "", null, null, 0, List.of());

        finalPass(List.of(bare));

        assertEquals("regen", bare.getLabel());
        assertEquals("r", bare.getShortenedLabel(0));
        assertEquals("re", bare.getShortenedLabel(1));
        assertEquals("regen", bare.getShortenedLabel(4));
        assertEquals("regen", bare.getShortenedLabel(9), "the name is shorter than 10, so it is not padded");
    }

    /**
     * Every entry is finished, in order, and the same objects come back.
     */
    @Test
    void finalPassReturnsEveryEntryInOrderAsTheSameObjects() throws Exception {
        UIEntry first = entry("a", "", null, null, 1, List.of());
        UIEntry second = entry("b", "B", null, null, 2, List.of());

        List<UIEntry> out = finalPass(List.of(first, second));

        assertEquals(2, out.size());
        assertSame(first, out.get(0));
        assertSame(second, out.get(1));
    }

    @Test
    void finalPassOfAnEmptyListIsEmpty() throws Exception {
        assertTrue(finalPass(List.of()).isEmpty());
    }

    /**
     * C's {@code (n < i + 1) ? n : i + 1}: a source shorter than the width is copied whole, never
     * padded.
     */
    @Test
    void fillOutShortenedNeverPadsALabelShorterThanTheWidth() throws Exception {
        UIEntry shortLabel = entry("t", "Pox", null, null, 0, List.of());

        fillOutShortened(shortLabel);

        assertEquals("P", shortLabel.getShortenedLabel(0));
        assertEquals("Po", shortLabel.getShortenedLabel(1));
        assertEquals("Pox", shortLabel.getShortenedLabel(2));
        assertEquals("Pox", shortLabel.getShortenedLabel(3));
        assertEquals("Pox", shortLabel.getShortenedLabel(9));
    }

    /**
     * Widths fill in ascending order in C, so a filled lower width is never a source for a higher
     * one: with only label2 set, widths above it come from the full label, not from "Po".
     */
    @Test
    void fillOutShortenedTakesHigherWidthsFromTheFullLabelNotFromAFilledLowerOne() throws Exception {
        UIEntry entry = entry("t", "Poison", null, "Xy", 0, List.of());

        fillOutShortened(entry);

        assertEquals("X", entry.getShortenedLabel(0), "index 0 cascades from the nearest longer set label, \"Xy\"");
        assertEquals("Xy", entry.getShortenedLabel(1));
        assertEquals("Poi", entry.getShortenedLabel(2));
        assertEquals("Poison", entry.getShortenedLabel(5));
    }

    /**
     * An empty string counts as unset, matching {@code nshortened[i] == 0}.
     */
    @Test
    void fillOutShortenedTreatsAnEmptyStringAsUnset() throws Exception {
        UIEntry entry = entry("t", "Label", "", "", 0, List.of());

        fillOutShortened(entry);

        assertEquals("La", entry.getShortenedLabel(1));
        assertEquals("Label", entry.getShortenedLabel(4));
    }

    @Test
    void fillOutShortenedLeavesAnAlreadySetWidthUntouched() throws Exception {
        UIEntry entry = entry("t", "Label", null, "Lb", 0, List.of());

        fillOutShortened(entry);

        assertEquals("Lb", entry.getShortenedLabel(1), "an explicitly-set label2 must not be recomputed");
    }

    /**
     * C's {@code finish_parse_ui_entry} converts the name with
     * {@code text_mbstowcs(label, name, MAX_ENTRY_LABEL)} ({@code MAX_ENTRY_LABEL} is 80), so a name of
     * 79 or 80 characters becomes the label whole and one of 81 or 100 is cut to its first 80.
     */
    @Test
    void finalPassCutsANameUsedAsALabelToEightyCharacters() throws Exception {
        for (int length : new int[]{79, 80, 81, 100}) {
            String name = "a".repeat(length);
            UIEntry noLabel = entry(name, "", null, null, 0, List.of());

            finalPass(List.of(noLabel));

            assertEquals(Math.min(length, 80), noLabel.getLabel().length(), "name length " + length);
            assertEquals(name.substring(0, Math.min(length, 80)), noLabel.getLabel());
        }
    }

    /** The cut keeps the first 80 characters, not the last: C copies from the start of the name. */
    @Test
    void finalPassKeepsTheStartOfALongName() throws Exception {
        String name = "x".repeat(80) + "TAIL";
        UIEntry noLabel = entry(name, "", null, null, 0, List.of());

        finalPass(List.of(noLabel));

        assertEquals("x".repeat(80), noLabel.getLabel());
    }

    /** The cut applies only to the name fallback: a label the data file set is never replaced by it. */
    @Test
    void finalPassDoesNotTouchALabelThatWasSetWhateverTheNameLength() throws Exception {
        UIEntry labelled = entry("n".repeat(100), "Lbl", null, null, 0, List.of());

        finalPass(List.of(labelled));

        assertEquals("Lbl", labelled.getLabel());
    }

    /** Shortened labels are derived from the cut label: index 0 is one character, index 9 is ten. */
    @Test
    void finalPassDerivesShortenedLabelsFromTheCutLabel() throws Exception {
        UIEntry noLabel = entry("abcdefghijklmnop".repeat(10), "", null, null, 0, List.of());

        finalPass(List.of(noLabel));

        assertEquals("a", noLabel.getShortenedLabel(0));
        assertEquals("abcdefghij", noLabel.getShortenedLabel(9));
    }

    /**
     * A character above {@code U+FFFF}: one {@code wchar_t} to C on Linux, two {@code char}s to Java.
     *
     * <p>Field WIDE coded on 270101, commented in full on 270101.
     */
    private static final String WIDE = "\uD83D\uDE00";

    /**
     * {@code finish_parse_ui_entry} cuts a name used as a label with
     * {@code text_mbstowcs(label, name, MAX_ENTRY_LABEL)}, which counts whole characters: one above
     * {@code U+FFFF} in the 80th place is kept whole, and the 81st character is dropped.
     *
     * <p>Function finalPassCutsANameUsedAsALabelByWholeCharacters coded on 270101, commented in full on
     * 270101.
     */
    @Test
    void finalPassCutsANameUsedAsALabelByWholeCharacters() throws Exception {
        String wideLast = "a".repeat(79) + WIDE;
        UIEntry eighty = entry(wideLast, "", null, null, 0, List.of());
        UIEntry eightyOne = entry(wideLast + "b", "", null, null, 0, List.of());

        finalPass(List.of(eighty, eightyOne));

        assertEquals(wideLast, eighty.getLabel());
        assertEquals(wideLast, eightyOne.getLabel());
    }

    /**
     * {@code fill_out_shortened} copies N {@code wchar_t}s into slot N - 1, so every slot holds whole
     * characters, whether they come from the full label or from a longer shortened label.
     *
     * <p>Function fillOutShortenedCutsByWholeCharacters coded on 270101, commented in full on 270101.
     */
    @Test
    void fillOutShortenedCutsByWholeCharacters() throws Exception {
        UIEntry fromLabel = entry("t", WIDE + "Fire", null, null, 0, List.of());
        UIEntry fromLabel5 = entry("t", "Fire", WIDE + "ab" + WIDE + "c", null, 0, List.of());

        fillOutShortened(fromLabel);
        fillOutShortened(fromLabel5);

        assertEquals(WIDE, fromLabel.getShortenedLabel(0));
        assertEquals(WIDE + "F", fromLabel.getShortenedLabel(1));
        assertEquals(WIDE + "Fire", fromLabel.getShortenedLabel(9));
        assertEquals(WIDE, fromLabel5.getShortenedLabel(0));
        assertEquals(WIDE + "ab" + WIDE, fromLabel5.getShortenedLabel(3));
    }
}
