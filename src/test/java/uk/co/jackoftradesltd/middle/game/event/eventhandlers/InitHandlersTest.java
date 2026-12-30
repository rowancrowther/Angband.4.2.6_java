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

package uk.co.jackoftradesltd.middle.game.event.eventhandlers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.Sender;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.middle.game.event.EventsBusHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the start-up chain {@link InitHandlers} owns: bus signal, to handler, to the sending end of
 * the core channel.
 *
 * <p>The property under test is the one that is invisible at a breakpoint in the bus:
 * {@code EVENT_INITSTATUS} has no handler until {@code EVENT_ENTER_INIT} has been dispatched,
 * because {@code enterInit} is what subscribes it. Signalling the two in the wrong order dispatches
 * to an empty list and looks exactly like an event that was never signalled.
 *
 * <p><b>A fake {@link Sender}, not a real channel.</b> That is the whole reason this test and
 * {@code EnterInitWiringTest} both exist: this one asks what the handlers do and can see the answer
 * synchronously, with no queue and no second thread; that one asks whether the real transport
 * carries it. They fail for different reasons - this one when the registration changes, that one
 * when the wire format does.
 *
 * <p>Since stage 5 there is nothing global to restore: the handlers are handed their sender at
 * construction rather than reaching a process-wide holder, so each test gets its own instance and
 * the only shared state left is the bus, which {@code setUp} replaces outright.
 *
 * @author Rowan Crowther
 */
class InitHandlersTest {

    private EventsBusHandler bus;
    private RecordingSender sender;

    @BeforeEach
    void setUp() {
        bus = new EventsBusHandler();
        GameEngine.setEventsBusHandler(bus);
        sender = new RecordingSender();
        new InitHandlers(sender).initHandlers();
    }

    /**
     * The order {@code GameConstants.init()} actually uses: enter-init first, then the notes. Each
     * must reach the sender as the record matching its payload shape - nothing for the splash
     * screen, text for a note.
     */
    @Test
    void enterInitThenNotesReachTheSender() {
        bus.eventSignalString(GameEventType.EVENT_ENTER_INIT, "Entering Init");
        bus.eventSignalString(GameEventType.EVENT_INITSTATUS, "Initialising game constants...");
        bus.eventSignalString(GameEventType.EVENT_INITSTATUS, "Initialising world...");

        assertIterableEquals(
                List.of(new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT),
                        new CoreMessage.TextCoreMessage(GameEventType.EVENT_INITSTATUS,
                                "Initialising game constants..."),
                        new CoreMessage.TextCoreMessage(GameEventType.EVENT_INITSTATUS,
                                "Initialising world...")),
                sender.sent);
    }

    /**
     * The type on the message is the event that was signalled, not the payload's text and not a
     * constant baked into the handler. Pins the {@code eventType} forwarding both handlers do.
     */
    @Test
    void messagesCarryTheEventThatWasSignalled() {
        bus.eventSignalString(GameEventType.EVENT_ENTER_INIT, "Entering Init");
        bus.eventSignalString(GameEventType.EVENT_INITSTATUS, "a note");

        CoreMessage.SimpleCoreMessage splash =
                assertInstanceOf(CoreMessage.SimpleCoreMessage.class, sender.sent.get(0));
        CoreMessage.TextCoreMessage note =
                assertInstanceOf(CoreMessage.TextCoreMessage.class, sender.sent.get(1));

        assertEquals(GameEventType.EVENT_ENTER_INIT, splash.gameEventType());
        assertEquals(GameEventType.EVENT_INITSTATUS, note.gameEventType());
        assertEquals("a note", note.message());
    }

    /**
     * A note signalled before enter-init has no subscriber, and is silently lost.
     */
    @Test
    void noteBeforeEnterInitIsLost() {
        bus.eventSignalString(GameEventType.EVENT_INITSTATUS, "too early");

        assertTrue(sender.sent.isEmpty(), "expected no handler for EVENT_INITSTATUS yet");
    }

    /**
     * A note signalled after leave-init is not sent. C's {@code ui_leave_init}
     * ({@code ui-display.c}) removes {@code splashscreen_note} from {@code EVENT_INITSTATUS}.
     *
     * <p>The note before leave-init shows that the handler was there to remove. The bus ignores a
     * removal that matches nothing, so only a later note can show whether it worked.
     *
     * <p>Method noteAfterLeaveInitIsNotSent coded on 261230, commented in full on 261230.
     */
    @Test
    void noteAfterLeaveInitIsNotSent() {
        bus.eventSignalString(GameEventType.EVENT_ENTER_INIT, "Entering Init");
        bus.eventSignalString(GameEventType.EVENT_INITSTATUS, "during init");
        bus.eventSignal(GameEventType.EVENT_LEAVE_INIT);
        bus.eventSignalString(GameEventType.EVENT_INITSTATUS, "too late");

        assertEquals(List.of(
                        new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT),
                        new CoreMessage.TextCoreMessage(GameEventType.EVENT_INITSTATUS, "during init"),
                        new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_LEAVE_INIT)),
                sender.sent, "leaveInit should have removed the EVENT_INITSTATUS handler");
    }

    /**
     * A bare {@code eventSignal} carries no payload, so {@code enterInit}'s guard rejects it - and
     * rejects it before the subscription, so the notes that follow are lost too.
     */
    @Test
    void bareEnterInitSignalSendsNothing() {
        bus.eventSignal(GameEventType.EVENT_ENTER_INIT);

        assertTrue(sender.sent.isEmpty(), "enterInit requires an EventDataString payload");
        bus.eventSignalString(GameEventType.EVENT_INITSTATUS, "note");
        assertEquals(0, sender.sent.size(), "no subscription happened either");
    }

    /**
     * A note carrying no string payload is dropped, the same way {@code enterInit} drops a bare
     * signal - the guard is on both handlers and this is the half the other tests do not reach.
     */
    @Test
    void bareNoteSignalSendsNothing() {
        bus.eventSignalString(GameEventType.EVENT_ENTER_INIT, "Entering Init");
        sender.sent.clear();

        bus.eventSignal(GameEventType.EVENT_INITSTATUS);

        assertTrue(sender.sent.isEmpty(), "splashScreenNote requires an EventDataString payload");
    }

    /**
     * A savefile note keeps its category across the boundary. C's {@code note()}
     * ({@code savefile.c}) signals {@code EVENT_INITSTATUS} with {@code MSG_BIRTH}, and
     * {@code splashscreen_note()} ({@code ui-display.c}) needs that category to give the note its own
     * row and a pause.
     *
     * <p>Method aSavefileNoteKeepsItsCategory coded on 261225, commented in full on 261225.
     */
    @Disabled("Parked 2026-12-25 (docs/Parked.md): splashScreenNote does not forward an EventDataMessage yet")
    @Test
    void aSavefileNoteKeepsItsCategory() {
        bus.eventSignalString(GameEventType.EVENT_ENTER_INIT, "Entering Init");
        sender.sent.clear();

        bus.eventSignalMessage(GameEventType.EVENT_INITSTATUS, MessageType.MSG_BIRTH, "Error reading item");

        assertEquals(List.of(new CoreMessage.TextCoreCategoryMessage(GameEventType.EVENT_INITSTATUS,
                MessageType.MSG_BIRTH, "Error reading item")), sender.sent);
    }

    /**
     * Every phase transition is forwarded across the boundary, carrying the event that was
     * signalled and nothing else.
     *
     * <p><b>This test used to assert the opposite.</b> Until stage 5 finished its split these
     * handlers only logged, and {@code loggingOnlyHandlersSendNothing} pinned that - reasonably, as
     * a message sent by accident would have been a real mistake then. Completing the split reversed
     * the intent: a phase transition the core does not forward is now a transition the front end
     * cannot draw, so silence is the bug and the send is the requirement. Recorded here rather than
     * quietly rewritten, because a test flipping direction is worth noticing.
     *
     * <p>Each is asserted as a {@code SimpleCoreMessage}, except {@code EVENT_ENTER_BIRTH}: that one
     * is {@code UIBirth.uiEnterBirthscreen}'s to forward, and it carries whatever payload the signal
     * arrived with - here {@code null}, since {@link uk.co.jackoftradesltd.middle.game.event.EventsHandler#eventSignal}
     * is the bare, payload-free form - as a {@code GameEventCoreMessage}. The other six carry no
     * payload at all, so the plain shape is the one to expect, and a handler that started sending
     * text would be sending something the protocol says it has no reason to have.
     */
    @Test
    void everyPhaseTransitionIsForwarded() {
        List<GameEventType> transitions = List.of(
                GameEventType.EVENT_LEAVE_INIT,
                GameEventType.EVENT_ENTER_GAME,
                GameEventType.EVENT_LEAVE_GAME,
                GameEventType.EVENT_ENTER_WORLD,
                GameEventType.EVENT_LEAVE_WORLD,
                GameEventType.EVENT_ENTER_BIRTH,
                GameEventType.EVENT_LEAVE_BIRTH);

        transitions.forEach(bus::eventSignal);

        assertEquals(transitions.stream()
                        .<CoreMessage>map(event -> event == GameEventType.EVENT_ENTER_BIRTH
                                ? new CoreMessage.GameEventCoreMessage(event, null)
                                : new CoreMessage.SimpleCoreMessage(event))
                        .toList(),
                sender.sent,
                "every phase transition should cross the channel, in order, as a bare message");
    }

    /**
     * The forwarded message names the transition that actually happened.
     *
     * <p>Implied by the test above, and stated separately because it is the half that rots: the
     * handlers are seven near-identical one-liners, and one of them passing the wrong constant -
     * rather than the {@code eventType} it was handed - is invisible in review and produces a front
     * end that draws the wrong phase.
     */
    @Test
    void aForwardedTransitionCarriesItsOwnEvent() {
        bus.eventSignal(GameEventType.EVENT_ENTER_WORLD);

        assertEquals(List.of(new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_WORLD)),
                sender.sent, "EVENT_ENTER_WORLD should be forwarded as itself");
    }

    /**
     * A recording stand-in for the core's end of the channel.
     *
     * <p>Implementing {@link Sender} rather than subclassing {@code CoreSender} is what the field's
     * interface type buys: no queue to own, no messages to drain, and the assertions read against a
     * plain list.
     */
    private static final class RecordingSender implements Sender<CoreMessage> {
        private final List<CoreMessage> sent = new ArrayList<>();

        @Override
        public void send(CoreMessage message) {
            sent.add(message);
        }
    }
}
