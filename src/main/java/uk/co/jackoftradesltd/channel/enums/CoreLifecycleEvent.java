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

package uk.co.jackoftradesltd.channel.enums;

/**
 * What the core can report about its own life, as opposed to the game's. Travels in
 * {@link uk.co.jackoftradesltd.channel.messages.CoreMessage.LifecycleCoreMessage}.
 *
 * <p>Protocol rather than gameplay, which is why these are not
 * {@link GameEventType} constants: C has no equivalent, because a single-threaded
 * game needs no way to say "I have finished". Two threads do.
 *
 * <p>The nearest thing in C is {@code close_game()} ({@code ui-game.c}), which signals
 * {@code EVENT_LEAVE_GAME} after it has tried to save. That tells the display to drop the game
 * state, by a direct call on the same thread; it does not report that the program is ending, and
 * nothing waits for an answer.
 *
 * <p>One constant today. It is an enum rather than an empty marker record so that the shape stays
 * right as the handshake grows — a core that can also report having failed to start, or having
 * saved, adds a constant here rather than a message type to the protocol.
 *
 * <p>Class CoreLifecycleEvent coded before 261224, commented in full on 261224.
 *
 * @author Rowan Crowther
 */
public enum CoreLifecycleEvent {
    /**
     * The core has finished and the game thread is about to end. This is the front end's cue that
     * it may now close the window and exit. Normally sent in reply to
     * {@link UILifecycleEvent#SAVE_AND_STOP}, where waiting for it is what will stop the process
     * dying mid-save.
     *
     * <p>It can also arrive unasked. When an exception ends the core thread, the handler set in
     * {@code Main.main} sends this and, unless {@code debug} is set, exits the JVM at once. So on
     * its own this constant does not promise that the game was saved.
     *
     * <p>Outstanding: nothing is saved yet on either path. In the reply to {@code SAVE_AND_STOP}
     * the save belongs before this is sent.
     *
     * <p>Constant STOPPED coded before 261224, commented in full on 261224.
     */
    STOPPED
}
