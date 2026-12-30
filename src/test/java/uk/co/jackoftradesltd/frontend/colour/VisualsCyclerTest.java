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

package uk.co.jackoftradesltd.frontend.colour;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link VisualsCycler}. {@link VisualsCycler#getByGroupAndName} is the port of C's
 * {@code visuals_cycler_cycle_by_name} ({@code ui-visuals.c}); the two group accessors have no C
 * counterpart.
 *
 * <p>Expected values come from C: it finds the group with {@code streq}, then the cycle within that
 * group with {@code streq}, and returns {@code NULL} when either search finds nothing.
 *
 * <p>Class VisualsCyclerTest coded on 261230, commented in full on 261230, updated on
 * 261230 for the group accessors and empty names.
 *
 * @author Rowan Crowther
 */
class VisualsCyclerTest {

    private static final ColourCycle FANCY_FIRE = ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_RED));
    private static final ColourCycle FANCY_COLD = ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_WHITE));
    private static final ColourCycle FLICKER_FIRE = ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_ORANGE));

    private static final VisualsCycler CYCLER = new VisualsCycler(Map.of(
            "fancy", Map.of("fire", FANCY_FIRE, "cold", FANCY_COLD),
            "flicker", Map.of("fire", FLICKER_FIRE)));

    /** The name is searched only within its own group, so the two {@code fire} cycles stay apart. */
    @Test
    void aKnownGroupAndNameFindThatGroupsCycle() {
        assertSame(FANCY_FIRE, CYCLER.getByGroupAndName("fancy", "fire"));
        assertSame(FANCY_COLD, CYCLER.getByGroupAndName("fancy", "cold"));
        assertSame(FLICKER_FIRE, CYCLER.getByGroupAndName("flicker", "fire"));
    }

    /** {@code cold} exists, but in another group. */
    @Test
    void anUnknownNameInAKnownGroupIsNullAsInC() {
        assertNull(CYCLER.getByGroupAndName("flicker", "cold"));
    }

    /** C returns {@code NULL} before it looks for the name. */
    @Test
    void anUnknownGroupIsNullAsInC() {
        assertNull(CYCLER.getByGroupAndName("nogroup", "fire"));
    }

    /** C returns {@code NULL} at once for an empty group or name. */
    @Test
    void anEmptyGroupOrNameIsNullAsInC() {
        assertNull(CYCLER.getByGroupAndName("", "fire"));
        assertNull(CYCLER.getByGroupAndName("fancy", ""));
    }

    /** Each group holds the cycles filed under it and no others. */
    @Test
    void aGroupHoldsItsOwnCycles() {
        assertEquals(Map.of("fire", FANCY_FIRE, "cold", FANCY_COLD), CYCLER.getByGroup("fancy"));
        assertEquals(Map.of("fire", FLICKER_FIRE), CYCLER.getByGroup("flicker"));
        assertNull(CYCLER.getByGroup("nogroup"));
    }

    /** The order of the groups is not part of the contract. */
    @Test
    void theGroupsAreListedOnceEach() {
        assertEquals(2, CYCLER.getGroups().size());
        assertEquals(Set.of("fancy", "flicker"), Set.copyOf(CYCLER.getGroups()));
    }

    /** {@code streq} is exact. */
    @Test
    void theLookupIsCaseSensitiveAsInC() {
        assertNull(CYCLER.getByGroupAndName("Fancy", "fire"));
        assertNull(CYCLER.getByGroupAndName("fancy", "Fire"));
    }
}
