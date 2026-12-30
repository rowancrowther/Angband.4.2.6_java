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
     * ({@code ui-visuals.c}); here {@link #getColour} does it. A colour may appear more than once, and
     * {@link ColourEnum#COLOUR_DARK} is an ordinary frame: C's invalid-colour marker is a different
     * value.
     *
     * <p>Field steps coded before 260916, commented in full on 261230, updated on 261230 for the move
     * of the frame wrap into {@link #getColour}.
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
     * Fetch the colour this cycle shows at a given animation frame, wrapping the frame onto the cycle.
     * Java port of {@code visuals_color_cycle_attr_for_frame} ({@code [C] src/ui-visuals.c}), which
     * returns {@code cycle->steps[frame % cycle->max_steps]}. C also answers {@code BASIC_COLORS} for
     * a null cycle; here the caller tests for null before calling.
     *
     * <p>C's frame is an unsigned {@code size_t}. The parameter here is an {@code int}, so the wrap
     * uses {@code floorMod}, which agrees with C's {@code %} for every non-negative frame and wraps a
     * negative one backwards from the end of the cycle.
     *
     * <p>Function getColour(int) coded before 260916, commented in full on 261230, updated on 261230
     * for the move of the frame wrap into this method.
     *
     * @param index the animation frame; any value, wrapped onto {@code [0, getSize())}
     * @return the colour shown at that frame
     */
    public ColourEnum getColour(int index) {
        index = Math.floorMod(index, steps.size());
        return steps.get(index);
    }

    /**
     * The number of frames in this cycle. Java port of reading the C {@code visuals_color_cycle}
     * struct's {@code max_steps} field directly ({@code [C] src/ui-visuals.c}), rather than a
     * ported function: C has no accessor, and code in that file reads the field itself. A caller does
     * not need it to wrap a frame, because {@link #getColour} does that.
     *
     * <p>Function getSize() coded before 260916, commented in full on 261230, updated on 261230 for
     * the move of the frame wrap into {@link #getColour}.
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
