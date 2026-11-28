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

package uk.co.jackoftradesltd.middle.cave;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.PitRoomType;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterRace;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterSpell;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link PitProfile}, the Java form of C's {@code struct pit_profile}
 * ({@code generate.h}).
 *
 * <p>The class is a plain holder, so the risk is in the constructor: it takes two same-typed race
 * flag sets, two same-typed spell flag sets and four {@code int}s in a row, and a swapped pair would
 * compile. Every test builds the profile with a different value in each slot and reads each one back
 * through its own getter. The field meanings, and which of {@code mon_pit_hook} and
 * {@code set_pit_type} reads each, are taken from {@code generate.h} and {@code gen-room.c}; the
 * {@code 100 / pct} convention for the innate frequency is from {@code parse_pit_innate_freq} in
 * {@code mon-init.c}. The data-file path ({@code pit.txt} to {@link PitProfile}) is covered by
 * {@code PitReaderTest} and {@code PitAssemblerTest}.
 *
 * @author Rowan Crowther
 */
class PitProfileTest {

    /** The required race flags, deliberately different from {@link #forbiddenFlags()}. */
    private static Flag<MonsterRaceFlag> requiredFlags() {
        return new Flag<>(MonsterRaceFlag.class, MonsterRaceFlag.RF_ANIMAL);
    }

    /** The forbidden race flags, deliberately different from {@link #requiredFlags()}. */
    private static Flag<MonsterRaceFlag> forbiddenFlags() {
        return new Flag<>(MonsterRaceFlag.class, MonsterRaceFlag.RF_EVIL, MonsterRaceFlag.RF_UNDEAD);
    }

    /** The required spell flags, deliberately different from {@link #forbiddenSpells()}. */
    private static Flag<MonsterSpell> requiredSpells() {
        return new Flag<>(MonsterSpell.class, MonsterSpell.RSF_ARROW);
    }

    /** The forbidden spell flags, deliberately different from {@link #requiredSpells()}. */
    private static Flag<MonsterSpell> forbiddenSpells() {
        return new Flag<>(MonsterSpell.class, MonsterSpell.RSF_BLINK, MonsterSpell.RSF_BOLT);
    }

    /**
     * A profile with a different value in every constructor slot: 12 / 7 / 33 / 4 for the four ints
     * so none can stand in for another.
     */
    private static PitProfile profile(List<MonsterBase> bases, List<ColourEnum> colours,
                                      List<MonsterRace> banned) {
        return new PitProfile("Test pit", PitRoomType.PIT_TYPE_NEST, 12, 7, 33,
                requiredFlags(), forbiddenFlags(), 4, requiredSpells(), forbiddenSpells(),
                bases, colours, banned);
    }

    @Test
    void everyConstructorArgumentComesBackThroughItsOwnGetter() {
        List<MonsterBase> bases = new ArrayList<>(List.of(new MonsterBase("ORC_BASE")));
        List<ColourEnum> colours = new ArrayList<>(List.of(ColourEnum.COLOUR_RED));
        List<MonsterRace> banned = new ArrayList<>(List.of(new MonsterRace()));

        PitProfile pit = profile(bases, colours, banned);

        assertEquals("Test pit", pit.getName());
        assertEquals(PitRoomType.PIT_TYPE_NEST, pit.getRoomType());
        assertEquals(12, pit.getAve(), "ave is the 'level' on the alloc: line");
        assertEquals(7, pit.getRarity(), "rarity is the 'rarity' on the alloc: line");
        assertEquals(33, pit.getObjectRarity());
        assertEquals(4, pit.getFreqInnate());
        assertSame(bases, pit.getBases());
        assertSame(colours, pit.getColours());
        assertSame(banned, pit.getForbiddenMonsters());
    }

    @Test
    void requiredAndForbiddenRaceFlagsAreNotSwapped() {
        PitProfile pit = profile(List.of(), List.of(), List.of());

        // flags -> flags-req, forbidden_flags -> flags-ban
        assertTrue(pit.getFlags().has(MonsterRaceFlag.RF_ANIMAL));
        assertEquals(1, pit.getFlags().count());
        assertTrue(pit.getForbiddenFlags().has(MonsterRaceFlag.RF_EVIL));
        assertTrue(pit.getForbiddenFlags().has(MonsterRaceFlag.RF_UNDEAD));
        assertEquals(2, pit.getForbiddenFlags().count());
        assertFalse(pit.getFlags().has(MonsterRaceFlag.RF_EVIL));
        assertFalse(pit.getForbiddenFlags().has(MonsterRaceFlag.RF_ANIMAL));
    }

    @Test
    void requiredAndForbiddenSpellFlagsAreNotSwapped() {
        PitProfile pit = profile(List.of(), List.of(), List.of());

        // spell_flags -> spell-req, forbidden_spell_flags -> spell-ban
        assertTrue(pit.getSpellsFlags().has(MonsterSpell.RSF_ARROW));
        assertEquals(1, pit.getSpellsFlags().count());
        assertTrue(pit.getForbiddenSpellFlags().has(MonsterSpell.RSF_BLINK));
        assertTrue(pit.getForbiddenSpellFlags().has(MonsterSpell.RSF_BOLT));
        assertEquals(2, pit.getForbiddenSpellFlags().count());
        assertFalse(pit.getSpellsFlags().has(MonsterSpell.RSF_BLINK));
        assertFalse(pit.getForbiddenSpellFlags().has(MonsterSpell.RSF_ARROW));
    }

    @Test
    void theFlagSetsAreHeldNotCopied() {
        Flag<MonsterRaceFlag> required = requiredFlags();
        PitProfile pit = new PitProfile("p", PitRoomType.PIT_TYPE_PIT, 1, 1, 1, required,
                forbiddenFlags(), 0, requiredSpells(), forbiddenSpells(), List.of(), List.of(), List.of());

        assertSame(required, pit.getFlags(), "the constructor stores what it is given");
    }

    /**
     * C's finish_parse_pit gives a pit with no innate-freq: line the zero that mem_zalloc leaves, and
     * mon_pit_hook rejects a race only when race->freq_innate is below it, so 0 rejects nothing.
     */
    @Test
    void aPitWithNoInnateFreqHoldsZero() {
        PitProfile pit = new PitProfile("p", PitRoomType.PIT_TYPE_PIT, 1, 1, 1, requiredFlags(),
                forbiddenFlags(), 0, requiredSpells(), forbiddenSpells(), List.of(), List.of(), List.of());

        assertEquals(0, pit.getFreqInnate());
    }

    /**
     * parse_pit_innate_freq stores 100 / pct, with pct in 1..100. 100% gives 1, 25% gives 4, 30% gives
     * 3 (integer division) and 1% gives 100; the holder keeps whatever the caller worked out.
     */
    @Test
    void theInnateFreqIsStoredAsGiven() {
        int[][] pctToStored = {{100, 1}, {25, 4}, {30, 3}, {1, 100}};
        for (int[] row : pctToStored) {
            PitProfile pit = new PitProfile("p", PitRoomType.PIT_TYPE_PIT, 1, 1, 1, requiredFlags(),
                    forbiddenFlags(), 100 / row[0], requiredSpells(), forbiddenSpells(), List.of(),
                    List.of(), List.of());

            assertEquals(row[1], pit.getFreqInnate(), "innate-freq:" + row[0]);
        }
    }

    /**
     * parse_pit_mon_base, parse_pit_color and parse_pit_mon_ban push at the head, so the list C walks
     * is the reverse of the file; the holder must hand back the order it was given.
     */
    @Test
    void listsKeepTheOrderTheyWereGiven() {
        MonsterBase first = new MonsterBase("FIRST");
        MonsterBase second = new MonsterBase("SECOND");
        List<MonsterBase> bases = Arrays.asList(second, first);
        List<ColourEnum> colours = Arrays.asList(ColourEnum.COLOUR_ORANGE, ColourEnum.COLOUR_RED);

        PitProfile pit = profile(bases, colours, List.of());

        assertEquals(List.of(second, first), pit.getBases());
        assertEquals(List.of(ColourEnum.COLOUR_ORANGE, ColourEnum.COLOUR_RED), pit.getColours());
    }

    /**
     * parse_pit_mon_ban stores whatever lookup_monster returns, NULL included, so a mon-ban: line
     * naming no monster is still an entry on C's list. The Java list keeps the null entry.
     */
    @Test
    void aNullForbiddenMonsterEntryIsKept() {
        MonsterRace real = new MonsterRace();
        List<MonsterRace> banned = Arrays.asList(null, real);

        PitProfile pit = profile(List.of(), List.of(), banned);

        assertEquals(2, pit.getForbiddenMonsters().size());
        assertNull(pit.getForbiddenMonsters().get(0));
        assertSame(real, pit.getForbiddenMonsters().get(1));
    }

    /**
     * mon_pit_hook treats an empty bases or colors list as "any", because C tests the list pointer
     * for NULL. An empty Java list is that same state and must be handed back as empty, not null.
     */
    @Test
    void emptyListsComeBackEmptyNotNull() {
        PitProfile pit = profile(List.of(), List.of(), List.of());

        assertNotNull(pit.getBases());
        assertTrue(pit.getBases().isEmpty());
        assertNotNull(pit.getColours());
        assertTrue(pit.getColours().isEmpty());
        assertNotNull(pit.getForbiddenMonsters());
        assertTrue(pit.getForbiddenMonsters().isEmpty());
    }

    @Test
    void everyRoomTypeIsHeld() {
        for (PitRoomType type : PitRoomType.values()) {
            PitProfile pit = new PitProfile("p", type, 1, 1, 1, requiredFlags(), forbiddenFlags(), 0,
                    requiredSpells(), forbiddenSpells(), List.of(), List.of(), List.of());

            assertEquals(type, pit.getRoomType());
        }
    }
}
