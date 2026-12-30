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
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;

/**
 * The front end's receiver for character creation's two ends, which so far only logs that each has
 * arrived. The UI-side port of {@code ui_enter_birthscreen} and
 * {@code ui_leave_birthscreen} ({@code [C] src/ui-birth.c}).
 *
 * <p>Separate from {@link MainEvents} because birth is separate in C - {@code ui-birth.c}
 * subscribes its own pair in {@code ui_init_birthstate_handlers}, rather than
 * {@code ui-display.c} carrying them with the rest. The port keeps that division on both sides of
 * the boundary: {@code UIBirth} is the core-side counterpart to this class, exactly as
 * {@code InitHandlers} is to {@code MainEvents}.
 *
 * <p><b>Both methods are stubs that log</b>, for the reason given on {@link MainEvents}: the class
 * exists so that stage 5's split covers every event rather than most of them, and so the drawing
 * has a home before it is written.
 *
 * <p><b>The questions come between the two events, not in them.</b> Both events are one-way
 * reports. In C the first handler stores the quickstart flag and builds the menus, the second frees
 * them, and neither asks the player anything. The asking is done by {@code textui_do_birth}, whose
 * execution causes both events and which is not ported here. Who owns that loop when the core and the front end
 * are on separate threads is undecided, and is deferred to Chapter 5 with the rest of the input:
 * see {@code docs/Chapter_3_UI_Roadmap.md}.
 *
 * <p>Class BirthEvents coded before 261230, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
public class BirthEvents {
    /**
     * Logger for the two transitions, which is currently all these methods do.
     *
     * <p>Field logger coded before 261230.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Builds the receiver. Nothing to wire, for the reason {@link MainEvents#MainEvents()} gives.
     *
     * <p>Function BirthEvents coded before 261230.
     */
    public BirthEvents() {
    }

    /**
     * Logs that character creation is starting, with the quickstart flag. The port of
     * {@code ui_enter_birthscreen} ({@code [C] src/ui-birth.c}), which reads
     * {@code data->flag} into the {@code quickstart_allowed} global and then calls
     * {@code setup_menus()}.
     *
     * <p><b>The flag is the interesting half.</b> C carries "may this player quickstart?" on the
     * event payload, and so does the port: the event arrives as a {@code GameEventCoreMessage}
     * whose payload is an {@code EventDataBoolean}. So far this method only logs the payload.
     *
     * <p>The flag does not affect the menus: {@code setup_menus()} builds the race, class and roller
     * menus whatever it says. {@code textui_do_birth} reads it later, to choose whether birth opens
     * with the quickstart question or with the choice of race.
     *
     * <p>Function enterBirth coded before 261225, commented in full on 261225, updated on 261230
     * once a {@code null} payload was refused by name.
     *
     * @param data the quickstart flag, C's {@code data->flag}; must not be {@code null}
     * @throws IllegalArgumentException if {@code data} is {@code null}
     */
    public void enterBirth(GameEventData data) {
        if (data != null)
            logger.info("Executing EVENT_ENTER_BIRTH\nEvent data: {}", data.toString());
        else {
            String message = "No GameEventData provided for the enterBirth event";
            logger.fatal(message);
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * Character creation has finished. The port of {@code ui_leave_birthscreen}
     * ({@code [C] src/ui-birth.c}), which names the savefile after the player if it has not been
     * named already, and frees the birth menus.
     *
     * <p>Only the second of those belongs on this side. Naming the savefile is core work that C
     * happens to do from a UI file - the port should not inherit that, and this method is the
     * place the split gets decided when birth is written.
     *
     * <p>Function leaveBirth coded before 261230.
     */
    public void leaveBirth() {
        logger.info("Executing EVENT_LEAVE_BIRTH");
    }
}