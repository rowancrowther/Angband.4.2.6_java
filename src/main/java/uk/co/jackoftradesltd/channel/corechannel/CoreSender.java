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

package uk.co.jackoftradesltd.channel.corechannel;

import uk.co.jackoftradesltd.channel.Sender;
import uk.co.jackoftradesltd.channel.messages.ChannelMessage;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;

import java.util.concurrent.LinkedBlockingQueue;

/**
 * The core's writing end of the UI thread's inbox: the one way the game can say anything to the
 * front end.
 * <p>
 * Note the two types. The queue holds {@link ChannelMessage}, because that inbox carries both
 * senders — the core's events and the EDT's window messages, which arrive through
 * {@link uk.co.jackoftradesltd.channel.EDTSender} — but {@link #send(CoreMessage)} accepts only
 * {@link CoreMessage}. Wide field, narrow method: that gap is where the core's inability to forge
 * a UI message lives, and it is checked by the compiler rather than by anybody remembering.
 * <p>
 * C has no counterpart. Its core and front end share one thread: {@code game-event.c}, function
 * {@code event_signal()}, calls each registered handler directly. The port runs the two halves on
 * separate threads, so the core puts a message on a queue for the UI thread to take.
 * <p>
 * Class CoreSender coded before 260915, commented in full on 261224.
 *
 * @see uk.co.jackoftradesltd.channel.uichannel.UIReceiver the other end of this queue
 */
public class CoreSender implements Sender<CoreMessage> {

    /**
     * The UI thread's inbox. Shared with the {@code UIReceiver} that reads it, and with the
     * {@code EDTSender} that is its other writer. It is unbounded, and messages come off it in the
     * order they went on, whichever of the two writers sent them.
     * <p>
     * Field queue coded before 260915, commented in full on 261224.
     */
    private final LinkedBlockingQueue<ChannelMessage> queue;

    /**
     * Wraps the queue it is given, without copying it: the {@code UIReceiver} must hold the same
     * object, or nothing sent here is ever delivered.
     * {@link uk.co.jackoftradesltd.channel.Channels#create()} sees to that.
     * <p>
     * Constructor CoreSender coded before 260915, commented in full on 261224.
     *
     * @param queue the UI thread's inbox, obtained from {@link uk.co.jackoftradesltd.channel.Channels}
     */
    public CoreSender(LinkedBlockingQueue<ChannelMessage> queue) {
        this.queue = queue;
    }

    /**
     * {@inheritDoc}
     * <p>
     * {@code offer} rather than {@code put}: on an unbounded queue it always accepts a non-null
     * message, so its {@code boolean} return carries no information and discarding it is honest. It
     * also cannot block, which keeps the core running at the speed of the game rather than the speed
     * of the display. A null message is refused by the queue with a {@link NullPointerException},
     * and nothing is added.
     * <p>
     * Function send coded before 260915, commented in full on 261224.
     */
    @Override
    public void send(CoreMessage message) {
        queue.offer(message);
    }
}
