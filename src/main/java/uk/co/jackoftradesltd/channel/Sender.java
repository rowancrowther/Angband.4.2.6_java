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

import uk.co.jackoftradesltd.channel.messages.ChannelMessage;

/**
 * A send-only view of one channel, narrowed to the messages its holder is entitled to send.
 * <p>
 * The point of this interface is what it leaves out. A {@link java.util.concurrent.BlockingQueue}
 * offers both ends of the channel to whoever holds it; a {@code Sender} offers only the writing
 * end, so a holder given only a {@code Sender} cannot read from that channel, whichever half of
 * the game the inbox belongs to. Narrowing {@code T} does the rest of the job: a
 * {@code Sender<CoreMessage>} over a queue of {@link ChannelMessage} can put core messages on it
 * and nothing else, so the core cannot forge a message purporting to come from the UI.
 * <p>
 * C has no counterpart. Its core and front end share one thread: {@code game-event.c}, function
 * {@code event_signal()}, calls each registered handler directly, so there is no sending end to
 * hand out. The port runs the two halves on separate threads, and a {@code Sender} is how either
 * one passes a message to the other.
 * <p>
 * The interface has one method, so a test can stand in for it with a lambda and no queue.
 * <p>
 * Class Sender coded before 261224, commented in full on 261224.
 *
 * @param <T> the messages this holder is entitled to send
 * @see Receiver
 */
@FunctionalInterface
public interface Sender<T extends ChannelMessage> {

    /**
     * Sends a message and returns immediately.
     * <p>
     * The channels are unbounded, so a send of a non-null message always succeeds and never waits
     * for the receiver to catch up. That asymmetry with {@link Receiver#receive()} is deliberate:
     * a thread with something to say should never block, whereas a thread with nothing to do
     * should.
     * <p>
     * This also differs from C's store of pending player commands: {@code cmd-core.c}, function
     * {@code cmdq_push_copy()}, writes into a ring of {@code CMD_QUEUE_SIZE} (20) slots and
     * returns an error when it is full. A send has no such limit and no failure to report.
     * <p>
     * Function send coded before 261224, commented in full on 261224.
     *
     * @param message the message to send; must not be null, which the queues behind the channels
     *                refuse with a {@link NullPointerException}
     */
    void send(T message);
}
