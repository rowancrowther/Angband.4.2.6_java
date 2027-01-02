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

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.enums.StatElemType;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the private finishing steps {@link UIDataLoader} still owns -
 * {@code finalPass} and {@code fillOutShortened} - checked against the C
 * original's whole-file finishing loop ({@code finish_parse_ui_entry} in
 * {@code ui-entry.c}).
 *
 * <p>The base-to-placeholder-entry conversion (C's {@code run_parse_ui_entry} post-base-file
 * {@code ENTRY_FLAG_TEMPLATE_ONLY} pass, in {@code ui-entry.c}) lives in
 * {@code UIEntryBaseAssembler.parseEachEntry}, which {@code UIEntryBaseAssemblerTest} exercises.
 * The one thing pinned here is that {@link UIDataLoader#loadUIEntryBases()} registers what that
 * assembler returns, since the assembler no longer does.
 *
 * <p>{@code finalPass} and {@code fillOutShortened} are private and static, so
 * each test reaches them through reflection rather than the public
 * {@code loadUIEntries()}, which would otherwise require a real gamedata file
 * and a fully populated {@link UIRegistry} just to reach this logic.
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
