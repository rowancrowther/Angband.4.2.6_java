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

package uk.co.jackoftradesltd.middle.monsters;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.frontend.colour.ColourCycle;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests for {@link MonsterRace#getColour(int)}, the port of C's
 * {@code visuals_cycler_get_attr_for_race} ({@code ui-visuals.c}).
 *
 * <p>Expected values come from the C: a race with no cycle answers {@code BASIC_COLORS}, which is
 * {@code null} here, and any other race answers {@code steps[frame % max_steps]}.
 *
 * <p>Class MonsterRaceGetColourTest coded on 261230, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
class MonsterRaceGetColourTest {

    /**
     * Builds a race carrying nothing but the given colour cycle.
     *
     * <p>Function raceWithCycle coded on 261230, commented in full on 261230.
     *
     * @param cycle the cycle to give the race, or {@code null} for none
     * @return the race under test
     */
    private static MonsterRace raceWithCycle(ColourCycle cycle) {
        return new MonsterRace("test", "", "", null, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                null, null, List.of(), 0, 0, null, null,
                List.of(), List.of(), List.of(), List.of(), List.of(), 0, cycle);
    }

    /**
     * A race with no {@code color-cycle:} line has no colour of its own at any frame.
     *
     * <p>Function aRaceWithNoCycleGivesNullWhereCGivesBasicColors coded on 261230, commented in full
     * on 261230.
     */
    @Test
    void aRaceWithNoCycleGivesNullWhereCGivesBasicColors() {
        MonsterRace race = raceWithCycle(null);

        assertNull(race.getColour(0));
        assertNull(race.getColour(7));
    }

    /**
     * With one step, {@code frame % 1} is 0 for every frame.
     *
     * <p>Function aOneColourCycleGivesThatColourAtEveryFrame coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void aOneColourCycleGivesThatColourAtEveryFrame() {
        MonsterRace race = raceWithCycle(ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_WHITE)));

        assertEquals(ColourEnum.COLOUR_WHITE, race.getColour(0));
        assertEquals(ColourEnum.COLOUR_WHITE, race.getColour(41));
    }

    /**
     * The colours repeat once the frame passes the last step. Frame 255 is the highest C's
     * {@code uint8_t} counter in {@code do_animation} ({@code ui-display.c}) reaches.
     *
     * <p>Function theFrameWrapsOntoTheCycleAsInC coded on 261230, commented in full on 261230.
     */
    @Test
    void theFrameWrapsOntoTheCycleAsInC() {
        MonsterRace race = raceWithCycle(ColourCycle.colourCycle(
                List.of(ColourEnum.COLOUR_RED, ColourEnum.COLOUR_GREEN, ColourEnum.COLOUR_BLUE)));

        assertEquals(ColourEnum.COLOUR_RED, race.getColour(0));
        assertEquals(ColourEnum.COLOUR_GREEN, race.getColour(1));
        assertEquals(ColourEnum.COLOUR_BLUE, race.getColour(2));
        assertEquals(ColourEnum.COLOUR_RED, race.getColour(3));
        assertEquals(ColourEnum.COLOUR_GREEN, race.getColour(7));
        assertEquals(ColourEnum.COLOUR_RED, race.getColour(255));
    }
}
