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

package uk.co.jackoftradesltd.channel.messages;

import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.uichannel.UIEntrySpec;

import java.util.List;

/**
 * Everything the UI side can say, to the core and to itself.
 * <p>
 * Same rule as {@link CoreMessage} — one record per payload shape, not one per occasion — but the
 * population is organized on a different axis, because the UI side has two senders rather than
 * one:
 * <ul>
 *   <li><b>Raw input</b> from the EDT: keypresses and mouse clicks, the port of C's
 *       {@code ui_event}. Arrives with Chapter 5.</li>
 *   <li><b>Intent</b> from the UI thread: what the player has asked the game to do, the port of
 *       C's {@code struct command}. Also Chapter 5.</li>
 * </ul>
 * Neither of those exists in full yet. Today there are four records:
 * <ul>
 *   <li>{@link LifecycleUIMessage}: the UI half of the start and shutdown handshakes.</li>
 *   <li>{@link WindowCloseRequested}: the first of the EDT's window events, which is the raw-input
 *       population arriving early — a window close is a thing the player did to a window, reported
 *       exactly as it happened and interpreted elsewhere.</li>
 *   <li>{@link UIEntriesLoaded}: the UI-entry data the core waits for part-way through its load.</li>
 *   <li>{@link SimpleUIMessage}: an event with no data, which nothing sends at present.</li>
 * </ul>
 * <p>
 * Note what naming by <em>sender</em> rather than by direction costs. A {@code UIMessage} is not
 * bound for one particular queue: {@link LifecycleUIMessage} and {@link UIEntriesLoaded} go to the
 * core, while
 * {@link WindowCloseRequested} goes to the UI thread's own inbox, since that is the only queue it
 * waits on. So the compiler alone cannot stop one being posted to the wrong channel — which is no
 * longer hypothetical now that both kinds of record exist, and is why {@code UILoop} and the core's loop
 * each keep an arm for the message they should never be handed. The fix, when it is worth having,
 * is two sealed sub-interfaces here, one per receiving queue: messages for the core's inbox, and
 * messages for the UI thread's own. It is deferred to Chapter 5, because the second would currently
 * have one member.
 * <p>
 * Splitting by sender instead would not do it. The raw input and intent populations above nearly
 * match the two queues, but {@link UILifecycleEvent#START} crosses over: {@code SwingUI} sends it
 * from the EDT, and it goes straight to the core.
 * <p>
 * Interface UIMessage coded before 261223, commented in full on 261223, comment updated on 261225
 * to split by receiving queue.
 *
 * @see CoreMessage the traffic going the other way
 */
public sealed interface UIMessage extends ChannelMessage permits UIMessage.LifecycleUIMessage,
        UIMessage.WindowCloseRequested, UIMessage.SimpleUIMessage, UIMessage.UIEntriesLoaded {

    /**
     * Protocol rather than gameplay: the front end telling the core to begin, or to save and shut
     * down.
     * <p>
     * The meaning lives in the enum field rather than in the record's identity — one record
     * carrying {@link UILifecycleEvent#START} or {@link UILifecycleEvent#SAVE_AND_STOP}, not a
     * record apiece. Its opposite number is {@link CoreMessage.LifecycleCoreMessage}, and the
     * pair of them carry the whole shutdown handshake: the UI asks, the core saves and reports
     * {@code STOPPED}, and only then may the front end exit.
     * <p>
     * The exception is a UI thread ended by a {@link RuntimeException}, whether a crash or a quit:
     * {@code Main.startSwingUI} sends {@link UILifecycleEvent#SAVE_AND_STOP} and, unless
     * {@code debug} is set, exits the JVM without waiting for the reply.
     * <p>
     * Outstanding: nothing is saved yet. {@code Core.handleChannelOutput} answers with
     * {@code STOPPED} straight away; the save belongs before that reply.
     * <p>
     * Record LifecycleUIMessage coded before 261225, commented in full on 261225.
     *
     * @param event what the front end is asking for
     */
    record LifecycleUIMessage(UILifecycleEvent event) implements UIMessage {
    }

    /**
     * The player clicked the window's close button. Posted by the EDT onto the UI thread's inbox,
     * and the port of the moment C's front end notices a quit request before {@code quit()} hands
     * off to {@code quit_aux} ({@code [C] src/z-util.c}) - the {@code WM_CLOSE} case of the Windows
     * front end's {@code WndProc} ({@code [C] src/main-win.c}), one of several platform front ends
     * that each field the same moment in their own event loop.
     * <p>
     * That C case does more than notice. With a generated character in a game in progress, it
     * refuses the close while the game is not waiting for a command ({@code inkey_flag} unset),
     * telling the player to leave any open menus, and otherwise calls {@code save_game()} and
     * {@code close_game()} before {@code quit()}. With no such character it quits straight away.
     * This record carries none of that: it reports the click, and what follows is the receiver's
     * to decide.
     * <p>
     * <b>An event, not an instruction.</b> It says what happened, not what should follow: the
     * listener that sends it decides nothing, and the UI thread is where it becomes a
     * {@link LifecycleUIMessage} carrying {@link UILifecycleEvent#SAVE_AND_STOP}. Keeping the
     * translation there rather than in the listener is what stops the EDT from having opinions
     * about saving, and leaves one place to change when closing the window should sometimes
     * prompt instead of quitting.
     * <p>
     * <b>Empty on purpose.</b> The {@code WindowEvent} the EDT was handed carries a window
     * reference and Swing state, none of which survives the crossing — an AWT object on another
     * thread's queue is exactly the coupling the channel exists to prevent. There is only one
     * window today; when there are several, this gains a component identifying which, not the
     * frame itself.
     * <p>
     * Record WindowCloseRequested coded before 261225, commented in full on 261225.
     */
    record WindowCloseRequested() implements UIMessage {
    }

    /**
     * A game event with no data beyond the fact that it happened, sent from the UI side rather than
     * the core's - {@link CoreMessage.SimpleCoreMessage}'s counterpart, same shape, opposite
     * direction.
     * <p>
     * Nothing sends one at present. The job of telling the core that the UI-entry data is ready
     * belongs to {@link UIEntriesLoaded}, which carries the data as well as the news. The core's
     * {@code handleChannelOutput} keeps an arm for this record and ignores it.
     * <p>
     * Record SimpleUIMessage coded before 260915, commented in full on 261223.
     *
     * @param type which event occurred
     */
    record SimpleUIMessage(GameEventType type) implements UIMessage {
    }

    /**
     * The front end has finished loading its UI entries, and here is what the core needs of them.
     * <p>
     * {@code UILoop} sends it to the core while handling {@link GameEventType#EVENT_ENTER_INIT},
     * once the renderers, bases and entries are loaded. {@code GameConstants.init} blocks on the
     * core's inbox until it arrives, because the {@code bindui:} lines in
     * {@code player_property.txt} and {@code object_property.txt} name these entries. Any other
     * message read during that wait goes to {@code Core.handleChannelOutput}.
     * <p>
     * C has no counterpart: it loads the UI entries and the property files in sequence on one
     * thread, so the entries are already there to bind to. Loading them on the UI thread is what
     * makes the order a race, and this message is the rendezvous that closes it.
     * <p>
     * Record UIEntriesLoaded coded before 261223, commented in full on 261223.
     *
     * @param entrySpecs one {@link UIEntrySpec} per loaded entry, in the UI registry's order
     */
    record UIEntriesLoaded(List<UIEntrySpec> entrySpecs) implements UIMessage {
    }
}
