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

import uk.co.jackoftradesltd.channel.uichannel.UIReceiver;
import uk.co.jackoftradesltd.channel.uichannel.UISender;

/**
 * Everything the UI half is allowed to do with the channels, and nothing else. The mirror of
 * {@link CoreChannel}.
 * <p>
 * This is the UI thread's view. The EDT is the UI half's other sender and has a narrower holder of
 * its own, {@link EDTChannel}, whose one end posts window events onto the UI thread's inbox rather
 * than the core's.
 * <p>
 * C has no counterpart. Its core and front end share one thread: {@code game-event.c}, function
 * {@code event_signal()}, calls the front end's handlers directly, and {@code cmd-core.c} holds
 * the player's commands in a queue that {@code cmdq_execute()} drains. The port runs the two halves
 * on separate threads, and this record is what the UI half is handed in place of those calls.
 * <p>
 * The record only pairs the ends; it does not check that they are matched. The two belong to
 * different queues, so a message sent through {@link #uiSender()} never comes back on
 * {@link #uiReceiver()}. {@link Channels#create()} is what wires both to the core's ends.
 * <p>
 * One caveat: the separation is not complete. {@code SwingUI.sendStartToCore} runs on the EDT and
 * sends {@code START} through {@link #uiSender()}, because that message is for the core and
 * {@code EDTChannel} has no route there. So the EDT can reach a whole {@code UIChannel}, and only
 * convention stops it calling {@code receive()} on {@link #uiReceiver()}. Nor do the types say
 * which queue a {@code UIMessage} belongs on; splitting that interface by receiving queue is the
 * fix, and it is deferred to Chapter 5.
 * <p>
 * Class UIChannel coded before 261223, commented in full on 261223, comment updated on 261225 to
 * split by receiving queue.
 *
 * @param uiReceiver the UI thread's inbox, carrying both the core's events and the EDT's window
 *                   messages
 * @param uiSender   the UI half's one route to the core
 * @see Channels#create()
 */
public record UIChannel(UIReceiver uiReceiver, UISender uiSender) {
}
