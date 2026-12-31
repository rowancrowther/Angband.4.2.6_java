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

package uk.co.jackoftradesltd.frontend.screen.hooks;

import uk.co.jackoftradesltd.frontend.screen.enums.TermXtraEventEnum;

/**
 * Callback contract for handling a terminal "extra" event. This is the Java port
 * of the C original's {@code Term_xtra} hook ({@code [C] ui-term.c}), the single
 * entry point through which the core asks the front end to perform
 * platform-specific actions (make a noise, flush input, clear, delay, …). Each
 * front end provides its own implementation.
 *
 * <p>Interface TermEventHook coded before 261231, updated on 261231 to correct the C file name.
 *
 * @author Rowan Crowther
 */
public interface TermEventHook {
    /**
     * Perform the action associated with the given terminal event.
     *
     * <p>Function doSomething coded before 261231.
     *
     * @param event the kind of action requested
     * @param value an event-specific parameter (e.g. a delay in milliseconds)
     */
    void termXtra(TermXtraEventEnum event, int value);
}
