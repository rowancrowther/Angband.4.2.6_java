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

package uk.co.jackoftradesltd.channel.messages.data;

import uk.co.jackoftradesltd.channel.enums.MessageType;

/**
 * {@link GameEventData} payload carrying a message category and, usually, a line of text for the
 * player — the port of the {@code message} arm of C's {@code game_event_data} union
 * ({@code [C] game-event.h}), signalled by {@code event_signal_message}.
 *
 * <p>In the port {@link uk.co.jackoftradesltd.middle.Message} sends it, under two events:
 * <ul>
 *   <li>{@code EVENT_MESSAGE} — a line for the player, with the category that selects its colour.
 *       C sends it from {@code msg}, always as {@code MSG_GENERIC}, and from {@code msgt}
 *       ({@code [C] message.c});</li>
 *   <li>{@code EVENT_SOUND} — the category whose sound to play, with a {@code null} text. C sends
 *       it from {@code sound}, which {@code msgt} calls just before it signals the message.</li>
 * </ul>
 *
 * <p>C also sends this shape under {@code EVENT_BELL}, from {@code bell} with no text, and under
 * {@code EVENT_INITSTATUS}, for the start-up notes and for the savefile notes that {@code note}
 * ({@code [C] savefile.c}) marks {@code MSG_BIRTH}. The port sends its start-up notes as an
 * {@link EventDataString}. Nothing in the port signals {@code EVENT_BELL}, as C's {@code bell} is not
 * ported.
 *
 * <p>C's {@code msg} pointer is borrowed: {@code msg} and {@code msgt} point it at a buffer on their
 * own stack, so a C handler that wants the words later has to copy them. The {@link String} here is
 * immutable, so a handler may keep it.
 *
 * <p>The type travels with the text because the display is what acts on it. Deciding <em>which</em>
 * category a message belongs to is the core's judgement; deciding what that category looks and
 * sounds like is not.
 *
 * <p>The text is always plain, as in C. A message repeated three times is signalled three times
 * with the same words; the repeat count is kept in the message log alone.
 *
 * <p>Neither value is checked or altered here, as C's {@code event_signal_message}
 * ({@code [C] game-event.c}) stores the two as it is given them. A {@code null} text is therefore
 * different from an empty one.
 *
 * <p>Class EventDataMessage coded before 261226, commented in full on 261227.
 *
 * @param type    the category the message falls under, which selects its colour or its sound
 * @param message the text to show, already formatted and without any repeat count, or {@code null}
 *                where the event carries only a category
 * @author Rowan Crowther
 */
public record EventDataMessage(MessageType type, String message) implements GameEventData {
}
