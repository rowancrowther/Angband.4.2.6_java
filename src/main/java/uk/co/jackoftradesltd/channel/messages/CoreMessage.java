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

package uk.co.jackoftradesltd.channel.messages;

import uk.co.jackoftradesltd.channel.enums.CoreLifecycleEvent;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;

/**
 * Everything the core can say to the front end.
 * <p>
 * The members are <strong>one record per way of carrying data, not one per occasion</strong>. The
 * tempting alternative — a record for the splash screen, one for a progress line, one for
 * redrawing a character — grows without bound and was rejected for that reason: the game has
 * barely started before there are a dozen of them. The occasion travels in {@link GameEventType},
 * and a game event picks its record by what it carries: a {@link SimpleCoreMessage} for nothing, or
 * a {@link GameEventCoreMessage} for a {@link GameEventData} payload. The payload classes start from
 * the members of C's {@code game_event_data} union ({@code game-event.h}) and the port adds its own,
 * so a new shape of data is normally a new {@link GameEventData} class rather than a new record here.
 * <p>
 * Text is the special case, with two records of its own. The startup progress notes travel as a
 * {@link TextCoreMessage}, and {@link TextCoreCategoryMessage} is for a note that needs its message
 * category as well. Any other event that carries a string, such as {@code EVENT_PLAYER_NAME}, goes
 * as a {@link GameEventCoreMessage} holding an {@code EventDataString}. The front end's loop acts on
 * a {@link TextCoreMessage} only for {@code EVENT_INITSTATUS}, so any other event sent that way is
 * ignored.
 * <p>
 * What is <em>not</em> here is as deliberate: no message says "draw this at row 5 in red". Those
 * are C's {@code term} hooks, and in C they are the front end's to call: the core signals
 * {@code EVENT_HP} and the front end decides where the health bar lives. The debug commands in
 * {@code cmd-wizard.c} are an exception, printing straight to the terminal. Putting
 * drawing primitives on the channel would hand the core a screen layout, which is the coupling
 * this whole arrangement exists to remove. <b>What crosses a channel is the event, not the
 * drawing.</b>
 * <p>
 * Sealed, so a {@code switch} in the front end covering every member needs no {@code default}, and
 * adding another breaks the build at every place that must learn about it. That is the intended
 * way to find them.
 * <p>
 * Interface CoreMessage coded before 261225, commented in full on 261225.
 *
 * @see UIMessage the traffic going the other way
 */
public sealed interface CoreMessage extends ChannelMessage permits CoreMessage.SimpleCoreMessage,
        CoreMessage.TextCoreMessage, CoreMessage.LifecycleCoreMessage, CoreMessage.GameEventCoreMessage,
        CoreMessage.TextCoreCategoryMessage {

    /**
     * A game event with no data beyond the fact that it happened — the port of C's
     * {@code event_signal()}. The phase changes that carry nothing travel this way, for example
     * {@code EVENT_ENTER_INIT} and {@code EVENT_LEAVE_WORLD}. {@code EVENT_ENTER_BIRTH} does not: it
     * carries the quickstart flag, so it goes as a {@link GameEventCoreMessage}.
     * <p>
     * Record SimpleCoreMessage coded before 261225, commented in full on 261225.
     *
     * @param gameEventType which event occurred
     */
    record SimpleCoreMessage(GameEventType gameEventType) implements CoreMessage {
    }

    /**
     * A game event carrying one string and nothing else — the shape of C's
     * {@code event_signal_string()}. It carries the startup progress notes, such as
     * {@code Initializing world...}, under {@code EVENT_INITSTATUS}.
     * <p>
     * C sends those notes with {@code event_signal_message()} and a category of 0,
     * {@code MSG_GENERIC}. This record drops the category, which loses nothing for a startup
     * progress note. A note whose category matters belongs in a {@link TextCoreCategoryMessage}.
     * <p>
     * Record TextCoreMessage coded before 261225, commented in full on 261225.
     *
     * @param gameEventType which event occurred
     * @param message       the text it carries
     */
    record TextCoreMessage(GameEventType gameEventType, String message) implements CoreMessage {
    }

    /**
     * Protocol rather than gameplay: the core reporting on its own life, currently only that it
     * has stopped and the front end may now close. C has no counterpart, neither a
     * {@code game_event_type} nor a member of {@code game_event_data} ({@code game-event.h}),
     * because its core and display run on one thread.
     * <p>
     * It is sent from two places: {@code Core.handleChannelOutput}, in reply to
     * {@code SAVE_AND_STOP}, and the uncaught-exception handler that {@code Main.main} sets on the
     * core thread. So it does not promise a clean stop, or a saved game.
     * <p>
     * The meaning sits in the enum field rather than in the record's identity — one record with
     * {@link CoreLifecycleEvent#STOPPED} in it, not a {@code StoppedCoreMessage}. With a
     * single-constant enum the two are equivalent today; the field is the shape that stays right
     * as the enum grows.
     * <p>
     * Record LifecycleCoreMessage coded before 261225, commented in full on 261225.
     *
     * @param event what the core is reporting
     */
    record LifecycleCoreMessage(CoreLifecycleEvent event) implements CoreMessage {
    }

    /**
     * A game event with a {@link GameEventData} payload, which may be as small as one flag or one
     * string — the port of C's pairing of a {@code game_event_type} with a {@code game_event_data} union in
     * the {@code game_event_handler} callback ({@code game-event.h}). The {@code void *user}
     * context pointer that callback also carries has no counterpart here: that parameter exists so
     * one handler function can serve several registrations, and a channel message has no such
     * fan-out to thread state through.
     * <p>
     * A C handler works out which member of the union is live from {@code type}. In Java the payload
     * says so itself: {@link GameEventData} is a marker interface and the implementing class
     * <em>is</em> the tag. The event type still says what the values mean — an {@code EventDataStat}
     * is hit points under {@link GameEventType#EVENT_HP} and spell points under
     * {@link GameEventType#EVENT_MANA}. Some classes port a union member, for example
     * {@code EventDataGrid} for {@code point} and {@code EventDataExplosion} for {@code explosion};
     * others, such as {@code EventDataStat} and {@code EventDataInt}, are the port's own, because C's
     * front end reads those values straight from the shared {@code player}.
     * <p>
     * {@link GameEventType#EVENT_MISSILE}'s implementation, {@code EventDataMissile}, is still on the
     * core side in {@code middle.game.event}, because it holds a core object; see that constant's own
     * note.
     * <p>
     * Record GameEventCoreMessage coded before 260909, commented in full on 260909, updated on 261224
     * for {@code EventDataMissile} and on 261225 for what the payload can be.
     *
     * @param gameEventType which event occurred
     * @param data          the event's payload, whose runtime class says how to read it;
     *                      {@code null} if the event was signalled without one, which nothing here
     *                      refuses
     */
    record GameEventCoreMessage(GameEventType gameEventType, GameEventData data) implements CoreMessage {
    }

    /**
     * A game event carrying a line of text and its message category — the shape of C's
     * {@code event_signal_message()} ({@code game-event.c}), which fills the {@code message} member
     * of {@code game_event_data} with the same two values.
     * <p>
     * It exists for the notes that {@code note()} ({@code savefile.c}) sends while a savefile loads,
     * such as {@code Savefile is corrupted -- incorrect file header.} They share
     * {@code EVENT_INITSTATUS} with the startup progress notes, and only the category
     * {@code MSG_BIRTH} marks them out: {@code splashscreen_note()} ({@code ui-display.c}) prints
     * each on its own row and pauses, where any other category overwrites one centred line.
     * <p>
     * Outstanding, and parked on 261225 ({@code docs/Parked.md}): nothing sends this record yet.
     * {@code InitHandlers.splashScreenNote} forwards only an {@code EventDataString}, and
     * {@code UILoop.loop} receives this record but does nothing with it.
     * <p>
     * Record TextCoreCategoryMessage coded on 261225, commented in full on 261225.
     *
     * @param gameEventType which event occurred
     * @param type          the category the text falls under
     * @param message       the text it carries
     */
    record TextCoreCategoryMessage(GameEventType gameEventType, MessageType type, String message) implements CoreMessage {}
}
