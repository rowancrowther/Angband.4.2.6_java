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

import uk.co.jackoftradesltd.channel.enums.GameEventType;

/**
 * Marker interface for the payload carried by a {@link GameEventType}
 * event. Each implementing type carries the data one kind of event needs (a point, a message, an
 * explosion, …), and the type itself says which kind it is. This takes the place of the C
 * original's {@code game_event_data} union ({@code src/game-event.h}), where a handler has to know
 * from the event type which member was filled in.
 *
 * <p>Some implementing types port a member of that union, such as {@link EventDataGrid} for
 * {@code point}. Others are the port's own, such as {@link EventDataPlayerSpeed} and
 * {@link uk.co.jackoftradesltd.channel.uichannel.UIEntryValueSnapshot}: C's front end reads that
 * data straight from the game state, which the Java front end cannot reach.
 *
 * <p>Two of the union's members are ported outside this package: {@code missile} is
 * {@code EventDataMissile}, in the middle layer's event package, and {@code birthstage} is the
 * deprecated {@code EventDataBirthStage}, which nothing uses.
 *
 * <p>An event signalled without data has no payload object at all: its {@code GameEventData}
 * reference is {@code null}, as C's {@code event_signal} ({@code src/game-event.c}) passes
 * {@code NULL}.
 *
 * <p>Class GameEventData coded before 261227, commented in full on 261227.
 *
 * @author Rowan Crowther
 */
public interface GameEventData {

}
