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

package uk.co.jackoftradesltd.channel.uichannel;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.testsupport.UIRegistryFixture;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins {@link UIEntrySpec} against the three members of C's {@code struct ui_entry}
 * ({@code ui-entry.c}) it carries: {@code name}, {@code combiner_index} and {@code flags}. The
 * expected values are read from the shipped {@code ui_entry_base.txt} and {@code ui_entry.txt} and
 * from what {@code run_parse_ui_entry} and {@code parse_entry_template} do to the flags.
 */
class UIEntrySpecTest {

    private static UIRegistryFixture.Saved saved;

    @BeforeAll
    static void loadEntries() throws IOException {
        saved = UIRegistryFixture.loadReal();
    }

    @AfterAll
    static void restoreEntries() {
        UIRegistryFixture.restore(saved);
    }

    private static UIEntrySpec spec(String name) {
        return GameConstants.entries.stream()
                .filter(s -> s.entryName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no spec named " + name));
    }

    private static void assertSpec(String name, CombinerName combiner, ChannelEntryFlag... flags) {
        UIEntrySpec spec = spec(name);
        assertEquals(combiner, spec.combinerName(), name);
        for (ChannelEntryFlag flag : ChannelEntryFlag.values()) {
            assertEquals(Set.of(flags).contains(flag), spec.entryFlags().has(flag), name + " " + flag);
        }
    }

    @Test
    void componentsAreCarriedUnchangedAndTheFlagsAreNotCopied() {
        Flag<ChannelEntryFlag> flags = new Flag<>(ChannelEntryFlag.class);

        UIEntrySpec spec = new UIEntrySpec("made_up<ACID>", CombinerName.ADD, flags);

        assertEquals("made_up<ACID>", spec.entryName());
        assertEquals(CombinerName.ADD, spec.combinerName());
        assertSame(flags, spec.entryFlags());
    }

    @Test
    void theBaseRecordsAreSentAndAreTheOnlyTemplateOnlyOnes() {
        Set<String> templates = GameConstants.entries.stream()
                .filter(s -> s.entryFlags().has(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY))
                .map(UIEntrySpec::entryName)
                .collect(Collectors.toSet());

        assertEquals(Set.of("good_flag_ui_compact_0", "other_flag_ui_compact_0",
                "numeric_as_sign_ui_0"), templates);
        assertSpec("good_flag_ui_compact_0", CombinerName.LOGICAL_OR,
                ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY, ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX);
        assertSpec("other_flag_ui_compact_0", CombinerName.LOGICAL_OR,
                ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY, ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX);
        assertSpec("numeric_as_sign_ui_0", CombinerName.ADD,
                ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY, ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX);
    }

    @Test
    void anEntryBuiltFromATemplateDropsTemplateOnlyAndKeepsTheRest() {
        assertSpec("pfear_ui_compact_0", CombinerName.LOGICAL_OR,
                ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX);
    }

    @Test
    void parameterisedEntriesAreSentUnderTheirTaggedNames() {
        assertSpec("stat_mod_ui_compact_0<STR>", CombinerName.ADD);
        assertSpec("resist_ui_compact_0<ACID>", CombinerName.RESIST_0,
                ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX);
    }

    @Test
    void namesAreUniqueAndMatchedExactly() {
        Set<String> names = new HashSet<>();
        for (UIEntrySpec spec : GameConstants.entries) {
            assertTrue(names.add(spec.entryName()), "repeated " + spec.entryName());
        }

        assertTrue(GameConstants.uiEntryExists("pfear_ui_compact_0"));
        assertFalse(GameConstants.uiEntryExists("PFEAR_ui_compact_0"));
        assertFalse(GameConstants.uiEntryExists("pfear_ui_compact"));
    }
}
