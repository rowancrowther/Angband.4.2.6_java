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
 * {@link GameEventData} payload carrying a pair of dimensions — the port of C's
 * {@code game_event_data.size} ({@code src/game-event.h}), signalled by {@code event_signal_size}.
 * C uses it for one event, {@code EVENT_GEN_ROOM_CHOOSE_SIZE}: the height and width chosen for a
 * room, which may still fail to be built.
 *
 * <p><b>Height first.</b> C declares the pair as {@code struct { int h, w; }} and passes it as
 * {@code event_signal_size(type, h, w)}, and this record follows. Two bare {@code int}s make the
 * opposite order compile perfectly and be wrong, so the order is worth checking against the
 * original rather than against intuition — "width and height" is the more natural English phrase
 * and the wrong one here.
 *
 * <p><b>What the numbers are.</b> They are the extent the room builder asks the dungeon for, which
 * for most builders is the room plus a two-square margin on each axis. Some builders send the signal
 * before looking for space and others only once the search is over, so receiving it says nothing
 * about whether the room was placed. C stores the pair as given, with no range check, and registers
 * no handler for the event, so nothing in the original reads it back.
 *
 * <p>Class EventDataSize coded before 261227, commented in full on 261227.
 *
 * @param height the vertical extent, in map squares — C's {@code h}
 * @param width  the horizontal extent, in map squares — C's {@code w}
 * @author Rowan Crowther
 */
public record EventDataSize(int height, int width) implements GameEventData {
}

