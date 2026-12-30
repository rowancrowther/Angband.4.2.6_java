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

import uk.co.jackoftradesltd.channel.colour.ColourEnum;

import java.util.List;

/**
 * One animated colour cycle: an ordered list of {@link ColourEnum} frames. This is the
 * single primitive underpinning <em>both</em> visuals mechanisms - a named cycle in a
 * {@link VisualsCycler} and a base-attribute entry in a {@link FlickerTable} are the same type,
 * differing only in how they are looked up. Port of the C {@code visuals_color_cycle}
 * ({@code ui-visuals.c}).
 * <p>
 * <strong>No name here.</strong> C's struct also carries a {@code cycle_name}, which
 * {@code visuals_cycler_cycle_by_name} searches on. In this port the name is a map key in
 * {@link VisualsCycler}, so the cycle does not hold it.
 * <p>
 * <strong>No invalid-colour marker.</strong> While C parses {@code visuals.txt}, a cycle is
 * {@code VISUALS_STEPS_MAX} slots wide and its unused slots hold an invalid-colour value. When the
 * file ends, {@code visuals_color_cycle_copy} keeps only the valid colours and sets
 * {@code max_steps} to their count, so the cycles the game reads are exactly as long as their colour
 * list. This class holds that finished form, so it needs no marker, and wrapping a frame on
 * {@link #getSize} gives the same colour as C.
 * <p>
 * <strong>Flicker cycles are padded.</strong> C keeps flicker colours in a separate table, three
 * steps to a row and zero-filled, so {@code VisualsFlickerAssembler} always passes three steps here:
 * a step the file does not declare is {@link ColourEnum#COLOUR_DARK}, and a fourth is dropped.
 *
 * <p>Class ColourCycle coded before 260916, commented in full on 261230, updated on 261230 for the
 * removal of the name.
 *
 * @author Rowan Crowther
 */
public final class ColourCycle {
    /**
     * The ordered animation frames, C's {@code steps} array and, through its length,
     * {@code max_steps}. Index {@code i} is the colour shown at cycle position {@code i}. C wraps a
     * frame with {@code frame % max_steps} in {@code visuals_color_cycle_attr_for_frame}
     * ({@code ui-visuals.c}); here the callers do it, {@link FlickerTable} with {@code floorMod} and
     * {@link MonsterRaceCycler} with {@code %}, which agree for every non-negative frame. A colour may
     * appear more than once, and {@link ColourEnum#COLOUR_DARK} is an ordinary frame: C's
     * invalid-colour marker is a different value.
     *
     * <p>Field steps coded before 260916, commented in full on 261230.
     */
    private final List<ColourEnum> steps;

    /**
     * Build an immutable cycle from its frames. Stands in for the colour copying done by
     * {@code visuals_color_cycle_copy} ({@code [C] src/ui-visuals.c}). C skips invalid-colour slots as
     * it copies; there are none here, so every frame given is stored, in order.
     *
     * <p>Function ColourCycle(List) coded before 260916, commented in full on 261230, updated on
     * 261230 for the removal of the name.
     *
     * @param steps the ordered frames; defensively copied, so the caller may keep mutating its list
     */
    private ColourCycle(List<ColourEnum> steps) {
        this.steps = List.copyOf(steps);
    }

    /**
     * Build a cycle from its resolved frames, or refuse to build one with no frames at
     * all. Java port of {@code visuals_color_cycle_new}'s {@code step_count == 0} guard ({@code [C]
     * src/ui-visuals.c}) - C returns {@code NULL} rather than allocate a zero-length {@code steps}
     * array; this factory does the same rather than construct a {@link ColourCycle} that could never
     * answer {@link #getColour}.
     *
     * <p>Function colourCycle(List) coded before 260916, commented in full on 260916, updated on
     * 261230 for the removal of the name.
     *
     * @param steps the ordered frames to build the cycle from
     * @return a new cycle wrapping {@code steps}, or {@code null} if {@code steps} is empty
     */
    public static ColourCycle colourCycle(List<ColourEnum> steps) {
        if (steps.isEmpty())
            return null;

        return new ColourCycle(steps);
    }

    /**
     * Fetch the frame at a given position in the cycle. Java port of the array-indexing step of
     * {@code visuals_color_cycle_attr_for_frame} ({@code [C] src/ui-visuals.c}) - {@code cycle->steps
     * [step]} - minus the {@code frame % max_steps} wrap and the null-cycle {@code BASIC_COLORS}
     * fallback, both of which C performs in that one function. This port leaves both to the caller,
     * which must already have wrapped {@code index} into {@code [0, getSize())}, for example with
     * {@code floorMod(frame, getSize())}.
     *
     * <p>Function getColour(int) coded before 260916, commented in full on 261230.
     *
     * @param index the position to fetch, expected already wrapped to {@code [0, getSize())}
     * @return the colour at {@code index}
     * @throws IndexOutOfBoundsException if {@code index} is negative or {@code >= getSize()}
     */
    public ColourEnum getColour(int index) {
        return steps.get(index);
    }

    /**
     * The number of frames in this cycle. Java port of reading the C {@code visuals_color_cycle}
     * struct's {@code max_steps} field directly ({@code [C] src/ui-visuals.c}), rather than a
     * ported function: C has no accessor, and code in that file reads the field itself. This port
     * exposes it so a caller can perform the {@code frame % max_steps} wrap of
     * {@code visuals_color_cycle_attr_for_frame} before calling {@link #getColour}.
     *
     * <p>Function getSize() coded before 260916, commented in full on 261230.
     *
     * @return the number of steps in this cycle; always at least 1, since {@link #colourCycle} refuses
     * to build a cycle with none
     */
    public int getSize() {
        return steps.size();
    }

    /**
     * All the frames of this cycle, in order. C has no accessor: code in {@code ui-visuals.c} reads
     * the {@code steps} array of {@code visuals_color_cycle} directly. The list is immutable, so a
     * caller that wants to change the frames, as {@code VisualsFlickerAssembler} does, copies it into
     * a list of its own and builds a new cycle.
     *
     * <p>Function getSteps() coded before 261223, commented in full on 261223.
     *
     * @return an immutable list of the frames; never empty, since {@link #colourCycle} refuses to
     * build a cycle with none
     */
    public List<ColourEnum> getSteps() {
        return List.copyOf(steps);
    }
}
