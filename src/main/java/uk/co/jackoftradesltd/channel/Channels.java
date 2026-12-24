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
import uk.co.jackoftradesltd.channel.messages.ChannelMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.uichannel.UIReceiver;
import uk.co.jackoftradesltd.channel.uichannel.UISender;

import java.util.concurrent.LinkedBlockingQueue;

/**
 * The two queues the halves of the game talk over, and the channel ends built on them.
 * <p>
 * This record creates both queues and hands out three holders for their ends:
 * {@link CoreChannel} for the core, {@link UIChannel} for the UI half and {@link EDTChannel} for
 * the event dispatch thread. Wiring them all in {@link #create()} is not tidiness: a sender and
 * the receiver that reads it must hold the <em>same</em> queue object, and nothing in the type
 * system can check that. Separately created queues would compile, run, and simply never deliver
 * anything - both threads would block forever on empty queues, with no exception to point at the
 * mistake.
 * <p>
 * <b>Three holders, not two.</b> The UI side is two threads: the UI thread both sends and
 * receives ({@link #uiChannel()}), while {@link #edtChannel()} gives the EDT a send-only end on
 * the UI thread's inbox. The point of the narrower record is that a listener should never block
 * the event dispatch thread on {@code receive()}.
 * <p>
 * One caveat: the containment is not complete. {@code SwingUI} holds the {@link UIChannel} too,
 * and its {@code sendStartToCore} runs on the EDT and sends {@code START} through it, because
 * {@code EDTChannel} has no route to the core. Only convention stops the EDT reading from there.
 * <p>
 * Deliberately not a singleton, and deliberately without a static accessor. A global
 * {@code getUIChannel()} would let the core reach the UI's ends and undo the containment the
 * holders exist to provide; it would also share one pair of queues across every test in a run, so
 * a message left unread by one test would surface in the next. {@code Main} constructs one set,
 * passes {@link #coreChannel()} to the core and {@link #uiChannel()} and {@link #edtChannel()} to
 * the front end. It keeps the set only for the core thread's uncaught-exception handler, which
 * sends {@code STOPPED} through the core's sender if that thread dies.
 * <p>
 * C has no counterpart. Its core and front end share one thread: {@code game-event.c}, function
 * {@code event_signal()}, calls the front end's handlers directly, and {@code play_game()} in
 * {@code ui-game.c} fetches the player's commands by calling {@code cmd_get_hook}. The port runs
 * the two halves on separate threads, and these queues stand in place of those calls.
 * <p>
 * Class Channels coded before 261224, commented in full on 261224.
 *
 * @param coreChannel the core's pair of ends
 * @param uiChannel   the UI thread's pair of ends
 * @param edtChannel  the EDT's send-only end onto the UI thread's inbox
 */
public record Channels(CoreChannel coreChannel, UIChannel uiChannel, EDTChannel edtChannel) {

    /**
     * Creates the two queues and the five views onto them.
     * <p>
     * The wiring crosses over: {@code coreQueue} is the core's <em>inbox</em>, so the UI sends to
     * it and the core receives from it, and {@code uiQueue} is the reverse. Each queue is named for
     * the half that reads it, not the half that writes it.
     * <p>
     * The compiler rejects an end given the wrong one of these two queues, because their element
     * types differ. What it cannot catch is an end given a separate queue of the right type: that
     * compiles, and its messages are never delivered.
     * <p>
     * {@code uiQueue} therefore has two writers and {@code coreQueue} one. The {@code EDTSender}
     * is the second writer onto {@code uiQueue}, and it goes there rather than onto
     * {@code coreQueue} for a reason worth keeping in mind when reading the shutdown handshake:
     * the UI thread is blocked on {@code uiQueue} and nothing else, so that is the only queue a
     * window event can reach it on. A close request consequently arrives UI-side first and is
     * translated into a {@code LifecycleUIMessage} there, rather than being sent to the core raw.
     * <p>
     * The queues' element types differ, and that difference is the protocol: {@code coreQueue}
     * holds {@link UIMessage} only, so nothing can put a core message on it, while
     * {@code uiQueue} holds {@link ChannelMessage} because it legitimately carries both the core's
     * traffic and the EDT's.
     * <p>
     * Both queues are unbounded, so no send ever blocks. Each call creates a new pair, so two sets
     * share nothing.
     * <p>
     * Function create coded before 261224, commented in full on 261224.
     *
     * @return a matched set, wired as described above
     */
    public static Channels create() {
        LinkedBlockingQueue<UIMessage> coreQueue = new LinkedBlockingQueue<>();
        LinkedBlockingQueue<ChannelMessage> uiQueue = new LinkedBlockingQueue<>();

        return new Channels(
                new CoreChannel(new CoreReceiver(coreQueue), new CoreSender(uiQueue)),
                new UIChannel(new UIReceiver(uiQueue), new UISender(coreQueue)),
                new EDTChannel(new EDTSender(uiQueue)));
    }
}
