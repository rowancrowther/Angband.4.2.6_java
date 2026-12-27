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
 * {@link GameEventData} payload carrying a single piece of text — the port of the {@code string}
 * arm of C's {@code game_event_data} union ({@code src/game-event.h}), signalled by
 * {@code event_signal_string}.
 *
 * <p>C sends it under three events, all from dungeon generation:
 * <ul>
 *   <li>{@code EVENT_GEN_LEVEL_START} — the level profile's name, or "arena";</li>
 *   <li>{@code EVENT_GEN_ROOM_START} — the room profile's name, or the vault type's for a level
 *       built from one vault;</li>
 *   <li>{@code EVENT_GEN_ROOM_CHOOSE_SUBTYPE} — the name of the room's variety.</li>
 * </ul>
 * No C display code reads any of them. The only handlers are the level-generation statistics in
 * {@code [C] wiz-stats.c}, for the first two. Nothing in the port signals the three yet.
 *
 * <p>The port sends it under three events of its own choosing:
 * <ul>
 *   <li>{@code EVENT_INITSTATUS} — a progress note shown while the game loads. C sends these with
 *       {@code event_signal_message};</li>
 *   <li>{@code EVENT_ENTER_INIT} — text that is never read, though the handler ignores a signal
 *       without it. C sends this event with no data;</li>
 *   <li>{@code EVENT_PLAYER_NAME} — the player's full name. C has no such event, and reads
 *       {@code player->full_name} directly.</li>
 * </ul>
 *
 * <p>Distinct from {@link EventDataMessage}, which pairs its text with a message category. This one
 * has no category, so a handler has only the event type to say what the text is.
 *
 * <p>The text is not checked or altered here, as C's {@code event_signal_string}
 * ({@code [C] game-event.c}) stores the pointer as it is given it. A {@code null} text is therefore
 * carried, and is different from an empty one.
 *
 * <p>Class EventDataString coded before 261227, commented in full on 261227.
 *
 * @param string the text this event is reporting, or {@code null} where the sender had none, as
 *               with a player who has not been named yet
 * @author Rowan Crowther
 */
public record EventDataString(String string) implements GameEventData {
}
