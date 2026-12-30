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

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ColourCycle}, the port of C's {@code visuals_color_cycle} struct plus
 * {@code visuals_color_cycle_new} and the frame wrap and array read of
 * {@code visuals_color_cycle_attr_for_frame} ({@code src/ui-visuals.c}).
 *
 * @author Rowan Crowther
 */
class ColourCycleTest {

    @Test
    void colourCycleRefusesToBuildWithNoSteps() {
        // visuals_color_cycle_new: step_count == 0 returns NULL.
        assertNull(ColourCycle.colourCycle(List.of()));
    }

    @Test
    void colourCycleBuildsFromExactlyTheStepsGiven() {
        // No fixed VISUALS_STEPS_MAX padding - the cycle's size is the list's size.
        ColourCycle cycle = ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_RED, ColourEnum.COLOUR_GREEN, ColourEnum.COLOUR_BLUE));

        assertEquals(3, cycle.getSize());
        assertEquals(ColourEnum.COLOUR_RED, cycle.getColour(0));
        assertEquals(ColourEnum.COLOUR_GREEN, cycle.getColour(1));
        assertEquals(ColourEnum.COLOUR_BLUE, cycle.getColour(2));
    }

    @Test
    void singleStepCycleHasSizeOne() {
        // Boundary: the smallest cycle colourCycle will build.
        ColourCycle cycle = ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_WHITE));

        assertEquals(1, cycle.getSize());
        assertEquals(ColourEnum.COLOUR_WHITE, cycle.getColour(0));
    }

    /**
     * {@code getColour} wraps the frame onto the cycle, as {@code visuals_color_cycle_attr_for_frame}
     * does with {@code frame % cycle->max_steps}. C's frame is unsigned, so the negative case has no
     * C value to match; it pins only that a negative frame wraps backwards rather than throwing.
     *
     * <p>Function getColourWrapsTheFrameOntoTheCycleAsInC coded on 261230, commented in full on 261230.
     */
    @Test
    void getColourWrapsTheFrameOntoTheCycleAsInC() {
        ColourCycle cycle = ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_RED, ColourEnum.COLOUR_GREEN));

        assertEquals(ColourEnum.COLOUR_RED, cycle.getColour(2));
        assertEquals(ColourEnum.COLOUR_GREEN, cycle.getColour(3));
        assertEquals(ColourEnum.COLOUR_GREEN, cycle.getColour(255));
        assertEquals(ColourEnum.COLOUR_GREEN, cycle.getColour(-1));
    }

    @Test
    void mutatingTheOriginalListAfterConstructionDoesNotAffectTheCycle() {
        // The constructor copies steps, as visuals_color_cycle_copy copies the parsed colours into
        // a new array.
        List<ColourEnum> steps = new ArrayList<>(List.of(ColourEnum.COLOUR_RED));
        ColourCycle cycle = ColourCycle.colourCycle(steps);

        steps.add(ColourEnum.COLOUR_BLUE);

        assertEquals(1, cycle.getSize());
        assertEquals(ColourEnum.COLOUR_RED, cycle.getColour(0));
    }

    @Test
    void colourCycleReturnsANewInstanceEachCall() {
        ColourCycle first = ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_RED));
        ColourCycle second = ColourCycle.colourCycle(List.of(ColourEnum.COLOUR_RED));

        assertNotSame(first, second);
        assertEquals(first.getSize(), second.getSize());
        assertSame(first.getColour(0), second.getColour(0));
    }

    /**
     * {@code getSteps} gives every frame in the order supplied, and its list cannot be changed.
     *
     * <p>Function getStepsReturnsTheFramesInOrderAsAnImmutableList coded on 261230, commented in full
     * on 261230.
     */
    @Test
    void getStepsReturnsTheFramesInOrderAsAnImmutableList() {
        ColourCycle cycle = ColourCycle.colourCycle(
                List.of(ColourEnum.COLOUR_RED, ColourEnum.COLOUR_GREEN, ColourEnum.COLOUR_BLUE));

        List<ColourEnum> steps = cycle.getSteps();

        assertEquals(List.of(ColourEnum.COLOUR_RED, ColourEnum.COLOUR_GREEN, ColourEnum.COLOUR_BLUE), steps);
        assertThrows(UnsupportedOperationException.class, () -> steps.set(0, ColourEnum.COLOUR_WHITE));
        assertThrows(UnsupportedOperationException.class, () -> steps.add(ColourEnum.COLOUR_WHITE));
    }

    /**
     * {@code visuals_color_cycle_copy} drops only the invalid marker (0xFF), so dark (colour 0) and
     * repeated colours each keep their own step.
     *
     * <p>Function darkAndRepeatedColoursEachKeepTheirOwnStep coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void darkAndRepeatedColoursEachKeepTheirOwnStep() {
        List<ColourEnum> given = List.of(ColourEnum.COLOUR_DARK, ColourEnum.COLOUR_RED,
                ColourEnum.COLOUR_RED, ColourEnum.COLOUR_DARK);

        ColourCycle cycle = ColourCycle.colourCycle(given);

        assertEquals(4, cycle.getSize());
        assertEquals(given, cycle.getSteps());
    }

    /**
     * A cycle of C's {@code VISUALS_STEPS_MAX}, 32 steps, keeps them all, and the caller's
     * {@code frame % max_steps} wrap lands on the same step as C's.
     *
     * <p>Function aFullWidthCycleKeepsEveryStepAndWrapsAsC coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void aFullWidthCycleKeepsEveryStepAndWrapsAsC() {
        List<ColourEnum> given = new ArrayList<>(java.util.Collections.nCopies(32, ColourEnum.COLOUR_RED));
        given.set(0, ColourEnum.COLOUR_GREEN);
        given.set(31, ColourEnum.COLOUR_BLUE);

        ColourCycle cycle = ColourCycle.colourCycle(given);

        assertEquals(32, cycle.getSize());
        assertEquals(ColourEnum.COLOUR_BLUE, cycle.getColour(31 % cycle.getSize()));
        assertEquals(ColourEnum.COLOUR_GREEN, cycle.getColour(32 % cycle.getSize()));
        assertEquals(ColourEnum.COLOUR_BLUE, cycle.getColour(255 % cycle.getSize()));
    }
}
