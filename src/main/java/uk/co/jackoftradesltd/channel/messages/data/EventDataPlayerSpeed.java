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
 * The payload of an {@code EVENT_PLAYERSPEED} message - the player's speed and the option that
 * says how to show it, packed so the front end never has to follow a pointer back into the core.
 * C's {@code prt_speed_aux} ({@code [C] ui-display.c}, function {@code prt_speed_aux}) reads both
 * off the player at draw time, as {@code player->state.speed} and
 * {@code OPT(player, effective_speed)}, and C's {@code redraw_events} table
 * ({@code player-calcs.c}) fires {@code EVENT_PLAYERSPEED} as a bare signal. The player is not
 * visible across the channel boundary, so here the two values travel with the signal.
 *
 * <p>For the "Fast (1.5x)" multiplier C also reads the global {@code extract_energy[]} table
 * ({@code game-world.c}), at the speed and at 110. Those two figures are not carried: the table is
 * on the channel, so the front end can look them up from {@code speed} through
 * {@link uk.co.jackoftradesltd.channel.globals.ChannelRegistry#extractEnergy(int)}, and take the
 * figure for 110 from {@link uk.co.jackoftradesltd.channel.globals.ChannelRegistry#NORMAL_ENERGY}.
 *
 * <p>The speed is the raw figure, not the offset from 110: the sign, the word "Fast" or "Slow", the
 * colour and the multiplier's integer division are all worked out on the drawing side, as C works
 * them out in {@code prt_speed_aux}. The record checks no range of its own. A speed to be drawn has
 * to lie in 0 to 199, the indices of C's {@code extract_energy[200]}, or the look-up throws.
 *
 * <p>One instance is dispatched per {@code PR_SPEED} redraw, by
 * {@link uk.co.jackoftradesltd.middle.player.PlayerCalcs#redrawStuff}'s {@code PR_SPEED} case;
 * {@code RedrawRouter.setPlayerSpeed} unpacks it into {@code SidebarModel}. A player with no state
 * yet is sent as speed {@code 0}, a case C does not have, since its {@code player->state} is part
 * of the player struct.
 *
 * <p>Class EventDataPlayerSpeed coded on 260929, commented in full on 261227, updated on 261227
 * when the two energy figures were dropped.
 *
 * @param speed             the player's speed, C's {@code player->state.speed}; 110 is normal and
 *                          draws nothing
 * @param optEffectiveSpeed whether to show the speed as a multiplier rather than a signed offset,
 *                          C's {@code OPT(player, effective_speed)}
 * @author Rowan Crowther
 */
public record EventDataPlayerSpeed(int speed,
                                   boolean optEffectiveSpeed ) implements GameEventData {
}
