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

import uk.co.jackoftradesltd.channel.enums.UiEventType;

/**
 * One UI event, which can say what type it is: the port of the {@code type} member of C's
 * {@code ui_event} union in {@code ui-event.h}.
 *
 * <p>In C the union also holds the details of a keypress (its code and modifiers) or a mouse
 * click (its position, button and modifiers). Those are not ported here: this interface asks only
 * for the type, and any details belong to the implementing type.
 *
 * <p>C's {@code term} in {@code ui-term.h} queues its pending input as an array of
 * {@code ui_event}, {@code key_queue}; the matching queue in
 * {@link uk.co.jackoftradesltd.frontend.screen.Term} is a list of this interface.
 *
 * <p>Outstanding: nothing implements this interface yet.
 *
 * <p>Interface Event coded before 261230, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
public interface Event {
    /**
     * Returns the type of this event. As in C, an event has exactly one; a combination of types,
     * such as the {@code notify} mask of {@code menu_select()} in {@code ui-menu.c}, is a
     * {@link uk.co.jackoftradesltd.channel.utils.Flag} of {@link UiEventType} instead.
     *
     * <p>Function getEventType coded on 261230, commented in full on 261230.
     *
     * @return the one type of this event
     */
    UiEventType getEventType();
}
