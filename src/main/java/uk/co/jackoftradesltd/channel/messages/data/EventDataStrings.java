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

package uk.co.jackoftradesltd.channel.messages.data;

/**
 * {@link GameEventData} payload carrying several strings for one event, each identified by its
 * position — the multi-value sibling of {@link EventDataString}.
 *
 * <p>The port sends it under two events, both from {@code PlayerCalcs.redrawStuff}:
 * <ul>
 *   <li>{@code EVENT_RACE_CLASS} — three strings: the race name, the class name, and whether the
 *       player is shapechanged;</li>
 *   <li>{@code EVENT_PLAYERTITLE} — four strings: the class title, whether the player is a wizard,
 *       whether they are a winner, and the name of their shape. An unchanged player's shape is
 *       named {@code "normal"}; the text is empty only if there is no shape or name to read.</li>
 * </ul>
 * The yes-or-no values travel as the text {@code "true"} or {@code "false"}.
 *
 * <p>C's {@code fmt_title} also tests the player's level and whether they are shapechanged. Neither
 * is in the {@code EVENT_PLAYERTITLE} strings: the front end gets the level from
 * {@code EVENT_PLAYERLEVEL} and the shapechanged flag from {@code EVENT_RACE_CLASS}.
 *
 * <p>Ports no arm of C's {@code game_event_data} union ({@code [C] game-event.h}). The only arm
 * there with lists of strings is {@code birthstage}, which nothing in C uses. C's
 * {@code redraw_stuff} ({@code [C] player-calcs.c}) sends both events with no data, and the display
 * code ({@code prt_race}, {@code prt_class} and {@code fmt_title}, {@code [C] ui-display.c}) reads
 * the shared {@code player} as it draws. The front end here has no such global, so the values have
 * to travel with the signal.
 *
 * <p>The record checks neither the number of strings nor their contents, so the sender and the
 * reader have to agree on both. Nor does it copy the array: {@link #strings()} returns the one the
 * record was built with, so a change to its elements shows through.
 *
 * <p><b>Two instances built from equal-content arrays are not {@code equals()}.</b> A record's
 * generated {@code equals()} compares each component with {@link Object#equals}, and a
 * {@code String[]} does not override that method — it falls back to reference identity, the same
 * as any other array. So {@code new EventDataStrings("a", "b").equals(new EventDataStrings("a",
 * "b"))} is {@code false}. A test or comparison that needs to check content has to read
 * {@link #strings()} back and compare it with {@link java.util.Arrays#equals(Object[], Object[])},
 * not with this record's own {@code equals}.
 *
 * <p>Class EventDataStrings coded before 261227, commented in full on 261227.
 *
 * @param strings the strings this event is reporting, in the order its event type fixes
 * @author Rowan Crowther
 */
public record EventDataStrings(String... strings) implements GameEventData {
}
