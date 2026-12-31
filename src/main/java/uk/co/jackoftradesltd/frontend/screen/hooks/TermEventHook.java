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
 * Carries out the "extra" actions of a terminal, such as making a noise, flushing input, clearing the
 * window or pausing. This is the port of the {@code xtra_hook} function pointer in C's
 * {@code struct term} ({@code [C] src/ui-term.h}). The actions are those in {@link TermXtraEventEnum};
 * drawing the cursor, text and tiles belongs to the other hooks of
 * {@link uk.co.jackoftradesltd.frontend.screen.Term}.
 *
 * <p>In C the rest of the program reaches the hook through {@code Term_xtra}
 * ({@code [C] src/ui-term.c}), which does nothing but return an error code if the hook is not set.
 *
 * <p>Interface TermEventHook coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public interface TermEventHook {
    /**
     * Perform the given action. An implementation may ignore an action it has no use for: C's
     * {@code Term_xtra_win} ({@code [C] src/main-win.c}) handles seven of the twelve.
     *
     * <p>C's hook returns an error code, which no caller of {@code Term_xtra} uses, so this returns
     * nothing.
     *
     * <p>Function termXtra coded before 261231, commented in full on 261231.
     *
     * @param event the action requested
     * @param value a number whose meaning depends on the action, such as a delay in milliseconds; see
     *              {@link TermXtraEventEnum}
     */
    void termXtra(TermXtraEventEnum event, int value);
}
