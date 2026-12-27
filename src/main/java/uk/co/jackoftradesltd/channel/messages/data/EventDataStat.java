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
 * {@link GameEventData} payload carrying a pair of numbers — the value a redraw is really about,
 * and whatever second number the event pairs it with for display. Reused across several
 * {@code PR_*} redraws of the same shape: {@code EVENT_HP} ({@code chp}, {@code mhp}),
 * {@code EVENT_MANA} ({@code csp}, {@code msp}) and {@code EVENT_PLAYERLEVEL} ({@code lev},
 * {@code max_lev}) all fit it. C's {@code prt_hp}, {@code prt_sp} and {@code prt_level}
 * ({@code [C] ui-display.c}) each read their pair straight off the {@code player}
 * global rather than receiving it as an argument — there is no union arm or
 * {@code event_signal_*} function behind this shape in C, only the port's need to carry across a
 * boundary what C reaches for directly.
 *
 * <p>C holds all six fields as {@code int16_t} ({@code [C] player.h}); each widens to {@code int}
 * unchanged, and the pair is neither clamped nor ordered, so {@code current} may be negative or
 * exceed {@code other}.
 *
 * <p>{@code other} rather than {@code max}: all three events pair {@code current} with its maximum
 * today, {@code max_lev} being the highest level the character has reached. The name leaves room
 * for an event that pairs the current value with something else.
 *
 * <p>What the payload does not send: a colour, or a drained/full verdict. Those stay the front
 * end's business. {@code prt_level} needs only this pair, drawing the level full when
 * {@code lev >= max_lev} and drained otherwise. The hit-point and spell-point colours also need
 * {@code opts.hitpoint_warn}, which C's {@code player_hp_attr} and {@code player_sp_attr}
 * ({@code [C] player.c}) use to choose between yellow and red.
 *
 * <p>So this pair is not always the whole of an event. {@code PlayerCalcs.redrawStuff} follows it
 * under {@code EVENT_HP} with an {@link EventDataInt} of that warning option, and under
 * {@code EVENT_MANA} with an {@link EventDataInt} of the class's first-spell level and an
 * {@link EventDataBoolean} of whether the class has any spells. {@code EVENT_PLAYERLEVEL} carries
 * the pair alone.
 *
 * <p>Class EventDataStat coded before 260915, commented in full on 261227.
 *
 * @param current the value the redraw is about — C's {@code chp}, {@code csp} or {@code lev}
 * @param other   whatever the event pairs {@code current} with — C's {@code mhp}, {@code msp} or
 *                {@code max_lev}
 * @author Rowan Crowther
 */
public record EventDataStat(int current, int other) implements GameEventData {
}
