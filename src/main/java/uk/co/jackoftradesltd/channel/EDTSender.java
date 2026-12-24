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
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.util.concurrent.LinkedBlockingQueue;

/**
 * The EDT's writing end of the UI thread's inbox, on which the window listener reports that the
 * player has asked to close the window.
 * <p>
 * It is not the EDT's only route out. {@code SwingUI.sendStartToCore} also runs on the EDT, and
 * sends {@code START} through {@link uk.co.jackoftradesltd.channel.uichannel.UISender} instead,
 * because that message is for the core and this queue does not lead there.
 * <p>
 * <b>Field and method disagree on type, deliberately.</b> The queue holds {@link ChannelMessage},
 * because the UI thread's inbox also carries everything the core sends; the {@code send} method
 * accepts only {@link UIMessage}, because a listener has no business forging a message that
 * purports to come from the core. Narrowing the writing end while the queue stays wide is the same
 * trick {@link uk.co.jackoftradesltd.channel.corechannel.CoreSender} uses, and it is what
 * {@link Sender}'s type parameter exists for.
 * <p>
 * Written to from the EDT and read from the UI thread, so the queue is doing the thread-safety
 * work as well as the delivery: {@link java.util.concurrent.LinkedBlockingQueue} publishes the
 * message safely, which is why a window event needs no synchronization of its own on the way
 * across.
 * <p>
 * C has no counterpart. A C front end handles its window's close request itself, on the game's
 * only thread: the {@code WM_CLOSE} case in {@code main-win.c} and {@code handle_quit()} in
 * {@code main-sdl2.c} both call {@code save_game()} there and then, when their own conditions
 * allow. Here the EDT only reports the request, and the UI thread and the core act on it.
 * <p>
 * Class EDTSender coded before 260902, commented in full on 261224.
 *
 * @see uk.co.jackoftradesltd.channel.uichannel.UIReceiver the end that reads what this writes
 */
public class EDTSender implements Sender<UIMessage> {

    /**
     * The UI thread's inbox. Shared with the {@code UIReceiver} that reads it, and with the
     * {@code CoreSender} that is its other writer.
     * <p>
     * Field queue coded before 260902, commented in full before 260902, provenance stamp added on
     * 260915.
     */
    private final LinkedBlockingQueue<ChannelMessage> queue;

    /**
     * Wraps the queue it is given, without copying it: the {@code UIReceiver} must hold the same
     * object, or nothing sent here is ever delivered. {@link Channels#create()} sees to that.
     * <p>
     * Constructor EDTSender coded before 260902, commented in full on 261224.
     *
     * @param queue the UI thread's inbox, obtained from {@link Channels}
     */
    public EDTSender(LinkedBlockingQueue<ChannelMessage> queue) {
        this.queue = queue;
    }

    /**
     * {@inheritDoc}
     * <p>
     * Never blocks, which matters here because this sender is for the EDT, and a send that waited
     * would freeze the window. The queue is unbounded, so {@code offer} cannot fail and the
     * discarded {@code boolean} return loses nothing. A null message is refused by the queue with a
     * {@link NullPointerException}, and nothing is added.
     * <p>
     * Function send coded before 260902, commented in full on 261224.
     */
    @Override
    public void send(UIMessage message) {
        queue.offer(message);
    }
}
