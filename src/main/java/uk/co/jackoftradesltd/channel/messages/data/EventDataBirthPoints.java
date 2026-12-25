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
 * {@link GameEventData} payload for the point-buy stage of character creation —
 * the points currently spent per stat, the cost to increment each stat, and the
 * points still available. It is meant for the point-buy screen; as of 261225 nothing
 * subscribes to {@code EVENT_BIRTHPOINTS}, so nothing reads it yet.
 * <p>
 * Port of C's anonymous {@code birthpoints} struct nested in {@code game_event_data}
 * ({@code game-event.h}), populated and dispatched by {@code event_signal_birthpoints}
 * ({@code game-event.c}). As in C, both arrays are indexed by stat, from
 * {@code STAT_STR} at 0 to {@code STAT_CON} at 4, and hold
 * {@link uk.co.jackoftradesltd.channel.globals.ChannelRegistry#STAT_MAX} entries. Plain
 * indexes keep the core's {@code Stats} enum out of the message, so the front end can
 * read it without naming a core type.
 * <p>
 * C's one reader is {@code point_based_points} ({@code ui-birth.c}), which is what a port
 * of the point-buy screen has to do with the three fields. It lets a stat be sold when its
 * {@code points} entry is above 0 and bought when its {@code incPoints} entry is no more
 * than {@code remaining}, prints each {@code points} entry as that stat's cost, and shows
 * their sum out of the sum plus {@code remaining}. The buy test does not look at the stat
 * itself, so a stat at 18 can be marked as buyable although {@code buy_stat}
 * ({@code player-birth.c}) refuses it.
 * <p>
 * The record stores the arrays it is given and does not copy them. The copying is done
 * by {@code EventsHandler.eventSignalBirthpoints}, which fills two new arrays for each
 * event, so a payload does not change when the player buys or sells another point.
 * <p>
 * Two payloads holding equal numbers in different arrays are not {@code equals()}: a
 * record compares its array components by identity. Compare the contents with
 * {@link java.util.Arrays#equals(int[], int[])}.
 * <p>
 * A dice roll sends all three as zeros ({@code do_cmd_roll_stats}, {@code player-birth.c}), so a
 * reader sees no points spent, a next cost of 0 for every stat and nothing left to spend.
 * <p>
 * Record EventDataBirthPoints coded before 260915, changed from a class holding maps to a
 * record holding arrays on 261225, commented in full on 261225.
 *
 * @param points    the points already spent on each stat, C's {@code points}
 * @param incPoints the cost of raising each stat by one more, C's {@code inc_points}. Two
 *                  cases are not a real cost. A stat bought up to 18 cannot be raised
 *                  again; C reads one past the end of {@code birth_stat_costs}
 *                  ({@code player-birth.c}) there, and the port leaves the last cost, 4, in
 *                  place. After a dice roll every entry is 0, dummy values in C as well
 * @param remaining the points still available to spend, C's {@code remaining}
 * @author Rowan Crowther
 */
public record EventDataBirthPoints (int [] points, int [] incPoints, int remaining) implements GameEventData { }
