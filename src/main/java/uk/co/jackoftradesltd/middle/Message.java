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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.middle;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.middle.player.enums.PlayerOptionEnum;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IllegalFormatException;
import java.util.Locale;

/**
 * The engine's outbound message channel - the port of C's {@code msg}/{@code msgt} family
 * ({@code src/message.c}). The middle layer calls this to surface a line of text to the player
 * without knowing how the front-end displays it.
 *
 * <p>Each call, in C's order, cuts the formatted text to fit C's 1024-byte buffer (1023
 * characters), records it in the recent-message log (C's {@code message_add}), and then signals
 * an {@link GameEventType#EVENT_MESSAGE} carrying the text and its {@link MessageType}, leaving
 * display entirely to whichever front-end has registered a handler. {@link #messageType} also
 * raises an {@link GameEventType#EVENT_SOUND} between the log write and the message event, as
 * C's {@code msgt} does; {@link #message} does not, as C's {@code msg} does not. Nothing here
 * knows about screens or colours, and the audio itself is left to a front-end sound module.
 *
 * <p>The text signalled is always the plain text. The repeat count of consecutive identical
 * messages is kept in the log alone, as in C, for a front-end that walks the log to render.
 *
 * <p>Callers that pass caller-controlled text should send it as a {@code "%s"} argument (as
 * {@link uk.co.jackoftradesltd.middle.game.gameengine.Command#getString} does) so a stray {@code %}
 * is not read as a format directive - mirroring C's {@code msg("%s", text)} idiom, and the reason
 * the doc comment on C's {@code msg} warns never to hand a string read from a file straight to it.
 *
 * <p><b>ASCII only.</b> All message text is assumed to be ASCII. C cuts at 1023 <em>bytes</em>
 * and Java cuts at 1023 <em>characters</em>; the two agree only for ASCII, so the cut here is
 * exact for ASCII text and unspecified for anything else (multi-byte text would keep more
 * characters than C does, and a supplementary character could be split).
 *
 * <p><b>Accepted format vocabulary.</b> C formats with {@code vstrnfmt} ({@code src/z-form.c}),
 * this port with {@link String#format}. The two share a core, and only that core is accepted:
 * <ul>
 *   <li>{@code %%} - a literal percent sign.</li>
 *   <li>{@code %s} - a string; {@code %c} - a character; {@code %d} - a decimal integer.</li>
 *   <li>{@code %x}, {@code %X}, {@code %o} - hexadecimal and octal integers.</li>
 *   <li>{@code %f}, {@code %e}, {@code %E} - floating point, except that the last digit can
 *       differ when the part rounded off is a half or very close to one: {@code %.1f} of 0.25 is
 *       {@code 0.2} in C and {@code 0.3} in Java. Two further differences are accepted: an
 *       infinity or not-a-number is {@code inf} or {@code nan} in C and {@code Infinity} or
 *       {@code NaN} in Java, and past about 17 significant digits C prints the binary value
 *       exactly where Java writes zeros ({@code %.0f} of 1e23 is
 *       {@code 99999999999999991611392} in C and {@code 100000000000000000000000} in
 *       Java).</li>
 *   <li>A width, with any of the conversions above except {@code %%}.</li>
 *   <li>A {@code .precision}, with {@code %s}, {@code %f}, {@code %e} and {@code %E} only.</li>
 *   <li>The {@code -} flag, with a width and without the {@code 0} flag.</li>
 *   <li>The {@code 0} flag, with a width, for the integer and floating-point conversions.</li>
 *   <li>The {@code +} flag, with {@code %d}, {@code %f}, {@code %e} and {@code %E} only.</li>
 * </ul>
 * Everything else is out of vocabulary. Some of it fails and some of it silently gives
 * different text, and the silent cases are the dangerous ones:
 * <ul>
 *   <li>Valid in C, an error in Java: {@code %i}, {@code %u}, the {@code l} modifier
 *       ({@code %ld}, {@code %lu}), a {@code *} width or precision, and {@code %p}.</li>
 *   <li>Also valid in C, an error in Java: a precision on an integer or a character
 *       ({@code %.3d}, {@code %.1c}), {@code +} with {@code %x}, {@code %X} or {@code %o}, a
 *       {@code -} or {@code 0} flag with no width ({@code %-d}, {@code %0d}), and {@code -} and
 *       {@code 0} together ({@code %-05d}).</li>
 *   <li>The {@code +} and {@code 0} flags with {@code %s} or {@code %c}: C documents them as
 *       unsafe, Java throws for them.</li>
 *   <li>Valid in both with different meanings: {@code %n} (C stores the length written so far
 *       and takes a pointer; Java emits a line separator and takes no argument), and
 *       {@code %g} (the two differ over trailing zeros and when the exponent form is chosen).</li>
 *   <li>A {@code null} argument to {@code %s}: C writes the empty string, Java writes
 *       {@code "null"}. Callers must not pass one.</li>
 *   <li>Java-only conversions ({@code %b}, {@code %h}, {@code %t}, {@code %S}) are errors in C
 *       and must not be used here.</li>
 *   <li>The {@code ,} flag is Java-only too, but C does not treat it as an error: {@code %,d} of
 *       1234 is the literal text {@code %,d} in C (with glibc's {@code snprintf}) and
 *       {@code 1,234} in Java. It must not be used here either.</li>
 * </ul>
 *
 * <p><b>Locale.</b> C's {@code vstrnfmt} formats in the "C" locale, so this port formats under
 * {@link Locale#ROOT} rather than the JVM default. Without that, {@code %f} on a machine set to a
 * decimal-comma locale would give {@code 1,500000} where C gives {@code 1.500000}.
 *
 * <p><b>A zero character is dropped.</b> {@code vstrnfmt} copies each formatted piece only up to
 * its first {@code \0}, so {@code %c} given a {@code \0} (which C's {@code gear_to_label} returns
 * for an item it cannot label) adds nothing and the rest of the message carries on. The port gets
 * the same text by removing every {@code \0} after formatting and before the cut. The one
 * difference, accepted, is a left-justified width: {@code [%-5c]} with {@code \0} is {@code []}
 * in C, which loses the padding that follows the zero, and four spaces between the brackets here.
 *
 * <p><b>Malformed patterns become an empty message, as in C.</b> When {@code vstrnfmt} meets an
 * illegal conversion or an unterminated {@code %} it empties the buffer, and C's {@code msg}
 * and {@code msgt} carry on regardless: an empty string is logged and an empty
 * {@link GameEventType#EVENT_MESSAGE} is signalled (with the sound, for {@code msgt}). Here the
 * {@link IllegalFormatException} from {@link String#format} is caught and the text is set to
 * {@code ""}, after which the call follows the ordinary path, so the log, the sound and the event
 * all see the empty message exactly as C's do. The one addition is a warning written to the
 * logger, naming the offending pattern, which C does not do. A {@code null} pattern is not an
 * {@link IllegalFormatException} and is not caught.
 *
 * <p>One accepted difference: {@code vstrnfmt} stops reading the pattern when an ordinary
 * character or a {@code %%} meets a full buffer, so it never reaches a bad conversion after that
 * point. {@link String#format} reads the whole pattern first, so 1024 ordinary characters followed
 * by {@code %q} is 1023 characters in C and an empty message here. See
 * {@code docs/Accepted_Deviations.md}.
 *
 * <p>Class Message coded before 261125, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class Message {
    /**
     * The most characters a formatted message may keep - C's {@code sizeof(buf) - 1} for the
     * {@code char buf[1024]} that {@code msg} and {@code msgt} format into, the last byte being
     * the terminator. Passed to {@link #cutToLength} by {@link #message} and {@link #messageType}.
     *
     * <p>Field maxMessageLength coded on 261125, commented in full on 261126, renamed from
     * truncate on 270102.
     */
    private static final int maxMessageLength = 1023;

    /**
     * Where a malformed format pattern is reported. C's {@code vstrnfmt} fails silently, so this
     * has no C counterpart; it exists so that a bad pattern, which becomes a blank message, can
     * still be traced to its source.
     *
     * <p>Field logger coded before 261125, commented in full on 261126.
     */
    private static final Logger logger = LogManager.getLogger();
    
    /**
     * How many messages the log keeps before the oldest is discarded - the port of C's
     * {@code messages->max}, set to the same 2048 in {@code messages_init} ({@code
     * src/message.c}).
     *
     * <p>Field queueSize coded before 261125, commented in full on 261126.
     */
    private static final int queueSize = 2048;

    /**
     * The recent-message log, newest first: the port of the doubly-linked {@code message_t}
     * chain hanging off C's {@code messages} ({@code src/message.c}).
     *
     * <p>Held newest-at-the-head so that {@code peekFirst} is C's {@code messages->head} - the
     * entry {@link #messageAdd} compares against when deciding whether a message is a repeat -
     * and the tail is C's {@code messages->tail}, the oldest, which is what gets dropped when
     * the log is full. A {@link Deque} is the natural fit because both ends are worked: pushed
     * at the head, trimmed at the tail.
     *
     * <p>The {@code queueSize} passed to the constructor is only an initial-capacity hint;
     * {@link ArrayDeque} is unbounded, so the cap is enforced explicitly by the
     * {@code removeLast} in {@link #messageAdd}.
     *
     * <p>The field is {@code final}: the reference is fixed for the life of the class, and only
     * the contents change. That is what makes the "never replaced" claim in {@link #message} and
     * {@link #messageType} a compile-time fact rather than a convention.
     *
     * <p>Field messageLog coded before 261125, commented in full on 261126.
     */
    private static final Deque<MessageT> messageLog = new ArrayDeque<>(queueSize);

    /**
     * Not instantiable: like the C {@code message.c} functions, everything here is static and
     * works on the one shared log.
     *
     * <p>Function Message coded before 261125, commented in full on 261126.
     */
    private Message() {
    }

    /**
     * Formats a message and announces it to the player — the port of C's {@code msg}
     * ({@code src/message.c}), which is {@code msgt} tagged {@code MSG_GENERIC} and with no sound
     * attached.
     *
     * <p>The text is formatted, cut to 1023 characters (C formats into {@code char buf[1024]}),
     * logged with {@link MessageType#MSG_GENERIC} through {@link #messageAdd}, and raised as an
     * {@link GameEventType#EVENT_MESSAGE} carrying that type and the plain text, leaving it to the
     * front-end to decide how it is shown. Use {@link #messageType} instead when the message should
     * be tagged with a specific type so the front-end can colour it or play a sound.
     *
     * <p>Text that did not come from a literal here should be passed as a {@code "%s"} argument
     * rather than as the pattern itself, so a stray {@code %} in an object or monster name is not
     * read as a format directive.
     *
     * <p>A pattern {@link String#format} rejects is treated as C treats one {@code vstrnfmt}
     * rejects: the text becomes {@code ""} and the message is still logged and signalled, blank.
     * A warning is also written to the logger. See the class comment for the accepted format
     * vocabulary.
     *
     * <p><b>Port divergence:</b> C's {@code msg} returns silently while {@code messages} is still
     * {@code NULL}, before {@code messages_init} has run or after {@code messages_free}. This port
     * has no such guard: {@link #messageLog} is created with the class and never replaced, so
     * there is no "store not loaded" state to check for. It cannot bite in play, where the log
     * exists before any message is sent. See {@code docs/Accepted_Deviations.md}.
     *
     * <p>Method message coded before 261125, commented in full on 261126.
     *
     * @param message the message text, or a {@link String#format} pattern when {@code args} is given
     * @param args    optional format arguments substituted into {@code message}
     */
    public static void message(String message, Object... args) {
        String toSend = formatMessage(message, args);
        toSend = cutToLength(toSend, maxMessageLength);

        messageAdd(toSend, MessageType.MSG_GENERIC);

        GameEngine.getEventsBusHandler().eventSignalMessage(GameEventType.EVENT_MESSAGE,
                MessageType.MSG_GENERIC, toSend);
    }
    
    /**
     * Formats a message pattern with its arguments - the stand-in for C's {@code vstrnfmt} call in
     * {@code msg} and {@code msgt}. Does not cut, log or signal; the callers do that with what
     * this returns.
     *
     * <p>Formats under {@link Locale#ROOT}, not the JVM default, because C's {@code vstrnfmt}
     * hands each directive to {@code snprintf} in the "C" locale: {@code %f} of 1.5 is always
     * {@code 1.500000}, never {@code 1,500000}. A pattern {@link String#format} rejects gives
     * {@code ""}, as C's emptied buffer does, and a warning is written to the logger. A
     * {@code null} pattern is not an {@link IllegalFormatException} and throws.
     *
     * <p>Every {@code \0} is removed from the formatted text, because C's {@code vstrnfmt} copies
     * each formatted piece only up to its first one. It is done here, before the cut, so a removed
     * character does not count towards the 1023. The class comment gives the accepted differences
     * from {@code vstrnfmt}.
     *
     * <p>Function formatMessage coded on 261125, commented in full on 270102, renamed from
     * parseSendMessage on 270102, {@code \0} removal added on 270102.
     *
     * @param message the format pattern
     * @param args    the arguments substituted into {@code message}
     * @return the formatted text without any {@code \0}, or {@code ""} if the pattern is
     * malformed
     */
    private static String formatMessage(String message, Object... args) {
        try {
            String result = String.format(Locale.ROOT, message, args);
            return result.replace("\0", "");
        } catch (IllegalFormatException e) {
            // Deliberate, not swallowed: C's vstrnfmt empties the buffer on a bad pattern and msg/msgt
            // carry on, so the blank message is still logged and signalled. The warning is Java-only.
            logger.warn("Exception while trying to send message: {}", message, e);
            return "";
        }
    }

    /**
     * Formats a message, records it in the log and announces it under a specific message type —
     * the port of C's {@code msgt} ({@code src/message.c}) together with the {@code message_add}
     * it calls.
     *
     * <p>Differs from {@link #message} in that the type travels with the message, and in the sound:
     * after the log write and before the {@link GameEventType#EVENT_MESSAGE} is signalled it calls
     * {@link #sound} for that type, in C's order. The sound is only heard if the current player has
     * {@code use_sound} on. The player is taken from {@link GameState#getPlayer()}, standing in for
     * C's {@code player} global.
     *
     * <p>The formatted text is cut to 1023 characters (C's {@code char buf[1024]}) <em>before</em> it
     * is logged, so the log and the signalled event both see the cut text, and two over-long lines
     * that differ only past the cut count as the same message.
     *
     * <p><b>Repeats coalesce.</b> A message whose text and type both match the newest entry in the
     * log does not get an entry of its own; the existing entry's count is bumped instead - see
     * {@link #messageAdd}. Only the newest entry is ever compared, so the sequence A, B, A yields
     * three entries rather than folding the two As together - a burst of "You miss the orc."
     * collapses, but a message that merely recurred earlier does not. Every call still signals: the
     * coalescing affects the log, not the traffic, and the signalled text is always the plain text,
     * as C's is.
     *
     * <p>A pattern {@link String#format} rejects is treated as C treats one {@code vstrnfmt}
     * rejects: the text becomes {@code ""}, and the empty message is logged, sounded and signalled
     * in the usual order. A warning is also written to the logger. See the class comment for the
     * accepted format vocabulary.
     *
     * <p><b>Port divergence:</b> C's {@code msgt} returns silently while {@code messages} is still
     * {@code NULL}, before {@code messages_init} has run or after {@code messages_free}, and so
     * makes no sound either. This port has no such guard: {@link #messageLog} is created with the
     * class and never replaced, so there is no "store not loaded" state to check for. It cannot
     * bite in play, where the log exists before any message is sent. See
     * {@code docs/Accepted_Deviations.md}.
     *
     * <p>Method messageType coded before 261125, commented in full on 261126.
     *
     * @param messageType the category to tag the message with
     * @param message     the message text, or a {@link String#format} pattern when {@code args} is given
     * @param args        optional format arguments substituted into {@code message}
     */
    public static void messageType(MessageType messageType, String message, Object... args) {
        String toSend = formatMessage(message, args);

        toSend = cutToLength(toSend, maxMessageLength);

        messageAdd(toSend, messageType);

        // Order matters: C's msgt sounds after the log write and before the message event.
        sound(messageType, GameState.getPlayer());
        GameEngine.getEventsBusHandler().eventSignalMessage(GameEventType.EVENT_MESSAGE, messageType, toSend);
    }

    /**
     * Makes a noise without any accompanying text — the port of C's {@code sound} ({@code
     * src/message.c}). Front-end sound modules hook the {@link GameEventType#EVENT_SOUND} event to
     * play the matching audio.
     * <p>
     * Does nothing unless the player has the {@code use_sound} option switched on (C's {@code
     * OPT(player, use_sound)} guard); when enabled it signals an {@link GameEventType#EVENT_SOUND}
     * carrying the sound's {@link MessageType} and no message text.
     *
     * <p><b>Port divergence:</b> C's {@code sound} reads {@code OPT(player, use_sound)} without
     * checking that {@code player} exists. This port treats a null player, or a player with no
     * option set, as "sound off" and returns quietly, so a message raised before a character exists
     * is still delivered. See {@code docs/Accepted_Deviations.md}.
     *
     * <p>Method sound coded before 261125, commented in full on 261126.
     *
     * @param messageType the sound category to play
     * @param player      the player whose sound option gates the event, or {@code null} for none
     */
    public static void sound(MessageType messageType, Player player) {
        // Accepted deviation: C does not check for a missing player. Keep both null checks, as a
        // message can be raised before the character exists.
        if (player == null || player.getPlayerOptions() == null
                || !player.getPlayerOptions().has(PlayerOptionEnum.OP_use_sound))
            return;

        GameEngine.getEventsBusHandler().eventSignalMessage(GameEventType.EVENT_SOUND, messageType, null);
    }

    /**
     * Records a message in the log without announcing it — the port of C's {@code message_add}
     * ({@code src/message.c}), the half of {@code msgt} that {@link #messageType} calls before it
     * signals the {@link GameEventType#EVENT_MESSAGE} event. {@link #message} and
     * {@link #messageType} both go through it. Callers that only need the log entry (nothing on the
     * boundary listening yet) can reach this directly.
     *
     * <p>Repeats coalesce: a message whose text and type both match the newest entry - C's
     * {@code messages->head} - bumps that entry's count in place rather than taking a slot of its
     * own. Nothing else in the log is compared. C additionally guards the increment against
     * wrapping its 16-bit counter ({@code count != (uint16_t)-1}), starting a fresh entry at 65535
     * instead; that guard is not ported here, as a Java {@code int} has room to spare, so a run of
     * more than 65535 identical messages stays one entry here where C would split it. See
     * {@code docs/Accepted_Deviations.md}.
     *
     * <p>The log is capped at {@link #queueSize} entries, C's {@code messages->max}: once a
     * genuinely new entry would push the log over the cap, the oldest entry is dropped first. C
     * inserts and then trims; the end state is the same. A repeat never evicts anything.
     *
     * <p>Like C's {@code message_add}, this takes an already-formatted string and does no
     * formatting or truncation of its own; the 1023-character cut happens in {@link #message} and
     * {@link #messageType}.
     *
     * <p>Method messageAdd coded on 260908, commented in full on 261126.
     *
     * @param message the message text, stored exactly as given, without any repeat-count decoration
     * @param type    the category the message was raised under
     */
    public static void messageAdd(String message, MessageType type) {
        MessageT first = messageLog.peekFirst();
        // Accepted deviation: C also tests that its 16-bit count is not full. An int count does not
        // need that test, so it is left out on purpose.
        if (first != null && first.type == type && first.getText().equals(message)) {
            first.incrementCount();
            return;
        }

        MessageT messageT = new MessageT(1, message, type);

        if (messageLog.size() >= queueSize) {
            messageLog.removeLast();
        }
        messageLog.offerFirst(messageT);
    }

    /**
     * Cuts text to at most {@code length} characters, standing in for the cut C gets from
     * formatting into a fixed {@code char buf[1024]}. Text already short enough is returned as it
     * is. The cut is by character, which matches C's by-byte cut only for ASCII text (see the
     * class comment).
     *
     * <p>Method cutToLength coded before 261125, commented in full on 261126, renamed from size on
     * 270102.
     *
     * @param text   the formatted text
     * @param length the most characters to keep (callers pass {@link #maxMessageLength}, 1023)
     * @return {@code text}, or its first {@code length} characters
     */
    private static String cutToLength(String text, int length) {
        int textSize = Math.min(length, text.length());
        return text.substring(0, textSize);
    }

    /**
     * One entry in the message log - the port of C's {@code message_t} ({@code src/message.c}),
     * minus the {@code older}/{@code newer} pointers that {@link #messageLog} provides for free.
     *
     * <p>Text and count are kept apart, as in C: {@link #text} is the message exactly as it was
     * formatted and {@link #count} is how many times it has been seen in a row. Nothing writes
     * the count into the text, so nothing ever has to parse it back out.
     *
     * <p>Class MessageT coded before 261125, commented in full on 261126.
     *
     * @author Rowan Crowther
     */
    private static class MessageT {
        /**
         * The formatted message text, stored plain - C's {@code message_t.str}. {@code final}: an
         * entry's text is fixed once logged, since the repeat test in {@link #messageAdd} compares
         * against it. Only {@link #count} changes after construction.
         *
         * <p>Field text coded before 261125, commented in full on 261126.
         */
        private final String text;

        /**
         * The category the message was raised under - C's {@code message_t.type}. Part of the
         * repeat test: the same words under a different type are a different message. {@code final}
         * for the same reason as {@link #text}: it is fixed once the entry is logged.
         *
         * <p>Field type coded before 261125, commented in full on 261126.
         */
        private final MessageType type;

        /**
         * How many times this message has been raised consecutively - C's
         * {@code message_t.count}, which starts at 1 for a message seen once.
         *
         * <p>Field count coded before 261125, commented in full on 261126.
         */
        private int count;

        /**
         * Build a log entry.
         *
         * <p>Function MessageT coded before 261125, commented in full on 261126.
         *
         * @param count the number of consecutive occurrences so far, 1 for a first sighting
         * @param text  the formatted message text, without any repeat-count decoration
         * @param type  the category the message was raised under
         */
        public MessageT(int count, String text, MessageType type) {
            this.count = count;
            this.text = text;
            this.type = type;
        }

        /**
         * Records one more consecutive sighting of this message. C guards the equivalent
         * increment against wrapping its 16-bit counter; a Java {@code int} has room to spare.
         *
         * <p>Function incrementCount coded before 261125, commented in full on 261126.
         */
        public void incrementCount() {
            count++;
        }

        /**
         * Reads the repeat count, which is 1 for a message seen once. C reads the same value with
         * {@code message_count}.
         *
         * <p>Function getCount coded before 261125, commented in full on 261126.
         *
         * @return how many times this message has been raised consecutively
         */
        public int getCount() {
            return count;
        }

        /**
         * Reads the message text exactly as it was logged. C reads the same value with
         * {@code message_str}.
         *
         * <p>Function getText coded before 261125, commented in full on 261126.
         *
         * @return the message text, without repeat-count decoration
         */
        public String getText() {
            return text;
        }

        /**
         * Reads the category the message was raised under. C reads the same value with
         * {@code message_type}.
         *
         * <p>Function getType coded before 261125, commented in full on 261126.
         *
         * @return the category the message was raised under
         */
        public MessageType getType() {
            return type;
        }
    }
}
