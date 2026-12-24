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
 * What the front end can ask of the core about its life, as opposed to about the game. Travels in
 * {@link uk.co.jackoftradesltd.channel.messages.UIMessage.LifecycleUIMessage}, and the counterpart of
 * {@link CoreLifecycleEvent}.
 *
 * <p>These bracket a run: the core is told when to begin and when to stop, and says nothing in
 * between about either. In C a run begins when {@code main()} calls {@code play_game()}. How it
 * ends depends on the route. The save-and-quit command ({@code textui_quit} in
 * {@code ui-command.c}) lets {@code play_game()} save and return to {@code main()}. Closing the
 * window need not return: the {@code WM_CLOSE} case in {@code main-win.c}, for one, saves the game
 * and calls {@code quit()} on the spot when a character is in play, and refuses the close if a menu
 * is open. With the game on its own thread both ends of the run have to become
 * messages, because the front end can no longer simply call the game.
 *
 * <p>Class UILifecycleEvent coded before 261224, commented in full on 261224.
 *
 * @author Rowan Crowther
 */
public enum UILifecycleEvent {
    /**
     * Begin. Sent once, when the front end is ready to display what the core produces — the port
     * of the moment C's {@code main()} calls into the game.
     *
     * <p>C's {@code play_game()} is told whether to load, create or select a character by its
     * {@code game_mode_type} argument. This constant carries nothing of the kind: the core is built
     * with the parsed command line, {@code StartupOptions}, which holds those choices.
     *
     * <p>Outstanding: the core only logs this. {@code Core.gameLoop} loads the game data without
     * waiting for it, and character birth, which it is meant to set off, is not connected to it yet.
     *
     * <p>Constant START coded before 261224, commented in full on 261224.
     */
    START,

    /**
     * Save the game and shut down. C gets the same pairing from {@code play_game()}: once
     * {@code textui_quit} has cleared {@code player->upkeep->playing}, the command loop ends and
     * {@code close_game()} saves. The two are one request because the front end is never entitled
     * to ask for a shutdown that skips the save; separating them would make "quit without saving"
     * expressible. That is this port's rule rather than C's, where some exits do skip the save: the
     * {@code SDL_QUIT} case in {@code main-sdl.c} quits without one if a menu is open.
     *
     * <p>Asynchronous: this asks, and the core replies with {@link CoreLifecycleEvent#STOPPED}
     * when it is done. The front end must wait for that reply rather than exiting on having sent
     * this. The exception is a UI thread ended by an exception, whether a crash or a quit:
     * {@code Main.startSwingUI} sends this and, unless {@code debug} is set, exits the JVM at once.
     *
     * <p>Outstanding: nothing is saved yet. The core answers with {@code STOPPED} straight away;
     * the save belongs before that reply.
     *
     * <p>Constant SAVE_AND_STOP coded before 261224, commented in full on 261224.
     */
    SAVE_AND_STOP
}
