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

package uk.co.jackoftradesltd.frontend.screen.enums;

/**
 * The set of "extra" terminal actions the core can request of a front end,
 * mirroring the {@code TERM_XTRA_*} constants of the C original's terminal layer
 * ({@code [C] ui-term.h}). These are the argument to {@link
 * uk.co.jackoftradesltd.frontend.screen.hooks.TermEventHook}, passed with an int whose meaning
 * depends on the action. Where a constant below does not describe that value, C passes 0 or
 * ignores it.
 *
 * <p>An ordinal is not C's number for the action: C numbers them 1 to 7 and 9 to 13, with no 8,
 * while the ordinals run from 0 to 11. Compare the constants, never their ordinals.
 *
 * <p>The comment above the defines in {@code ui-term.h} has the values of {@code TERM_XTRA_ALIVE}
 * and {@code TERM_XTRA_LEVEL} the wrong way round: "activate" is described under ALIVE and
 * "resume" under LEVEL. The constants below follow what the C code sends.
 *
 * <p>Enum TermXtraEventEnum coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public enum TermXtraEventEnum {
    /**
     * Process pending input and windowing events. The value says whether to wait: non-zero waits for
     * at least one event, and 0 returns at once if none is ready. C's {@code Term_inkey}
     * ({@code [C] ui-term.c}) sends it when the key queue is empty.
     *
     * <p>Constant TERM_XTRA_EVENT coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_EVENT,
    /**
     * Flush all pending input: handle every event that is waiting. C's {@code Term_flush}
     * ({@code [C] ui-term.c}) sends it and then forgets all the keypresses in the queue.
     *
     * <p>Constant TERM_XTRA_FLUSH coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_FLUSH,
    /**
     * Clear the whole terminal window. C's {@code Term_fresh} ({@code [C] ui-term.c}) sends it when a
     * total erase has been asked for.
     *
     * <p>Constant TERM_XTRA_CLEAR coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_CLEAR,
    /**
     * Show or hide the cursor. The value is 1 to show it and 0 to hide it.
     *
     * <p>Constant TERM_XTRA_SHAPE coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_SHAPE,
    /**
     * Flush one row of pending output to the display. The value is the index of the row. C's
     * {@code Term_fresh} ({@code [C] ui-term.c}) sends it after redrawing a row, unless the term's
     * {@code never_frosh} flag is set.
     *
     * <p>Constant TERM_XTRA_FROSH coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_FROSH,
    /**
     * Flush all pending output to the display. C's {@code Term_fresh} ({@code [C] ui-term.c}) sends it
     * last, once the rows and the cursor have been drawn.
     *
     * <p>Constant TERM_XTRA_FRESH coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_FRESH,
    /**
     * Make a beep. C sends it for a bell message ({@code [C] ui-input.c}) and as a warning on repeated
     * interrupts ({@code [C] ui-signals.c}).
     *
     * <p>Constant TERM_XTRA_NOISE coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_NOISE,
    /**
     * Give the front end a chance to handle random events when "bored". C's {@code Term_inkey}
     * ({@code [C] ui-term.c}) sends it every time it is asked for a key, even if one is already
     * queued, unless the term's {@code never_bored} flag is set.
     *
     * <p>Constant TERM_XTRA_BORED coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_BORED,
    /**
     * React to a change in global settings, such as the colour table or the graphics mode. C's
     * {@code do_cmd_redraw} ({@code [C] ui-command.c}) sends it before redrawing the windows.
     *
     * <p>Constant TERM_XTRA_REACT coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_REACT,
    /**
     * Suspend or resume the terminal; C calls this changing the "hard" level. The value is 0 to
     * suspend and 1 to resume. C's {@code handle_signal_suspend} ({@code [C] ui-signals.c}) sends 0
     * just before it stops the process and 1 when the process continues.
     *
     * <p>Constant TERM_XTRA_ALIVE coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_ALIVE,
    /**
     * Tell a term that it has become active or inactive; C calls this changing the "soft" level, which
     * has nothing to do with dungeon levels. The value is 1 for active and 0 for inactive. C's
     * {@code Term_activate} ({@code [C] ui-term.c}) sends 0 to the old term and 1 to the new one.
     *
     * <p>Constant TERM_XTRA_LEVEL coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_LEVEL,
    /**
     * Pause for a number of milliseconds, given by the value. C uses it to time visual effects.
     *
     * <p>Constant TERM_XTRA_DELAY coded before 261231, commented in full on 261231.
     *
     * @author Rowan Crowther
     */
    TERM_XTRA_DELAY
}
