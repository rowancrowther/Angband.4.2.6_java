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

package uk.co.jackoftradesltd.channel.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for {@link UIEntryCombinerState}, the port of the C original's
 * {@code struct ui_entry_combiner_state} ({@code ui-entry-combiner.h}).
 *
 * <p>There is no C control flow to walk here - the struct itself has no behaviour, only fields -
 * so these cover the fields. A fresh instance starts every channel at zero, as the
 * <code>{ 0, 0, 0 }</code> in {@code compute_ui_entry_values_for_object} and
 * {@code compute_ui_entry_values_for_player} ({@code ui-entry.c}) does for the C struct. Each
 * accessor pair is a faithful round trip, independent of the other three, over the whole
 * {@code int} range, and no two instances share an accumulator.
 *
 * <p>Class UIEntryCombinerStateTest coded before 261229, commented in full on 261229.
 *
 * @author Rowan Crowther
 */
class UIEntryCombinerStateTest {

    @Test
    void freshInstanceStartsAllChannelsAtZero() {
        UIEntryCombinerState state = new UIEntryCombinerState();

        assertEquals(0, state.getAccum());
        assertEquals(0, state.getAccumAux());
        assertEquals(0, state.getNegAccum());
        assertEquals(0, state.getNegAccumAux());
    }

    @Test
    void accumRoundTrips() {
        UIEntryCombinerState state = new UIEntryCombinerState();

        state.setAccum(42);

        assertEquals(42, state.getAccum());
        assertEquals(0, state.getAccumAux());
        assertEquals(0, state.getNegAccum());
        assertEquals(0, state.getNegAccumAux());
    }

    @Test
    void accumAuxRoundTrips() {
        UIEntryCombinerState state = new UIEntryCombinerState();

        state.setAccumAux(-7);

        assertEquals(-7, state.getAccumAux());
        assertEquals(0, state.getAccum());
        assertEquals(0, state.getNegAccum());
        assertEquals(0, state.getNegAccumAux());
    }

    @Test
    void negAccumRoundTrips() {
        UIEntryCombinerState state = new UIEntryCombinerState();

        state.setNegAccum(-1);

        assertEquals(-1, state.getNegAccum());
        assertEquals(0, state.getAccum());
        assertEquals(0, state.getAccumAux());
        assertEquals(0, state.getNegAccumAux());
    }

    @Test
    void negAccumAuxRoundTrips() {
        UIEntryCombinerState state = new UIEntryCombinerState();

        state.setNegAccumAux(Integer.MAX_VALUE);

        assertEquals(Integer.MAX_VALUE, state.getNegAccumAux());
        assertEquals(0, state.getAccum());
        assertEquals(0, state.getAccumAux());
        assertEquals(0, state.getNegAccum());
    }

    @Test
    void allFourChannelsAreIndependent() {
        UIEntryCombinerState state = new UIEntryCombinerState();

        state.setAccum(1);
        state.setAccumAux(2);
        state.setNegAccum(3);
        state.setNegAccumAux(4);

        assertEquals(1, state.getAccum());
        assertEquals(2, state.getAccumAux());
        assertEquals(3, state.getNegAccum());
        assertEquals(4, state.getNegAccumAux());
    }

    @Test
    void separateInstancesDoNotShareAccumulators() {
        // Each C caller declares its own struct, and resist_0 allocates its own work array.
        UIEntryCombinerState first = new UIEntryCombinerState();
        UIEntryCombinerState second = new UIEntryCombinerState();

        first.setAccum(1);
        first.setAccumAux(2);
        first.setNegAccum(3);
        first.setNegAccumAux(4);

        assertEquals(0, second.getAccum());
        assertEquals(0, second.getAccumAux());
        assertEquals(0, second.getNegAccum());
        assertEquals(0, second.getNegAccumAux());
    }

    @Test
    void everyChannelHoldsSentinelsAndIntExtremesUnchanged() {
        // The C fields are plain ints. INT_MAX, INT_MAX - 1 and INT_MAX - 2 are the three
        // sentinels of ui-entry-combiner.h.
        int[] values = {Integer.MAX_VALUE, Integer.MAX_VALUE - 1, Integer.MAX_VALUE - 2,
                -1, Integer.MIN_VALUE};
        UIEntryCombinerState state = new UIEntryCombinerState();

        for (int value : values) {
            state.setAccum(value);
            state.setAccumAux(value);
            state.setNegAccum(value);
            state.setNegAccumAux(value);

            assertEquals(value, state.getAccum());
            assertEquals(value, state.getAccumAux());
            assertEquals(value, state.getNegAccum());
            assertEquals(value, state.getNegAccumAux());
        }
    }
}
