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
 * {@link GameEventData} payload carrying a pair of numbers the port holds as {@code long} — the
 * {@code long}-valued sibling of {@link EventDataStat}, and today the (current, maximum) experience
 * pair {@code EVENT_EXPERIENCE} sends: C's {@code player->exp} and {@code player->max_exp}.
 *
 * <p>The width is the port's choice: C holds both as {@code int32_t} ({@code [C] player.h}), and
 * {@code Player} holds both as {@code long}. A payload of the same width carries them without a
 * narrowing cast.
 *
 * <p>No C counterpart, for the same reason {@link EventDataStat} has none: the
 * {@code game_event_data} union ({@code [C] game-event.h}) has no member for the pair, and
 * {@code redraw_stuff} ({@code [C] player-calcs.c}) signals {@code EVENT_EXPERIENCE} with no data
 * at all. C's {@code prt_exp} ({@code [C] ui-display.c}) reads {@code player->exp} and
 * {@code player->max_exp} straight off the shared global at draw time instead. The row is drawn
 * full when {@code exp >= max_exp}, equality included, and drained otherwise.
 *
 * <p>The pair is not the figure the row prints below level fifty. That is the experience still
 * needed for the next level, which travels as an {@link EventDataLong} on a second dispatch of the
 * same event.
 *
 * <p>Class EventDataLongStat coded on 260927, commented in full on 261226.
 *
 * @param current the value the redraw is about — C's {@code player->exp}
 * @param other   whatever the event pairs {@code current} with — C's {@code player->max_exp}
 * @author Rowan Crowther
 */
public record EventDataLongStat(long current, long other) implements GameEventData {
}
