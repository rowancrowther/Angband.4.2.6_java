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

import uk.co.jackoftradesltd.channel.Receiver;
import uk.co.jackoftradesltd.channel.messages.ChannelMessage;

import java.util.concurrent.LinkedBlockingQueue;

/**
 * The UI thread's reading end of its own inbox, and the queue it spends most of its life blocked
 * on.
 * <p>
 * Typed to {@link ChannelMessage}, not {@code CoreMessage}, because this inbox has two writers:
 * the core, sending game events, and the EDT, forwarding the window messages the UI thread must
 * act on. A window message comes here rather than to the core's inbox because this is the only queue
 * the UI thread is waiting on, so it is the only place a message can reach it promptly. The EDT's
 * {@code START} is for the core, so {@code SwingUI.sendStartToCore} sends that one through
 * {@link UISender} instead.
 * <p>
 * Class UIReceiver coded before 260915, commented in full on 261228.
 *
 * @see uk.co.jackoftradesltd.channel.corechannel.CoreSender the core's end of this queue
 * @see uk.co.jackoftradesltd.channel.EDTSender the EDT's end of this queue
 */
public class UIReceiver implements Receiver<ChannelMessage> {

    /**
     * The UI thread's inbox. Shared with its two writers, the {@code CoreSender} and the
     * {@code EDTSender}. It is unbounded, and messages come off it in the order they went on,
     * whichever of the two sent them.
     * <p>
     * Field queue coded before 260915, commented in full on 261228.
     */
    private final LinkedBlockingQueue<ChannelMessage> queue;

    /**
     * Wraps the queue it is given, without copying it: the {@code CoreSender} and the
     * {@code EDTSender} must hold the same object, or nothing they send ever arrives here.
     * {@link uk.co.jackoftradesltd.channel.Channels#create()} sees to that.
     * <p>
     * Constructor UIReceiver coded before 260915, commented in full on 261228.
     *
     * @param queue the UI thread's inbox, obtained from {@link uk.co.jackoftradesltd.channel.Channels}
     */
    public UIReceiver(LinkedBlockingQueue<ChannelMessage> queue) {
        this.queue = queue;
    }

    /**
     * {@inheritDoc}
     * <p>
     * Removes and returns the oldest message in the inbox, the very object that was sent. If the
     * thread's interrupt status is already set, this throws even when a message is waiting; the
     * message stays queued and the status is cleared.
     * <p>
     * {@code UILoop.loop} switches over the result. {@link ChannelMessage} is sealed, so a new
     * {@code CoreMessage} record stops that {@code switch} compiling until it has an arm. A new
     * {@code UIMessage} record does not: the {@code switch} ends with an arm for any
     * {@code UIMessage}, which throws when one arrives.
     * <p>
     * Function receive coded before 260915, commented in full on 261228.
     */
    @Override
    public ChannelMessage receive() throws InterruptedException {
        return queue.take();
    }
}
