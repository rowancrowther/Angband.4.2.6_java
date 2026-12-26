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

package uk.co.jackoftradesltd.middle.game.event;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.messages.data.EventDataGrid;
import uk.co.jackoftradesltd.middle.objects.ItemObject;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link EventDataMissile}, the port of the {@code missile} member of
 * {@code game_event_data} ({@code game-event.h}) as filled by {@code event_signal_missile()}
 * ({@code game-event.c}). C's four fields are {@code obj}, {@code seen}, {@code y} and {@code x};
 * the record carries the last two as one {@link EventDataGrid}.
 *
 * <p>The record only stores and returns, so what can go wrong is crossing {@code y} with
 * {@code x}, or dropping the object reference. Values are chosen so no permutation matches.
 *
 * <p>Class EventDataMissileTest coded before 261226, changed on 261226 when {@code y} and
 * {@code x} became one grid.
 *
 * @author Rowan Crowther
 */
class EventDataMissileTest {

    /**
     * The grid's row is C's {@code y} and its column is C's {@code x}.
     */
    @Test
    void componentsComeBackInSignalOrder() {
        ItemObject obj = new ItemObject();

        EventDataMissile data = new EventDataMissile(obj, true, new EventDataGrid(7, 41));

        assertSame(obj, data.itemObject());
        assertTrue(data.seen());
        assertEquals(7, data.location().row(), "the row is C's y");
        assertEquals(41, data.location().col(), "the column is C's x");
    }

    @Test
    void unseenIsPreserved() {
        EventDataMissile data = new EventDataMissile(new ItemObject(), false, new EventDataGrid(2, 3));

        assertFalse(data.seen());
    }

    /**
     * C stores the {@code struct object} pointer it is given, so the record must hand back the very
     * same object.
     */
    @Test
    void objectIsHeldByReferenceNotCopied() {
        ItemObject obj = new ItemObject();
        EventDataMissile data = new EventDataMissile(obj, true, new EventDataGrid(1, 2));

        assertSame(obj, data.itemObject());
    }

    /**
     * {@code event_signal_missile()} stores the object pointer without checking it.
     */
    @Test
    void nullObjectIsAccepted() {
        EventDataMissile data = new EventDataMissile(null, true, new EventDataGrid(0, 0));

        assertNull(data.itemObject());
        assertEquals(new EventDataGrid(0, 0), data.location());
    }

    /**
     * {@code event_signal_missile()} does not range-check {@code y} or {@code x} either.
     */
    @Test
    void negativeAndLargeCoordinatesPassThrough() {
        EventDataMissile data = new EventDataMissile(null, false, new EventDataGrid(-1, Integer.MAX_VALUE));

        assertEquals(-1, data.location().row());
        assertEquals(Integer.MAX_VALUE, data.location().col());
    }
}
