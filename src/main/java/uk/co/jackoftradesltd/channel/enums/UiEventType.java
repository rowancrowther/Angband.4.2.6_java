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
 * The kinds of event the UI works with: the port of C's {@code ui_event_type} in
 * {@code ui-event.h}. The first four after {@link #EVT_NONE} are raw input from the display; the
 * last four are what a menu makes of that input.
 *
 * <p>C numbers these as separate bits ({@code 0x0001} to {@code 0x0080}), so that several can be
 * combined into one mask, as {@code menu_select()} in {@code ui-menu.c} does with its
 * {@code notify} argument. The constants here carry no number: a combination is held as a
 * {@link uk.co.jackoftradesltd.channel.utils.Flag} of this type instead.
 *
 * <p>Class UiEventType coded before 261224, commented in full on 261224.
 *
 * @author Rowan Crowther
 */
public enum UiEventType {
    /**
     * No event. C gives it the value 0, so it is what an empty {@code ui_event} holds and it can
     * never match a bit test. A Java set that has this constant switched on does report it as present,
     * so it should not be put into a set standing for a C mask.
     *
     * <p>Constant EVT_NONE coded before 261224, commented in full on 261224.
     */
    EVT_NONE,

    /**
     * A keypress.
     *
     * <p>Constant EVT_KBRD coded before 261224, commented in full on 261224.
     */
    EVT_KBRD,

    /**
     * A mouse press.
     *
     * <p>Constant EVT_MOUSE coded before 261224, commented in full on 261224.
     */
    EVT_MOUSE,

    /**
     * The display was resized. {@code ui-term.c} raises it, and the game and the menus respond by
     * redrawing.
     *
     * <p>Constant EVT_RESIZE coded before 261224, commented in full on 261224.
     */
    EVT_RESIZE,

    /**
     * An on-screen button was pressed. The input functions in {@code ui-input.c} turn it into a
     * keypress for callers that only want keys.
     *
     * <p>Constant EVT_BUTTON coded before 261224, commented in full on 261224.
     */
    EVT_BUTTON,

    /**
     * Leave the current menu. One of the abstract events a menu produces in response to input;
     * {@code menu_select()} in {@code ui-menu.c} always reports it to its caller.
     *
     * <p>Constant EVT_ESCAPE coded before 261224, commented in full on 261224.
     */
    EVT_ESCAPE,

    /**
     * The menu cursor has moved.
     *
     * <p>Constant EVT_MOVE coded before 261224, commented in full on 261224.
     */
    EVT_MOVE,

    /**
     * A menu entry has been chosen. {@code menu_select()} always reports it to its caller.
     *
     * <p>Constant EVT_SELECT coded before 261224, commented in full on 261224.
     */
    EVT_SELECT,

    /**
     * Switch to another menu or panel, as between the columns of the birth screen.
     * {@code menu_select()} always reports it to its caller.
     *
     * <p>Constant EVT_SWITCH coded before 261224, commented in full on 261224.
     */
    EVT_SWITCH
}
