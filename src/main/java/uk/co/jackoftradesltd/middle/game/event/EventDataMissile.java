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

package uk.co.jackoftradesltd.middle.game.event;

import uk.co.jackoftradesltd.channel.messages.data.EventDataGrid;
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;
import uk.co.jackoftradesltd.middle.objects.ItemObject;

/**
 * {@link GameEventData} payload for {@code EVENT_MISSILE}: a thrown or fired
 * object in flight, whether the player can see it, and the grid it currently
 * occupies. Port of the {@code missile} member of the {@code game_event_data}
 * union in {@code game-event.h}, as filled by {@code event_signal_missile()} in
 * {@code game-event.c} and read by {@code display_missile()} in
 * {@code ui-display.c}, which only draws the missile when {@code seen} is set.
 *
 * <p>Like the C struct it carries the object by reference, not a copy. Outstanding:
 * the {@link ItemObject} needs flattening before this can move into
 * {@code channel.messages.data}.
 *
 * <p>coded on 260929 / commented in full on 261001
 *
 * @author Rowan Crowther
 */
public record EventDataMissile (ItemObject itemObject, boolean seen, EventDataGrid location) implements GameEventData {
    }
