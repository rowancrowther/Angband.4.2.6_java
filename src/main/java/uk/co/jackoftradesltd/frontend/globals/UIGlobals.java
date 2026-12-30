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

package uk.co.jackoftradesltd.frontend.globals;

import uk.co.jackoftradesltd.frontend.screen.TermData;

/**
 * Static holder for the front end's globally-shared UI state: the indentation for wrapped text, and
 * the main and active terminals. The indentation is the Java port of C's {@code text_out_indent}
 * ({@code [C] src/z-textblock.c}). The terminals stand in for two C globals in
 * {@code [C] src/ui-term.c}: {@code angband_term[0]}, the main terminal, and {@code Term}, the one
 * being drawn to now.
 *
 * <p>Of the globals beside {@code text_out_indent} in C, {@code text_out_wrap},
 * {@code text_out_pad} and {@code text_out_file} have no counterpart here yet.
 * {@code text_out_hook} will not get one: each
 * {@link uk.co.jackoftradesltd.frontend.screen.TextOut TextOut} is given its own hook instead.
 *
 * <p>This class previously also wrapped C's file-scoped, five-entry {@code stat_names}
 * abbreviation array ({@code [C] src/ui-entry.c}) via a {@code getStatName(int)}
 * accessor. That was removed on 260919 as a duplicate: the same fixed {@code STR}/{@code INT}/
 * {@code WIS}/{@code DEX}/{@code CON} order already lives as data in
 * {@link uk.co.jackoftradesltd.channel.messages.data.PlayerEventStatusUpdate}'s
 * {@code statString} snapshot field, seeded from the same C order, and is exercised there and in
 * {@link uk.co.jackoftradesltd.middle.enums.Stats#getStatString()} - this class had no test or
 * caller of its own that the data class's coverage didn't already subsume.
 *
 * <p>Class UIGlobals coded before 260911, commented in full on 260919, comment updated on 261230.
 *
 * @author Rowan Crowther
 */
public class UIGlobals {
    /**
     * The current indentation for wrapped text, the Java port of the C original's
     * {@code text_out_indent} ({@code [C] src/z-textblock.c}). In C both text hooks read it as they
     * start a line: {@code text_out_to_file} ({@code z-textblock.c}) writes that many spaces, and
     * {@code text_out_to_screen} ({@code ui-output.c}) starts each wrapped line at that column.
     * C initializes it to {@code 0}, which this mirrors with an explicit static initializer.
     *
     * <p>Field textOutIndent coded before 260911, commented in full on 260911, comment updated on
     * 261230.
     */
    private static int textOutIndent;

    /**
     * The terminal being drawn to now, standing in for C's global {@code Term}
     * ({@code [C] src/ui-term.c}), which {@code Term_activate} changes. {@code null} until
     * {@code SwingUI}'s constructor sets it to the main terminal, the only one there is so far.
     *
     * <p>Field activeTermData coded before 261230, commented in full on 261230.
     */
    private static TermData activeTermData;

    /**
     * The main game terminal, standing in for C's {@code angband_term[0]}
     * ({@code [C] src/ui-term.c}), which {@code ui-term.h} also names {@code term_screen}.
     * {@code null} until {@code SwingUI}'s constructor sets it. Unlike {@link #activeTermData}, it
     * is meant to stay the same when another window becomes the active one.
     *
     * <p>Field mainTermData coded on 261230, commented in full on 261230.
     */
    private static TermData mainTermData;

    /**
     * Starts {@link #textOutIndent} at {@code 0}, as C does. The two terminals are left
     * {@code null}, since neither exists until the front end is built.
     *
     * <p>Static initializer coded before 261230, commented in full on 261230.
     */
    static {
        textOutIndent = 0;
    }

    /**
     * Returns the terminal being drawn to now, standing in for a read of C's global {@code Term}.
     *
     * <p>Function getActiveTermData coded before 261230, commented in full on 261230.
     *
     * @return the active terminal, or {@code null} if no front end has been built
     */
    public static TermData getActiveTermData() {
        return activeTermData;
    }

    /**
     * Returns the main game terminal, standing in for a read of C's {@code angband_term[0]}.
     * {@code UIPlayer.displayPlayer} compares its own terminal with this one to tell whether it is
     * drawing in a subwindow.
     *
     * <p>Function getMainTermData coded on 261230, commented in full on 261230.
     *
     * @return the main terminal, or {@code null} if no front end has been built
     */
    public static TermData getMainTermData() {
        return mainTermData;
    }

    /**
     * Records which terminal is being drawn to now. It only stores the reference: C's
     * {@code Term_activate} ({@code [C] src/ui-term.c}) also runs the terminal's own hooks as it
     * switches, and nothing here does that.
     *
     * <p>Function setActiveTermData coded before 261230, commented in full on 261230.
     *
     * @param activeTermData the terminal now being drawn to
     */
    public static void setActiveTermData(TermData activeTermData) {
        UIGlobals.activeTermData = activeTermData;
    }

    /**
     * Records the main game terminal, standing in for C's assignments to {@code term_screen}, such
     * as the one in {@code [C] src/main-win.c}.
     *
     * <p>Function setMainTermData coded on 261230, commented in full on 261230.
     *
     * @param mainTermData the main terminal
     */
    public static void setMainTermData(TermData mainTermData) {
        UIGlobals.mainTermData = mainTermData;
    }

    /**
     * Returns the current text-output indentation, the Java port of the C original's direct
     * reads of {@code text_out_indent}. Those are in {@code text_out_to_file}
     * ({@code [C] src/z-textblock.c}), {@code text_out_to_screen} ({@code [C] src/ui-output.c}) and
     * {@code display_player_xtra_info} ({@code [C] src/ui-player.c}).
     *
     * <p>Function getTextOutIndent coded before 260911, commented in full on 260911, comment
     * updated on 261230.
     *
     * @return the number of columns to indent wrapped text by
     */
    public static int getTextOutIndent() {
        return textOutIndent;
    }

    /**
     * Sets the text-output indentation, the Java port of the C original's direct assignments to
     * {@code text_out_indent} ({@code [C] src/z-textblock.c}) made by call sites such as
     * {@code ui-birth.c}, {@code ui-store.c} and {@code ui-target.c} around blocks of
     * {@code text_out} calls, each later resetting it back to {@code 0}.
     * {@code show_splashscreen} ({@code [C] src/ui-display.c}) uses it too, to centre the news
     * file on a wide terminal. As with the C global, the value is stored as given, with no range check.
     *
     * <p>Function setTextOutIndent coded before 260911, commented in full on 261230.
     *
     * @param textOutIndent the number of columns to indent wrapped text by
     */
    public static void setTextOutIndent(int textOutIndent) {
        UIGlobals.textOutIndent = textOutIndent;
    }
}
