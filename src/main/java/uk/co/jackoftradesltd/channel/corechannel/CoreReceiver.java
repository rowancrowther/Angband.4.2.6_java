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

import uk.co.jackoftradesltd.channel.Receiver;
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.util.concurrent.LinkedBlockingQueue;

/**
 * The core's reading end of its own inbox: everything the front end has to say to the game.
 * <p>
 * Typed to {@link UIMessage} rather than {@code ChannelMessage} because only the UI side writes
 * here, so nothing else can arrive. Keeping it that narrow spares the core's {@code switch} over
 * the result any arms for the core's own messages. It still needs an arm for every
 * {@link UIMessage}, including those that are never sent here.
 * <p>
 * C has no counterpart, since its core and front end share one thread: {@code ui-game.c}, function
 * {@code play_game()}, calls {@code cmd_get_hook}, and the front end reads the player's input and
 * queues any command it yields before returning. Here the two halves are separate threads, and what
 * the front end has to say crosses between them on this queue.
 * <p>
 * Class CoreReceiver coded before 260915, commented in full on 261224.
 *
 * @see uk.co.jackoftradesltd.channel.uichannel.UISender the other end of this queue
 */
public class CoreReceiver implements Receiver<UIMessage> {

    /**
     * The core's inbox, shared with the {@code UISender} that writes to it. It is unbounded and
     * first in, first out, so messages are read in the order they were sent.
     * <p>
     * Field queue coded before 260915, commented in full on 261224.
     */
    private final LinkedBlockingQueue<UIMessage> queue;

    /**
     * Wraps the queue it is given, without copying it: the {@code UISender} must hold the same
     * object, or nothing the front end sends ever arrives here.
     * {@link uk.co.jackoftradesltd.channel.Channels#create()} sees to that.
     * <p>
     * Constructor CoreReceiver coded before 260915, commented in full on 261224.
     *
     * @param queue the core's inbox, obtained from {@link uk.co.jackoftradesltd.channel.Channels}
     */
    public CoreReceiver(LinkedBlockingQueue<UIMessage> queue) {
        this.queue = queue;
    }

    /**
     * {@inheritDoc}
     * <p>
     * Removes and returns the oldest message in the inbox, the very object that was sent. If the
     * thread's interrupt status is already set, this throws even when a message is waiting; the
     * message stays queued and the status is cleared.
     * <p>
     * {@code take} blocks until a message arrives, which is how the core waits on the front end
     * without polling. It waits here in two places: {@code Core.gameLoop}, for whatever comes next,
     * and {@code GameConstants.init}, part-way through the data load, for {@code UIEntriesLoaded}.
     * <p>
     * Function receive coded before 260915, commented in full on 261224.
     */
    @Override
    public UIMessage receive() throws InterruptedException {
        return queue.take();
    }
}
