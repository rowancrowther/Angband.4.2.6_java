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
 * {@link GameEventData} payload reporting how one tunnel turned out during level generation — the
 * port of C's {@code game_event_data.tunnel} ({@code src/game-event.h}).
 *
 * <p>Diagnostic rather than visible: the tunneller wanders towards a goal and may give up early,
 * and these counts are what tell you whether it behaved. Nothing in normal play consumes them —
 * they exist so that generation can be watched while it is being tuned.
 *
 * <p>Whether the tunnel <em>succeeded</em> is read from {@code dEnd}: zero means it arrived. Read
 * against {@code dStart} it also says how much of the distance was closed, which is the useful
 * measure when the tunnel did not arrive.
 *
 * <p><b>{@code early} being false does not mean the tunnel arrived.</b> C's {@code build_tunnel}
 * ({@code src/gen-cave.c}) can end in three ways:
 * <ul>
 *   <li>it reaches its goal: {@code dEnd} is zero and {@code early} is false;</li>
 *   <li>it stops at random, which can only happen on stepping into an existing corridor more than
 *       ten squares from the start on either axis: {@code early} is true. If that corridor square
 *       is the goal itself, {@code dEnd} is zero as well;</li>
 *   <li>it gives up at the loop limit of 2000 tries: {@code early} is false, {@code nStep} is 2002,
 *       and {@code dEnd} is above zero.</li>
 * </ul>
 *
 * <p>C signals this once per tunnel, and the only handler it registers is the level generation
 * statistics in {@code wiz-stats.c}.
 *
 * <p>Class EventDataTunnel coded before 261227, commented in full on 261227.
 *
 * @param nStep   C's loop counter: the number of tries, including those blocked by an obstacle,
 *                where the tunneller did not move. At the loop limit it is 2002, one more than the
 *                2001 tries made, because the test that ends the loop also counts
 * @param nPierce how many room wall piercings were recorded, never more than the
 *                {@code wall_pierce_max} game constant
 * @param nDug    how many squares were recorded for excavation, not counting those piercings,
 *                never more than the {@code tunn_grid_max} game constant; a square the tunnel
 *                crosses twice can be counted twice, because rock only becomes floor once the
 *                tunnel has ended
 * @param dStart  the city-block distance from the starting square to the goal, i.e.
 *                {@code abs(start.col - end.col) + abs(start.row - end.row)}
 * @param dEnd    the same distance measured from where the tunnel actually finished; zero means it
 *                reached its goal
 * @param early   whether the tunneller was stopped by its own random early-termination rule; false
 *                both when it arrived and when it gave up at the loop limit
 * @author Rowan Crowther
 */
public record EventDataTunnel(int nStep, int nPierce, int nDug, int dStart, int dEnd,
                              boolean early) implements GameEventData {
}