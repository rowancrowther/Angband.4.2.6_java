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

package uk.co.jackoftradesltd.channel.uichannel;

import uk.co.jackoftradesltd.channel.Sender;
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.util.concurrent.LinkedBlockingQueue;

/**
 * The UI half's writing end of the core's inbox: the one way the front end can say anything to
 * the game.
 * <p>
 * Two threads write through it. The UI thread sends nearly everything; the EDT sends
 * {@code START} from {@code SwingUI.sendStartToCore}, once the window is visible. That is safe
 * because {@link LinkedBlockingQueue} is thread-safe and {@link #send} never blocks.
 * <p>
 * Field and method agree on {@link UIMessage} here, unlike {@link
 * uk.co.jackoftradesltd.channel.corechannel.CoreSender}, because only the UI half writes to this
 * queue, so it needs no narrowing.
 * <p>
 * No C function corresponds to this class. C's core and front end share one thread, so the front
 * end reaches the core by calling it, and player commands wait in a queue inside the core that
 * {@code cmd-core.c}, function {@code cmdq_push_copy()}, writes to. That queue is the nearest
 * thing C has to this one, but it holds game commands, where this one carries any
 * {@link UIMessage}.
 * <p>
 * Class UISender coded before 260915, commented in full on 261228.
 *
 * @see uk.co.jackoftradesltd.channel.corechannel.CoreReceiver the other end of this queue
 */
public class UISender implements Sender<UIMessage> {

    /**
     * The core's inbox. Shared with the {@code CoreReceiver} that reads it. It is unbounded, and
     * messages come off it in the order they went on; between the two sending threads, that is the
     * order in which their sends reached the queue.
     * <p>
     * Field queue coded before 260915, commented in full on 261228.
     */
    private final LinkedBlockingQueue<UIMessage> queue;

    /**
     * Wraps the queue it is given, without copying it: the {@code CoreReceiver} must hold the same
     * object, or nothing sent here is ever delivered.
     * {@link uk.co.jackoftradesltd.channel.Channels#create()} sees to that.
     * <p>
     * Constructor UISender coded before 260915, commented in full on 261228.
     *
     * @param queue the core's inbox, obtained from {@link uk.co.jackoftradesltd.channel.Channels}
     */
    public UISender(LinkedBlockingQueue<UIMessage> queue) {
        this.queue = queue;
    }

    /**
     * {@inheritDoc}
     * <p>
     * {@code offer} on an unbounded queue always accepts a non-null message, so the discarded
     * {@code boolean} return loses nothing. A null message is refused by the queue with a
     * {@link NullPointerException}, and nothing is added.
     * <p>
     * Function send coded before 260915, commented in full on 261228.
     */
    @Override
    public void send(UIMessage message) {
        queue.offer(message);
    }
}
