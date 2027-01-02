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

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.StatElemType;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;
import uk.co.jackoftradesltd.frontend.ui.entrybase.assembler.UIEntryBaseAssembler;
import uk.co.jackoftradesltd.frontend.ui.entrybase.assembler.UIEntryBaseParseRecord;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.reader.UIEntryRendererReader;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link UIEntryBaseAssembler} (grammar-suite assembler track).
 *
 * <p>These construct {@link UIEntryBaseParseRecord}s directly (no grammar/reader), so they exercise
 * the assembler in isolation: {@code renderer} resolution against the {@link UIRegistry} renderer
 * registry, {@code combine} enum resolution, and stop-the-load (a record whose renderer or
 * combiner fails to resolve ends the load with a {@link DataFileParseException}, as in C).
 *
 * <p>The assembler reaches into {@code UIRegistry.getUIEntryRenderer}, which needs the renderer
 * registry populated. In the game {@code UILoop} does that, through {@code UIDataLoader}. Here
 * {@link #seedRenderers()} reads the real renderer file and registers it with
 * {@link UIRegistry#setUIEntryRenderers}, so the test does not depend on the game's start-up, and
 * {@link #restoreRenderers()} puts back what was there.
 *
 * <p>Class UIEntryBaseAssemblerTest coded before 270101, updated on 270101 for how the renderers are
 * registered.
 *
 * @author Rowan Crowther
 */
class UIEntryBaseAssemblerTest {

    /**
     * A renderer name that exists in the real ui_entry_renderer.txt.
     */
    private static final String KNOWN_RENDERER = "char_screen1_flag_renderer";

    /**
     * A second renderer name from the real ui_entry_renderer.txt, for a record that changes it.
     *
     * <p>Field OTHER_RENDERER coded on 270101, commented in full on 270101.
     */
    private static final String OTHER_RENDERER = "char_screen1_numeric_as_sign_renderer";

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
     * <p>Function seedRenderers coded before 270101, commented in full on 270101, updated on 270101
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

    private static UIEntryBaseParseRecord rec(String name, String renderer, String combine,
                                              String flags, String desc, List<String> categories) {
        return new UIEntryBaseParseRecord(name, renderer, combine, flags, desc, categories, 1);
    }

    /**
     * Assembles one record whose {@code name:} is on line 7 and returns the message of the error that
     * stops the load.
     *
     * <p>Function messageForRecordOnLine7 coded on 270101, commented in full on 270101.
     */
    private static String messageForRecordOnLine7(String renderer, String combine, String flags) {
        return assertThrows(DataFileParseException.class, () -> new UIEntryBaseAssembler().assemble(
                List.of(new UIEntryBaseParseRecord("t", renderer, combine, flags, "d", List.of("C"), 7)),
                "test.txt")).getMessage();
    }

    @Test
    void resolvesRendererAndCombineAndCarriesRawFieldsThrough() {
        List<UIEntry> out = new UIEntryBaseAssembler().assemble(
                List.of(rec("t", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "some desc",
                        List.of("CHAR_SCREEN1", "abilities"))),
                "test.txt");

        assertEquals(1, out.size());
        UIEntry u = out.get(0);
        assertEquals("t", u.getName());
        assertTrue(u.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX));
        assertTrue(u.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY),
                "every base-file entry is template-only");
        // desc is not stored on the entry (C's parse_entry_desc never stores it either).
        assertEquals(CombinerName.LOGICAL_OR, u.getCombineType());
        assertEquals(KNOWN_RENDERER, u.getRenderer().getName());
        assertEquals(List.of("CHAR_SCREEN1", "abilities"),
                u.getCategories().stream().map(UIEntryCategory::getName).toList());
    }

    /**
     * C's {@code parse_entry_renderer} returns {@code PARSE_ERROR_INVALID_VALUE} for a name with no
     * renderer, which ends the load. Here the assembler stops with a {@link DataFileParseException}
     * naming the record's line and the file.
     */
    @Test
    void unknownRendererStopsTheLoad() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new UIEntryBaseAssembler().assemble(
                        List.of(rec("t", "no_such_renderer", "LOGICAL_OR", "F", "d", List.of("C"))), "test.txt"));

        assertTrue(thrown.getMessage().contains("no_such_renderer"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("test.txt"), thrown::getMessage);
    }

    /** An unknown {@code combine:} name ends the load, as C's {@code PARSE_ERROR_INVALID_VALUE} does. */
    @Test
    void invalidCombineStopsTheLoad() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new UIEntryBaseAssembler().assemble(
                        List.of(rec("t", KNOWN_RENDERER, "BOGUS", "F", "d", List.of("C"))), "test.txt"));

        assertTrue(thrown.getMessage().contains("illegal combiner name value: BOGUS"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
    }

    /**
     * {@code NONE} is a constant here but has no row in C's {@code combiners[]}, so
     * {@code ui_entry_combiner_lookup} returns zero for it and {@code parse_entry_combine} refuses
     * the line like any unknown name.
     *
     * <p>Function theNoneSentinelIsNotACombineName coded on 261229, commented in full on 261229.
     */
    @Test
    void theNoneSentinelIsNotACombineName() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new UIEntryBaseAssembler().assemble(
                        List.of(rec("t", KNOWN_RENDERER, "NONE", "TIMED_AS_AUX", "d", List.of("C"))), "test.txt"));

        assertTrue(thrown.getMessage().contains("illegal combiner name value: NONE"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
    }

    /**
     * C's {@code parse_entry_flags} returns {@code PARSE_ERROR_INVALID_FLAG} for a name with no row in
     * {@code entry_flags[]}. {@code TEMPLATE_ONLY} is a real flag but has no row, so it is refused just
     * as an unknown name is.
     */
    @Test
    void aFlagNameOutsideCsTableStopsTheLoad() {
        for (String flag : List.of("BOGUS", "TEMPLATE_ONLY")) {
            DataFileParseException thrown = assertThrows(DataFileParseException.class,
                    () -> new UIEntryBaseAssembler().assemble(
                            List.of(rec("t", KNOWN_RENDERER, "LOGICAL_OR", flag, "d", List.of("C"))), "test.txt"),
                    flag);

            assertTrue(thrown.getMessage().contains("illegal flag value: " + flag), thrown::getMessage);
            assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
        }
    }

    /**
     * C's {@code parse_entry_flags} compares a name with {@code streq}, so only the exact text
     * {@code TIMED_AS_AUX} has a row in {@code entry_flags[]}; the same letters in another case, or
     * with this enum's own prefix, are refused.
     *
     * <p>Function aFlagNameInAnotherCaseStopsTheLoad coded on 270101, commented in full on 270101.
     */
    @Test
    void aFlagNameInAnotherCaseStopsTheLoad() {
        for (String flag : List.of("timed_as_aux", "Timed_As_Aux", "ENTRY_FLAG_TIMED_AS_AUX")) {
            String message = messageForRecordOnLine7(KNOWN_RENDERER, "LOGICAL_OR", flag);

            assertTrue(message.contains("illegal flag value: " + flag), message);
        }
    }

    /**
     * An error names the line of the record's {@code name:}, line 7 here. C reports the line it is
     * reading, so for a record in the usual order it would name line 8 for the renderer, 9 for the
     * combiner and a later one for the flag. Parked, in {@code docs/Parked.md}.
     *
     * <p>Function aBadLineIsReportedOnTheNameLineHereWhereCReportsItsOwnLine coded on 270101,
     * commented in full on 270101.
     */
    @Test
    void aBadLineIsReportedOnTheNameLineHereWhereCReportsItsOwnLine() {
        for (String message : List.of(
                messageForRecordOnLine7("no_such_renderer", "LOGICAL_OR", "TIMED_AS_AUX"),
                messageForRecordOnLine7(KNOWN_RENDERER, "BOGUS", "TIMED_AS_AUX"),
                messageForRecordOnLine7(KNOWN_RENDERER, "LOGICAL_OR", "BOGUS"))) {
            assertTrue(message.contains("line: 7 of file: test.txt"), message);
        }
    }

    /** C's first error ends the file, so a good record after a bad one does not rescue the load. */
    @Test
    void aBadRecordStopsTheLoadEvenWithAGoodOneAfterIt() {
        assertThrows(DataFileParseException.class, () -> new UIEntryBaseAssembler().assemble(
                List.of(rec("bad", KNOWN_RENDERER, "BOGUS", "F", "d", List.of("C")),
                        rec("good", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "d", List.of("C"))),
                "test.txt"));
    }

    // ---- the returned entry list parseEachEntry builds, mirroring hatch_embryo's -----------------
    // ---- no-parameterization branch and run_parse_ui_entry's post-base-file TEMPLATE_ONLY pass ----

    @Test
    void createPathReturnsATemplateOnlyEntryWithUnsetCategoryPriorities() {
        List<UIEntry> out = new UIEntryBaseAssembler().assemble(
                List.of(rec("good_flag_ui_compact_0", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX",
                        "desc", List.of("CHAR_SCREEN1", "abilities"))),
                "test.txt");

        assertEquals(1, out.size());
        UIEntry entry = out.get(0);
        assertEquals("good_flag_ui_compact_0", entry.getName());
        assertTrue(entry.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY),
                "every base-file entry is template-only, matching C's post-base-file OR pass");
        assertTrue(entry.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX));

        List<UIEntryCategory> categories = entry.getCategories();
        assertEquals(2, categories.size());
        for (UIEntryCategory category : categories) {
            // No priority: directive in ui_entry_base.txt, so every category is inserted
            // with priority_set=false, matching insert_embryo_category's call from
            // parse_entry_category (ui-entry.c) with a fresh embryo's psource_index=0 and
            // default_priority=0.
            assertFalse(category.isPrioritySet(), category.getName() + " should be unset");
            assertEquals(0, category.getPriority());
        }
    }

    @Test
    void aRepeatedNameMergesNewCategoriesIntoTheExistingEntryRatherThanDuplicatingIt() {
        List<UIEntry> out = new UIEntryBaseAssembler().assemble(
                List.of(rec("shared_name", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "d1",
                                List.of("CHAR_SCREEN1", "abilities")),
                        rec("shared_name", KNOWN_RENDERER, "ADD", "TIMED_AS_AUX", "d2",
                                List.of("abilities", "EQUIPCMP_SCREEN"))),
                "test.txt");

        // C's parse_entry_name goes on editing the entry it already has for a repeated name, so only
        // one entry should exist, not two.
        assertEquals(1, out.size(), "a repeated name should edit the existing entry, not duplicate it");

        UIEntry entry = out.get(0);
        // The second record's combiner replaces the first's, as parse_entry_combine assigns it
        // whether or not the entry existed.
        assertEquals(CombinerName.ADD, entry.getCombineType());

        // Categories not already present are added; ones already there are not duplicated -
        // matching parse_entry_category, which looks the name up before it inserts (ui-entry.c).
        List<String> categoryNames = entry.getCategories().stream().map(UIEntryCategory::getName).toList();
        assertEquals(3, categoryNames.size(), categoryNames::toString);
        assertTrue(categoryNames.containsAll(List.of("CHAR_SCREEN1", "abilities", "EQUIPCMP_SCREEN")));
    }

    /**
     * On a repeated name C's {@code parse_entry_renderer} replaces the renderer,
     * {@code parse_entry_flags} adds to the flags with {@code |=}, and {@code parse_entry_category}
     * adds a new category at the entry's default priority, 0, with {@code priority_set} false.
     * {@code run_parse_ui_entry} then marks the entry as a template like any other.
     *
     * <p>Function aRepeatedNameReplacesTheRendererAndKeepsTheFlags coded on 270101, commented in full
     * on 270101.
     */
    @Test
    void aRepeatedNameReplacesTheRendererAndKeepsTheFlags() {
        List<UIEntry> out = new UIEntryBaseAssembler().assemble(
                List.of(rec("shared_name", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "d1",
                                List.of("CHAR_SCREEN1")),
                        rec("between", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "d2",
                                List.of("CHAR_SCREEN1")),
                        rec("shared_name", OTHER_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "d3",
                                List.of("EQUIPCMP_SCREEN"))),
                "test.txt");

        assertEquals(List.of("shared_name", "between"), out.stream().map(UIEntry::getName).toList());

        UIEntry entry = out.get(0);
        assertEquals(OTHER_RENDERER, entry.getRenderer().getName());
        assertTrue(entry.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX));
        assertTrue(entry.entryFlagHas(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY));

        UIEntryCategory added = entry.getCategories().stream()
                .filter(c -> c.getName().equals("EQUIPCMP_SCREEN")).findFirst().orElseThrow();
        assertEquals(0, added.getPriority());
        assertFalse(added.isPrioritySet());
    }

    /**
     * C's {@code parse_entry_category} looks a category up before it inserts it, so one named twice in
     * a record is held once.
     *
     * <p>Function aCategoryNamedTwiceInOneRecordIsHeldOnce coded on 270101, commented in full on
     * 270101.
     */
    @Test
    void aCategoryNamedTwiceInOneRecordIsHeldOnce() {
        List<UIEntry> out = new UIEntryBaseAssembler().assemble(
                List.of(rec("t", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "d",
                        List.of("CHAR_SCREEN1", "abilities", "CHAR_SCREEN1"))),
                "test.txt");

        assertEquals(List.of("CHAR_SCREEN1", "abilities"),
                out.get(0).getCategories().stream().map(UIEntryCategory::getName).toList());
    }

    /**
     * C's {@code combiners[]} ({@code ui-entry-combiner.c}) has these nine rows, and
     * {@code parse_entry_combine} takes any of them.
     *
     * <p>Function everyNameInCsCombinerTableIsAccepted coded on 270101, commented in full on 270101.
     */
    @Test
    void everyNameInCsCombinerTableIsAccepted() {
        for (String combine : List.of("ADD", "BITWISE_OR", "FIRST", "LARGEST", "LAST", "LOGICAL_OR",
                "LOGICAL_OR_WITH_CANCEL", "RESIST_0", "SMALLEST")) {
            List<UIEntry> out = new UIEntryBaseAssembler().assemble(
                    List.of(rec("t", KNOWN_RENDERER, combine, "TIMED_AS_AUX", "d", List.of("C"))), "test.txt");

            assertEquals(combine, out.get(0).getCombineType().name());
        }
    }

    /**
     * {@code ui_entry_combiner_lookup} compares with {@code strcmp} and
     * {@code ui_entry_renderer_lookup} with {@code streq}, so a name in another case is unknown.
     *
     * <p>Function aCombinerOrRendererNameInAnotherCaseStopsTheLoad coded on 270101, commented in full
     * on 270101.
     */
    @Test
    void aCombinerOrRendererNameInAnotherCaseStopsTheLoad() {
        String combiner = messageForRecordOnLine7(KNOWN_RENDERER, "logical_or", "TIMED_AS_AUX");
        assertTrue(combiner.contains("illegal combiner name value: logical_or"), combiner);

        String shouted = KNOWN_RENDERER.toUpperCase(Locale.ROOT);
        String renderer = messageForRecordOnLine7(shouted, "LOGICAL_OR", "TIMED_AS_AUX");
        assertTrue(renderer.contains("illegal renderer name value: " + shouted), renderer);
    }

    /**
     * C stops at the first bad line, and a record's lines run renderer, combine, flags, so that is
     * the order in which several bad names are reported.
     *
     * <p>Function theFirstBadLineOfARecordIsTheOneReported coded on 270101, commented in full on
     * 270101.
     */
    @Test
    void theFirstBadLineOfARecordIsTheOneReported() {
        String all = messageForRecordOnLine7("no_such_renderer", "BOGUS", "BOGUS");
        assertTrue(all.contains("illegal renderer name value"), all);

        String lastTwo = messageForRecordOnLine7(KNOWN_RENDERER, "BOGUS", "BOGUS");
        assertTrue(lastTwo.contains("illegal combiner name value"), lastTwo);
    }

    /**
     * {@code parse_entry_name} starts an entry with default priority 0 and no label or shortened
     * labels, and {@code hatch_embryo} gives a record with no {@code parameter:} line a
     * {@code param_index} of -1. The labels are filled in later, by {@code finish_parse_ui_entry},
     * so here they are empty.
     *
     * <p>Function aNewEntryIsUnparameterizedAndUnlabelled coded on 270101, commented in full on
     * 270101.
     */
    @Test
    void aNewEntryIsUnparameterizedAndUnlabelled() {
        UIEntry entry = new UIEntryBaseAssembler().assemble(
                List.of(rec("t", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "d", List.of("C"))),
                "test.txt").get(0);

        assertEquals(StatElemType.NONE, entry.getStatOrElement());
        assertEquals(ElementEnum.ELEM_NONE, entry.getParameter());
        assertEquals(-1, entry.getStatParameter());
        assertEquals(0, entry.getDefaultPriority());
        assertEquals("", entry.getLabel());
        for (int index = 0; index < UIRegistry.MAX_SHORTENED; index++) {
            assertEquals("", entry.getShortenedLabel(index), "shortened label " + index);
        }
    }

    /**
     * {@code run_parse_ui_entry} goes on to {@code ui_entry.txt} when the base file holds no record,
     * with no entry made from it.
     *
     * <p>Function noRecordsMakeNoEntries coded on 270101, commented in full on 270101.
     */
    @Test
    void noRecordsMakeNoEntries() {
        assertTrue(new UIEntryBaseAssembler().assemble(List.of(), "test.txt").isEmpty());
    }

    /**
     * Registering the list is {@code UIDataLoader.loadUIEntryBases}'s job: {@code assemble} only
     * returns the entries and leaves {@link UIRegistry}'s list as it found it.
     */
    @Test
    void assembleDoesNotTouchTheRegistry() {
        List<UIEntry> before;
        try {
            before = UIRegistry.getUIEntries();
        } catch (NullPointerException unloaded) {
            before = null;
        }
        List<UIEntry> sentinel = new ArrayList<>();
        UIRegistry.setUIEntries(sentinel);
        try {
            List<UIEntry> out = new UIEntryBaseAssembler().assemble(
                    List.of(rec("t", KNOWN_RENDERER, "LOGICAL_OR", "TIMED_AS_AUX", "d", List.of("C"))),
                    "test.txt");

            assertEquals(1, out.size());
            assertTrue(UIRegistry.getUIEntries().isEmpty(), "assemble must not register its entries");
            assertTrue(sentinel.isEmpty(), "assemble must not add to the registry's list");
        } finally {
            UIRegistry.setUIEntries(before);
        }
    }
}
