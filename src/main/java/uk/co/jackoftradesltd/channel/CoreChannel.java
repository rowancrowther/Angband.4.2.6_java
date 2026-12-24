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

package uk.co.jackoftradesltd.channel;

import uk.co.jackoftradesltd.channel.corechannel.CoreReceiver;
import uk.co.jackoftradesltd.channel.corechannel.CoreSender;

/**
 * Everything the core is allowed to do with the channels, and nothing else.
 * <p>
 * The two ends belong to <em>different</em> queues: the core reads its own inbox and writes to
 * the UI thread's. Pairing them here means the core can be handed one object rather than two, and
 * — more to the point — that it is never handed the {@link UIChannel}. The core could still name
 * that type, which is public, but it is given no instance of it, and so no way to reach the UI
 * half's ends of the same two queues.
 * <p>
 * C has no counterpart. Its core and front end share one thread: {@code game-event.c}, function
 * {@code event_signal()}, calls the front end's handlers directly, and {@code play_game()} in
 * {@code ui-game.c} fetches the player's commands by calling {@code cmd_get_hook}. The port runs
 * the two halves on separate threads, and this record is what the core is handed in place of
 * those calls.
 * <p>
 * The record only pairs the ends; it does not check that they are matched. The two belong to
 * different queues, so a message sent through {@link #coreSender()} never comes back on
 * {@link #coreReceiver()}. {@link Channels#create()} is what wires both to the UI half's ends.
 * <p>
 * Class CoreChannel coded before 261224, commented in full on 261224.
 *
 * @param coreReceiver the core's inbox, carrying the front end's lifecycle messages, the
 *                     {@code UIEntriesLoaded} message the data load waits for and, from Chapter 5,
 *                     the player's commands
 * @param coreSender   the core's one route to the front end
 * @see Channels#create()
 */
public record CoreChannel(CoreReceiver coreReceiver, CoreSender coreSender) {
}
