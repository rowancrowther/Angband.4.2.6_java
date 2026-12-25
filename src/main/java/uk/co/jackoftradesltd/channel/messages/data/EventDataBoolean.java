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
 * {@link GameEventData} payload carrying a single yes/no answer — the port of the {@code flag}
 * arm of C's {@code game_event_data} union ({@code src/game-event.h}), signalled by
 * {@code event_signal_flag} ({@code game-event.c}).
 *
 * <p>C's {@code event_signal_flag} stores its {@code bool} in {@code data.flag}, untouched, and
 * hands the union to every handler of the event. The port's
 * {@link uk.co.jackoftradesltd.middle.game.event.EventsHandler#eventSignalFlag} does the same
 * with this record.
 *
 * <p>The flag means whatever its event means; the payload deliberately says nothing about which
 * question was asked, because the {@code GameEventType} accompanying it already does.
 *
 * <p>C sends a flag with three events: {@code EVENT_ENTER_BIRTH}, whether quickstart is allowed;
 * {@code EVENT_GEN_LEVEL_END}, whether the attempt at a level succeeded; and
 * {@code EVENT_GEN_ROOM_END}, whether the room was built. The only C handler that reads the flag
 * is {@code ui_enter_birthscreen} ({@code ui-birth.c}), which copies it into
 * {@code quickstart_allowed}.
 *
 * <p>As of 261225 the port sends the first of those three, and one of its own:
 * {@code EVENT_MANA}, whether the player's class has any spells, which C's {@code prt_sp}
 * ({@code ui-display.c}) reads from the player directly.
 *
 * <p>Class EventDataBoolean coded before 261225, commented in full on 261225.
 *
 * @param value the answer this event is reporting
 * @author Rowan Crowther
 */
public record EventDataBoolean(boolean value) implements GameEventData {
}
