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

package uk.co.jackoftradesltd.frontend.events;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The front end's half of the session's phase transitions: what the screen does when start-up ends,
 * when play starts or stops, and when the dungeon view is entered or left. The UI-side port of
 * {@code ui_leave_init}, {@code ui_enter_game}, {@code ui_leave_game}, {@code ui_enter_world} and
 * {@code ui_leave_world} ({@code [C] src/ui-display.c}).
 *
 * <p><b>Every method here is a stub that logs, and that is the point.</b> The class was written
 * before it had anything to draw, because writing it is what finishes stage 5's split: each phase
 * event now has a home on this side of the boundary, so the day one of them grows a body there is
 * somewhere obvious for that body to go. Without this class the only file naming
 * {@code EVENT_ENTER_WORLD} would be the core's handler, and the drawing would land there by
 * gravity - which is the arrangement the split exists to prevent.
 *
 * <p><b>The counterpart is {@code InitHandlers}</b>, whose same-named handlers run on the game
 * thread. Those decide <em>that</em> a phase changed and put a {@code SimpleCoreMessage} on the core
 * channel; these decide what the player sees, and run on the UI thread after {@code UILoop} has
 * taken the message off the queue. That is C's arrangement, where {@code game-event.c} broadcasts
 * and {@code ui-*.c} draws.
 *
 * <p><b>It names nothing of the core.</b> The only import is the logger - no {@code middle}, no
 * {@code backend} - which is the import rule stage 5 turns into a test, satisfied here by
 * construction rather than by care.
 *
 * <p><b>No state yet, and one consequence.</b> {@code UILoop} currently builds a fresh instance per
 * message. That is harmless only while these methods are stateless; the first one that has to
 * remember something between events makes the per-message construction wrong, and one instance has
 * to outlive the message. A field of {@code UILoop} would do that, as {@code splashScreenShown}
 * already does for whether the title screen is up. Worth knowing before adding the first field
 * rather than after.
 *
 * <p>Class MainEvents coded before 261230, commented in full on 261230, comment updated on 261230.
 *
 * @author Rowan Crowther
 */
public class MainEvents {
    /**
     * Logger for the phase transitions, which is currently all these methods do.
     *
     * <p>Field logger coded before 261230, commented in full on 261230.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Builds the receiver. Nothing to wire: there is no channel end here, because messages arrive
     * by being handed to a method rather than by being read - {@code UILoop} owns the queue and
     * this owns the response to what comes off it.
     *
     * <p>Function MainEvents coded before 261230, commented in full on 261230.
     */
    public MainEvents() {
    }

    /**
     * Start-up has finished, so the title screen comes down and the real display goes up. The
     * port of {@code ui_leave_init} ({@code [C] src/ui-display.c}), which resets the visuals,
     * processes the character preference files, reacts to the changes, redraws every term and
     * prints "Please wait..." - and, notably, unsubscribes {@code splashscreen_note}.
     *
     * <p>This is later than the end of the data load. C's {@code start_game}
     * ({@code [C] src/ui-game.c}) signals the event once a character has been loaded or created.
     *
     * <p>The unsubscribe is the part that does not belong here. The subscription lives on the far
     * side of the boundary, so {@code InitHandlers.leaveInit} removes it. What this method will
     * eventually own is the rest: resetting the visuals, loading the preference files, and putting
     * the game display in place of the {@code SplashScreen}.
     *
     * <p>A stub for now: it logs the event's name and does none of the above.
     *
     * <p>Function leaveInit coded before 261230, commented in full on 261230.
     */
    public void leaveInit() {
        // Stub method. TODO code.
        logger.info("Executing EVENT_LEAVE_INIT");
    }

    /**
     * A character exists and play is starting. The port of {@code ui_enter_game}
     * ({@code [C] src/ui-display.c}), which subscribes four handlers: {@code EVENT_MESSAGE}
     * shows a line of text, {@code EVENT_BELL} makes a noise, {@code EVENT_INPUT_FLUSH} discards
     * pending input and {@code EVENT_MESSAGE_FLUSH} prints the messages still waiting.
     *
     * <p>Only {@code EVENT_MESSAGE} brings text with it. The bell carries a category and no text,
     * and the two flush events carry nothing. The channel can already take all four: a
     * {@code GameEventCoreMessage} holding an {@code EventDataMessage} for the first two, and a
     * {@code SimpleCoreMessage} for the flushes. What is missing is a core handler to forward them,
     * and the front end acting on what arrives.
     *
     * <p>A stub for now: it logs the event's name and does none of the above.
     *
     * <p>Function enterGame coded before 261230, commented in full on 261230.
     */
    public void enterGame() {
        // Stub method. TODO code.
        logger.info("Executing EVENT_ENTER_GAME");
    }

    /**
     * Play has ended - the character died, or the player quit. The port of {@code ui_leave_game}
     * ({@code [C] src/ui-display.c}), which removes exactly the four handlers {@link #enterGame}
     * added. Symmetrical by construction, and worth keeping that way: an asymmetry here is a
     * handler that survives into the next session.
     *
     * <p>A stub for now: it logs the event's name and does none of the above.
     *
     * <p>Function leaveGame coded before 261230, commented in full on 261230.
     */
    public void leaveGame() {
        // Stub method. TODO code.
        logger.info("Executing EVENT_LEAVE_GAME");
    }

    /**
     * The dungeon view is coming up, when play starts or on leaving a store. Changing level does not
     * raise this event. The port of {@code ui_enter_world} ({@code [C] src/ui-display.c}), which
     * allows the big cursor, forces a redraw of the inventory, equipment, monster and message
     * panels, subscribes the dungeon view's handlers and lowers {@code screen_save_depth}.
     *
     * <p>Those handlers come in two groups. Two <em>sets</em> route a list of events each to
     * {@code update_sidebar} and {@code update_statusline}. Fourteen single handlers cover the rest,
     * among them the map, bolts and explosions, animation, screen refresh and entering a store.
     *
     * <p>The sidebar set needs no equivalent here: {@code UILoop.loop} already hands each of its
     * events to {@code RedrawRouter}.
     *
     * <p>Unlike {@link #enterGame}, this can happen several times in one session - entering a store
     * leaves the world and returning enters it again - so whatever this eventually allocates has to
     * be safe to allocate twice.
     *
     * <p>A stub for now: it logs the event's name and does none of the above.
     *
     * <p>Function enterWorld coded before 261230, commented in full on 261230.
     */
    public void enterWorld() {
        // Stub method. TODO code.
        logger.info("Executing EVENT_ENTER_WORLD");
    }

    /**
     * The dungeon view is going away, for a store or for the end of the session. The port of
     * {@code ui_leave_world} ({@code [C] src/ui-display.c}), which disallows the big cursor, removes
     * the handlers {@code ui_enter_world} added and raises {@code screen_save_depth}.
     *
     * <p>It is not an exact undo. C leaves the {@code EVENT_ENTER_STORE} handler in place, and adds
     * handlers for {@code EVENT_USE_STORE} and {@code EVENT_LEAVE_STORE}, because a store may be
     * where the player is going.
     *
     * <p>A stub for now: it logs the event's name and does none of the above.
     *
     * <p>Function leaveWorld coded before 261230, commented in full on 261230.
     */
    public void leaveWorld() {
        // Stub method. TODO code.
        logger.info("Executing EVENT_LEAVE_WORLD");
    }
}
