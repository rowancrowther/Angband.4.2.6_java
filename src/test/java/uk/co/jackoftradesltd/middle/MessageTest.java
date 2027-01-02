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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.middle.MessageLogProbe.CapturingBus;
import uk.co.jackoftradesltd.middle.game.event.EventsHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.player.Player;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Message#message}, {@link Message#messageType} and {@link Message#sound},
 * the ports of C's {@code msg}, {@code msgt} and {@code sound} ({@code message.c}), including the
 * format vocabulary they share with {@code vstrnfmt} ({@code z-form.c}) and the places where
 * {@link String#format} differs from it. Expected values come from the C source:
 *
 * <ul>
 *   <li>{@code msg} formats into a {@code char buf[1024]}, calls {@code message_add(buf,
 *       MSG_GENERIC)} and signals {@code EVENT_MESSAGE}. It makes no sound.</li>
 *   <li>{@code msgt} does the same under the caller's type, and calls {@code sound(type)}
 *       <em>between</em> {@code message_add} and the {@code EVENT_MESSAGE} signal.</li>
 *   <li>The buffer holds 1023 characters plus the terminator, so longer text is cut to 1023
 *       before it reaches either the log or the event.</li>
 *   <li>The signalled text is the plain buffer every time; the repeat count lives in the log
 *       only. (An earlier version of the port appended {@code " (xN)"}; it no longer does.)</li>
 * </ul>
 *
 * <p>The log is emptied before each test through {@link MessageLogProbe}, and the engine's bus and
 * current player are swapped for test doubles and restored afterwards.
 *
 * @author Rowan Crowther
 */
class MessageTest {
    private EventsHandler realBus;
    private Player realPlayer;
    private CapturingBus bus;

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        MessageLogProbe.clear();
        realBus = GameEngine.getEventsBusHandler();
        realPlayer = GameState.getPlayer();
        bus = new CapturingBus();
        GameEngine.setEventsBusHandler(bus);
        GameState.setPlayer(null);
    }

    @AfterEach
    void tearDown() {
        GameEngine.setEventsBusHandler(realBus);
        GameState.setPlayer(realPlayer);
    }

    private Player playerWithSound(boolean on) throws ReflectiveOperationException {
        Player p = MessageLogProbe.playerWithSound(on);
        GameState.setPlayer(p);
        return p;
    }

    // ---- msg ----

    @Test
    void aPlainMessageIsLoggedAndSignalledAsGeneric() throws Exception {
        Message.message("You feel a sense of loss");

        assertEquals(List.of(GameEventType.EVENT_MESSAGE), bus.types);
        assertEquals(MessageType.MSG_GENERIC, bus.last().type());
        assertEquals("You feel a sense of loss", bus.last().message());
        assertEquals(1, MessageLogProbe.size());
        assertEquals("You feel a sense of loss", MessageLogProbe.text(0));
        assertEquals(MessageType.MSG_GENERIC, MessageLogProbe.type(0));
        assertEquals(1, MessageLogProbe.count(0));
    }

    @Test
    void formatArgumentsAreSubstituted() throws Exception {
        Message.message("The %s hits you for %d", "orc", 7);

        assertEquals("The orc hits you for 7", bus.last().message());
        assertEquals("The orc hits you for 7", MessageLogProbe.text(0));
    }

    @Test
    void textPassedAsAnArgumentSurvivesAStrayPercentSign() throws Exception {
        Message.message("%s", "50% resistant grue");

        assertEquals("50% resistant grue", bus.last().message());
        assertEquals("50% resistant grue", MessageLogProbe.text(0));
    }

    /**
     * C's {@code msg} never calls {@code sound}, even with {@code use_sound} on.
     */
    @Test
    void aPlainMessageNeverMakesASound() throws Exception {
        playerWithSound(true);

        Message.message("Silence");

        assertEquals(List.of(GameEventType.EVENT_MESSAGE), bus.types);
    }

    // ---- msgt ----

    @Test
    void aTypedMessageKeepsItsTypeInTheLogAndTheEvent() throws Exception {
        Message.messageType(MessageType.MSG_HIT, "You hit the orc");

        assertEquals(List.of(GameEventType.EVENT_MESSAGE), bus.types);
        assertEquals(MessageType.MSG_HIT, bus.last().type());
        assertEquals("You hit the orc", bus.last().message());
        assertEquals(MessageType.MSG_HIT, MessageLogProbe.type(0));
    }

    @Test
    void aTypedMessageSubstitutesFormatArguments() throws Exception {
        Message.messageType(MessageType.MSG_MISS, "You miss the %s (%d)", "jelly", 3);

        assertEquals("You miss the jelly (3)", bus.last().message());
        assertEquals("You miss the jelly (3)", MessageLogProbe.text(0));
    }

    /**
     * With {@code use_sound} on, {@code msgt} sounds first, then signals the message.
     */
    @Test
    void aTypedMessageSoundsBeforeItIsSignalledWhenSoundIsOn() throws Exception {
        playerWithSound(true);

        Message.messageType(MessageType.MSG_HIT, "You hit the orc");

        assertEquals(List.of(GameEventType.EVENT_SOUND, GameEventType.EVENT_MESSAGE), bus.types);
        assertEquals(MessageType.MSG_HIT, bus.payload(0).type());
        assertNull(bus.payload(0).message(), "sound() carries no text");
        assertEquals("You hit the orc", bus.payload(1).message());
    }

    @Test
    void aTypedMessageIsSilentWhenSoundIsOff() throws Exception {
        playerWithSound(false);

        Message.messageType(MessageType.MSG_HIT, "You hit the orc");

        assertEquals(List.of(GameEventType.EVENT_MESSAGE), bus.types);
    }

    // ---- repeat coalescing (message_add, seen through msg/msgt) ----

    /** Every call signals; only the log coalesces, and the event text stays plain. */
    @Test
    void aBurstCoalescesInTheLogButEveryCallSignalsPlainText() throws Exception {
        for (int i = 0; i < 3; i++) Message.messageType(MessageType.MSG_MISS, "You miss the orc");

        assertEquals(3, bus.types.size());
        for (int i = 0; i < 3; i++) assertEquals("You miss the orc", bus.payload(i).message());
        assertEquals(1, MessageLogProbe.size());
        assertEquals(3, MessageLogProbe.count(0));
        assertEquals("You miss the orc", MessageLogProbe.text(0));
    }

    @Test
    void theSameTextUnderADifferentTypeDoesNotCoalesce() throws Exception {
        Message.messageType(MessageType.MSG_HIT, "Something happens");
        Message.messageType(MessageType.MSG_MISS, "Something happens");

        assertEquals(2, MessageLogProbe.size());
        assertEquals(1, MessageLogProbe.count(0));
        assertEquals(MessageType.MSG_MISS, MessageLogProbe.type(0));
        assertEquals(1, MessageLogProbe.count(1));
    }

    /** {@code message_add} compares only {@code messages->head}: A, B, A is three entries. */
    @Test
    void aRecurrenceDoesNotCoalesceWithAnEarlierEntry() throws Exception {
        Message.message("A");
        Message.message("B");
        Message.message("A");

        assertEquals(3, MessageLogProbe.size());
        assertEquals("A", MessageLogProbe.text(0));
        assertEquals("B", MessageLogProbe.text(1));
        assertEquals("A", MessageLogProbe.text(2));
        assertEquals(1, MessageLogProbe.count(0));
    }

    @Test
    void anInterruptedRunStartsCountingAgain() throws Exception {
        Message.message("A");
        Message.message("A");
        Message.message("B");
        Message.message("A");
        Message.message("A");

        assertEquals(3, MessageLogProbe.size());
        assertEquals(2, MessageLogProbe.count(0));
        assertEquals(1, MessageLogProbe.count(1));
        assertEquals(2, MessageLogProbe.count(2));
    }

    /** {@code msg} and {@code msgt(MSG_GENERIC)} are the same message to {@code message_add}. */
    @Test
    void msgAndMsgtGenericShareAnEntry() throws Exception {
        Message.message("Same");
        Message.messageType(MessageType.MSG_GENERIC, "Same");

        assertEquals(1, MessageLogProbe.size());
        assertEquals(2, MessageLogProbe.count(0));
    }

    // ---- the format vocabulary shared with vstrnfmt (z-form.c) ----

    @Test
    void doublePercentIsALiteralPercent() throws Exception {
        Message.message("100%% sure");

        assertEquals("100% sure", bus.last().message());
    }

    /** Values are what {@code snprintf} gives for the same directive in {@code vstrnfmt}. */
    @Test
    void integerAndCharacterDirectivesMatchC() throws Exception {
        Message.message("%x|%X|%o|%c|%+d", 255, 255, 8, 'A', 5);

        assertEquals("ff|FF|10|A|+5", bus.last().message());
    }

    @Test
    void widthFlagsAndPrecisionMatchC() throws Exception {
        Message.message("[%5d][%-5d][%05d][%.3s]", 42, 42, 42, "abcdef");

        assertEquals("[   42][42   ][00042][abc]", bus.last().message());
    }

    @Test
    void floatingPointDirectivesMatchC() throws Exception {
        Message.message("%f %e", 1.5, 12345.678);

        assertEquals("1.500000 1.234568e+04", bus.last().message());
    }

    /**
     * {@code %E} is {@code %e} with a capital exponent letter. The value is what C's
     * {@code strnfmt} printed when {@code z-form.c} was compiled and run.
     *
     * <p>Function upperCaseExponentMatchesC coded on 270102, commented in full on 270102.
     */
    @Test
    void upperCaseExponentMatchesC() {
        Message.message("%E", 12345.678);

        assertEquals("1.234568E+04", bus.last().message());
    }

    /**
     * The flag and width pairings the class comment lists as shared. The values are what C's
     * {@code strnfmt} printed when {@code z-form.c} was compiled and run.
     *
     * <p>Function sharedFlagAndWidthPairingsMatchC coded on 270102, commented in full on 270102.
     */
    @Test
    void sharedFlagAndWidthPairingsMatchC() {
        Message.message("%05x|%+.1f|%+05d", 255, 1.5, 42);

        assertEquals("000ff|+1.5|+0042", bus.last().message());
    }

    // ---- malformed patterns: vstrnfmt empties the buffer, msg/msgt carry on ----

    /**
     * An unterminated {@code %}: C's {@code vstrnfmt} returns with {@code buf[0] = '\0'}.
     */
    @Test
    void anUnterminatedPercentIsLoggedAndSignalledAsAnEmptyMessage() throws Exception {
        Message.message("100%");

        assertEquals(List.of(GameEventType.EVENT_MESSAGE), bus.types);
        assertEquals("", bus.last().message());
        assertEquals(MessageType.MSG_GENERIC, bus.last().type());
        assertEquals(1, MessageLogProbe.size());
        assertEquals("", MessageLogProbe.text(0));
    }

    /**
     * {@code %q} reaches the {@code default:} branch of {@code vstrnfmt}.
     */
    @Test
    void anIllegalConversionIsAnEmptyMessage() throws Exception {
        Message.message("You hit the %q", "orc");

        assertEquals("", bus.last().message());
        assertEquals("", MessageLogProbe.text(0));
    }

    /**
     * A missing argument is an error in Java only; it takes the same empty-message path.
     */
    @Test
    void aMissingArgumentIsAnEmptyMessage() throws Exception {
        Message.message("You hit the %s");

        assertEquals("", bus.last().message());
        assertEquals(1, MessageLogProbe.size());
    }

    /**
     * {@code msgt} still sounds, between the log write and the signal, on the empty message.
     */
    @Test
    void aMalformedTypedMessageStillSoundsThenSignalsEmpty() throws Exception {
        playerWithSound(true);

        Message.messageType(MessageType.MSG_HIT, "100%");

        assertEquals(List.of(GameEventType.EVENT_SOUND, GameEventType.EVENT_MESSAGE), bus.types);
        assertEquals("", bus.payload(1).message());
        assertEquals(MessageType.MSG_HIT, bus.payload(1).type());
        assertEquals("", MessageLogProbe.text(0));
        assertEquals(MessageType.MSG_HIT, MessageLogProbe.type(0));
    }

    /**
     * Empty is just another text to {@code message_add}: consecutive blanks coalesce.
     */
    @Test
    void consecutiveEmptyMessagesCoalesce() throws Exception {
        Message.message("100%");
        Message.message("50%");

        assertEquals(1, MessageLogProbe.size());
        assertEquals(2, MessageLogProbe.count(0));
    }

    /**
     * Documented divergence: {@code %i}, {@code %u} and the {@code l} modifier are legal in
     * {@code vstrnfmt} (which would print "5"), but {@link String#format} rejects them, so the
     * port produces the empty message instead.
     */
    @Test
    void directivesOnlyCAcceptsBecomeEmptyMessages() throws Exception {
        Message.message("%i", 5);
        assertEquals("", bus.last().message());

        Message.message("%u", 5);
        assertEquals("", bus.last().message());

        Message.message("%ld", 5L);
        assertEquals("", bus.last().message());
    }

    // ---- the "C" locale: vstrnfmt formats through snprintf, never through the user's locale ----

    /**
     * {@code %f} and {@code %e} in a decimal-comma locale would give {@code 1,500000}; C's
     * {@code snprintf} in the "C" locale gives {@code 1.500000}.
     */
    @Test
    void floatingPointIgnoresTheJvmDefaultLocale() throws Exception {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);

            Message.message("%f %e", 1.5, 12345.678);

            assertEquals("1.500000 1.234568e+04", bus.last().message());
        } finally {
            Locale.setDefault(saved);
        }
    }

    /**
     * {@code %d} in a locale with its own digits (Arabic-Indic here) would not give ASCII digits;
     * C's {@code snprintf} in the "C" locale always does.
     */
    @Test
    void integersIgnoreTheJvmDefaultLocale() throws Exception {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));

            Message.message("%d", 1234);

            assertEquals("1234", bus.last().message());
        } finally {
            Locale.setDefault(saved);
        }
    }

    // ---- outside the shared vocabulary (class comment): where Java differs from vstrnfmt ----

    /**
     * {@code %*d} is legal in {@code vstrnfmt}, which takes the width from an {@code int}
     * argument; {@link String#format} rejects the {@code *}, so the message is empty.
     */
    @Test
    void aStarWidthBecomesAnEmptyMessageHereWhereCTakesTheWidthFromTheArgument() throws Exception {
        Message.message("%*d", 5, 42);

        assertEquals("", bus.last().message());
    }

    /** {@code %p} is legal in {@code vstrnfmt}; {@link String#format} has no such conversion. */
    @Test
    void aPointerDirectiveBecomesAnEmptyMessageHereWhereCFormatsAPointer() throws Exception {
        Message.message("%p", "x");

        assertEquals("", bus.last().message());
    }

    /**
     * {@code %n} in {@code vstrnfmt} stores the length so far through a pointer argument and
     * writes nothing; Java writes a line separator and takes no argument.
     */
    @Test
    void percentNWritesALineSeparatorHereWhereCStoresALength() throws Exception {
        Message.message("a%nb");

        assertEquals("a" + System.lineSeparator() + "b", bus.last().message());
    }

    /**
     * {@code %g} of 0.5 is {@code 0.5} in C, which drops trailing zeros; Java's {@code %g} keeps
     * six significant digits.
     */
    @Test
    void percentGKeepsTrailingZerosHereWhereCDropsThem() throws Exception {
        Message.message("%g", 0.5);

        assertEquals("0.500000", bus.last().message());
    }

    /** C turns a {@code NULL} {@code %s} argument into the empty string; Java writes "null". */
    @Test
    void aNullStringArgumentIsTheWordNullHereWhereCWritesNothing() throws Exception {
        Message.message("[%s]", (Object) null);

        assertEquals("[null]", bus.last().message());
    }

    /** {@code %b} is not a {@code vstrnfmt} conversion, so C would empty the buffer. */
    @Test
    void aJavaOnlyConversionIsAcceptedHereWhereCRefusesIt() throws Exception {
        Message.message("%b", true);

        assertEquals("true", bus.last().message());
    }

    /**
     * C's z-form.c says not to use {@code +} or {@code 0} with {@code %s}; {@link String#format}
     * throws for both, so each gives the empty message.
     */
    @Test
    void plusAndZeroFlagsOnAStringBecomeEmptyMessages() throws Exception {
        Message.message("%+s", "orc");
        assertEquals("", bus.last().message());

        Message.message("%05s", "orc");
        assertEquals("", bus.last().message());
    }

    /**
     * C rounds 0.25 to one place as {@code 0.2} (the exact half goes to the even digit);
     * {@link String#format} rounds the half up. C's value comes from {@code z-form.c}, compiled
     * and run.
     *
     * <p>Function anExactHalfRoundsUpHereWhereCRoundsToEven coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void anExactHalfRoundsUpHereWhereCRoundsToEven() {
        Message.message("%.1f", 0.25);

        assertEquals("0.3", bus.last().message(), "C prints 0.2");
    }

    /**
     * C prints {@code 005}, {@code 005} and {@code A} for these; {@link String#format} allows no
     * precision on an integer or a character, so each gives the empty message.
     *
     * <p>Function precisionOnAnIntegerOrCharacterIsAnEmptyMessageHereWhereCAcceptsIt coded on
     * 270102, commented in full on 270102.
     */
    @Test
    void precisionOnAnIntegerOrCharacterIsAnEmptyMessageHereWhereCAcceptsIt() {
        Message.message("%.3d", 5);
        assertEquals("", bus.last().message(), "C prints 005");

        Message.message("%.3x", 5);
        assertEquals("", bus.last().message(), "C prints 005");

        Message.message("%.1c", 'A');
        assertEquals("", bus.last().message(), "C prints A");
    }

    /**
     * C ignores {@code +} on an unsigned conversion; {@link String#format} throws for it.
     *
     * <p>Function plusOnHexOrOctalIsAnEmptyMessageHereWhereCIgnoresIt coded on 270102, commented
     * in full on 270102.
     */
    @Test
    void plusOnHexOrOctalIsAnEmptyMessageHereWhereCIgnoresIt() {
        Message.message("%+x", 255);
        assertEquals("", bus.last().message(), "C prints ff");

        Message.message("%+X", 255);
        assertEquals("", bus.last().message(), "C prints FF");

        Message.message("%+o", 8);
        assertEquals("", bus.last().message(), "C prints 10");
    }

    /**
     * C accepts {@code -} or {@code 0} without a width, and lets {@code -} win when both are
     * given; {@link String#format} throws for all three.
     *
     * <p>Function minusAndZeroFlagsAreStricterHereThanInC coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void minusAndZeroFlagsAreStricterHereThanInC() {
        Message.message("%-d", 5);
        assertEquals("", bus.last().message(), "C prints 5");

        Message.message("%0d", 5);
        assertEquals("", bus.last().message(), "C prints 5");

        Message.message("%-05d", 42);
        assertEquals("", bus.last().message(), "C prints 42 and three spaces");
    }

    /**
     * The {@code ,} flag is not an error in C: {@code vstrnfmt} hands it to {@code snprintf},
     * and glibc's prints the directive itself, {@code %,d}. Java groups the digits.
     *
     * <p>Function theCommaFlagGroupsDigitsHereWhereCPrintsTheDirective coded on 270102, commented
     * in full on 270102.
     */
    @Test
    void theCommaFlagGroupsDigitsHereWhereCPrintsTheDirective() {
        Message.message("%,d", 1234);

        assertEquals("1,234", bus.last().message(), "C prints %,d");
    }

    /**
     * A {@code null} pattern is not an {@link java.util.IllegalFormatException}, so it is not
     * turned into an empty message (class comment). The NPE reaches the caller, and nothing is
     * logged or signalled first.
     */
    @Test
    void aNullPatternThrowsAndLogsNothing() throws Exception {
        assertThrows(NullPointerException.class, () -> Message.message((String) null));

        assertEquals(0, MessageLogProbe.size());
        assertEquals(0, bus.types.size());
    }

    // ---- sound() called directly, and its null guards ----

    @Test
    void soundWithTheOptionOnSignalsATextlessSoundEvent() throws Exception {
        Message.sound(MessageType.MSG_HIT, MessageLogProbe.playerWithSound(true));

        assertEquals(List.of(GameEventType.EVENT_SOUND), bus.types);
        assertEquals(MessageType.MSG_HIT, bus.last().type());
        assertNull(bus.last().message());
        assertEquals(0, MessageLogProbe.size(), "sound() writes nothing to the log");
    }

    @Test
    void soundWithTheOptionOffIsSilent() throws Exception {
        Message.sound(MessageType.MSG_HIT, MessageLogProbe.playerWithSound(false));

        assertEquals(0, bus.types.size());
    }

    /**
     * Divergence from C, which would dereference: no player is "sound off". A typed message with
     * no current player is still logged and signalled, with no sound before it.
     */
    @Test
    void soundWithNoPlayerIsSilent() throws Exception {
        Message.sound(MessageType.MSG_HIT, null);
        assertEquals(0, bus.types.size());

        GameState.setPlayer(null);
        Message.messageType(MessageType.MSG_HIT, "You hit the orc");

        assertEquals(List.of(GameEventType.EVENT_MESSAGE), bus.types);
        assertEquals(1, MessageLogProbe.size());
    }

    /**
     * Divergence from C, which would dereference: a player with no option set is "sound off". A
     * typed message for that player is still logged and signalled, with no sound before it.
     */
    @Test
    void soundWithAPlayerWhoHasNoOptionSetIsSilent() throws Exception {
        Message.sound(MessageType.MSG_HIT, MessageLogProbe.playerWithNoOptions());
        assertEquals(0, bus.types.size());

        GameState.setPlayer(MessageLogProbe.playerWithNoOptions());
        Message.messageType(MessageType.MSG_HIT, "You hit the orc");

        assertEquals(List.of(GameEventType.EVENT_MESSAGE), bus.types);
        assertEquals(1, MessageLogProbe.size());
    }

    // ---- the 1024-byte buffer ----

    @Test
    void textOf1023CharactersIsUntouched() throws Exception {
        String text = "x".repeat(1023);

        Message.message(text);

        assertEquals(text, bus.last().message());
        assertEquals(text, MessageLogProbe.text(0));
    }

    /** One past the buffer: {@code vstrnfmt} into {@code buf[1024]} keeps 1023 characters. */
    @Test
    void textOf1024CharactersIsCutTo1023() throws Exception {
        Message.message("x".repeat(1024));

        assertEquals("x".repeat(1023), bus.last().message());
        assertEquals("x".repeat(1023), MessageLogProbe.text(0));
    }

    @Test
    void aTypedMessageIsCutTheSameWayInLogAndEvent() throws Exception {
        Message.messageType(MessageType.MSG_HIT, "y".repeat(3000));

        assertEquals(1023, bus.last().message().length());
        assertEquals(1023, MessageLogProbe.text(0).length());
    }

    /**
     * Two over-long lines that differ only past the cut are the same message, as in C.
     */
    @Test
    void linesThatDifferOnlyPastTheCutCoalesce() throws Exception {
        Message.message("z".repeat(1023) + "1");
        Message.message("z".repeat(1023) + "2");

        assertEquals(1, MessageLogProbe.size());
        assertEquals(2, MessageLogProbe.count(0));
    }

    // ---- a zero character: vstrnfmt copies each formatted piece only up to its first one ----

    /**
     * C's {@code vstrnfmt} appends {@code tmp} only as far as its first {@code \0}, then carries on
     * with the rest of the pattern, so {@code "a%cb"} with {@code \0} is {@code "ab"}.
     */
    @Test
    void aZeroCharacterIsDroppedAndTheMessageCarriesOn() throws Exception {
        Message.message("a%cb", '\0');

        assertEquals("ab", bus.last().message());
        assertEquals("ab", MessageLogProbe.text(0));
    }

    /** The shape of C's "You have %s (%c)." when {@code gear_to_label} returns {@code \0}. */
    @Test
    void anUnlabelledItemLeavesEmptyBracketsInATypedMessage() throws Exception {
        Message.messageType(MessageType.MSG_GENERIC, "You have %s (%c).", "a Dagger", '\0');

        assertEquals("You have a Dagger ().", bus.last().message());
        assertEquals("You have a Dagger ().", MessageLogProbe.text(0));
    }

    /** The log compares what C's buffer holds, and that has no trace of the {@code \0}. */
    @Test
    void aMessageWithADroppedZeroCoalescesWithThePlainText() throws Exception {
        Message.message("a%cb", '\0');
        Message.message("ab");

        assertEquals(1, MessageLogProbe.size());
        assertEquals(2, MessageLogProbe.count(0));
    }

    /** A dropped {@code \0} never reaches the buffer, so it takes none of the 1023 places. */
    @Test
    void aZeroCharacterDoesNotCountTowardsTheCut() {
        Message.message("%c%s", '\0', "x".repeat(1023));

        assertEquals("x".repeat(1023), bus.last().message());
    }

    /** With the padding before the zero, C keeps it: {@code "[%5c]"} is four spaces. */
    @Test
    void aRightJustifiedZeroCharacterKeepsItsPaddingAsInC() {
        Message.message("[%5c]", '\0');

        assertEquals("[    ]", bus.last().message());
    }

    // ---- accepted differences from vstrnfmt (docs/Accepted_Deviations.md, Message) ----

    /** C stops at the zero and so loses the padding after it, giving {@code "[]"}. */
    @Test
    void aLeftJustifiedZeroCharacterKeepsItsPaddingHereWhereCDropsIt() {
        Message.message("[%-5c]", '\0');

        assertEquals("[    ]", bus.last().message());
    }

    /**
     * C's scan breaks at the 1024th {@code a}, with the buffer full, and never reads the {@code %q};
     * it keeps 1023 characters.
     */
    @Test
    void aBadDirectiveAfterAFullBufferIsAnEmptyMessageHereWhereCKeepsTheText() {
        Message.message("a".repeat(1024) + "%q");

        assertEquals("", bus.last().message());
    }

    /** C's {@code snprintf} writes {@code "inf|-inf|INF|nan"}. */
    @Test
    void infinityAndNotANumberAreSpelledOutHereWhereCAbbreviates() {
        Message.message("%f|%.1f|%E|%f", Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.POSITIVE_INFINITY, Double.NaN);

        assertEquals("Infinity|-Infinity|INFINITY|NaN", bus.last().message());
    }

    /** C prints {@code "99999999999999991611392|0.10000000000000000555"}. */
    @Test
    void digitsPastSeventeenAreZerosHereWhereCPrintsTheBinaryValue() {
        Message.message("%.0f|%.20f", 1e23, 0.1);

        assertEquals("100000000000000000000000|0.10000000000000000000", bus.last().message());
    }
}
