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
 * {@link GameEventData} payload carrying a single {@code int}-wide number — the
 * {@code int}-valued sibling of {@link EventDataLong}, for a redraw whose figure fits an
 * {@code int} and so does not need the wider type. {@code PlayerCalcs.redrawStuff} sends it under
 * four events, and what the number means depends on which:
 * <ul>
 *   <li>{@code EVENT_HP} — the hit-point warning option, C's {@code opts.hitpoint_warn}, sent
 *       after the {@link EventDataStat} pair. It counts in tenths of the maximum, and C colours
 *       spell points by it as well as hit points ({@code player_hp_attr} and
 *       {@code player_sp_attr}, {@code [C] player.c});</li>
 *   <li>{@code EVENT_MANA} — the level of the class's first spell, C's
 *       {@code class->magic.spell_first}, sent between the {@link EventDataStat} pair and an
 *       {@link EventDataBoolean}. C's {@code prt_sp} draws no spell points while the player's
 *       level is below it;</li>
 *   <li>{@code EVENT_AC} — the known armour class, C's
 *       {@code known_state.ac + known_state.to_a}, already summed. The penalties can exceed the
 *       base, so it may be negative;</li>
 *   <li>{@code EVENT_DUNGEONLEVEL} — the dungeon level, C's {@code depth}, not the depth in
 *       feet. Level {@code 0} is the town.</li>
 * </ul>
 *
 * <p>No C counterpart, for the same reason as {@link EventDataStat}: C's {@code redraw_stuff}
 * ({@code [C] player-calcs.c}) raises these four events with a bare {@code event_signal}, and
 * {@code game_event_data} has no plain number member. C's {@code prt_hp},
 * {@code prt_sp}, {@code prt_ac} and {@code prt_depth} ({@code [C] ui-display.c}), with the helpers
 * they call, read these numbers straight off the shared {@code player} global at draw time, with
 * nothing to carry across a boundary C does not have.
 *
 * <p>Class EventDataInt coded on 260927, commented in full on 261226.
 *
 * @param value the number this event is reporting; its meaning is set by the event it is sent under
 * @author Rowan Crowther
 */
public record EventDataInt(int value) implements GameEventData {
}
