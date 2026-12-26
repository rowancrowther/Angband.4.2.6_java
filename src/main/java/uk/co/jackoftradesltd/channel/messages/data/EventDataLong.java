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
 * {@link GameEventData} payload carrying a single number the port holds as a {@code long} — the
 * {@code long}-valued sibling of {@link EventDataInt}. {@code PlayerCalcs.redrawStuff} sends it
 * under two events, and what the number means depends on which:
 * <ul>
 *   <li>{@code EVENT_EXPERIENCE} — the figure C's {@code prt_exp} prints, its local {@code xp}: the
 *       experience still needed for the next level, or the current total at level fifty. It is sent
 *       after the {@link EventDataLongStat} pair;</li>
 *   <li>{@code EVENT_GOLD} — the player's current gold, C's {@code player->au}, which
 *       {@code prt_gold} prints.</li>
 * </ul>
 *
 * <p>The width is the port's choice: C holds {@code exp}, {@code max_exp} and {@code au} as
 * {@code int32_t} ({@code [C] player.h}), and {@code Player} holds all three as {@code long}. A
 * payload of the same width carries them without a narrowing cast.
 *
 * <p>No C counterpart, for the same reason as {@link EventDataStat}: C's {@code prt_exp} and
 * {@code prt_gold} ({@code [C] ui-display.c}) read what they need straight off the shared globals at
 * draw time, with nothing to carry across a boundary C does not have.
 *
 * <p>Class EventDataLong coded on 260927, commented in full on 261226.
 *
 * @param value the number this event is reporting; its meaning is set by the event it is sent under
 * @author Rowan Crowther
 */
public record EventDataLong(long value) implements GameEventData {
}
