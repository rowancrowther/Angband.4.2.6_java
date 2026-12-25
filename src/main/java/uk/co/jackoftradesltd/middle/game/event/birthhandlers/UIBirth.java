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

package uk.co.jackoftradesltd.middle.game.event.birthhandlers;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.Sender;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;
import uk.co.jackoftradesltd.middle.game.event.EventsHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;

/**
 * The birth-screen event handlers: the enter/leave pair for character creation, and their
 * registration. The port of {@code ui_init_birthstate_handlers()} ({@code [C] src/ui-birth.c}),
 * which C calls from {@code init_display()} alongside the other start-up subscriptions.
 *
 * <p>Split out from {@code InitHandlers} the same way C splits {@code ui-birth.c} from
 * {@code ui-display.c} - birth is a self-contained screen with its own state machine, and it will
 * grow the most of the four phases. {@code InitHandlers.initHandlers()} calls into here, so there
 * is still one entry point for the whole of start-up.
 *
 * <p>Both handlers log the event and forward it to the UI thread, where {@code BirthEvents}
 * receives it. C's counterparts do the work themselves: one stores the quickstart flag and sets up
 * the birth menus, the other names the savefile if it has no name and frees the menus.
 *
 * <p><b>Instance-shaped, and holding a sender.</b> Stage 5 turned the start-up handlers from
 * statics reaching {@code StatusDisplayHolder} into objects holding the channel end they report on,
 * and this follows {@code InitHandlers} into that shape rather than being left behind - the two are
 * one subsystem, and a half-converted one is harder to read than either whole.
 *
 * <p>Class UIBirth coded before 261225, commented in full on 261225.
 *
 * @author Rowan Crowther
 */
public class UIBirth {
    /**
     * Logger for the birth transitions.
     *
     * <p>Field logger coded before 261225, commented in full on 261225.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * The core's writing end of the UI thread's inbox, handed down by
     * {@code InitHandlers.initHandlers()} so both halves of start-up report on the same end.
     *
     * <p>Both handlers send on it, one way, as the init handlers do. The birth screen is also where
     * the input boundary lands, with the core sending a request and blocking on the UI channel for
     * the reply; nothing here does that yet.
     *
     * <p>Typed as {@link Sender} rather than the concrete {@code CoreSender} for the reason
     * {@code InitHandlers} records on its own field: one {@code send} is the whole requirement, and
     * the payload type is what stops anything travelling the wrong way.
     *
     * <p>Field coreSender coded before 261225, commented in full on 261225.
     */
    private final Sender<CoreMessage> coreSender;

    /**
     * Build the birth handlers around the channel end they will report on.
     *
     * <p>Constructing does not subscribe anything; {@link #uiInitBirthstateHandlers()} does.
     *
     * @param coreSender the core's sending end of the core channel
     */
    public UIBirth(Sender<CoreMessage> coreSender) {
        this.coreSender = coreSender;
    }
    
    /**
     * Subscribe the birth handlers to the live event bus. Called from
     * {@code InitHandlers.initHandlers()}, so the birth screen is listening before any character
     * can be rolled.
     *
     * <p>Reads the bus at call time rather than taking it as a parameter, so it wires whichever bus
     * is live - the same convention {@code InitHandlers} follows. Not idempotent, for the same
     * reason: a second call registers both handlers a second time, as would a second instance
     * wired to one bus.
     *
     * <p>Registers bound method references, so the bus holds this object and nothing else needs to
     * keep it alive - the same arrangement {@code InitHandlers} relies on.
     */
    public void uiInitBirthstateHandlers() {
        EventsHandler eventsHandler = GameEngine.getEventsBusHandler();
        eventsHandler.eventAddHandler(GameEventType.EVENT_ENTER_BIRTH, this::uiEnterBirthscreen);
        eventsHandler.eventAddHandler(GameEventType.EVENT_LEAVE_BIRTH, this::uiLeaveBirthscreen);
    }

    /**
     * Character creation is starting. C's {@code ui_enter_birthscreen} ({@code ui-birth.c}) stores
     * the quickstart flag and sets the birth menus up here; this logs the event and forwards it to
     * the UI thread with its payload.
     *
     * <p>Function uiEnterBirthscreen coded before 261225, commented in full on 261225.
     *
     * @param eventType the event being handled, always {@code EVENT_ENTER_BIRTH}
     * @param data      the quickstart flag, forwarded without being read
     */
    private void uiEnterBirthscreen(GameEventType eventType, GameEventData data) {
        logger.info("Entering birthscreen");
        coreSender.send(new CoreMessage.GameEventCoreMessage(eventType, data));
    }

    /**
     * Character creation has finished. C's {@code ui_leave_birthscreen} ({@code ui-birth.c}) names
     * the savefile if it has no name and frees the birth menus here; this logs the event and
     * forwards it to the UI thread without a payload.
     *
     * <p>Function uiLeaveBirthscreen coded before 261225, commented in full on 261225.
     *
     * @param eventType the event being handled, always {@code EVENT_LEAVE_BIRTH}
     * @param data      the payload; not read
     */
    private void uiLeaveBirthscreen(GameEventType eventType, GameEventData data) {
        logger.info("Leaving birthscreen");
        coreSender.send(new CoreMessage.SimpleCoreMessage(eventType));
    }
}
