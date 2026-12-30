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

package uk.co.jackoftradesltd.frontend.events;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uk.co.jackoftradesltd.channel.enums.UiEventType;
import uk.co.jackoftradesltd.channel.utils.Flag;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for {@link Event}, the port of the {@code type} member of C's {@code ui_event} union
 * ({@code src/ui-event.h}).
 *
 * @author Rowan Crowther
 */
class EventTest {

    /**
     * {@code ui_event.type} is a single {@code ui_event_type}, so every one of them, the empty
     * {@code EVT_NONE} included, can be an event's type and reads back unchanged.
     */
    @ParameterizedTest
    @EnumSource(UiEventType.class)
    void eventReportsItsOneType(UiEventType type) {
        Event event = () -> type;

        assertEquals(type, event.getEventType());
    }

    /**
     * {@code menu_select()} in {@code ui-menu.c} reads input until {@code in.type & notify} is
     * non-zero. With only the three events it always reports, the raw input ahead of an escape is
     * passed over, and so is an empty event, whose value of 0 matches no mask.
     */
    @Test
    void firstEventInTheNotifyMaskIsFound() {
        Flag<UiEventType> notify = new Flag<>(UiEventType.class, UiEventType.EVT_SELECT,
                UiEventType.EVT_ESCAPE, UiEventType.EVT_SWITCH);
        List<Event> queue = List.of(
                () -> UiEventType.EVT_NONE,
                () -> UiEventType.EVT_KBRD,
                () -> UiEventType.EVT_MOUSE,
                () -> UiEventType.EVT_ESCAPE,
                () -> UiEventType.EVT_SELECT);

        Event first = queue.stream()
                .filter(event -> notify.has(event.getEventType()))
                .findFirst()
                .orElseThrow();

        assertEquals(UiEventType.EVT_ESCAPE, first.getEventType());
    }
}
